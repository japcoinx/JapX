import { BadRequestException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import {
  SOLANA_ASSOCIATED_TOKEN_PROGRAM_ID,
  SOLANA_JAP_MINT,
  SOLANA_TOKEN_2022_PROGRAM_ID,
  SOLANA_TOKEN_PROGRAM_ID,
  formatRawUnits,
} from '../wallet/wallet-assets.registry';

const BASE58_ALPHABET = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz';
const BASE58_MAP = new Map<string, number>(
  BASE58_ALPHABET.split('').map((c, idx) => [c, idx]),
);

const ED25519_P = (1n << 255n) - 19n;
const ED25519_D =
  37095705934669439343138083508754565189542113879843219016388785533085940283555n;

export interface SolanaMintInfo {
  mintAddress: string;
  tokenProgramId: string;
  standard: 'SPL Token' | 'Token-2022';
  decimals: number;
  isInitialized: boolean;
  supplyRaw: string;
  mintAuthority: string | null;
  freezeAuthority: string | null;
  unsupportedExtensions: string[];
  verified: boolean;
  verificationReason?: string;
}

export interface SolanaJapBalanceSnapshot {
  ownerAddress: string;
  mintAddress: string;
  tokenProgramId: string;
  decimals: number;
  rawBalance: string;
  formattedBalance: string;
  verified: boolean;
}

export interface VerifiedSplTransferInput {
  signature: string;
  expectedMint: string;
  expectedRecipientOwner: string;
  expectedSenderOwner: string;
  expectedAmountRaw: bigint;
  expectedDecimals: number;
  expectedTokenProgramId?: string;
}

export interface ConfirmedOnChainTip {
  signature: string;
  slot: number;
  blockTimeIso: string;
  verifiedAmountRaw: bigint;
  verifiedDecimals: number;
  tokenProgramId?: string;
}

export type JsonRpcTransport = (
  url: string,
  method: string,
  params: unknown[],
) => Promise<unknown>;

@Injectable()
export class SolanaJapService {
  private readonly rpcUrl: string;
  private readonly transport: JsonRpcTransport;

  constructor(rpcUrl?: string, transport?: JsonRpcTransport) {
    this.rpcUrl = rpcUrl ?? process.env.SOLANA_RPC_URL ?? 'https://api.mainnet-beta.solana.com';
    this.transport = transport ?? defaultJsonRpcTransport;
  }

  async verifyOfficialJapMint(mintAddress: string = SOLANA_JAP_MINT): Promise<SolanaMintInfo> {
    if (mintAddress !== SOLANA_JAP_MINT) {
      throw new BadRequestException(
        `Mint mismatch: expected official Solana JAP mint ${SOLANA_JAP_MINT}.`,
      );
    }

    const result = (await this.transport(this.rpcUrl, 'getAccountInfo', [
      mintAddress,
      { encoding: 'jsonParsed' },
    ])) as { value?: Record<string, unknown> | null } | null;

    const value = result?.value;
    if (!value) {
      return {
        mintAddress,
        tokenProgramId: '',
        standard: 'SPL Token',
        decimals: 0,
        isInitialized: false,
        supplyRaw: '0',
        mintAuthority: null,
        freezeAuthority: null,
        unsupportedExtensions: [],
        verified: false,
        verificationReason: 'Mint account not found on Solana Mainnet.',
      };
    }

    const ownerProgram = String(value.owner ?? '');
    if (
      ownerProgram !== SOLANA_TOKEN_PROGRAM_ID &&
      ownerProgram !== SOLANA_TOKEN_2022_PROGRAM_ID
    ) {
      return {
        mintAddress,
        tokenProgramId: ownerProgram,
        standard: 'SPL Token',
        decimals: 0,
        isInitialized: false,
        supplyRaw: '0',
        mintAuthority: null,
        freezeAuthority: null,
        unsupportedExtensions: [],
        verified: false,
        verificationReason: `Unexpected mint owner program ${ownerProgram}.`,
      };
    }

    const dataObj = (value.data as Record<string, unknown> | undefined) ?? {};
    const parsed = (dataObj.parsed as Record<string, unknown> | undefined) ?? {};
    const parsedType = String(parsed.type ?? '');
    if (parsedType !== 'mint') {
      return {
        mintAddress,
        tokenProgramId: ownerProgram,
        standard: ownerProgram === SOLANA_TOKEN_2022_PROGRAM_ID ? 'Token-2022' : 'SPL Token',
        decimals: 0,
        isInitialized: false,
        supplyRaw: '0',
        mintAuthority: null,
        freezeAuthority: null,
        unsupportedExtensions: [],
        verified: false,
        verificationReason: `Account is not a valid SPL mint (${parsedType || 'unknown'}).`,
      };
    }

    const info = (parsed.info as Record<string, unknown> | undefined) ?? {};
    const decimals = Number(info.decimals ?? -1);
    const isInitialized = Boolean(info.isInitialized);
    const supplyRaw = String(info.supply ?? '0');
    const mintAuthority = info.mintAuthority ? String(info.mintAuthority) : null;
    const freezeAuthority = info.freezeAuthority ? String(info.freezeAuthority) : null;
    const unsupportedExtensions = extractUnsupportedToken2022Extensions(info.extensions);

    const standard: 'SPL Token' | 'Token-2022' =
      ownerProgram === SOLANA_TOKEN_2022_PROGRAM_ID ? 'Token-2022' : 'SPL Token';

    const valid =
      isInitialized &&
      Number.isInteger(decimals) &&
      decimals >= 0 &&
      decimals <= 18 &&
      unsupportedExtensions.length === 0;

    let reason: string | undefined;
    if (!isInitialized) reason = 'Mint is not initialized.';
    else if (decimals < 0 || decimals > 18) reason = `Invalid mint decimals: ${decimals}.`;
    else if (unsupportedExtensions.length > 0) {
      reason = `Unsupported Token-2022 extensions: ${unsupportedExtensions.join(', ')}.`;
    }

    return {
      mintAddress,
      tokenProgramId: ownerProgram,
      standard,
      decimals: Math.max(0, decimals),
      isInitialized,
      supplyRaw,
      mintAuthority,
      freezeAuthority,
      unsupportedExtensions,
      verified: valid,
      verificationReason: reason,
    };
  }

  async getSolanaJapBalance(ownerAddress: string): Promise<SolanaJapBalanceSnapshot> {
    if (!isValidSolanaAddress(ownerAddress)) {
      throw new BadRequestException('Invalid Solana wallet address.');
    }

    const mintInfo = await this.verifyOfficialJapMint(SOLANA_JAP_MINT);
    if (!mintInfo.verified) {
      throw new BadRequestException(
        mintInfo.verificationReason ?? 'Official Solana JAP mint verification failed.',
      );
    }

    const rpcResult = (await this.transport(this.rpcUrl, 'getTokenAccountsByOwner', [
      ownerAddress,
      { mint: SOLANA_JAP_MINT },
      { encoding: 'jsonParsed', commitment: 'confirmed' },
    ])) as { value?: Array<Record<string, unknown>> } | null;

    let totalRaw = 0n;
    const accounts = rpcResult?.value ?? [];
    for (const entry of accounts) {
      const accountObj = (entry.account as Record<string, unknown> | undefined) ?? {};
      const dataObj = (accountObj.data as Record<string, unknown> | undefined) ?? {};
      const parsedObj = (dataObj.parsed as Record<string, unknown> | undefined) ?? {};
      const infoObj = (parsedObj.info as Record<string, unknown> | undefined) ?? {};
      const tokenAmount = (infoObj.tokenAmount as Record<string, unknown> | undefined) ?? {};
      const state = String(infoObj.state ?? 'initialized').toLowerCase();
      if (state === 'frozen') continue;
      const amountStr = String(tokenAmount.amount ?? '0');
      if (/^\d+$/.test(amountStr)) {
        totalRaw += BigInt(amountStr);
      }
    }

    return {
      ownerAddress,
      mintAddress: SOLANA_JAP_MINT,
      tokenProgramId: mintInfo.tokenProgramId,
      decimals: mintInfo.decimals,
      rawBalance: totalRaw.toString(),
      formattedBalance: formatRawUnits(totalRaw, mintInfo.decimals),
      verified: true,
    };
  }

  async verifyConfirmedSplTransfer(input: VerifiedSplTransferInput): Promise<ConfirmedOnChainTip> {
    if (!input.signature || input.signature.length < 32) {
      throw new BadRequestException('Invalid Solana transaction signature.');
    }
    if (!isValidSolanaAddress(input.expectedRecipientOwner)) {
      throw new BadRequestException('Invalid recipient Solana address.');
    }

    const tx = (await this.transport(this.rpcUrl, 'getTransaction', [
      input.signature,
      { encoding: 'jsonParsed', commitment: 'confirmed', maxSupportedTransactionVersion: 0 },
    ])) as Record<string, unknown> | null;

    if (!tx) {
      throw new BadRequestException(
        'Solana transaction not found or not yet confirmed on-chain.',
      );
    }

    const meta = (tx.meta as Record<string, unknown> | undefined) ?? {};
    if (meta.err !== null && meta.err !== undefined) {
      throw new BadRequestException(
        `Solana transaction failed on-chain: ${JSON.stringify(meta.err)}`,
      );
    }

    const expectedProgram = input.expectedTokenProgramId ?? SOLANA_TOKEN_PROGRAM_ID;
    const expectedRecipientAta = deriveAssociatedTokenAddress(
      input.expectedRecipientOwner,
      input.expectedMint,
      expectedProgram,
    );

    const instructions = collectAllParsedInstructions(tx);
    const matchingTransfer = instructions.find((ix) => {
      const progId = String(ix.programId ?? '');
      if (
        progId !== SOLANA_TOKEN_PROGRAM_ID &&
        progId !== SOLANA_TOKEN_2022_PROGRAM_ID
      ) {
        return false;
      }
      if (input.expectedTokenProgramId && progId !== input.expectedTokenProgramId) {
        return false;
      }
      const parsed = (ix.parsed as Record<string, unknown> | undefined) ?? {};
      const type = String(parsed.type ?? '');
      if (type !== 'transferChecked' && type !== 'transfer') return false;

      const info = (parsed.info as Record<string, unknown> | undefined) ?? {};
      if (type === 'transferChecked') {
        const mint = String(info.mint ?? '');
        if (mint !== input.expectedMint) return false;
      }

      const authority = String(info.authority ?? '');
      if (input.expectedSenderOwner && authority && authority !== input.expectedSenderOwner) {
        return false;
      }

      const destination = String(info.destination ?? '');
      const altToken2022Ata = deriveAssociatedTokenAddress(
        input.expectedRecipientOwner,
        input.expectedMint,
        SOLANA_TOKEN_2022_PROGRAM_ID,
      );
      const altLegacyAta = deriveAssociatedTokenAddress(
        input.expectedRecipientOwner,
        input.expectedMint,
        SOLANA_TOKEN_PROGRAM_ID,
      );
      if (
        destination !== expectedRecipientAta &&
        destination !== altToken2022Ata &&
        destination !== altLegacyAta
      ) {
        return false;
      }

      const tokenAmountObj = info.tokenAmount as Record<string, unknown> | undefined;
      const rawStr = tokenAmountObj?.amount
        ? String(tokenAmountObj.amount)
        : String(info.amount ?? '0');
      if (!/^\d+$/.test(rawStr)) return false;

      if (tokenAmountObj && tokenAmountObj.decimals !== undefined) {
        if (Number(tokenAmountObj.decimals) !== input.expectedDecimals) return false;
      }

      return BigInt(rawStr) === input.expectedAmountRaw;
    });

    if (!matchingTransfer) {
      throw new BadRequestException(
        'On-chain Solana transaction does not contain a matching verified SPL transfer for the expected mint, amount, and creator ATA.',
      );
    }

    const slot = Number(tx.slot ?? 0);
    const blockTimeSec = Number(tx.blockTime ?? Math.floor(Date.now() / 1000));
    return {
      signature: input.signature,
      slot,
      blockTimeIso: new Date(blockTimeSec * 1000).toISOString(),
      verifiedAmountRaw: input.expectedAmountRaw,
      verifiedDecimals: input.expectedDecimals,
      tokenProgramId: String(matchingTransfer.programId ?? expectedProgram),
    };
  }

  async verifyConfirmedNativeSolTransfer(input: {
    signature: string;
    expectedSenderOwner: string;
    expectedRecipientOwner: string;
    expectedLamports: bigint;
  }): Promise<ConfirmedOnChainTip> {
    const tx = (await this.transport(this.rpcUrl, 'getTransaction', [
      input.signature,
      { encoding: 'jsonParsed', commitment: 'confirmed', maxSupportedTransactionVersion: 0 },
    ])) as Record<string, unknown> | null;

    if (!tx) {
      throw new BadRequestException('Solana native transfer not found or not confirmed.');
    }
    const meta = (tx.meta as Record<string, unknown> | undefined) ?? {};
    if (meta.err !== null && meta.err !== undefined) {
      throw new BadRequestException('Solana native transfer failed on-chain.');
    }

    const instructions = collectAllParsedInstructions(tx);
    const match = instructions.find((ix) => {
      const progId = String(ix.programId ?? '');
      if (progId !== '11111111111111111111111111111111') return false;
      const parsed = (ix.parsed as Record<string, unknown> | undefined) ?? {};
      if (parsed.type !== 'transfer') return false;
      const info = (parsed.info as Record<string, unknown> | undefined) ?? {};
      const lamports = BigInt(String(info.lamports ?? '0'));
      return (
        String(info.source ?? '') === input.expectedSenderOwner &&
        String(info.destination ?? '') === input.expectedRecipientOwner &&
        lamports === input.expectedLamports
      );
    });

    if (!match) {
      throw new BadRequestException(
        'Solana transaction does not match expected native SOL tip recipient and lamport amount.',
      );
    }

    const blockTimeSec = Number(tx.blockTime ?? Math.floor(Date.now() / 1000));
    return {
      signature: input.signature,
      slot: Number(tx.slot ?? 0),
      blockTimeIso: new Date(blockTimeSec * 1000).toISOString(),
      verifiedAmountRaw: input.expectedLamports,
      verifiedDecimals: 9,
    };
  }
}

export function extractUnsupportedToken2022Extensions(extensionsRaw: unknown): string[] {
  if (!Array.isArray(extensionsRaw)) return [];
  const blocked = new Set(['nonTransferable', 'confidentialTransferMint']);
  const found: string[] = [];

  for (const item of extensionsRaw) {
    if (!item || typeof item !== 'object') continue;
    const obj = item as Record<string, unknown>;
    const extName = String(obj.extension ?? '').trim();
    if (!extName) continue;
    if (blocked.has(extName)) {
      found.push(extName);
      continue;
    }
    if (extName === 'transferHook') {
      const state = (obj.state as Record<string, unknown> | undefined) ?? {};
      const programId = String(state.programId ?? '').trim();
      if (programId && programId !== '11111111111111111111111111111111') {
        found.push('transferHook');
      }
    }
  }
  return found;
}

function collectAllParsedInstructions(tx: Record<string, unknown>): Array<Record<string, unknown>> {
  const result: Array<Record<string, unknown>> = [];
  const transaction = (tx.transaction as Record<string, unknown> | undefined) ?? {};
  const message = (transaction.message as Record<string, unknown> | undefined) ?? {};
  const topIxs = (message.instructions as Array<Record<string, unknown>> | undefined) ?? [];
  result.push(...topIxs);

  const meta = (tx.meta as Record<string, unknown> | undefined) ?? {};
  const innerGroups =
    (meta.innerInstructions as Array<Record<string, unknown>> | undefined) ?? [];
  for (const group of innerGroups) {
    const innerIxs = (group.instructions as Array<Record<string, unknown>> | undefined) ?? [];
    result.push(...innerIxs);
  }
  return result;
}

export function decodeBase58(input: string): Uint8Array {
  if (!input || input.length === 0) throw new Error('Empty Base58 input');
  let num = 0n;
  for (const ch of input) {
    const idx = BASE58_MAP.get(ch);
    if (idx === undefined) throw new Error(`Invalid Base58 character: ${ch}`);
    num = num * 58n + BigInt(idx);
  }
  const bytes: number[] = [];
  while (num > 0n) {
    bytes.push(Number(num & 0xffn));
    num >>= 8n;
  }
  bytes.reverse();

  let leadingZeros = 0;
  for (const ch of input) {
    if (ch === '1') leadingZeros += 1;
    else break;
  }
  const out = new Uint8Array(leadingZeros + bytes.length);
  out.set(bytes, leadingZeros);
  return out;
}

export function encodeBase58(bytes: Uint8Array): string {
  if (bytes.length === 0) return '';
  let leadingZeros = 0;
  for (const b of bytes) {
    if (b === 0) leadingZeros += 1;
    else break;
  }
  let num = 0n;
  for (const b of bytes) {
    num = (num << 8n) + BigInt(b);
  }
  let encoded = '';
  while (num > 0n) {
    const rem = Number(num % 58n);
    num /= 58n;
    encoded = BASE58_ALPHABET[rem] + encoded;
  }
  return '1'.repeat(leadingZeros) + encoded;
}

export function isValidSolanaAddress(address: string): boolean {
  try {
    return decodeBase58(address).length === 32;
  } catch {
    return false;
  }
}

export function isEd25519OnCurve(pointBytes: Uint8Array): boolean {
  if (pointBytes.length !== 32) return false;
  const copy = new Uint8Array(pointBytes);
  copy[31] &= 0x7f;

  let y = 0n;
  for (let i = 31; i >= 0; i -= 1) {
    y = (y << 8n) + BigInt(copy[i]);
  }
  if (y >= ED25519_P) return false;

  const y2 = (y * y) % ED25519_P;
  const u = modP(y2 - 1n);
  const v = modP(ED25519_D * y2 + 1n);
  if (v === 0n) return false;

  const v3 = modP(v * v * v);
  const v7 = modP(v3 * v3 * v);
  const uv3 = modP(u * v3);
  const uv7 = modP(u * v7);

  // (u * v^7)^((p - 5) / 8)
  let x = modP(uv3 * modPow(uv7, (ED25519_P - 5n) / 8n, ED25519_P));
  let check = modP(v * x * x);
  if (check === u) return true;
  if (check === modP(-u)) {
    const sqrtMinus1 = modPow(2n, (ED25519_P - 1n) / 4n, ED25519_P);
    x = modP(x * sqrtMinus1);
    check = modP(v * x * x);
    return check === u;
  }
  return false;
}

export function findSolanaProgramAddress(
  seeds: Uint8Array[],
  programIdBase58: string,
): { address: string; bump: number } {
  const programIdBytes = decodeBase58(programIdBase58);
  const marker = Buffer.from('ProgramDerivedAddress', 'utf8');

  for (let nonce = 255; nonce >= 0; nonce -= 1) {
    const hash = crypto.createHash('sha256');
    for (const seed of seeds) hash.update(seed);
    hash.update(Uint8Array.of(nonce));
    hash.update(programIdBytes);
    hash.update(marker);
    const candidate = new Uint8Array(hash.digest());
    if (!isEd25519OnCurve(candidate)) {
      return { address: encodeBase58(candidate), bump: nonce };
    }
  }
  throw new Error('Unable to find a viable PDA off-curve bump seed.');
}

export function deriveAssociatedTokenAddress(
  ownerAddress: string,
  mintAddress: string,
  tokenProgramId: string = SOLANA_TOKEN_PROGRAM_ID,
): string {
  return findSolanaProgramAddress(
    [decodeBase58(ownerAddress), decodeBase58(tokenProgramId), decodeBase58(mintAddress)],
    SOLANA_ASSOCIATED_TOKEN_PROGRAM_ID,
  ).address;
}

function modP(n: bigint): bigint {
  const r = n % ED25519_P;
  return r >= 0n ? r : r + ED25519_P;
}

function modPow(base: bigint, exp: bigint, mod: bigint): bigint {
  let result = 1n;
  let b = ((base % mod) + mod) % mod;
  let e = exp;
  while (e > 0n) {
    if ((e & 1n) === 1n) result = (result * b) % mod;
    b = (b * b) % mod;
    e >>= 1n;
  }
  return result;
}

async function defaultJsonRpcTransport(
  url: string,
  method: string,
  params: unknown[],
): Promise<unknown> {
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
  });
  if (!res.ok) {
    throw new Error(`Solana RPC HTTP ${res.status}`);
  }
  const body = (await res.json()) as { result?: unknown; error?: { message?: string } };
  if (body.error) {
    throw new Error(`Solana RPC error: ${body.error.message ?? 'unknown'}`);
  }
  return body.result;
}

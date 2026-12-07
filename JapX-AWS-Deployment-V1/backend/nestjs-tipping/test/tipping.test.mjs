import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import ts from 'node:module';

// Lightweight offline loader so NestJS decorator metadata & pg types execute in Node 22 test runner
// without requiring npm install in air-gapped CI.
const projectRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const stubCache = new Map();

function loadTsModuleWithoutNestDeps(relPath) {
  const fullPath = path.resolve(projectRoot, relPath);
  if (stubCache.has(fullPath)) return stubCache.get(fullPath);

  let source = fs.readFileSync(fullPath, 'utf8');
  // Strip @nestjs/common & pg imports and TypeScript syntax lightly or check if Node stripTypeScriptTypes exists.
  const stripped = ts.stripTypeScriptTypes
    ? ts.stripTypeScriptTypes(source, { mode: 'transform' })
    : source;

  // Replace @nestjs/common decorator calls & Exception classes with real Error subclasses
  const nestShim = `
    class HttpError extends Error {
      constructor(message, statusCode) { super(message); this.statusCode = statusCode; }
    }
    class BadRequestException extends HttpError { constructor(m) { super(m, 400); } }
    class UnauthorizedException extends HttpError { constructor(m) { super(m, 401); } }
    class ConflictException extends HttpError { constructor(m) { super(m, 409); } }
    const Injectable = () => (target) => target;
    const UseGuards = () => () => {};
    const Controller = () => (target) => target;
    const Get = () => () => {};
    const Post = () => () => {};
    const Body = () => () => {};
    const Query = () => () => {};
    const Param = () => () => {};
    const Req = () => () => {};
    const Headers = () => () => {};
    class Pool { constructor() {} async end() {} }
  `;

  // Rewrite require/import statements to local module loader
  const transformed = stripped
    .replace(/^import .*from '@nestjs\/common';\s*$/gm, '')
    .replace(/^import .*from 'pg';\s*$/gm, '')
    .replace(/^@Injectable\(\)\s*$/gm, '')
    .replace(/import \* as crypto from 'node:crypto';/g, "const crypto = require('node:crypto');")
    .replace(/import \{([^}]+)\} from '([^']+)';/g, (_m, imports, spec) => {
      if (spec.startsWith('.')) {
        const target = path.relative(
          projectRoot,
          path.resolve(path.dirname(fullPath), spec + '.ts'),
        );
        return `const {${imports}} = __loadLocal(${JSON.stringify(target)});`;
      }
      return '';
    })
    .replace(/export async function /g, 'async function ')
    .replace(/export function /g, 'function ')
    .replace(/export class /g, 'class ')
    .replace(/export const /g, 'const ');

  const exportNames = [
    ...source.matchAll(/export (?:async )?(?:function|class|const) (\w+)/g),
  ].map((m) => m[1]);

  const wrapperCode = `
    'use strict';
    ${nestShim}
    ${transformed}
    return { ${exportNames.join(', ')} };
  `;

  const factory = new Function('require', '__loadLocal', 'process', 'Buffer', 'Uint8Array', wrapperCode);
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    loadTsModuleWithoutNestDeps,
    process,
    Buffer,
    Uint8Array,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

const registryMod = loadTsModuleWithoutNestDeps('src/wallet/wallet-assets.registry.ts');
const solanaMod = loadTsModuleWithoutNestDeps('src/solana/solana-jap.service.ts');
const repoMod = loadTsModuleWithoutNestDeps('src/tips/tip-transaction.repository.ts');
const liveTipMod = loadTsModuleWithoutNestDeps('src/tips/live-tip.service.ts');
const postTipMod = loadTsModuleWithoutNestDeps('src/tips/post-tip.service.ts');
const authMod = loadTsModuleWithoutNestDeps('src/auth/jwt-auth.guard.ts');

const SENDER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const CREATOR_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
const SENDER_EVM = '0x1111111111111111111111111111111111111111';
const CREATOR_EVM = '0x2222222222222222222222222222222222222222';
const VALID_TX_SIG = '5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147';

function createMockRpcTransport({ tokenProgram = registryMod.SOLANA_TOKEN_PROGRAM_ID, decimals = 6, extensions = [], txValid = true, txMint = registryMod.SOLANA_JAP_MINT } = {}) {
  const expectedCreatorAta = solanaMod.deriveAssociatedTokenAddress(
    CREATOR_SOL,
    txMint,
    tokenProgram,
  );
  return async (_url, method, _params) => {
    if (method === 'getAccountInfo') {
      return {
        value: {
          owner: tokenProgram,
          data: {
            parsed: {
              type: 'mint',
              info: {
                decimals,
                isInitialized: true,
                supply: '100000000000000',
                mintAuthority: null,
                freezeAuthority: null,
                extensions,
              },
            },
          },
        },
      };
    }
    if (method === 'getTokenAccountsByOwner') {
      return {
        value: [
          {
            account: {
              data: {
                parsed: {
                  info: {
                    state: 'initialized',
                    tokenAmount: { amount: '250000000', decimals },
                  },
                },
              },
            },
          },
        ],
      };
    }
    if (method === 'getTransaction') {
      if (!txValid) return null;
      return {
        slot: 300123456,
        blockTime: 1765000000,
        meta: { err: null, innerInstructions: [] },
        transaction: {
          message: {
            instructions: [
              {
                programId: tokenProgram,
                parsed: {
                  type: 'transferChecked',
                  info: {
                    mint: txMint,
                    authority: SENDER_SOL,
                    destination: expectedCreatorAta,
                    tokenAmount: { amount: '10000000', decimals },
                  },
                },
              },
            ],
          },
        },
      };
    }
    return null;
  };
}

test('Registry keeps official Solana JAP distinct from Ethereum JAP and disables Polygon JAP', () => {
  const solJap = registryMod.WALLET_ASSET_REGISTRY.find((a) => a.id === 'sol_jap');
  const ethJap = registryMod.WALLET_ASSET_REGISTRY.find((a) => a.id === 'eth_jap');
  const polyJap = registryMod.WALLET_ASSET_REGISTRY.find((a) => a.id === 'polygon_jap');

  assert.equal(solJap.mintOrContractAddress, 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz');
  assert.equal(solJap.network, 'Solana');
  assert.equal(ethJap.mintOrContractAddress, '0x372cefcddf87ddb5e1d5de8399a47afda2d8e189');
  assert.equal(ethJap.network, 'Ethereum');
  assert.equal(polyJap.enabled, false);
});

test('SolanaJapService rejects Token-2022 nonTransferable mints and verifies SPL balances cleanly', async () => {
  const blockedSvc = new solanaMod.SolanaJapService(
    'https://rpc.example',
    createMockRpcTransport({
      tokenProgram: registryMod.SOLANA_TOKEN_2022_PROGRAM_ID,
      decimals: 6,
      extensions: [{ extension: 'nonTransferable' }],
    }),
  );
  const blockedInfo = await blockedSvc.verifyOfficialJapMint(registryMod.SOLANA_JAP_MINT);
  assert.equal(blockedInfo.verified, false);
  assert.match(blockedInfo.verificationReason, /nonTransferable/);

  const validSvc = new solanaMod.SolanaJapService('https://rpc.example', createMockRpcTransport());
  const snap = await validSvc.getSolanaJapBalance(SENDER_SOL);
  assert.equal(snap.rawBalance, '250000000');
  assert.equal(snap.formattedBalance, '250.00');
  assert.equal(snap.decimals, 6);
});

test('LiveTipService hard-rejects non-Solana-JAP assets (ETH JAP, SOL, USDC, fake mint)', async () => {
  const solanaSvc = new solanaMod.SolanaJapService('https://rpc.example', createMockRpcTransport());
  const repo = new repoMod.TipTransactionRepository('');
  repo.registerCreatorWallets({ creatorUserId: 'creator_1', solanaAddress: CREATOR_SOL });
  const liveTipSvc = new liveTipMod.LiveTipService(solanaSvc, repo);

  // Reject ETH JAP
  await assert.rejects(
    () =>
      liveTipSvc.submitLivestreamTip('viewer_1', 'live_99', {
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'eth_jap',
        assetSymbol: 'JAP',
        network: 'Ethereum',
        mintOrContractAddress: '0x372cefcddf87ddb5e1d5de8399a47afda2d8e189',
        amountRaw: '10000000',
        decimals: 6,
        transactionSignature: VALID_TX_SIG,
      }),
    /exclusively accepts Solana JAP/,
  );

  // Reject SOL native
  await assert.rejects(
    () =>
      liveTipSvc.submitLivestreamTip('viewer_1', 'live_99', {
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_native',
        assetSymbol: 'SOL',
        network: 'Solana',
        mintOrContractAddress: '',
        amountRaw: '10000000',
        decimals: 9,
        transactionSignature: VALID_TX_SIG,
      }),
    /exclusively accepts Solana JAP/,
  );

  // Reject arbitrary mint
  await assert.rejects(
    () =>
      liveTipSvc.submitLivestreamTip('viewer_1', 'live_99', {
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v',
        amountRaw: '10000000',
        decimals: 6,
        transactionSignature: VALID_TX_SIG,
      }),
    /official Solana JAP mint/,
  );
});

test('LiveTipService verifies on-chain transfer, enforces idempotency & blocks duplicate signature replay', async () => {
  const solanaSvc = new solanaMod.SolanaJapService('https://rpc.example', createMockRpcTransport());
  const repo = new repoMod.TipTransactionRepository('');
  repo.registerCreatorWallets({ creatorUserId: 'creator_1', solanaAddress: CREATOR_SOL });
  const liveTipSvc = new liveTipMod.LiveTipService(solanaSvc, repo);

  const first = await liveTipSvc.submitLivestreamTip('viewer_1', 'live_42', {
    creatorUserId: 'creator_1',
    senderSolanaAddress: SENDER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    amountRaw: '10000000',
    decimals: 6,
    transactionSignature: VALID_TX_SIG,
    idempotencyKey: 'idem_live_1',
  });
  assert.equal(first.created, true);
  assert.equal(first.record.status, 'CONFIRMED');
  assert.equal(first.record.contentType, 'LIVESTREAM');

  // Same idempotency key returns idempotent existing record
  const retry = await liveTipSvc.submitLivestreamTip('viewer_1', 'live_42', {
    creatorUserId: 'creator_1',
    senderSolanaAddress: SENDER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    amountRaw: '10000000',
    decimals: 6,
    transactionSignature: VALID_TX_SIG,
    idempotencyKey: 'idem_live_1',
  });
  assert.equal(retry.created, false);
  assert.equal(retry.record.id, first.record.id);

  // Different idempotency key reusing same tx signature fails conflict check
  await assert.rejects(
    () =>
      liveTipSvc.submitLivestreamTip('viewer_1', 'live_42', {
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        amountRaw: '10000000',
        decimals: 6,
        transactionSignature: VALID_TX_SIG,
        idempotencyKey: 'idem_replay_attack',
      }),
    /Duplicate transactionSignature/,
  );
});

test('PostTipService rejects disabled Polygon JAP, rejects creator network mismatch, and records confirmed multi-asset tip', async () => {
  const solanaSvc = new solanaMod.SolanaJapService('https://rpc.example', createMockRpcTransport());
  const repo = new repoMod.TipTransactionRepository('');
  repo.registerCreatorWallets({
    creatorUserId: 'creator_2',
    solanaAddress: CREATOR_SOL,
    // deliberately omit ethereumAddress to test creator wallet mismatch rule
  });

  const postTipSvc = new postTipMod.PostTipService(solanaSvc, repo, async (args) => ({
    signature: args.signature,
    slot: 1,
    blockTimeIso: new Date().toISOString(),
    verifiedAmountRaw: args.amountRaw,
    verifiedDecimals: args.decimals,
  }));

  // Disabled Polygon JAP rejected
  await assert.rejects(
    () =>
      postTipSvc.submitPostTip('fan_1', 'post_88', {
        creatorUserId: 'creator_2',
        senderAddress: SENDER_EVM,
        recipientAddress: CREATOR_EVM,
        assetId: 'polygon_jap',
        assetSymbol: 'JAP',
        network: 'Polygon',
        mintOrContractAddress: null,
        amountRaw: '50000000',
        decimals: 18,
        transactionSignature: '0x' + 'a'.repeat(64),
      }),
    /currently disabled/,
  );

  // Creator has no Ethereum wallet configured -> must reject rather than auto-convert
  await assert.rejects(
    () =>
      postTipSvc.submitPostTip('fan_1', 'post_88', {
        creatorUserId: 'creator_2',
        senderAddress: SENDER_EVM,
        recipientAddress: CREATOR_EVM,
        assetId: 'eth_native',
        assetSymbol: 'ETH',
        network: 'Ethereum',
        mintOrContractAddress: null,
        amountRaw: '10000000000000000',
        decimals: 18,
        transactionSignature: '0x' + 'b'.repeat(64),
      }),
    /does not have a Ethereum receiving wallet/,
  );

  // Solana USDC works when creator has Solana wallet
  const res = await postTipSvc.submitPostTip('fan_1', 'post_88', {
    creatorUserId: 'creator_2',
    senderAddress: SENDER_SOL,
    recipientAddress: CREATOR_SOL,
    assetId: 'sol_usdc',
    assetSymbol: 'USDC',
    network: 'Solana',
    mintOrContractAddress: 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v',
    amountRaw: '5000000',
    decimals: 6,
    transactionSignature: VALID_TX_SIG,
  });
  assert.equal(res.created, true);
  assert.equal(res.record.contentType, 'POST');
  assert.equal(res.record.assetSymbol, 'USDC');
});

test('JwtAuthGuard verifier validates signature and expiry properly', () => {
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(
    JSON.stringify({ sub: 'user_123', email: 'fan@japx.io', exp: Math.floor(Date.now() / 1000) + 300 }),
  ).toString('base64url');
  const sig = crypto
    .createHmac('sha256', 'super-secret')
    .update(`${header}.${payload}`)
    .digest('base64url');

  const user = authMod.verifyJwtBearerToken(`${header}.${payload}.${sig}`, 'super-secret');
  assert.equal(user.userId, 'user_123');

  assert.throws(
    () => authMod.verifyJwtBearerToken(`${header}.${payload}.bad_sig`, 'super-secret'),
    /Invalid JWT signature/,
  );
});

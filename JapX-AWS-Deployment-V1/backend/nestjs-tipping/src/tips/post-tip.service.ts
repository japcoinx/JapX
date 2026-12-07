import { BadRequestException, Injectable } from '@nestjs/common';
import {
  BackendWalletAsset,
  SOLANA_JAP_MINT,
  WALLET_ASSET_REGISTRY,
} from '../wallet/wallet-assets.registry';
import {
  ConfirmedOnChainTip,
  SolanaJapService,
  isValidSolanaAddress,
} from '../solana/solana-jap.service';
import { TipTransactionRecord, TipTransactionRepository } from './tip-transaction.repository';

export interface SubmitPostTipDto {
  creatorUserId: string;
  senderAddress: string;
  recipientAddress: string;
  assetId: string;
  assetSymbol: string;
  network: string;
  mintOrContractAddress: string | null;
  amountRaw: string;
  decimals: number;
  transactionSignature: string;
  idempotencyKey?: string;
}

export type MultiChainVerifier = (input: {
  asset: BackendWalletAsset;
  signature: string;
  senderAddress: string;
  recipientAddress: string;
  amountRaw: bigint;
  decimals: number;
}) => Promise<ConfirmedOnChainTip>;

@Injectable()
export class PostTipService {
  private readonly multiChainVerifier: MultiChainVerifier;

  constructor(
    private readonly solanaJapService: SolanaJapService,
    private readonly tipRepository: TipTransactionRepository,
    multiChainVerifier?: MultiChainVerifier,
  ) {
    this.multiChainVerifier =
      multiChainVerifier ?? ((args) => this.defaultVerifyAssetOnChain(args));
  }

  async submitPostTip(
    senderUserId: string,
    postId: string,
    dto: SubmitPostTipDto,
  ): Promise<{ tip: TipTransactionRecord; created: boolean }> {
    if (!senderUserId || senderUserId.trim().length === 0) {
      throw new BadRequestException('Authenticated sender userId is required.');
    }
    if (!postId || postId.trim().length === 0) {
      throw new BadRequestException('postId is required.');
    }

    const asset = WALLET_ASSET_REGISTRY.find((item) => item.id === dto.assetId);
    if (!asset) {
      throw new BadRequestException(`Unsupported assetId: ${dto.assetId}.`);
    }
    if (!asset.enabled) {
      throw new BadRequestException(
        `${asset.symbol} on ${asset.network} is currently disabled: ${asset.statusNote ?? 'unavailable'}.`,
      );
    }
    if (asset.symbol !== dto.assetSymbol || asset.network !== dto.network) {
      throw new BadRequestException(
        `Asset metadata mismatch for ${asset.id}: expected ${asset.symbol} on ${asset.network}.`,
      );
    }
    if ((asset.mintOrContractAddress ?? null) !== (dto.mintOrContractAddress ?? null)) {
      throw new BadRequestException(
        `Contract or mint mismatch for ${asset.id}.`,
      );
    }
    if (!/^\d+$/.test(dto.amountRaw) || BigInt(dto.amountRaw) <= 0n) {
      throw new BadRequestException('amountRaw must be a positive integer string.');
    }

    let expectedDecimals = asset.fixedDecimals ?? Number(dto.decimals);
    if (asset.id === 'sol_jap') {
      const mintInfo = await this.solanaJapService.verifyOfficialJapMint(SOLANA_JAP_MINT);
      if (!mintInfo.verified) {
        throw new BadRequestException(
          mintInfo.verificationReason ?? 'Solana JAP mint verification failed.',
        );
      }
      expectedDecimals = mintInfo.decimals;
    }

    if (Number(dto.decimals) !== expectedDecimals) {
      throw new BadRequestException(
        `Decimals mismatch for ${asset.id}: expected ${expectedDecimals}, got ${dto.decimals}.`,
      );
    }

    // Enforce creator wallet compatibility on the exact selected network (no silent network conversion)
    const creatorWallets = await this.tipRepository.getCreatorWallets(dto.creatorUserId);
    if (creatorWallets) {
      const expectedCreatorAddress =
        asset.network === 'Solana'
          ? creatorWallets.solanaAddress
          : asset.network === 'Ethereum'
            ? creatorWallets.ethereumAddress
            : asset.network === 'Polygon'
              ? creatorWallets.polygonAddress
              : creatorWallets.bitcoinAddress;

      if (!expectedCreatorAddress) {
        throw new BadRequestException(
          `Creator ${dto.creatorUserId} does not have a ${asset.network} receiving wallet configured.`,
        );
      }
      if (expectedCreatorAddress.toLowerCase() !== dto.recipientAddress.toLowerCase()) {
        throw new BadRequestException(
          `Recipient address does not match creator's registered ${asset.network} wallet.`,
        );
      }
    }

    const confirmed = await this.multiChainVerifier({
      asset,
      signature: dto.transactionSignature,
      senderAddress: dto.senderAddress,
      recipientAddress: dto.recipientAddress,
      amountRaw: BigInt(dto.amountRaw),
      decimals: expectedDecimals,
    });

    const idempotencyKey =
      dto.idempotencyKey?.trim() || `post:${postId}:${dto.transactionSignature}`;

    return this.tipRepository.recordConfirmedTipIdempotent({
      senderUserId,
      creatorUserId: dto.creatorUserId,
      contentType: 'POST',
      contentId: postId,
      assetSymbol: asset.symbol,
      network: asset.network,
      mintOrContractAddress: asset.mintOrContractAddress,
      amountRaw: BigInt(dto.amountRaw).toString(),
      decimals: expectedDecimals,
      transactionSignature: dto.transactionSignature,
      idempotencyKey,
      confirmedAt: confirmed.blockTimeIso,
    });
  }

  async getPostTips(postId: string): Promise<TipTransactionRecord[]> {
    return this.tipRepository.listByContent('POST', postId);
  }

  async getCreatorReceivedTips(creatorUserId: string): Promise<TipTransactionRecord[]> {
    return this.tipRepository.listReceivedByCreator(creatorUserId);
  }

  private async defaultVerifyAssetOnChain(input: {
    asset: BackendWalletAsset;
    signature: string;
    senderAddress: string;
    recipientAddress: string;
    amountRaw: bigint;
    decimals: number;
  }): Promise<ConfirmedOnChainTip> {
    const { asset, signature, senderAddress, recipientAddress, amountRaw, decimals } = input;

    if (asset.network === 'Solana') {
      if (!isValidSolanaAddress(senderAddress) || !isValidSolanaAddress(recipientAddress)) {
        throw new BadRequestException('Invalid Solana sender or recipient address.');
      }
      if (asset.mintOrContractAddress) {
        return this.solanaJapService.verifyConfirmedSplTransfer({
          signature,
          expectedMint: asset.mintOrContractAddress,
          expectedSenderOwner: senderAddress,
          expectedRecipientOwner: recipientAddress,
          expectedAmountRaw: amountRaw,
          expectedDecimals: decimals,
        });
      }
      return this.solanaJapService.verifyConfirmedNativeSolTransfer({
        signature,
        expectedSenderOwner: senderAddress,
        expectedRecipientOwner: recipientAddress,
        expectedLamports: amountRaw,
      });
    }

    if (asset.network === 'Ethereum' || asset.network === 'Polygon') {
      if (!/^0x[0-9a-fA-F]{40}$/.test(senderAddress) || !/^0x[0-9a-fA-F]{40}$/.test(recipientAddress)) {
        throw new BadRequestException(`Invalid ${asset.network} hex address.`);
      }
      if (!/^0x[0-9a-fA-F]{64}$/.test(signature)) {
        throw new BadRequestException(`Invalid ${asset.network} transaction hash.`);
      }
      const rpcUrl =
        asset.network === 'Ethereum'
          ? (process.env.ETHEREUM_RPC_URL ?? 'https://ethereum-rpc.publicnode.com')
          : (process.env.POLYGON_RPC_URL ?? 'https://polygon-bor-rpc.publicnode.com');
      const [txRes, receiptRes] = await Promise.all([
        rpcPost(rpcUrl, 'eth_getTransactionByHash', [signature]),
        rpcPost(rpcUrl, 'eth_getTransactionReceipt', [signature]),
      ]);
      const receipt = receiptRes as { status?: string; logs?: Array<Record<string, unknown>> } | null;
      const txObj = txRes as { from?: string; to?: string; value?: string } | null;
      if (!receipt || receipt.status !== '0x1') {
        throw new BadRequestException(`${asset.network} transaction not confirmed or failed on-chain.`);
      }
      if (!asset.mintOrContractAddress) {
        const valueWei = txObj?.value ? BigInt(txObj.value) : 0n;
        if (
          txObj?.to?.toLowerCase() !== recipientAddress.toLowerCase() ||
          valueWei !== amountRaw
        ) {
          throw new BadRequestException('Native EVM transfer amount or recipient mismatch.');
        }
      } else {
        const transferTopic =
          '0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef';
        const logs = receipt.logs ?? [];
        const matched = logs.some((log) => {
          const topics = (log.topics as string[] | undefined) ?? [];
          if (String(log.address ?? '').toLowerCase() !== asset.mintOrContractAddress!.toLowerCase()) {
            return false;
          }
          if (topics.length < 3 || topics[0].toLowerCase() !== transferTopic) return false;
          const toAddr = `0x${topics[2].slice(-40)}`.toLowerCase();
          const logVal = log.data ? BigInt(String(log.data)) : 0n;
          return toAddr === recipientAddress.toLowerCase() && logVal === amountRaw;
        });
        if (!matched) {
          throw new BadRequestException('ERC-20 Transfer log mismatch for expected token/recipient/amount.');
        }
      }
      return {
        signature,
        slot: 0,
        blockTimeIso: new Date().toISOString(),
        verifiedAmountRaw: amountRaw,
        verifiedDecimals: decimals,
      };
    }

    // Bitcoin Esplora verification
    if (!/^[0-9a-fA-F]{64}$/.test(signature)) {
      throw new BadRequestException('Invalid Bitcoin txid.');
    }
    const btcRes = await fetch(`https://blockstream.info/api/tx/${signature}`);
    if (!btcRes.ok) {
      throw new BadRequestException('Bitcoin transaction not found on network.');
    }
    const btcTx = (await btcRes.json()) as {
      vout?: Array<{ scriptpubkey_address?: string; value?: number }>;
    };
    const matchedOut = (btcTx.vout ?? []).some(
      (out) =>
        out.scriptpubkey_address === recipientAddress &&
        BigInt(out.value ?? 0) === amountRaw,
    );
    if (!matchedOut) {
      throw new BadRequestException('Bitcoin transaction output does not match recipient and satoshi amount.');
    }
    return {
      signature,
      slot: 0,
      blockTimeIso: new Date().toISOString(),
      verifiedAmountRaw: amountRaw,
      verifiedDecimals: 8,
    };
  }
}

async function rpcPost(url: string, method: string, params: unknown[]): Promise<unknown> {
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
  });
  if (!res.ok) throw new Error(`RPC HTTP ${res.status}`);
  const body = (await res.json()) as { result?: unknown };
  return body.result;
}

import { BadRequestException, ConflictException, ForbiddenException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { SolanaJapService, ConfirmedOnChainTip } from '../solana/solana-jap.service';
import {
  ETHEREUM_JAP_CONTRACT,
  SOLANA_JAP_MINT,
  WALLET_ASSET_REGISTRY,
} from '../wallet/wallet-assets.registry';
import { MarketplaceRepository } from './marketplace.repository';
import {
  DEFAULT_PLATFORM_FEE_BPS,
  JAP_DECIMALS,
  LicenceCertificateRecord,
  MarketplacePurchaseRecord,
  computeCheckoutFeeBreakdown,
  describeLicenceRights,
  formatJapRaw,
  isCopyrightTransferred,
  toReadableLicenceLabel,
} from './marketplace.types';

export interface CreateMarketplacePurchaseDto {
  listingId: string;
  buyerWalletAddress: string;
  assetId: string;
  amountRaw: string;
  decimals: number;
  transactionSignature: string;
  idempotencyKey?: string;
  licenceAccepted: boolean;
}

export type MarketplacePaymentVerifier = (input: {
  assetId: string;
  network: string;
  mintOrContractAddress: string | null;
  senderAddress: string;
  recipientAddress: string;
  expectedAmountRaw: bigint;
  expectedDecimals: number;
  signature: string;
}) => Promise<ConfirmedOnChainTip>;

@Injectable()
export class MarketplaceCheckoutService {
  private readonly paymentVerifier: MarketplacePaymentVerifier;

  constructor(
    private readonly repository: MarketplaceRepository,
    private readonly solanaJapService: SolanaJapService,
    paymentVerifier?: MarketplacePaymentVerifier,
  ) {
    this.paymentVerifier =
      paymentVerifier ?? ((args) => this.defaultVerifyJapPayment(args));
  }

  async purchaseListing(
    buyerUserId: string,
    dto: CreateMarketplacePurchaseDto,
  ): Promise<{
    purchase: MarketplacePurchaseRecord;
    certificate: LicenceCertificateRecord;
    created: boolean;
  }> {
    if (!buyerUserId?.trim()) {
      throw new BadRequestException('Authenticated buyer userId is required.');
    }
    if (dto.licenceAccepted !== true) {
      throw new BadRequestException(
        'Buyer must explicitly review and accept the licence/rights terms before checkout.',
      );
    }
    if (!dto.buyerWalletAddress?.trim()) {
      throw new BadRequestException('buyerWalletAddress is required.');
    }
    if (!dto.transactionSignature?.trim()) {
      throw new BadRequestException('On-chain transactionSignature is required.');
    }
    if (!/^\d+$/.test(dto.amountRaw) || BigInt(dto.amountRaw) <= 0n) {
      throw new BadRequestException('amountRaw must be a positive integer string.');
    }

    const idempotencyKey =
      dto.idempotencyKey?.trim() ||
      `mkt:${dto.listingId}:${buyerUserId}:${dto.transactionSignature.trim()}`;

    const existingIdem = this.repository.findPurchaseByIdempotency(idempotencyKey);
    if (existingIdem) {
      const existingCert = this.repository.getLicenceCertificate(existingIdem.id)!;
      return { purchase: existingIdem, certificate: existingCert, created: false };
    }

    const existingSig = this.repository.findPurchaseBySignature(dto.transactionSignature.trim());
    if (existingSig) {
      throw new ConflictException(
        `Duplicate transactionSignature already settled: ${dto.transactionSignature}`,
      );
    }

    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (listing.creatorUserId === buyerUserId) {
      throw new BadRequestException('Creators cannot purchase their own listing.');
    }
    if (listing.listingStatus !== 'PUBLISHED' || !listing.isForSale || listing.supplyRemaining <= 0) {
      throw new BadRequestException('This marketplace asset is not currently available for purchase.');
    }
    if (listing.moderationStatus !== 'APPROVED') {
      throw new ForbiddenException(
        `Listing cannot be purchased while moderation status is ${listing.moderationStatus}.`,
      );
    }

    const asset = WALLET_ASSET_REGISTRY.find((a) => a.id === dto.assetId);
    if (!asset || !asset.enabled) {
      throw new BadRequestException(`Unsupported or disabled settlement asset: ${dto.assetId}`);
    }
    if (asset.symbol !== 'JAP') {
      throw new BadRequestException('JapX Marketplace checkout settles exclusively in verified JAP token.');
    }
    if (asset.id !== listing.paymentAssetId) {
      throw new BadRequestException(
        `Listing settles on ${listing.network} (${listing.paymentAssetId}), received ${dto.assetId}.`,
      );
    }

    const expectedTotalRaw = BigInt(listing.priceJapRaw);
    const paidRaw = BigInt(dto.amountRaw);
    if (paidRaw < expectedTotalRaw) {
      throw new BadRequestException(
        `Insufficient JAP payment: listing requires ${listing.priceJapFormatted} JAP (${expectedTotalRaw} raw), received ${paidRaw}.`,
      );
    }

    // Never trust client balance: verify exact on-chain JAP transfer to seller/escrow wallet
    const verifiedTx = await this.paymentVerifier({
      assetId: asset.id,
      network: asset.network,
      mintOrContractAddress: asset.mintOrContractAddress,
      senderAddress: dto.buyerWalletAddress.trim(),
      recipientAddress: listing.sellerWalletAddress,
      expectedAmountRaw: expectedTotalRaw,
      expectedDecimals: listing.priceJapDecimals,
      signature: dto.transactionSignature.trim(),
    });

    const feeBreakdown = computeCheckoutFeeBreakdown(
      paidRaw,
      listing.royaltyBps,
      DEFAULT_PLATFORM_FEE_BPS,
    );

    const purchaseId = `pur_${crypto.randomUUID()}`;
    const now = new Date().toISOString();

    const purchase: MarketplacePurchaseRecord = {
      id: purchaseId,
      listingId: listing.id,
      listingTitle: listing.title,
      assetType: listing.assetType,
      buyerUserId,
      sellerUserId: listing.creatorUserId,
      buyerWalletAddress: dto.buyerWalletAddress.trim(),
      sellerWalletAddress: listing.sellerWalletAddress,
      assetId: asset.id,
      network: asset.network,
      totalPaidRaw: paidRaw.toString(),
      totalPaidFormatted: formatJapRaw(paidRaw, listing.priceJapDecimals),
      platformFeeRaw: feeBreakdown.platformFeeRaw.toString(),
      platformFeeFormatted: formatJapRaw(feeBreakdown.platformFeeRaw, listing.priceJapDecimals),
      royaltyAmountRaw: feeBreakdown.royaltyAmountRaw.toString(),
      royaltyAmountFormatted: formatJapRaw(feeBreakdown.royaltyAmountRaw, listing.priceJapDecimals),
      sellerPayoutRaw: feeBreakdown.sellerPayoutRaw.toString(),
      sellerPayoutFormatted: formatJapRaw(feeBreakdown.sellerPayoutRaw, listing.priceJapDecimals),
      decimals: listing.priceJapDecimals,
      transactionSignature: verifiedTx.signature,
      idempotencyKey,
      settlementState: 'COMPLETED',
      licenceAccepted: true,
      escrowStatus: listing.isExclusive ? 'HELD' : 'RELEASED',
      createdAt: now,
      completedAt: now,
    };

    const musicInternal = this.repository.getMusicRightsInternal(listing.id);
    const videoInternal = this.repository.getVideoRightsInternal(listing.id);
    const unlockedDownloadKey =
      musicInternal?.lockedMasterKey ??
      videoInternal?.lockedMasterKey ??
      listing.primaryMediaId ??
      null;

    const certificate: LicenceCertificateRecord = {
      id: `lic_${crypto.randomUUID()}`,
      purchaseId,
      listingId: listing.id,
      buyerUserId,
      sellerUserId: listing.creatorUserId,
      licenceType: listing.licenceType,
      licenceDisplayLabel: toReadableLicenceLabel(listing.licenceType),
      certificateCode: `JAPX-${purchaseId.slice(4, 12).toUpperCase()}`,
      territory:
        musicInternal?.territory ??
        listing.photoRights?.territory ??
        videoInternal?.territory ??
        'Worldwide',
      durationTerm:
        musicInternal?.durationTerm ??
        listing.photoRights?.durationTerm ??
        videoInternal?.durationTerm ??
        'Perpetual',
      isExclusive: listing.isExclusive,
      copyrightTransferred: isCopyrightTransferred(listing.licenceType),
      rightsSummary: describeLicenceRights(listing.licenceType),
      assetTitle: listing.title,
      transactionSignature: verifiedTx.signature,
      unlockedDownloadKey,
      issuedAt: now,
    };

    const royaltyRecipients = this.repository.getRoyalties(listing.id);
    const payouts: Array<{
      id: string;
      recipientUserId: string;
      recipientWalletAddress: string;
      payoutRole: 'SELLER' | 'COLLABORATOR' | 'PLATFORM_FEE' | 'ROYALTY';
      amountRaw: string;
    }> = [
      {
        id: `pay_${crypto.randomUUID()}`,
        recipientUserId: listing.creatorUserId,
        recipientWalletAddress: listing.sellerWalletAddress,
        payoutRole: 'SELLER',
        amountRaw: feeBreakdown.sellerPayoutRaw.toString(),
      },
      {
        id: `pay_${crypto.randomUUID()}`,
        recipientUserId: 'platform_treasury',
        recipientWalletAddress:
          process.env.MARKETPLACE_TREASURY_WALLET?.trim() || listing.sellerWalletAddress,
        payoutRole: 'PLATFORM_FEE',
        amountRaw: feeBreakdown.platformFeeRaw.toString(),
      },
    ];

    if (feeBreakdown.royaltyAmountRaw > 0n && royaltyRecipients.length > 0) {
      const totalShareBps = royaltyRecipients.reduce((s, r) => s + r.shareBps, 0);
      for (const rec of royaltyRecipients) {
        const share =
          totalShareBps > 0
            ? (feeBreakdown.royaltyAmountRaw * BigInt(rec.shareBps)) / BigInt(totalShareBps)
            : 0n;
        if (share > 0n) {
          payouts.push({
            id: `pay_${crypto.randomUUID()}`,
            recipientUserId: rec.recipientUserId,
            recipientWalletAddress: rec.recipientWalletAddress,
            payoutRole: 'COLLABORATOR',
            amountRaw: share.toString(),
          });
        }
      }
    }

    const saved = await this.repository.savePurchaseAndLicence({
      purchase,
      certificate,
      paymentId: `pmt_${crypto.randomUUID()}`,
      mintOrContractAddress: asset.mintOrContractAddress,
      blockSlot: verifiedTx.slot,
      escrowId: `esc_${crypto.randomUUID()}`,
      payouts,
    });

    const nextSupply = Math.max(0, listing.supplyRemaining - 1);
    await this.repository.updateListing(listing.id, {
      supplyRemaining: nextSupply,
      hasActivePurchases: true,
      purchasesCount: listing.purchasesCount + 1,
      isForSale: nextSupply > 0 && !listing.isExclusive,
      listingStatus: nextSupply === 0 || listing.isExclusive ? 'SOLD_OUT' : listing.listingStatus,
    });

    return { ...saved, created: true };
  }

  getPurchaseForUser(
    purchaseId: string,
    requesterUserId: string,
  ): { purchase: MarketplacePurchaseRecord; certificate: LicenceCertificateRecord | null } {
    const purchase = this.repository.getPurchaseById(purchaseId);
    if (!purchase) {
      throw new BadRequestException(`Purchase ${purchaseId} not found.`);
    }
    if (purchase.buyerUserId !== requesterUserId && purchase.sellerUserId !== requesterUserId) {
      throw new ForbiddenException('Access denied to purchase settlement record.');
    }
    return {
      purchase,
      certificate: this.repository.getLicenceCertificate(purchase.id),
    };
  }

  releaseEscrow(purchaseId: string, actorUserId: string): MarketplacePurchaseRecord {
    const purchase = this.repository.getPurchaseById(purchaseId);
    if (!purchase) {
      throw new BadRequestException(`Purchase ${purchaseId} not found.`);
    }
    if (purchase.buyerUserId !== actorUserId && purchase.sellerUserId !== actorUserId) {
      throw new ForbiddenException('Unauthorized to update escrow.');
    }
    if (purchase.escrowStatus !== 'HELD') {
      throw new BadRequestException(`Escrow is already ${purchase.escrowStatus}.`);
    }
    return this.repository.updatePurchaseEscrow(purchaseId, 'RELEASED', 'COMPLETED')!;
  }

  openDispute(purchaseId: string, actorUserId: string, reason: string): MarketplacePurchaseRecord {
    const purchase = this.repository.getPurchaseById(purchaseId);
    if (!purchase) {
      throw new BadRequestException(`Purchase ${purchaseId} not found.`);
    }
    if (purchase.buyerUserId !== actorUserId) {
      throw new ForbiddenException('Only the buyer can open a purchase dispute.');
    }
    if (!reason?.trim()) {
      throw new BadRequestException('Dispute reason is required.');
    }
    return this.repository.updatePurchaseEscrow(purchaseId, 'DISPUTED', 'DISPUTED')!;
  }

  private async defaultVerifyJapPayment(input: {
    assetId: string;
    network: string;
    mintOrContractAddress: string | null;
    senderAddress: string;
    recipientAddress: string;
    expectedAmountRaw: bigint;
    expectedDecimals: number;
    signature: string;
  }): Promise<ConfirmedOnChainTip> {
    if (input.assetId === 'sol_jap') {
      return this.solanaJapService.verifyConfirmedJapTransfer({
        signature: input.signature,
        expectedMint: SOLANA_JAP_MINT,
        expectedSenderOwner: input.senderAddress,
        expectedRecipientOwner: input.recipientAddress,
        expectedAmountRaw: input.expectedAmountRaw,
        expectedDecimals: input.expectedDecimals || JAP_DECIMALS,
      });
    }
    if (input.assetId === 'eth_jap') {
      const rpcUrl = process.env.ETHEREUM_RPC_URL ?? 'https://ethereum-rpc.publicnode.com';
      const resp = await fetch(rpcUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          jsonrpc: '2.0',
          id: 1,
          method: 'eth_getTransactionReceipt',
          params: [input.signature],
        }),
      });
      const json = (await resp.json()) as {
        result?: {
          status?: string;
          blockNumber?: string;
          logs?: Array<{ address?: string; topics?: string[]; data?: string }>;
        } | null;
      };
      const receipt = json.result;
      if (!receipt || receipt.status !== '0x1') {
        throw new BadRequestException(`Ethereum JAP payment ${input.signature} is not confirmed.`);
      }
      const transferTopic =
        '0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef';
      const log = (receipt.logs ?? []).find(
        (l) =>
          (l.address ?? '').toLowerCase() === ETHEREUM_JAP_CONTRACT.toLowerCase() &&
          (l.topics?.[0] ?? '').toLowerCase() === transferTopic,
      );
      if (!log || !log.topics || log.topics.length < 3 || !log.data) {
        throw new BadRequestException('No ERC-20 JAP Transfer event found in Ethereum receipt.');
      }
      const fromAddr = '0x' + log.topics[1].slice(-40).toLowerCase();
      const toAddr = '0x' + log.topics[2].slice(-40).toLowerCase();
      const amount = BigInt(log.data);
      if (
        fromAddr !== input.senderAddress.toLowerCase() ||
        toAddr !== input.recipientAddress.toLowerCase()
      ) {
        throw new BadRequestException('On-chain JAP transfer sender/recipient does not match checkout.');
      }
      if (amount < input.expectedAmountRaw) {
        throw new BadRequestException('On-chain JAP payment amount is below listing price.');
      }
      return {
        signature: input.signature,
        slot: receipt.blockNumber ? parseInt(receipt.blockNumber, 16) : 0,
        blockTimeIso: new Date().toISOString(),
        verifiedAmountRaw: amount,
        verifiedDecimals: input.expectedDecimals,
      };
    }
    throw new BadRequestException(`Unsupported JAP checkout asset: ${input.assetId}`);
  }
}

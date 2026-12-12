import { BadRequestException, ConflictException, ForbiddenException, Injectable, NotFoundException } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Observable } from 'rxjs';
import { SOLANA_JAP_MINT } from '../wallet/wallet-assets.registry';
import { SolanaJapService, isValidSolanaAddress } from '../solana/solana-jap.service';
import { BuiltInWebRtcSfuProvider } from './battle-video-sfu.provider';
import { LiveGiftOutboxWorker } from './live-gift-outbox.worker';
import { LiveGiftsRepository } from './live-gifts.repository';
import {
  BattleConnectionState,
  BattleRoomRealtimeEvent,
  BattleSfuMediaSession,
  BattleSfuSignalMessage,
  CreatorBattleInvitationRecord,
  CreatorBattleMode,
  CreatorBattleRoomRecord,
  CreatorBattleTeam,
  LinkedWalletRecord,
  LiveCreatorBattleRecord,
  LiveGiftCatalogEntry,
  LiveGiftGoalRecord,
  LiveGiftSettings,
  LiveGiftTransactionRecord,
  SELF_GIFT_NOT_ALLOWED,
  SelfGiftNotAllowedException,
  SenderIdentityContext,
  VerifiedRealtimeGiftEvent,
  japUnitsToRaw,
} from './live-gifts.types';

export type { VerifiedRealtimeGiftEvent } from './live-gifts.types';

export interface CreateGiftIntentDto {
  giftId: string;
  quantity: number;
  creatorUserId: string;
  creatorDisplayName?: string;
  senderDisplayName?: string;
  senderUserId?: string;
  senderSolanaAddress: string;
  recipientSolanaAddress: string;
  assetId: string;
  assetSymbol: string;
  network: string;
  mintOrContractAddress: string;
  idempotencyKey?: string;
  battleId?: string | null;
}

export interface ConfirmLiveGiftDto {
  intentId?: string;
  giftId: string;
  quantity: number;
  creatorUserId: string;
  creatorDisplayName?: string;
  senderDisplayName?: string;
  senderUserId?: string;
  senderSolanaAddress: string;
  recipientSolanaAddress: string;
  assetId: string;
  assetSymbol: string;
  network: string;
  mintOrContractAddress: string;
  expectedAmountRaw?: string;
  expectedDecimals?: number;
  transactionSignature: string;
  idempotencyKey?: string;
  battleId?: string | null;
}

export interface CreateBattleRoomDto {
  hostLiveId?: string;
  liveId?: string;
  hostDisplayName?: string;
  hostHandle?: string | null;
  hostAvatarUrl?: string | null;
  title?: string;
  mode?: CreatorBattleMode;
  durationSeconds?: number;
  invitedCreators: Array<{
    userId: string;
    displayName: string;
    handle?: string | null;
    avatarUrl?: string | null;
    team?: CreatorBattleTeam | null;
  }>;
}

@Injectable()
export class LiveGiftsService {
  private readonly eventSecret: string;
  private readonly outboxWorker: LiveGiftOutboxWorker;
  private readonly battleSfuProvider: BuiltInWebRtcSfuProvider;
  readonly verifiedEvents$: Observable<VerifiedRealtimeGiftEvent>;
  readonly battleRoomEvents$: Observable<BattleRoomRealtimeEvent>;

  constructor(
    private readonly solanaJapService: SolanaJapService,
    private readonly repository: LiveGiftsRepository,
    outboxWorker?: LiveGiftOutboxWorker,
    battleSfuProvider?: BuiltInWebRtcSfuProvider,
  ) {
    const envSecret = process.env.LIVE_GIFT_EVENT_HMAC_SECRET?.trim() ?? '';
    const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();
    if (!envSecret && nodeEnv === 'production') {
      throw new Error('LIVE_GIFT_EVENT_HMAC_SECRET is required in production.');
    }
    this.eventSecret = envSecret || crypto.randomBytes(32).toString('hex');
    this.outboxWorker = outboxWorker ?? new LiveGiftOutboxWorker(repository);
    this.outboxWorker.registerEventValidator((evt) => this.validateRealtimeEvent(evt));
    this.verifiedEvents$ = this.outboxWorker.verifiedEvents$;
    this.battleSfuProvider = battleSfuProvider ?? new BuiltInWebRtcSfuProvider();
    this.battleRoomEvents$ = this.battleSfuProvider.roomEvents$;
  }

  async getCatalog(includeDisabled = false): Promise<{
    items: LiveGiftCatalogEntry[];
    settings: LiveGiftSettings;
    paymentRule: {
      assetId: 'sol_jap';
      symbol: 'JAP';
      network: 'Solana';
      mintAddress: string;
    };
  }> {
    return {
      items: await this.repository.listCatalog(includeDisabled),
      settings: await this.repository.getSettings(),
      paymentRule: {
        assetId: 'sol_jap',
        symbol: 'JAP',
        network: 'Solana',
        mintAddress: SOLANA_JAP_MINT,
      },
    };
  }

  async updateCatalogItem(
    giftId: string,
    patch: { priceJap?: number; enabled?: boolean; sortOrder?: number; durationMs?: number },
  ): Promise<LiveGiftCatalogEntry> {
    return this.repository.updateCatalogEntry(giftId, patch);
  }

  async updateCommissionSettings(patch: {
    platformFeeBps: number;
    commissionApproved: boolean;
    adminUserId: string;
  }): Promise<LiveGiftSettings> {
    return this.repository.updateSettings(patch);
  }

  private enforceSolanaJapPaymentRule(input: {
    assetId: string;
    assetSymbol: string;
    network: string;
    mintOrContractAddress: string;
    senderSolanaAddress: string;
    recipientSolanaAddress: string;
  }): void {
    if (input.assetId !== 'sol_jap') {
      throw new BadRequestException(
        `Livestream gifts accept Solana $JAP (sol_jap) ONLY. Rejected assetId: ${input.assetId}.`,
      );
    }
    if (input.assetSymbol !== 'JAP') {
      throw new BadRequestException(
        `Livestream gifts accept JAP ONLY. Rejected symbol: ${input.assetSymbol}.`,
      );
    }
    if (input.network !== 'Solana') {
      throw new BadRequestException(
        `Livestream gifts must settle on Solana Mainnet. Rejected network: ${input.network}.`,
      );
    }
    if (input.mintOrContractAddress !== SOLANA_JAP_MINT) {
      throw new BadRequestException(
        `Invalid $JAP mint address. Expected official Solana $JAP mint ${SOLANA_JAP_MINT}.`,
      );
    }
    if (!isValidSolanaAddress(input.senderSolanaAddress)) {
      throw new BadRequestException('Invalid sender Solana wallet address.');
    }
    if (!isValidSolanaAddress(input.recipientSolanaAddress)) {
      throw new BadRequestException('Invalid creator Solana receiving wallet address.');
    }
  }

  private extractSenderIdentity(sender: string | SenderIdentityContext): SenderIdentityContext {
    if (typeof sender === 'string') {
      return { userId: sender.trim() };
    }
    return {
      userId: sender.userId?.trim() ?? '',
      email: sender.email?.trim() || undefined,
      handle: sender.handle?.trim() || undefined,
    };
  }

  private async assertNotSelfGift(
    senderInput: string | SenderIdentityContext,
    params: {
      creatorUserId: string;
      senderSolanaAddress: string;
      recipientSolanaAddress: string;
      registeredCreatorWallet?: string | null;
      forgedSenderUserId?: string;
    },
  ): Promise<SenderIdentityContext> {
    const sender = this.extractSenderIdentity(senderInput);
    const senderUserId = sender.userId;
    const creatorUserId = params.creatorUserId?.trim();
    const senderAddress = params.senderSolanaAddress?.trim();
    const recipientAddress = params.recipientSolanaAddress?.trim();

    if (!senderUserId) {
      throw new BadRequestException('Authenticated sender userId is required.');
    }
    if (!creatorUserId) {
      throw new BadRequestException('creatorUserId is required.');
    }
    if (
      params.forgedSenderUserId?.trim() &&
      params.forgedSenderUserId.trim().toLowerCase() !== senderUserId.toLowerCase()
    ) {
      throw new ForbiddenException(
        'Authenticated sender identity does not match client-supplied senderUserId.',
      );
    }

    if (senderAddress && recipientAddress && senderAddress === recipientAddress) {
      throw new SelfGiftNotAllowedException(
        'Sending wallet address matches the recipient creator Solana wallet.',
      );
    }

    const senderAliases = new Set(await this.repository.resolveUserIdentityAliases(senderUserId));
    if (sender.email) senderAliases.add(sender.email.toLowerCase());
    if (sender.handle) {
      const cleanHandle = sender.handle.toLowerCase();
      senderAliases.add(cleanHandle);
      if (cleanHandle.startsWith('@')) senderAliases.add(cleanHandle.slice(1));
    }

    const creatorAliases = new Set(await this.repository.resolveUserIdentityAliases(creatorUserId));
    for (const alias of senderAliases) {
      if (creatorAliases.has(alias)) {
        throw new SelfGiftNotAllowedException(
          'Creators cannot send live gifts to their own JapX account.',
        );
      }
    }

    const [senderWallets, creatorWallets, senderAddrOwners, recipientAddrOwners] = await Promise.all([
      this.repository.getUserSolanaWallets(senderUserId),
      this.repository.getUserSolanaWallets(creatorUserId),
      this.repository.getWalletOwnerUserIds(senderAddress),
      this.repository.getWalletOwnerUserIds(recipientAddress),
    ]);

    const creatorWalletSet = new Set(creatorWallets);
    if (params.registeredCreatorWallet?.trim()) {
      creatorWalletSet.add(params.registeredCreatorWallet.trim());
    }
    const senderWalletSet = new Set(senderWallets);

    if (senderWalletSet.has(recipientAddress) || creatorWalletSet.has(senderAddress)) {
      throw new SelfGiftNotAllowedException(
        'Sending wallet and recipient creator wallet belong to the same JapX user.',
      );
    }

    const senderOwnerLower = new Set(senderAddrOwners.map((id) => id.toLowerCase()));
    const recipientOwnerLower = new Set(recipientAddrOwners.map((id) => id.toLowerCase()));

    for (const owner of senderOwnerLower) {
      if (creatorAliases.has(owner) || recipientOwnerLower.has(owner)) {
        throw new SelfGiftNotAllowedException(
          'Sending wallet is registered to the recipient creator account.',
        );
      }
    }
    for (const owner of recipientOwnerLower) {
      if (senderAliases.has(owner)) {
        throw new SelfGiftNotAllowedException(
          'Recipient creator wallet is linked to the sending account.',
        );
      }
    }

    return sender;
  }

  async linkUserWallet(
    userId: string,
    solanaAddress: string,
    walletRole: LinkedWalletRecord['walletRole'] = 'LINKED',
  ): Promise<{ record: LinkedWalletRecord; created: boolean }> {
    return this.repository.linkUserWallet(userId, solanaAddress, walletRole);
  }

  async getUserLinkedWallets(userId: string): Promise<string[]> {
    return this.repository.getUserSolanaWallets(userId);
  }

  async createPendingGiftIntent(
    senderInput: string | SenderIdentityContext,
    liveId: string,
    dto: CreateGiftIntentDto,
  ): Promise<{ intent: LiveGiftTransactionRecord; created: boolean }> {
    const sender = this.extractSenderIdentity(senderInput);
    const senderUserId = sender.userId;
    if (!senderUserId) {
      throw new BadRequestException('Authenticated sender userId is required.');
    }
    if (!liveId?.trim()) {
      throw new BadRequestException('liveId is required.');
    }
    if (!Number.isInteger(dto.quantity) || dto.quantity <= 0 || dto.quantity > 100) {
      throw new BadRequestException('Gift quantity must be an integer between 1 and 100.');
    }

    this.enforceSolanaJapPaymentRule(dto);

    const registeredCreatorWallet = await this.repository.getCreatorSolanaWallet(dto.creatorUserId);
    await this.assertNotSelfGift(sender, {
      creatorUserId: dto.creatorUserId,
      senderSolanaAddress: dto.senderSolanaAddress,
      recipientSolanaAddress: dto.recipientSolanaAddress,
      registeredCreatorWallet,
      forgedSenderUserId: dto.senderUserId,
    });

    if (registeredCreatorWallet && registeredCreatorWallet !== dto.recipientSolanaAddress) {
      throw new BadRequestException(
        'Recipient address does not match creator registered Solana wallet.',
      );
    }

    const gift = await this.repository.getGiftById(dto.giftId);
    if (!gift || !gift.enabled) {
      throw new BadRequestException(`Gift ${dto.giftId} is unavailable or disabled.`);
    }

    const mintInfo = await this.solanaJapService.verifyOfficialJapMint(SOLANA_JAP_MINT);
    if (!mintInfo.verified) {
      throw new BadRequestException(
        mintInfo.verificationReason ?? 'Official Solana $JAP mint verification failed.',
      );
    }

    const expectedTotalRaw = japUnitsToRaw(gift.priceJap, dto.quantity, mintInfo.decimals);
    const settings = await this.repository.getSettings();
    const feeBps = settings.commissionApproved ? settings.platformFeeBps : 0;
    const feeRaw = (expectedTotalRaw * BigInt(feeBps)) / 10_000n;
    const creatorNetRaw = expectedTotalRaw - feeRaw;

    const idempotencyKey =
      dto.idempotencyKey?.trim() ||
      `intent:${liveId}:${senderUserId}:${gift.giftId}:${crypto.randomUUID()}`;

    const res = await this.repository.createPendingIntent({
      liveId: liveId.trim(),
      senderUserId: senderUserId.trim(),
      senderDisplayName: dto.senderDisplayName?.trim() || senderUserId.trim(),
      creatorUserId: dto.creatorUserId.trim(),
      creatorDisplayName: dto.creatorDisplayName?.trim() || dto.creatorUserId.trim(),
      senderSolanaAddress: dto.senderSolanaAddress.trim(),
      recipientSolanaAddress: dto.recipientSolanaAddress.trim(),
      giftId: gift.giftId,
      giftName: gift.name,
      quantity: dto.quantity,
      unitPriceJap: gift.priceJap,
      totalPriceJap: gift.priceJap * dto.quantity,
      totalJapRaw: expectedTotalRaw.toString(),
      decimals: mintInfo.decimals,
      platformFeeBps: feeBps,
      platformFeeRaw: feeRaw.toString(),
      creatorNetRaw: creatorNetRaw.toString(),
      mintOrContractAddress: SOLANA_JAP_MINT,
      idempotencyKey,
      battleId: dto.battleId ?? null,
      replayHighlight: gift.priceJap * dto.quantity >= 1000,
    });
    return { intent: res.record, created: res.created };
  }

  async confirmGiftTransfer(
    senderInput: string | SenderIdentityContext,
    liveId: string,
    dto: ConfirmLiveGiftDto,
  ): Promise<{
    transaction: LiveGiftTransactionRecord;
    created: boolean;
    realtimeEvent: VerifiedRealtimeGiftEvent;
  }> {
    const sender = this.extractSenderIdentity(senderInput);
    const senderUserId = sender.userId;
    if (!senderUserId) {
      throw new BadRequestException('Authenticated sender userId is required.');
    }
    if (!liveId?.trim()) {
      throw new BadRequestException('liveId is required.');
    }
    if (!Number.isInteger(dto.quantity) || dto.quantity <= 0 || dto.quantity > 100) {
      throw new BadRequestException('Gift quantity must be an integer between 1 and 100.');
    }
    if (!dto.transactionSignature || dto.transactionSignature.trim().length < 32) {
      throw new BadRequestException('Valid Solana transactionSignature is required.');
    }

    this.enforceSolanaJapPaymentRule(dto);

    const registeredCreatorWallet = await this.repository.getCreatorSolanaWallet(dto.creatorUserId);
    await this.assertNotSelfGift(sender, {
      creatorUserId: dto.creatorUserId,
      senderSolanaAddress: dto.senderSolanaAddress,
      recipientSolanaAddress: dto.recipientSolanaAddress,
      registeredCreatorWallet,
      forgedSenderUserId: dto.senderUserId,
    });

    if (registeredCreatorWallet && registeredCreatorWallet !== dto.recipientSolanaAddress) {
      throw new BadRequestException(
        'Recipient address does not match creator registered Solana wallet.',
      );
    }

    if (dto.intentId) {
      const pending = await this.repository.getTransactionById(dto.intentId);
      if (!pending) {
        throw new NotFoundException(`Pending gift intent not found: ${dto.intentId}`);
      }
      if (pending.status === 'FAILED') {
        throw new ConflictException('Cannot confirm a previously FAILED gift transaction.');
      }
      if (pending.senderUserId.trim().toLowerCase() !== senderUserId.trim().toLowerCase()) {
        throw new ForbiddenException('Gift intent belongs to a different authenticated user.');
      }
      if (
        pending.liveId !== liveId.trim() ||
        pending.creatorUserId !== dto.creatorUserId.trim() ||
        pending.giftId !== dto.giftId ||
        pending.quantity !== dto.quantity ||
        pending.senderSolanaAddress !== dto.senderSolanaAddress.trim() ||
        pending.recipientSolanaAddress !== dto.recipientSolanaAddress.trim() ||
        (dto.battleId !== undefined && (pending.battleId ?? null) !== (dto.battleId ?? null))
      ) {
        throw new ConflictException('Gift intent payload does not match confirmation request.');
      }
      const pendingRegWallet = await this.repository.getCreatorSolanaWallet(pending.creatorUserId);
      if (pendingRegWallet && pendingRegWallet !== pending.recipientSolanaAddress) {
        throw new BadRequestException(
          'Recipient address does not match creator registered Solana wallet.',
        );
      }
      await this.assertNotSelfGift(sender, {
        creatorUserId: pending.creatorUserId,
        senderSolanaAddress: pending.senderSolanaAddress,
        recipientSolanaAddress: pending.recipientSolanaAddress,
        registeredCreatorWallet: pendingRegWallet,
      });
    }

    const gift = await this.repository.getGiftById(dto.giftId);
    if (!gift || !gift.enabled) {
      throw new BadRequestException(`Gift ${dto.giftId} is unavailable or disabled.`);
    }

    // Verify official $JAP mint and real token decimals on-chain
    const mintInfo = await this.solanaJapService.verifyOfficialJapMint(SOLANA_JAP_MINT);
    if (!mintInfo.verified) {
      throw new BadRequestException(
        mintInfo.verificationReason ?? 'Official Solana $JAP mint verification failed.',
      );
    }

    if (dto.expectedDecimals !== undefined && Number(dto.expectedDecimals) !== mintInfo.decimals) {
      throw new BadRequestException(
        `Token decimals mismatch: provided ${dto.expectedDecimals}, verified on-chain mint has ${mintInfo.decimals}.`,
      );
    }

    const expectedTotalRaw = japUnitsToRaw(gift.priceJap, dto.quantity, mintInfo.decimals);
    if (dto.expectedAmountRaw && dto.expectedAmountRaw !== expectedTotalRaw.toString()) {
      throw new BadRequestException(
        `Gift amount mismatch: expected ${expectedTotalRaw.toString()} raw units (${gift.priceJap * dto.quantity} JAP), got ${dto.expectedAmountRaw}.`,
      );
    }

    // Verify confirmed on-chain Solana transfer; fail intent if verification fails
    let confirmedOnChain;
    try {
      confirmedOnChain = await this.solanaJapService.verifyConfirmedSplTransfer({
        signature: dto.transactionSignature.trim(),
        expectedMint: SOLANA_JAP_MINT,
        expectedSenderOwner: dto.senderSolanaAddress.trim(),
        expectedRecipientOwner: dto.recipientSolanaAddress.trim(),
        expectedAmountRaw: expectedTotalRaw,
        expectedDecimals: mintInfo.decimals,
        expectedTokenProgramId: mintInfo.tokenProgramId,
      });
    } catch (err) {
      if (dto.intentId) {
        await this.repository
          .markGiftFailed(
            dto.intentId,
            err instanceof Error ? err.message : 'On-chain Solana verification failed.',
          )
          .catch(() => undefined);
      }
      throw err;
    }

    const settings = await this.repository.getSettings();
    const feeBps = settings.commissionApproved ? settings.platformFeeBps : 0;
    const feeRaw = (expectedTotalRaw * BigInt(feeBps)) / 10_000n;
    const creatorNetRaw = expectedTotalRaw - feeRaw;

    const idempotencyKey =
      dto.idempotencyKey?.trim() || `gift:${liveId}:${dto.transactionSignature.trim()}`;

    const result = await this.repository.confirmGiftTransaction({
      intentId: dto.intentId,
      createIfMissing: {
        liveId: liveId.trim(),
        senderUserId: senderUserId.trim(),
        senderDisplayName: dto.senderDisplayName?.trim() || senderUserId.trim(),
        creatorUserId: dto.creatorUserId.trim(),
        creatorDisplayName: dto.creatorDisplayName?.trim() || dto.creatorUserId.trim(),
        senderSolanaAddress: dto.senderSolanaAddress.trim(),
        recipientSolanaAddress: dto.recipientSolanaAddress.trim(),
        giftId: gift.giftId,
        giftName: gift.name,
        quantity: dto.quantity,
        unitPriceJap: gift.priceJap,
        totalPriceJap: gift.priceJap * dto.quantity,
        totalJapRaw: expectedTotalRaw.toString(),
        decimals: mintInfo.decimals,
        platformFeeBps: feeBps,
        platformFeeRaw: feeRaw.toString(),
        creatorNetRaw: creatorNetRaw.toString(),
        mintOrContractAddress: SOLANA_JAP_MINT,
        idempotencyKey,
        battleId: dto.battleId ?? null,
        replayHighlight: gift.priceJap * dto.quantity >= 1000,
      },
      transactionSignature: dto.transactionSignature.trim(),
      confirmedAt: confirmedOnChain.blockTimeIso,
      gift,
      buildRealtimeEvent: (confirmedTx, resolvedGift) =>
        this.signRealtimeEvent(confirmedTx, resolvedGift),
    });

    const event = result.realtimeEvent ?? this.signRealtimeEvent(result.record, gift);
    if (result.created) {
      await this.outboxWorker.processPendingBatch(10).catch(() => undefined);
      if (result.record.battleId) {
        const updatedRoom = await this.repository
          .getBattleRoomById(result.record.battleId)
          .catch(() => null);
        if (updatedRoom) {
          this.battleSfuProvider.publishRoomEvent({
            battleId: updatedRoom.id,
            eventType: 'SCORE_UPDATED',
            room: updatedRoom,
            recipientUserId: result.record.creatorUserId,
            deltaJap: result.record.totalPriceJap,
          });
        }
      }
    }

    return {
      transaction: result.record,
      created: result.created,
      realtimeEvent: event,
    };
  }

  /**
   * Prevents realtime event spoofing: rejects any client-submitted unverified realtime event
   * that lacks a valid backend HMAC signature or does not map to a CONFIRMED ledger transaction.
   */
  async validateRealtimeEvent(event: VerifiedRealtimeGiftEvent): Promise<boolean> {
    if (!event?.eventId || !event?.transactionId || !event?.serverSignature) return false;
    const tx = await this.repository.getTransactionById(event.transactionId);
    if (!tx || tx.status !== 'CONFIRMED') return false;
    if (
      tx.liveId !== event.liveId ||
      tx.giftId !== event.giftId ||
      tx.quantity !== event.quantity ||
      tx.totalPriceJap !== event.totalPriceJap ||
      tx.senderUserId !== event.senderUserId ||
      tx.creatorUserId !== event.creatorUserId ||
      tx.transactionSignature !== event.transactionSignature ||
      (tx.giftId === 'great_elephant') !== Boolean(event.elephantClubAwarded)
    ) {
      return false;
    }
    const expectedSig = this.computeEventHmac({
      eventId: event.eventId,
      liveId: event.liveId,
      transactionId: event.transactionId,
      txSignature: event.transactionSignature,
      giftId: event.giftId,
      quantity: event.quantity,
      totalPriceJap: event.totalPriceJap,
      senderUserId: event.senderUserId,
      creatorUserId: event.creatorUserId,
      elephantClubAwarded: Boolean(event.elephantClubAwarded),
      serverTimestamp: event.serverTimestamp,
    });
    const actualBuf = Buffer.from(event.serverSignature, 'utf8');
    const expectedBuf = Buffer.from(expectedSig, 'utf8');
    return actualBuf.length === expectedBuf.length && crypto.timingSafeEqual(actualBuf, expectedBuf);
  }

  private signRealtimeEvent(
    tx: LiveGiftTransactionRecord,
    gift: LiveGiftCatalogEntry,
  ): VerifiedRealtimeGiftEvent {
    const serverTimestamp = tx.confirmedAt ?? new Date().toISOString();
    const txSig = tx.transactionSignature ?? '';
    const eventId = `evt_${tx.id}`;
    const elephantClubAwarded = gift.giftId === 'great_elephant';
    return {
      eventId,
      liveId: tx.liveId,
      transactionId: tx.id,
      giftId: tx.giftId,
      giftName: tx.giftName,
      quantity: tx.quantity,
      totalPriceJap: tx.totalPriceJap,
      senderUserId: tx.senderUserId,
      senderDisplayName: tx.senderDisplayName,
      creatorUserId: tx.creatorUserId,
      creatorDisplayName: tx.creatorDisplayName,
      celebrationType: gift.celebrationType,
      durationMs: gift.durationMs,
      elephantClubAwarded,
      transactionSignature: txSig,
      serverTimestamp,
      serverSignature: this.computeEventHmac({
        eventId,
        liveId: tx.liveId,
        transactionId: tx.id,
        txSignature: txSig,
        giftId: tx.giftId,
        quantity: tx.quantity,
        totalPriceJap: tx.totalPriceJap,
        senderUserId: tx.senderUserId,
        creatorUserId: tx.creatorUserId,
        elephantClubAwarded,
        serverTimestamp,
      }),
    };
  }

  private computeEventHmac(payload: {
    eventId: string;
    liveId: string;
    transactionId: string;
    txSignature: string;
    giftId: string;
    quantity: number;
    totalPriceJap: number;
    senderUserId: string;
    creatorUserId: string;
    elephantClubAwarded: boolean;
    serverTimestamp: string;
  }): string {
    const canonical = [
      payload.eventId,
      payload.liveId,
      payload.transactionId,
      payload.txSignature,
      payload.giftId,
      String(payload.quantity),
      String(payload.totalPriceJap),
      payload.senderUserId,
      payload.creatorUserId,
      payload.elephantClubAwarded ? '1' : '0',
      payload.serverTimestamp,
    ].join(':');
    return crypto.createHmac('sha256', this.eventSecret).update(canonical).digest('hex');
  }

  async getLivestreamGiftSummary(liveId: string, creatorUserId?: string) {
    const [gifts, leaderboard, goals, activeBattle, activeBattleRoom] = await Promise.all([
      this.repository.listConfirmedByLive(liveId),
      this.repository.getSupporterLeaderboard(liveId),
      this.repository.listGoalsForLive(liveId),
      this.repository.getActiveBattleForLive(liveId),
      this.repository.getActiveBattleRoomForLive(liveId),
    ]);
    const elephantClubBadge = creatorUserId
      ? await this.repository.getElephantClubBadge(creatorUserId)
      : null;
    const totalJap = gifts.reduce((acc, g) => acc + g.totalPriceJap, 0);
    return {
      liveId,
      totalJap,
      totalGiftsCount: gifts.reduce((acc, g) => acc + g.quantity, 0),
      gifts,
      leaderboard,
      goals,
      activeBattle,
      activeBattleRoom,
      elephantClubBadge,
    };
  }

  async createGoal(
    creatorUserId: string,
    liveId: string,
    input: {
      title: string;
      goalType: 'JAP_TOTAL' | 'GIFT_COUNT';
      targetGiftId?: string | null;
      targetAmount: number;
    },
  ): Promise<LiveGiftGoalRecord> {
    return this.repository.upsertGoal({
      liveId,
      creatorUserId,
      title: input.title,
      goalType: input.goalType,
      targetGiftId: input.targetGiftId,
      targetAmount: input.targetAmount,
    });
  }

  async createBattle(
    liveId: string,
    input: {
      leftCreatorId: string;
      leftCreatorName: string;
      rightCreatorId: string;
      rightCreatorName: string;
      durationSeconds: number;
    },
  ): Promise<LiveCreatorBattleRecord> {
    return this.repository.createBattle({ liveId, ...input });
  }

  async createBattleRoom(
    hostSender: string | SenderIdentityContext,
    dto: CreateBattleRoomDto,
  ): Promise<{ room: CreatorBattleRoomRecord; mediaSession: BattleSfuMediaSession }> {
    const host = this.extractSenderIdentity(hostSender);
    if (!host.userId) {
      throw new BadRequestException('Authenticated host userId is required.');
    }
    const hostAliases = new Set(await this.repository.resolveUserIdentityAliases(host.userId));
    if (host.email) hostAliases.add(host.email.toLowerCase());
    if (host.handle) hostAliases.add(host.handle.toLowerCase());

    for (const inv of dto.invitedCreators ?? []) {
      const invAliases = await this.repository.resolveUserIdentityAliases(inv.userId);
      if (invAliases.some((a) => hostAliases.has(a))) {
        throw new BadRequestException('Host cannot invite their own JapX account to a battle.');
      }
    }

    const room = await this.repository.createBattleRoom({
      hostLiveId: (dto.hostLiveId || dto.liveId || '').trim(),
      hostUserId: host.userId,
      hostDisplayName: dto.hostDisplayName?.trim() || host.handle || host.userId,
      hostHandle: dto.hostHandle ?? host.handle ?? null,
      hostAvatarUrl: dto.hostAvatarUrl ?? null,
      title: dto.title?.trim() || '4-Creator Live Battle',
      mode: dto.mode,
      durationSeconds: dto.durationSeconds,
      invitedCreators: dto.invitedCreators ?? [],
    });

    const mediaSession = await this.battleSfuProvider.issueMediaSession(room, host.userId);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'ROOM_CREATED',
      room,
    });
    return { room, mediaSession };
  }

  async getBattleRoom(battleId: string): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.getBattleRoomById(battleId);
    if (!room) {
      throw new NotFoundException(`Battle room not found: ${battleId}`);
    }
    return room;
  }

  async getActiveBattleRoomForLive(liveId: string): Promise<CreatorBattleRoomRecord | null> {
    return this.repository.getActiveBattleRoomForLive(liveId);
  }

  async listMyBattleInvitations(userId: string): Promise<CreatorBattleInvitationRecord[]> {
    return this.repository.listBattleInvitationsForUser(userId);
  }

  async listBattleHistory(filter: {
    userId?: string;
    liveId?: string;
    limit?: number;
  }): Promise<CreatorBattleRoomRecord[]> {
    return this.repository.listBattleRoomHistory(filter);
  }

  async respondToBattleInvitation(
    battleId: string,
    userId: string,
    accept: boolean,
  ): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.respondToBattleInvitation(battleId, userId, accept);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'INVITATION_RESPONDED',
      room,
    });
    return room;
  }

  async joinBattleRoom(
    battleId: string,
    userId: string,
    liveId?: string,
  ): Promise<{ room: CreatorBattleRoomRecord; mediaSession: BattleSfuMediaSession }> {
    const room = await this.repository.joinOrReconnectBattleRoom(battleId, userId, {
      liveId,
      isReconnect: false,
    });
    const mediaSession = await this.battleSfuProvider.issueMediaSession(room, userId);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'PARTICIPANT_JOINED',
      room,
    });
    return { room, mediaSession };
  }

  async reconnectBattleRoom(
    battleId: string,
    userId: string,
    liveId?: string,
  ): Promise<{ room: CreatorBattleRoomRecord; mediaSession: BattleSfuMediaSession }> {
    const room = await this.repository.joinOrReconnectBattleRoom(battleId, userId, {
      liveId,
      isReconnect: true,
    });
    const mediaSession = await this.battleSfuProvider.issueMediaSession(room, userId);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'PARTICIPANT_RECONNECTED',
      room,
    });
    return { room, mediaSession };
  }

  async leaveBattleRoom(
    battleId: string,
    userId: string,
    disconnected = false,
  ): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.leaveBattleRoom(battleId, userId, disconnected);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'PARTICIPANT_LEFT',
      room,
    });
    return room;
  }

  async startBattleRoom(
    battleId: string,
    hostUserId: string,
    durationSeconds?: number,
  ): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.startBattleRoom(battleId, hostUserId, durationSeconds);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'BATTLE_STARTED',
      room,
    });
    return room;
  }

  async endBattleRoom(
    battleId: string,
    requesterUserId: string,
  ): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.endBattleRoom(battleId, requesterUserId, false);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'BATTLE_ENDED',
      room,
    });
    return room;
  }

  async cancelBattleRoom(
    battleId: string,
    requesterUserId: string,
  ): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.endBattleRoom(battleId, requesterUserId, true);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'BATTLE_CANCELLED',
      room,
    });
    return room;
  }

  async issueBattleMediaSession(
    battleId: string,
    userId: string,
  ): Promise<BattleSfuMediaSession> {
    const room = await this.getBattleRoom(battleId);
    return this.battleSfuProvider.issueMediaSession(room, userId);
  }

  async issueViewerBattleMediaSession(
    battleId: string,
    viewerUserId?: string,
  ): Promise<BattleSfuMediaSession> {
    const room = await this.getBattleRoom(battleId);
    if (typeof this.battleSfuProvider.issueViewerSession === 'function') {
      return this.battleSfuProvider.issueViewerSession(room, viewerUserId ?? '');
    }
    return this.battleSfuProvider.issueMediaSession(room, viewerUserId ?? '');
  }

  async handleLiveKitWebhook(rawBody: Buffer | string, authHeader: string): Promise<Record<string, any>> {
    if (typeof this.battleSfuProvider.verifyWebhook !== 'function') {
      throw new BadRequestException('Webhook verification not supported by current SFU provider.');
    }
    const event = await this.battleSfuProvider.verifyWebhook(rawBody, authHeader);
    if (typeof this.repository.recordLiveKitWebhookEvent === 'function') {
      await this.repository.recordLiveKitWebhookEvent(event);
    }
    return { received: true, eventType: event.event };
  }

  async relayBattleSignal(
    battleId: string,
    fromUserId: string,
    input: {
      toUserId?: string | null;
      signalType: BattleSfuSignalMessage['signalType'];
      payload: Record<string, unknown>;
    },
  ): Promise<BattleSfuSignalMessage> {
    const room = await this.getBattleRoom(battleId);
    return this.battleSfuProvider.relaySignal({
      battleId,
      fromUserId,
      toUserId: input.toUserId,
      signalType: input.signalType,
      payload: input.payload,
      room,
    });
  }

  async updateBattleMediaState(
    battleId: string,
    userId: string,
    patch: {
      audioMuted?: boolean;
      videoEnabled?: boolean;
      connectionState?: BattleConnectionState;
    },
  ): Promise<CreatorBattleRoomRecord> {
    const room = await this.repository.updateParticipantMediaState(battleId, userId, patch);
    this.battleSfuProvider.publishRoomEvent({
      battleId: room.id,
      eventType: 'MEDIA_STATE_UPDATED',
      room,
    });
    return room;
  }

  async getCreatorDashboard(creatorUserId: string) {
    return this.repository.getCreatorDashboard(creatorUserId);
  }

  async getSupporterHistory(senderUserId: string, limit = 100) {
    return this.repository.listSupporterGiftHistory(senderUserId, limit);
  }

  async getReplayHighlights(liveId: string, includeReplayHighlights = true) {
    return this.repository.getReplayHighlights(liveId, includeReplayHighlights);
  }

  async getStagingReadinessHealth(): Promise<{
    status: 'PASS' | 'DEGRADED' | 'BLOCKED';
    environment: string;
    checkedAt: string;
    database: {
      configured: boolean;
      connected: boolean;
      status: 'PASS' | 'BLOCKED' | 'FAIL';
      detail: string;
    };
    migration004: {
      status: 'PASS' | 'BLOCKED' | 'FAIL';
      migration005Applied: boolean;
      migration006Applied: boolean;
      tablesFound: string[];
      missingTables: string[];
      uniqueSignatureIndexPresent: boolean;
      outboxPendingIndexPresent: boolean;
    };
    catalog: {
      status: 'PASS' | 'FAIL';
      totalCount: number;
      enabledCount: number;
      flowerPriceJap: number | null;
      elephantPriceJap: number | null;
      fixedPricesProtected: boolean;
    };
    solana: {
      rpcNetworkMode: 'mainnet-beta' | 'devnet' | 'testnet' | 'custom';
      rpcReachable: boolean;
      mintAddress: string;
      mintVerified: boolean;
      decimalsVerified: boolean;
      decimals: number | null;
      tokenProgramId: string | null;
      mainnetOnlyStrategyRequired: boolean;
      status: 'PASS' | 'BLOCKED' | 'FAIL';
      detail: string;
    };
    hmac: {
      configuredFromEnv: boolean;
      mode: 'ENV_SECRET' | 'EPHEMERAL_FALLBACK';
      status: 'PASS' | 'BLOCKED';
    };
    ledger: {
      status: 'PASS' | 'FAIL';
      consistent: boolean;
      confirmedTransactionsCount: number;
      totalGrossRaw: string;
      totalCreatorNetRaw: string;
      totalPlatformFeeRaw: string;
      inconsistenciesCount: number;
    };
    realtime: {
      status: 'PASS';
      sseEndpoint: string;
      activeSubscribers: number;
    };
  }> {
    const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();
    if (nodeEnv === 'production' && process.env.ALLOW_STAGING_DIAGNOSTICS !== 'true') {
      throw new ForbiddenException(
        'Staging readiness diagnostics endpoint is disabled in production.',
      );
    }

    const dbHealth = await this.repository.verifyDatabaseSchemaAndIntegrity();
    const ledger = await this.repository.checkLedgerConsistency();
    const outboxSummary = await this.repository.listOutboxStatusSummary();
    const catalogItems = await this.repository.listCatalog(true);
    const flower = catalogItems.find((g) => g.giftId === 'jap_blossom');
    const elephant = catalogItems.find((g) => g.giftId === 'great_elephant');

    const rawRpcUrl = (process.env.SOLANA_RPC_URL ?? 'https://api.mainnet-beta.solana.com').toLowerCase();
    const rpcNetworkMode: 'mainnet-beta' | 'devnet' | 'testnet' | 'custom' = rawRpcUrl.includes('devnet')
      ? 'devnet'
      : rawRpcUrl.includes('testnet')
      ? 'testnet'
      : rawRpcUrl.includes('mainnet')
      ? 'mainnet-beta'
      : 'custom';

    let rpcReachable = false;
    let mintVerified = false;
    let decimals: number | null = null;
    let tokenProgramId: string | null = null;
    let solanaDetail = 'Verified on configured Solana RPC.';

    try {
      const mintInfo = await this.solanaJapService.verifyOfficialJapMint(SOLANA_JAP_MINT);
      rpcReachable = true;
      mintVerified = mintInfo.verified;
      decimals = mintInfo.decimals;
      tokenProgramId = mintInfo.tokenProgramId || null;
      if (!mintInfo.verified) {
        solanaDetail = mintInfo.verificationReason ?? 'Mint account not verified on configured RPC.';
      }
    } catch (err) {
      solanaDetail = err instanceof Error ? err.message : 'Solana RPC unreachable.';
    }

    const decimalsVerified =
      mintVerified && decimals !== null && Number.isInteger(decimals) && decimals >= 0 && decimals <= 18;
    const mainnetOnlyStrategyRequired = rpcNetworkMode === 'mainnet-beta' || !mintVerified;

    const hmacConfiguredFromEnv = Boolean(process.env.LIVE_GIFT_EVENT_HMAC_SECRET?.trim());

    const dbStatus: 'PASS' | 'BLOCKED' | 'FAIL' = !dbHealth.databaseConfigured
      ? 'BLOCKED'
      : dbHealth.databaseConnected
      ? 'PASS'
      : 'FAIL';

    const migrationStatus: 'PASS' | 'BLOCKED' | 'FAIL' = !dbHealth.databaseConfigured
      ? 'BLOCKED'
      : dbHealth.migration004Applied
      ? 'PASS'
      : 'FAIL';

    const catalogOk =
      catalogItems.length === 15 &&
      flower?.priceJap === 10 &&
      flower?.isFixedPrice === true &&
      elephant?.priceJap === 500000 &&
      elephant?.isFixedPrice === true;

    const solanaStatus: 'PASS' | 'BLOCKED' | 'FAIL' =
      rpcReachable && mintVerified && decimalsVerified
        ? 'PASS'
        : rpcReachable
        ? 'BLOCKED'
        : 'FAIL';

    const overallStatus: 'PASS' | 'DEGRADED' | 'BLOCKED' =
      dbStatus === 'FAIL' || migrationStatus === 'FAIL' || !catalogOk || !ledger.consistent
        ? 'DEGRADED'
        : dbStatus === 'BLOCKED' ||
          migrationStatus === 'BLOCKED' ||
          solanaStatus !== 'PASS' ||
          !hmacConfiguredFromEnv
        ? 'BLOCKED'
        : 'PASS';

    return {
      status: overallStatus,
      environment: nodeEnv,
      checkedAt: new Date().toISOString(),
      database: {
        configured: dbHealth.databaseConfigured,
        connected: dbHealth.databaseConnected,
        status: dbStatus,
        detail: dbHealth.error ?? (dbHealth.databaseConnected ? 'PostgreSQL connected' : 'Disconnected'),
      },
      migration004: {
        status: migrationStatus,
        migration005Applied: dbHealth.migration005Applied,
        migration006Applied: dbHealth.migration006Applied,
        tablesFound: dbHealth.tablesFound,
        missingTables: dbHealth.missingTables,
        uniqueSignatureIndexPresent: dbHealth.uniqueSignatureIndexPresent,
        outboxPendingIndexPresent: dbHealth.outboxPendingIndexPresent,
      },
      catalog: {
        status: catalogOk ? 'PASS' : 'FAIL',
        totalCount: catalogItems.length,
        enabledCount: catalogItems.filter((g) => g.enabled).length,
        flowerPriceJap: flower?.priceJap ?? null,
        elephantPriceJap: elephant?.priceJap ?? null,
        fixedPricesProtected:
          Boolean(flower?.isFixedPrice) &&
          flower?.priceJap === 10 &&
          Boolean(elephant?.isFixedPrice) &&
          elephant?.priceJap === 500000,
      },
      solana: {
        rpcNetworkMode,
        rpcReachable,
        mintAddress: SOLANA_JAP_MINT,
        mintVerified,
        decimalsVerified,
        decimals,
        tokenProgramId,
        mainnetOnlyStrategyRequired,
        status: solanaStatus,
        detail: solanaDetail,
      },
      hmac: {
        configuredFromEnv: hmacConfiguredFromEnv,
        mode: hmacConfiguredFromEnv ? 'ENV_SECRET' : 'EPHEMERAL_FALLBACK',
        status: hmacConfiguredFromEnv ? 'PASS' : 'BLOCKED',
      },
      ledger: {
        status: ledger.consistent ? 'PASS' : 'FAIL',
        consistent: ledger.consistent,
        confirmedTransactionsCount: ledger.confirmedTransactionsCount,
        totalGrossRaw: ledger.totalGrossRaw,
        totalCreatorNetRaw: ledger.totalCreatorNetRaw,
        totalPlatformFeeRaw: ledger.totalPlatformFeeRaw,
        inconsistenciesCount: ledger.inconsistencies.length,
      },
      realtime: {
        status: 'PASS',
        sseEndpoint: '/livestreams/:liveId/gifts/events',
        activeSubscribers: this.outboxWorker.hasObservedSubscribers() ? 1 : 0,
        outbox: outboxSummary,
      },
    } as any;
  }
}

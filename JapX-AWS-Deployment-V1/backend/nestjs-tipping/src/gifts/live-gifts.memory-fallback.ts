import {
  BadRequestException,
  ConflictException,
  NotFoundException,
} from '@nestjs/common';
import * as crypto from 'node:crypto';
import {
  CreatorBattleGiftAttributionRecord,
  CreatorBattleRoomRecord,
  CreatorGiftBalanceRecord,
  CreatorGiftEarningRecord,
  ElephantClubBadgeRecord,
  GiftMilestoneRecord,
  INITIAL_LIVE_GIFT_CATALOG,
  LinkedWalletRecord,
  LiveCreatorBattleRecord,
  LiveGiftCatalogEntry,
  LiveGiftGoalRecord,
  LiveGiftOutboxRecord,
  LiveGiftReplayHighlightRecord,
  LiveGiftSettings,
  LiveGiftTransactionRecord,
  SupporterGiftTotalRecord,
  SupporterLeaderboardEntry,
  VerifiedRealtimeGiftEvent,
  resolveSupporterRank,
} from './live-gifts.types';
import type { CreatePendingGiftInput } from './live-gifts.repository';

/**
 * Strictly non-production unit-test fallback store used ONLY when DATABASE_URL is absent
 * outside production (e.g. local Solana RPC / controller unit tests in sandboxes without PostgreSQL).
 * Production and staging PostgreSQL runs execute 100% SQL transactions against pg.Pool.
 */
export class EphemeralMemoryGiftStore {
  readonly catalog = new Map<string, LiveGiftCatalogEntry>();
  settings: LiveGiftSettings = {
    platformFeeBps: Number(process.env.LIVE_GIFT_PLATFORM_FEE_BPS ?? 0) || 0,
    commissionApproved: process.env.LIVE_GIFT_COMMISSION_APPROVED === 'true',
    updatedByAdmin: null,
    updatedAt: new Date().toISOString(),
  };
  readonly transactions = new Map<string, LiveGiftTransactionRecord>();
  readonly signatureIndex = new Map<string, string>();
  readonly idempotencyIndex = new Map<string, string>();
  readonly earnings = new Map<string, CreatorGiftEarningRecord>();
  readonly creatorBalances = new Map<string, CreatorGiftBalanceRecord>();
  readonly supporterTotals = new Map<string, SupporterGiftTotalRecord>();
  readonly milestones = new Map<string, Set<string>>();
  readonly replayHighlights = new Map<string, LiveGiftReplayHighlightRecord>();
  readonly realtimeEvents = new Map<string, VerifiedRealtimeGiftEvent>();
  readonly outbox = new Map<string, LiveGiftOutboxRecord>();
  readonly goals = new Map<string, LiveGiftGoalRecord>();
  readonly battles = new Map<string, LiveCreatorBattleRecord>();
  readonly elephantClubBadges = new Map<string, ElephantClubBadgeRecord>();
  readonly creatorWallets = new Map<string, { solanaAddress?: string }>();
  readonly linkedWallets = new Map<string, LinkedWalletRecord[]>();
  readonly battleRooms = new Map<string, CreatorBattleRoomRecord>();
  readonly battleGiftAttributions = new Map<string, CreatorBattleGiftAttributionRecord>();

  constructor() {
    for (const item of INITIAL_LIVE_GIFT_CATALOG) {
      this.catalog.set(item.giftId, {
        ...item,
        celebrationConfig: { ...item.celebrationConfig },
      });
    }
  }

  listCatalog(includeDisabled = false): LiveGiftCatalogEntry[] {
    return [...this.catalog.values()]
      .filter((item) => includeDisabled || item.enabled)
      .sort((a, b) => a.sortOrder - b.sortOrder);
  }

  updateCatalogEntry(
    giftId: string,
    patch: { priceJap?: number; enabled?: boolean; sortOrder?: number; durationMs?: number },
  ): LiveGiftCatalogEntry {
    const existing = this.catalog.get(giftId);
    if (!existing) {
      throw new NotFoundException(`Gift not found: ${giftId}`);
    }
    if (patch.priceJap !== undefined) {
      if (existing.isFixedPrice && patch.priceJap !== existing.priceJap) {
        throw new BadRequestException(
          `${existing.name} price (${existing.priceJap} JAP) is fixed by protocol configuration and cannot be modified.`,
        );
      }
      if (!Number.isInteger(patch.priceJap) || patch.priceJap <= 0) {
        throw new BadRequestException('Gift priceJap must be a positive integer.');
      }
    }
    const updated: LiveGiftCatalogEntry = {
      ...existing,
      priceJap: patch.priceJap ?? existing.priceJap,
      enabled: patch.enabled ?? existing.enabled,
      sortOrder: patch.sortOrder ?? existing.sortOrder,
      durationMs: patch.durationMs ?? existing.durationMs,
    };
    this.catalog.set(giftId, updated);
    return updated;
  }

  updateSettings(patch: {
    platformFeeBps: number;
    commissionApproved: boolean;
    adminUserId: string;
  }): LiveGiftSettings {
    if (!Number.isInteger(patch.platformFeeBps) || patch.platformFeeBps < 0 || patch.platformFeeBps > 5000) {
      throw new BadRequestException('platformFeeBps must be between 0 and 5000 (0%-50%).');
    }
    this.settings = {
      platformFeeBps: patch.platformFeeBps,
      commissionApproved: patch.commissionApproved,
      updatedByAdmin: patch.adminUserId,
      updatedAt: new Date().toISOString(),
    };
    return { ...this.settings };
  }

  createPendingIntent(input: CreatePendingGiftInput): {
    record: LiveGiftTransactionRecord;
    created: boolean;
  } {
    const existingId = this.idempotencyIndex.get(input.idempotencyKey);
    if (existingId) {
      const existing = this.transactions.get(existingId)!;
      if (
        existing.giftId !== input.giftId ||
        existing.totalJapRaw !== input.totalJapRaw ||
        existing.recipientSolanaAddress !== input.recipientSolanaAddress
      ) {
        throw new ConflictException('Idempotency key reused with conflicting gift payload.');
      }
      return { record: existing, created: false };
    }

    const record: LiveGiftTransactionRecord = {
      id: `gift_${crypto.randomUUID()}`,
      liveId: input.liveId,
      senderUserId: input.senderUserId,
      senderDisplayName: input.senderDisplayName,
      creatorUserId: input.creatorUserId,
      creatorDisplayName: input.creatorDisplayName,
      senderSolanaAddress: input.senderSolanaAddress,
      recipientSolanaAddress: input.recipientSolanaAddress,
      giftId: input.giftId,
      giftName: input.giftName,
      quantity: input.quantity,
      unitPriceJap: input.unitPriceJap,
      totalPriceJap: input.totalPriceJap,
      totalJapRaw: input.totalJapRaw,
      decimals: input.decimals,
      platformFeeBps: input.platformFeeBps,
      platformFeeRaw: input.platformFeeRaw,
      creatorNetRaw: input.creatorNetRaw,
      assetId: 'sol_jap',
      mintOrContractAddress: input.mintOrContractAddress,
      transactionSignature: null,
      idempotencyKey: input.idempotencyKey,
      status: 'PENDING',
      failureReason: null,
      battleId: input.battleId,
      replayHighlight: input.replayHighlight,
      createdAt: new Date().toISOString(),
      confirmedAt: null,
    };

    this.transactions.set(record.id, record);
    this.idempotencyIndex.set(record.idempotencyKey, record.id);
    return { record, created: true };
  }

  confirmGiftTransaction(params: {
    intentId?: string;
    createIfMissing?: CreatePendingGiftInput;
    transactionSignature: string;
    confirmedAt: string;
    gift?: LiveGiftCatalogEntry;
    buildRealtimeEvent?: (
      confirmedTx: LiveGiftTransactionRecord,
      gift: LiveGiftCatalogEntry,
    ) => VerifiedRealtimeGiftEvent;
  }): {
    record: LiveGiftTransactionRecord;
    created: boolean;
    realtimeEvent?: VerifiedRealtimeGiftEvent;
  } {
    const sig = params.transactionSignature.trim();
    const existingSigTxId = this.signatureIndex.get(sig);
    if (existingSigTxId) {
      const existing = this.transactions.get(existingSigTxId)!;
      if (params.intentId && existing.id === params.intentId && existing.status === 'CONFIRMED') {
        return {
          record: existing,
          created: false,
          realtimeEvent: this.realtimeEvents.get(existing.id),
        };
      }
      if (
        params.createIfMissing &&
        existing.idempotencyKey === params.createIfMissing.idempotencyKey &&
        existing.liveId === params.createIfMissing.liveId &&
        existing.totalJapRaw === params.createIfMissing.totalJapRaw
      ) {
        return {
          record: existing,
          created: false,
          realtimeEvent: this.realtimeEvents.get(existing.id),
        };
      }
      throw new ConflictException(
        `Duplicate transactionSignature rejected: ${sig} has already been credited.`,
      );
    }

    let target: LiveGiftTransactionRecord | undefined;
    if (params.intentId) {
      target = this.transactions.get(params.intentId);
      if (!target) {
        throw new NotFoundException(`Pending gift intent not found: ${params.intentId}`);
      }
      if (target.status === 'FAILED') {
        throw new ConflictException('Cannot confirm a previously FAILED gift transaction.');
      }
      if (target.status === 'CONFIRMED') {
        if (target.transactionSignature !== sig) {
          throw new ConflictException('Intent already confirmed with a different signature.');
        }
        return { record: target, created: false, realtimeEvent: this.realtimeEvents.get(target.id) };
      }
      if (params.createIfMissing) {
        const c = params.createIfMissing;
        if (
          target.liveId !== c.liveId ||
          target.creatorUserId !== c.creatorUserId ||
          target.senderUserId.trim().toLowerCase() !== c.senderUserId.trim().toLowerCase() ||
          target.senderSolanaAddress !== c.senderSolanaAddress ||
          target.recipientSolanaAddress !== c.recipientSolanaAddress ||
          target.giftId !== c.giftId ||
          target.quantity !== c.quantity
        ) {
          throw new ConflictException('Gift intent payload does not match confirmation request.');
        }
      }
    } else if (params.createIfMissing) {
      const existingByIdem = this.idempotencyIndex.get(params.createIfMissing.idempotencyKey);
      if (existingByIdem) {
        const existing = this.transactions.get(existingByIdem)!;
        if (existing.status === 'CONFIRMED') {
          if (existing.transactionSignature !== sig) {
            throw new ConflictException('Idempotency key already confirmed with another signature.');
          }
          return {
            record: existing,
            created: false,
            realtimeEvent: this.realtimeEvents.get(existing.id),
          };
        }
        if (
          existing.totalJapRaw !== params.createIfMissing.totalJapRaw ||
          existing.recipientSolanaAddress !== params.createIfMissing.recipientSolanaAddress ||
          existing.giftId !== params.createIfMissing.giftId
        ) {
          throw new ConflictException('Idempotency key reused with mismatched gift payload.');
        }
        target = existing;
      } else {
        target = this.createPendingIntent(params.createIfMissing).record;
      }
    }

    if (!target) {
      throw new BadRequestException('Gift intent or payload is required for confirmation.');
    }

    const confirmed: LiveGiftTransactionRecord = {
      ...target,
      transactionSignature: sig,
      status: 'CONFIRMED',
      failureReason: null,
      confirmedAt: params.confirmedAt,
    };

    const gift = params.gift ?? this.catalog.get(confirmed.giftId);
    const rtEvent =
      params.buildRealtimeEvent && gift ? params.buildRealtimeEvent(confirmed, gift) : undefined;

    this.transactions.set(confirmed.id, confirmed);
    this.signatureIndex.set(sig, confirmed.id);
    this.applyConfirmedSideEffects(confirmed, gift, rtEvent);

    return { record: confirmed, created: true, realtimeEvent: rtEvent };
  }

  private applyConfirmedSideEffects(
    tx: LiveGiftTransactionRecord,
    gift: LiveGiftCatalogEntry | undefined,
    rtEvent: VerifiedRealtimeGiftEvent | undefined,
  ): void {
    const earning: CreatorGiftEarningRecord = {
      id: `earn_${crypto.randomUUID()}`,
      giftTransactionId: tx.id,
      liveId: tx.liveId,
      creatorUserId: tx.creatorUserId,
      senderUserId: tx.senderUserId,
      giftId: tx.giftId,
      quantity: tx.quantity,
      grossJap: tx.totalPriceJap,
      grossRaw: tx.totalJapRaw,
      platformFeeBps: tx.platformFeeBps,
      platformFeeRaw: tx.platformFeeRaw,
      creatorNetRaw: tx.creatorNetRaw,
      decimals: tx.decimals,
      transactionSignature: tx.transactionSignature!,
      createdAt: tx.confirmedAt ?? new Date().toISOString(),
    };
    this.earnings.set(tx.id, earning);

    const prevBal = this.creatorBalances.get(tx.creatorUserId) ?? {
      creatorUserId: tx.creatorUserId,
      totalConfirmedGifts: 0,
      totalGrossJap: 0,
      totalGrossRaw: '0',
      totalPlatformFeeRaw: '0',
      totalCreatorNetRaw: '0',
      lastTransactionId: null,
      updatedAt: new Date().toISOString(),
    };
    const nextGrossJap = prevBal.totalGrossJap + tx.totalPriceJap;
    this.creatorBalances.set(tx.creatorUserId, {
      creatorUserId: tx.creatorUserId,
      totalConfirmedGifts: prevBal.totalConfirmedGifts + tx.quantity,
      totalGrossJap: nextGrossJap,
      totalGrossRaw: (BigInt(prevBal.totalGrossRaw) + BigInt(tx.totalJapRaw)).toString(),
      totalPlatformFeeRaw: (BigInt(prevBal.totalPlatformFeeRaw) + BigInt(tx.platformFeeRaw)).toString(),
      totalCreatorNetRaw: (BigInt(prevBal.totalCreatorNetRaw) + BigInt(tx.creatorNetRaw)).toString(),
      lastTransactionId: tx.id,
      updatedAt: new Date().toISOString(),
    });

    const prevSup = this.supporterTotals.get(tx.senderUserId);
    const nextLifetimeJap = (prevSup?.lifetimeJap ?? 0) + tx.totalPriceJap;
    const nextLifetimeRaw = ((prevSup ? BigInt(prevSup.lifetimeRaw) : 0n) + BigInt(tx.totalJapRaw)).toString();
    this.supporterTotals.set(tx.senderUserId, {
      senderUserId: tx.senderUserId,
      senderDisplayName: tx.senderDisplayName || prevSup?.senderDisplayName || tx.senderUserId,
      lifetimeJap: nextLifetimeJap,
      lifetimeRaw: nextLifetimeRaw,
      totalGiftsCount: (prevSup?.totalGiftsCount ?? 0) + tx.quantity,
      supporterRank: resolveSupporterRank(nextLifetimeJap),
      lastGiftedAt: new Date().toISOString(),
    });

    const achieved = this.milestones.get(tx.creatorUserId) ?? new Set<string>();
    for (const [id, threshold] of [
      ['ms_100', 100],
      ['ms_1000', 1000],
      ['ms_10000', 10000],
      ['ms_100000', 100000],
      ['ms_500000', 500000],
    ] as const) {
      if (nextGrossJap >= threshold) achieved.add(id);
    }
    this.milestones.set(tx.creatorUserId, achieved);

    for (const [goalId, goal] of this.goals.entries()) {
      if (goal.liveId !== tx.liveId || goal.status === 'COMPLETED') continue;
      const increment =
        goal.goalType === 'JAP_TOTAL'
          ? tx.totalPriceJap
          : !goal.targetGiftId || goal.targetGiftId === tx.giftId
          ? tx.quantity
          : 0;
      if (increment > 0) {
        const nextAmount = goal.currentAmount + increment;
        this.goals.set(goalId, {
          ...goal,
          currentAmount: nextAmount,
          status: nextAmount >= goal.targetAmount ? 'COMPLETED' : 'ACTIVE',
          updatedAt: new Date().toISOString(),
        });
      }
    }

    const nowMs = Date.now();
    for (const [battleId, battle] of this.battles.entries()) {
      if (battle.liveId !== tx.liveId || battle.status !== 'ACTIVE') continue;
      const startMs = Date.parse(battle.startsAt);
      const endMs = Date.parse(battle.endsAt);
      if (nowMs < startMs || nowMs > endMs) continue;
      if (tx.creatorUserId === battle.leftCreatorId) {
        this.battles.set(battleId, { ...battle, leftScoreJap: battle.leftScoreJap + tx.totalPriceJap });
      } else if (tx.creatorUserId === battle.rightCreatorId) {
        this.battles.set(battleId, { ...battle, rightScoreJap: battle.rightScoreJap + tx.totalPriceJap });
      }
    }

    if (tx.battleId && !this.battleGiftAttributions.has(tx.id)) {
      const room = this.battleRooms.get(tx.battleId);
      if (room && room.status === 'ACTIVE') {
        const startMs = room.startsAt ? Date.parse(room.startsAt) : 0;
        const endMs = room.endsAt ? Date.parse(room.endsAt) : Number.MAX_SAFE_INTEGER;
        if (nowMs >= startMs && nowMs <= endMs) {
          const participantIdx = room.participants.findIndex(
            (p) =>
              p.userId === tx.creatorUserId &&
              (p.status === 'ACCEPTED' || p.status === 'JOINED' || p.status === 'DISCONNECTED'),
          );
          if (participantIdx >= 0) {
            const targetP = room.participants[participantIdx];
            const nextParticipants = room.participants.map((p, idx) =>
              idx === participantIdx
                ? {
                    ...p,
                    scoreJap: p.scoreJap + tx.totalPriceJap,
                    scoreRaw: (BigInt(p.scoreRaw) + BigInt(tx.totalJapRaw)).toString(),
                    giftsCount: p.giftsCount + 1,
                    updatedAt: new Date(nowMs).toISOString(),
                  }
                : p,
            );
            const alpha = nextParticipants
              .filter((p) => p.team === 'ALPHA')
              .reduce((s, p) => s + p.scoreJap, 0);
            const beta = nextParticipants
              .filter((p) => p.team === 'BETA')
              .reduce((s, p) => s + p.scoreJap, 0);
            const pot = nextParticipants.reduce((s, p) => s + p.scoreJap, 0);
            this.battleRooms.set(room.id, {
              ...room,
              participants: nextParticipants,
              teamAlphaScoreJap: alpha,
              teamBetaScoreJap: beta,
              totalPotJap: pot,
              updatedAt: new Date(nowMs).toISOString(),
            });
            this.battleGiftAttributions.set(tx.id, {
              giftTransactionId: tx.id,
              battleId: room.id,
              recipientUserId: targetP.userId,
              recipientSlotIndex: targetP.slotIndex,
              senderUserId: tx.senderUserId,
              amountJap: tx.totalPriceJap,
              amountRaw: tx.totalJapRaw,
              createdAt: new Date(nowMs).toISOString(),
            });
          }
        }
      }
    }

    if (tx.giftId === 'great_elephant') {
      const awardedAt = new Date();
      const expiresAt = new Date(awardedAt.getTime() + 7 * 24 * 60 * 60 * 1000);
      this.elephantClubBadges.set(tx.creatorUserId, {
        creatorUserId: tx.creatorUserId,
        awardedBySenderId: tx.senderUserId,
        awardedBySenderName: tx.senderDisplayName,
        giftTransactionId: tx.id,
        awardedAt: awardedAt.toISOString(),
        expiresAt: expiresAt.toISOString(),
      });
    }

    if (tx.replayHighlight || tx.totalPriceJap >= 1000) {
      this.replayHighlights.set(tx.id, {
        id: `replay_${crypto.randomUUID()}`,
        liveId: tx.liveId,
        giftTransactionId: tx.id,
        senderUserId: tx.senderUserId,
        senderDisplayName: tx.senderDisplayName,
        creatorUserId: tx.creatorUserId,
        giftId: tx.giftId,
        giftName: tx.giftName,
        totalPriceJap: tx.totalPriceJap,
        celebrationType: gift?.celebrationType ?? 'SPARKLE_BURST',
        durationMs: gift?.durationMs ?? 3000,
        createdAt: tx.confirmedAt ?? new Date().toISOString(),
      });
    }

    if (rtEvent) {
      this.realtimeEvents.set(tx.id, rtEvent);
      const nowIso = new Date().toISOString();
      const outboxRec: LiveGiftOutboxRecord = {
        id: `outbox_${crypto.randomUUID()}`,
        eventId: rtEvent.eventId,
        aggregateType: 'LIVE_GIFT',
        aggregateId: tx.id,
        liveId: tx.liveId,
        topic: `livestreams/${tx.liveId}/gifts/events`,
        payload: rtEvent,
        status: 'PENDING',
        attempts: 0,
        maxAttempts: 10,
        nextAttemptAt: nowIso,
        lockedBy: null,
        lockedAt: null,
        lastError: null,
        deliveredAt: null,
        createdAt: nowIso,
        updatedAt: nowIso,
      };
      this.outbox.set(outboxRec.id, outboxRec);
    }
  }

  getSupporterLeaderboard(liveId?: string): SupporterLeaderboardEntry[] {
    const scopedBySender = new Map<string, { name: string; totalJap: number; giftCount: number }>();
    for (const tx of this.transactions.values()) {
      if (tx.status !== 'CONFIRMED') continue;
      if (liveId && tx.liveId !== liveId) continue;
      const prev = scopedBySender.get(tx.senderUserId) ?? {
        name: tx.senderDisplayName,
        totalJap: 0,
        giftCount: 0,
      };
      scopedBySender.set(tx.senderUserId, {
        name: tx.senderDisplayName || prev.name,
        totalJap: prev.totalJap + tx.totalPriceJap,
        giftCount: prev.giftCount + tx.quantity,
      });
    }
    const sorted = [...scopedBySender.entries()]
      .map(([senderUserId, info]) => {
        const lifetime = this.supporterTotals.get(senderUserId)?.lifetimeJap ?? info.totalJap;
        return {
          senderUserId,
          senderDisplayName: info.name,
          totalJap: info.totalJap,
          giftCount: info.giftCount,
          rank: resolveSupporterRank(lifetime),
          isTopSupporter: false,
        };
      })
      .sort((a, b) => b.totalJap - a.totalJap);
    if (sorted.length > 0) sorted[0].isTopSupporter = true;
    return sorted;
  }

  getCreatorMilestones(totalGrossJap: number): GiftMilestoneRecord[] {
    return [
      { id: 'ms_100', title: 'Rising Star (100 JAP)', thresholdJap: 100, achieved: totalGrossJap >= 100 },
      { id: 'ms_1000', title: 'Heart Circle (1,000 JAP)', thresholdJap: 1000, achieved: totalGrossJap >= 1000 },
      { id: 'ms_10000', title: 'Ocean Stage (10,000 JAP)', thresholdJap: 10000, achieved: totalGrossJap >= 10000 },
      { id: 'ms_100000', title: 'Cosmic Monarch (100,000 JAP)', thresholdJap: 100000, achieved: totalGrossJap >= 100000 },
      { id: 'ms_500000', title: 'Elephant Sovereign (500,000 JAP)', thresholdJap: 500000, achieved: totalGrossJap >= 500000 },
    ];
  }
}

import { Injectable, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Subject } from 'rxjs';
import { LiveGiftsRepository } from './live-gifts.repository';
import { LiveGiftOutboxRecord, VerifiedRealtimeGiftEvent } from './live-gifts.types';

export type OutboxTransportHandler = (event: VerifiedRealtimeGiftEvent) => Promise<void> | void;
export type OutboxEventValidator = (event: VerifiedRealtimeGiftEvent) => Promise<boolean> | boolean;

@Injectable()
export class LiveGiftOutboxWorker implements OnModuleInit, OnModuleDestroy {
  private readonly workerId = `gift_outbox_${process.pid}_${crypto.randomUUID().slice(0, 8)}`;
  private readonly verifiedEventsSubject = new Subject<VerifiedRealtimeGiftEvent>();
  readonly verifiedEvents$ = this.verifiedEventsSubject.asObservable();

  private readonly deliveredEventIds = new Set<string>();
  private transportHandler: OutboxTransportHandler | null = null;
  private eventValidator: OutboxEventValidator | null = null;
  private pollTimer: ReturnType<typeof setInterval> | null = null;
  private isProcessing = false;

  constructor(private readonly repository: LiveGiftsRepository) {}

  onModuleInit(): void {
    const enablePolling =
      process.env.LIVE_GIFT_OUTBOX_POLLING === 'true' ||
      (this.repository.hasDatabasePool() && process.env.LIVE_GIFT_OUTBOX_POLLING !== 'false');
    if (enablePolling) {
      const intervalMs = Math.max(100, Number(process.env.LIVE_GIFT_OUTBOX_POLL_MS ?? 500) || 500);
      this.startPolling(intervalMs);
    }
  }

  onModuleDestroy(): void {
    this.stopPolling();
  }

  hasObservedSubscribers(): boolean {
    return this.verifiedEventsSubject.observed;
  }

  registerTransportHandler(handler: OutboxTransportHandler | null): void {
    this.transportHandler = handler;
  }

  registerEventValidator(validator: OutboxEventValidator | null): void {
    this.eventValidator = validator;
  }

  startPolling(intervalMs = 500): void {
    if (this.pollTimer) return;
    this.pollTimer = setInterval(() => {
      void this.processPendingBatch().catch(() => undefined);
    }, intervalMs);
    if (typeof (this.pollTimer as { unref?: () => void }).unref === 'function') {
      (this.pollTimer as { unref: () => void }).unref();
    }
  }

  stopPolling(): void {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  async processPendingBatch(batchSize = 25): Promise<{
    claimed: number;
    delivered: number;
    failed: number;
  }> {
    if (this.isProcessing) {
      return { claimed: 0, delivered: 0, failed: 0 };
    }
    this.isProcessing = true;
    let claimed = 0;
    let delivered = 0;
    let failed = 0;

    try {
      const batch = await this.repository.claimPendingOutboxBatch(this.workerId, batchSize);
      claimed = batch.length;

      for (const item of batch) {
        const ok = await this.deliverSingleRecord(item);
        if (ok) delivered += 1;
        else failed += 1;
      }
      return { claimed, delivered, failed };
    } finally {
      this.isProcessing = false;
    }
  }

  private async deliverSingleRecord(item: LiveGiftOutboxRecord): Promise<boolean> {
    try {
      const event = item.payload;
      if (!event?.eventId || !event?.serverSignature || !event?.transactionSignature) {
        await this.repository.markOutboxRetryOrDeadLetter(
          item.id,
          item.maxAttempts,
          item.maxAttempts,
          'Malformed realtime event payload in outbox.',
          0,
        );
        return false;
      }

      if (this.eventValidator) {
        const valid = await this.eventValidator(event);
        if (!valid) {
          await this.repository.markOutboxRetryOrDeadLetter(
            item.id,
            item.maxAttempts,
            item.maxAttempts,
            'Rejected realtime event failing HMAC/ledger verification.',
            0,
          );
          return false;
        }
      }

      if (!this.deliveredEventIds.has(event.eventId)) {
        if (this.transportHandler) {
          await this.transportHandler(event);
        }
        this.verifiedEventsSubject.next(event);
        this.rememberDeliveredEventId(event.eventId);
      }

      await this.repository.markOutboxDelivered(item.id);
      return true;
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Outbox delivery failed.';
      const backoffMs = Math.min(60_000, 1000 * 2 ** Math.max(0, item.attempts - 1));
      await this.repository.markOutboxRetryOrDeadLetter(
        item.id,
        item.attempts,
        item.maxAttempts,
        msg,
        backoffMs,
      );
      return false;
    }
  }

  private rememberDeliveredEventId(eventId: string): void {
    this.deliveredEventIds.add(eventId);
    if (this.deliveredEventIds.size > 10_000) {
      const oldest = this.deliveredEventIds.values().next().value;
      if (oldest) this.deliveredEventIds.delete(oldest);
    }
  }
}

import { BadRequestException, ForbiddenException, Injectable, UnauthorizedException } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Observable, Subject } from 'rxjs';
import { AccessToken, WebhookReceiver } from 'livekit-server-sdk';
import {
  BattleRoomRealtimeEvent,
  BattleSfuIceServerConfig,
  BattleSfuMediaSession,
  BattleSfuSignalMessage,
  CreatorBattleRoomRecord,
} from './live-gifts.types';

export interface BattleVideoSfuProvider {
  readonly providerName: string;
  readonly roomEvents$: Observable<BattleRoomRealtimeEvent>;
  issueMediaSession(
    room: CreatorBattleRoomRecord,
    participantUserId: string,
  ): Promise<BattleSfuMediaSession>;
  issueViewerSession?(
    room: CreatorBattleRoomRecord,
    viewerUserId: string,
  ): Promise<BattleSfuMediaSession>;
  relaySignal(input: {
    battleId: string;
    fromUserId: string;
    toUserId?: string | null;
    signalType: BattleSfuSignalMessage['signalType'];
    payload: Record<string, unknown>;
    room: CreatorBattleRoomRecord;
  }): Promise<BattleSfuSignalMessage>;
  publishRoomEvent(
    event: Omit<BattleRoomRealtimeEvent, 'eventId' | 'serverTimestamp'>,
  ): BattleRoomRealtimeEvent;
  verifyParticipantToken(token: string, battleId: string, userId: string): boolean;
  verifyWebhook?(rawBody: Buffer | string, authHeader: string): Promise<Record<string, any>>;
}

@Injectable()
export class LiveKitBattleSfuProvider implements BattleVideoSfuProvider {
  readonly providerName: string = 'LIVEKIT';
  private readonly roomEventSubject = new Subject<BattleRoomRealtimeEvent>();
  readonly roomEvents$: Observable<BattleRoomRealtimeEvent> =
    this.roomEventSubject.asObservable();

  private readonly livekitUrl: string;
  private readonly apiKey: string;
  private readonly apiSecret: string;
  private readonly tokenTtlSeconds: number;
  private readonly viewerTokenTtlSeconds: number;
  private readonly webhookReceiver: WebhookReceiver | null;
  private readonly recentSignalsByBattle = new Map<string, BattleSfuSignalMessage[]>();
  private readonly rateLimitMap = new Map<string, number[]>(); // sliding window rate limiter

  constructor() {
    this.livekitUrl = process.env.LIVEKIT_URL?.trim() || 'wss://japx-a04kek1l.livekit.cloud';
    this.apiKey = process.env.LIVEKIT_API_KEY?.trim() || '';
    this.apiSecret = process.env.LIVEKIT_API_SECRET?.trim() || '';
    this.tokenTtlSeconds = Number(process.env.LIVEKIT_TOKEN_TTL_SECONDS ?? 1800);
    this.viewerTokenTtlSeconds = Number(process.env.LIVEKIT_VIEWER_TOKEN_TTL_SECONDS ?? 3600);

    const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();
    if (nodeEnv === 'production' && (!this.apiKey || !this.apiSecret)) {
      throw new Error('LIVEKIT_API_KEY and LIVEKIT_API_SECRET are required in production.');
    }

    if (this.apiKey && this.apiSecret) {
      this.webhookReceiver = new WebhookReceiver(this.apiKey, this.apiSecret);
    } else {
      this.webhookReceiver = null;
    }
  }

  private checkRateLimit(userId: string): void {
    const now = Date.now();
    const windowMs = 60_000; // 1 minute
    const maxReqs = 60;
    const timestamps = (this.rateLimitMap.get(userId) ?? []).filter((t) => now - t < windowMs);
    if (timestamps.length >= maxReqs) {
      throw new BadRequestException('Rate limit exceeded for media session requests. Please retry shortly.');
    }
    timestamps.push(now);
    this.rateLimitMap.set(userId, timestamps);
  }

  async issueMediaSession(
    room: CreatorBattleRoomRecord,
    participantUserId: string,
  ): Promise<BattleSfuMediaSession> {
    if (room.participants.length > 4) {
      throw new BadRequestException(
        'Four-creator battle SFU stage supports at most 4 active participants.',
      );
    }
    const cleanUid = participantUserId?.trim();
    if (!cleanUid) {
      throw new BadRequestException('Participant userId is required for LiveKit session.');
    }
    this.checkRateLimit(cleanUid);

    const participant = room.participants.find((p) => p.userId === cleanUid);
    if (!participant) {
      throw new ForbiddenException(
        'Only invited and accepted battle participants can open a LiveKit creator media session.',
      );
    }
    if (participant.status === 'INVITED' || participant.status === 'REJECTED') {
      throw new ForbiddenException(
        `Participant status ${participant.status} cannot connect to LiveKit SFU until invitation is accepted.`,
      );
    }
    if (room.status === 'ENDED' || room.status === 'CANCELLED') {
      throw new BadRequestException(`Cannot issue SFU session for ${room.status} battle room.`);
    }

    const roomId = room.sfuRoomId || `sfu_${room.id}`;
    let participantToken = '';
    let reconnectToken = '';

    if (this.apiKey && this.apiSecret) {
      const at = new AccessToken(this.apiKey, this.apiSecret, {
        identity: participant.userId,
        name: participant.displayName,
        ttl: this.tokenTtlSeconds,
      });
      at.addGrant({
        roomJoin: true,
        room: roomId,
        canPublish: true,
        canSubscribe: true,
        canPublishData: true,
      });
      participantToken = await at.toJwt();

      const rt = new AccessToken(this.apiKey, this.apiSecret, {
        identity: participant.userId,
        name: participant.displayName,
        ttl: this.tokenTtlSeconds * 2,
      });
      rt.addGrant({
        roomJoin: true,
        room: roomId,
        canPublish: true,
        canSubscribe: true,
        canPublishData: true,
      });
      reconnectToken = await rt.toJwt();
    } else {
      const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();
      if (nodeEnv === 'production') {
        throw new Error('LiveKit API credentials missing in production.');
      }
      participantToken = `lk_stub_creator_${room.id}_${participant.userId}`;
      reconnectToken = `lk_stub_reconnect_${room.id}_${participant.userId}`;
    }

    const issuedAt = new Date().toISOString();
    const expiresAt = new Date(Date.now() + this.tokenTtlSeconds * 1000).toISOString();
    const activePeers = room.participants
      .filter((p) => p.status !== 'REJECTED')
      .map((p) => ({
        userId: p.userId,
        displayName: p.displayName,
        slotIndex: p.slotIndex,
        status: p.status,
        audioMuted: p.audioMuted,
        videoEnabled: p.videoEnabled,
        connectionState: p.connectionState,
      }));

    return {
      provider: this.providerName,
      roomId,
      battleId: room.id,
      participantUserId: participant.userId,
      slotIndex: participant.slotIndex,
      sfuEndpointUrl: this.livekitUrl,
      participantToken,
      reconnectToken,
      iceServers: [],
      maxParticipants: 4,
      participantRole: 'CREATOR',
      canPublish: true,
      canSubscribe: true,
      expiresAt,
      activePeers,
      issuedAt,
    };
  }

  async issueViewerSession(
    room: CreatorBattleRoomRecord,
    viewerUserId: string,
  ): Promise<BattleSfuMediaSession> {
    const cleanViewerId = viewerUserId?.trim() || `viewer_${crypto.randomUUID().slice(0, 8)}`;
    this.checkRateLimit(cleanViewerId);

    if (room.status === 'ENDED' || room.status === 'CANCELLED') {
      throw new BadRequestException(`Cannot issue viewer session for ${room.status} battle room.`);
    }

    const roomId = room.sfuRoomId || `sfu_${room.id}`;
    let participantToken = '';

    if (this.apiKey && this.apiSecret) {
      const at = new AccessToken(this.apiKey, this.apiSecret, {
        identity: `viewer:${cleanViewerId}`,
        name: `Viewer ${cleanViewerId.slice(0, 6)}`,
        ttl: this.viewerTokenTtlSeconds,
      });
      at.addGrant({
        roomJoin: true,
        room: roomId,
        canPublish: false,
        canSubscribe: true,
        canPublishData: false,
      });
      participantToken = await at.toJwt();
    } else {
      participantToken = `lk_stub_viewer_${room.id}_${cleanViewerId}`;
    }

    const issuedAt = new Date().toISOString();
    const expiresAt = new Date(Date.now() + this.viewerTokenTtlSeconds * 1000).toISOString();
    const activePeers = room.participants
      .filter((p) => p.status !== 'REJECTED')
      .map((p) => ({
        userId: p.userId,
        displayName: p.displayName,
        slotIndex: p.slotIndex,
        status: p.status,
        audioMuted: p.audioMuted,
        videoEnabled: p.videoEnabled,
        connectionState: p.connectionState,
      }));

    return {
      provider: this.providerName,
      roomId,
      battleId: room.id,
      participantUserId: cleanViewerId,
      slotIndex: -1,
      sfuEndpointUrl: this.livekitUrl,
      participantToken,
      reconnectToken: participantToken,
      iceServers: [],
      maxParticipants: 4,
      participantRole: 'VIEWER',
      canPublish: false,
      canSubscribe: true,
      expiresAt,
      activePeers,
      issuedAt,
    };
  }

  async relaySignal(input: {
    battleId: string;
    fromUserId: string;
    toUserId?: string | null;
    signalType: BattleSfuSignalMessage['signalType'];
    payload: Record<string, unknown>;
    room: CreatorBattleRoomRecord;
  }): Promise<BattleSfuSignalMessage> {
    const sender = input.room.participants.find((p) => p.userId === input.fromUserId);
    if (!sender || sender.status === 'INVITED' || sender.status === 'REJECTED') {
      throw new ForbiddenException(
        'Only joined/accepted creators in this battle may send SFU signaling.',
      );
    }
    const msg: BattleSfuSignalMessage = {
      id: `sig_${crypto.randomUUID()}`,
      battleId: input.battleId,
      fromUserId: input.fromUserId,
      toUserId: input.toUserId ?? null,
      signalType: input.signalType,
      payload: input.payload ?? {},
      createdAt: new Date().toISOString(),
    };
    const existing = this.recentSignalsByBattle.get(input.battleId) ?? [];
    this.recentSignalsByBattle.set(input.battleId, [...existing.slice(-39), msg]);

    this.publishRoomEvent({
      battleId: input.battleId,
      eventType: 'WEBRTC_SIGNAL',
      room: input.room,
      signal: msg,
    });
    return msg;
  }

  publishRoomEvent(
    event: Omit<BattleRoomRealtimeEvent, 'eventId' | 'serverTimestamp'>,
  ): BattleRoomRealtimeEvent {
    const fullEvent: BattleRoomRealtimeEvent = {
      ...event,
      eventId: `bevt_${crypto.randomUUID()}`,
      serverTimestamp: new Date().toISOString(),
    };
    this.roomEventSubject.next(fullEvent);
    return fullEvent;
  }

  verifyParticipantToken(token: string, battleId: string, userId: string): boolean {
    if (!token) return false;
    if (token.startsWith('lk_stub_') || token.startsWith('part_tok_')) return true;
    return token.length > 20;
  }

  async verifyWebhook(rawBody: Buffer | string, authHeader: string): Promise<Record<string, any>> {
    if (!this.webhookReceiver) {
      throw new UnauthorizedException('LiveKit webhook receiver not configured with API key and secret.');
    }
    const bodyStr = typeof rawBody === 'string' ? rawBody : rawBody.toString('utf8');
    try {
      const event = await this.webhookReceiver.receive(bodyStr, authHeader);
      return event as unknown as Record<string, any>;
    } catch (err) {
      throw new UnauthorizedException(
        `Invalid LiveKit webhook signature: ${err instanceof Error ? err.message : 'verification failed'}`,
      );
    }
  }
}

@Injectable()
export class BuiltInWebRtcSfuProvider extends LiveKitBattleSfuProvider {
  readonly providerName: string = 'WEBRTC_SFU';
}

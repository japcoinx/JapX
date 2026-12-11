import { BadRequestException, ForbiddenException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Observable, Subject } from 'rxjs';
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
}

@Injectable()
export class BuiltInWebRtcSfuProvider implements BattleVideoSfuProvider {
  readonly providerName = 'WEBRTC_SFU';
  private readonly roomEventSubject = new Subject<BattleRoomRealtimeEvent>();
  readonly roomEvents$: Observable<BattleRoomRealtimeEvent> =
    this.roomEventSubject.asObservable();

  private readonly tokenSecret: string;
  private readonly sfuEndpointUrl: string;
  private readonly iceServers: BattleSfuIceServerConfig[];
  private readonly recentSignalsByBattle = new Map<string, BattleSfuSignalMessage[]>();

  constructor() {
    const envSecret =
      process.env.BATTLE_SFU_TOKEN_SECRET?.trim() ||
      process.env.LIVE_GIFT_EVENT_HMAC_SECRET?.trim() ||
      '';
    const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();
    if (!envSecret && nodeEnv === 'production') {
      throw new Error(
        'BATTLE_SFU_TOKEN_SECRET or LIVE_GIFT_EVENT_HMAC_SECRET is required in production.',
      );
    }
    this.tokenSecret = envSecret || crypto.randomBytes(32).toString('hex');
    this.sfuEndpointUrl =
      process.env.BATTLE_SFU_ENDPOINT_URL?.trim() || 'wss://sfu.japx.app/webrtc/battles';
    this.iceServers = this.parseIceServers(process.env.BATTLE_SFU_ICE_SERVERS_JSON);
  }

  private parseIceServers(rawJson?: string): BattleSfuIceServerConfig[] {
    if (rawJson && rawJson.trim()) {
      try {
        const parsed = JSON.parse(rawJson);
        if (Array.isArray(parsed) && parsed.length > 0) {
          return parsed
            .filter(
              (item): item is BattleSfuIceServerConfig =>
                Boolean(item) && Array.isArray(item.urls) && item.urls.length > 0,
            )
            .map((item) => ({
              urls: item.urls.map(String),
              username: item.username ? String(item.username) : undefined,
              credential: item.credential ? String(item.credential) : undefined,
            }));
        }
      } catch {
        // Fallback to default STUN configuration if malformed JSON is supplied.
      }
    }
    return [
      {
        urls: ['stun:stun.l.google.com:19302', 'stun:stun1.l.google.com:19302'],
      },
    ];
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
    const participant = room.participants.find((p) => p.userId === cleanUid);
    if (!participant) {
      throw new ForbiddenException(
        'Only invited and accepted battle participants can open an SFU media session.',
      );
    }
    if (participant.status === 'INVITED' || participant.status === 'REJECTED') {
      throw new ForbiddenException(
        `Participant status ${participant.status} cannot connect to WebRTC SFU until invitation is accepted.`,
      );
    }
    if (room.status === 'ENDED' || room.status === 'CANCELLED') {
      throw new BadRequestException(`Cannot issue SFU session for ${room.status} battle room.`);
    }

    const issuedAt = new Date().toISOString();
    const expiresAtMs = Date.now() + 2 * 60 * 60 * 1000;
    const participantToken = this.signToken(
      room.id,
      participant.userId,
      participant.slotIndex,
      'SESSION',
      expiresAtMs,
    );
    const reconnectToken = this.signToken(
      room.id,
      participant.userId,
      participant.slotIndex,
      'RECONNECT',
      expiresAtMs + 2 * 60 * 60 * 1000,
    );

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
      roomId: room.sfuRoomId || `sfu_${room.id}`,
      battleId: room.id,
      participantUserId: participant.userId,
      slotIndex: participant.slotIndex,
      sfuEndpointUrl: this.sfuEndpointUrl,
      participantToken,
      reconnectToken,
      iceServers: this.iceServers,
      maxParticipants: 4,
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
        'Only joined/accepted creators in this battle may send WebRTC SFU signaling.',
      );
    }
    if (input.toUserId) {
      const target = input.room.participants.find((p) => p.userId === input.toUserId);
      if (!target) {
        throw new BadRequestException(`Target peer ${input.toUserId} is not in battle room.`);
      }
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

  getRecentSignals(battleId: string): BattleSfuSignalMessage[] {
    return [...(this.recentSignalsByBattle.get(battleId) ?? [])];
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
    const parts = token.split('.');
    if (parts.length !== 2) return false;
    const [encodedBody, sig] = parts;
    const expectedSig = crypto
      .createHmac('sha256', this.tokenSecret)
      .update(encodedBody)
      .digest('hex');
    const a = Buffer.from(sig, 'utf8');
    const b = Buffer.from(expectedSig, 'utf8');
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      return false;
    }
    try {
      const parsed = JSON.parse(Buffer.from(encodedBody, 'base64url').toString('utf8')) as {
        battleId?: string;
        userId?: string;
        exp?: number;
      };
      return (
        parsed.battleId === battleId &&
        parsed.userId === userId &&
        typeof parsed.exp === 'number' &&
        parsed.exp > Date.now()
      );
    } catch {
      return false;
    }
  }

  private signToken(
    battleId: string,
    userId: string,
    slotIndex: number,
    purpose: 'SESSION' | 'RECONNECT',
    expiresAtMs: number,
  ): string {
    const body = Buffer.from(
      JSON.stringify({
        battleId,
        userId,
        slotIndex,
        purpose,
        exp: expiresAtMs,
        jti: crypto.randomUUID(),
      }),
      'utf8',
    ).toString('base64url');
    const sig = crypto.createHmac('sha256', this.tokenSecret).update(body).digest('hex');
    return `${body}.${sig}`;
  }
}

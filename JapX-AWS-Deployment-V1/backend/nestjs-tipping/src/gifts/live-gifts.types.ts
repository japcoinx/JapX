import { ForbiddenException } from '@nestjs/common';

export const SELF_GIFT_NOT_ALLOWED = 'SELF_GIFT_NOT_ALLOWED';

export class SelfGiftNotAllowedException extends ForbiddenException {
  readonly code = SELF_GIFT_NOT_ALLOWED;

  constructor(reason = 'Creators cannot send live gifts to their own account or wallet.') {
    const fullMessage = reason.startsWith(SELF_GIFT_NOT_ALLOWED)
      ? reason
      : `${SELF_GIFT_NOT_ALLOWED}: ${reason}`;
    super({
      statusCode: 403,
      code: SELF_GIFT_NOT_ALLOWED,
      error: SELF_GIFT_NOT_ALLOWED,
      message: fullMessage,
    });
    this.message = fullMessage;
  }
}

export type GiftCategory = 'Starter' | 'Signature' | 'Royal' | 'Mythic' | 'Legendary';

export type GiftCelebrationType =
  | 'NONE'
  | 'SPARKLE_BURST'
  | 'FLAME_BURST'
  | 'GOLDEN_SHOCKWAVE'
  | 'ROCKET_LAUNCH'
  | 'COIN_SHOWER'
  | 'SKY_LIGHT_BURST'
  | 'DRAGON_FIRE'
  | 'COSMIC_PORTAL'
  | 'GREAT_ELEPHANT_EXTRAVAGANZA';

export type GiftTransactionStatus = 'PENDING' | 'CONFIRMED' | 'FAILED';

export type SupporterRankTier =
  | 'New Supporter'
  | 'Jap Patron'
  | 'Golden Knight'
  | 'Royal Guardian'
  | 'Elephant Legend';

export interface LiveGiftCatalogEntry {
  giftId: string;
  name: string;
  category: GiftCategory;
  rarity: string;
  priceJap: number;
  isFixedPrice: boolean;
  referenceIconUrl: string;
  animationAssetKey: string;
  soundAssetKey: string;
  durationMs: number;
  celebrationType: GiftCelebrationType;
  celebrationConfig: {
    dimOverlay: boolean;
    particles: string;
    fireworks: boolean;
    champagne: boolean;
    confetti: boolean;
    elephantClubAward: boolean;
  };
  enabled: boolean;
  sortOrder: number;
}

export interface LiveGiftSettings {
  platformFeeBps: number;
  commissionApproved: boolean;
  updatedByAdmin: string | null;
  updatedAt: string;
}

export interface LiveGiftTransactionRecord {
  id: string;
  liveId: string;
  senderUserId: string;
  senderDisplayName: string;
  creatorUserId: string;
  creatorDisplayName: string;
  senderSolanaAddress: string;
  recipientSolanaAddress: string;
  giftId: string;
  giftName: string;
  quantity: number;
  unitPriceJap: number;
  totalPriceJap: number;
  totalJapRaw: string;
  decimals: number;
  platformFeeBps: number;
  platformFeeRaw: string;
  creatorNetRaw: string;
  assetId: 'sol_jap';
  mintOrContractAddress: string;
  transactionSignature: string | null;
  idempotencyKey: string;
  status: GiftTransactionStatus;
  failureReason: string | null;
  battleId: string | null;
  replayHighlight: boolean;
  createdAt: string;
  confirmedAt: string | null;
}

export interface LiveGiftGoalRecord {
  id: string;
  liveId: string;
  creatorUserId: string;
  title: string;
  goalType: 'JAP_TOTAL' | 'GIFT_COUNT';
  targetGiftId: string | null;
  targetAmount: number;
  currentAmount: number;
  status: 'ACTIVE' | 'COMPLETED';
  createdAt: string;
  updatedAt: string;
}

export interface LiveCreatorBattleRecord {
  id: string;
  liveId: string;
  leftCreatorId: string;
  leftCreatorName: string;
  rightCreatorId: string;
  rightCreatorName: string;
  leftScoreJap: number;
  rightScoreJap: number;
  startsAt: string;
  endsAt: string;
  status: 'ACTIVE' | 'ENDED';
}

export interface SupporterLeaderboardEntry {
  senderUserId: string;
  senderDisplayName: string;
  totalJap: number;
  giftCount: number;
  rank: SupporterRankTier;
  isTopSupporter: boolean;
}

export interface ElephantClubBadgeRecord {
  creatorUserId: string;
  awardedBySenderId: string;
  awardedBySenderName: string;
  giftTransactionId: string;
  awardedAt: string;
  expiresAt: string;
}

export interface GiftMilestoneRecord {
  id: string;
  title: string;
  thresholdJap: number;
  achieved: boolean;
}

export const INITIAL_LIVE_GIFT_CATALOG: ReadonlyArray<LiveGiftCatalogEntry> = [
  {
    giftId: 'jap_blossom',
    name: 'Jap Blossom',
    category: 'Starter',
    rarity: 'Common',
    priceJap: 10,
    isFixedPrice: true,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f338.svg',
    animationAssetKey: 'anim_jap_blossom_3d',
    soundAssetKey: 'sfx_blossom_chime',
    durationMs: 900,
    celebrationType: 'NONE',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'petals_gold',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 1,
  },
  {
    giftId: 'golden_butterfly',
    name: 'Golden Butterfly',
    category: 'Starter',
    rarity: 'Common',
    priceJap: 50,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f98b.svg',
    animationAssetKey: 'anim_golden_butterfly_3d',
    soundAssetKey: 'sfx_butterfly_flutter',
    durationMs: 1200,
    celebrationType: 'NONE',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'gold_sparkle',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 2,
  },
  {
    giftId: 'creator_crown',
    name: 'Creator Crown',
    category: 'Signature',
    rarity: 'Uncommon',
    priceJap: 100,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f451.svg',
    animationAssetKey: 'anim_creator_crown_3d',
    soundAssetKey: 'sfx_royal_bell',
    durationMs: 1500,
    celebrationType: 'SPARKLE_BURST',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'crown_sparkles',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 3,
  },
  {
    giftId: 'rhythm_drum',
    name: 'Rhythm Drum',
    category: 'Signature',
    rarity: 'Uncommon',
    priceJap: 250,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f941.svg',
    animationAssetKey: 'anim_rhythm_drum_3d',
    soundAssetKey: 'sfx_drum_beat',
    durationMs: 2000,
    celebrationType: 'SPARKLE_BURST',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'pulse_rings',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 4,
  },
  {
    giftId: 'phoenix_flame',
    name: 'Phoenix Flame',
    category: 'Signature',
    rarity: 'Rare',
    priceJap: 500,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f525.svg',
    animationAssetKey: 'anim_phoenix_flame_3d',
    soundAssetKey: 'sfx_phoenix_whoosh',
    durationMs: 2500,
    celebrationType: 'FLAME_BURST',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'phoenix_embers',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 5,
  },
  {
    giftId: 'heart_of_jap',
    name: 'Heart of Jap',
    category: 'Signature',
    rarity: 'Rare',
    priceJap: 1000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/2764-fe0f.svg',
    animationAssetKey: 'anim_heart_of_jap_3d',
    soundAssetKey: 'sfx_heart_harmony',
    durationMs: 3000,
    celebrationType: 'SPARKLE_BURST',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'ruby_gold_hearts',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 6,
  },
  {
    giftId: 'royal_lion',
    name: 'Royal Lion',
    category: 'Royal',
    rarity: 'Epic',
    priceJap: 2500,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f981.svg',
    animationAssetKey: 'anim_royal_lion_3d',
    soundAssetKey: 'sfx_lion_roar',
    durationMs: 3500,
    celebrationType: 'GOLDEN_SHOCKWAVE',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'golden_shockwave',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 7,
  },
  {
    giftId: 'japx_rocket',
    name: 'JapX Rocket',
    category: 'Royal',
    rarity: 'Epic',
    priceJap: 5000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f680.svg',
    animationAssetKey: 'anim_japx_rocket_3d',
    soundAssetKey: 'sfx_rocket_launch',
    durationMs: 4000,
    celebrationType: 'ROCKET_LAUNCH',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'rocket_exhaust',
      fireworks: true,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 8,
  },
  {
    giftId: 'ocean_voyager',
    name: 'Ocean Voyager',
    category: 'Royal',
    rarity: 'Epic',
    priceJap: 10000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/26f5.svg',
    animationAssetKey: 'anim_ocean_voyager_3d',
    soundAssetKey: 'sfx_ocean_horn',
    durationMs: 5000,
    celebrationType: 'SKY_LIGHT_BURST',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'ocean_spray_gold',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 9,
  },
  {
    giftId: 'treasure_drop',
    name: 'Treasure Drop',
    category: 'Royal',
    rarity: 'Epic',
    priceJap: 15000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f4b0.svg',
    animationAssetKey: 'anim_treasure_drop_3d',
    soundAssetKey: 'sfx_treasure_coins',
    durationMs: 5500,
    celebrationType: 'COIN_SHOWER',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'jap_coin_shower',
      fireworks: false,
      champagne: false,
      confetti: true,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 10,
  },
  {
    giftId: 'sky_emperor',
    name: 'Sky Emperor',
    category: 'Mythic',
    rarity: 'Mythic',
    priceJap: 25000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f985.svg',
    animationAssetKey: 'anim_sky_emperor_3d',
    soundAssetKey: 'sfx_eagle_cry',
    durationMs: 6000,
    celebrationType: 'SKY_LIGHT_BURST',
    celebrationConfig: {
      dimOverlay: false,
      particles: 'sky_rays',
      fireworks: true,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 11,
  },
  {
    giftId: 'dragon_spirit',
    name: 'Dragon Spirit',
    category: 'Mythic',
    rarity: 'Mythic',
    priceJap: 50000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f409.svg',
    animationAssetKey: 'anim_dragon_spirit_3d',
    soundAssetKey: 'sfx_dragon_roar',
    durationMs: 7000,
    celebrationType: 'DRAGON_FIRE',
    celebrationConfig: {
      dimOverlay: true,
      particles: 'dragon_fire_sparks',
      fireworks: true,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 12,
  },
  {
    giftId: 'tree_of_life',
    name: 'Tree of Life',
    category: 'Mythic',
    rarity: 'Mythic',
    priceJap: 75000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f333.svg',
    animationAssetKey: 'anim_tree_of_life_3d',
    soundAssetKey: 'sfx_tree_orchestral',
    durationMs: 8000,
    celebrationType: 'GOLDEN_SHOCKWAVE',
    celebrationConfig: {
      dimOverlay: true,
      particles: 'emerald_gold_leaves',
      fireworks: true,
      champagne: false,
      confetti: true,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 13,
  },
  {
    giftId: 'galaxy_throne',
    name: 'Galaxy Throne',
    category: 'Legendary',
    rarity: 'Legendary',
    priceJap: 100000,
    isFixedPrice: false,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f30c.svg',
    animationAssetKey: 'anim_galaxy_throne_3d',
    soundAssetKey: 'sfx_galaxy_impact',
    durationMs: 9000,
    celebrationType: 'COSMIC_PORTAL',
    celebrationConfig: {
      dimOverlay: true,
      particles: 'cosmic_stardust',
      fireworks: true,
      champagne: false,
      confetti: true,
      elephantClubAward: false,
    },
    enabled: true,
    sortOrder: 14,
  },
  {
    giftId: 'great_elephant',
    name: 'THE GREAT ELEPHANT',
    category: 'Legendary',
    rarity: 'Grand Sovereign',
    priceJap: 500000,
    isFixedPrice: true,
    referenceIconUrl: 'https://twemoji.maxcdn.com/2/svg/1f418.svg',
    animationAssetKey: 'anim_great_elephant_3d',
    soundAssetKey: 'sfx_great_elephant_fanfare',
    durationMs: 13500,
    celebrationType: 'GREAT_ELEPHANT_EXTRAVAGANZA',
    celebrationConfig: {
      dimOverlay: true,
      particles: 'elephant_golden_burst',
      fireworks: true,
      champagne: true,
      confetti: true,
      elephantClubAward: true,
    },
    enabled: true,
    sortOrder: 15,
  },
];

export function japUnitsToRaw(priceJap: number, quantity: number, decimals: number): bigint {
  if (!Number.isInteger(priceJap) || priceJap <= 0) {
    throw new Error(`Invalid whole JAP price: ${priceJap}`);
  }
  if (!Number.isInteger(quantity) || quantity <= 0) {
    throw new Error(`Invalid gift quantity: ${quantity}`);
  }
  if (!Number.isInteger(decimals) || decimals < 0 || decimals > 18) {
    throw new Error(`Invalid verified mint decimals: ${decimals}`);
  }
  return BigInt(priceJap) * BigInt(quantity) * (10n ** BigInt(decimals));
}

export function resolveSupporterRank(totalJap: number): SupporterRankTier {
  if (totalJap >= 500_000) return 'Elephant Legend';
  if (totalJap >= 50_000) return 'Royal Guardian';
  if (totalJap >= 5_000) return 'Golden Knight';
  if (totalJap >= 500) return 'Jap Patron';
  return 'New Supporter';
}

export interface VerifiedRealtimeGiftEvent {
  eventId: string;
  liveId: string;
  transactionId: string;
  giftId: string;
  giftName: string;
  quantity: number;
  totalPriceJap: number;
  senderUserId: string;
  senderDisplayName: string;
  creatorUserId: string;
  creatorDisplayName: string;
  celebrationType: string;
  durationMs: number;
  elephantClubAwarded: boolean;
  transactionSignature: string;
  serverTimestamp: string;
  serverSignature: string;
}

export interface CreatorGiftEarningRecord {
  id: string;
  giftTransactionId: string;
  liveId: string;
  creatorUserId: string;
  senderUserId: string;
  giftId: string;
  quantity: number;
  grossJap: number;
  grossRaw: string;
  platformFeeBps: number;
  platformFeeRaw: string;
  creatorNetRaw: string;
  decimals: number;
  transactionSignature: string;
  createdAt: string;
}

export interface CreatorGiftBalanceRecord {
  creatorUserId: string;
  totalConfirmedGifts: number;
  totalGrossJap: number;
  totalGrossRaw: string;
  totalPlatformFeeRaw: string;
  totalCreatorNetRaw: string;
  lastTransactionId: string | null;
  updatedAt: string;
}

export interface SupporterGiftTotalRecord {
  senderUserId: string;
  senderDisplayName: string;
  lifetimeJap: number;
  lifetimeRaw: string;
  totalGiftsCount: number;
  supporterRank: SupporterRankTier;
  lastGiftedAt: string;
}

export interface LiveGiftReplayHighlightRecord {
  id: string;
  liveId: string;
  giftTransactionId: string;
  senderUserId: string;
  senderDisplayName: string;
  creatorUserId: string;
  giftId: string;
  giftName: string;
  totalPriceJap: number;
  celebrationType: string;
  durationMs: number;
  createdAt: string;
}

export type OutboxDeliveryStatus = 'PENDING' | 'PROCESSING' | 'DELIVERED' | 'DEAD_LETTER';

export interface LiveGiftOutboxRecord {
  id: string;
  eventId: string;
  aggregateType: string;
  aggregateId: string;
  liveId: string;
  topic: string;
  payload: VerifiedRealtimeGiftEvent;
  status: OutboxDeliveryStatus;
  attempts: number;
  maxAttempts: number;
  nextAttemptAt: string;
  lockedBy: string | null;
  lockedAt: string | null;
  lastError: string | null;
  deliveredAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PgQueryResult<T extends Record<string, unknown> = Record<string, unknown>> {
  rows: T[];
  rowCount?: number | null;
}

export interface PgPoolClientLike {
  query<T extends Record<string, unknown> = Record<string, unknown>>(
    sql: string,
    params?: unknown[],
  ): Promise<PgQueryResult<T>>;
  release(err?: unknown): void;
}

export interface PgPoolLike {
  query<T extends Record<string, unknown> = Record<string, unknown>>(
    sql: string,
    params?: unknown[],
  ): Promise<PgQueryResult<T>>;
  connect(): Promise<PgPoolClientLike>;
  end(): Promise<void>;
}

export interface LinkedWalletRecord {
  id: string;
  userId: string;
  solanaAddress: string;
  walletRole: 'PRIMARY' | 'CREATOR' | 'LINKED' | 'JAP_ID';
  verified?: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SenderIdentityContext {
  userId: string;
  email?: string;
  handle?: string;
}

export type CreatorBattleMode = 'FFA' | '2V2';
export type CreatorBattleRoomStatus = 'LOBBY' | 'ACTIVE' | 'ENDED' | 'CANCELLED';
export type CreatorBattleParticipantRole = 'HOST' | 'CHALLENGER';
export type CreatorBattleParticipantStatus =
  | 'INVITED'
  | 'ACCEPTED'
  | 'REJECTED'
  | 'JOINED'
  | 'LEFT'
  | 'DISCONNECTED';
export type CreatorBattleTeam = 'ALPHA' | 'BETA';
export type BattleConnectionState =
  | 'IDLE'
  | 'CONNECTING'
  | 'CONNECTED'
  | 'RECONNECTING'
  | 'DISCONNECTED';

export interface CreatorBattleParticipantRecord {
  id: string;
  battleId: string;
  slotIndex: number;
  userId: string;
  displayName: string;
  handle: string | null;
  avatarUrl: string | null;
  liveId: string | null;
  role: CreatorBattleParticipantRole;
  team: CreatorBattleTeam | null;
  status: CreatorBattleParticipantStatus;
  audioMuted: boolean;
  videoEnabled: boolean;
  connectionState: BattleConnectionState;
  scoreJap: number;
  scoreRaw: string;
  giftsCount: number;
  invitedAt: string;
  respondedAt: string | null;
  joinedAt: string | null;
  lastSeenAt: string | null;
  updatedAt: string;
}

export interface CreatorBattleRoomRecord {
  id: string;
  hostLiveId: string;
  hostUserId: string;
  title: string;
  mode: CreatorBattleMode;
  durationSeconds: number;
  status: CreatorBattleRoomStatus;
  winnerUserId: string | null;
  winningTeam: CreatorBattleTeam | null;
  totalPotJap: number;
  sfuProvider: string;
  sfuRoomId: string;
  startsAt: string | null;
  endsAt: string | null;
  endedAt: string | null;
  createdAt: string;
  updatedAt: string;
  participants: CreatorBattleParticipantRecord[];
  teamAlphaScoreJap: number;
  teamBetaScoreJap: number;
}

export interface CreatorBattleInvitationRecord {
  battleId: string;
  hostLiveId: string;
  hostUserId: string;
  title: string;
  mode: CreatorBattleMode;
  durationSeconds: number;
  roomStatus: CreatorBattleRoomStatus;
  slotIndex: number;
  team: CreatorBattleTeam | null;
  participantStatus: CreatorBattleParticipantStatus;
  invitedAt: string;
}

export interface CreatorBattleGiftAttributionRecord {
  giftTransactionId: string;
  battleId: string;
  recipientUserId: string;
  recipientSlotIndex: number;
  senderUserId: string;
  amountJap: number;
  amountRaw: string;
  createdAt: string;
}

export interface BattleSfuIceServerConfig {
  urls: string[];
  username?: string;
  credential?: string;
}

export interface BattleSfuMediaSession {
  provider: string;
  roomId: string;
  battleId: string;
  participantUserId: string;
  slotIndex: number;
  sfuEndpointUrl: string;
  participantToken: string;
  reconnectToken: string;
  iceServers: BattleSfuIceServerConfig[];
  maxParticipants: number;
  participantRole?: 'CREATOR' | 'VIEWER';
  canPublish?: boolean;
  canSubscribe?: boolean;
  expiresAt?: string;
  activePeers: Array<{
    userId: string;
    displayName: string;
    slotIndex: number;
    status: CreatorBattleParticipantStatus;
    audioMuted: boolean;
    videoEnabled: boolean;
    connectionState: BattleConnectionState;
  }>;
  issuedAt: string;
}

export interface BattleSfuSignalMessage {
  id: string;
  battleId: string;
  fromUserId: string;
  toUserId: string | null;
  signalType: 'OFFER' | 'ANSWER' | 'ICE_CANDIDATE' | 'MEDIA_STATE' | 'RECONNECT';
  payload: Record<string, unknown>;
  createdAt: string;
}

export interface BattleRoomRealtimeEvent {
  eventId: string;
  battleId: string;
  eventType:
    | 'ROOM_CREATED'
    | 'INVITATION_RESPONDED'
    | 'PARTICIPANT_JOINED'
    | 'PARTICIPANT_LEFT'
    | 'PARTICIPANT_RECONNECTED'
    | 'BATTLE_STARTED'
    | 'BATTLE_ENDED'
    | 'BATTLE_CANCELLED'
    | 'SCORE_UPDATED'
    | 'MEDIA_STATE_UPDATED'
    | 'WEBRTC_SIGNAL'
    | 'LIVEKIT_PARTICIPANT_JOINED'
    | 'LIVEKIT_PARTICIPANT_LEFT'
    | 'LIVEKIT_TRACK_UPDATED'
    | 'LIVEKIT_ROOM_FINISHED';
  room: CreatorBattleRoomRecord | null;
  signal?: BattleSfuSignalMessage;
  recipientUserId?: string;
  deltaJap?: number;
  serverTimestamp: string;
}



import {
  BattleConnectionState,
  CreatorBattleMode,
  CreatorBattleParticipantRecord,
  CreatorBattleParticipantRole,
  CreatorBattleParticipantStatus,
  CreatorBattleRoomRecord,
  CreatorBattleRoomStatus,
  CreatorBattleTeam,
  CreatorGiftBalanceRecord,
  CreatorGiftEarningRecord,
  ElephantClubBadgeRecord,
  GiftMilestoneRecord,
  LiveCreatorBattleRecord,
  LiveGiftCatalogEntry,
  LiveGiftGoalRecord,
  LiveGiftOutboxRecord,
  LiveGiftReplayHighlightRecord,
  LiveGiftSettings,
  LiveGiftTransactionRecord,
  OutboxDeliveryStatus,
  PgPoolClientLike,
  PgPoolLike,
  SupporterGiftTotalRecord,
  SupporterRankTier,
  VerifiedRealtimeGiftEvent,
} from './live-gifts.types';

export const CREATOR_MILESTONE_DEFS: ReadonlyArray<{
  id: string;
  title: string;
  thresholdJap: number;
}> = [
  { id: 'ms_100', title: 'Rising Star (100 JAP)', thresholdJap: 100 },
  { id: 'ms_1000', title: 'Heart Circle (1,000 JAP)', thresholdJap: 1000 },
  { id: 'ms_10000', title: 'Ocean Stage (10,000 JAP)', thresholdJap: 10000 },
  { id: 'ms_100000', title: 'Cosmic Monarch (100,000 JAP)', thresholdJap: 100000 },
  { id: 'ms_500000', title: 'Elephant Sovereign (500,000 JAP)', thresholdJap: 500000 },
];

export const LIVE_GIFT_ALL_TABLES: ReadonlyArray<string> = [
  'live_gift_catalog',
  'live_gift_settings',
  'live_gift_transactions',
  'live_gift_goals',
  'live_creator_battles',
  'creator_elephant_club',
  'creator_gift_earnings',
  'creator_gift_balances',
  'supporter_gift_totals',
  'creator_gift_milestones',
  'live_gift_replay_highlights',
  'live_gift_realtime_events',
  'live_gift_outbox',
  'creator_wallets',
];

export const LIVE_GIFT_MIGRATION_008_TABLES: ReadonlyArray<string> = [
  'user_linked_wallets',
  'creator_battle_rooms',
  'creator_battle_participants',
  'creator_battle_gift_attributions',
];

export async function withPgTransaction<T>(
  pool: PgPoolLike,
  fn: (client: PgPoolClientLike) => Promise<T>,
): Promise<T> {
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const result = await fn(client);
    await client.query('COMMIT');
    return result;
  } catch (err) {
    await client.query('ROLLBACK').catch(() => undefined);
    throw err;
  } finally {
    client.release();
  }
}

export function isPgUniqueViolation(err: unknown): boolean {
  if (!err || typeof err !== 'object') return false;
  return (err as { code?: unknown }).code === '23505';
}

export function mapCatalogRow(row: Record<string, unknown>): LiveGiftCatalogEntry {
  const cfg = (typeof row.celebration_config_json === 'string'
    ? JSON.parse(row.celebration_config_json)
    : row.celebration_config_json) as LiveGiftCatalogEntry['celebrationConfig'] | undefined;
  return {
    giftId: String(row.gift_id),
    name: String(row.name),
    category: String(row.category) as LiveGiftCatalogEntry['category'],
    rarity: String(row.rarity),
    priceJap: Number(row.price_jap),
    isFixedPrice: Boolean(row.is_fixed_price),
    referenceIconUrl: String(row.reference_icon_url),
    animationAssetKey: String(row.animation_asset_key),
    soundAssetKey: String(row.sound_asset_key),
    durationMs: Number(row.duration_ms),
    celebrationType: String(row.celebration_type) as LiveGiftCatalogEntry['celebrationType'],
    celebrationConfig: cfg ?? {
      dimOverlay: false,
      particles: 'gold_sparkle',
      fireworks: false,
      champagne: false,
      confetti: false,
      elephantClubAward: false,
    },
    enabled: Boolean(row.enabled),
    sortOrder: Number(row.sort_order),
  };
}

export function mapSettingsRow(row: Record<string, unknown>): LiveGiftSettings {
  return {
    platformFeeBps: Number(row.platform_fee_bps ?? 0),
    commissionApproved: Boolean(row.commission_approved),
    updatedByAdmin: row.updated_by_admin ? String(row.updated_by_admin) : null,
    updatedAt: row.updated_at ? new Date(String(row.updated_at)).toISOString() : new Date().toISOString(),
  };
}

export function mapTransactionRow(row: Record<string, unknown>): LiveGiftTransactionRecord {
  return {
    id: String(row.id),
    liveId: String(row.live_id),
    senderUserId: String(row.sender_user_id),
    senderDisplayName: String(row.sender_display_name),
    creatorUserId: String(row.creator_user_id),
    creatorDisplayName: String(row.creator_display_name),
    senderSolanaAddress: String(row.sender_solana_address),
    recipientSolanaAddress: String(row.recipient_solana_address),
    giftId: String(row.gift_id),
    giftName: String(row.gift_name),
    quantity: Number(row.quantity),
    unitPriceJap: Number(row.unit_price_jap),
    totalPriceJap: Number(row.total_price_jap),
    totalJapRaw: String(row.total_jap_raw),
    decimals: Number(row.decimals),
    platformFeeBps: Number(row.platform_fee_bps ?? 0),
    platformFeeRaw: String(row.platform_fee_raw ?? '0'),
    creatorNetRaw: String(row.creator_net_raw ?? '0'),
    assetId: 'sol_jap',
    mintOrContractAddress: String(row.mint_or_contract_address),
    transactionSignature: row.transaction_signature ? String(row.transaction_signature) : null,
    idempotencyKey: String(row.idempotency_key),
    status: String(row.status) as LiveGiftTransactionRecord['status'],
    failureReason: row.failure_reason ? String(row.failure_reason) : null,
    battleId: row.battle_id ? String(row.battle_id) : null,
    replayHighlight: Boolean(row.replay_highlight),
    createdAt: new Date(String(row.created_at)).toISOString(),
    confirmedAt: row.confirmed_at ? new Date(String(row.confirmed_at)).toISOString() : null,
  };
}

export function mapGoalRow(row: Record<string, unknown>): LiveGiftGoalRecord {
  return {
    id: String(row.id),
    liveId: String(row.live_id),
    creatorUserId: String(row.creator_user_id),
    title: String(row.title),
    goalType: String(row.goal_type) as LiveGiftGoalRecord['goalType'],
    targetGiftId: row.target_gift_id ? String(row.target_gift_id) : null,
    targetAmount: Number(row.target_amount),
    currentAmount: Number(row.current_amount ?? 0),
    status: String(row.status) as LiveGiftGoalRecord['status'],
    createdAt: new Date(String(row.created_at)).toISOString(),
    updatedAt: new Date(String(row.updated_at)).toISOString(),
  };
}

export function mapBattleRow(row: Record<string, unknown>): LiveCreatorBattleRecord {
  return {
    id: String(row.id),
    liveId: String(row.live_id),
    leftCreatorId: String(row.left_creator_id),
    leftCreatorName: String(row.left_creator_name),
    rightCreatorId: String(row.right_creator_id),
    rightCreatorName: String(row.right_creator_name),
    leftScoreJap: Number(row.left_score_jap ?? 0),
    rightScoreJap: Number(row.right_score_jap ?? 0),
    startsAt: new Date(String(row.starts_at)).toISOString(),
    endsAt: new Date(String(row.ends_at)).toISOString(),
    status: String(row.status) as LiveCreatorBattleRecord['status'],
  };
}

export function mapElephantRow(row: Record<string, unknown>): ElephantClubBadgeRecord {
  return {
    creatorUserId: String(row.creator_user_id),
    awardedBySenderId: String(row.awarded_by_sender_id),
    awardedBySenderName: String(row.awarded_by_sender_name),
    giftTransactionId: String(row.gift_transaction_id),
    awardedAt: new Date(String(row.awarded_at)).toISOString(),
    expiresAt: new Date(String(row.expires_at)).toISOString(),
  };
}

export function mapEarningRow(row: Record<string, unknown>): CreatorGiftEarningRecord {
  return {
    id: String(row.id),
    giftTransactionId: String(row.gift_transaction_id),
    liveId: String(row.live_id),
    creatorUserId: String(row.creator_user_id),
    senderUserId: String(row.sender_user_id),
    giftId: String(row.gift_id),
    quantity: Number(row.quantity),
    grossJap: Number(row.gross_jap),
    grossRaw: String(row.gross_raw),
    platformFeeBps: Number(row.platform_fee_bps),
    platformFeeRaw: String(row.platform_fee_raw),
    creatorNetRaw: String(row.creator_net_raw),
    decimals: Number(row.decimals),
    transactionSignature: String(row.transaction_signature),
    createdAt: new Date(String(row.created_at)).toISOString(),
  };
}

export function mapCreatorBalanceRow(row: Record<string, unknown>): CreatorGiftBalanceRecord {
  return {
    creatorUserId: String(row.creator_user_id),
    totalConfirmedGifts: Number(row.total_confirmed_gifts ?? 0),
    totalGrossJap: Number(row.total_gross_jap ?? 0),
    totalGrossRaw: String(row.total_gross_raw ?? '0'),
    totalPlatformFeeRaw: String(row.total_platform_fee_raw ?? '0'),
    totalCreatorNetRaw: String(row.total_creator_net_raw ?? '0'),
    lastTransactionId: row.last_transaction_id ? String(row.last_transaction_id) : null,
    updatedAt: new Date(String(row.updated_at)).toISOString(),
  };
}

export function mapSupporterTotalRow(row: Record<string, unknown>): SupporterGiftTotalRecord {
  return {
    senderUserId: String(row.sender_user_id),
    senderDisplayName: String(row.sender_display_name),
    lifetimeJap: Number(row.lifetime_jap ?? 0),
    lifetimeRaw: String(row.lifetime_raw ?? '0'),
    totalGiftsCount: Number(row.total_gifts_count ?? 0),
    supporterRank: String(row.supporter_rank) as SupporterRankTier,
    lastGiftedAt: new Date(String(row.last_gifted_at)).toISOString(),
  };
}

export function mapReplayHighlightRow(row: Record<string, unknown>): LiveGiftReplayHighlightRecord {
  return {
    id: String(row.id),
    liveId: String(row.live_id),
    giftTransactionId: String(row.gift_transaction_id),
    senderUserId: String(row.sender_user_id),
    senderDisplayName: String(row.sender_display_name),
    creatorUserId: String(row.creator_user_id),
    giftId: String(row.gift_id),
    giftName: String(row.gift_name),
    totalPriceJap: Number(row.total_price_jap),
    celebrationType: String(row.celebration_type),
    durationMs: Number(row.duration_ms),
    createdAt: new Date(String(row.created_at)).toISOString(),
  };
}

export function mapOutboxRow(row: Record<string, unknown>): LiveGiftOutboxRecord {
  const payload = (typeof row.payload_json === 'string'
    ? JSON.parse(row.payload_json)
    : row.payload_json) as VerifiedRealtimeGiftEvent;
  return {
    id: String(row.id),
    eventId: String(row.event_id),
    aggregateType: String(row.aggregate_type),
    aggregateId: String(row.aggregate_id),
    liveId: String(row.live_id),
    topic: String(row.topic),
    payload,
    status: String(row.status) as OutboxDeliveryStatus,
    attempts: Number(row.attempts ?? 0),
    maxAttempts: Number(row.max_attempts ?? 10),
    nextAttemptAt: new Date(String(row.next_attempt_at)).toISOString(),
    lockedBy: row.locked_by ? String(row.locked_by) : null,
    lockedAt: row.locked_at ? new Date(String(row.locked_at)).toISOString() : null,
    lastError: row.last_error ? String(row.last_error) : null,
    deliveredAt: row.delivered_at ? new Date(String(row.delivered_at)).toISOString() : null,
    createdAt: new Date(String(row.created_at)).toISOString(),
    updatedAt: new Date(String(row.updated_at)).toISOString(),
  };
}

export function buildMilestonesForTotal(
  totalGrossJap: number,
  achievedIds?: Set<string>,
): GiftMilestoneRecord[] {
  return CREATOR_MILESTONE_DEFS.map((m) => ({
    id: m.id,
    title: m.title,
    thresholdJap: m.thresholdJap,
    achieved: achievedIds ? achievedIds.has(m.id) || totalGrossJap >= m.thresholdJap : totalGrossJap >= m.thresholdJap,
  }));
}

export function mapBattleParticipantRow(
  row: Record<string, unknown>,
): CreatorBattleParticipantRecord {
  return {
    id: String(row.id),
    battleId: String(row.battle_id),
    slotIndex: Number(row.slot_index),
    userId: String(row.user_id),
    displayName: String(row.display_name),
    handle: row.handle ? String(row.handle) : null,
    avatarUrl: row.avatar_url ? String(row.avatar_url) : null,
    liveId: row.live_id ? String(row.live_id) : null,
    role: String(row.role) as CreatorBattleParticipantRole,
    team: row.team ? (String(row.team) as CreatorBattleTeam) : null,
    status: String(row.status) as CreatorBattleParticipantStatus,
    audioMuted: Boolean(row.audio_muted),
    videoEnabled: row.video_enabled === undefined ? true : Boolean(row.video_enabled),
    connectionState: (row.connection_state
      ? String(row.connection_state)
      : 'IDLE') as BattleConnectionState,
    scoreJap: Number(row.score_jap ?? 0),
    scoreRaw: String(row.score_raw ?? '0'),
    giftsCount: Number(row.gifts_count ?? 0),
    invitedAt: new Date(String(row.invited_at)).toISOString(),
    respondedAt: row.responded_at ? new Date(String(row.responded_at)).toISOString() : null,
    joinedAt: row.joined_at ? new Date(String(row.joined_at)).toISOString() : null,
    lastSeenAt: row.last_seen_at ? new Date(String(row.last_seen_at)).toISOString() : null,
    updatedAt: new Date(String(row.updated_at)).toISOString(),
  };
}

export function assembleBattleRoomRecord(
  row: Record<string, unknown>,
  participants: CreatorBattleParticipantRecord[],
): CreatorBattleRoomRecord {
  const sorted = [...participants].sort((a, b) => a.slotIndex - b.slotIndex);
  const teamAlphaScoreJap = sorted
    .filter((p) => p.team === 'ALPHA')
    .reduce((sum, p) => sum + p.scoreJap, 0);
  const teamBetaScoreJap = sorted
    .filter((p) => p.team === 'BETA')
    .reduce((sum, p) => sum + p.scoreJap, 0);
  const computedPot = sorted.reduce((sum, p) => sum + p.scoreJap, 0);

  return {
    id: String(row.id),
    hostLiveId: String(row.host_live_id),
    hostUserId: String(row.host_user_id),
    title: String(row.title),
    mode: (row.mode ? String(row.mode) : 'FFA') as CreatorBattleMode,
    durationSeconds: Number(row.duration_seconds ?? 180),
    status: String(row.status) as CreatorBattleRoomStatus,
    winnerUserId: row.winner_user_id ? String(row.winner_user_id) : null,
    winningTeam: row.winning_team ? (String(row.winning_team) as CreatorBattleTeam) : null,
    totalPotJap: Math.max(Number(row.total_pot_jap ?? 0), computedPot),
    sfuProvider: row.sfu_provider ? String(row.sfu_provider) : 'WEBRTC_SFU',
    sfuRoomId: String(row.sfu_room_id),
    startsAt: row.starts_at ? new Date(String(row.starts_at)).toISOString() : null,
    endsAt: row.ends_at ? new Date(String(row.ends_at)).toISOString() : null,
    endedAt: row.ended_at ? new Date(String(row.ended_at)).toISOString() : null,
    createdAt: new Date(String(row.created_at)).toISOString(),
    updatedAt: new Date(String(row.updated_at)).toISOString(),
    participants: sorted,
    teamAlphaScoreJap,
    teamBetaScoreJap,
  };
}

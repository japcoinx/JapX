-- Milestone 2 PostgreSQL migration for JapX Live Gifts Complete Persistence & Transactional Outbox
-- Additive only: preserves 001_tip_transactions.sql, 002_marketplace_v2.sql, 003_dao_governance.sql, and 004_live_gifts.sql.
-- Uses NUMERIC(78, 0) for exact Solana $JAP smallest-unit accounting.

-- 1. Additional indexes & integrity defaults on 004_live_gifts.sql tables
INSERT INTO live_gift_settings (settings_key, platform_fee_bps, commission_approved, updated_by_admin)
VALUES ('DEFAULT', 0, FALSE, NULL)
ON CONFLICT (settings_key) DO NOTHING;

CREATE INDEX IF NOT EXISTS idx_live_gift_catalog_enabled_sort
    ON live_gift_catalog (enabled, sort_order ASC);

CREATE INDEX IF NOT EXISTS idx_live_gift_tx_battle
    ON live_gift_transactions (battle_id, status)
    WHERE battle_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_live_gift_goals_live
    ON live_gift_goals (live_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_live_creator_battles_live
    ON live_creator_battles (live_id, status, ends_at DESC);

CREATE INDEX IF NOT EXISTS idx_creator_elephant_club_expires
    ON creator_elephant_club (expires_at DESC);

-- 2. Immutable Creator Gift Earnings Ledger (1-to-1 with confirmed gift transactions)
CREATE TABLE IF NOT EXISTS creator_gift_earnings (
    id VARCHAR(64) PRIMARY KEY,
    gift_transaction_id VARCHAR(64) NOT NULL UNIQUE REFERENCES live_gift_transactions(id) ON DELETE CASCADE,
    live_id VARCHAR(128) NOT NULL,
    creator_user_id VARCHAR(128) NOT NULL,
    sender_user_id VARCHAR(128) NOT NULL,
    gift_id VARCHAR(64) NOT NULL REFERENCES live_gift_catalog(gift_id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    gross_jap BIGINT NOT NULL CHECK (gross_jap > 0),
    gross_raw NUMERIC(78, 0) NOT NULL CHECK (gross_raw > 0),
    platform_fee_bps INTEGER NOT NULL CHECK (platform_fee_bps >= 0 AND platform_fee_bps <= 5000),
    platform_fee_raw NUMERIC(78, 0) NOT NULL CHECK (platform_fee_raw >= 0),
    creator_net_raw NUMERIC(78, 0) NOT NULL CHECK (creator_net_raw >= 0),
    decimals INTEGER NOT NULL CHECK (decimals >= 0 AND decimals <= 18),
    transaction_signature VARCHAR(160) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_creator_gift_earnings_creator
    ON creator_gift_earnings (creator_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_creator_gift_earnings_live
    ON creator_gift_earnings (live_id, created_at DESC);

-- 3. Materialized Creator Gift Balance Projection (updated atomically on confirmed gift)
CREATE TABLE IF NOT EXISTS creator_gift_balances (
    creator_user_id VARCHAR(128) PRIMARY KEY,
    total_confirmed_gifts BIGINT NOT NULL DEFAULT 0 CHECK (total_confirmed_gifts >= 0),
    total_gross_jap BIGINT NOT NULL DEFAULT 0 CHECK (total_gross_jap >= 0),
    total_gross_raw NUMERIC(78, 0) NOT NULL DEFAULT 0 CHECK (total_gross_raw >= 0),
    total_platform_fee_raw NUMERIC(78, 0) NOT NULL DEFAULT 0 CHECK (total_platform_fee_raw >= 0),
    total_creator_net_raw NUMERIC(78, 0) NOT NULL DEFAULT 0 CHECK (total_creator_net_raw >= 0),
    last_transaction_id VARCHAR(64) REFERENCES live_gift_transactions(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. Persisted Supporter Totals & Rank Tier
CREATE TABLE IF NOT EXISTS supporter_gift_totals (
    sender_user_id VARCHAR(128) PRIMARY KEY,
    sender_display_name VARCHAR(160) NOT NULL,
    lifetime_jap BIGINT NOT NULL DEFAULT 0 CHECK (lifetime_jap >= 0),
    lifetime_raw NUMERIC(78, 0) NOT NULL DEFAULT 0 CHECK (lifetime_raw >= 0),
    total_gifts_count BIGINT NOT NULL DEFAULT 0 CHECK (total_gifts_count >= 0),
    supporter_rank VARCHAR(32) NOT NULL DEFAULT 'New Supporter'
        CHECK (supporter_rank IN ('New Supporter', 'Jap Patron', 'Golden Knight', 'Royal Guardian', 'Elephant Legend')),
    last_gifted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_supporter_gift_totals_rank
    ON supporter_gift_totals (lifetime_jap DESC);

-- 5. Persisted Creator Gift Milestones
CREATE TABLE IF NOT EXISTS creator_gift_milestones (
    creator_user_id VARCHAR(128) NOT NULL,
    milestone_id VARCHAR(32) NOT NULL,
    title VARCHAR(120) NOT NULL,
    threshold_jap BIGINT NOT NULL CHECK (threshold_jap > 0),
    achieved_transaction_id VARCHAR(64) REFERENCES live_gift_transactions(id),
    achieved_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (creator_user_id, milestone_id)
);

-- 6. Persisted Gift Replay / Highlight Records
CREATE TABLE IF NOT EXISTS live_gift_replay_highlights (
    id VARCHAR(64) PRIMARY KEY,
    live_id VARCHAR(128) NOT NULL,
    gift_transaction_id VARCHAR(64) NOT NULL UNIQUE REFERENCES live_gift_transactions(id) ON DELETE CASCADE,
    sender_user_id VARCHAR(128) NOT NULL,
    sender_display_name VARCHAR(160) NOT NULL,
    creator_user_id VARCHAR(128) NOT NULL,
    gift_id VARCHAR(64) NOT NULL REFERENCES live_gift_catalog(gift_id),
    gift_name VARCHAR(120) NOT NULL,
    total_price_jap BIGINT NOT NULL CHECK (total_price_jap > 0),
    celebration_type VARCHAR(48) NOT NULL,
    duration_ms INTEGER NOT NULL CHECK (duration_ms >= 500 AND duration_ms <= 30000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_gift_replay_highlights_live
    ON live_gift_replay_highlights (live_id, created_at DESC);

-- 7. Verified Realtime Event Audit Records (stores HMAC signature digest, NEVER the secret key)
CREATE TABLE IF NOT EXISTS live_gift_realtime_events (
    event_id VARCHAR(80) PRIMARY KEY,
    live_id VARCHAR(128) NOT NULL,
    transaction_id VARCHAR(64) NOT NULL UNIQUE REFERENCES live_gift_transactions(id) ON DELETE CASCADE,
    gift_id VARCHAR(64) NOT NULL REFERENCES live_gift_catalog(gift_id),
    payload_json JSONB NOT NULL,
    server_timestamp TIMESTAMPTZ NOT NULL,
    server_signature VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_gift_realtime_events_live
    ON live_gift_realtime_events (live_id, created_at DESC);

-- 8. Transactional Outbox for Guaranteed Multi-Instance Realtime Delivery & Retries
CREATE TABLE IF NOT EXISTS live_gift_outbox (
    id VARCHAR(64) PRIMARY KEY,
    event_id VARCHAR(80) NOT NULL UNIQUE REFERENCES live_gift_realtime_events(event_id) ON DELETE CASCADE,
    aggregate_type VARCHAR(48) NOT NULL DEFAULT 'LIVE_GIFT',
    aggregate_id VARCHAR(64) NOT NULL REFERENCES live_gift_transactions(id) ON DELETE CASCADE,
    live_id VARCHAR(128) NOT NULL,
    topic VARCHAR(128) NOT NULL,
    payload_json JSONB NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'DELIVERED', 'DEAD_LETTER')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    max_attempts INTEGER NOT NULL DEFAULT 10 CHECK (max_attempts > 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    locked_by VARCHAR(128),
    locked_at TIMESTAMPTZ,
    last_error TEXT,
    delivered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_gift_outbox_pending
    ON live_gift_outbox (status, next_attempt_at ASC)
    WHERE status IN ('PENDING', 'PROCESSING');

CREATE INDEX IF NOT EXISTS idx_live_gift_outbox_live
    ON live_gift_outbox (live_id, created_at DESC);

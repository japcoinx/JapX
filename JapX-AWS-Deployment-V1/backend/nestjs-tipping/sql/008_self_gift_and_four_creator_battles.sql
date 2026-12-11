-- Additive PostgreSQL migration 008: Self-Gift Linked Wallet Guards & 4-Creator Battle Rooms
-- Preserves 001_tip_transactions.sql through 007_jap_id_auth.sql safely.

CREATE TABLE IF NOT EXISTS user_linked_wallets (
    id VARCHAR(128) PRIMARY KEY,
    user_id VARCHAR(128) NOT NULL,
    solana_address VARCHAR(64) NOT NULL,
    wallet_role VARCHAR(32) NOT NULL DEFAULT 'LINKED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, solana_address)
);

CREATE INDEX IF NOT EXISTS idx_user_linked_wallets_solana
    ON user_linked_wallets (solana_address);

CREATE INDEX IF NOT EXISTS idx_user_linked_wallets_user
    ON user_linked_wallets (user_id);

-- Idempotent backfill from authoritative creator_wallets if already provisioned
DO $$
BEGIN
    IF to_regclass('creator_wallets') IS NOT NULL THEN
        INSERT INTO user_linked_wallets (id, user_id, solana_address, wallet_role, created_at, updated_at)
        SELECT
            'ulw_' || md5(user_id || ':' || solana_address),
            user_id,
            solana_address,
            'CREATOR',
            COALESCE(created_at, NOW()),
            COALESCE(updated_at, NOW())
        FROM creator_wallets
        WHERE solana_address IS NOT NULL
          AND length(trim(solana_address)) > 0
        ON CONFLICT (user_id, solana_address) DO NOTHING;
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS creator_battle_rooms (
    id VARCHAR(128) PRIMARY KEY,
    host_live_id VARCHAR(128) NOT NULL,
    host_user_id VARCHAR(128) NOT NULL,
    title VARCHAR(160) NOT NULL,
    mode VARCHAR(16) NOT NULL DEFAULT 'FFA',
    duration_seconds INTEGER NOT NULL DEFAULT 180,
    status VARCHAR(24) NOT NULL DEFAULT 'LOBBY',
    winner_user_id VARCHAR(128),
    winning_team VARCHAR(16),
    total_pot_jap BIGINT NOT NULL DEFAULT 0,
    sfu_provider VARCHAR(32) NOT NULL DEFAULT 'WEBRTC_SFU',
    sfu_room_id VARCHAR(160) NOT NULL,
    starts_at TIMESTAMPTZ,
    ends_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_creator_battle_rooms_live_status
    ON creator_battle_rooms (host_live_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_creator_battle_rooms_host_status
    ON creator_battle_rooms (host_user_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS creator_battle_participants (
    id VARCHAR(128) PRIMARY KEY,
    battle_id VARCHAR(128) NOT NULL REFERENCES creator_battle_rooms(id) ON DELETE CASCADE,
    slot_index INTEGER NOT NULL CHECK (slot_index BETWEEN 0 AND 3),
    user_id VARCHAR(128) NOT NULL,
    display_name VARCHAR(128) NOT NULL,
    handle VARCHAR(128),
    avatar_url TEXT,
    live_id VARCHAR(128),
    role VARCHAR(24) NOT NULL,
    team VARCHAR(16),
    status VARCHAR(24) NOT NULL,
    audio_muted BOOLEAN NOT NULL DEFAULT FALSE,
    video_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    connection_state VARCHAR(24) NOT NULL DEFAULT 'IDLE',
    score_jap BIGINT NOT NULL DEFAULT 0,
    score_raw NUMERIC(38, 0) NOT NULL DEFAULT 0,
    gifts_count INTEGER NOT NULL DEFAULT 0,
    invited_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    responded_at TIMESTAMPTZ,
    joined_at TIMESTAMPTZ,
    last_seen_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (battle_id, slot_index),
    UNIQUE (battle_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_creator_battle_participants_user_status
    ON creator_battle_participants (user_id, status, invited_at DESC);

CREATE INDEX IF NOT EXISTS idx_creator_battle_participants_battle_slot
    ON creator_battle_participants (battle_id, slot_index ASC);

CREATE TABLE IF NOT EXISTS creator_battle_gift_attributions (
    gift_transaction_id VARCHAR(128) PRIMARY KEY,
    battle_id VARCHAR(128) NOT NULL REFERENCES creator_battle_rooms(id) ON DELETE CASCADE,
    recipient_user_id VARCHAR(128) NOT NULL,
    recipient_slot_index INTEGER NOT NULL CHECK (recipient_slot_index BETWEEN 0 AND 3),
    sender_user_id VARCHAR(128) NOT NULL,
    amount_jap BIGINT NOT NULL,
    amount_raw NUMERIC(38, 0) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_creator_battle_gift_attributions_battle
    ON creator_battle_gift_attributions (battle_id, created_at DESC);

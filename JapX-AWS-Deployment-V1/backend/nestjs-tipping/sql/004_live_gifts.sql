-- PostgreSQL migration for JapX Live Gifts — Animated Creator Rewards System
-- Preserves 001_tip_transactions.sql, 002_marketplace_v2.sql, and 003_dao_governance.sql.
-- Uses NUMERIC(78, 0) for exact Solana $JAP smallest-unit accounting.

CREATE TABLE IF NOT EXISTS live_gift_catalog (
    gift_id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(48) NOT NULL,
    rarity VARCHAR(32) NOT NULL,
    price_jap INTEGER NOT NULL CHECK (price_jap > 0),
    is_fixed_price BOOLEAN NOT NULL DEFAULT FALSE,
    reference_icon_url TEXT NOT NULL,
    animation_asset_key VARCHAR(128) NOT NULL,
    sound_asset_key VARCHAR(128) NOT NULL,
    duration_ms INTEGER NOT NULL CHECK (duration_ms >= 500 AND duration_ms <= 30000),
    celebration_type VARCHAR(48) NOT NULL,
    celebration_config_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS live_gift_settings (
    settings_key VARCHAR(32) PRIMARY KEY DEFAULT 'DEFAULT',
    platform_fee_bps INTEGER NOT NULL DEFAULT 0 CHECK (platform_fee_bps >= 0 AND platform_fee_bps <= 5000),
    commission_approved BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by_admin VARCHAR(128),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS live_gift_transactions (
    id VARCHAR(64) PRIMARY KEY,
    live_id VARCHAR(128) NOT NULL,
    sender_user_id VARCHAR(128) NOT NULL,
    sender_display_name VARCHAR(160) NOT NULL,
    creator_user_id VARCHAR(128) NOT NULL,
    creator_display_name VARCHAR(160) NOT NULL,
    sender_solana_address VARCHAR(64) NOT NULL,
    recipient_solana_address VARCHAR(64) NOT NULL,
    gift_id VARCHAR(64) NOT NULL REFERENCES live_gift_catalog(gift_id),
    gift_name VARCHAR(120) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0 AND quantity <= 100),
    unit_price_jap INTEGER NOT NULL CHECK (unit_price_jap > 0),
    total_price_jap BIGINT NOT NULL CHECK (total_price_jap > 0),
    total_jap_raw NUMERIC(78, 0) NOT NULL CHECK (total_jap_raw > 0),
    decimals INTEGER NOT NULL CHECK (decimals >= 0 AND decimals <= 18),
    platform_fee_bps INTEGER NOT NULL DEFAULT 0,
    platform_fee_raw NUMERIC(78, 0) NOT NULL DEFAULT 0,
    creator_net_raw NUMERIC(78, 0) NOT NULL DEFAULT 0,
    asset_id VARCHAR(16) NOT NULL DEFAULT 'sol_jap' CHECK (asset_id = 'sol_jap'),
    mint_or_contract_address VARCHAR(64) NOT NULL,
    transaction_signature VARCHAR(160),
    idempotency_key VARCHAR(200) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'FAILED')),
    failure_reason TEXT,
    battle_id VARCHAR(64),
    replay_highlight BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    confirmed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_live_gift_tx_signature
    ON live_gift_transactions (transaction_signature)
    WHERE transaction_signature IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_live_gift_tx_live
    ON live_gift_transactions (live_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_live_gift_tx_creator
    ON live_gift_transactions (creator_user_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_live_gift_tx_sender
    ON live_gift_transactions (sender_user_id, status, created_at DESC);

CREATE TABLE IF NOT EXISTS live_gift_goals (
    id VARCHAR(64) PRIMARY KEY,
    live_id VARCHAR(128) NOT NULL,
    creator_user_id VARCHAR(128) NOT NULL,
    title VARCHAR(160) NOT NULL,
    goal_type VARCHAR(32) NOT NULL CHECK (goal_type IN ('JAP_TOTAL', 'GIFT_COUNT')),
    target_gift_id VARCHAR(64),
    target_amount BIGINT NOT NULL CHECK (target_amount > 0),
    current_amount BIGINT NOT NULL DEFAULT 0 CHECK (current_amount >= 0),
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'COMPLETED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS live_creator_battles (
    id VARCHAR(64) PRIMARY KEY,
    live_id VARCHAR(128) NOT NULL,
    left_creator_id VARCHAR(128) NOT NULL,
    left_creator_name VARCHAR(160) NOT NULL,
    right_creator_id VARCHAR(128) NOT NULL,
    right_creator_name VARCHAR(160) NOT NULL,
    left_score_jap BIGINT NOT NULL DEFAULT 0 CHECK (left_score_jap >= 0),
    right_score_jap BIGINT NOT NULL DEFAULT 0 CHECK (right_score_jap >= 0),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ENDED'))
);

CREATE TABLE IF NOT EXISTS creator_elephant_club (
    creator_user_id VARCHAR(128) PRIMARY KEY,
    awarded_by_sender_id VARCHAR(128) NOT NULL,
    awarded_by_sender_name VARCHAR(160) NOT NULL,
    gift_transaction_id VARCHAR(64) NOT NULL,
    awarded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL
);

INSERT INTO live_gift_settings (settings_key, platform_fee_bps, commission_approved, updated_by_admin)
VALUES ('DEFAULT', 0, FALSE, NULL)
ON CONFLICT (settings_key) DO NOTHING;

INSERT INTO live_gift_catalog (
    gift_id, name, category, rarity, price_jap, is_fixed_price,
    reference_icon_url, animation_asset_key, sound_asset_key,
    duration_ms, celebration_type, celebration_config_json, enabled, sort_order
) VALUES
    ('jap_blossom', 'Jap Blossom', 'Starter', 'Common', 10, TRUE, 'https://twemoji.maxcdn.com/2/svg/1f338.svg', 'anim_jap_blossom_3d', 'sfx_blossom_chime', 900, 'NONE', '{"dimOverlay":false,"particles":"petals_gold","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 1),
    ('golden_butterfly', 'Golden Butterfly', 'Starter', 'Common', 50, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f98b.svg', 'anim_golden_butterfly_3d', 'sfx_butterfly_flutter', 1200, 'NONE', '{"dimOverlay":false,"particles":"gold_sparkle","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 2),
    ('creator_crown', 'Creator Crown', 'Signature', 'Uncommon', 100, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f451.svg', 'anim_creator_crown_3d', 'sfx_royal_bell', 1500, 'SPARKLE_BURST', '{"dimOverlay":false,"particles":"crown_sparkles","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 3),
    ('rhythm_drum', 'Rhythm Drum', 'Signature', 'Uncommon', 250, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f941.svg', 'anim_rhythm_drum_3d', 'sfx_drum_beat', 2000, 'SPARKLE_BURST', '{"dimOverlay":false,"particles":"pulse_rings","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 4),
    ('phoenix_flame', 'Phoenix Flame', 'Signature', 'Rare', 500, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f525.svg', 'anim_phoenix_flame_3d', 'sfx_phoenix_whoosh', 2500, 'FLAME_BURST', '{"dimOverlay":false,"particles":"phoenix_embers","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 5),
    ('heart_of_jap', 'Heart of Jap', 'Signature', 'Rare', 1000, FALSE, 'https://twemoji.maxcdn.com/2/svg/2764-fe0f.svg', 'anim_heart_of_jap_3d', 'sfx_heart_harmony', 3000, 'SPARKLE_BURST', '{"dimOverlay":false,"particles":"ruby_gold_hearts","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 6),
    ('royal_lion', 'Royal Lion', 'Royal', 'Epic', 2500, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f981.svg', 'anim_royal_lion_3d', 'sfx_lion_roar', 3500, 'GOLDEN_SHOCKWAVE', '{"dimOverlay":false,"particles":"golden_shockwave","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 7),
    ('japx_rocket', 'JapX Rocket', 'Royal', 'Epic', 5000, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f680.svg', 'anim_japx_rocket_3d', 'sfx_rocket_launch', 4000, 'ROCKET_LAUNCH', '{"dimOverlay":false,"particles":"rocket_exhaust","fireworks":true,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 8),
    ('ocean_voyager', 'Ocean Voyager', 'Royal', 'Epic', 10000, FALSE, 'https://twemoji.maxcdn.com/2/svg/26f5.svg', 'anim_ocean_voyager_3d', 'sfx_ocean_horn', 5000, 'SKY_LIGHT_BURST', '{"dimOverlay":false,"particles":"ocean_spray_gold","fireworks":false,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 9),
    ('treasure_drop', 'Treasure Drop', 'Royal', 'Epic', 15000, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f4b0.svg', 'anim_treasure_drop_3d', 'sfx_treasure_coins', 5500, 'COIN_SHOWER', '{"dimOverlay":false,"particles":"jap_coin_shower","fireworks":false,"champagne":false,"confetti":true,"elephantClubAward":false}'::jsonb, TRUE, 10),
    ('sky_emperor', 'Sky Emperor', 'Mythic', 'Mythic', 25000, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f985.svg', 'anim_sky_emperor_3d', 'sfx_eagle_cry', 6000, 'SKY_LIGHT_BURST', '{"dimOverlay":false,"particles":"sky_rays","fireworks":true,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 11),
    ('dragon_spirit', 'Dragon Spirit', 'Mythic', 'Mythic', 50000, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f409.svg', 'anim_dragon_spirit_3d', 'sfx_dragon_roar', 7000, 'DRAGON_FIRE', '{"dimOverlay":true,"particles":"dragon_fire_sparks","fireworks":true,"champagne":false,"confetti":false,"elephantClubAward":false}'::jsonb, TRUE, 12),
    ('tree_of_life', 'Tree of Life', 'Mythic', 'Mythic', 75000, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f333.svg', 'anim_tree_of_life_3d', 'sfx_tree_orchestral', 8000, 'GOLDEN_SHOCKWAVE', '{"dimOverlay":true,"particles":"emerald_gold_leaves","fireworks":true,"champagne":false,"confetti":true,"elephantClubAward":false}'::jsonb, TRUE, 13),
    ('galaxy_throne', 'Galaxy Throne', 'Legendary', 'Legendary', 100000, FALSE, 'https://twemoji.maxcdn.com/2/svg/1f30c.svg', 'anim_galaxy_throne_3d', 'sfx_galaxy_impact', 9000, 'COSMIC_PORTAL', '{"dimOverlay":true,"particles":"cosmic_stardust","fireworks":true,"champagne":false,"confetti":true,"elephantClubAward":false}'::jsonb, TRUE, 14),
    ('great_elephant', 'THE GREAT ELEPHANT', 'Legendary', 'Grand Sovereign', 500000, TRUE, 'https://twemoji.maxcdn.com/2/svg/1f418.svg', 'anim_great_elephant_3d', 'sfx_great_elephant_fanfare', 13500, 'GREAT_ELEPHANT_EXTRAVAGANZA', '{"dimOverlay":true,"particles":"elephant_golden_burst","fireworks":true,"champagne":true,"confetti":true,"elephantClubAward":true}'::jsonb, TRUE, 15)
ON CONFLICT (gift_id) DO NOTHING;


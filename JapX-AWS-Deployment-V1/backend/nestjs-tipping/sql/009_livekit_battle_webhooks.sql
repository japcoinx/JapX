-- Additive PostgreSQL migration 009: LiveKit Battle Webhooks & Realtime Sync Events
-- Preserves 001 through 008 migration structures securely.

CREATE TABLE IF NOT EXISTS battle_livekit_webhook_events (
    event_id VARCHAR(128) PRIMARY KEY,
    event_type VARCHAR(64) NOT NULL,
    room_id VARCHAR(160) NOT NULL,
    battle_id VARCHAR(128),
    participant_identity VARCHAR(128),
    payload_json JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_battle_livekit_webhook_events_room
    ON battle_livekit_webhook_events (room_id, received_at DESC);

CREATE INDEX IF NOT EXISTS idx_battle_livekit_webhook_events_battle
    ON battle_livekit_webhook_events (battle_id, received_at DESC);

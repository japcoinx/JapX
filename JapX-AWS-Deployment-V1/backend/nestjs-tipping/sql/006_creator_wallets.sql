-- Additive PostgreSQL migration 006: Authoritative Creator Wallets Persistence
-- Preserves 001_tip_transactions.sql through 005_live_gifts_persistence_and_outbox.sql.
-- Compatible with TipTransactionRepository (`src/tips/tip-transaction.repository.ts`) and
-- LiveGiftsRepository (`src/gifts/live-gifts.repository.ts`), which both query:
--   creator_wallets (user_id, solana_address, ethereum_address, polygon_address, bitcoin_address)
-- Never drops or overwrites existing creator_wallets tables or addresses if already provisioned upstream.

CREATE TABLE IF NOT EXISTS creator_wallets (
    user_id VARCHAR(128) PRIMARY KEY,
    solana_address VARCHAR(64),
    ethereum_address VARCHAR(64),
    polygon_address VARCHAR(64),
    bitcoin_address VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE creator_wallets
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE creator_wallets
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX IF NOT EXISTS idx_creator_wallets_solana
    ON creator_wallets (solana_address)
    WHERE solana_address IS NOT NULL;

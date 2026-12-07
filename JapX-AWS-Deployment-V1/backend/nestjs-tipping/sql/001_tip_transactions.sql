-- PostgreSQL / Aurora DSQL migration for JapX Dual Tipping & Creator Wallets
-- Compatible with transactional idempotent recording and unique on-chain signature enforcement.

CREATE TABLE IF NOT EXISTS tip_transactions (
    id VARCHAR(64) PRIMARY KEY,
    sender_user_id VARCHAR(128) NOT NULL,
    creator_user_id VARCHAR(128) NOT NULL,
    content_type VARCHAR(16) NOT NULL CHECK (content_type IN ('LIVESTREAM', 'POST')),
    content_id VARCHAR(128) NOT NULL,
    asset_symbol VARCHAR(16) NOT NULL,
    network VARCHAR(32) NOT NULL,
    mint_or_contract_address VARCHAR(128),
    amount_raw NUMERIC(78, 0) NOT NULL CHECK (amount_raw > 0),
    decimals INTEGER NOT NULL CHECK (decimals >= 0 AND decimals <= 36),
    transaction_signature VARCHAR(160) NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'FAILED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    confirmed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tip_transactions_signature
    ON tip_transactions (transaction_signature);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tip_transactions_idempotency
    ON tip_transactions (idempotency_key);

CREATE INDEX IF NOT EXISTS idx_tip_transactions_content
    ON tip_transactions (content_type, content_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_tip_transactions_creator
    ON tip_transactions (creator_user_id, created_at DESC);

-- PostgreSQL migration for JapX DAO Governance & Verified Multi-Cause Voting
-- Preserves 001_tip_transactions.sql and 002_marketplace_v2.sql.
-- Uses NUMERIC(78,0) for exact integer JAP token fee accounting (no floats).

CREATE TABLE IF NOT EXISTS dao_causes (
    id VARCHAR(128) PRIMARY KEY,
    proposal_code VARCHAR(32) NOT NULL UNIQUE,
    title VARCHAR(240) NOT NULL,
    summary TEXT NOT NULL,
    category VARCHAR(80) NOT NULL,
    proposer_jap_id VARCHAR(120) NOT NULL,
    proposer_display VARCHAR(160) NOT NULL,
    impact_highlights_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    voting_fee_jap VARCHAR(32) NOT NULL DEFAULT '1',
    votes_for INTEGER NOT NULL DEFAULT 0 CHECK (votes_for >= 0),
    votes_against INTEGER NOT NULL DEFAULT 0 CHECK (votes_against >= 0),
    quorum_votes INTEGER NOT NULL DEFAULT 100 CHECK (quorum_votes > 0),
    total_fee_collected_raw NUMERIC(78, 0) NOT NULL DEFAULT 0 CHECK (total_fee_collected_raw >= 0),
    fee_decimals INTEGER NOT NULL DEFAULT 9 CHECK (fee_decimals >= 0 AND fee_decimals <= 36),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'PASSED', 'CLOSED')),
    deadline_label VARCHAR(80) NOT NULL DEFAULT 'Open Round',
    closes_at TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '14 days'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS dao_votes (
    id VARCHAR(128) PRIMARY KEY,
    cause_id VARCHAR(128) NOT NULL REFERENCES dao_causes(id) ON DELETE CASCADE,
    cause_title VARCHAR(240) NOT NULL,
    proposal_code VARCHAR(32) NOT NULL,
    voter_user_id VARCHAR(128) NOT NULL,
    jap_id_domain VARCHAR(128) NOT NULL,
    voter_wallet_address VARCHAR(128) NOT NULL,
    choice VARCHAR(16) NOT NULL CHECK (choice IN ('FOR', 'AGAINST')),
    asset_id VARCHAR(32) NOT NULL CHECK (asset_id IN ('sol_jap', 'eth_jap')),
    network VARCHAR(32) NOT NULL CHECK (network IN ('Solana', 'Ethereum')),
    fee_amount_jap VARCHAR(32) NOT NULL,
    fee_amount_raw NUMERIC(78, 0) NOT NULL CHECK (fee_amount_raw > 0),
    fee_decimals INTEGER NOT NULL CHECK (fee_decimals >= 0 AND fee_decimals <= 36),
    transaction_signature VARCHAR(160) NOT NULL UNIQUE,
    ballot_message TEXT NOT NULL,
    ballot_signature_proof TEXT NOT NULL,
    idempotency_key VARCHAR(180) NOT NULL UNIQUE,
    block_slot BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dao_vote_cause_user UNIQUE (cause_id, voter_user_id),
    CONSTRAINT uq_dao_vote_cause_japid UNIQUE (cause_id, jap_id_domain)
);

CREATE INDEX IF NOT EXISTS idx_dao_votes_voter_user ON dao_votes (voter_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_dao_votes_cause ON dao_votes (cause_id, created_at DESC);

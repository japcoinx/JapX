-- PostgreSQL migration for JAP ID Authentication Challenges & Identity Federation
-- Preserves tip_transactions, marketplace, dao_causes, live_gifts, and creator_wallets.

CREATE TABLE IF NOT EXISTS jap_id_identities (
    jap_id_domain VARCHAR(128) PRIMARY KEY,
    owner_user_id VARCHAR(128) NOT NULL,
    wallet_address VARCHAR(128) NOT NULL,
    verification_level VARCHAR(32) NOT NULL DEFAULT 'Verified Human'
        CHECK (verification_level IN ('Verified Human', 'Verified Creator', 'Business')),
    reputation_score INTEGER NOT NULL DEFAULT 850 CHECK (reputation_score >= 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_jap_id_owner_user
    ON jap_id_identities (owner_user_id);

CREATE TABLE IF NOT EXISTS jap_id_challenges (
    challenge_id VARCHAR(64) PRIMARY KEY,
    jap_id_domain VARCHAR(128) NOT NULL,
    client_id VARCHAR(128) NOT NULL,
    nonce VARCHAR(64) NOT NULL UNIQUE,
    audience VARCHAR(128) NOT NULL DEFAULT 'https://japx.app',
    expires_at TIMESTAMPTZ NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_jap_id_challenges_domain_active
    ON jap_id_challenges (jap_id_domain, consumed, expires_at DESC);

CREATE TABLE IF NOT EXISTS jap_id_audit_events (
    id VARCHAR(64) PRIMARY KEY,
    jap_id_domain VARCHAR(128) NOT NULL,
    event_type VARCHAR(48) NOT NULL
        CHECK (event_type IN ('CHALLENGE_BUILT', 'VERIFICATION_SUCCESS', 'VERIFICATION_FAILED', 'SESSION_ISSUED')),
    client_id VARCHAR(128) NOT NULL,
    details TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_jap_id_audit_domain
    ON jap_id_audit_events (jap_id_domain, created_at DESC);

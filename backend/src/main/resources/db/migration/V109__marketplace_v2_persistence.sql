-- Spring Boot Flyway Migration V109: JapX Marketplace V2 Persistence (Creator Economy, Real NFTs & Digital Rights)
-- Preserves V1 through V108 migrations. Uses integer token raw units (NUMERIC(78,0)) for JAP precision.
-- Zero private keys or custodial secrets stored in database; media/metadata store S3/IPFS URLs + SHA-256 hashes.

CREATE TABLE IF NOT EXISTS marketplace_categories (
    id VARCHAR(64) PRIMARY KEY,
    slug VARCHAR(64) NOT NULL UNIQUE,
    display_name VARCHAR(120) NOT NULL,
    asset_type VARCHAR(32) NOT NULL CHECK (asset_type IN ('NFT_ART', 'MUSIC', 'MODEL_PHOTO', 'VIDEO')),
    description TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_collections (
    id VARCHAR(64) PRIMARY KEY,
    creator_user_id VARCHAR(128) NOT NULL,
    name VARCHAR(160) NOT NULL,
    slug VARCHAR(160) NOT NULL UNIQUE,
    description TEXT NOT NULL DEFAULT '',
    cover_image_url TEXT,
    asset_type VARCHAR(32) NOT NULL CHECK (asset_type IN ('NFT_ART', 'MUSIC', 'MODEL_PHOTO', 'VIDEO')),
    network VARCHAR(32),
    contract_address VARCHAR(128),
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_listings (
    id VARCHAR(64) PRIMARY KEY,
    creator_user_id VARCHAR(128) NOT NULL,
    creator_handle VARCHAR(128) NOT NULL,
    collection_id VARCHAR(64) REFERENCES marketplace_collections(id) ON DELETE SET NULL,
    category_id VARCHAR(64) REFERENCES marketplace_categories(id) ON DELETE SET NULL,
    asset_type VARCHAR(32) NOT NULL CHECK (asset_type IN ('NFT_ART', 'MUSIC', 'MODEL_PHOTO', 'VIDEO')),
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    preview_image_url TEXT NOT NULL,
    protected_preview_url TEXT,
    primary_media_id VARCHAR(64),
    licence_type VARCHAR(64) NOT NULL,
    price_jap_raw NUMERIC(78, 0) NOT NULL CHECK (price_jap_raw > 0),
    price_jap_decimals INTEGER NOT NULL DEFAULT 6 CHECK (price_jap_decimals >= 0 AND price_jap_decimals <= 36),
    payment_asset_id VARCHAR(32) NOT NULL DEFAULT 'sol_jap',
    network VARCHAR(32) NOT NULL DEFAULT 'Solana',
    seller_wallet_address VARCHAR(128) NOT NULL,
    royalty_bps INTEGER NOT NULL DEFAULT 500 CHECK (royalty_bps >= 0 AND royalty_bps <= 5000),
    supply_total INTEGER NOT NULL DEFAULT 1 CHECK (supply_total >= 1),
    supply_remaining INTEGER NOT NULL DEFAULT 1 CHECK (supply_remaining >= 0),
    is_for_sale BOOLEAN NOT NULL DEFAULT TRUE,
    is_exclusive BOOLEAN NOT NULL DEFAULT FALSE,
    has_active_purchases BOOLEAN NOT NULL DEFAULT FALSE,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'PENDING', 'VERIFIED', 'SUSPENDED')),
    is_verified_seller BOOLEAN NOT NULL DEFAULT FALSE,
    moderation_status VARCHAR(32) NOT NULL DEFAULT 'PENDING_REVIEW'
        CHECK (moderation_status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'FLAGGED', 'APPEALED')),
    listing_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT'
        CHECK (listing_status IN ('DRAFT', 'PUBLISHED', 'SOLD_OUT', 'PAUSED', 'REMOVED', 'SUSPENDED')),
    copyright_notice TEXT NOT NULL DEFAULT '',
    tags_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    views_count BIGINT NOT NULL DEFAULT 0,
    preview_plays_count BIGINT NOT NULL DEFAULT 0,
    purchases_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_media (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    uploader_user_id VARCHAR(128) NOT NULL,
    media_role VARCHAR(32) NOT NULL CHECK (media_role IN ('PREVIEW', 'MASTER_LOCKED', 'THUMBNAIL', 'RELEASE_DOC', 'EVIDENCE', 'IPFS_METADATA')),
    mime_type VARCHAR(128) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_size_bytes BIGINT NOT NULL CHECK (file_size_bytes > 0),
    content_sha256 CHAR(64) NOT NULL,
    storage_key TEXT NOT NULL,
    public_preview_url TEXT,
    locked_object_key TEXT,
    ipfs_cid VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_nfts (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    creator_user_id VARCHAR(128) NOT NULL,
    network VARCHAR(32) NOT NULL,
    token_standard VARCHAR(16) NOT NULL CHECK (token_standard IN ('ERC-721', 'ERC-1155', 'SPL-NFT')),
    contract_address VARCHAR(128) NOT NULL,
    token_id VARCHAR(128),
    mint_status VARCHAR(32) NOT NULL DEFAULT 'PREPARED'
        CHECK (mint_status IN ('PREPARED', 'PENDING_TX', 'MINTED', 'FAILED')),
    mint_tx_hash VARCHAR(160),
    owner_wallet_address VARCHAR(128),
    metadata_uri TEXT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    licence_reference VARCHAR(128) NOT NULL,
    metadata_json JSONB NOT NULL,
    verified_block_number BIGINT,
    minted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_marketplace_nfts_contract_token
    ON marketplace_nfts (network, contract_address, token_id)
    WHERE token_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS marketplace_music_rights (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    rights_category VARCHAR(48) NOT NULL CHECK (rights_category IN (
        'MASTER_RIGHTS', 'PUBLISHING_RIGHTS', 'SYNC_LICENCE',
        'COMMERCIAL_LICENCE', 'BEAT_INSTRUMENTAL_LICENCE',
        'DISTRIBUTION_RIGHTS', 'COPYRIGHT_ASSIGNMENT'
    )),
    artist_name VARCHAR(160) NOT NULL,
    track_title VARCHAR(200) NOT NULL,
    album_title VARCHAR(200),
    isrc_code VARCHAR(32),
    bpm INTEGER,
    duration_seconds INTEGER NOT NULL CHECK (duration_seconds > 0),
    master_split_bps INTEGER NOT NULL CHECK (master_split_bps >= 0 AND master_split_bps <= 10000),
    publishing_split_bps INTEGER NOT NULL CHECK (publishing_split_bps >= 0 AND publishing_split_bps <= 10000),
    collaborators_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    territory VARCHAR(120) NOT NULL DEFAULT 'Worldwide',
    duration_term VARCHAR(120) NOT NULL DEFAULT 'Perpetual',
    commercial_use_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    stems_included BOOLEAN NOT NULL DEFAULT FALSE,
    copyright_assignment_included BOOLEAN NOT NULL DEFAULT FALSE,
    authority_declaration TEXT NOT NULL,
    protected_preview_url TEXT NOT NULL,
    locked_master_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_model_releases (
    id VARCHAR(64) PRIMARY KEY,
    creator_user_id VARCHAR(128) NOT NULL,
    model_legal_name VARCHAR(160) NOT NULL,
    model_stage_name VARCHAR(160) NOT NULL,
    photographer_name VARCHAR(160) NOT NULL,
    model_age_verified BOOLEAN NOT NULL CHECK (model_age_verified = TRUE),
    consent_signed BOOLEAN NOT NULL CHECK (consent_signed = TRUE),
    release_document_url TEXT NOT NULL,
    release_document_sha256 CHAR(64) NOT NULL,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'PENDING'
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED')),
    signed_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_photo_rights (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    licence_category VARCHAR(48) NOT NULL CHECK (licence_category IN (
        'MAGAZINE_COVER_LICENCE', 'EDITORIAL_FEATURE_LICENCE',
        'FASHION_CAMPAIGN_LICENCE', 'BRAND_AMBASSADOR_LICENCE',
        'COMMERCIAL_ADVERTISING_LICENCE', 'EXCLUSIVE_IMAGE_RIGHTS',
        'STOCK_MEDIA_LICENCE'
    )),
    photographer_name VARCHAR(160) NOT NULL,
    photographer_copyright_retained BOOLEAN NOT NULL DEFAULT TRUE,
    model_name VARCHAR(160) NOT NULL,
    model_release_id VARCHAR(64) NOT NULL REFERENCES marketplace_model_releases(id),
    content_style VARCHAR(64) NOT NULL DEFAULT 'EDITORIAL',
    usage_scope TEXT NOT NULL,
    territory VARCHAR(120) NOT NULL DEFAULT 'Worldwide',
    duration_term VARCHAR(120) NOT NULL DEFAULT '12 Months',
    is_exclusive BOOLEAN NOT NULL DEFAULT FALSE,
    exclusive_locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_video_rights (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    licence_category VARCHAR(48) NOT NULL CHECK (licence_category IN (
        'COMMERCIAL_LICENCE', 'EXCLUSIVE_RIGHTS', 'EDITORIAL_LICENCE',
        'STOCK_FOOTAGE_LICENCE', 'COPYRIGHT_ASSIGNMENT'
    )),
    resolution VARCHAR(32) NOT NULL,
    frame_rate INTEGER NOT NULL CHECK (frame_rate > 0),
    duration_seconds INTEGER NOT NULL CHECK (duration_seconds > 0),
    aspect_ratio VARCHAR(16) NOT NULL DEFAULT '16:9',
    audio_included BOOLEAN NOT NULL DEFAULT TRUE,
    territory VARCHAR(120) NOT NULL DEFAULT 'Worldwide',
    duration_term VARCHAR(120) NOT NULL DEFAULT 'Perpetual',
    protected_preview_url TEXT NOT NULL,
    locked_master_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_rights_evidence (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    submitted_by_user_id VARCHAR(128) NOT NULL,
    evidence_type VARCHAR(48) NOT NULL,
    document_url TEXT NOT NULL,
    document_sha256 CHAR(64) NOT NULL,
    notes TEXT NOT NULL DEFAULT '',
    review_status VARCHAR(32) NOT NULL DEFAULT 'PENDING'
        CHECK (review_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_purchases (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id),
    buyer_user_id VARCHAR(128) NOT NULL,
    seller_user_id VARCHAR(128) NOT NULL,
    buyer_wallet_address VARCHAR(128) NOT NULL,
    seller_wallet_address VARCHAR(128) NOT NULL,
    asset_id VARCHAR(32) NOT NULL,
    network VARCHAR(32) NOT NULL,
    total_paid_raw NUMERIC(78, 0) NOT NULL CHECK (total_paid_raw > 0),
    platform_fee_raw NUMERIC(78, 0) NOT NULL CHECK (platform_fee_raw >= 0),
    royalty_amount_raw NUMERIC(78, 0) NOT NULL DEFAULT 0,
    seller_payout_raw NUMERIC(78, 0) NOT NULL CHECK (seller_payout_raw >= 0),
    decimals INTEGER NOT NULL DEFAULT 6,
    transaction_signature VARCHAR(160) NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL,
    settlement_state VARCHAR(32) NOT NULL CHECK (settlement_state IN (
        'AWAITING_CONFIRMATION', 'PAYMENT_PENDING', 'PAYMENT_CONFIRMED',
        'RIGHTS_BEING_ASSIGNED', 'COMPLETED', 'REFUNDED', 'DISPUTED'
    )),
    licence_accepted BOOLEAN NOT NULL CHECK (licence_accepted = TRUE),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_marketplace_purchases_tx_sig
    ON marketplace_purchases (transaction_signature);

CREATE UNIQUE INDEX IF NOT EXISTS uq_marketplace_purchases_idempotency
    ON marketplace_purchases (idempotency_key);

CREATE TABLE IF NOT EXISTS marketplace_licences (
    id VARCHAR(64) PRIMARY KEY,
    purchase_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_purchases(id) ON DELETE CASCADE,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id),
    buyer_user_id VARCHAR(128) NOT NULL,
    seller_user_id VARCHAR(128) NOT NULL,
    licence_type VARCHAR(64) NOT NULL,
    certificate_code VARCHAR(64) NOT NULL UNIQUE,
    territory VARCHAR(120) NOT NULL,
    duration_term VARCHAR(120) NOT NULL,
    is_exclusive BOOLEAN NOT NULL DEFAULT FALSE,
    copyright_transferred BOOLEAN NOT NULL DEFAULT FALSE,
    rights_summary TEXT NOT NULL,
    certificate_json JSONB NOT NULL,
    locked_download_granted BOOLEAN NOT NULL DEFAULT TRUE,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_payments (
    id VARCHAR(64) PRIMARY KEY,
    purchase_id VARCHAR(64) NOT NULL REFERENCES marketplace_purchases(id) ON DELETE CASCADE,
    asset_id VARCHAR(32) NOT NULL,
    network VARCHAR(32) NOT NULL,
    mint_or_contract_address VARCHAR(128),
    sender_address VARCHAR(128) NOT NULL,
    recipient_address VARCHAR(128) NOT NULL,
    amount_raw NUMERIC(78, 0) NOT NULL CHECK (amount_raw > 0),
    decimals INTEGER NOT NULL DEFAULT 6,
    transaction_signature VARCHAR(160) NOT NULL UNIQUE,
    block_slot BIGINT,
    verification_status VARCHAR(32) NOT NULL CHECK (verification_status IN ('PENDING', 'VERIFIED', 'FAILED')),
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_escrow (
    id VARCHAR(64) PRIMARY KEY,
    purchase_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_purchases(id) ON DELETE CASCADE,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id),
    amount_raw NUMERIC(78, 0) NOT NULL CHECK (amount_raw >= 0),
    escrow_status VARCHAR(32) NOT NULL CHECK (escrow_status IN ('HELD', 'RELEASED', 'REFUNDED', 'DISPUTED')),
    release_eligible_at TIMESTAMPTZ,
    released_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_payouts (
    id VARCHAR(64) PRIMARY KEY,
    purchase_id VARCHAR(64) NOT NULL REFERENCES marketplace_purchases(id) ON DELETE CASCADE,
    recipient_user_id VARCHAR(128) NOT NULL,
    recipient_wallet_address VARCHAR(128) NOT NULL,
    payout_role VARCHAR(32) NOT NULL CHECK (payout_role IN ('SELLER', 'COLLABORATOR', 'PLATFORM_FEE', 'ROYALTY')),
    amount_raw NUMERIC(78, 0) NOT NULL CHECK (amount_raw >= 0),
    payout_status VARCHAR(32) NOT NULL CHECK (payout_status IN ('PENDING', 'SETTLED', 'HELD', 'FAILED')),
    payout_tx_hash VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    settled_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS marketplace_royalties (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    recipient_user_id VARCHAR(128) NOT NULL,
    recipient_wallet_address VARCHAR(128) NOT NULL,
    role_label VARCHAR(64) NOT NULL,
    share_bps INTEGER NOT NULL CHECK (share_bps > 0 AND share_bps <= 10000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_moderation (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    reporter_user_id VARCHAR(128),
    source VARCHAR(32) NOT NULL CHECK (source IN ('AUTOMATED', 'USER_REPORT', 'ADMIN_REVIEW', 'APPEAL')),
    reason_code VARCHAR(64) NOT NULL,
    details TEXT NOT NULL DEFAULT '',
    decision VARCHAR(32) NOT NULL CHECK (decision IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'QUARANTINED', 'APPEALED')),
    reviewer_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS marketplace_disputes (
    id VARCHAR(64) PRIMARY KEY,
    purchase_id VARCHAR(64) NOT NULL REFERENCES marketplace_purchases(id) ON DELETE CASCADE,
    opened_by_user_id VARCHAR(128) NOT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('OPEN', 'UNDER_REVIEW', 'RESOLVED_BUYER_REFUND', 'RESOLVED_SELLER_PAYOUT')),
    resolution_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS marketplace_reviews (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    purchase_id VARCHAR(64) NOT NULL UNIQUE REFERENCES marketplace_purchases(id) ON DELETE CASCADE,
    reviewer_user_id VARCHAR(128) NOT NULL,
    rating INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS marketplace_analytics_events (
    id VARCHAR(64) PRIMARY KEY,
    listing_id VARCHAR(64) NOT NULL REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    actor_user_id VARCHAR(128),
    event_type VARCHAR(32) NOT NULL CHECK (event_type IN ('VIEW', 'PREVIEW_PLAY', 'CHECKOUT_STARTED', 'PURCHASE_COMPLETED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_marketplace_listings_discovery
    ON marketplace_listings (listing_status, moderation_status, asset_type, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_marketplace_listings_creator
    ON marketplace_listings (creator_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_marketplace_purchases_buyer
    ON marketplace_purchases (buyer_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_marketplace_purchases_seller
    ON marketplace_purchases (seller_user_id, created_at DESC);

INSERT INTO marketplace_categories (id, slug, display_name, asset_type, description, sort_order)
VALUES
    ('cat_nft_art', 'nfts-and-art', 'NFTs & Digital Art', 'NFT_ART', 'Verified ERC-721 / ERC-1155 digital artworks and collectibles', 1),
    ('cat_music', 'music-rights', 'Music & Song Rights', 'MUSIC', 'Masters, publishing, sync, beats, and distribution rights', 2),
    ('cat_models', 'models-and-photos', 'Models & Cover Rights', 'MODEL_PHOTO', 'Commercial model photography, editorial, and magazine cover licences', 3),
    ('cat_videos', 'videos-and-media', 'Videos & Footage', 'VIDEO', 'Original 4K stock footage, brand visuals, and video media licences', 4)
ON CONFLICT (id) DO NOTHING;

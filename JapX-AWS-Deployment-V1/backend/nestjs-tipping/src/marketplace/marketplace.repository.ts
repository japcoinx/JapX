import { ConflictException, Injectable, OnModuleDestroy } from '@nestjs/common';
import { Pool } from 'pg';
import * as crypto from 'node:crypto';
import {
  AssetType,
  ListingStatus,
  LicenceCertificateRecord,
  MarketplaceCategoryRecord,
  MarketplaceCollectionRecord,
  MarketplaceListingRecord,
  MarketplaceMediaRecord,
  MarketplaceNftRecord,
  MarketplacePurchaseRecord,
  ModelReleaseRecord,
  ModerationRecord,
  ModerationStatus,
  MusicRightsRecord,
  PhotoRightsRecord,
  RoyaltyRecord,
  VerificationStatus,
  VideoRightsRecord,
  describeLicenceRights,
  formatJapRaw,
  toReadableLicenceLabel,
} from './marketplace.types';

export interface SellerProfileRecord {
  userId: string;
  handle: string;
  isVerifiedSeller: boolean;
  verificationStatus: VerificationStatus;
  strikesCount: number;
  suspended: boolean;
}

export interface CreateListingInput {
  creatorUserId: string;
  creatorHandle: string;
  collectionId?: string | null;
  categoryId?: string | null;
  assetType: AssetType;
  title: string;
  description: string;
  previewImageUrl: string;
  protectedPreviewUrl?: string | null;
  primaryMediaId?: string | null;
  licenceType: string;
  priceJapRaw: string;
  priceJapDecimals: number;
  paymentAssetId: string;
  network: string;
  sellerWalletAddress: string;
  royaltyBps: number;
  supplyTotal: number;
  isExclusive: boolean;
  copyrightNotice: string;
  tags: string[];
  moderationStatus?: ModerationStatus;
  listingStatus?: ListingStatus;
  verificationStatus?: VerificationStatus;
  isVerifiedSeller?: boolean;
}

@Injectable()
export class MarketplaceRepository implements OnModuleDestroy {
  private readonly pool: Pool | null;

  private readonly categories = new Map<string, MarketplaceCategoryRecord>();
  private readonly collections = new Map<string, MarketplaceCollectionRecord>();
  private readonly sellers = new Map<string, SellerProfileRecord>();
  private readonly listings = new Map<string, MarketplaceListingRecord>();
  private readonly media = new Map<string, MarketplaceMediaRecord>();
  private readonly musicRights = new Map<string, MusicRightsRecord>();
  private readonly modelReleases = new Map<string, ModelReleaseRecord>();
  private readonly photoRights = new Map<string, PhotoRightsRecord>();
  private readonly videoRights = new Map<string, VideoRightsRecord>();
  private readonly nfts = new Map<string, MarketplaceNftRecord>();
  private readonly royalties = new Map<string, RoyaltyRecord[]>();
  private readonly purchases = new Map<string, MarketplacePurchaseRecord>();
  private readonly purchaseByIdem = new Map<string, string>();
  private readonly purchaseBySig = new Map<string, string>();
  private readonly certificates = new Map<string, LicenceCertificateRecord>();
  private readonly moderationLogs = new Map<string, ModerationRecord[]>();

  constructor(databaseUrl: string | undefined = process.env.DATABASE_URL) {
    this.pool = databaseUrl && databaseUrl.trim().length > 0
      ? new Pool({
          connectionString: databaseUrl,
          max: 12,
        })
      : null;
    this.seedDefaultCategories();
  }

  private seedDefaultCategories(): void {
    const defaults: MarketplaceCategoryRecord[] = [
      {
        id: 'cat_nft_art',
        slug: 'nfts-and-art',
        displayName: 'NFTs & Digital Art',
        assetType: 'NFT_ART',
        description: 'Verified ERC-721 / ERC-1155 digital artworks and collectibles',
        sortOrder: 1,
      },
      {
        id: 'cat_music',
        slug: 'music-rights',
        displayName: 'Music & Song Rights',
        assetType: 'MUSIC',
        description: 'Masters, publishing, sync, beats, and distribution rights',
        sortOrder: 2,
      },
      {
        id: 'cat_models',
        slug: 'models-and-photos',
        displayName: 'Models & Cover Rights',
        assetType: 'MODEL_PHOTO',
        description: 'Commercial model photography, editorial, and magazine cover licences',
        sortOrder: 3,
      },
      {
        id: 'cat_videos',
        slug: 'videos-and-media',
        displayName: 'Videos & Footage',
        assetType: 'VIDEO',
        description: 'Original 4K stock footage, brand visuals, and video media licences',
        sortOrder: 4,
      },
    ];
    for (const c of defaults) {
      this.categories.set(c.id, c);
    }
  }

  async onModuleDestroy(): Promise<void> {
    if (this.pool) {
      await this.pool.end();
    }
  }

  upsertSellerProfile(profile: SellerProfileRecord): SellerProfileRecord {
    this.sellers.set(profile.userId, profile);
    if (this.pool) {
      this.pool.query(
        `INSERT INTO marketplace_sellers (user_id, handle, is_verified_seller, verification_status, strikes_count, suspended)
         VALUES ($1,$2,$3,$4,$5,$6)
         ON CONFLICT (user_id) DO UPDATE SET
           handle = EXCLUDED.handle,
           is_verified_seller = EXCLUDED.is_verified_seller,
           verification_status = EXCLUDED.verification_status,
           strikes_count = EXCLUDED.strikes_count,
           suspended = EXCLUDED.suspended`,
        [
          profile.userId,
          profile.handle,
          profile.isVerifiedSeller,
          profile.verificationStatus,
          profile.strikesCount,
          profile.suspended,
        ],
      ).catch(() => {});
    }
    return profile;
  }

  getSellerProfile(userId: string): SellerProfileRecord {
    return (
      this.sellers.get(userId) ?? {
        userId,
        handle: `@${userId}`,
        isVerifiedSeller: false,
        verificationStatus: 'UNVERIFIED',
        strikesCount: 0,
        suspended: false,
      }
    );
  }

  listCategories(): MarketplaceCategoryRecord[] {
    return Array.from(this.categories.values()).sort((a, b) => a.sortOrder - b.sortOrder);
  }

  listCollections(creatorUserId?: string): MarketplaceCollectionRecord[] {
    const items = Array.from(this.collections.values());
    return creatorUserId ? items.filter((c) => c.creatorUserId === creatorUserId) : items;
  }

  async createCollection(input: {
    creatorUserId: string;
    name: string;
    description?: string;
    coverImageUrl?: string | null;
    assetType: AssetType;
    network?: string | null;
    contractAddress?: string | null;
  }): Promise<MarketplaceCollectionRecord> {
    const id = `col_${crypto.randomUUID()}`;
    const slugBase = input.name
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '')
      .slice(0, 64);
    const slug = `${slugBase || 'collection'}-${id.slice(-6)}`;
    const seller = this.getSellerProfile(input.creatorUserId);
    const record: MarketplaceCollectionRecord = {
      id,
      creatorUserId: input.creatorUserId,
      name: input.name.trim(),
      slug,
      description: input.description?.trim() ?? '',
      coverImageUrl: input.coverImageUrl ?? null,
      assetType: input.assetType,
      network: input.network ?? null,
      contractAddress: input.contractAddress ?? null,
      isVerified: seller.isVerifiedSeller && seller.verificationStatus === 'VERIFIED',
      createdAt: new Date().toISOString(),
    };
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_collections (id, creator_user_id, name, slug, description, cover_image_url, asset_type, network, contract_address, is_verified)
         VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10)`,
        [
          record.id,
          record.creatorUserId,
          record.name,
          record.slug,
          record.description,
          record.coverImageUrl,
          record.assetType,
          record.network,
          record.contractAddress,
          record.isVerified,
        ],
      );
    }
    this.collections.set(id, record);
    return record;
  }

  async saveMedia(record: MarketplaceMediaRecord): Promise<MarketplaceMediaRecord> {
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_media (id, listing_id, uploader_user_id, media_role, mime_type, file_name, file_size_bytes, content_sha256, storage_key, public_preview_url, locked_object_key, ipfs_cid)
         VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12)`,
        [
          record.id,
          record.listingId,
          record.uploaderUserId,
          record.mediaRole,
          record.mimeType,
          record.fileName,
          record.fileSizeBytes,
          record.contentSha256,
          record.storageKey,
          record.publicPreviewUrl,
          record.lockedObjectKey,
          record.ipfsCid,
        ],
      );
    }
    this.media.set(record.id, record);
    return record;
  }

  getMediaById(id: string): MarketplaceMediaRecord | null {
    return this.media.get(id) ?? null;
  }

  async createListing(input: CreateListingInput): Promise<MarketplaceListingRecord> {
    const id = `lst_${crypto.randomUUID()}`;
    const now = new Date().toISOString();
    const seller = this.getSellerProfile(input.creatorUserId);
    const verifiedSeller = Boolean(
      input.isVerifiedSeller ?? (seller.isVerifiedSeller && seller.verificationStatus === 'VERIFIED'),
    );
    const verificationStatus: VerificationStatus =
      input.verificationStatus ?? (verifiedSeller ? 'VERIFIED' : seller.verificationStatus);

    const record: MarketplaceListingRecord = {
      id,
      creatorUserId: input.creatorUserId,
      creatorHandle: input.creatorHandle,
      collectionId: input.collectionId ?? null,
      categoryId: input.categoryId ?? null,
      assetType: input.assetType,
      title: input.title,
      description: input.description,
      previewImageUrl: input.previewImageUrl,
      protectedPreviewUrl: input.protectedPreviewUrl ?? null,
      primaryMediaId: input.primaryMediaId ?? null,
      licenceType: input.licenceType as MarketplaceListingRecord['licenceType'],
      licenceDisplayLabel: toReadableLicenceLabel(input.licenceType),
      rightsSummary: describeLicenceRights(input.licenceType),
      priceJapRaw: input.priceJapRaw,
      priceJapFormatted: formatJapRaw(input.priceJapRaw, input.priceJapDecimals),
      priceJapDecimals: input.priceJapDecimals,
      paymentAssetId: input.paymentAssetId,
      network: input.network,
      sellerWalletAddress: input.sellerWalletAddress,
      royaltyBps: input.royaltyBps,
      supplyTotal: input.supplyTotal,
      supplyRemaining: input.supplyTotal,
      isForSale: input.listingStatus !== 'PAUSED' && input.listingStatus !== 'REMOVED',
      isExclusive: input.isExclusive,
      hasActivePurchases: false,
      verificationStatus,
      isVerifiedSeller: verifiedSeller,
      moderationStatus: input.moderationStatus ?? 'PENDING_REVIEW',
      listingStatus: input.listingStatus ?? 'DRAFT',
      copyrightNotice: input.copyrightNotice,
      tags: input.tags,
      viewsCount: 0,
      previewPlaysCount: 0,
      purchasesCount: 0,
      nft: null,
      musicRights: null,
      photoRights: null,
      videoRights: null,
      createdAt: now,
      updatedAt: now,
    };

    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_listings (
           id, creator_user_id, creator_handle, collection_id, category_id, asset_type,
           title, description, preview_image_url, protected_preview_url, primary_media_id,
           licence_type, price_jap_raw, price_jap_decimals, payment_asset_id, network,
           seller_wallet_address, royalty_bps, supply_total, supply_remaining, is_for_sale,
           is_exclusive, has_active_purchases, verification_status, is_verified_seller,
           moderation_status, listing_status, copyright_notice, tags_json
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18,$19,$20,$21,$22,$23,$24,$25,$26,$27,$28,$29::jsonb)`,
        [
          record.id,
          record.creatorUserId,
          record.creatorHandle,
          record.collectionId,
          record.categoryId,
          record.assetType,
          record.title,
          record.description,
          record.previewImageUrl,
          record.protectedPreviewUrl,
          record.primaryMediaId,
          record.licenceType,
          record.priceJapRaw,
          record.priceJapDecimals,
          record.paymentAssetId,
          record.network,
          record.sellerWalletAddress,
          record.royaltyBps,
          record.supplyTotal,
          record.supplyRemaining,
          record.isForSale,
          record.isExclusive,
          record.hasActivePurchases,
          record.verificationStatus,
          record.isVerifiedSeller,
          record.moderationStatus,
          record.listingStatus,
          record.copyrightNotice,
          JSON.stringify(record.tags),
        ],
      );
    }

    this.listings.set(id, record);
    return this.hydrateListingSync(record);
  }

  getRawListing(id: string): MarketplaceListingRecord | null {
    const found = this.listings.get(id);
    return found ? this.hydrateListingSync(found) : null;
  }

  listAllRawListings(): MarketplaceListingRecord[] {
    return Array.from(this.listings.values()).map((l) => this.hydrateListingSync(l));
  }

  private hydrateListingSync(base: MarketplaceListingRecord): MarketplaceListingRecord {
    const music = this.musicRights.get(base.id);
    const photo = this.photoRights.get(base.id) ?? null;
    const video = this.videoRights.get(base.id);
    const nft = this.nfts.get(base.id) ?? null;
    return {
      ...base,
      musicRights: music
        ? (() => {
            const { lockedMasterKey: _omit, ...pub } = music;
            return pub;
          })()
        : null,
      photoRights: photo,
      videoRights: video
        ? (() => {
            const { lockedMasterKey: _omit, ...pub } = video;
            return pub;
          })()
        : null,
      nft,
    };
  }

  async updateListing(
    id: string,
    patch: Partial<MarketplaceListingRecord>,
  ): Promise<MarketplaceListingRecord> {
    const current = this.getRawListing(id);
    if (!current) {
      throw new Error(`Listing ${id} not found.`);
    }
    const updated: MarketplaceListingRecord = {
      ...current,
      ...patch,
      licenceDisplayLabel: patch.licenceType
        ? toReadableLicenceLabel(patch.licenceType)
        : current.licenceDisplayLabel,
      rightsSummary: patch.licenceType
        ? describeLicenceRights(patch.licenceType)
        : current.rightsSummary,
      priceJapFormatted:
        patch.priceJapRaw !== undefined
          ? formatJapRaw(patch.priceJapRaw, patch.priceJapDecimals ?? current.priceJapDecimals)
          : current.priceJapFormatted,
      updatedAt: new Date().toISOString(),
    };
    this.listings.set(id, updated);
    if (this.pool) {
      await this.pool.query(
        `UPDATE marketplace_listings
         SET title = $2, description = $3, price_jap_raw = $4, licence_type = $5,
             is_for_sale = $6, supply_remaining = $7, has_active_purchases = $8,
             moderation_status = $9, listing_status = $10, views_count = $11,
             preview_plays_count = $12, purchases_count = $13, updated_at = NOW()
         WHERE id = $1`,
        [
          id,
          updated.title,
          updated.description,
          updated.priceJapRaw,
          updated.licenceType,
          updated.isForSale,
          updated.supplyRemaining,
          updated.hasActivePurchases,
          updated.moderationStatus,
          updated.listingStatus,
          updated.viewsCount,
          updated.previewPlaysCount,
          updated.purchasesCount,
        ],
      );
    }
    return this.hydrateListingSync(updated);
  }

  async saveMusicRights(record: MusicRightsRecord): Promise<MusicRightsRecord> {
    this.musicRights.set(record.listingId, record);
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_music_rights (
           id, listing_id, rights_category, artist_name, track_title, album_title, isrc_code,
           bpm, duration_seconds, master_split_bps, publishing_split_bps, collaborators_json,
           territory, duration_term, commercial_use_allowed, stems_included,
           copyright_assignment_included, authority_declaration, protected_preview_url, locked_master_key
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12::jsonb,$13,$14,$15,$16,$17,$18,$19,$20)
         ON CONFLICT (listing_id) DO UPDATE SET
           rights_category = EXCLUDED.rights_category,
           collaborators_json = EXCLUDED.collaborators_json,
           protected_preview_url = EXCLUDED.protected_preview_url`,
        [
          record.id,
          record.listingId,
          record.rightsCategory,
          record.artistName,
          record.trackTitle,
          record.albumTitle,
          record.isrcCode,
          record.bpm,
          record.durationSeconds,
          record.masterSplitBps,
          record.publishingSplitBps,
          JSON.stringify(record.collaborators),
          record.territory,
          record.durationTerm,
          record.commercialUseAllowed,
          record.stemsIncluded,
          record.copyrightAssignmentIncluded,
          record.authorityDeclaration,
          record.protectedPreviewUrl,
          record.lockedMasterKey,
        ],
      );
    }
    return record;
  }

  getMusicRightsInternal(listingId: string): MusicRightsRecord | null {
    return this.musicRights.get(listingId) ?? null;
  }

  async saveModelRelease(record: ModelReleaseRecord): Promise<ModelReleaseRecord> {
    this.modelReleases.set(record.id, record);
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_model_releases (
           id, creator_user_id, model_legal_name, model_stage_name, photographer_name,
           model_age_verified, consent_signed, release_document_url, release_document_sha256,
           verification_status, signed_date
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11)
         ON CONFLICT (id) DO UPDATE SET verification_status = EXCLUDED.verification_status`,
        [
          record.id,
          record.creatorUserId,
          record.modelLegalName,
          record.modelStageName,
          record.photographerName,
          record.modelAgeVerified,
          record.consentSigned,
          record.releaseDocumentUrl,
          record.releaseDocumentSha256,
          record.verificationStatus,
          record.signedDate,
        ],
      );
    }
    return record;
  }

  getModelRelease(id: string): ModelReleaseRecord | null {
    return this.modelReleases.get(id) ?? null;
  }

  async savePhotoRights(record: PhotoRightsRecord): Promise<PhotoRightsRecord> {
    this.photoRights.set(record.listingId, record);
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_photo_rights (
           id, listing_id, licence_category, photographer_name, photographer_copyright_retained,
           model_name, model_release_id, content_style, usage_scope, territory, duration_term,
           is_exclusive, exclusive_locked_until
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13)
         ON CONFLICT (listing_id) DO UPDATE SET
           licence_category = EXCLUDED.licence_category,
           usage_scope = EXCLUDED.usage_scope,
           is_exclusive = EXCLUDED.is_exclusive,
           exclusive_locked_until = EXCLUDED.exclusive_locked_until`,
        [
          record.id,
          record.listingId,
          record.licenceCategory,
          record.photographerName,
          record.photographerCopyrightRetained,
          record.modelName,
          record.modelReleaseId,
          record.contentStyle,
          record.usageScope,
          record.territory,
          record.durationTerm,
          record.isExclusive,
          record.exclusiveLockedUntil,
        ],
      );
    }
    return record;
  }

  listPhotoRights(): PhotoRightsRecord[] {
    return Array.from(this.photoRights.values());
  }

  async saveVideoRights(record: VideoRightsRecord): Promise<VideoRightsRecord> {
    this.videoRights.set(record.listingId, record);
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_video_rights (
           id, listing_id, licence_category, resolution, frame_rate, duration_seconds,
           aspect_ratio, audio_included, territory, duration_term, protected_preview_url, locked_master_key
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12)
         ON CONFLICT (listing_id) DO UPDATE SET
           licence_category = EXCLUDED.licence_category`,
        [
          record.id,
          record.listingId,
          record.licenceCategory,
          record.resolution,
          record.frameRate,
          record.durationSeconds,
          record.aspectRatio,
          record.audioIncluded,
          record.territory,
          record.durationTerm,
          record.protectedPreviewUrl,
          record.lockedMasterKey,
        ],
      );
    }
    return record;
  }

  getVideoRightsInternal(listingId: string): VideoRightsRecord | null {
    return this.videoRights.get(listingId) ?? null;
  }

  async saveNftRecord(record: MarketplaceNftRecord): Promise<MarketplaceNftRecord> {
    this.nfts.set(record.listingId, record);
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_nfts (
           id, listing_id, creator_user_id, network, token_standard, contract_address,
           token_id, mint_status, mint_tx_hash, owner_wallet_address, metadata_uri,
           content_hash, licence_reference, metadata_json, verified_block_number, minted_at
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14::jsonb,$15,$16)
         ON CONFLICT (listing_id) DO UPDATE SET
           token_id = EXCLUDED.token_id,
           mint_status = EXCLUDED.mint_status,
           mint_tx_hash = EXCLUDED.mint_tx_hash,
           owner_wallet_address = EXCLUDED.owner_wallet_address,
           verified_block_number = EXCLUDED.verified_block_number,
           minted_at = EXCLUDED.minted_at,
           updated_at = NOW()`,
        [
          record.id,
          record.listingId,
          record.creatorUserId,
          record.network,
          record.tokenStandard,
          record.contractAddress,
          record.tokenId,
          record.mintStatus,
          record.mintTxHash,
          record.ownerWalletAddress,
          record.metadataUri,
          record.contentHash,
          record.licenceReference,
          JSON.stringify(record.metadata),
          record.verifiedBlockNumber,
          record.mintedAt,
        ],
      );
    }
    return record;
  }

  findNftByTokenOrListing(tokenOrListingId: string): MarketplaceNftRecord | null {
    const direct = this.nfts.get(tokenOrListingId);
    if (direct) return direct;
    for (const nft of this.nfts.values()) {
      if (
        nft.id === tokenOrListingId ||
        nft.listingId === tokenOrListingId ||
        (nft.tokenId && nft.tokenId === tokenOrListingId) ||
        `${nft.contractAddress}:${nft.tokenId}` === tokenOrListingId
      ) {
        return nft;
      }
    }
    return null;
  }

  saveRoyalties(listingId: string, records: RoyaltyRecord[]): void {
    this.royalties.set(listingId, records);
    if (this.pool) {
      this.pool.query(`DELETE FROM marketplace_royalties WHERE listing_id = $1`, [listingId]).then(() => {
        for (const r of records) {
          this.pool.query(
            `INSERT INTO marketplace_royalties (id, listing_id, recipient_user_id, recipient_wallet_address, role_label, share_bps)
             VALUES ($1,$2,$3,$4,$5,$6)`,
            [r.id, listingId, r.recipientUserId, r.recipientWalletAddress, r.roleLabel, r.shareBps],
          ).catch(() => {});
        }
      }).catch(() => {});
    }
  }

  getRoyalties(listingId: string): RoyaltyRecord[] {
    return this.royalties.get(listingId) ?? [];
  }

  findPurchaseByIdempotency(idempotencyKey: string): MarketplacePurchaseRecord | null {
    const id = this.purchaseByIdem.get(idempotencyKey);
    return id ? this.purchases.get(id) ?? null : null;
  }

  findPurchaseBySignature(signature: string): MarketplacePurchaseRecord | null {
    const id = this.purchaseBySig.get(signature);
    return id ? this.purchases.get(id) ?? null : null;
  }

  getPurchaseById(id: string): MarketplacePurchaseRecord | null {
    return this.purchases.get(id) ?? null;
  }

  listPurchasesByBuyer(buyerUserId: string): MarketplacePurchaseRecord[] {
    return Array.from(this.purchases.values()).filter((p) => p.buyerUserId === buyerUserId);
  }

  listPurchasesBySeller(sellerUserId: string): MarketplacePurchaseRecord[] {
    return Array.from(this.purchases.values()).filter((p) => p.sellerUserId === sellerUserId);
  }

  async savePurchaseAndLicence(input: {
    purchase: MarketplacePurchaseRecord;
    certificate: LicenceCertificateRecord;
    paymentId: string;
    mintOrContractAddress: string | null;
    blockSlot: number | null;
    escrowId: string;
    payouts: Array<{
      id: string;
      recipientUserId: string;
      recipientWalletAddress: string;
      payoutRole: 'SELLER' | 'COLLABORATOR' | 'PLATFORM_FEE' | 'ROYALTY';
      amountRaw: string;
    }>;
  }): Promise<{ purchase: MarketplacePurchaseRecord; certificate: LicenceCertificateRecord }> {
    const existingBySig = this.findPurchaseBySignature(input.purchase.transactionSignature);
    const existingByIdem = this.findPurchaseByIdempotency(input.purchase.idempotencyKey);
    if (existingBySig && existingByIdem?.id !== existingBySig.id) {
      throw new ConflictException(
        `Duplicate transactionSignature: ${input.purchase.transactionSignature}`,
      );
    }

    this.purchases.set(input.purchase.id, input.purchase);
    this.purchaseByIdem.set(input.purchase.idempotencyKey, input.purchase.id);
    this.purchaseBySig.set(input.purchase.transactionSignature, input.purchase.id);
    this.certificates.set(input.purchase.id, input.certificate);

    if (this.pool) {
      const client = await this.pool.connect();
      try {
        await client.query('BEGIN');
        await client.query(
          `INSERT INTO marketplace_purchases (
             id, listing_id, buyer_user_id, seller_user_id, buyer_wallet_address, seller_wallet_address,
             asset_id, network, total_paid_raw, platform_fee_raw, royalty_amount_raw, seller_payout_raw,
             decimals, transaction_signature, idempotency_key, settlement_state, licence_accepted, completed_at
           ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18)
           ON CONFLICT (idempotency_key) DO NOTHING`,
          [
            input.purchase.id,
            input.purchase.listingId,
            input.purchase.buyerUserId,
            input.purchase.sellerUserId,
            input.purchase.buyerWalletAddress,
            input.purchase.sellerWalletAddress,
            input.purchase.assetId,
            input.purchase.network,
            input.purchase.totalPaidRaw,
            input.purchase.platformFeeRaw,
            input.purchase.royaltyAmountRaw,
            input.purchase.sellerPayoutRaw,
            input.purchase.decimals,
            input.purchase.transactionSignature,
            input.purchase.idempotencyKey,
            input.purchase.settlementState,
            input.purchase.licenceAccepted,
            input.purchase.completedAt,
          ],
        );
        await client.query(
          `INSERT INTO marketplace_payments (
             id, purchase_id, asset_id, network, mint_or_contract_address,
             sender_address, recipient_address, amount_raw, decimals, transaction_signature,
             block_slot, verification_status, verified_at
           ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,'VERIFIED',NOW())
           ON CONFLICT (transaction_signature) DO NOTHING`,
          [
            input.paymentId,
            input.purchase.id,
            input.purchase.assetId,
            input.purchase.network,
            input.mintOrContractAddress,
            input.purchase.buyerWalletAddress,
            input.purchase.sellerWalletAddress,
            input.purchase.totalPaidRaw,
            input.purchase.decimals,
            input.purchase.transactionSignature,
            input.blockSlot,
          ],
        );
        await client.query(
          `INSERT INTO marketplace_escrow (id, purchase_id, listing_id, amount_raw, escrow_status)
           VALUES ($1,$2,$3,$4,$5)
           ON CONFLICT (purchase_id) DO NOTHING`,
          [
            input.escrowId,
            input.purchase.id,
            input.purchase.listingId,
            input.purchase.sellerPayoutRaw,
            input.purchase.escrowStatus,
          ],
        );
        await client.query(
          `INSERT INTO marketplace_licences (
             id, purchase_id, listing_id, buyer_user_id, seller_user_id, licence_type,
             certificate_code, territory, duration_term, is_exclusive, copyright_transferred,
             rights_summary, certificate_json
           ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13::jsonb)
           ON CONFLICT (purchase_id) DO NOTHING`,
          [
            input.certificate.id,
            input.certificate.purchaseId,
            input.certificate.listingId,
            input.certificate.buyerUserId,
            input.certificate.sellerUserId,
            input.certificate.licenceType,
            input.certificate.certificateCode,
            input.certificate.territory,
            input.certificate.durationTerm,
            input.certificate.isExclusive,
            input.certificate.copyrightTransferred,
            input.certificate.rightsSummary,
            JSON.stringify(input.certificate),
          ],
        );
        for (const p of input.payouts) {
          await client.query(
            `INSERT INTO marketplace_payouts (id, purchase_id, recipient_user_id, recipient_wallet_address, payout_role, amount_raw, payout_status)
             VALUES ($1,$2,$3,$4,$5,$6,'PENDING')
             ON CONFLICT (id) DO NOTHING`,
            [p.id, input.purchase.id, p.recipientUserId, p.recipientWalletAddress, p.payoutRole, p.amountRaw],
          );
        }
        await client.query('COMMIT');
      } catch (err) {
        await client.query('ROLLBACK');
        throw err;
      } finally {
        client.release();
      }
    }

    return { purchase: input.purchase, certificate: input.certificate };
  }

  updatePurchaseEscrow(
    purchaseId: string,
    escrowStatus: MarketplacePurchaseRecord['escrowStatus'],
    settlementState?: MarketplacePurchaseRecord['settlementState'],
  ): MarketplacePurchaseRecord | null {
    const existing = this.purchases.get(purchaseId);
    if (!existing) return null;
    const updated: MarketplacePurchaseRecord = {
      ...existing,
      escrowStatus,
      settlementState: settlementState ?? existing.settlementState,
    };
    this.purchases.set(purchaseId, updated);
    if (this.pool) {
      this.pool.query(
        `UPDATE marketplace_purchases SET settlement_state = $2 WHERE id = $1`,
        [purchaseId, updated.settlementState],
      ).catch(() => {});
      this.pool.query(
        `UPDATE marketplace_escrow SET escrow_status = $2 WHERE purchase_id = $1`,
        [purchaseId, escrowStatus],
      ).catch(() => {});
    }
    return updated;
  }

  getLicenceCertificate(purchaseId: string): LicenceCertificateRecord | null {
    return this.certificates.get(purchaseId) ?? null;
  }

  async addModerationRecord(record: ModerationRecord): Promise<ModerationRecord> {
    const list = this.moderationLogs.get(record.listingId) ?? [];
    list.push(record);
    this.moderationLogs.set(record.listingId, list);
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO marketplace_moderation (id, listing_id, reporter_user_id, source, reason_code, details, decision, reviewer_notes, resolved_at)
         VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9)`,
        [
          record.id,
          record.listingId,
          record.reporterUserId,
          record.source,
          record.reasonCode,
          record.details,
          record.decision,
          record.reviewerNotes,
          record.resolvedAt,
        ],
      );
    }
    return record;
  }

  getModerationHistory(listingId: string): ModerationRecord[] {
    return this.moderationLogs.get(listingId) ?? [];
  }

  incrementSellerStrike(userId: string): SellerProfileRecord {
    const cur = this.getSellerProfile(userId);
    const strikesCount = cur.strikesCount + 1;
    const suspended = strikesCount >= 3;
    const next: SellerProfileRecord = {
      ...cur,
      strikesCount,
      suspended,
      verificationStatus: suspended ? 'SUSPENDED' : cur.verificationStatus,
    };
    this.sellers.set(userId, next);
    this.upsertSellerProfile(next);
    return next;
  }
}

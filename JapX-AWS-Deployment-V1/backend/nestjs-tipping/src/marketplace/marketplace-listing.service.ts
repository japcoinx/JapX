import { BadRequestException, ForbiddenException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { SOLANA_JAP_MINT } from '../wallet/wallet-assets.registry';
import { MarketplaceModerationService } from './marketplace-moderation.service';
import { MarketplaceRepository } from './marketplace.repository';
import {
  AssetType,
  ListingStatus,
  MarketplaceCategoryRecord,
  MarketplaceCollectionRecord,
  MarketplaceListingRecord,
  isCopyrightTransferred,
} from './marketplace.types';

export interface CreateMarketplaceListingDto {
  assetType: AssetType;
  title: string;
  description: string;
  previewImageUrl: string;
  protectedPreviewUrl?: string | null;
  primaryMediaId?: string | null;
  collectionId?: string | null;
  categoryId?: string | null;
  licenceType: string;
  priceJapRaw: string;
  priceJapDecimals?: number;
  paymentAssetId?: string;
  network?: string;
  sellerWalletAddress: string;
  royaltyBps?: number;
  supplyTotal?: number;
  isExclusive?: boolean;
  copyrightNotice?: string;
  tags?: string[];
  publishImmediately?: boolean;
}

export interface UpdateMarketplaceListingDto {
  title?: string;
  description?: string;
  priceJapRaw?: string;
  isForSale?: boolean;
  licenceType?: string;
  listingStatus?: ListingStatus;
}

export interface ListingFilterQuery {
  assetType?: string;
  category?: string;
  search?: string;
  licenceType?: string;
  minPriceJapRaw?: string;
  maxPriceJapRaw?: string;
  verifiedOnly?: string;
  sort?: string;
  creatorUserId?: string;
  includeUnpublished?: boolean;
}

const RESTRICTIVE_ORDER = [
  'PERSONAL_USE',
  'DIGITAL_COLLECTIBLE',
  'STOCK_MEDIA_LICENCE',
  'STOCK_FOOTAGE_LICENCE',
  'EDITORIAL_LICENCE',
  'EDITORIAL_FEATURE_LICENCE',
  'COMMERCIAL_LICENCE',
  'COMMERCIAL_ADVERTISING_LICENCE',
  'FASHION_CAMPAIGN_LICENCE',
  'MAGAZINE_COVER_LICENCE',
  'SYNC_LICENCE',
  'BEAT_INSTRUMENTAL_LICENCE',
  'DISTRIBUTION_RIGHTS',
  'PUBLISHING_RIGHTS',
  'MASTER_RIGHTS',
  'BRAND_AMBASSADOR_LICENCE',
  'EXCLUSIVE_LICENCE',
  'EXCLUSIVE_IMAGE_RIGHTS',
  'COPYRIGHT_ASSIGNMENT',
];

@Injectable()
export class MarketplaceListingService {
  constructor(
    private readonly repository: MarketplaceRepository,
    private readonly moderationService: MarketplaceModerationService,
  ) {}

  listCategories(): MarketplaceCategoryRecord[] {
    return this.repository.listCategories();
  }

  async listCollections(creatorUserId?: string): Promise<MarketplaceCollectionRecord[]> {
    return this.repository.listCollections(creatorUserId);
  }

  async createCollection(
    creatorUserId: string,
    dto: {
      name: string;
      description?: string;
      coverImageUrl?: string | null;
      assetType: AssetType;
      network?: string | null;
      contractAddress?: string | null;
    },
  ): Promise<MarketplaceCollectionRecord> {
    if (!dto.name || dto.name.trim().length < 2) {
      throw new BadRequestException('Collection name must be at least 2 characters.');
    }
    return this.repository.createCollection({
      creatorUserId,
      name: dto.name,
      description: dto.description,
      coverImageUrl: dto.coverImageUrl,
      assetType: dto.assetType,
      network: dto.network,
      contractAddress: dto.contractAddress,
    });
  }

  async createListing(
    creatorUserId: string,
    creatorHandle: string,
    dto: CreateMarketplaceListingDto,
  ): Promise<MarketplaceListingRecord> {
    if (!creatorUserId?.trim()) {
      throw new BadRequestException('Authenticated creator userId is required.');
    }
    if (!dto.title || dto.title.trim().length < 3) {
      throw new BadRequestException('Listing title must be at least 3 characters.');
    }
    if (!dto.previewImageUrl?.trim()) {
      throw new BadRequestException('previewImageUrl is required.');
    }
    if (!/^\d+$/.test(dto.priceJapRaw) || BigInt(dto.priceJapRaw) <= 0n) {
      throw new BadRequestException('priceJapRaw must be a positive integer string in raw JAP units.');
    }
    if (!dto.sellerWalletAddress?.trim()) {
      throw new BadRequestException('sellerWalletAddress is required for real settlement payouts.');
    }
    const royaltyBps = dto.royaltyBps ?? 500;
    if (royaltyBps < 0 || royaltyBps > 5000) {
      throw new BadRequestException('royaltyBps must be between 0 and 5000 (0% - 50%).');
    }
    const supplyTotal = dto.supplyTotal ?? 1;
    if (supplyTotal < 1 || supplyTotal > 100_000) {
      throw new BadRequestException('supplyTotal must be between 1 and 100000.');
    }

    const seller = this.repository.getSellerProfile(creatorUserId);
    if (seller.suspended) {
      throw new ForbiddenException('Seller account is suspended from creating listings.');
    }

    const assessment = await this.moderationService.evaluateListingContent({
      creatorUserId,
      title: dto.title.trim(),
      description: dto.description?.trim() ?? '',
      tags: dto.tags ?? [],
      assetType: dto.assetType,
      previewUrl: dto.previewImageUrl.trim(),
    });

    if (assessment.decision === 'REJECTED') {
      throw new BadRequestException(
        `Content blocked by JapX Safety Policy (${assessment.reasonCode}): ${assessment.details}`,
      );
    }

    const publish = dto.publishImmediately !== false;
    const listingStatus: ListingStatus =
      assessment.decision === 'APPROVED' && publish ? 'PUBLISHED' : 'DRAFT';

    const cleanLicence = dto.licenceType.trim().toUpperCase();
    const exclusiveFlag =
      Boolean(dto.isExclusive) ||
      cleanLicence === 'EXCLUSIVE_LICENCE' ||
      cleanLicence === 'EXCLUSIVE_IMAGE_RIGHTS' ||
      cleanLicence === 'COPYRIGHT_ASSIGNMENT';

    const created = await this.repository.createListing({
      creatorUserId,
      creatorHandle: creatorHandle?.trim() || seller.handle,
      collectionId: dto.collectionId ?? null,
      categoryId: dto.categoryId ?? this.defaultCategoryForAssetType(dto.assetType),
      assetType: dto.assetType,
      title: dto.title.trim(),
      description: dto.description?.trim() ?? '',
      previewImageUrl: dto.previewImageUrl.trim(),
      protectedPreviewUrl: dto.protectedPreviewUrl?.trim() ?? null,
      primaryMediaId: dto.primaryMediaId ?? null,
      licenceType: cleanLicence,
      priceJapRaw: dto.priceJapRaw,
      priceJapDecimals: dto.priceJapDecimals ?? 6,
      paymentAssetId: dto.paymentAssetId ?? 'sol_jap',
      network: dto.network ?? 'Solana',
      sellerWalletAddress: dto.sellerWalletAddress.trim(),
      royaltyBps,
      supplyTotal: exclusiveFlag ? 1 : supplyTotal,
      isExclusive: exclusiveFlag,
      copyrightNotice:
        dto.copyrightNotice?.trim() ||
        (isCopyrightTransferred(cleanLicence)
          ? `Full copyright assignment by ${creatorHandle || creatorUserId} upon settlement.`
          : `© ${new Date().getUTCFullYear()} ${creatorHandle || creatorUserId}. Licenced under ${cleanLicence}.`),
      tags: (dto.tags ?? []).map((t) => t.trim()).filter(Boolean),
      moderationStatus: assessment.decision,
      listingStatus,
      isVerifiedSeller: seller.isVerifiedSeller && seller.verificationStatus === 'VERIFIED',
      verificationStatus: seller.verificationStatus,
    });

    await this.moderationService['repository'].addModerationRecord({
      id: `mod_${crypto.randomUUID()}`,
      listingId: created.id,
      reporterUserId: null,
      source: 'AUTOMATED',
      reasonCode: assessment.reasonCode,
      details: assessment.details,
      decision: assessment.decision,
      reviewerNotes: null,
      createdAt: new Date().toISOString(),
      resolvedAt: assessment.decision === 'APPROVED' ? new Date().toISOString() : null,
    });

    return created;
  }

  listMarketplaceCatalog(query: ListingFilterQuery): {
    items: MarketplaceListingRecord[];
    trendingCreators: Array<{ creatorUserId: string; creatorHandle: string; isVerifiedSeller: boolean; listingsCount: number; salesCount: number }>;
    featuredCollections: MarketplaceCollectionRecord[];
    featuredVerifiedSellers: Array<{ creatorUserId: string; creatorHandle: string; isVerifiedSeller: boolean; verificationStatus: string }>;
    totalCount: number;
    paymentConfig: { defaultAssetId: string; solanaJapMint: string };
  } {
    let items = this.repository.listAllRawListings();

    if (!query.includeUnpublished) {
      items = items.filter(
        (l) => l.listingStatus === 'PUBLISHED' && l.moderationStatus === 'APPROVED',
      );
    }
    if (query.creatorUserId) {
      items = items.filter((l) => l.creatorUserId === query.creatorUserId);
    }
    if (query.assetType && query.assetType !== 'ALL') {
      items = items.filter((l) => l.assetType === query.assetType.toUpperCase());
    }
    if (query.category && query.category !== 'ALL') {
      items = items.filter(
        (l) => l.categoryId === query.category || l.assetType === query.category.toUpperCase(),
      );
    }
    if (query.licenceType && query.licenceType !== 'ALL') {
      items = items.filter((l) => l.licenceType === query.licenceType.toUpperCase());
    }
    if (query.verifiedOnly === 'true') {
      items = items.filter((l) => l.isVerifiedSeller && l.verificationStatus === 'VERIFIED');
    }
    if (query.minPriceJapRaw && /^\d+$/.test(query.minPriceJapRaw)) {
      const min = BigInt(query.minPriceJapRaw);
      items = items.filter((l) => BigInt(l.priceJapRaw) >= min);
    }
    if (query.maxPriceJapRaw && /^\d+$/.test(query.maxPriceJapRaw)) {
      const max = BigInt(query.maxPriceJapRaw);
      items = items.filter((l) => BigInt(l.priceJapRaw) <= max);
    }
    if (query.search && query.search.trim().length > 0) {
      const needle = query.search.trim().toLowerCase();
      items = items.filter(
        (l) =>
          l.title.toLowerCase().includes(needle) ||
          l.description.toLowerCase().includes(needle) ||
          l.creatorHandle.toLowerCase().includes(needle) ||
          l.tags.some((t) => t.toLowerCase().includes(needle)),
      );
    }

    switch (query.sort) {
      case 'price_asc':
        items.sort((a, b) => (BigInt(a.priceJapRaw) < BigInt(b.priceJapRaw) ? -1 : 1));
        break;
      case 'price_desc':
        items.sort((a, b) => (BigInt(a.priceJapRaw) > BigInt(b.priceJapRaw) ? -1 : 1));
        break;
      case 'popular':
        items.sort(
          (a, b) =>
            b.purchasesCount * 10 + b.viewsCount - (a.purchasesCount * 10 + a.viewsCount),
        );
        break;
      default:
        items.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
        break;
    }

    const published = this.repository
      .listAllRawListings()
      .filter((l) => l.listingStatus === 'PUBLISHED' && l.moderationStatus === 'APPROVED');

    const creatorAgg = new Map<
      string,
      { creatorUserId: string; creatorHandle: string; isVerifiedSeller: boolean; verificationStatus: string; listingsCount: number; salesCount: number }
    >();
    for (const lst of published) {
      const existing = creatorAgg.get(lst.creatorUserId) ?? {
        creatorUserId: lst.creatorUserId,
        creatorHandle: lst.creatorHandle,
        isVerifiedSeller: lst.isVerifiedSeller && lst.verificationStatus === 'VERIFIED',
        verificationStatus: lst.verificationStatus,
        listingsCount: 0,
        salesCount: 0,
      };
      existing.listingsCount += 1;
      existing.salesCount += lst.purchasesCount;
      creatorAgg.set(lst.creatorUserId, existing);
    }

    const trendingCreators = Array.from(creatorAgg.values())
      .sort((a, b) => b.salesCount - a.salesCount || b.listingsCount - a.listingsCount)
      .slice(0, 8);

    // CRITICAL INVARIANT: Featured verified sellers MUST only contain actually verified accounts
    const featuredVerifiedSellers = Array.from(creatorAgg.values())
      .filter((c) => c.isVerifiedSeller && c.verificationStatus === 'VERIFIED')
      .map(({ creatorUserId, creatorHandle, isVerifiedSeller, verificationStatus }) => ({
        creatorUserId,
        creatorHandle,
        isVerifiedSeller,
        verificationStatus,
      }))
      .slice(0, 8);

    return {
      items,
      trendingCreators,
      featuredCollections: Array.from(this.repository['collections'].values()).slice(0, 6),
      featuredVerifiedSellers,
      totalCount: items.length,
      paymentConfig: {
        defaultAssetId: 'sol_jap',
        solanaJapMint: SOLANA_JAP_MINT,
      },
    };
  }

  getListingDetail(id: string): MarketplaceListingRecord {
    const listing = this.repository.getRawListing(id);
    if (!listing) {
      throw new BadRequestException(`Listing ${id} not found.`);
    }
    return listing;
  }

  async trackEvent(
    listingId: string,
    eventType: 'VIEW' | 'PREVIEW_PLAY',
  ): Promise<{ viewsCount: number; previewPlaysCount: number }> {
    const listing = this.repository.getRawListing(listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${listingId} not found.`);
    }
    const updated = await this.repository.updateListing(listingId, {
      viewsCount: eventType === 'VIEW' ? listing.viewsCount + 1 : listing.viewsCount,
      previewPlaysCount:
        eventType === 'PREVIEW_PLAY' ? listing.previewPlaysCount + 1 : listing.previewPlaysCount,
    });
    return {
      viewsCount: updated.viewsCount,
      previewPlaysCount: updated.previewPlaysCount,
    };
  }

  async updateListing(
    listingId: string,
    actorUserId: string,
    dto: UpdateMarketplaceListingDto,
  ): Promise<MarketplaceListingRecord> {
    const existing = this.repository.getRawListing(listingId);
    if (!existing) {
      throw new BadRequestException(`Listing ${listingId} not found.`);
    }
    if (existing.creatorUserId !== actorUserId) {
      throw new ForbiddenException('Only the listing creator can update this listing.');
    }

    // CRITICAL INVARIANT: Do NOT allow reducing/downgrading buyer rights after purchases have occurred
    if (dto.licenceType && existing.hasActivePurchases) {
      const nextType = dto.licenceType.trim().toUpperCase();
      const currentRank = RESTRICTIVE_ORDER.indexOf(existing.licenceType);
      const nextRank = RESTRICTIVE_ORDER.indexOf(nextType);
      if (nextRank === -1 || nextRank < currentRank) {
        throw new ForbiddenException(
          'Cannot reduce or downgrade rights after one or more buyer licences have been purchased.',
        );
      }
    }

    if (dto.priceJapRaw !== undefined && (!/^\d+$/.test(dto.priceJapRaw) || BigInt(dto.priceJapRaw) <= 0n)) {
      throw new BadRequestException('priceJapRaw must be a positive integer string.');
    }

    return this.repository.updateListing(listingId, {
      title: dto.title?.trim() ?? existing.title,
      description: dto.description?.trim() ?? existing.description,
      priceJapRaw: dto.priceJapRaw ?? existing.priceJapRaw,
      isForSale: dto.isForSale ?? existing.isForSale,
      licenceType: (dto.licenceType?.trim().toUpperCase() ?? existing.licenceType) as MarketplaceListingRecord['licenceType'],
      listingStatus: dto.listingStatus ?? existing.listingStatus,
    });
  }

  async deleteOrArchiveListing(listingId: string, actorUserId: string): Promise<{ listingId: string; status: string }> {
    const existing = this.repository.getRawListing(listingId);
    if (!existing) {
      throw new BadRequestException(`Listing ${listingId} not found.`);
    }
    if (existing.creatorUserId !== actorUserId) {
      throw new ForbiddenException('Only the listing creator can remove this listing.');
    }
    // Preserve existing buyer records if purchases exist
    const updated = await this.repository.updateListing(listingId, {
      isForSale: false,
      listingStatus: 'REMOVED',
    });
    return { listingId: updated.id, status: updated.listingStatus };
  }

  private defaultCategoryForAssetType(assetType: AssetType): string {
    switch (assetType) {
      case 'NFT_ART':
        return 'cat_nft_art';
      case 'MUSIC':
        return 'cat_music';
      case 'MODEL_PHOTO':
        return 'cat_models';
      case 'VIDEO':
        return 'cat_videos';
    }
  }
}

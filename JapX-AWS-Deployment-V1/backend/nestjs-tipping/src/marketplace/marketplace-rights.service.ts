import { BadRequestException, ConflictException, ForbiddenException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { MarketplaceRepository } from './marketplace.repository';
import {
  CollaboratorSplitRecord,
  LicenceCertificateRecord,
  ModelReleaseRecord,
  MusicRightsRecord,
  PhotoRightsRecord,
  VideoRightsRecord,
} from './marketplace.types';

export interface RegisterMusicRightsDto {
  listingId: string;
  rightsCategory:
    | 'MASTER_RIGHTS'
    | 'PUBLISHING_RIGHTS'
    | 'SYNC_LICENCE'
    | 'COMMERCIAL_LICENCE'
    | 'BEAT_INSTRUMENTAL_LICENCE'
    | 'DISTRIBUTION_RIGHTS'
    | 'COPYRIGHT_ASSIGNMENT';
  artistName: string;
  trackTitle: string;
  albumTitle?: string | null;
  isrcCode?: string | null;
  bpm?: number | null;
  durationSeconds: number;
  masterSplitBps: number;
  publishingSplitBps: number;
  collaborators: CollaboratorSplitRecord[];
  territory?: string;
  durationTerm?: string;
  commercialUseAllowed?: boolean;
  stemsIncluded?: boolean;
  copyrightAssignmentIncluded?: boolean;
  authorityDeclaration: string;
  protectedPreviewUrl: string;
  lockedMasterKey: string;
}

export interface RegisterModelPhotoRightsDto {
  listingId: string;
  licenceCategory:
    | 'MAGAZINE_COVER_LICENCE'
    | 'EDITORIAL_FEATURE_LICENCE'
    | 'FASHION_CAMPAIGN_LICENCE'
    | 'BRAND_AMBASSADOR_LICENCE'
    | 'COMMERCIAL_ADVERTISING_LICENCE'
    | 'EXCLUSIVE_IMAGE_RIGHTS'
    | 'STOCK_MEDIA_LICENCE';
  photographerName: string;
  photographerCopyrightRetained?: boolean;
  modelLegalName: string;
  modelStageName?: string;
  modelAgeVerified: boolean;
  consentSigned: boolean;
  releaseDocumentUrl: string;
  releaseDocumentSha256: string;
  signedDate: string;
  contentStyle?: 'FASHION' | 'SWIMWEAR' | 'BIKINI' | 'BEACHWEAR' | 'FITNESS' | 'EDITORIAL' | 'BEAUTY';
  usageScope: string;
  territory?: string;
  durationTerm?: string;
  isExclusive?: boolean;
}

export interface RegisterVideoRightsDto {
  listingId: string;
  licenceCategory:
    | 'COMMERCIAL_LICENCE'
    | 'EXCLUSIVE_RIGHTS'
    | 'EDITORIAL_LICENCE'
    | 'STOCK_FOOTAGE_LICENCE'
    | 'COPYRIGHT_ASSIGNMENT';
  resolution: string;
  frameRate: number;
  durationSeconds: number;
  aspectRatio?: string;
  audioIncluded?: boolean;
  territory?: string;
  durationTerm?: string;
  protectedPreviewUrl: string;
  lockedMasterKey: string;
}

@Injectable()
export class MarketplaceRightsService {
  constructor(private readonly repository: MarketplaceRepository) {}

  async registerMusicLicence(
    creatorUserId: string,
    dto: RegisterMusicRightsDto,
  ): Promise<Omit<MusicRightsRecord, 'lockedMasterKey'>> {
    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (listing.creatorUserId !== creatorUserId) {
      throw new ForbiddenException('Only the listing owner can attach music rights metadata.');
    }
    if (listing.assetType !== 'MUSIC') {
      throw new BadRequestException('Music rights can only be attached to MUSIC listings.');
    }
    if (!dto.artistName?.trim() || !dto.trackTitle?.trim()) {
      throw new BadRequestException('artistName and trackTitle are required.');
    }
    if (!dto.authorityDeclaration?.trim()) {
      throw new BadRequestException('Rights-holder authority declaration is required.');
    }
    if (!dto.protectedPreviewUrl?.trim() || !dto.lockedMasterKey?.trim()) {
      throw new BadRequestException('Both protectedPreviewUrl and lockedMasterKey are required.');
    }
    if (dto.durationSeconds <= 0) {
      throw new BadRequestException('durationSeconds must be positive.');
    }
    if (dto.masterSplitBps < 0 || dto.masterSplitBps > 10_000 || dto.publishingSplitBps < 0 || dto.publishingSplitBps > 10_000) {
      throw new BadRequestException('masterSplitBps and publishingSplitBps must be between 0 and 10000.');
    }
    const collaboratorTotalBps = (dto.collaborators ?? []).reduce((sum, c) => sum + c.shareBps, 0);
    if (collaboratorTotalBps > 10_000) {
      throw new BadRequestException('Total collaborator split percentage cannot exceed 100% (10000 bps).');
    }
    if (
      dto.rightsCategory === 'COPYRIGHT_ASSIGNMENT' &&
      dto.copyrightAssignmentIncluded !== true
    ) {
      throw new BadRequestException(
        'COPYRIGHT_ASSIGNMENT requires explicit copyrightAssignmentIncluded = true.',
      );
    }

    const record: MusicRightsRecord = {
      id: `mus_${crypto.randomUUID()}`,
      listingId: listing.id,
      rightsCategory: dto.rightsCategory,
      artistName: dto.artistName.trim(),
      trackTitle: dto.trackTitle.trim(),
      albumTitle: dto.albumTitle?.trim() ?? null,
      isrcCode: dto.isrcCode?.trim() ?? null,
      bpm: dto.bpm ?? null,
      durationSeconds: dto.durationSeconds,
      masterSplitBps: dto.masterSplitBps,
      publishingSplitBps: dto.publishingSplitBps,
      collaborators: dto.collaborators ?? [],
      territory: dto.territory?.trim() || 'Worldwide',
      durationTerm: dto.durationTerm?.trim() || 'Perpetual',
      commercialUseAllowed: dto.commercialUseAllowed ?? dto.rightsCategory !== 'PUBLISHING_RIGHTS',
      stemsIncluded: Boolean(dto.stemsIncluded),
      copyrightAssignmentIncluded:
        dto.rightsCategory === 'COPYRIGHT_ASSIGNMENT' || Boolean(dto.copyrightAssignmentIncluded),
      authorityDeclaration: dto.authorityDeclaration.trim(),
      protectedPreviewUrl: dto.protectedPreviewUrl.trim(),
      lockedMasterKey: dto.lockedMasterKey.trim(),
      createdAt: new Date().toISOString(),
    };

    await this.repository.saveMusicRights(record);
    await this.repository.updateListing(listing.id, {
      protectedPreviewUrl: record.protectedPreviewUrl,
      licenceType: dto.rightsCategory,
    });

    if (record.collaborators.length > 0) {
      this.repository.saveRoyalties(
        listing.id,
        record.collaborators
          .filter((c) => c.walletAddress && c.shareBps > 0)
          .map((c) => ({
            id: `roy_${crypto.randomUUID()}`,
            listingId: listing.id,
            recipientUserId: c.userId ?? c.name,
            recipientWalletAddress: c.walletAddress!,
            roleLabel: c.role,
            shareBps: c.shareBps,
          })),
      );
    }

    const { lockedMasterKey: _hidden, ...publicRecord } = record;
    return publicRecord;
  }

  async registerModelPhotoLicence(
    creatorUserId: string,
    dto: RegisterModelPhotoRightsDto,
  ): Promise<{ photoRights: PhotoRightsRecord; modelRelease: ModelReleaseRecord }> {
    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (listing.creatorUserId !== creatorUserId) {
      throw new ForbiddenException('Only the listing owner can attach model/cover rights.');
    }
    if (listing.assetType !== 'MODEL_PHOTO') {
      throw new BadRequestException('Model & cover rights apply to MODEL_PHOTO listings.');
    }
    if (dto.modelAgeVerified !== true) {
      throw new BadRequestException(
        'Model 18+ adult age verification is mandatory for JAPX MODELS & COVER RIGHTS.',
      );
    }
    if (dto.consentSigned !== true || !dto.releaseDocumentUrl?.trim()) {
      throw new BadRequestException(
        'Signed model consent and releaseDocumentUrl are mandatory for commercial model licences.',
      );
    }
    if (!/^[a-fA-F0-9]{64}$/.test(dto.releaseDocumentSha256?.trim() ?? '')) {
      throw new BadRequestException('Valid SHA-256 hash of release document is required.');
    }

    const isExclusiveRequest =
      Boolean(dto.isExclusive) ||
      dto.licenceCategory === 'EXCLUSIVE_IMAGE_RIGHTS' ||
      dto.licenceCategory === 'MAGAZINE_COVER_LICENCE';

    // Exclusivity conflict check against active exclusive licences for the same model / listing
    if (isExclusiveRequest) {
      const conflict = this.repository.listPhotoRights().find(
        (existing) =>
          existing.listingId !== listing.id &&
          existing.isExclusive &&
          existing.modelName.toLowerCase() ===
            (dto.modelStageName || dto.modelLegalName).trim().toLowerCase() &&
          existing.exclusiveLockedUntil &&
          new Date(existing.exclusiveLockedUntil).getTime() > Date.now(),
      );
      if (conflict) {
        throw new ConflictException(
          `Exclusivity conflict: model ${conflict.modelName} already has an active exclusive licence until ${conflict.exclusiveLockedUntil}.`,
        );
      }
    }

    const release: ModelReleaseRecord = {
      id: `rel_${crypto.randomUUID()}`,
      creatorUserId,
      modelLegalName: dto.modelLegalName.trim(),
      modelStageName: (dto.modelStageName || dto.modelLegalName).trim(),
      photographerName: dto.photographerName.trim(),
      modelAgeVerified: true,
      consentSigned: true,
      releaseDocumentUrl: dto.releaseDocumentUrl.trim(),
      releaseDocumentSha256: dto.releaseDocumentSha256.trim().toLowerCase(),
      verificationStatus: 'VERIFIED',
      signedDate: dto.signedDate.trim(),
      createdAt: new Date().toISOString(),
    };
    await this.repository.saveModelRelease(release);

    const photoRights: PhotoRightsRecord = {
      id: `pho_${crypto.randomUUID()}`,
      listingId: listing.id,
      licenceCategory: dto.licenceCategory,
      photographerName: dto.photographerName.trim(),
      photographerCopyrightRetained: dto.photographerCopyrightRetained ?? true,
      modelName: release.modelStageName,
      modelReleaseId: release.id,
      contentStyle: dto.contentStyle ?? 'EDITORIAL',
      usageScope: dto.usageScope.trim(),
      territory: dto.territory?.trim() || 'Worldwide',
      durationTerm: dto.durationTerm?.trim() || '12 Months',
      isExclusive: isExclusiveRequest,
      exclusiveLockedUntil: isExclusiveRequest
        ? new Date(Date.now() + 365 * 24 * 60 * 60 * 1000).toISOString()
        : null,
      createdAt: new Date().toISOString(),
    };
    await this.repository.savePhotoRights(photoRights);
    await this.repository.updateListing(listing.id, {
      licenceType: dto.licenceCategory,
      isExclusive: isExclusiveRequest,
    });

    return { photoRights, modelRelease: release };
  }

  async registerVideoLicence(
    creatorUserId: string,
    dto: RegisterVideoRightsDto,
  ): Promise<Omit<VideoRightsRecord, 'lockedMasterKey'>> {
    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (listing.creatorUserId !== creatorUserId) {
      throw new ForbiddenException('Only the listing owner can attach video rights metadata.');
    }
    if (listing.assetType !== 'VIDEO') {
      throw new BadRequestException('Video rights apply to VIDEO listings.');
    }
    if (!dto.resolution?.trim() || dto.frameRate <= 0 || dto.durationSeconds <= 0) {
      throw new BadRequestException('resolution, positive frameRate, and durationSeconds are required.');
    }
    if (!dto.protectedPreviewUrl?.trim() || !dto.lockedMasterKey?.trim()) {
      throw new BadRequestException('protectedPreviewUrl and lockedMasterKey are required.');
    }

    const record: VideoRightsRecord = {
      id: `vid_${crypto.randomUUID()}`,
      listingId: listing.id,
      licenceCategory: dto.licenceCategory,
      resolution: dto.resolution.trim(),
      frameRate: dto.frameRate,
      durationSeconds: dto.durationSeconds,
      aspectRatio: dto.aspectRatio?.trim() || '16:9',
      audioIncluded: dto.audioIncluded ?? true,
      territory: dto.territory?.trim() || 'Worldwide',
      durationTerm: dto.durationTerm?.trim() || 'Perpetual',
      protectedPreviewUrl: dto.protectedPreviewUrl.trim(),
      lockedMasterKey: dto.lockedMasterKey.trim(),
      createdAt: new Date().toISOString(),
    };
    await this.repository.saveVideoRights(record);
    await this.repository.updateListing(listing.id, {
      protectedPreviewUrl: record.protectedPreviewUrl,
      licenceType:
        dto.licenceCategory === 'EXCLUSIVE_RIGHTS'
          ? 'EXCLUSIVE_LICENCE'
          : (dto.licenceCategory as VideoRightsRecord['licenceCategory'] & string),
      isExclusive:
        dto.licenceCategory === 'EXCLUSIVE_RIGHTS' || dto.licenceCategory === 'COPYRIGHT_ASSIGNMENT',
    });
    const { lockedMasterKey: _hidden, ...pub } = record;
    return pub;
  }

  getPurchaseCertificate(
    purchaseId: string,
    requesterUserId: string,
  ): LicenceCertificateRecord {
    const cert = this.repository.getLicenceCertificate(purchaseId);
    if (!cert) {
      throw new BadRequestException(`Licence certificate for purchase ${purchaseId} not found.`);
    }
    if (cert.buyerUserId !== requesterUserId && cert.sellerUserId !== requesterUserId) {
      throw new ForbiddenException(
        'Access denied: only the licensed buyer or creator can download this licence certificate.',
      );
    }
    return cert;
  }
}

import { BadRequestException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { MarketplaceRepository } from './marketplace.repository';
import { MarketplaceMediaRecord, NftMetadataPayload } from './marketplace.types';

export interface PresignMarketplaceUploadDto {
  fileName: string;
  mimeType: string;
  fileSizeBytes: number;
  mediaRole: MarketplaceMediaRecord['mediaRole'];
  listingId?: string | null;
  contentSha256?: string;
}

export interface PresignedMarketplaceUploadResult {
  mediaId: string;
  uploadUrl: string;
  objectKey: string;
  publicPreviewUrl: string | null;
  lockedObjectKey: string | null;
  contentSha256: string;
  expiresInSeconds: number;
}

export type PresignUrlGenerator = (args: {
  objectKey: string;
  mimeType: string;
  contentSha256: string;
}) => Promise<{ uploadUrl: string; publicBaseUrl: string }>;

export type IpfsPinTransport = (args: {
  fileName: string;
  payload: Record<string, unknown>;
}) => Promise<{ cid: string; uri: string }>;

const ALLOWED_MIME_TYPES = new Set([
  'image/jpeg',
  'image/png',
  'image/webp',
  'audio/mpeg',
  'audio/mp3',
  'audio/wav',
  'audio/x-wav',
  'audio/flac',
  'audio/aac',
  'audio/mp4',
  'video/mp4',
  'video/quicktime',
  'video/webm',
  'application/pdf',
  'application/json',
]);

const MAX_FILE_SIZE_BYTES = 500 * 1024 * 1024; // 500 MB

@Injectable()
export class MarketplaceUploadService {
  private readonly presignUrlGenerator: PresignUrlGenerator;
  private readonly ipfsPinTransport: IpfsPinTransport;

  constructor(
    private readonly repository: MarketplaceRepository,
    presignUrlGenerator?: PresignUrlGenerator,
    ipfsPinTransport?: IpfsPinTransport,
  ) {
    this.presignUrlGenerator = presignUrlGenerator ?? ((args) => this.defaultPresignGenerator(args));
    this.ipfsPinTransport = ipfsPinTransport ?? ((args) => this.defaultIpfsPin(args));
  }

  async presignUpload(
    uploaderUserId: string,
    dto: PresignMarketplaceUploadDto,
  ): Promise<PresignedMarketplaceUploadResult> {
    if (!uploaderUserId || uploaderUserId.trim().length === 0) {
      throw new BadRequestException('Authenticated uploader userId is required.');
    }
    const cleanMime = dto.mimeType.trim().toLowerCase();
    if (!ALLOWED_MIME_TYPES.has(cleanMime)) {
      throw new BadRequestException(`Unsupported media MIME type: ${dto.mimeType}`);
    }
    if (!Number.isFinite(dto.fileSizeBytes) || dto.fileSizeBytes <= 0 || dto.fileSizeBytes > MAX_FILE_SIZE_BYTES) {
      throw new BadRequestException(
        `fileSizeBytes must be between 1 and ${MAX_FILE_SIZE_BYTES} bytes.`,
      );
    }

    const sanitizedName = dto.fileName
      .trim()
      .replace(/[^a-zA-Z0-9._-]/g, '_')
      .slice(0, 120);
    if (!sanitizedName) {
      throw new BadRequestException('Valid fileName is required.');
    }

    const contentSha256 =
      dto.contentSha256 && /^[a-fA-F0-9]{64}$/.test(dto.contentSha256.trim())
        ? dto.contentSha256.trim().toLowerCase()
        : crypto
            .createHash('sha256')
            .update(`${uploaderUserId}:${sanitizedName}:${dto.fileSizeBytes}:${Date.now()}`)
            .digest('hex');

    const mediaId = `med_${crypto.randomUUID()}`;
    const folder = dto.mediaRole === 'MASTER_LOCKED' ? 'marketplace/locked' : 'marketplace/previews';
    const objectKey = `${folder}/${uploaderUserId}/${mediaId}_${sanitizedName}`;

    const { uploadUrl, publicBaseUrl } = await this.presignUrlGenerator({
      objectKey,
      mimeType: cleanMime,
      contentSha256,
    });

    const isLocked = dto.mediaRole === 'MASTER_LOCKED' || dto.mediaRole === 'RELEASE_DOC';
    const publicPreviewUrl = isLocked ? null : `${publicBaseUrl.replace(/\/$/, '')}/${objectKey}`;
    const lockedObjectKey = isLocked ? objectKey : null;

    await this.repository.saveMedia({
      id: mediaId,
      listingId: dto.listingId ?? null,
      uploaderUserId,
      mediaRole: dto.mediaRole,
      mimeType: cleanMime,
      fileName: sanitizedName,
      fileSizeBytes: dto.fileSizeBytes,
      contentSha256,
      storageKey: objectKey,
      publicPreviewUrl,
      lockedObjectKey,
      ipfsCid: null,
      createdAt: new Date().toISOString(),
    });

    return {
      mediaId,
      uploadUrl,
      objectKey,
      publicPreviewUrl,
      lockedObjectKey,
      contentSha256,
      expiresInSeconds: 900,
    };
  }

  async pinNftMetadata(metadata: NftMetadataPayload): Promise<{ cid: string; uri: string }> {
    if (!metadata.name.trim() || !metadata.image.trim() || !/^[a-f0-9]{64}$/i.test(metadata.contentHash)) {
      throw new BadRequestException(
        'NFT metadata requires name, image URI, and valid SHA-256 contentHash.',
      );
    }
    return this.ipfsPinTransport({
      fileName: `japx_nft_${metadata.contentHash.slice(0, 12)}.json`,
      payload: metadata as unknown as Record<string, unknown>,
    });
  }

  private async defaultPresignGenerator(args: {
    objectKey: string;
    mimeType: string;
    contentSha256: string;
  }): Promise<{ uploadUrl: string; publicBaseUrl: string }> {
    const presignWebhook = process.env.MARKETPLACE_S3_PRESIGN_URL?.trim();
    const publicBaseUrl = process.env.MARKETPLACE_CDN_BASE_URL?.trim() || 'https://media.japx.app';
    if (!presignWebhook) {
      throw new BadRequestException(
        'S3 presign endpoint (MARKETPLACE_S3_PRESIGN_URL) is not configured in this environment.',
      );
    }
    const resp = await fetch(presignWebhook, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(process.env.INTERNAL_SERVICE_TOKEN
          ? { 'X-Internal-Token': process.env.INTERNAL_SERVICE_TOKEN }
          : {}),
      },
      body: JSON.stringify(args),
    });
    if (!resp.ok) {
      throw new BadRequestException(`Storage presign failed (${resp.status}).`);
    }
    const json = (await resp.json()) as { uploadUrl?: string; publicBaseUrl?: string };
    if (!json.uploadUrl) {
      throw new BadRequestException('Storage presign response missing uploadUrl.');
    }
    return {
      uploadUrl: json.uploadUrl,
      publicBaseUrl: json.publicBaseUrl ?? publicBaseUrl,
    };
  }

  private async defaultIpfsPin(args: {
    fileName: string;
    payload: Record<string, unknown>;
  }): Promise<{ cid: string; uri: string }> {
    const pinEndpoint = process.env.IPFS_PIN_API_URL?.trim();
    const pinJwt = process.env.PINATA_JWT?.trim();
    if (!pinEndpoint || !pinJwt) {
      throw new BadRequestException(
        'IPFS pinning (IPFS_PIN_API_URL / PINATA_JWT) is not configured; cannot fabricate CID.',
      );
    }
    const resp = await fetch(pinEndpoint, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${pinJwt}`,
      },
      body: JSON.stringify({
        pinataMetadata: { name: args.fileName },
        pinataContent: args.payload,
      }),
    });
    if (!resp.ok) {
      throw new BadRequestException(`IPFS pin failed (${resp.status}).`);
    }
    const json = (await resp.json()) as { IpfsHash?: string; cid?: string };
    const cid = json.IpfsHash ?? json.cid;
    if (!cid) {
      throw new BadRequestException('IPFS pinning response missing CID.');
    }
    return { cid, uri: `ipfs://${cid}` };
  }
}

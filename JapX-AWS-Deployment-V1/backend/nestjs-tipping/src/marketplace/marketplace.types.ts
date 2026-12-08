import { SOLANA_JAP_MINT } from '../wallet/wallet-assets.registry';

export type AssetType = 'NFT_ART' | 'MUSIC' | 'MODEL_PHOTO' | 'VIDEO';

export type LicenceType =
  | 'DIGITAL_COLLECTIBLE'
  | 'PERSONAL_USE'
  | 'COMMERCIAL_LICENCE'
  | 'EXCLUSIVE_LICENCE'
  | 'MAGAZINE_COVER_LICENCE'
  | 'EDITORIAL_FEATURE_LICENCE'
  | 'FASHION_CAMPAIGN_LICENCE'
  | 'BRAND_AMBASSADOR_LICENCE'
  | 'COMMERCIAL_ADVERTISING_LICENCE'
  | 'EXCLUSIVE_IMAGE_RIGHTS'
  | 'STOCK_MEDIA_LICENCE'
  | 'MASTER_RIGHTS'
  | 'PUBLISHING_RIGHTS'
  | 'SYNC_LICENCE'
  | 'BEAT_INSTRUMENTAL_LICENCE'
  | 'DISTRIBUTION_RIGHTS'
  | 'COPYRIGHT_ASSIGNMENT'
  | 'EDITORIAL_LICENCE'
  | 'STOCK_FOOTAGE_LICENCE';

export type VerificationStatus = 'UNVERIFIED' | 'PENDING' | 'VERIFIED' | 'SUSPENDED';
export type ModerationStatus = 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED' | 'FLAGGED' | 'APPEALED';
export type ListingStatus = 'DRAFT' | 'PUBLISHED' | 'SOLD_OUT' | 'PAUSED' | 'REMOVED' | 'SUSPENDED';
export type NftMintStatus = 'PREPARED' | 'PENDING_TX' | 'MINTED' | 'FAILED';
export type SettlementState =
  | 'AWAITING_CONFIRMATION'
  | 'PAYMENT_PENDING'
  | 'PAYMENT_CONFIRMED'
  | 'RIGHTS_BEING_ASSIGNED'
  | 'COMPLETED'
  | 'REFUNDED'
  | 'DISPUTED';

export interface MarketplaceCategoryRecord {
  id: string;
  slug: string;
  displayName: string;
  assetType: AssetType;
  description: string;
  sortOrder: number;
}

export interface MarketplaceCollectionRecord {
  id: string;
  creatorUserId: string;
  name: string;
  slug: string;
  description: string;
  coverImageUrl: string | null;
  assetType: AssetType;
  network: string | null;
  contractAddress: string | null;
  isVerified: boolean;
  createdAt: string;
}

export interface MarketplaceMediaRecord {
  id: string;
  listingId: string | null;
  uploaderUserId: string;
  mediaRole: 'PREVIEW' | 'MASTER_LOCKED' | 'THUMBNAIL' | 'RELEASE_DOC' | 'EVIDENCE' | 'IPFS_METADATA';
  mimeType: string;
  fileName: string;
  fileSizeBytes: number;
  contentSha256: string;
  storageKey: string;
  publicPreviewUrl: string | null;
  lockedObjectKey: string | null;
  ipfsCid: string | null;
  createdAt: string;
}

export interface CollaboratorSplitRecord {
  name: string;
  userId?: string;
  walletAddress?: string;
  role: string;
  shareBps: number;
}

export interface MusicRightsRecord {
  id: string;
  listingId: string;
  rightsCategory: string;
  artistName: string;
  trackTitle: string;
  albumTitle: string | null;
  isrcCode: string | null;
  bpm: number | null;
  durationSeconds: number;
  masterSplitBps: number;
  publishingSplitBps: number;
  collaborators: CollaboratorSplitRecord[];
  territory: string;
  durationTerm: string;
  commercialUseAllowed: boolean;
  stemsIncluded: boolean;
  copyrightAssignmentIncluded: boolean;
  authorityDeclaration: string;
  protectedPreviewUrl: string;
  lockedMasterKey: string;
  createdAt: string;
}

export interface ModelReleaseRecord {
  id: string;
  creatorUserId: string;
  modelLegalName: string;
  modelStageName: string;
  photographerName: string;
  modelAgeVerified: boolean;
  consentSigned: boolean;
  releaseDocumentUrl: string;
  releaseDocumentSha256: string;
  verificationStatus: 'PENDING' | 'VERIFIED' | 'REJECTED';
  signedDate: string;
  createdAt: string;
}

export interface PhotoRightsRecord {
  id: string;
  listingId: string;
  licenceCategory: string;
  photographerName: string;
  photographerCopyrightRetained: boolean;
  modelName: string;
  modelReleaseId: string;
  contentStyle: string;
  usageScope: string;
  territory: string;
  durationTerm: string;
  isExclusive: boolean;
  exclusiveLockedUntil: string | null;
  createdAt: string;
}

export interface VideoRightsRecord {
  id: string;
  listingId: string;
  licenceCategory: string;
  resolution: string;
  frameRate: number;
  durationSeconds: number;
  aspectRatio: string;
  audioIncluded: boolean;
  territory: string;
  durationTerm: string;
  protectedPreviewUrl: string;
  lockedMasterKey: string;
  createdAt: string;
}

export interface NftMetadataPayload {
  name: string;
  description: string;
  image: string;
  creator: string;
  collection: string;
  tokenStandard: 'ERC-721' | 'ERC-1155' | 'SPL-NFT';
  attributes: Array<{ trait_type: string; value: string }>;
  contentHash: string;
  licenceReference: string;
  createdAt: string;
}

export interface MarketplaceNftRecord {
  id: string;
  listingId: string;
  creatorUserId: string;
  network: string;
  tokenStandard: 'ERC-721' | 'ERC-1155' | 'SPL-NFT';
  contractAddress: string;
  tokenId: string | null;
  mintStatus: NftMintStatus;
  mintTxHash: string | null;
  ownerWalletAddress: string | null;
  metadataUri: string;
  contentHash: string;
  licenceReference: string;
  metadata: NftMetadataPayload;
  verifiedBlockNumber: number | null;
  mintedAt: string | null;
  createdAt: string;
}

export interface MarketplaceListingRecord {
  id: string;
  creatorUserId: string;
  creatorHandle: string;
  collectionId: string | null;
  categoryId: string | null;
  assetType: AssetType;
  title: string;
  description: string;
  previewImageUrl: string;
  protectedPreviewUrl: string | null;
  primaryMediaId: string | null;
  licenceType: LicenceType;
  licenceDisplayLabel: string;
  rightsSummary: string;
  priceJapRaw: string;
  priceJapFormatted: string;
  priceJapDecimals: number;
  paymentAssetId: string;
  network: string;
  sellerWalletAddress: string;
  royaltyBps: number;
  supplyTotal: number;
  supplyRemaining: number;
  isForSale: boolean;
  isExclusive: boolean;
  hasActivePurchases: boolean;
  verificationStatus: VerificationStatus;
  isVerifiedSeller: boolean;
  moderationStatus: ModerationStatus;
  listingStatus: ListingStatus;
  copyrightNotice: string;
  tags: string[];
  viewsCount: number;
  previewPlaysCount: number;
  purchasesCount: number;
  nft: MarketplaceNftRecord | null;
  musicRights: Omit<MusicRightsRecord, 'lockedMasterKey'> | null;
  photoRights: PhotoRightsRecord | null;
  videoRights: Omit<VideoRightsRecord, 'lockedMasterKey'> | null;
  createdAt: string;
  updatedAt: string;
}

export interface MarketplacePurchaseRecord {
  id: string;
  listingId: string;
  listingTitle: string;
  assetType: AssetType;
  buyerUserId: string;
  sellerUserId: string;
  buyerWalletAddress: string;
  sellerWalletAddress: string;
  assetId: string;
  network: string;
  totalPaidRaw: string;
  totalPaidFormatted: string;
  platformFeeRaw: string;
  platformFeeFormatted: string;
  royaltyAmountRaw: string;
  royaltyAmountFormatted: string;
  sellerPayoutRaw: string;
  sellerPayoutFormatted: string;
  decimals: number;
  transactionSignature: string;
  idempotencyKey: string;
  settlementState: SettlementState;
  licenceAccepted: boolean;
  escrowStatus: 'HELD' | 'RELEASED' | 'REFUNDED' | 'DISPUTED';
  createdAt: string;
  completedAt: string | null;
}

export interface LicenceCertificateRecord {
  id: string;
  purchaseId: string;
  listingId: string;
  buyerUserId: string;
  sellerUserId: string;
  licenceType: string;
  licenceDisplayLabel: string;
  certificateCode: string;
  territory: string;
  durationTerm: string;
  isExclusive: boolean;
  copyrightTransferred: boolean;
  rightsSummary: string;
  assetTitle: string;
  transactionSignature: string;
  unlockedDownloadKey: string | null;
  issuedAt: string;
}

export interface ModerationRecord {
  id: string;
  listingId: string;
  reporterUserId: string | null;
  source: 'AUTOMATED' | 'USER_REPORT' | 'ADMIN_REVIEW' | 'APPEAL';
  reasonCode: string;
  details: string;
  decision: ModerationStatus;
  reviewerNotes: string | null;
  createdAt: string;
  resolvedAt: string | null;
}

export interface RoyaltyRecord {
  id: string;
  listingId: string;
  recipientUserId: string;
  recipientWalletAddress: string;
  roleLabel: string;
  shareBps: number;
}

export const JAP_DECIMALS = 6;
export const DEFAULT_PLATFORM_FEE_BPS = 500; // 5.00%
export const DEFAULT_MARKETPLACE_PAYMENT_ASSET_ID = 'sol_jap';
export const DEFAULT_SOLANA_JAP_MINT = SOLANA_JAP_MINT;

const LICENCE_LABELS: Record<string, string> = {
  DIGITAL_COLLECTIBLE: 'Digital Collectible',
  PERSONAL_USE: 'Personal Use',
  COMMERCIAL_LICENCE: 'Commercial Licence',
  EXCLUSIVE_LICENCE: 'Exclusive Licence',
  MAGAZINE_COVER_LICENCE: 'Magazine Cover Licence',
  EDITORIAL_FEATURE_LICENCE: 'Editorial Feature Licence',
  FASHION_CAMPAIGN_LICENCE: 'Fashion Campaign Licence',
  BRAND_AMBASSADOR_LICENCE: 'Brand Ambassador Licence',
  COMMERCIAL_ADVERTISING_LICENCE: 'Commercial Advertising Licence',
  EXCLUSIVE_IMAGE_RIGHTS: 'Exclusive Image Rights',
  STOCK_MEDIA_LICENCE: 'Stock Media Licence',
  MASTER_RIGHTS: 'Master Recording Rights',
  PUBLISHING_RIGHTS: 'Publishing Rights',
  SYNC_LICENCE: 'Sync Licence',
  BEAT_INSTRUMENTAL_LICENCE: 'Beat / Instrumental Licence',
  DISTRIBUTION_RIGHTS: 'Distribution Rights',
  COPYRIGHT_ASSIGNMENT: 'Copyright Assignment',
  EDITORIAL_LICENCE: 'Editorial Licence',
  STOCK_FOOTAGE_LICENCE: 'Stock Footage Licence',
};

export function toReadableLicenceLabel(licenceType: string): string {
  const key = licenceType.trim().toUpperCase();
  if (LICENCE_LABELS[key]) return LICENCE_LABELS[key];
  return key
    .split('_')
    .filter(Boolean)
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1).toLowerCase())
    .join(' ');
}

export function describeLicenceRights(licenceType: string): string {
  switch (licenceType.trim().toUpperCase()) {
    case 'COPYRIGHT_ASSIGNMENT':
      return 'Separate copyright assignment granted to buyer upon verified on-chain settlement.';
    case 'EXCLUSIVE_LICENCE':
    case 'EXCLUSIVE_IMAGE_RIGHTS':
      return 'Exclusive licence for the agreed territory and duration. Remaining competing licences are locked.';
    case 'MAGAZINE_COVER_LICENCE':
      return 'Authorised magazine cover and editorial promotion rights; photographer retains underlying copyright.';
    case 'EDITORIAL_FEATURE_LICENCE':
    case 'EDITORIAL_LICENCE':
      return 'Non-advertising editorial publication licence. Separate clearance required for brand endorsements.';
    case 'FASHION_CAMPAIGN_LICENCE':
    case 'BRAND_AMBASSADOR_LICENCE':
    case 'COMMERCIAL_ADVERTISING_LICENCE':
    case 'COMMERCIAL_LICENCE':
      return 'Commercial campaign and marketing usage rights without transferring underlying author copyright.';
    case 'MASTER_RIGHTS':
      return 'Master sound recording commercial rights under disclosed split schedule.';
    case 'PUBLISHING_RIGHTS':
      return 'Musical composition publishing share under disclosed split schedule.';
    case 'SYNC_LICENCE':
      return 'Synchronisation rights to pair this audio track with film, video, games, or digital media.';
    case 'BEAT_INSTRUMENTAL_LICENCE':
      return 'Commercial beat/instrumental licence within agreed distribution limits.';
    case 'DISTRIBUTION_RIGHTS':
      return 'Authorised digital distribution rights across streaming and retail channels.';
    case 'STOCK_MEDIA_LICENCE':
    case 'STOCK_FOOTAGE_LICENCE':
      return 'Non-exclusive royalty-free commercial media licence.';
    case 'DIGITAL_COLLECTIBLE':
      return 'Verified on-chain collectible token ownership for personal display (non-commercial).';
    default:
      return 'Personal non-commercial digital access licence.';
  }
}

export function isCopyrightTransferred(licenceType: string): boolean {
  return licenceType.trim().toUpperCase() === 'COPYRIGHT_ASSIGNMENT';
}

export function formatJapRaw(rawUnits: string | bigint, decimals: number = JAP_DECIMALS): string {
  const raw = typeof rawUnits === 'bigint' ? rawUnits : BigInt(rawUnits || '0');
  const divisor = 10n ** BigInt(decimals);
  const whole = raw / divisor;
  const frac = (raw % divisor).toString().padStart(decimals, '0').replace(/0+$/, '');
  return frac.length > 0 ? `${whole}.${frac}` : `${whole}`;
}

export function computeCheckoutFeeBreakdown(
  totalAmountRaw: bigint,
  royaltyBps: number,
  platformFeeBps: number = DEFAULT_PLATFORM_FEE_BPS,
): {
  totalAmountRaw: bigint;
  platformFeeRaw: bigint;
  royaltyAmountRaw: bigint;
  sellerPayoutRaw: bigint;
} {
  const platformFeeRaw = (totalAmountRaw * BigInt(platformFeeBps)) / 10_000n;
  const remainingAfterFee = totalAmountRaw - platformFeeRaw;
  const royaltyAmountRaw =
    royaltyBps > 0 ? (remainingAfterFee * BigInt(royaltyBps)) / 10_000n : 0n;
  const sellerPayoutRaw = totalAmountRaw - platformFeeRaw - royaltyAmountRaw;
  return {
    totalAmountRaw,
    platformFeeRaw,
    royaltyAmountRaw,
    sellerPayoutRaw,
  };
}

import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import ts from 'node:module';

const projectRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const stubCache = new Map();

function loadTsModule(relPath) {
  const fullPath = path.resolve(projectRoot, relPath);
  if (stubCache.has(fullPath)) return stubCache.get(fullPath);

  const source = fs.readFileSync(fullPath, 'utf8');
  const stripped = ts.stripTypeScriptTypes
    ? ts.stripTypeScriptTypes(source, { mode: 'transform' })
    : source;

  const nestShim = `
    class HttpError extends Error {
      constructor(message, statusCode) { super(message); this.statusCode = statusCode; }
    }
    class BadRequestException extends HttpError { constructor(m) { super(m, 400); } }
    class UnauthorizedException extends HttpError { constructor(m) { super(m, 401); } }
    class ForbiddenException extends HttpError { constructor(m) { super(m, 403); } }
    class ConflictException extends HttpError { constructor(m) { super(m, 409); } }
    const Injectable = () => (target) => target;
    const UseGuards = () => () => {};
    const Controller = () => (target) => target;
    const Get = () => () => {};
    const Post = () => () => {};
    const Patch = () => () => {};
    const Put = () => () => {};
    const Delete = () => () => {};
    const Body = () => () => {};
    const Query = () => () => {};
    const Param = () => () => {};
    const Req = () => () => {};
    const Headers = () => () => {};
    class Pool { constructor() {} async end() {} }
  `;

  const transformed = stripped
    .replace(/^import .*from '@nestjs\/common';\s*$/gm, '')
    .replace(/^import .*from 'pg';\s*$/gm, '')
    .replace(/^@Injectable\(\)\s*$/gm, '')
    .replace(/import \* as crypto from 'node:crypto';/g, "const crypto = require('node:crypto');")
    .replace(/import \{([^}]+)\} from '([^']+)';/g, (_m, imports, spec) => {
      if (spec.startsWith('.')) {
        const target = path.relative(
          projectRoot,
          path.resolve(path.dirname(fullPath), spec + '.ts'),
        );
        return `const {${imports}} = __loadLocal(${JSON.stringify(target)});`;
      }
      return '';
    })
    .replace(/export async function /g, 'async function ')
    .replace(/export function /g, 'function ')
    .replace(/export class /g, 'class ')
    .replace(/export const /g, 'const ');

  const exportNames = [
    ...source.matchAll(/export (?:async )?(?:function|class|const) (\w+)/g),
  ].map((m) => m[1]);

  const wrapperCode = `
    'use strict';
    ${nestShim}
    ${transformed}
    return { ${exportNames.join(', ')} };
  `;

  const factory = new Function('require', '__loadLocal', 'process', 'Buffer', 'Uint8Array', wrapperCode);
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    loadTsModule,
    process,
    Buffer,
    Uint8Array,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

const typesMod = loadTsModule('src/marketplace/marketplace.types.ts');
const repoMod = loadTsModule('src/marketplace/marketplace.repository.ts');
const uploadMod = loadTsModule('src/marketplace/marketplace-upload.service.ts');
const modMod = loadTsModule('src/marketplace/marketplace-moderation.service.ts');
const listingMod = loadTsModule('src/marketplace/marketplace-listing.service.ts');
const rightsMod = loadTsModule('src/marketplace/marketplace-rights.service.ts');
const nftMod = loadTsModule('src/marketplace/marketplace-nft.service.ts');
const checkoutMod = loadTsModule('src/marketplace/marketplace-checkout.service.ts');
const analyticsMod = loadTsModule('src/marketplace/marketplace-analytics.service.ts');
const solanaMod = loadTsModule('src/solana/solana-jap.service.ts');

const SELLER_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
const BUYER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const CREATOR_HASH = 'a'.repeat(64);

function createTestEnv() {
  const repo = new repoMod.MarketplaceRepository('');
  const uploadSvc = new uploadMod.MarketplaceUploadService(
    repo,
    async ({ objectKey }) => ({
      uploadUrl: `https://s3-signed.example/${objectKey}?sig=1`,
      publicBaseUrl: 'https://cdn.japx.app',
    }),
    async ({ fileName }) => ({
      cid: `bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi`,
      uri: `ipfs://bafybeigdyrzt5sfp7udm7hu76uh7y26nf3efuylqabf3oclgtqy55fbzdi/${fileName}`,
    }),
  );
  const moderationSvc = new modMod.MarketplaceModerationService(repo);
  const listingSvc = new listingMod.MarketplaceListingService(repo, moderationSvc);
  const rightsSvc = new rightsMod.MarketplaceRightsService(repo);
  const nftSvc = new nftMod.MarketplaceNftService(
    repo,
    uploadSvc,
    async ({ contractAddress, mintTxHash, expectedOwner }) => ({
      confirmed: true,
      network: 'Polygon',
      contractAddress,
      tokenId: '42',
      ownerAddress: expectedOwner,
      txHash: mintTxHash,
      blockNumber: 55123456,
    }),
  );
  const solanaSvc = new solanaMod.SolanaJapService('https://rpc.example');
  const checkoutSvc = new checkoutMod.MarketplaceCheckoutService(
    repo,
    solanaSvc,
    async (args) => ({
      signature: args.signature,
      slot: 300100200,
      blockTimeIso: new Date().toISOString(),
      verifiedAmountRaw: args.expectedAmountRaw,
      verifiedDecimals: args.expectedDecimals,
    }),
  );
  const analyticsSvc = new analyticsMod.MarketplaceAnalyticsService(repo);
  return { repo, uploadSvc, moderationSvc, listingSvc, rightsSvc, nftSvc, checkoutSvc, analyticsSvc };
}

test('Stage 1 & 5: Verified seller invariant, readable licence labels, safety moderation blocks nudity/minors and allows swimwear', async () => {
  const { repo, listingSvc, moderationSvc } = createTestEnv();

  repo.upsertSellerProfile({
    userId: 'unverified_user',
    handle: '@freshcreator',
    isVerifiedSeller: false,
    verificationStatus: 'UNVERIFIED',
    strikesCount: 0,
    suspended: false,
  });
  repo.upsertSellerProfile({
    userId: 'verified_user',
    handle: '@verifiedstudio',
    isVerifiedSeller: true,
    verificationStatus: 'VERIFIED',
    strikesCount: 0,
    suspended: false,
  });

  // Block explicit nudity
  await assert.rejects(
    () =>
      listingSvc.createListing('verified_user', '@verifiedstudio', {
        assetType: 'MODEL_PHOTO',
        title: 'Explicit nudity studio shoot',
        description: 'NSFW explicit shoot',
        previewImageUrl: 'https://cdn.japx.app/p1.jpg',
        licenceType: 'COMMERCIAL_LICENCE',
        priceJapRaw: '500000000',
        sellerWalletAddress: SELLER_SOL,
      }),
    /EXPLICIT_NUDITY_POLICY/,
  );

  // Swimwear/bikini editorial passes automated safety gate into PENDING_REVIEW and can be approved
  const swimwear = await listingSvc.createListing('verified_user', '@verifiedstudio', {
    assetType: 'MODEL_PHOTO',
    title: 'Summer Resort Swimwear Lookbook',
    description: 'Clean fashion swimwear & beachwear campaign photo',
    previewImageUrl: 'https://cdn.japx.app/swimwear.jpg',
    licenceType: 'FASHION_CAMPAIGN_LICENCE',
    priceJapRaw: '250000000',
    sellerWalletAddress: SELLER_SOL,
    tags: ['swimwear', 'fashion', 'resort'],
  });
  assert.equal(swimwear.moderationStatus, 'PENDING_REVIEW');
  assert.equal(swimwear.licenceDisplayLabel, 'Fashion Campaign Licence');

  await moderationSvc.reviewModeration(swimwear.id, 'moderator_1', 'APPROVED', 'Verified clean fashion swimwear.');

  // Unverified listing published cleanly but NEVER appears in featuredVerifiedSellers
  await listingSvc.createListing('unverified_user', '@freshcreator', {
    assetType: 'NFT_ART',
    title: 'Neon Horizon',
    description: 'Original digital artwork',
    previewImageUrl: 'https://cdn.japx.app/art.png',
    licenceType: 'DIGITAL_COLLECTIBLE',
    priceJapRaw: '100000000',
    sellerWalletAddress: SELLER_SOL,
  });

  const catalog = listingSvc.listMarketplaceCatalog({});
  assert.equal(catalog.items.length, 2);
  assert.equal(catalog.featuredVerifiedSellers.length, 1);
  assert.equal(catalog.featuredVerifiedSellers[0].creatorUserId, 'verified_user');
});

test('Stage 2: Music rights keep master locked pre-purchase & Model cover rights enforce 18+ release + exclusivity lock', async () => {
  const { listingSvc, rightsSvc } = createTestEnv();

  const song = await listingSvc.createListing('artist_1', '@soundarchitect', {
    assetType: 'MUSIC',
    title: 'Midnight Tokyo Master',
    description: 'Original synthwave master recording',
    previewImageUrl: 'https://cdn.japx.app/cover.jpg',
    licenceType: 'SYNC_LICENCE',
    priceJapRaw: '300000000',
    sellerWalletAddress: SELLER_SOL,
  });

  const attachedMusic = await rightsSvc.registerMusicLicence('artist_1', {
    listingId: song.id,
    rightsCategory: 'SYNC_LICENCE',
    artistName: 'Sound Architect',
    trackTitle: 'Midnight Tokyo',
    durationSeconds: 192,
    masterSplitBps: 5000,
    publishingSplitBps: 5000,
    collaborators: [{ name: 'Sound Architect', walletAddress: SELLER_SOL, role: 'Producer', shareBps: 10000 }],
    authorityDeclaration: 'I hold 100% master and publishing clearance.',
    protectedPreviewUrl: 'https://cdn.japx.app/previews/midnight_30s.mp3',
    lockedMasterKey: 'marketplace/locked/artist_1/midnight_master_24bit.wav',
  });
  assert.equal('lockedMasterKey' in attachedMusic, false);
  const publicListing = listingSvc.getListingDetail(song.id);
  assert.equal('lockedMasterKey' in publicListing.musicRights, false);

  // Model cover rights reject missing 18+ age verification
  const photo = await listingSvc.createListing('photog_1', '@studio_editorial', {
    assetType: 'MODEL_PHOTO',
    title: 'JapX Vogue Cover Edition',
    description: 'Commercial magazine cover portrait',
    previewImageUrl: 'https://cdn.japx.app/model_cover.jpg',
    licenceType: 'MAGAZINE_COVER_LICENCE',
    priceJapRaw: '800000000',
    sellerWalletAddress: SELLER_SOL,
  });

  await assert.rejects(
    () =>
      rightsSvc.registerModelPhotoLicence('photog_1', {
        listingId: photo.id,
        licenceCategory: 'MAGAZINE_COVER_LICENCE',
        photographerName: 'Elena Studio',
        modelLegalName: 'Aria Vance',
        modelAgeVerified: false,
        consentSigned: true,
        releaseDocumentUrl: 'https://cdn.japx.app/releases/aria.pdf',
        releaseDocumentSha256: CREATOR_HASH,
        signedDate: '2026-01-10',
        usageScope: 'Print & Digital Magazine Cover',
      }),
    /18\+ adult age verification/,
  );

  const attachedModel = await rightsSvc.registerModelPhotoLicence('photog_1', {
    listingId: photo.id,
    licenceCategory: 'MAGAZINE_COVER_LICENCE',
    photographerName: 'Elena Studio',
    modelLegalName: 'Aria Vance',
    modelAgeVerified: true,
    consentSigned: true,
    releaseDocumentUrl: 'https://cdn.japx.app/releases/aria.pdf',
    releaseDocumentSha256: CREATOR_HASH,
    signedDate: '2026-01-10',
    usageScope: 'Print & Digital Magazine Cover',
    isExclusive: true,
  });
  assert.equal(attachedModel.photoRights.photographerCopyrightRetained, true);

  // Second listing trying conflicting exclusive licence for same model is blocked
  const photoConflict = await listingSvc.createListing('photog_1', '@studio_editorial', {
    assetType: 'MODEL_PHOTO',
    title: 'Second Exclusive Aria Shoot',
    description: 'Conflicting exclusive cover',
    previewImageUrl: 'https://cdn.japx.app/model2.jpg',
    licenceType: 'EXCLUSIVE_IMAGE_RIGHTS',
    priceJapRaw: '900000000',
    sellerWalletAddress: SELLER_SOL,
  });

  await assert.rejects(
    () =>
      rightsSvc.registerModelPhotoLicence('photog_1', {
        listingId: photoConflict.id,
        licenceCategory: 'EXCLUSIVE_IMAGE_RIGHTS',
        photographerName: 'Elena Studio',
        modelLegalName: 'Aria Vance',
        modelAgeVerified: true,
        consentSigned: true,
        releaseDocumentUrl: 'https://cdn.japx.app/releases/aria.pdf',
        releaseDocumentSha256: CREATOR_HASH,
        signedDate: '2026-01-10',
        usageScope: 'Exclusive Global Billboard',
        isExclusive: true,
      }),
    /Exclusivity conflict/,
  );
});

test('Stage 3: NFT mint refuses unconfigured contract, builds metadata + verifies tx proof before MINTED', async () => {
  const { listingSvc, nftSvc } = createTestEnv();

  const art = await listingSvc.createListing('creator_nft', '@pixelartisan', {
    assetType: 'NFT_ART',
    title: 'Golden Sovereign',
    description: '1/1 verified generative gold edition',
    previewImageUrl: 'https://cdn.japx.app/golden.png',
    licenceType: 'DIGITAL_COLLECTIBLE',
    priceJapRaw: '400000000',
    sellerWalletAddress: SELLER_SOL,
  });

  // Must refuse when no contract is configured for Polygon without inventing a fake address
  delete process.env.POLYGON_ERC721_CONTRACT;
  await assert.rejects(
    () =>
      nftSvc.prepareOrVerifyMint('creator_nft', {
        listingId: art.id,
        network: 'Polygon',
        tokenStandard: 'ERC-721',
        ownerWalletAddress: '0x2222222222222222222222222222222222222222',
        contentHash: CREATOR_HASH,
      }),
    /No verified NFT contract is configured/,
  );

  // With configured contract & no txHash -> stays PREPARED, never MINTED
  process.env.POLYGON_ERC721_CONTRACT = '0x3333333333333333333333333333333333333333';
  const prepared = await nftSvc.prepareOrVerifyMint('creator_nft', {
    listingId: art.id,
    network: 'Polygon',
    tokenStandard: 'ERC-721',
    ownerWalletAddress: '0x2222222222222222222222222222222222222222',
    contentHash: CREATOR_HASH,
  });
  assert.equal(prepared.mintStatus, 'PREPARED');
  assert.equal(prepared.tokenId, null);

  // With verified on-chain mint tx -> becomes MINTED with verified tokenId & contract
  const minted = await nftSvc.prepareOrVerifyMint('creator_nft', {
    listingId: art.id,
    network: 'Polygon',
    tokenStandard: 'ERC-721',
    ownerWalletAddress: '0x2222222222222222222222222222222222222222',
    contentHash: CREATOR_HASH,
    mintTxHash: '0x' + 'b'.repeat(64),
  });
  assert.equal(minted.mintStatus, 'MINTED');
  assert.equal(minted.tokenId, '42');
  assert.equal(minted.contractAddress, '0x3333333333333333333333333333333333333333');
  delete process.env.POLYGON_ERC721_CONTRACT;
});

test('Stage 4 & 5: Real JAP checkout verifies tx, calculates payouts, unlocks certificate, blocks post-purchase rights downgrade & populates analytics', async () => {
  const { listingSvc, rightsSvc, checkoutSvc, analyticsSvc } = createTestEnv();

  const track = await listingSvc.createListing('seller_99', '@beatsmith', {
    assetType: 'MUSIC',
    title: 'Eclipse Stems',
    description: 'Commercial beat licence + stems',
    previewImageUrl: 'https://cdn.japx.app/eclipse.jpg',
    licenceType: 'COMMERCIAL_LICENCE',
    priceJapRaw: '1000000000', // 1000 JAP
    royaltyBps: 1000, // 10%
    sellerWalletAddress: SELLER_SOL,
    supplyTotal: 5,
  });

  await rightsSvc.registerMusicLicence('seller_99', {
    listingId: track.id,
    rightsCategory: 'COMMERCIAL_LICENCE',
    artistName: 'BeatSmith',
    trackTitle: 'Eclipse',
    durationSeconds: 140,
    masterSplitBps: 8000,
    publishingSplitBps: 2000,
    collaborators: [],
    authorityDeclaration: 'Original work by BeatSmith.',
    protectedPreviewUrl: 'https://cdn.japx.app/eclipse_preview.mp3',
    lockedMasterKey: 'marketplace/locked/seller_99/eclipse_full_stems.zip',
  });

  await listingSvc.trackEvent(track.id, 'VIEW');
  await listingSvc.trackEvent(track.id, 'PREVIEW_PLAY');

  // Must require licence acceptance
  await assert.rejects(
    () =>
      checkoutSvc.purchaseListing('buyer_1', {
        listingId: track.id,
        buyerWalletAddress: BUYER_SOL,
        assetId: 'sol_jap',
        amountRaw: '1000000000',
        decimals: 6,
        transactionSignature: '5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d',
        licenceAccepted: false,
      }),
    /accept the licence\/rights terms/,
  );

  // Successful verified JAP settlement
  const result = await checkoutSvc.purchaseListing('buyer_1', {
    listingId: track.id,
    buyerWalletAddress: BUYER_SOL,
    assetId: 'sol_jap',
    amountRaw: '1000000000',
    decimals: 6,
    transactionSignature: '5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d',
    idempotencyKey: 'idem_mkt_1',
    licenceAccepted: true,
  });

  assert.equal(result.created, true);
  assert.equal(result.purchase.settlementState, 'COMPLETED');
  assert.equal(result.purchase.platformFeeFormatted, '50'); // 5% of 1000 JAP
  assert.equal(result.purchase.royaltyAmountFormatted, '95'); // 10% of 950 JAP
  assert.equal(result.purchase.sellerPayoutFormatted, '855'); // remaining
  assert.equal(
    result.certificate.unlockedDownloadKey,
    'marketplace/locked/seller_99/eclipse_full_stems.zip',
  );

  // Seller cannot downgrade licence to PERSONAL_USE after purchase
  await assert.rejects(
    () =>
      listingSvc.updateListing(track.id, 'seller_99', {
        licenceType: 'PERSONAL_USE',
      }),
    /Cannot reduce or downgrade rights/,
  );

  // Replay signature rejected
  await assert.rejects(
    () =>
      checkoutSvc.purchaseListing('buyer_2', {
        listingId: track.id,
        buyerWalletAddress: BUYER_SOL,
        assetId: 'sol_jap',
        amountRaw: '1000000000',
        decimals: 6,
        transactionSignature: '5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d',
        idempotencyKey: 'idem_mkt_replay',
        licenceAccepted: true,
      }),
    /Duplicate transactionSignature/,
  );

  // Analytics & buyer collection reflect real settlement
  const sellerDash = analyticsSvc.getCreatorDashboard('seller_99');
  assert.equal(sellerDash.summary.totalSalesCount, 1);
  assert.equal(sellerDash.summary.totalViews, 1);
  assert.equal(sellerDash.summary.totalPreviews, 1);
  assert.equal(sellerDash.summary.netEarningsFormatted, '855');

  const buyerDash = analyticsSvc.getCreatorDashboard('buyer_1');
  assert.equal(buyerDash.myCollection.length, 1);
  assert.equal(buyerDash.myCollection[0].certificate.certificateCode, result.certificate.certificateCode);
});

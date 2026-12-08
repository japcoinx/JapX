import { Body, Controller, Delete, Get, Param, Patch, Post, Query, Req, UseGuards } from '@nestjs/common';
import { AuthenticatedRequest, JwtAuthGuard } from '../auth/jwt-auth.guard';
import { MarketplaceAnalyticsService } from './marketplace-analytics.service';
import { CreateMarketplacePurchaseDto, MarketplaceCheckoutService } from './marketplace-checkout.service';
import {
  CreateMarketplaceListingDto,
  MarketplaceListingService,
  UpdateMarketplaceListingDto,
} from './marketplace-listing.service';
import { MarketplaceModerationService, SubmitAppealDto, SubmitReportDto } from './marketplace-moderation.service';
import { MarketplaceNftService, MintMarketplaceNftDto } from './marketplace-nft.service';
import {
  MarketplaceRightsService,
  RegisterModelPhotoRightsDto,
  RegisterMusicRightsDto,
  RegisterVideoRightsDto,
} from './marketplace-rights.service';
import { AssetType } from './marketplace.types';
import { MarketplaceUploadService, PresignMarketplaceUploadDto } from './marketplace-upload.service';

@Controller('marketplace')
export class MarketplaceController {
  constructor(
    private readonly listingService: MarketplaceListingService,
    private readonly uploadService: MarketplaceUploadService,
    private readonly rightsService: MarketplaceRightsService,
    private readonly nftService: MarketplaceNftService,
    private readonly checkoutService: MarketplaceCheckoutService,
    private readonly moderationService: MarketplaceModerationService,
    private readonly analyticsService: MarketplaceAnalyticsService,
  ) {}

  @Get('categories')
  listCategories() {
    return { success: true, data: this.listingService.listCategories() };
  }

  @Get('collections')
  async listCollections(@Query('creatorUserId') creatorUserId?: string) {
    return { success: true, data: await this.listingService.listCollections(creatorUserId) };
  }

  @Post('collections')
  @UseGuards(JwtAuthGuard)
  async createCollection(
    @Req() req: AuthenticatedRequest,
    @Body()
    body: {
      name: string;
      description?: string;
      coverImageUrl?: string | null;
      assetType: AssetType;
      network?: string | null;
      contractAddress?: string | null;
    },
  ) {
    const created = await this.listingService.createCollection(req.user!.userId, body);
    return { success: true, data: created };
  }

  @Get('listings')
  listListings(
    @Query('assetType') assetType?: string,
    @Query('category') category?: string,
    @Query('search') search?: string,
    @Query('licenceType') licenceType?: string,
    @Query('minPriceJapRaw') minPriceJapRaw?: string,
    @Query('maxPriceJapRaw') maxPriceJapRaw?: string,
    @Query('verifiedOnly') verifiedOnly?: string,
    @Query('sort') sort?: string,
    @Query('creatorUserId') creatorUserId?: string,
  ) {
    const data = this.listingService.listMarketplaceCatalog({
      assetType,
      category,
      search,
      licenceType,
      minPriceJapRaw,
      maxPriceJapRaw,
      verifiedOnly,
      sort,
      creatorUserId,
    });
    return { success: true, data };
  }

  @Get('listings/:id')
  getListing(@Param('id') id: string) {
    return { success: true, data: this.listingService.getListingDetail(id) };
  }

  @Post('listings')
  @UseGuards(JwtAuthGuard)
  async createListing(@Req() req: AuthenticatedRequest, @Body() body: CreateMarketplaceListingDto) {
    const user = req.user!;
    const handle = user.handle || user.email?.split('@')[0] || user.userId;
    const created = await this.listingService.createListing(user.userId, handle, body);
    return { success: true, data: created };
  }

  @Patch('listings/:id')
  @UseGuards(JwtAuthGuard)
  async updateListing(
    @Req() req: AuthenticatedRequest,
    @Param('id') id: string,
    @Body() body: UpdateMarketplaceListingDto,
  ) {
    const updated = await this.listingService.updateListing(id, req.user!.userId, body);
    return { success: true, data: updated };
  }

  @Delete('listings/:id')
  @UseGuards(JwtAuthGuard)
  async deleteListing(@Req() req: AuthenticatedRequest, @Param('id') id: string) {
    const result = await this.listingService.deleteOrArchiveListing(id, req.user!.userId);
    return { success: true, data: result };
  }

  @Post('listings/:id/events')
  async trackEvent(
    @Param('id') id: string,
    @Body() body: { eventType: 'VIEW' | 'PREVIEW_PLAY' },
  ) {
    const counts = await this.listingService.trackEvent(id, body.eventType ?? 'VIEW');
    return { success: true, data: counts };
  }

  @Post('uploads/presign')
  @UseGuards(JwtAuthGuard)
  async presignUpload(@Req() req: AuthenticatedRequest, @Body() body: PresignMarketplaceUploadDto) {
    const presigned = await this.uploadService.presignUpload(req.user!.userId, body);
    return { success: true, data: presigned };
  }

  @Post('music/licences')
  @UseGuards(JwtAuthGuard)
  async registerMusicLicence(@Req() req: AuthenticatedRequest, @Body() body: RegisterMusicRightsDto) {
    const data = await this.rightsService.registerMusicLicence(req.user!.userId, body);
    return { success: true, data };
  }

  @Post('models/licences')
  @UseGuards(JwtAuthGuard)
  async registerModelLicence(
    @Req() req: AuthenticatedRequest,
    @Body() body: RegisterModelPhotoRightsDto,
  ) {
    const data = await this.rightsService.registerModelPhotoLicence(req.user!.userId, body);
    return { success: true, data };
  }

  @Post('videos/licences')
  @UseGuards(JwtAuthGuard)
  async registerVideoLicence(@Req() req: AuthenticatedRequest, @Body() body: RegisterVideoRightsDto) {
    const data = await this.rightsService.registerVideoLicence(req.user!.userId, body);
    return { success: true, data };
  }

  @Get('nfts/contracts')
  getConfiguredNftContracts() {
    return { success: true, data: this.nftService.getConfiguredContracts() };
  }

  @Post('nfts/mint')
  @UseGuards(JwtAuthGuard)
  async mintNft(@Req() req: AuthenticatedRequest, @Body() body: MintMarketplaceNftDto) {
    const data = await this.nftService.prepareOrVerifyMint(req.user!.userId, body);
    return { success: true, data };
  }

  @Get('nfts/:tokenId')
  getNft(@Param('tokenId') tokenId: string) {
    return { success: true, data: this.nftService.getNftDetails(tokenId) };
  }

  @Post('purchases')
  @UseGuards(JwtAuthGuard)
  async purchaseListing(
    @Req() req: AuthenticatedRequest,
    @Body() body: CreateMarketplacePurchaseDto,
  ) {
    const res = await this.checkoutService.purchaseListing(req.user!.userId, body);
    return { success: true, data: res };
  }

  @Get('purchases/:purchaseId')
  @UseGuards(JwtAuthGuard)
  getPurchase(@Req() req: AuthenticatedRequest, @Param('purchaseId') purchaseId: string) {
    return {
      success: true,
      data: this.checkoutService.getPurchaseForUser(purchaseId, req.user!.userId),
    };
  }

  @Get('purchases/:purchaseId/certificate')
  @UseGuards(JwtAuthGuard)
  getCertificate(@Req() req: AuthenticatedRequest, @Param('purchaseId') purchaseId: string) {
    return {
      success: true,
      data: this.rightsService.getPurchaseCertificate(purchaseId, req.user!.userId),
    };
  }

  @Post('purchases/:purchaseId/release-escrow')
  @UseGuards(JwtAuthGuard)
  releaseEscrow(@Req() req: AuthenticatedRequest, @Param('purchaseId') purchaseId: string) {
    return {
      success: true,
      data: this.checkoutService.releaseEscrow(purchaseId, req.user!.userId),
    };
  }

  @Post('purchases/:purchaseId/dispute')
  @UseGuards(JwtAuthGuard)
  openDispute(
    @Req() req: AuthenticatedRequest,
    @Param('purchaseId') purchaseId: string,
    @Body() body: { reason: string },
  ) {
    return {
      success: true,
      data: this.checkoutService.openDispute(purchaseId, req.user!.userId, body.reason),
    };
  }

  @Post('moderation/report')
  @UseGuards(JwtAuthGuard)
  async reportListing(@Req() req: AuthenticatedRequest, @Body() body: SubmitReportDto) {
    const data = await this.moderationService.reportListing(req.user!.userId, body);
    return { success: true, data };
  }

  @Get('moderation/status/:listingId')
  getModerationStatus(@Param('listingId') listingId: string) {
    return { success: true, data: this.moderationService.getModerationStatus(listingId) };
  }

  @Post('moderation/appeal')
  @UseGuards(JwtAuthGuard)
  async submitAppeal(@Req() req: AuthenticatedRequest, @Body() body: SubmitAppealDto) {
    const data = await this.moderationService.submitAppeal(req.user!.userId, body);
    return { success: true, data };
  }

  @Get('creator/dashboard')
  @UseGuards(JwtAuthGuard)
  getCreatorDashboard(@Req() req: AuthenticatedRequest) {
    return {
      success: true,
      data: this.analyticsService.getCreatorDashboard(req.user!.userId),
    };
  }

  @Get('creator/sales')
  @UseGuards(JwtAuthGuard)
  getCreatorSales(@Req() req: AuthenticatedRequest) {
    return {
      success: true,
      data: this.analyticsService.getCreatorSales(req.user!.userId),
    };
  }
}

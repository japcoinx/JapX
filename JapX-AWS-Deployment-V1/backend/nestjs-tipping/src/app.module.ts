import { Module } from '@nestjs/common';
import { JwtAuthGuard } from './auth/jwt-auth.guard';
import { SolanaJapService } from './solana/solana-jap.service';
import { WalletBalanceService } from './wallet/wallet-balance.service';
import { WalletController } from './wallet/wallet.controller';
import { TipTransactionRepository } from './tips/tip-transaction.repository';
import { LiveTipService } from './tips/live-tip.service';
import { LiveTipController } from './tips/live-tip.controller';
import { PostTipService } from './tips/post-tip.service';
import { PostTipController } from './tips/post-tip.controller';
import { MarketplaceRepository } from './marketplace/marketplace.repository';
import { MarketplaceUploadService } from './marketplace/marketplace-upload.service';
import { MarketplaceModerationService } from './marketplace/marketplace-moderation.service';
import { MarketplaceListingService } from './marketplace/marketplace-listing.service';
import { MarketplaceRightsService } from './marketplace/marketplace-rights.service';
import { MarketplaceNftService } from './marketplace/marketplace-nft.service';
import { MarketplaceCheckoutService } from './marketplace/marketplace-checkout.service';
import { MarketplaceAnalyticsService } from './marketplace/marketplace-analytics.service';
import { MarketplaceController } from './marketplace/marketplace.controller';
import { DaoRepository } from './dao/dao.repository';
import { DaoService } from './dao/dao.service';
import { DaoController } from './dao/dao.controller';
import { LiveGiftsRepository } from './gifts/live-gifts.repository';
import { LiveGiftOutboxWorker } from './gifts/live-gift-outbox.worker';
import { BuiltInWebRtcSfuProvider } from './gifts/battle-video-sfu.provider';
import { LiveGiftsService } from './gifts/live-gifts.service';
import { LiveGiftsController } from './gifts/live-gifts.controller';
import { JapIdAuthService } from './auth/jap-id-auth.service';
import { JapIdAuthController } from './auth/jap-id-auth.controller';

@Module({
  controllers: [
    WalletController,
    LiveTipController,
    PostTipController,
    MarketplaceController,
    DaoController,
    LiveGiftsController,
    JapIdAuthController,
  ],
  providers: [
    JwtAuthGuard,
    SolanaJapService,
    WalletBalanceService,
    TipTransactionRepository,
    LiveTipService,
    PostTipService,
    MarketplaceRepository,
    MarketplaceUploadService,
    MarketplaceModerationService,
    MarketplaceListingService,
    MarketplaceRightsService,
    MarketplaceNftService,
    MarketplaceCheckoutService,
    MarketplaceAnalyticsService,
    DaoRepository,
    DaoService,
    LiveGiftsRepository,
    LiveGiftOutboxWorker,
    BuiltInWebRtcSfuProvider,
    LiveGiftsService,
    JapIdAuthService,
  ],
})
export class AppModule {}

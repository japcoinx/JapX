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

@Module({
  controllers: [WalletController, LiveTipController, PostTipController],
  providers: [
    JwtAuthGuard,
    SolanaJapService,
    WalletBalanceService,
    TipTransactionRepository,
    LiveTipService,
    PostTipService,
  ],
})
export class AppModule {}

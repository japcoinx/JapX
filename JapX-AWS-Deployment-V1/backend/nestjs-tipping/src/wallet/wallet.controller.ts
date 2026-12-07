import { BadRequestException, Controller, Get, Query, UseGuards } from '@nestjs/common';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { SolanaJapService } from '../solana/solana-jap.service';
import { WalletBalanceService } from './wallet-balance.service';

@Controller('wallet')
export class WalletController {
  constructor(
    private readonly walletBalanceService: WalletBalanceService,
    private readonly solanaJapService: SolanaJapService,
  ) {}

  @Get('assets')
  async getAssets() {
    const assets = await this.walletBalanceService.listAssets();
    return { assets };
  }

  @UseGuards(JwtAuthGuard)
  @Get('balances')
  async getBalances(
    @Query('solanaAddress') solanaAddress?: string,
    @Query('ethereumAddress') ethereumAddress?: string,
    @Query('polygonAddress') polygonAddress?: string,
    @Query('bitcoinAddress') bitcoinAddress?: string,
  ) {
    const balances = await this.walletBalanceService.fetchBalances({
      solanaAddress,
      ethereumAddress,
      polygonAddress,
      bitcoinAddress,
    });
    return { balances };
  }

  @UseGuards(JwtAuthGuard)
  @Get('solana/jap/balance')
  async getSolanaJapBalance(@Query('address') address?: string) {
    if (!address || address.trim().length === 0) {
      throw new BadRequestException('Query parameter address is required.');
    }
    return this.solanaJapService.getSolanaJapBalance(address.trim());
  }
}

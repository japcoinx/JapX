import { BadRequestException, Injectable } from '@nestjs/common';
import { SOLANA_JAP_MINT } from '../wallet/wallet-assets.registry';
import { SolanaJapService, isValidSolanaAddress } from '../solana/solana-jap.service';
import { TipTransactionRecord, TipTransactionRepository } from './tip-transaction.repository';

export interface SubmitLiveTipDto {
  creatorUserId: string;
  senderSolanaAddress: string;
  recipientSolanaAddress: string;
  assetId: string;
  assetSymbol: string;
  network: string;
  mintOrContractAddress: string;
  amountRaw: string;
  decimals: number;
  transactionSignature: string;
  idempotencyKey?: string;
}

@Injectable()
export class LiveTipService {
  constructor(
    private readonly solanaJapService: SolanaJapService,
    private readonly tipRepository: TipTransactionRepository,
  ) {}

  async submitLivestreamTip(
    senderUserId: string,
    liveId: string,
    dto: SubmitLiveTipDto,
  ): Promise<{ tip: TipTransactionRecord; created: boolean }> {
    if (!senderUserId || senderUserId.trim().length === 0) {
      throw new BadRequestException('Authenticated sender userId is required.');
    }
    if (!liveId || liveId.trim().length === 0) {
      throw new BadRequestException('liveId is required.');
    }

    // Hard-enforce Solana $JAP exclusivity for livestream tipping
    if (dto.assetId !== 'sol_jap') {
      throw new BadRequestException(
        `Livestream tipping exclusively accepts Solana JAP (sol_jap). Received assetId: ${dto.assetId}.`,
      );
    }
    if (dto.assetSymbol !== 'JAP') {
      throw new BadRequestException(
        `Livestream tipping exclusively accepts symbol JAP. Received: ${dto.assetSymbol}.`,
      );
    }
    if (dto.network !== 'Solana') {
      throw new BadRequestException(
        `Livestream tipping exclusively runs on Solana Mainnet. Received network: ${dto.network}.`,
      );
    }
    if (dto.mintOrContractAddress !== SOLANA_JAP_MINT) {
      throw new BadRequestException(
        `Livestream tipping exclusively allows official Solana JAP mint ${SOLANA_JAP_MINT}.`,
      );
    }

    if (!isValidSolanaAddress(dto.senderSolanaAddress)) {
      throw new BadRequestException('Invalid sender Solana wallet address.');
    }
    if (!isValidSolanaAddress(dto.recipientSolanaAddress)) {
      throw new BadRequestException('Invalid creator Solana receiving address.');
    }
    if (!/^\d+$/.test(dto.amountRaw) || BigInt(dto.amountRaw) <= 0n) {
      throw new BadRequestException('Tip amountRaw must be a positive integer string.');
    }

    // Verify official mint on-chain and check decimals
    const mintInfo = await this.solanaJapService.verifyOfficialJapMint(SOLANA_JAP_MINT);
    if (!mintInfo.verified) {
      throw new BadRequestException(
        mintInfo.verificationReason ?? 'Official Solana JAP mint verification failed.',
      );
    }
    if (Number(dto.decimals) !== mintInfo.decimals) {
      throw new BadRequestException(
        `Decimals mismatch: request specified ${dto.decimals}, on-chain mint has ${mintInfo.decimals}.`,
      );
    }

    // Verify creator Solana wallet if registered on backend
    const creatorWallets = await this.tipRepository.getCreatorWallets(dto.creatorUserId);
    if (creatorWallets?.solanaAddress && creatorWallets.solanaAddress !== dto.recipientSolanaAddress) {
      throw new BadRequestException(
        'Recipient address does not match creator registered Solana wallet.',
      );
    }

    // Verify confirmed on-chain SPL / Token-2022 transfer for exact mint, amount, and creator ATA
    const confirmed = await this.solanaJapService.verifyConfirmedSplTransfer({
      signature: dto.transactionSignature,
      expectedMint: SOLANA_JAP_MINT,
      expectedSenderOwner: dto.senderSolanaAddress,
      expectedRecipientOwner: dto.recipientSolanaAddress,
      expectedAmountRaw: BigInt(dto.amountRaw),
      expectedDecimals: mintInfo.decimals,
      expectedTokenProgramId: mintInfo.tokenProgramId,
    });

    const idempotencyKey =
      dto.idempotencyKey?.trim() || `live:${liveId}:${dto.transactionSignature}`;

    return this.tipRepository.recordConfirmedTipIdempotent({
      senderUserId,
      creatorUserId: dto.creatorUserId,
      contentType: 'LIVESTREAM',
      contentId: liveId,
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: SOLANA_JAP_MINT,
      amountRaw: BigInt(dto.amountRaw).toString(),
      decimals: mintInfo.decimals,
      transactionSignature: dto.transactionSignature,
      idempotencyKey,
      confirmedAt: confirmed.blockTimeIso,
    });
  }

  async getLivestreamTips(liveId: string): Promise<TipTransactionRecord[]> {
    return this.tipRepository.listByContent('LIVESTREAM', liveId);
  }
}

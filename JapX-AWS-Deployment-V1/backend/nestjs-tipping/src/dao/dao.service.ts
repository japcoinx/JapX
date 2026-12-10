import { BadRequestException, ConflictException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { ConfirmedOnChainTip, SolanaJapService } from '../solana/solana-jap.service';
import {
  ETHEREUM_JAP_CONTRACT,
  SOLANA_JAP_MINT,
  WALLET_ASSET_REGISTRY,
} from '../wallet/wallet-assets.registry';
import { DaoRepository } from './dao.repository';
import {
  CastDaoVoteDto,
  DaoCauseRecord,
  DaoTreasuryConfigRecord,
  DaoVoteChoice,
  DaoVoteReceiptRecord,
  parseDecimalToRawUnits,
} from './dao.types';

export type DaoFeeVerifier = (input: {
  assetId: 'sol_jap' | 'eth_jap';
  network: 'Solana' | 'Ethereum';
  senderAddress: string;
  treasuryAddress: string;
  expectedAmountRaw: bigint;
  expectedDecimals: number;
  signature: string;
}) => Promise<ConfirmedOnChainTip>;

const VALID_JAP_ID_REGEX = /^[a-z0-9][a-z0-9-]{1,61}\.(jap|kenya|dubai|singapore)$/;

@Injectable()
export class DaoService {
  private readonly feeVerifier: DaoFeeVerifier;

  constructor(
    private readonly repository: DaoRepository,
    private readonly solanaJapService: SolanaJapService,
    feeVerifier?: DaoFeeVerifier,
  ) {
    this.feeVerifier = feeVerifier ?? ((args) => this.defaultVerifyFeePayment(args));
  }

  getTreasuryConfig(): DaoTreasuryConfigRecord {
    return {
      solanaTreasuryAddress: (process.env.DAO_TREASURY_SOLANA ?? '').trim(),
      ethereumTreasuryAddress: (process.env.DAO_TREASURY_ETHEREUM ?? '').trim(),
      solanaJapMint: SOLANA_JAP_MINT,
      ethereumJapContract: ETHEREUM_JAP_CONTRACT,
    };
  }

  async listCauses(category?: string): Promise<{
    items: DaoCauseRecord[];
    treasuryConfig: DaoTreasuryConfigRecord;
  }> {
    const items = await this.repository.listCauses(category);
    return {
      items,
      treasuryConfig: this.getTreasuryConfig(),
    };
  }

  async listVotesForUser(voterUserId: string): Promise<DaoVoteReceiptRecord[]> {
    return this.repository.listVotesForUser(voterUserId);
  }

  async castVote(
    voterUserId: string,
    causeId: string,
    dto: CastDaoVoteDto,
  ): Promise<{ receipt: DaoVoteReceiptRecord; created: boolean }> {
    if (!voterUserId?.trim()) {
      throw new BadRequestException('Authenticated voter userId is required.');
    }
    const cleanJapId = (dto.japIdDomain ?? '').trim().toLowerCase();
    if (!VALID_JAP_ID_REGEX.test(cleanJapId)) {
      throw new BadRequestException(
        'A connected valid JAP ID domain (.jap, .kenya, .dubai, or .singapore) is required to vote.',
      );
    }

    const choice = (dto.choice ?? '').trim().toUpperCase();
    if (choice !== 'FOR' && choice !== 'AGAINST') {
      throw new BadRequestException('Vote choice must be FOR or AGAINST.');
    }

    if (dto.assetId !== 'sol_jap' && dto.assetId !== 'eth_jap') {
      throw new BadRequestException(
        `Unsupported voting fee asset ${dto.assetId}. Only sol_jap and eth_jap are enabled.`,
      );
    }

    const asset = WALLET_ASSET_REGISTRY.find((a) => a.id === dto.assetId);
    if (!asset || !asset.enabled) {
      throw new BadRequestException(`Asset ${dto.assetId} is currently disabled.`);
    }

    const senderWallet = (dto.voterWalletAddress ?? '').trim();
    if (!senderWallet) {
      throw new BadRequestException('Connected JapX voterWalletAddress is required.');
    }

    const txSig = (dto.transactionSignature ?? '').trim();
    if (!txSig) {
      throw new BadRequestException('On-chain transactionSignature for the voting fee is required.');
    }
    if (!dto.ballotMessage?.trim() || !dto.ballotSignatureProof?.trim()) {
      throw new BadRequestException('Signed Turnkey ballotMessage and ballotSignatureProof are required.');
    }
    if (!/^\d+$/.test(dto.feeAmountRaw) || BigInt(dto.feeAmountRaw) <= 0n) {
      throw new BadRequestException('feeAmountRaw must be a positive integer string.');
    }

    const treasuryConfig = this.getTreasuryConfig();
    const treasuryAddress =
      dto.assetId === 'sol_jap'
        ? treasuryConfig.solanaTreasuryAddress
        : treasuryConfig.ethereumTreasuryAddress;
    if (!treasuryAddress) {
      throw new BadRequestException(
        `DAO treasury address for ${asset.network} is not configured on the server.`,
      );
    }

    const cause = await this.repository.getCauseById(causeId);
    if (!cause) {
      throw new BadRequestException(`DAO cause ${causeId} not found.`);
    }
    if (cause.status !== 'ACTIVE') {
      throw new BadRequestException(`Cause ${cause.proposalCode} is ${cause.status} and closed for voting.`);
    }

    const idempotencyKey =
      dto.idempotencyKey?.trim() || `dao:${cause.id}:${voterUserId}:${txSig}`;

    const existingIdem = await this.repository.findVoteByIdempotency(idempotencyKey);
    if (existingIdem) {
      return { receipt: existingIdem, created: false };
    }

    const existingSig = await this.repository.findVoteBySignature(txSig);
    if (existingSig) {
      throw new ConflictException(`Transaction signature ${txSig} has already been used for a vote.`);
    }

    const existingVoter = await this.repository.findExistingVoterReceipt(
      cause.id,
      voterUserId,
      cleanJapId,
    );
    if (existingVoter) {
      throw new ConflictException(
        `JAP ID ${cleanJapId} has already cast a verified vote (${existingVoter.choice}) on ${cause.proposalCode}.`,
      );
    }

    const decimals = Number.isInteger(dto.feeDecimals) ? dto.feeDecimals : cause.feeDecimals;
    const expectedFeeRaw = parseDecimalToRawUnits(cause.votingFeeJap, decimals);
    const paidRaw = BigInt(dto.feeAmountRaw);
    if (paidRaw < expectedFeeRaw) {
      throw new BadRequestException(
        `Insufficient voting fee for ${cause.proposalCode}: requires ${cause.votingFeeJap} JAP (${expectedFeeRaw} raw), got ${paidRaw}.`,
      );
    }

    const confirmed = await this.feeVerifier({
      assetId: dto.assetId,
      network: asset.network as 'Solana' | 'Ethereum',
      senderAddress: senderWallet,
      treasuryAddress,
      expectedAmountRaw: expectedFeeRaw,
      expectedDecimals: decimals,
      signature: txSig,
    });

    const receipt: DaoVoteReceiptRecord = {
      id: `vote_${crypto.randomUUID()}`,
      causeId: cause.id,
      causeTitle: cause.title,
      proposalCode: cause.proposalCode,
      voterUserId,
      voterJapId: cleanJapId,
      voterWalletAddress: senderWallet,
      choice: choice as DaoVoteChoice,
      assetId: dto.assetId,
      network: asset.network as 'Solana' | 'Ethereum',
      feeAmountJap: cause.votingFeeJap,
      feeAmountRaw: confirmed.verifiedAmountRaw.toString(),
      feeDecimals: confirmed.verifiedDecimals,
      transactionSignature: confirmed.signature,
      ballotMessage: dto.ballotMessage.trim(),
      ballotSignatureProof: dto.ballotSignatureProof.trim(),
      idempotencyKey,
      blockSlot: confirmed.slot,
      createdAtEpochMs: Date.now(),
    };

    const saved = await this.repository.saveVoteAndIncrementCause(receipt);
    return { receipt: saved, created: true };
  }

  private async defaultVerifyFeePayment(input: {
    assetId: 'sol_jap' | 'eth_jap';
    network: 'Solana' | 'Ethereum';
    senderAddress: string;
    treasuryAddress: string;
    expectedAmountRaw: bigint;
    expectedDecimals: number;
    signature: string;
  }): Promise<ConfirmedOnChainTip> {
    if (input.assetId === 'sol_jap') {
      return this.solanaJapService.verifyConfirmedJapTransfer({
        signature: input.signature,
        expectedMint: SOLANA_JAP_MINT,
        expectedSenderOwner: input.senderAddress,
        expectedRecipientOwner: input.treasuryAddress,
        expectedAmountRaw: input.expectedAmountRaw,
        expectedDecimals: input.expectedDecimals,
      });
    }

    const rpcUrl = process.env.ETHEREUM_RPC_URL ?? 'https://ethereum-rpc.publicnode.com';
    const resp = await fetch(rpcUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        jsonrpc: '2.0',
        id: 1,
        method: 'eth_getTransactionReceipt',
        params: [input.signature],
      }),
    });
    const json = (await resp.json()) as {
      result?: {
        status?: string;
        blockNumber?: string;
        logs?: Array<{ address?: string; topics?: string[]; data?: string }>;
      } | null;
    };
    const receipt = json.result;
    if (!receipt || receipt.status !== '0x1') {
      throw new BadRequestException(`Ethereum JAP voting fee transaction ${input.signature} is not confirmed.`);
    }
    const transferTopic =
      '0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef';
    const log = (receipt.logs ?? []).find(
      (l) =>
        (l.address ?? '').toLowerCase() === ETHEREUM_JAP_CONTRACT.toLowerCase() &&
        (l.topics?.[0] ?? '').toLowerCase() === transferTopic,
    );
    if (!log || !log.topics || log.topics.length < 3 || !log.data) {
      throw new BadRequestException('No ERC-20 JAP Transfer event found in Ethereum voting fee receipt.');
    }
    const fromAddr = '0x' + log.topics[1].slice(-40).toLowerCase();
    const toAddr = '0x' + log.topics[2].slice(-40).toLowerCase();
    const amount = BigInt(log.data);
    if (
      fromAddr !== input.senderAddress.toLowerCase() ||
      toAddr !== input.treasuryAddress.toLowerCase()
    ) {
      throw new BadRequestException('On-chain voting fee transfer sender/treasury does not match.');
    }
    if (amount < input.expectedAmountRaw) {
      throw new BadRequestException('On-chain voting fee payment is below the required cause fee.');
    }
    return {
      signature: input.signature,
      slot: receipt.blockNumber ? parseInt(receipt.blockNumber, 16) : 0,
      blockTimeIso: new Date().toISOString(),
      verifiedAmountRaw: amount,
      verifiedDecimals: input.expectedDecimals,
    };
  }
}

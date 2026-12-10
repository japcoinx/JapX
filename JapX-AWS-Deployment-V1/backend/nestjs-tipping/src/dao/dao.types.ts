export type DaoVoteChoice = 'FOR' | 'AGAINST';

export interface DaoTreasuryConfigRecord {
  solanaTreasuryAddress: string;
  ethereumTreasuryAddress: string;
  solanaJapMint: string;
  ethereumJapContract: string;
}

export interface DaoCauseRecord {
  id: string;
  proposalCode: string;
  title: string;
  summary: string;
  category: string;
  proposerJapId: string;
  proposerDisplay: string;
  impactHighlights: string[];
  votingFeeJap: string;
  votesFor: number;
  votesAgainst: number;
  quorumVotes: number;
  totalFeeCollectedRaw: string;
  feeDecimals: number;
  status: 'ACTIVE' | 'PASSED' | 'CLOSED';
  deadlineLabel: string;
  closesAtEpochMs: number;
}

export interface DaoVoteReceiptRecord {
  id: string;
  causeId: string;
  causeTitle: string;
  proposalCode: string;
  voterUserId: string;
  voterJapId: string;
  voterWalletAddress: string;
  choice: DaoVoteChoice;
  assetId: 'sol_jap' | 'eth_jap';
  network: 'Solana' | 'Ethereum';
  feeAmountJap: string;
  feeAmountRaw: string;
  feeDecimals: number;
  transactionSignature: string;
  ballotMessage: string;
  ballotSignatureProof: string;
  idempotencyKey: string;
  blockSlot: number;
  createdAtEpochMs: number;
}

export interface CastDaoVoteDto {
  choice: string;
  japIdDomain: string;
  voterWalletAddress: string;
  assetId: string;
  network?: string;
  feeAmountRaw: string;
  feeDecimals: number;
  transactionSignature: string;
  ballotMessage: string;
  ballotSignatureProof: string;
  idempotencyKey?: string;
}

export function parseDecimalToRawUnits(decimalText: string, decimals: number): bigint {
  const clean = decimalText.trim();
  if (!/^\d+(\.\d+)?$/.test(clean)) {
    throw new Error(`Invalid JAP decimal amount: ${decimalText}`);
  }
  const [whole, frac = ''] = clean.split('.');
  if (frac.length > decimals) {
    throw new Error(`Decimal precision ${frac.length} exceeds token decimals ${decimals}.`);
  }
  const paddedFrac = frac.padEnd(decimals, '0');
  const combined = `${whole}${paddedFrac}`.replace(/^0+(?=\d)/, '');
  const result = BigInt(combined || '0');
  if (result <= 0n) {
    throw new Error('Voting fee must be greater than zero.');
  }
  return result;
}

import { ConflictException, Injectable, OnModuleDestroy } from '@nestjs/common';
import { Pool } from 'pg';
import { DaoCauseRecord, DaoVoteReceiptRecord } from './dao.types';

@Injectable()
export class DaoRepository implements OnModuleDestroy {
  private readonly pool: Pool | null;
  private readonly causes = new Map<string, DaoCauseRecord>();
  private readonly votes = new Map<string, DaoVoteReceiptRecord>();
  private readonly votesByIdempotency = new Map<string, DaoVoteReceiptRecord>();
  private readonly votesBySignature = new Map<string, DaoVoteReceiptRecord>();
  private readonly votesByCauseAndUser = new Map<string, DaoVoteReceiptRecord>();
  private readonly votesByCauseAndJapId = new Map<string, DaoVoteReceiptRecord>();

  constructor(databaseUrl: string = process.env.DATABASE_URL ?? '') {
    const cleanUrl = databaseUrl.trim();
    if (!cleanUrl && process.env.NODE_ENV === 'production') {
      throw new Error('DATABASE_URL is required in production for DAO Governance.');
    }
    this.pool = cleanUrl ? new Pool({ connectionString: cleanUrl, max: 10 }) : null;
    for (const seed of createSeedCauses()) {
      this.causes.set(seed.id, seed);
    }
  }

  async onModuleDestroy() {
    if (this.pool) {
      await this.pool.end();
    }
  }

  async listCauses(category?: string): Promise<DaoCauseRecord[]> {
    if (this.pool) {
      const client = await this.pool.connect();
      try {
        await this.ensurePostgresSeeded(client);
        const query = category && category !== 'All'
          ? 'SELECT * FROM dao_causes WHERE LOWER(category) = LOWER($1) ORDER BY closes_at ASC, proposal_code ASC'
          : 'SELECT * FROM dao_causes ORDER BY closes_at ASC, proposal_code ASC';
        const res = await client.query(
          query,
          category && category !== 'All' ? [category] : [],
        );
        return res.rows.map(rowToCause);
      } finally {
        client.release();
      }
    }

    const items = Array.from(this.causes.values());
    if (category && category !== 'All') {
      return items.filter((c) => c.category.toLowerCase() === category.trim().toLowerCase());
    }
    return items.sort((a, b) => a.closesAtEpochMs - b.closesAtEpochMs);
  }

  async getCauseById(causeId: string): Promise<DaoCauseRecord | null> {
    if (this.pool) {
      const res = await this.pool.query('SELECT * FROM dao_causes WHERE id = $1 LIMIT 1', [causeId]);
      if (res.rows.length === 0) return null;
      return rowToCause(res.rows[0]);
    }
    return this.causes.get(causeId) ?? null;
  }

  async findVoteByIdempotency(idempotencyKey: string): Promise<DaoVoteReceiptRecord | null> {
    if (this.pool) {
      const res = await this.pool.query(
        'SELECT * FROM dao_votes WHERE idempotency_key = $1 LIMIT 1',
        [idempotencyKey],
      );
      return res.rows[0] ? rowToVote(res.rows[0]) : null;
    }
    return this.votesByIdempotency.get(idempotencyKey) ?? null;
  }

  async findVoteBySignature(signature: string): Promise<DaoVoteReceiptRecord | null> {
    if (this.pool) {
      const res = await this.pool.query(
        'SELECT * FROM dao_votes WHERE transaction_signature = $1 LIMIT 1',
        [signature],
      );
      return res.rows[0] ? rowToVote(res.rows[0]) : null;
    }
    return this.votesBySignature.get(signature) ?? null;
  }

  async findExistingVoterReceipt(
    causeId: string,
    voterUserId: string,
    japIdDomain: string,
  ): Promise<DaoVoteReceiptRecord | null> {
    const cleanJap = japIdDomain.trim().toLowerCase();
    if (this.pool) {
      const res = await this.pool.query(
        'SELECT * FROM dao_votes WHERE cause_id = $1 AND (voter_user_id = $2 OR LOWER(jap_id_domain) = $3) LIMIT 1',
        [causeId, voterUserId, cleanJap],
      );
      return res.rows[0] ? rowToVote(res.rows[0]) : null;
    }
    return (
      this.votesByCauseAndUser.get(`${causeId}::${voterUserId}`) ??
      this.votesByCauseAndJapId.get(`${causeId}::${cleanJap}`) ??
      null
    );
  }

  async listVotesForUser(voterUserId: string): Promise<DaoVoteReceiptRecord[]> {
    if (this.pool) {
      const res = await this.pool.query(
        'SELECT * FROM dao_votes WHERE voter_user_id = $1 ORDER BY created_at DESC',
        [voterUserId],
      );
      return res.rows.map(rowToVote);
    }
    return Array.from(this.votes.values())
      .filter((v) => v.voterUserId === voterUserId)
      .sort((a, b) => b.createdAtEpochMs - a.createdAtEpochMs);
  }

  async saveVoteAndIncrementCause(receipt: DaoVoteReceiptRecord): Promise<DaoVoteReceiptRecord> {
    if (this.pool) {
      const client = await this.pool.connect();
      try {
        await client.query('BEGIN');
        await client.query(
          `INSERT INTO dao_votes (
            id, cause_id, cause_title, proposal_code, voter_user_id, jap_id_domain,
            voter_wallet_address, choice, asset_id, network, fee_amount_jap,
            fee_amount_raw, fee_decimals, transaction_signature, ballot_message,
            ballot_signature_proof, idempotency_key, block_slot, created_at
          ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18,$19)`,
          [
            receipt.id,
            receipt.causeId,
            receipt.causeTitle,
            receipt.proposalCode,
            receipt.voterUserId,
            receipt.voterJapId,
            receipt.voterWalletAddress,
            receipt.choice,
            receipt.assetId,
            receipt.network,
            receipt.feeAmountJap,
            receipt.feeAmountRaw,
            receipt.feeDecimals,
            receipt.transactionSignature,
            receipt.ballotMessage,
            receipt.ballotSignatureProof,
            receipt.idempotencyKey,
            receipt.blockSlot,
            new Date(receipt.createdAtEpochMs).toISOString(),
          ],
        );

        const col = receipt.choice === 'FOR' ? 'votes_for' : 'votes_against';
        await client.query(
          `UPDATE dao_causes
           SET ${col} = ${col} + 1,
               total_fee_collected_raw = total_fee_collected_raw + $2::NUMERIC,
               updated_at = NOW()
           WHERE id = $1`,
          [receipt.causeId, receipt.feeAmountRaw],
        );
        await client.query('COMMIT');
        return receipt;
      } catch (err) {
        await client.query('ROLLBACK');
        throw err;
      } finally {
        client.release();
      }
    }

    const userKey = `${receipt.causeId}::${receipt.voterUserId}`;
    const japKey = `${receipt.causeId}::${receipt.voterJapId}`;
    if (this.votesByCauseAndUser.has(userKey) || this.votesByCauseAndJapId.has(japKey)) {
      throw new ConflictException(`JAP ID ${receipt.voterJapId} has already voted on ${receipt.proposalCode}.`);
    }

    const cause = this.causes.get(receipt.causeId);
    if (!cause) {
      throw new Error(`Cause ${receipt.causeId} not found.`);
    }

    this.votes.set(receipt.id, receipt);
    this.votesByIdempotency.set(receipt.idempotencyKey, receipt);
    this.votesBySignature.set(receipt.transactionSignature, receipt);
    this.votesByCauseAndUser.set(userKey, receipt);
    this.votesByCauseAndJapId.set(japKey, receipt);

    const nextCollected = (
      BigInt(cause.totalFeeCollectedRaw || '0') + BigInt(receipt.feeAmountRaw)
    ).toString();

    this.causes.set(cause.id, {
      ...cause,
      votesFor: receipt.choice === 'FOR' ? cause.votesFor + 1 : cause.votesFor,
      votesAgainst: receipt.choice === 'AGAINST' ? cause.votesAgainst + 1 : cause.votesAgainst,
      totalFeeCollectedRaw: nextCollected,
    });

    return receipt;
  }

  private async ensurePostgresSeeded(client: { query: (sql: string, params?: unknown[]) => Promise<{ rows: Array<Record<string, unknown>> }> }) {
    const existing = await client.query('SELECT COUNT(*)::int AS cnt FROM dao_causes');
    const count = Number(existing.rows[0]?.cnt ?? 0);
    if (count > 0) return;

    for (const c of createSeedCauses()) {
      await client.query(
        `INSERT INTO dao_causes (
          id, proposal_code, title, summary, category, proposer_jap_id, proposer_display,
          impact_highlights_json, voting_fee_jap, votes_for, votes_against, quorum_votes,
          total_fee_collected_raw, fee_decimals, status, deadline_label, closes_at
        ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8::jsonb,$9,$10,$11,$12,$13,$14,$15,$16,$17)
        ON CONFLICT (id) DO NOTHING`,
        [
          c.id,
          c.proposalCode,
          c.title,
          c.summary,
          c.category,
          c.proposerJapId,
          c.proposerDisplay,
          JSON.stringify(c.impactHighlights),
          c.votingFeeJap,
          c.votesFor,
          c.votesAgainst,
          c.quorumVotes,
          c.totalFeeCollectedRaw,
          c.feeDecimals,
          c.status,
          c.deadlineLabel,
          new Date(c.closesAtEpochMs).toISOString(),
        ],
      );
    }
  }
}

function rowToCause(row: Record<string, unknown>): DaoCauseRecord {
  const highlights = Array.isArray(row.impact_highlights_json)
    ? (row.impact_highlights_json as string[])
    : [];
  return {
    id: String(row.id),
    proposalCode: String(row.proposal_code),
    title: String(row.title),
    summary: String(row.summary),
    category: String(row.category),
    proposerJapId: String(row.proposer_jap_id),
    proposerDisplay: String(row.proposer_display),
    impactHighlights: highlights,
    votingFeeJap: String(row.voting_fee_jap),
    votesFor: Number(row.votes_for ?? 0),
    votesAgainst: Number(row.votes_against ?? 0),
    quorumVotes: Number(row.quorum_votes ?? 100),
    totalFeeCollectedRaw: String(row.total_fee_collected_raw ?? '0'),
    feeDecimals: Number(row.fee_decimals ?? 9),
    status: String(row.status ?? 'ACTIVE') as DaoCauseRecord['status'],
    deadlineLabel: String(row.deadline_label ?? ''),
    closesAtEpochMs: new Date(String(row.closes_at ?? Date.now())).getTime(),
  };
}

function rowToVote(row: Record<string, unknown>): DaoVoteReceiptRecord {
  return {
    id: String(row.id),
    causeId: String(row.cause_id),
    causeTitle: String(row.cause_title),
    proposalCode: String(row.proposal_code),
    voterUserId: String(row.voter_user_id),
    voterJapId: String(row.jap_id_domain),
    voterWalletAddress: String(row.voter_wallet_address),
    choice: String(row.choice) as 'FOR' | 'AGAINST',
    assetId: String(row.asset_id) as 'sol_jap' | 'eth_jap',
    network: String(row.network) as 'Solana' | 'Ethereum',
    feeAmountJap: String(row.fee_amount_jap),
    feeAmountRaw: String(row.fee_amount_raw),
    feeDecimals: Number(row.fee_decimals ?? 9),
    transactionSignature: String(row.transaction_signature),
    ballotMessage: String(row.ballot_message),
    ballotSignatureProof: String(row.ballot_signature_proof),
    idempotencyKey: String(row.idempotency_key),
    blockSlot: Number(row.block_slot ?? 0),
    createdAtEpochMs: new Date(String(row.created_at ?? Date.now())).getTime(),
  };
}

function createSeedCauses(): DaoCauseRecord[] {
  const now = Date.now();
  const day = 86_400_000;
  return [
    {
      id: 'cause-jip-101-creator-pool',
      proposalCode: 'JIP-101',
      title: 'Boost Creator Live Tipping & Video Reward Pool',
      summary:
        'Route an extra 5% of verified ecosystem marketplace fees to active creators publishing upright short-form video and hosting moderated livestreams.',
      category: 'Creator Economy',
      proposerJapId: 'creators.jap',
      proposerDisplay: 'JapX Creator Guild',
      impactHighlights: [
        '+5% fee share allocated to verified live & video creators',
        'Weekly automatic settlement to linked Turnkey wallets',
        'Requires verified JAP ID anti-bot threshold for recipients',
      ],
      votingFeeJap: '1',
      votesFor: 184,
      votesAgainst: 22,
      quorumVotes: 250,
      totalFeeCollectedRaw: '0',
      feeDecimals: 9,
      status: 'ACTIVE',
      deadlineLabel: 'Ends in 6 days',
      closesAtEpochMs: now + 6 * day,
    },
    {
      id: 'cause-jip-102-east-africa-fund',
      proposalCode: 'JIP-102',
      title: 'East Africa & MENA Emerging Creator Grant Fund',
      summary:
        'Establish a transparent multi-milestone treasury grant pool onboarding mobile-first filmmakers, musicians, and Web3 educators across Nairobi, Lagos, and Dubai.',
      category: 'Community Impact',
      proposerJapId: 'nairobi.kenya',
      proposerDisplay: 'Nairobi Digital Collective',
      impactHighlights: [
        'Quarterly micro-grants disbursed on Solana JAP',
        'Open public ledger audits via JapX DAO receipts',
        'Supports 150 verified onboarding cohorts',
      ],
      votingFeeJap: '0.5',
      votesFor: 142,
      votesAgainst: 19,
      quorumVotes: 200,
      totalFeeCollectedRaw: '0',
      feeDecimals: 9,
      status: 'ACTIVE',
      deadlineLabel: 'Ends in 9 days',
      closesAtEpochMs: now + 9 * day,
    },
    {
      id: 'cause-jip-103-marketplace-fee-tier',
      proposalCode: 'JIP-103',
      title: 'Lower Verified Seller Marketplace Fee to 1.5%',
      summary:
        'Reduce platform commission on Marketplace V2 commercial music, video, and NFT rights sales from 2.5% to 1.5% for sellers holding a verified JAP ID.',
      category: 'Protocol Fees',
      proposerJapId: 'studios.dubai',
      proposerDisplay: 'Marketplace V2 Working Group',
      impactHighlights: [
        '2.5% -> 1.5% fee discount for JAP ID verified creators',
        'Preserves creator royalty splits on every resale',
        'Applies uniformly to Solana & Ethereum JAP checkouts',
      ],
      votingFeeJap: '1',
      votesFor: 211,
      votesAgainst: 31,
      quorumVotes: 300,
      totalFeeCollectedRaw: '0',
      feeDecimals: 9,
      status: 'ACTIVE',
      deadlineLabel: 'Ends in 11 days',
      closesAtEpochMs: now + 11 * day,
    },
    {
      id: 'cause-jip-104-royalty-audit',
      proposalCode: 'JIP-104',
      title: 'Independent Smart Contract & Escrow Security Audit',
      summary:
        'Fund an external security audit covering Marketplace V2 escrow release proofs, on-chain JAP settlement verification, and anti-replay ballot verification.',
      category: 'Security',
      proposerJapId: 'security.jap',
      proposerDisplay: 'JapX Security Council',
      impactHighlights: [
        'Covers Solana SPL & Ethereum ERC-20 settlement paths',
        'Public vulnerability disclosure bounty pool',
        'Audit report published directly in-app',
      ],
      votingFeeJap: '2',
      votesFor: 165,
      votesAgainst: 8,
      quorumVotes: 200,
      totalFeeCollectedRaw: '0',
      feeDecimals: 9,
      status: 'ACTIVE',
      deadlineLabel: 'Ends in 14 days',
      closesAtEpochMs: now + 14 * day,
    },
    {
      id: 'cause-jip-105-hls-cdn',
      proposalCode: 'JIP-105',
      title: 'Low-Latency Adaptive HLS & Vertical Stream Relay',
      summary:
        'Upgrade global edge transcoding and CDN nodes so portrait creator livestreams and 4K feeds load instantaneously across mobile networks.',
      category: 'Infrastructure',
      proposerJapId: 'infra.singapore',
      proposerDisplay: 'Edge Streaming Taskforce',
      impactHighlights: [
        'Adaptive bitrate streaming for low-bandwidth regions',
        'Portrait aspect-ratio preservation from capture to replay',
        'Zero extra cost to creator uploads',
      ],
      votingFeeJap: '0.5',
      votesFor: 119,
      votesAgainst: 27,
      quorumVotes: 220,
      totalFeeCollectedRaw: '0',
      feeDecimals: 9,
      status: 'ACTIVE',
      deadlineLabel: 'Ends in 16 days',
      closesAtEpochMs: now + 16 * day,
    },
    {
      id: 'cause-jip-106-copyright-shield',
      proposalCode: 'JIP-106',
      title: 'Creator Copyright Arbitration & Appeal Board',
      summary:
        'Establish an elected 5-seat panel of verified JAP ID music and visual artists to fast-track marketplace rights disputes and model release appeals.',
      category: 'Creator Rights',
      proposerJapId: 'rights.jap',
      proposerDisplay: 'Open Rights Coalition',
      impactHighlights: [
        '48-hour SLA on escrow dispute reviews',
        'Protects model releases & split-sheet collaborators',
        'Quarterly juror rotation voted by DAO members',
      ],
      votingFeeJap: '1',
      votesFor: 94,
      votesAgainst: 14,
      quorumVotes: 180,
      totalFeeCollectedRaw: '0',
      feeDecimals: 9,
      status: 'ACTIVE',
      deadlineLabel: 'Ends in 20 days',
      closesAtEpochMs: now + 20 * day,
    },
  ];
}

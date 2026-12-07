import { ConflictException, Injectable, OnModuleDestroy } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Pool } from 'pg';

export type TipContentType = 'LIVESTREAM' | 'POST';
export type TipTransactionStatus = 'PENDING' | 'CONFIRMED' | 'FAILED';

export interface TipTransactionRecord {
  id: string;
  senderUserId: string;
  creatorUserId: string;
  contentType: TipContentType;
  contentId: string;
  assetSymbol: string;
  network: string;
  mintOrContractAddress: string | null;
  amountRaw: string;
  decimals: number;
  transactionSignature: string;
  idempotencyKey: string;
  status: TipTransactionStatus;
  createdAt: string;
  confirmedAt: string | null;
}

export interface CreateConfirmedTipInput {
  senderUserId: string;
  creatorUserId: string;
  contentType: TipContentType;
  contentId: string;
  assetSymbol: string;
  network: string;
  mintOrContractAddress: string | null;
  amountRaw: string;
  decimals: number;
  transactionSignature: string;
  idempotencyKey: string;
  confirmedAt: string;
}

export interface CreatorWalletRecord {
  creatorUserId: string;
  solanaAddress?: string;
  ethereumAddress?: string;
  polygonAddress?: string;
  bitcoinAddress?: string;
}

@Injectable()
export class TipTransactionRepository implements OnModuleDestroy {
  private readonly pool: Pool | null;
  private readonly memoryRows = new Map<string, TipTransactionRecord>();
  private readonly signatureIndex = new Map<string, string>();
  private readonly idempotencyIndex = new Map<string, string>();
  private readonly creatorWallets = new Map<string, CreatorWalletRecord>();

  constructor(databaseUrl?: string) {
    const conn = databaseUrl ?? process.env.DATABASE_URL;
    this.pool = conn && conn.trim().length > 0 ? new Pool({ connectionString: conn }) : null;
  }

  async onModuleDestroy(): Promise<void> {
    if (this.pool) {
      await this.pool.end();
    }
  }

  registerCreatorWallets(record: CreatorWalletRecord): void {
    this.creatorWallets.set(record.creatorUserId, record);
  }

  async getCreatorWallets(creatorUserId: string): Promise<CreatorWalletRecord | null> {
    if (!this.pool) {
      return this.creatorWallets.get(creatorUserId) ?? null;
    }
    const res = await this.pool.query(
      `SELECT user_id, solana_address, ethereum_address, polygon_address, bitcoin_address
       FROM creator_wallets WHERE user_id = $1 LIMIT 1`,
      [creatorUserId],
    );
    if (res.rows.length === 0) {
      return this.creatorWallets.get(creatorUserId) ?? null;
    }
    const row = res.rows[0] as Record<string, string | null>;
    return {
      creatorUserId: String(row.user_id),
      solanaAddress: row.solana_address ?? undefined,
      ethereumAddress: row.ethereum_address ?? undefined,
      polygonAddress: row.polygon_address ?? undefined,
      bitcoinAddress: row.bitcoin_address ?? undefined,
    };
  }

  async recordConfirmedTipIdempotent(
    input: CreateConfirmedTipInput,
  ): Promise<{ record: TipTransactionRecord; created: boolean }> {
    if (!this.pool) {
      return this.recordInMemory(input);
    }

    const client = await this.pool.connect();
    try {
      await client.query('BEGIN');

      const existingIdem = await client.query(
        `SELECT * FROM tip_transactions WHERE idempotency_key = $1 LIMIT 1`,
        [input.idempotencyKey],
      );
      if (existingIdem.rows.length > 0) {
        await client.query('COMMIT');
        return { record: mapDbRow(existingIdem.rows[0]), created: false };
      }

      const existingSig = await client.query(
        `SELECT * FROM tip_transactions WHERE transaction_signature = $1 LIMIT 1`,
        [input.transactionSignature],
      );
      if (existingSig.rows.length > 0) {
        await client.query('ROLLBACK');
        throw new ConflictException(
          `Transaction signature ${input.transactionSignature} was already recorded.`,
        );
      }

      const id = `tip_${crypto.randomUUID()}`;
      const inserted = await client.query(
        `INSERT INTO tip_transactions (
           id, sender_user_id, creator_user_id, content_type, content_id,
           asset_symbol, network, mint_or_contract_address, amount_raw, decimals,
           transaction_signature, idempotency_key, status, created_at, confirmed_at
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,'CONFIRMED',NOW(),$13)
         RETURNING *`,
        [
          id,
          input.senderUserId,
          input.creatorUserId,
          input.contentType,
          input.contentId,
          input.assetSymbol,
          input.network,
          input.mintOrContractAddress,
          input.amountRaw,
          input.decimals,
          input.transactionSignature,
          input.idempotencyKey,
          input.confirmedAt,
        ],
      );

      await client.query('COMMIT');
      return { record: mapDbRow(inserted.rows[0]), created: true };
    } catch (err) {
      await client.query('ROLLBACK').catch(() => undefined);
      throw err;
    } finally {
      client.release();
    }
  }

  async listByContent(
    contentType: TipContentType,
    contentId: string,
  ): Promise<TipTransactionRecord[]> {
    if (!this.pool) {
      return [...this.memoryRows.values()]
        .filter((r) => r.contentType === contentType && r.contentId === contentId)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    }
    const res = await this.pool.query(
      `SELECT * FROM tip_transactions
       WHERE content_type = $1 AND content_id = $2
       ORDER BY created_at DESC LIMIT 200`,
      [contentType, contentId],
    );
    return res.rows.map(mapDbRow);
  }

  async listReceivedByCreator(creatorUserId: string): Promise<TipTransactionRecord[]> {
    if (!this.pool) {
      return [...this.memoryRows.values()]
        .filter((r) => r.creatorUserId === creatorUserId)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    }
    const res = await this.pool.query(
      `SELECT * FROM tip_transactions
       WHERE creator_user_id = $1
       ORDER BY created_at DESC LIMIT 200`,
      [creatorUserId],
    );
    return res.rows.map(mapDbRow);
  }

  private recordInMemory(
    input: CreateConfirmedTipInput,
  ): { record: TipTransactionRecord; created: boolean } {
    const existingIdemId = this.idempotencyIndex.get(input.idempotencyKey);
    if (existingIdemId) {
      const existing = this.memoryRows.get(existingIdemId)!;
      if (
        existing.transactionSignature !== input.transactionSignature ||
        existing.amountRaw !== input.amountRaw ||
        existing.contentId !== input.contentId
      ) {
        throw new ConflictException('Idempotency key reused with conflicting tip payload.');
      }
      return { record: existing, created: false };
    }

    const existingSigId = this.signatureIndex.get(input.transactionSignature);
    if (existingSigId) {
      throw new ConflictException(
        `Duplicate transactionSignature rejected: ${input.transactionSignature}.`,
      );
    }

    const record: TipTransactionRecord = {
      id: `tip_${crypto.randomUUID()}`,
      senderUserId: input.senderUserId,
      creatorUserId: input.creatorUserId,
      contentType: input.contentType,
      contentId: input.contentId,
      assetSymbol: input.assetSymbol,
      network: input.network,
      mintOrContractAddress: input.mintOrContractAddress,
      amountRaw: input.amountRaw,
      decimals: input.decimals,
      transactionSignature: input.transactionSignature,
      idempotencyKey: input.idempotencyKey,
      status: 'CONFIRMED',
      createdAt: new Date().toISOString(),
      confirmedAt: input.confirmedAt,
    };

    this.memoryRows.set(record.id, record);
    this.signatureIndex.set(record.transactionSignature, record.id);
    this.idempotencyIndex.set(record.idempotencyKey, record.id);
    return { record, created: true };
  }
}

function mapDbRow(row: Record<string, unknown>): TipTransactionRecord {
  return {
    id: String(row.id),
    senderUserId: String(row.sender_user_id),
    creatorUserId: String(row.creator_user_id),
    contentType: String(row.content_type) as TipContentType,
    contentId: String(row.content_id),
    assetSymbol: String(row.asset_symbol),
    network: String(row.network),
    mintOrContractAddress: row.mint_or_contract_address ? String(row.mint_or_contract_address) : null,
    amountRaw: String(row.amount_raw),
    decimals: Number(row.decimals),
    transactionSignature: String(row.transaction_signature),
    idempotencyKey: String(row.idempotency_key),
    status: String(row.status) as TipTransactionStatus,
    createdAt: new Date(String(row.created_at)).toISOString(),
    confirmedAt: row.confirmed_at ? new Date(String(row.confirmed_at)).toISOString() : null,
  };
}

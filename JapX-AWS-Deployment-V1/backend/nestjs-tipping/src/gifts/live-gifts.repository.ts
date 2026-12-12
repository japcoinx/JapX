import {
  BadRequestException,
  ConflictException,
  ForbiddenException,
  Injectable,
  NotFoundException,
  OnModuleDestroy,
} from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Pool } from 'pg';
import { isValidSolanaAddress } from '../solana/solana-jap.service';
import {
  DatabaseSchemaHealthReport,
  LedgerConsistencyReport,
  runDatabaseSchemaHealthCheck,
  runLedgerConsistencyCheck,
} from './live-gifts.diagnostics';
import {
  CREATOR_MILESTONE_DEFS,
  assembleBattleRoomRecord,
  buildMilestonesForTotal,
  isPgUniqueViolation,
  mapBattleParticipantRow,
  mapBattleRow,
  mapCatalogRow,
  mapCreatorBalanceRow,
  mapElephantRow,
  mapGoalRow,
  mapOutboxRow,
  mapReplayHighlightRow,
  mapSettingsRow,
  mapSupporterTotalRow,
  mapTransactionRow,
  withPgTransaction,
} from './live-gifts.mappers';
import { EphemeralMemoryGiftStore } from './live-gifts.memory-fallback';
import {
  BattleConnectionState,
  CreatorBattleInvitationRecord,
  CreatorBattleMode,
  CreatorBattleParticipantRecord,
  CreatorBattleRoomRecord,
  CreatorBattleTeam,
  CreatorGiftBalanceRecord,
  ElephantClubBadgeRecord,
  GiftMilestoneRecord,
  LinkedWalletRecord,
  LiveCreatorBattleRecord,
  LiveGiftCatalogEntry,
  LiveGiftGoalRecord,
  LiveGiftOutboxRecord,
  LiveGiftReplayHighlightRecord,
  LiveGiftSettings,
  LiveGiftTransactionRecord,
  PgPoolClientLike,
  PgPoolLike,
  SupporterGiftTotalRecord,
  SupporterLeaderboardEntry,
  VerifiedRealtimeGiftEvent,
  resolveSupporterRank,
} from './live-gifts.types';

export interface CreatePendingGiftInput {
  liveId: string;
  senderUserId: string;
  senderDisplayName: string;
  creatorUserId: string;
  creatorDisplayName: string;
  senderSolanaAddress: string;
  recipientSolanaAddress: string;
  giftId: string;
  giftName: string;
  quantity: number;
  unitPriceJap: number;
  totalPriceJap: number;
  totalJapRaw: string;
  decimals: number;
  platformFeeBps: number;
  platformFeeRaw: string;
  creatorNetRaw: string;
  mintOrContractAddress: string;
  idempotencyKey: string;
  battleId: string | null;
  replayHighlight: boolean;
}

@Injectable()
export class LiveGiftsRepository implements OnModuleDestroy {
  private readonly pool: PgPoolLike | null;
  private readonly fallback = new EphemeralMemoryGiftStore();

  constructor(databaseUrl?: string, poolOverride?: PgPoolLike | null) {
    const conn = databaseUrl !== undefined ? databaseUrl : process.env.DATABASE_URL;
    const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();

    if (poolOverride) {
      this.pool = poolOverride;
    } else if (conn && conn.trim().length > 0) {
      this.pool = new Pool({ connectionString: conn.trim(), max: 20 }) as unknown as PgPoolLike;
    } else {
      if (nodeEnv === 'production') {
        throw new Error('DATABASE_URL is required in production for JapX Live Gifts.');
      }
      this.pool = null;
    }
  }

  async onModuleDestroy(): Promise<void> {
    if (this.pool) {
      await this.pool.end();
    }
  }

  hasDatabasePool(): boolean {
    return this.pool !== null;
  }

  private assertNonProductionFallback(operation: string): void {
    const nodeEnv = (process.env.NODE_ENV ?? 'development').trim().toLowerCase();
    if (nodeEnv === 'production') {
      throw new Error(
        `In-memory fallback is prohibited in production for ${operation}; PostgreSQL pool is required.`,
      );
    }
  }

  async registerCreatorWallet(
    creatorUserId: string,
    solanaAddress: string,
  ): Promise<{ creatorUserId: string; solanaAddress: string; created: boolean }> {
    const userId = creatorUserId?.trim();
    const addr = solanaAddress?.trim();
    if (!userId) {
      throw new BadRequestException('creatorUserId is required.');
    }
    if (!addr || !isValidSolanaAddress(addr)) {
      throw new BadRequestException('Valid creator Solana wallet address is required.');
    }

    if (this.pool) {
      return withPgTransaction(this.pool, async (client) => {
        const ownerCheck = await client.query(
          `SELECT user_id FROM creator_wallets WHERE solana_address = $1 AND user_id <> $2 LIMIT 1`,
          [addr, userId],
        );
        if (ownerCheck.rows.length > 0) {
          throw new ConflictException(
            `Solana wallet ${addr} is already registered to a different creator.`,
          );
        }

        const ulwTbl = await client.query(`SELECT to_regclass('user_linked_wallets') AS tbl`);
        if (ulwTbl.rows[0]?.tbl) {
          const linkedOwnerRes = await client.query(
            `SELECT user_id FROM user_linked_wallets WHERE solana_address = $1 AND user_id <> $2 LIMIT 1`,
            [addr, userId],
          );
          if (linkedOwnerRes.rows.length > 0) {
            throw new ConflictException(
              `Solana wallet ${addr} is already linked to a different account.`,
            );
          }
        }

        const existingRes = await client.query(
          `SELECT user_id, solana_address FROM creator_wallets WHERE user_id = $1 FOR UPDATE`,
          [userId],
        );
        let created = false;
        if (existingRes.rows.length > 0) {
          const existingAddr = existingRes.rows[0].solana_address
            ? String(existingRes.rows[0].solana_address)
            : null;
          if (existingAddr === addr) {
            await this.ensureLinkedWalletInClient(client, userId, addr, 'CREATOR');
            return { creatorUserId: userId, solanaAddress: addr, created: false };
          }
          if (existingAddr && existingAddr !== addr) {
            throw new ConflictException(
              `Creator ${userId} already has a registered Solana wallet (${existingAddr}).`,
            );
          }
          await client.query(
            `UPDATE creator_wallets
             SET solana_address = $2,
                 updated_at = NOW()
             WHERE user_id = $1`,
            [userId, addr],
          );
        } else {
          await client.query(
            `INSERT INTO creator_wallets (user_id, solana_address, created_at, updated_at)
             VALUES ($1, $2, NOW(), NOW())`,
            [userId, addr],
          );
          created = true;
        }
        await this.ensureLinkedWalletInClient(client, userId, addr, 'CREATOR');
        return { creatorUserId: userId, solanaAddress: addr, created };
      });
    }

    this.assertNonProductionFallback('registerCreatorWallet');
    for (const [otherUserId, wallet] of this.fallback.creatorWallets.entries()) {
      if (otherUserId !== userId && wallet.solanaAddress === addr) {
        throw new ConflictException(
          `Solana wallet ${addr} is already registered to a different creator.`,
        );
      }
    }
    for (const [otherUserId, linkedList] of this.fallback.linkedWallets.entries()) {
      if (otherUserId !== userId && linkedList.some((w) => w.solanaAddress === addr)) {
        throw new ConflictException(
          `Solana wallet ${addr} is already linked to a different account.`,
        );
      }
    }
    const existing = this.fallback.creatorWallets.get(userId);
    if (existing?.solanaAddress) {
      if (existing.solanaAddress === addr) {
        this.recordFallbackLinkedWallet(userId, addr, 'CREATOR');
        return { creatorUserId: userId, solanaAddress: addr, created: false };
      }
      throw new ConflictException(
        `Creator ${userId} already has a registered Solana wallet (${existing.solanaAddress}).`,
      );
    }
    this.fallback.creatorWallets.set(userId, { solanaAddress: addr });
    this.recordFallbackLinkedWallet(userId, addr, 'CREATOR');
    return { creatorUserId: userId, solanaAddress: addr, created: !existing };
  }

  private async safeQueryOnPool(
    sql: string,
    params: unknown[],
  ): Promise<{ rows: Record<string, unknown>[] }> {
    if (!this.pool) return { rows: [] };
    try {
      const res = await this.pool.query(sql, params);
      return { rows: res.rows ?? [] };
    } catch (err) {
      const code = (err as { code?: string })?.code;
      if (code === '42P01' || code === '42703') {
        return { rows: [] };
      }
      throw err;
    }
  }

  private async ensureLinkedWalletInClient(
    client: PgPoolClientLike,
    userId: string,
    addr: string,
    role: LinkedWalletRecord['walletRole'],
  ): Promise<void> {
    const tblRes = await client.query(`SELECT to_regclass('user_linked_wallets') AS tbl`);
    if (!tblRes.rows[0]?.tbl) return;
    await client.query(
      `INSERT INTO user_linked_wallets (id, user_id, solana_address, wallet_role, created_at, updated_at)
       VALUES ($1, $2, $3, $4, NOW(), NOW())
       ON CONFLICT (user_id, solana_address) DO UPDATE
       SET updated_at = NOW()`,
      [`ulw_${crypto.createHash('md5').update(`${userId}:${addr}`).digest('hex')}`, userId, addr, role],
    );
  }

  private recordFallbackLinkedWallet(
    userId: string,
    solanaAddress: string,
    walletRole: LinkedWalletRecord['walletRole'],
  ): { record: LinkedWalletRecord; created: boolean } {
    const now = new Date().toISOString();
    const list = this.fallback.linkedWallets.get(userId) ?? [];
    const existing = list.find((w) => w.solanaAddress === solanaAddress);
    if (existing) {
      return { record: existing, created: false };
    }
    const created: LinkedWalletRecord = {
      id: `ulw_${crypto.randomUUID()}`,
      userId,
      solanaAddress,
      walletRole,
      createdAt: now,
      updatedAt: now,
    };
    this.fallback.linkedWallets.set(userId, [...list, created]);
    return { record: created, created: true };
  }

  async linkUserWallet(
    userId: string,
    solanaAddress: string,
    walletRole: LinkedWalletRecord['walletRole'] = 'LINKED',
  ): Promise<{ record: LinkedWalletRecord; created: boolean }> {
    const cleanUserId = userId?.trim();
    const cleanAddr = solanaAddress?.trim();
    if (!cleanUserId) {
      throw new BadRequestException('Authenticated userId is required.');
    }
    if (!cleanAddr || !isValidSolanaAddress(cleanAddr)) {
      throw new BadRequestException('Valid Solana wallet address is required.');
    }

    if (this.pool) {
      return withPgTransaction(this.pool, async (client) => {
        const cwOwner = await client.query(
          `SELECT user_id FROM creator_wallets WHERE solana_address = $1 AND user_id <> $2 LIMIT 1`,
          [cleanAddr, cleanUserId],
        );
        if (cwOwner.rows.length > 0) {
          throw new ConflictException(
            `Solana wallet ${cleanAddr} is registered to a different creator.`,
          );
        }
        const lwOwner = await client.query(
          `SELECT user_id FROM user_linked_wallets WHERE solana_address = $1 AND user_id <> $2 LIMIT 1`,
          [cleanAddr, cleanUserId],
        );
        if (lwOwner.rows.length > 0) {
          throw new ConflictException(
            `Solana wallet ${cleanAddr} is already linked to a different user.`,
          );
        }
        const existingRes = await client.query(
          `SELECT * FROM user_linked_wallets WHERE user_id = $1 AND solana_address = $2 LIMIT 1`,
          [cleanUserId, cleanAddr],
        );
        if (existingRes.rows.length > 0) {
          const r = existingRes.rows[0];
          return {
            record: {
              id: String(r.id),
              userId: String(r.user_id),
              solanaAddress: String(r.solana_address),
              walletRole: String(r.wallet_role ?? 'LINKED') as LinkedWalletRecord['walletRole'],
              createdAt: new Date(String(r.created_at)).toISOString(),
              updatedAt: new Date(String(r.updated_at)).toISOString(),
            },
            created: false,
          };
        }
        const id = `ulw_${crypto.randomUUID()}`;
        const ins = await client.query(
          `INSERT INTO user_linked_wallets (id, user_id, solana_address, wallet_role, created_at, updated_at)
           VALUES ($1, $2, $3, $4, NOW(), NOW())
           RETURNING *`,
          [id, cleanUserId, cleanAddr, walletRole],
        );
        const r = ins.rows[0];
        return {
          record: {
            id: String(r.id),
            userId: String(r.user_id),
            solanaAddress: String(r.solana_address),
            walletRole: String(r.wallet_role ?? 'LINKED') as LinkedWalletRecord['walletRole'],
            createdAt: new Date(String(r.created_at)).toISOString(),
            updatedAt: new Date(String(r.updated_at)).toISOString(),
          },
          created: true,
        };
      });
    }

    this.assertNonProductionFallback('linkUserWallet');
    for (const [otherUserId, wallet] of this.fallback.creatorWallets.entries()) {
      if (otherUserId !== cleanUserId && wallet.solanaAddress === cleanAddr) {
        throw new ConflictException(
          `Solana wallet ${cleanAddr} is registered to a different creator.`,
        );
      }
    }
    for (const [otherUserId, list] of this.fallback.linkedWallets.entries()) {
      if (otherUserId !== cleanUserId && list.some((w) => w.solanaAddress === cleanAddr)) {
        throw new ConflictException(
          `Solana wallet ${cleanAddr} is already linked to a different user.`,
        );
      }
    }
    return this.recordFallbackLinkedWallet(cleanUserId, cleanAddr, walletRole);
  }

  async getUserSolanaWallets(userId: string): Promise<string[]> {
    const cleanId = userId?.trim();
    if (!cleanId) return [];
    const addresses = new Set<string>();

    if (this.pool) {
      const primaryRes = await this.safeQueryOnPool(
        `SELECT solana_address FROM creator_wallets WHERE user_id = $1 AND solana_address IS NOT NULL`,
        [cleanId],
      );
      for (const row of primaryRes.rows) {
        if (row.solana_address) addresses.add(String(row.solana_address).trim());
      }
      const linkedRes = await this.safeQueryOnPool(
        `SELECT solana_address FROM user_linked_wallets WHERE user_id = $1 AND solana_address IS NOT NULL`,
        [cleanId],
      );
      for (const row of linkedRes.rows) {
        if (row.solana_address) addresses.add(String(row.solana_address).trim());
      }
      return [...addresses].filter(Boolean);
    }

    const cw = this.fallback.creatorWallets.get(cleanId)?.solanaAddress;
    if (cw) addresses.add(cw.trim());
    for (const item of this.fallback.linkedWallets.get(cleanId) ?? []) {
      if (item.solanaAddress) addresses.add(item.solanaAddress.trim());
    }
    return [...addresses].filter(Boolean);
  }

  async getUserLinkedWalletRecords(userId: string): Promise<LinkedWalletRecord[]> {
    const cleanId = userId?.trim();
    if (!cleanId) return [];
    if (this.pool) {
      const res = await this.safeQueryOnPool(
        `SELECT id, user_id, solana_address, wallet_role, created_at, updated_at
         FROM user_linked_wallets WHERE user_id = $1`,
        [cleanId],
      );
      if (res.rows.length > 0) {
        return res.rows.map((r) => ({
          id: String(r.id),
          userId: String(r.user_id),
          solanaAddress: String(r.solana_address),
          walletRole: String(r.wallet_role ?? 'LINKED') as LinkedWalletRecord['walletRole'],
          verified: true,
          createdAt: new Date(String(r.created_at)).toISOString(),
          updatedAt: new Date(String(r.updated_at)).toISOString(),
        }));
      }
      const addrs = await this.getUserSolanaWallets(cleanId);
      return addrs.map((addr, idx) => ({
        id: `ulw_gen_${idx}_${cleanId}`,
        userId: cleanId,
        solanaAddress: addr,
        walletRole: 'LINKED',
        verified: true,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      }));
    }
    return this.fallback.linkedWallets.get(cleanId) ?? [];
  }

  async getWalletOwnerUserIds(solanaAddress: string): Promise<string[]> {
    const cleanAddr = solanaAddress?.trim();
    if (!cleanAddr) return [];
    const owners = new Set<string>();

    if (this.pool) {
      const cwRes = await this.safeQueryOnPool(
        `SELECT user_id FROM creator_wallets WHERE solana_address = $1`,
        [cleanAddr],
      );
      for (const row of cwRes.rows) {
        if (row.user_id) owners.add(String(row.user_id).trim());
      }
      const lwRes = await this.safeQueryOnPool(
        `SELECT user_id FROM user_linked_wallets WHERE solana_address = $1`,
        [cleanAddr],
      );
      for (const row of lwRes.rows) {
        if (row.user_id) owners.add(String(row.user_id).trim());
      }
      return [...owners].filter(Boolean);
    }

    for (const [uid, wallet] of this.fallback.creatorWallets.entries()) {
      if (wallet.solanaAddress === cleanAddr) owners.add(uid);
    }
    for (const [uid, list] of this.fallback.linkedWallets.entries()) {
      if (list.some((w) => w.solanaAddress === cleanAddr)) owners.add(uid);
    }
    return [...owners].filter(Boolean);
  }

  async resolveUserIdentityAliases(userId: string): Promise<string[]> {
    const cleanId = userId?.trim();
    if (!cleanId) return [];
    const aliases = new Set<string>([cleanId.toLowerCase()]);
    if (cleanId.startsWith('@')) {
      aliases.add(cleanId.slice(1).toLowerCase());
    }

    if (this.pool) {
      const userRes = await this.safeQueryOnPool(
        `SELECT id::text AS id, email, handle FROM users WHERE id::text = $1 OR email = $1 OR handle = $1 LIMIT 5`,
        [cleanId],
      );
      for (const row of userRes.rows) {
        if (row.id) aliases.add(String(row.id).trim().toLowerCase());
        if (row.email) aliases.add(String(row.email).trim().toLowerCase());
        if (row.handle) {
          const h = String(row.handle).trim().toLowerCase();
          aliases.add(h);
          if (h.startsWith('@')) aliases.add(h.slice(1));
        }
      }
    }

    return [...aliases].filter(Boolean);
  }

  async getCreatorSolanaWallet(creatorUserId: string): Promise<string | null> {
    if (this.pool) {
      const res = await this.pool.query(
        `SELECT solana_address FROM creator_wallets WHERE user_id = $1 LIMIT 1`,
        [creatorUserId],
      );
      if (res.rows.length > 0 && res.rows[0].solana_address) {
        return String(res.rows[0].solana_address);
      }
      return null;
    }
    this.assertNonProductionFallback('getCreatorSolanaWallet');
    return this.fallback.creatorWallets.get(creatorUserId)?.solanaAddress ?? null;
  }

  async listCatalog(includeDisabled = false): Promise<LiveGiftCatalogEntry[]> {
    if (!this.pool) {
      return this.fallback.listCatalog(includeDisabled);
    }
    const sql = includeDisabled
      ? `SELECT * FROM live_gift_catalog ORDER BY sort_order ASC`
      : `SELECT * FROM live_gift_catalog WHERE enabled = TRUE ORDER BY sort_order ASC`;
    const res = await this.pool.query(sql);
    return res.rows.map(mapCatalogRow);
  }

  async getGiftById(giftId: string): Promise<LiveGiftCatalogEntry | null> {
    if (!this.pool) {
      return this.fallback.catalog.get(giftId) ?? null;
    }
    const res = await this.pool.query(
      `SELECT * FROM live_gift_catalog WHERE gift_id = $1 LIMIT 1`,
      [giftId],
    );
    return res.rows[0] ? mapCatalogRow(res.rows[0]) : null;
  }

  async updateCatalogEntry(
    giftId: string,
    patch: { priceJap?: number; enabled?: boolean; sortOrder?: number; durationMs?: number },
  ): Promise<LiveGiftCatalogEntry> {
    if (!this.pool) {
      return this.fallback.updateCatalogEntry(giftId, patch);
    }
    if (patch.priceJap !== undefined && (!Number.isInteger(patch.priceJap) || patch.priceJap <= 0)) {
      throw new BadRequestException('Gift priceJap must be a positive integer.');
    }

    return withPgTransaction(this.pool, async (client) => {
      const sel = await client.query(
        `SELECT * FROM live_gift_catalog WHERE gift_id = $1 FOR UPDATE`,
        [giftId],
      );
      if (sel.rows.length === 0) {
        throw new NotFoundException(`Gift not found: ${giftId}`);
      }
      const existing = mapCatalogRow(sel.rows[0]);
      if (
        patch.priceJap !== undefined &&
        existing.isFixedPrice &&
        patch.priceJap !== existing.priceJap
      ) {
        throw new BadRequestException(
          `${existing.name} price (${existing.priceJap} JAP) is fixed by protocol configuration and cannot be modified.`,
        );
      }
      const upd = await client.query(
        `UPDATE live_gift_catalog
         SET price_jap = $2,
             enabled = $3,
             sort_order = $4,
             duration_ms = $5,
             updated_at = NOW()
         WHERE gift_id = $1
         RETURNING *`,
        [
          giftId,
          patch.priceJap ?? existing.priceJap,
          patch.enabled ?? existing.enabled,
          patch.sortOrder ?? existing.sortOrder,
          patch.durationMs ?? existing.durationMs,
        ],
      );
      return mapCatalogRow(upd.rows[0]);
    });
  }

  async getSettings(): Promise<LiveGiftSettings> {
    if (!this.pool) {
      return { ...this.fallback.settings };
    }
    const res = await this.pool.query(
      `SELECT * FROM live_gift_settings WHERE settings_key = 'DEFAULT' LIMIT 1`,
    );
    if (res.rows.length > 0) {
      return mapSettingsRow(res.rows[0]);
    }
    await this.pool.query(
      `INSERT INTO live_gift_settings (settings_key, platform_fee_bps, commission_approved, updated_by_admin)
       VALUES ('DEFAULT', 0, FALSE, NULL)
       ON CONFLICT (settings_key) DO NOTHING`,
    );
    const recheck = await this.pool.query(
      `SELECT * FROM live_gift_settings WHERE settings_key = 'DEFAULT' LIMIT 1`,
    );
    return mapSettingsRow(recheck.rows[0]);
  }

  async updateSettings(patch: {
    platformFeeBps: number;
    commissionApproved: boolean;
    adminUserId: string;
  }): Promise<LiveGiftSettings> {
    if (!this.pool) {
      return this.fallback.updateSettings(patch);
    }
    if (!Number.isInteger(patch.platformFeeBps) || patch.platformFeeBps < 0 || patch.platformFeeBps > 5000) {
      throw new BadRequestException('platformFeeBps must be between 0 and 5000 (0%-50%).');
    }
    const res = await this.pool.query(
      `INSERT INTO live_gift_settings (settings_key, platform_fee_bps, commission_approved, updated_by_admin, updated_at)
       VALUES ('DEFAULT', $1, $2, $3, NOW())
       ON CONFLICT (settings_key) DO UPDATE
       SET platform_fee_bps = EXCLUDED.platform_fee_bps,
           commission_approved = EXCLUDED.commission_approved,
           updated_by_admin = EXCLUDED.updated_by_admin,
           updated_at = NOW()
       RETURNING *`,
      [patch.platformFeeBps, patch.commissionApproved, patch.adminUserId],
    );
    return mapSettingsRow(res.rows[0]);
  }

  async createPendingIntent(input: CreatePendingGiftInput): Promise<{
    record: LiveGiftTransactionRecord;
    created: boolean;
  }> {
    if (!this.pool) {
      return this.fallback.createPendingIntent(input);
    }

    try {
      return await withPgTransaction(this.pool, async (client) => {
        const existingRes = await client.query(
          `SELECT * FROM live_gift_transactions WHERE idempotency_key = $1 FOR UPDATE`,
          [input.idempotencyKey],
        );
        if (existingRes.rows.length > 0) {
          const existing = mapTransactionRow(existingRes.rows[0]);
          if (
            existing.giftId !== input.giftId ||
            existing.totalJapRaw !== input.totalJapRaw ||
            existing.recipientSolanaAddress !== input.recipientSolanaAddress
          ) {
            throw new ConflictException('Idempotency key reused with conflicting gift payload.');
          }
          return { record: existing, created: false };
        }

        const id = `gift_${crypto.randomUUID()}`;
        const ins = await client.query(
          `INSERT INTO live_gift_transactions (
             id, live_id, sender_user_id, sender_display_name, creator_user_id, creator_display_name,
             sender_solana_address, recipient_solana_address, gift_id, gift_name, quantity,
             unit_price_jap, total_price_jap, total_jap_raw, decimals,
             platform_fee_bps, platform_fee_raw, creator_net_raw,
             asset_id, mint_or_contract_address, transaction_signature, idempotency_key,
             status, failure_reason, battle_id, replay_highlight, created_at, confirmed_at
           ) VALUES (
             $1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14::NUMERIC,$15,
             $16,$17::NUMERIC,$18::NUMERIC,'sol_jap',$19,NULL,$20,'PENDING',NULL,$21,$22,NOW(),NULL
           )
           RETURNING *`,
          [
            id,
            input.liveId,
            input.senderUserId,
            input.senderDisplayName,
            input.creatorUserId,
            input.creatorDisplayName,
            input.senderSolanaAddress,
            input.recipientSolanaAddress,
            input.giftId,
            input.giftName,
            input.quantity,
            input.unitPriceJap,
            input.totalPriceJap,
            input.totalJapRaw,
            input.decimals,
            input.platformFeeBps,
            input.platformFeeRaw,
            input.creatorNetRaw,
            input.mintOrContractAddress,
            input.idempotencyKey,
            input.battleId,
            input.replayHighlight,
          ],
        );
        return { record: mapTransactionRow(ins.rows[0]), created: true };
      });
    } catch (err) {
      if (isPgUniqueViolation(err)) {
        const recheck = await this.pool.query(
          `SELECT * FROM live_gift_transactions WHERE idempotency_key = $1 LIMIT 1`,
          [input.idempotencyKey],
        );
        if (recheck.rows.length > 0) {
          const existing = mapTransactionRow(recheck.rows[0]);
          if (
            existing.giftId === input.giftId &&
            existing.totalJapRaw === input.totalJapRaw &&
            existing.recipientSolanaAddress === input.recipientSolanaAddress
          ) {
            return { record: existing, created: false };
          }
          throw new ConflictException('Idempotency key reused with conflicting gift payload.');
        }
      }
      throw err;
    }
  }

  async confirmGiftTransaction(params: {
    intentId?: string;
    createIfMissing?: CreatePendingGiftInput;
    transactionSignature: string;
    confirmedAt: string;
    gift?: LiveGiftCatalogEntry;
    buildRealtimeEvent?: (
      confirmedTx: LiveGiftTransactionRecord,
      gift: LiveGiftCatalogEntry,
    ) => VerifiedRealtimeGiftEvent;
  }): Promise<{
    record: LiveGiftTransactionRecord;
    created: boolean;
    realtimeEvent?: VerifiedRealtimeGiftEvent;
  }> {
    if (!this.pool) {
      return this.fallback.confirmGiftTransaction(params);
    }

    const sig = params.transactionSignature.trim();
    try {
      return await withPgTransaction(this.pool, async (client) => {
        const sigRes = await client.query(
          `SELECT * FROM live_gift_transactions WHERE transaction_signature = $1 FOR UPDATE`,
          [sig],
        );
        if (sigRes.rows.length > 0) {
          const existing = mapTransactionRow(sigRes.rows[0]);
          if (this.matchesIdempotentRetry(existing, params)) {
            const rt = await this.fetchPersistedEventInClient(client, existing.id);
            return { record: existing, created: false, realtimeEvent: rt };
          }
          throw new ConflictException(
            `Duplicate transactionSignature rejected: ${sig} has already been credited.`,
          );
        }

        let confirmed: LiveGiftTransactionRecord;
        if (params.intentId) {
          const targetRes = await client.query(
            `SELECT * FROM live_gift_transactions WHERE id = $1 FOR UPDATE`,
            [params.intentId],
          );
          if (targetRes.rows.length === 0) {
            throw new NotFoundException(`Pending gift intent not found: ${params.intentId}`);
          }
          const target = mapTransactionRow(targetRes.rows[0]);
          if (target.status === 'FAILED') {
            throw new ConflictException('Cannot confirm a previously FAILED gift transaction.');
          }
          if (target.status === 'CONFIRMED') {
            if (target.transactionSignature !== sig) {
              throw new ConflictException('Intent already confirmed with a different signature.');
            }
            const rt = await this.fetchPersistedEventInClient(client, target.id);
            return { record: target, created: false, realtimeEvent: rt };
          }
          if (params.createIfMissing) {
            const c = params.createIfMissing;
            if (
              target.liveId !== c.liveId ||
              target.creatorUserId !== c.creatorUserId ||
              target.senderUserId.trim().toLowerCase() !== c.senderUserId.trim().toLowerCase() ||
              target.senderSolanaAddress !== c.senderSolanaAddress ||
              target.recipientSolanaAddress !== c.recipientSolanaAddress ||
              target.giftId !== c.giftId ||
              target.quantity !== c.quantity
            ) {
              throw new ConflictException('Gift intent payload does not match confirmation request.');
            }
          }
          const upd = await client.query(
            `UPDATE live_gift_transactions
             SET transaction_signature = $2,
                 status = 'CONFIRMED',
                 failure_reason = NULL,
                 confirmed_at = $3
             WHERE id = $1 AND status = 'PENDING'
             RETURNING *`,
            [target.id, sig, params.confirmedAt],
          );
          if (upd.rows.length === 0) {
            throw new ConflictException('Concurrent modification prevented gift confirmation.');
          }
          confirmed = mapTransactionRow(upd.rows[0]);
        } else if (params.createIfMissing) {
          const idemRes = await client.query(
            `SELECT * FROM live_gift_transactions WHERE idempotency_key = $1 FOR UPDATE`,
            [params.createIfMissing.idempotencyKey],
          );
          if (idemRes.rows.length > 0) {
            const existing = mapTransactionRow(idemRes.rows[0]);
            if (existing.status === 'FAILED') {
              throw new ConflictException('Cannot confirm a previously FAILED gift transaction.');
            }
            if (existing.status === 'CONFIRMED') {
              if (existing.transactionSignature !== sig) {
                throw new ConflictException('Idempotency key already confirmed with another signature.');
              }
              const rt = await this.fetchPersistedEventInClient(client, existing.id);
              return { record: existing, created: false, realtimeEvent: rt };
            }
            if (
              existing.totalJapRaw !== params.createIfMissing.totalJapRaw ||
              existing.recipientSolanaAddress !== params.createIfMissing.recipientSolanaAddress ||
              existing.giftId !== params.createIfMissing.giftId
            ) {
              throw new ConflictException('Idempotency key reused with mismatched gift payload.');
            }
            const upd = await client.query(
              `UPDATE live_gift_transactions
               SET transaction_signature = $2,
                   status = 'CONFIRMED',
                   failure_reason = NULL,
                   confirmed_at = $3
               WHERE id = $1 AND status = 'PENDING'
               RETURNING *`,
              [existing.id, sig, params.confirmedAt],
            );
            confirmed = mapTransactionRow(upd.rows[0]);
          } else {
            const c = params.createIfMissing;
            const id = `gift_${crypto.randomUUID()}`;
            const ins = await client.query(
              `INSERT INTO live_gift_transactions (
                 id, live_id, sender_user_id, sender_display_name, creator_user_id, creator_display_name,
                 sender_solana_address, recipient_solana_address, gift_id, gift_name, quantity,
                 unit_price_jap, total_price_jap, total_jap_raw, decimals,
                 platform_fee_bps, platform_fee_raw, creator_net_raw,
                 asset_id, mint_or_contract_address, transaction_signature, idempotency_key,
                 status, failure_reason, battle_id, replay_highlight, created_at, confirmed_at
               ) VALUES (
                 $1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14::NUMERIC,$15,
                 $16,$17::NUMERIC,$18::NUMERIC,'sol_jap',$19,$20,$21,'CONFIRMED',NULL,$22,$23,NOW(),$24
               )
               RETURNING *`,
              [
                id,
                c.liveId,
                c.senderUserId,
                c.senderDisplayName,
                c.creatorUserId,
                c.creatorDisplayName,
                c.senderSolanaAddress,
                c.recipientSolanaAddress,
                c.giftId,
                c.giftName,
                c.quantity,
                c.unitPriceJap,
                c.totalPriceJap,
                c.totalJapRaw,
                c.decimals,
                c.platformFeeBps,
                c.platformFeeRaw,
                c.creatorNetRaw,
                c.mintOrContractAddress,
                sig,
                c.idempotencyKey,
                c.battleId,
                c.replayHighlight,
                params.confirmedAt,
              ],
            );
            confirmed = mapTransactionRow(ins.rows[0]);
          }
        } else {
          throw new BadRequestException('Gift intent or payload is required for confirmation.');
        }

        const gift =
          params.gift ?? (await this.fetchCatalogItemInClient(client, confirmed.giftId));
        if (!gift) {
          throw new NotFoundException(`Gift not found in catalog: ${confirmed.giftId}`);
        }

        const rtEvent = params.buildRealtimeEvent
          ? params.buildRealtimeEvent(confirmed, gift)
          : undefined;

        await this.persistAtomicSideEffects(client, confirmed, gift, rtEvent);
        return { record: confirmed, created: true, realtimeEvent: rtEvent };
      });
    } catch (err) {
      if (isPgUniqueViolation(err)) {
        const recheck = await this.pool.query(
          `SELECT * FROM live_gift_transactions WHERE transaction_signature = $1 LIMIT 1`,
          [sig],
        );
        if (recheck.rows.length > 0) {
          const existing = mapTransactionRow(recheck.rows[0]);
          if (this.matchesIdempotentRetry(existing, params)) {
            const rt = await this.getRealtimeEventByTransactionId(existing.id);
            return { record: existing, created: false, realtimeEvent: rt ?? undefined };
          }
        }
        throw new ConflictException(
          `Duplicate transactionSignature rejected: ${sig} has already been credited.`,
        );
      }
      throw err;
    }
  }

  private matchesIdempotentRetry(
    existing: LiveGiftTransactionRecord,
    params: { intentId?: string; createIfMissing?: CreatePendingGiftInput },
  ): boolean {
    if (existing.status !== 'CONFIRMED') return false;
    if (params.intentId && existing.id === params.intentId) return true;
    if (
      params.createIfMissing &&
      existing.idempotencyKey === params.createIfMissing.idempotencyKey &&
      existing.liveId === params.createIfMissing.liveId &&
      existing.totalJapRaw === params.createIfMissing.totalJapRaw
    ) {
      return true;
    }
    return false;
  }

  private async fetchCatalogItemInClient(
    client: PgPoolClientLike,
    giftId: string,
  ): Promise<LiveGiftCatalogEntry | null> {
    const res = await client.query(
      `SELECT * FROM live_gift_catalog WHERE gift_id = $1 LIMIT 1`,
      [giftId],
    );
    return res.rows[0] ? mapCatalogRow(res.rows[0]) : null;
  }

  private async fetchPersistedEventInClient(
    client: PgPoolClientLike,
    txId: string,
  ): Promise<VerifiedRealtimeGiftEvent | undefined> {
    const res = await client.query(
      `SELECT payload_json FROM live_gift_realtime_events WHERE transaction_id = $1 LIMIT 1`,
      [txId],
    );
    if (res.rows.length === 0) return undefined;
    const raw = res.rows[0].payload_json;
    return (typeof raw === 'string' ? JSON.parse(raw) : raw) as VerifiedRealtimeGiftEvent;
  }

  private async persistAtomicSideEffects(
    client: PgPoolClientLike,
    tx: LiveGiftTransactionRecord,
    gift: LiveGiftCatalogEntry,
    rtEvent: VerifiedRealtimeGiftEvent | undefined,
  ): Promise<void> {
    // 1. Immutable creator earnings ledger entry
    await client.query(
      `INSERT INTO creator_gift_earnings (
         id, gift_transaction_id, live_id, creator_user_id, sender_user_id, gift_id,
         quantity, gross_jap, gross_raw, platform_fee_bps, platform_fee_raw,
         creator_net_raw, decimals, transaction_signature, created_at
       ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9::NUMERIC,$10,$11::NUMERIC,$12::NUMERIC,$13,$14,$15)`,
      [
        `earn_${crypto.randomUUID()}`,
        tx.id,
        tx.liveId,
        tx.creatorUserId,
        tx.senderUserId,
        tx.giftId,
        tx.quantity,
        tx.totalPriceJap,
        tx.totalJapRaw,
        tx.platformFeeBps,
        tx.platformFeeRaw,
        tx.creatorNetRaw,
        tx.decimals,
        tx.transactionSignature,
        tx.confirmedAt ?? new Date().toISOString(),
      ],
    );

    // 2. Atomic creator balance projection (row-locked via ON CONFLICT DO UPDATE)
    const balRes = await client.query(
      `INSERT INTO creator_gift_balances (
         creator_user_id, total_confirmed_gifts, total_gross_jap, total_gross_raw,
         total_platform_fee_raw, total_creator_net_raw, last_transaction_id, updated_at
       ) VALUES ($1,$2,$3,$4::NUMERIC,$5::NUMERIC,$6::NUMERIC,$7,NOW())
       ON CONFLICT (creator_user_id) DO UPDATE
       SET total_confirmed_gifts = creator_gift_balances.total_confirmed_gifts + EXCLUDED.total_confirmed_gifts,
           total_gross_jap = creator_gift_balances.total_gross_jap + EXCLUDED.total_gross_jap,
           total_gross_raw = creator_gift_balances.total_gross_raw + EXCLUDED.total_gross_raw,
           total_platform_fee_raw = creator_gift_balances.total_platform_fee_raw + EXCLUDED.total_platform_fee_raw,
           total_creator_net_raw = creator_gift_balances.total_creator_net_raw + EXCLUDED.total_creator_net_raw,
           last_transaction_id = EXCLUDED.last_transaction_id,
           updated_at = NOW()
       RETURNING total_gross_jap`,
      [
        tx.creatorUserId,
        tx.quantity,
        tx.totalPriceJap,
        tx.totalJapRaw,
        tx.platformFeeRaw,
        tx.creatorNetRaw,
        tx.id,
      ],
    );
    const updatedCreatorGrossJap = Number(balRes.rows[0]?.total_gross_jap ?? tx.totalPriceJap);

    // 3. Persisted creator milestones crossed
    for (const ms of CREATOR_MILESTONE_DEFS) {
      if (updatedCreatorGrossJap >= ms.thresholdJap) {
        await client.query(
          `INSERT INTO creator_gift_milestones (
             creator_user_id, milestone_id, title, threshold_jap, achieved_transaction_id, achieved_at
           ) VALUES ($1,$2,$3,$4,$5,NOW())
           ON CONFLICT (creator_user_id, milestone_id) DO NOTHING`,
          [tx.creatorUserId, ms.id, ms.title, ms.thresholdJap, tx.id],
        );
      }
    }

    // 4. Atomic supporter gift totals & persisted rank tier
    await client.query(
      `INSERT INTO supporter_gift_totals (
         sender_user_id, sender_display_name, lifetime_jap, lifetime_raw,
         total_gifts_count, supporter_rank, last_gifted_at, updated_at
       ) VALUES ($1,$2,$3,$4::NUMERIC,$5,$6,NOW(),NOW())
       ON CONFLICT (sender_user_id) DO UPDATE
       SET sender_display_name = EXCLUDED.sender_display_name,
           lifetime_jap = supporter_gift_totals.lifetime_jap + EXCLUDED.lifetime_jap,
           lifetime_raw = supporter_gift_totals.lifetime_raw + EXCLUDED.lifetime_raw,
           total_gifts_count = supporter_gift_totals.total_gifts_count + EXCLUDED.total_gifts_count,
           supporter_rank = CASE
             WHEN (supporter_gift_totals.lifetime_jap + EXCLUDED.lifetime_jap) >= 500000 THEN 'Elephant Legend'
             WHEN (supporter_gift_totals.lifetime_jap + EXCLUDED.lifetime_jap) >= 50000 THEN 'Royal Guardian'
             WHEN (supporter_gift_totals.lifetime_jap + EXCLUDED.lifetime_jap) >= 5000 THEN 'Golden Knight'
             WHEN (supporter_gift_totals.lifetime_jap + EXCLUDED.lifetime_jap) >= 500 THEN 'Jap Patron'
             ELSE 'New Supporter'
           END,
           last_gifted_at = NOW(),
           updated_at = NOW()`,
      [
        tx.senderUserId,
        tx.senderDisplayName,
        tx.totalPriceJap,
        tx.totalJapRaw,
        tx.quantity,
        resolveSupporterRank(tx.totalPriceJap),
      ],
    );

    // 5. Active livestream gift goals progress
    await client.query(
      `UPDATE live_gift_goals
       SET current_amount = current_amount + CASE
             WHEN goal_type = 'JAP_TOTAL' THEN $2::BIGINT
             WHEN target_gift_id IS NULL OR target_gift_id = $3 THEN $4::BIGINT
             ELSE 0
           END,
           status = CASE
             WHEN (current_amount + CASE
               WHEN goal_type = 'JAP_TOTAL' THEN $2::BIGINT
               WHEN target_gift_id IS NULL OR target_gift_id = $3 THEN $4::BIGINT
               ELSE 0
             END) >= target_amount THEN 'COMPLETED'
             ELSE 'ACTIVE'
           END,
           updated_at = NOW()
       WHERE live_id = $1 AND status = 'ACTIVE'`,
      [tx.liveId, tx.totalPriceJap, tx.giftId, tx.quantity],
    );

    // 6. Active creator battle score update (legacy 2-creator)
    await client.query(
      `UPDATE live_creator_battles
       SET left_score_jap = left_score_jap + CASE WHEN left_creator_id = $2 THEN $3::BIGINT ELSE 0 END,
           right_score_jap = right_score_jap + CASE WHEN right_creator_id = $2 THEN $3::BIGINT ELSE 0 END
       WHERE live_id = $1
         AND status = 'ACTIVE'
         AND NOW() >= starts_at
         AND NOW() <= ends_at
         AND (left_creator_id = $2 OR right_creator_id = $2)`,
      [tx.liveId, tx.creatorUserId, tx.totalPriceJap],
    );

    // 6b. Active 4-creator battle room atomic & idempotent gift score attribution
    if (tx.battleId) {
      const battleTbl = await client.query(`SELECT to_regclass('creator_battle_rooms') AS tbl`);
      if (battleTbl.rows[0]?.tbl) {
        const roomRes = await client.query(
          `SELECT id, status, starts_at, ends_at
           FROM creator_battle_rooms
           WHERE id = $1 AND status = 'ACTIVE'
             AND (starts_at IS NULL OR NOW() >= starts_at)
             AND (ends_at IS NULL OR NOW() <= ends_at)
           FOR UPDATE`,
          [tx.battleId],
        );
        if (roomRes.rows.length > 0) {
          const partRes = await client.query(
            `SELECT id, slot_index, user_id
             FROM creator_battle_participants
             WHERE battle_id = $1
               AND user_id = $2
               AND status IN ('ACCEPTED', 'JOINED', 'DISCONNECTED')
             FOR UPDATE`,
            [tx.battleId, tx.creatorUserId],
          );
          if (partRes.rows.length > 0) {
            const pRow = partRes.rows[0];
            const attrRes = await client.query(
              `INSERT INTO creator_battle_gift_attributions (
                 gift_transaction_id, battle_id, recipient_user_id, recipient_slot_index,
                 sender_user_id, amount_jap, amount_raw, created_at
               ) VALUES ($1,$2,$3,$4,$5,$6,$7::NUMERIC,NOW())
               ON CONFLICT (gift_transaction_id) DO NOTHING
               RETURNING gift_transaction_id`,
              [
                tx.id,
                tx.battleId,
                tx.creatorUserId,
                Number(pRow.slot_index),
                tx.senderUserId,
                tx.totalPriceJap,
                tx.totalJapRaw,
              ],
            );
            if (attrRes.rows.length > 0) {
              await client.query(
                `UPDATE creator_battle_participants
                 SET score_jap = score_jap + $2::BIGINT,
                     score_raw = score_raw + $3::NUMERIC,
                     gifts_count = gifts_count + 1,
                     updated_at = NOW()
                 WHERE id = $1`,
                [pRow.id, tx.totalPriceJap, tx.totalJapRaw],
              );
              await client.query(
                `UPDATE creator_battle_rooms
                 SET total_pot_jap = total_pot_jap + $2::BIGINT,
                     updated_at = NOW()
                 WHERE id = $1`,
                [tx.battleId, tx.totalPriceJap],
              );
            }
          }
        }
      }
    }

    // 7. Elephant Club 7-day recognition
    if (tx.giftId === 'great_elephant') {
      await client.query(
        `INSERT INTO creator_elephant_club (
           creator_user_id, awarded_by_sender_id, awarded_by_sender_name,
           gift_transaction_id, awarded_at, expires_at
         ) VALUES ($1,$2,$3,$4,NOW(),NOW() + INTERVAL '7 days')
         ON CONFLICT (creator_user_id) DO UPDATE
         SET awarded_by_sender_id = EXCLUDED.awarded_by_sender_id,
             awarded_by_sender_name = EXCLUDED.awarded_by_sender_name,
             gift_transaction_id = EXCLUDED.gift_transaction_id,
             awarded_at = EXCLUDED.awarded_at,
             expires_at = EXCLUDED.expires_at`,
        [tx.creatorUserId, tx.senderUserId, tx.senderDisplayName, tx.id],
      );
    }

    // 8. Gift replay highlight record
    if (tx.replayHighlight || tx.totalPriceJap >= 1000) {
      await client.query(
        `INSERT INTO live_gift_replay_highlights (
           id, live_id, gift_transaction_id, sender_user_id, sender_display_name,
           creator_user_id, gift_id, gift_name, total_price_jap,
           celebration_type, duration_ms, created_at
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12)`,
        [
          `replay_${crypto.randomUUID()}`,
          tx.liveId,
          tx.id,
          tx.senderUserId,
          tx.senderDisplayName,
          tx.creatorUserId,
          tx.giftId,
          tx.giftName,
          tx.totalPriceJap,
          gift.celebrationType,
          gift.durationMs,
          tx.confirmedAt ?? new Date().toISOString(),
        ],
      );
    }

    // 9. Verified realtime event + transactional outbox row (committed atomically)
    if (rtEvent) {
      const payloadJson = JSON.stringify(rtEvent);
      await client.query(
        `INSERT INTO live_gift_realtime_events (
           event_id, live_id, transaction_id, gift_id,
           payload_json, server_timestamp, server_signature, created_at
         ) VALUES ($1,$2,$3,$4,$5::jsonb,$6,$7,NOW())`,
        [
          rtEvent.eventId,
          rtEvent.liveId,
          rtEvent.transactionId,
          rtEvent.giftId,
          payloadJson,
          rtEvent.serverTimestamp,
          rtEvent.serverSignature,
        ],
      );

      await client.query(
        `INSERT INTO live_gift_outbox (
           id, event_id, aggregate_type, aggregate_id, live_id, topic,
           payload_json, status, attempts, max_attempts, next_attempt_at, created_at, updated_at
         ) VALUES ($1,$2,'LIVE_GIFT',$3,$4,$5,$6::jsonb,'PENDING',0,10,NOW(),NOW(),NOW())`,
        [
          `outbox_${crypto.randomUUID()}`,
          rtEvent.eventId,
          tx.id,
          tx.liveId,
          `livestreams/${tx.liveId}/gifts/events`,
          payloadJson,
        ],
      );
    }
  }

  async markGiftFailed(intentId: string, reason: string): Promise<LiveGiftTransactionRecord> {
    if (!this.pool) {
      const existing = this.fallback.transactions.get(intentId);
      if (!existing) throw new NotFoundException(`Gift intent not found: ${intentId}`);
      if (existing.status === 'CONFIRMED') {
        throw new ConflictException('Cannot fail an already CONFIRMED gift transaction.');
      }
      const failed: LiveGiftTransactionRecord = { ...existing, status: 'FAILED', failureReason: reason };
      this.fallback.transactions.set(failed.id, failed);
      return failed;
    }

    return withPgTransaction(this.pool, async (client) => {
      const sel = await client.query(
        `SELECT * FROM live_gift_transactions WHERE id = $1 FOR UPDATE`,
        [intentId],
      );
      if (sel.rows.length === 0) {
        throw new NotFoundException(`Gift intent not found: ${intentId}`);
      }
      const existing = mapTransactionRow(sel.rows[0]);
      if (existing.status === 'CONFIRMED') {
        throw new ConflictException('Cannot fail an already CONFIRMED gift transaction.');
      }
      const upd = await client.query(
        `UPDATE live_gift_transactions
         SET status = 'FAILED', failure_reason = $2
         WHERE id = $1
         RETURNING *`,
        [intentId, reason],
      );
      return mapTransactionRow(upd.rows[0]);
    });
  }

  async getTransactionById(id: string): Promise<LiveGiftTransactionRecord | null> {
    if (!this.pool) {
      return this.fallback.transactions.get(id) ?? null;
    }
    const res = await this.pool.query(
      `SELECT * FROM live_gift_transactions WHERE id = $1 LIMIT 1`,
      [id],
    );
    return res.rows[0] ? mapTransactionRow(res.rows[0]) : null;
  }

  async getRealtimeEventByTransactionId(txId: string): Promise<VerifiedRealtimeGiftEvent | null> {
    if (!this.pool) {
      return this.fallback.realtimeEvents.get(txId) ?? null;
    }
    const res = await this.pool.query(
      `SELECT payload_json FROM live_gift_realtime_events WHERE transaction_id = $1 LIMIT 1`,
      [txId],
    );
    if (res.rows.length === 0) return null;
    const raw = res.rows[0].payload_json;
    return (typeof raw === 'string' ? JSON.parse(raw) : raw) as VerifiedRealtimeGiftEvent;
  }

  async listConfirmedByLive(liveId: string): Promise<LiveGiftTransactionRecord[]> {
    if (!this.pool) {
      return [...this.fallback.transactions.values()]
        .filter((t) => t.liveId === liveId && t.status === 'CONFIRMED')
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    }
    const res = await this.pool.query(
      `SELECT * FROM live_gift_transactions
       WHERE live_id = $1 AND status = 'CONFIRMED'
       ORDER BY created_at DESC LIMIT 250`,
      [liveId],
    );
    return res.rows.map(mapTransactionRow);
  }

  async listSupporterGiftHistory(
    senderUserId: string,
    limit = 100,
  ): Promise<{
    totals: SupporterGiftTotalRecord | null;
    gifts: LiveGiftTransactionRecord[];
  }> {
    if (!this.pool) {
      const gifts = [...this.fallback.transactions.values()]
        .filter((t) => t.senderUserId === senderUserId && t.status === 'CONFIRMED')
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .slice(0, limit);
      return {
        totals: this.fallback.supporterTotals.get(senderUserId) ?? null,
        gifts,
      };
    }

    const [totRes, txRes] = await Promise.all([
      this.pool.query(
        `SELECT * FROM supporter_gift_totals WHERE sender_user_id = $1 LIMIT 1`,
        [senderUserId],
      ),
      this.pool.query(
        `SELECT * FROM live_gift_transactions
         WHERE sender_user_id = $1 AND status = 'CONFIRMED'
         ORDER BY created_at DESC LIMIT $2`,
        [senderUserId, Math.max(1, Math.min(250, limit))],
      ),
    ]);
    return {
      totals: totRes.rows[0] ? mapSupporterTotalRow(totRes.rows[0]) : null,
      gifts: txRes.rows.map(mapTransactionRow),
    };
  }

  async getSupporterLeaderboard(liveId?: string): Promise<SupporterLeaderboardEntry[]> {
    if (!this.pool) {
      return this.fallback.getSupporterLeaderboard(liveId);
    }

    const res = liveId
      ? await this.pool.query(
          `SELECT
             tx.sender_user_id,
             MAX(tx.sender_display_name) AS sender_display_name,
             SUM(tx.total_price_jap)::bigint AS total_jap,
             SUM(tx.quantity)::int AS gift_count,
             COALESCE(MAX(st.supporter_rank), 'New Supporter') AS supporter_rank,
             COALESCE(MAX(st.lifetime_jap), SUM(tx.total_price_jap))::bigint AS lifetime_jap
           FROM live_gift_transactions tx
           LEFT JOIN supporter_gift_totals st ON st.sender_user_id = tx.sender_user_id
           WHERE tx.live_id = $1 AND tx.status = 'CONFIRMED'
           GROUP BY tx.sender_user_id
           ORDER BY total_jap DESC
           LIMIT 50`,
          [liveId],
        )
      : await this.pool.query(
          `SELECT
             sender_user_id,
             sender_display_name,
             lifetime_jap AS total_jap,
             total_gifts_count AS gift_count,
             supporter_rank,
             lifetime_jap
           FROM supporter_gift_totals
           ORDER BY lifetime_jap DESC
           LIMIT 50`,
        );

    return res.rows.map((row, index) => ({
      senderUserId: String(row.sender_user_id),
      senderDisplayName: String(row.sender_display_name),
      totalJap: Number(row.total_jap ?? 0),
      giftCount: Number(row.gift_count ?? 0),
      rank: resolveSupporterRank(Number(row.lifetime_jap ?? row.total_jap ?? 0)),
      isTopSupporter: index === 0,
    }));
  }

  async upsertGoal(input: {
    liveId: string;
    creatorUserId: string;
    title: string;
    goalType: 'JAP_TOTAL' | 'GIFT_COUNT';
    targetGiftId?: string | null;
    targetAmount: number;
  }): Promise<LiveGiftGoalRecord> {
    if (!input.title.trim()) throw new BadRequestException('Goal title is required.');
    if (!Number.isInteger(input.targetAmount) || input.targetAmount <= 0) {
      throw new BadRequestException('Goal targetAmount must be a positive integer.');
    }
    if (!this.pool) {
      const goal: LiveGiftGoalRecord = {
        id: `goal_${crypto.randomUUID()}`,
        liveId: input.liveId,
        creatorUserId: input.creatorUserId,
        title: input.title.trim(),
        goalType: input.goalType,
        targetGiftId: input.targetGiftId ?? null,
        targetAmount: input.targetAmount,
        currentAmount: 0,
        status: 'ACTIVE',
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      };
      this.fallback.goals.set(goal.id, goal);
      return goal;
    }

    const res = await this.pool.query(
      `INSERT INTO live_gift_goals (
         id, live_id, creator_user_id, title, goal_type, target_gift_id,
         target_amount, current_amount, status, created_at, updated_at
       ) VALUES ($1,$2,$3,$4,$5,$6,$7,0,'ACTIVE',NOW(),NOW())
       RETURNING *`,
      [
        `goal_${crypto.randomUUID()}`,
        input.liveId,
        input.creatorUserId,
        input.title.trim(),
        input.goalType,
        input.targetGiftId ?? null,
        input.targetAmount,
      ],
    );
    return mapGoalRow(res.rows[0]);
  }

  async listGoalsForLive(liveId: string): Promise<LiveGiftGoalRecord[]> {
    if (!this.pool) {
      return [...this.fallback.goals.values()]
        .filter((g) => g.liveId === liveId)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    }
    const res = await this.pool.query(
      `SELECT * FROM live_gift_goals WHERE live_id = $1 ORDER BY created_at DESC`,
      [liveId],
    );
    return res.rows.map(mapGoalRow);
  }

  async createBattle(input: {
    liveId: string;
    leftCreatorId: string;
    leftCreatorName: string;
    rightCreatorId: string;
    rightCreatorName: string;
    durationSeconds: number;
  }): Promise<LiveCreatorBattleRecord> {
    const startsAt = new Date();
    const endsAt = new Date(startsAt.getTime() + Math.max(30, input.durationSeconds) * 1000);
    if (!this.pool) {
      const battle: LiveCreatorBattleRecord = {
        id: `battle_${crypto.randomUUID()}`,
        liveId: input.liveId,
        leftCreatorId: input.leftCreatorId,
        leftCreatorName: input.leftCreatorName,
        rightCreatorId: input.rightCreatorId,
        rightCreatorName: input.rightCreatorName,
        leftScoreJap: 0,
        rightScoreJap: 0,
        startsAt: startsAt.toISOString(),
        endsAt: endsAt.toISOString(),
        status: 'ACTIVE',
      };
      this.fallback.battles.set(battle.id, battle);
      return battle;
    }

    const res = await this.pool.query(
      `INSERT INTO live_creator_battles (
         id, live_id, left_creator_id, left_creator_name, right_creator_id, right_creator_name,
         left_score_jap, right_score_jap, starts_at, ends_at, status
       ) VALUES ($1,$2,$3,$4,$5,$6,0,0,$7,$8,'ACTIVE')
       RETURNING *`,
      [
        `battle_${crypto.randomUUID()}`,
        input.liveId,
        input.leftCreatorId,
        input.leftCreatorName,
        input.rightCreatorId,
        input.rightCreatorName,
        startsAt.toISOString(),
        endsAt.toISOString(),
      ],
    );
    return mapBattleRow(res.rows[0]);
  }

  async getActiveBattleForLive(liveId: string): Promise<LiveCreatorBattleRecord | null> {
    if (!this.pool) {
      return (
        [...this.fallback.battles.values()].find((b) => b.liveId === liveId && b.status === 'ACTIVE') ?? null
      );
    }
    const res = await this.pool.query(
      `SELECT * FROM live_creator_battles
       WHERE live_id = $1 AND status = 'ACTIVE' AND ends_at > NOW()
       ORDER BY starts_at DESC LIMIT 1`,
      [liveId],
    );
    return res.rows[0] ? mapBattleRow(res.rows[0]) : null;
  }

  async getElephantClubBadge(creatorUserId: string): Promise<ElephantClubBadgeRecord | null> {
    if (!this.pool) {
      const badge = this.fallback.elephantClubBadges.get(creatorUserId);
      if (!badge) return null;
      if (Date.parse(badge.expiresAt) <= Date.now()) {
        this.fallback.elephantClubBadges.delete(creatorUserId);
        return null;
      }
      return badge;
    }
    const res = await this.pool.query(
      `SELECT * FROM creator_elephant_club
       WHERE creator_user_id = $1 AND expires_at > NOW()
       LIMIT 1`,
      [creatorUserId],
    );
    return res.rows[0] ? mapElephantRow(res.rows[0]) : null;
  }

  async getCreatorDashboard(creatorUserId: string): Promise<{
    creatorUserId: string;
    totalConfirmedGifts: number;
    totalGrossJap: number;
    totalGrossRaw: string;
    totalCreatorNetRaw: string;
    totalPlatformFeeRaw: string;
    balance: CreatorGiftBalanceRecord | null;
    commissionSettings: LiveGiftSettings;
    elephantClubBadge: ElephantClubBadgeRecord | null;
    topSupporters: SupporterLeaderboardEntry[];
    milestones: GiftMilestoneRecord[];
    recentConfirmedGifts: LiveGiftTransactionRecord[];
  }> {
    if (!this.pool) {
      const confirmed = [...this.fallback.transactions.values()]
        .filter((t) => t.creatorUserId === creatorUserId && t.status === 'CONFIRMED')
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      const bal = this.fallback.creatorBalances.get(creatorUserId) ?? null;
      const totalGrossJap = bal?.totalGrossJap ?? 0;
      const senderMap = new Map<string, { name: string; totalJap: number; count: number }>();
      for (const tx of confirmed) {
        const prev = senderMap.get(tx.senderUserId) ?? { name: tx.senderDisplayName, totalJap: 0, count: 0 };
        senderMap.set(tx.senderUserId, {
          name: tx.senderDisplayName,
          totalJap: prev.totalJap + tx.totalPriceJap,
          count: prev.count + tx.quantity,
        });
      }
      const topSupporters: SupporterLeaderboardEntry[] = [...senderMap.entries()]
        .map(([senderUserId, info]) => ({
          senderUserId,
          senderDisplayName: info.name,
          totalJap: info.totalJap,
          giftCount: info.count,
          rank: resolveSupporterRank(
            this.fallback.supporterTotals.get(senderUserId)?.lifetimeJap ?? info.totalJap,
          ),
          isTopSupporter: false,
        }))
        .sort((a, b) => b.totalJap - a.totalJap);
      if (topSupporters.length > 0) topSupporters[0].isTopSupporter = true;

      return {
        creatorUserId,
        totalConfirmedGifts: bal?.totalConfirmedGifts ?? 0,
        totalGrossJap,
        totalGrossRaw: bal?.totalGrossRaw ?? '0',
        totalCreatorNetRaw: bal?.totalCreatorNetRaw ?? '0',
        totalPlatformFeeRaw: bal?.totalPlatformFeeRaw ?? '0',
        balance: bal,
        commissionSettings: { ...this.fallback.settings },
        elephantClubBadge: await this.getElephantClubBadge(creatorUserId),
        topSupporters,
        milestones: this.fallback.getCreatorMilestones(totalGrossJap),
        recentConfirmedGifts: confirmed.slice(0, 50),
      };
    }

    const [balRes, msRes, supRes, txRes, settings, badge] = await Promise.all([
      this.pool.query(
        `SELECT * FROM creator_gift_balances WHERE creator_user_id = $1 LIMIT 1`,
        [creatorUserId],
      ),
      this.pool.query(
        `SELECT milestone_id FROM creator_gift_milestones WHERE creator_user_id = $1`,
        [creatorUserId],
      ),
      this.pool.query(
        `SELECT
           tx.sender_user_id,
           MAX(tx.sender_display_name) AS sender_display_name,
           SUM(tx.total_price_jap)::bigint AS total_jap,
           SUM(tx.quantity)::int AS gift_count,
           COALESCE(MAX(st.lifetime_jap), SUM(tx.total_price_jap))::bigint AS lifetime_jap
         FROM live_gift_transactions tx
         LEFT JOIN supporter_gift_totals st ON st.sender_user_id = tx.sender_user_id
         WHERE tx.creator_user_id = $1 AND tx.status = 'CONFIRMED'
         GROUP BY tx.sender_user_id
         ORDER BY total_jap DESC
         LIMIT 50`,
        [creatorUserId],
      ),
      this.pool.query(
        `SELECT * FROM live_gift_transactions
         WHERE creator_user_id = $1 AND status = 'CONFIRMED'
         ORDER BY created_at DESC LIMIT 50`,
        [creatorUserId],
      ),
      this.getSettings(),
      this.getElephantClubBadge(creatorUserId),
    ]);

    const balance = balRes.rows[0] ? mapCreatorBalanceRow(balRes.rows[0]) : null;
    const totalGrossJap = balance?.totalGrossJap ?? 0;
    const achievedIds = new Set(msRes.rows.map((r) => String(r.milestone_id)));

    return {
      creatorUserId,
      totalConfirmedGifts: balance?.totalConfirmedGifts ?? 0,
      totalGrossJap,
      totalGrossRaw: balance?.totalGrossRaw ?? '0',
      totalCreatorNetRaw: balance?.totalCreatorNetRaw ?? '0',
      totalPlatformFeeRaw: balance?.totalPlatformFeeRaw ?? '0',
      balance,
      commissionSettings: settings,
      elephantClubBadge: badge,
      topSupporters: supRes.rows.map((row, idx) => ({
        senderUserId: String(row.sender_user_id),
        senderDisplayName: String(row.sender_display_name),
        totalJap: Number(row.total_jap ?? 0),
        giftCount: Number(row.gift_count ?? 0),
        rank: resolveSupporterRank(Number(row.lifetime_jap ?? row.total_jap ?? 0)),
        isTopSupporter: idx === 0,
      })),
      milestones: buildMilestonesForTotal(totalGrossJap, achievedIds),
      recentConfirmedGifts: txRes.rows.map(mapTransactionRow),
    };
  }

  async getReplayHighlights(
    liveId: string,
    includeReplayHighlights = true,
  ): Promise<LiveGiftReplayHighlightRecord[]> {
    if (!includeReplayHighlights) return [];
    if (!this.pool) {
      return [...this.fallback.replayHighlights.values()]
        .filter((r) => r.liveId === liveId)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .slice(0, 30);
    }
    const res = await this.pool.query(
      `SELECT * FROM live_gift_replay_highlights
       WHERE live_id = $1
       ORDER BY created_at DESC LIMIT 30`,
      [liveId],
    );
    return res.rows.map(mapReplayHighlightRow);
  }

  async claimPendingOutboxBatch(workerId: string, limit = 25): Promise<LiveGiftOutboxRecord[]> {
    if (!this.pool) {
      const nowMs = Date.now();
      const claimed: LiveGiftOutboxRecord[] = [];
      const sorted = [...this.fallback.outbox.values()].sort((a, b) =>
        a.createdAt.localeCompare(b.createdAt),
      );
      for (const row of sorted) {
        if (claimed.length >= limit) break;
        const due =
          row.status === 'PENDING' && Date.parse(row.nextAttemptAt) <= nowMs && row.attempts < row.maxAttempts;
        const staleProcessing =
          row.status === 'PROCESSING' &&
          row.lockedAt !== null &&
          Date.parse(row.lockedAt) < nowMs - 30_000 &&
          row.attempts < row.maxAttempts;
        if (due || staleProcessing) {
          const updated: LiveGiftOutboxRecord = {
            ...row,
            status: 'PROCESSING',
            lockedBy: workerId,
            lockedAt: new Date(nowMs).toISOString(),
            attempts: row.attempts + 1,
            updatedAt: new Date(nowMs).toISOString(),
          };
          this.fallback.outbox.set(row.id, updated);
          claimed.push(updated);
        }
      }
      return claimed;
    }

    const res = await this.pool.query(
      `WITH claimed AS (
         SELECT id
         FROM live_gift_outbox
         WHERE (
           (status = 'PENDING' AND next_attempt_at <= NOW())
           OR (status = 'PROCESSING' AND locked_at < NOW() - INTERVAL '30 seconds')
         )
         AND attempts < max_attempts
         ORDER BY created_at ASC
         LIMIT $1
         FOR UPDATE SKIP LOCKED
       )
       UPDATE live_gift_outbox o
       SET status = 'PROCESSING',
           locked_by = $2,
           locked_at = NOW(),
           attempts = o.attempts + 1,
           updated_at = NOW()
       FROM claimed
       WHERE o.id = claimed.id
       RETURNING o.*`,
      [Math.max(1, Math.min(100, limit)), workerId],
    );
    return res.rows.map(mapOutboxRow);
  }

  async markOutboxDelivered(outboxId: string): Promise<void> {
    if (!this.pool) {
      const row = this.fallback.outbox.get(outboxId);
      if (row) {
        const now = new Date().toISOString();
        this.fallback.outbox.set(outboxId, {
          ...row,
          status: 'DELIVERED',
          deliveredAt: now,
          lockedBy: null,
          lockedAt: null,
          lastError: null,
          updatedAt: now,
        });
      }
      return;
    }
    await this.pool.query(
      `UPDATE live_gift_outbox
       SET status = 'DELIVERED',
           delivered_at = NOW(),
           locked_by = NULL,
           locked_at = NULL,
           last_error = NULL,
           updated_at = NOW()
       WHERE id = $1 AND status = 'PROCESSING'`,
      [outboxId],
    );
  }

  async markOutboxRetryOrDeadLetter(
    outboxId: string,
    attempts: number,
    maxAttempts: number,
    errorMessage: string,
    backoffMs: number,
  ): Promise<void> {
    const deadLetter = attempts >= maxAttempts;
    if (!this.pool) {
      const row = this.fallback.outbox.get(outboxId);
      if (row) {
        const nowMs = Date.now();
        this.fallback.outbox.set(outboxId, {
          ...row,
          status: deadLetter ? 'DEAD_LETTER' : 'PENDING',
          nextAttemptAt: new Date(nowMs + backoffMs).toISOString(),
          lockedBy: null,
          lockedAt: null,
          lastError: errorMessage.slice(0, 500),
          updatedAt: new Date(nowMs).toISOString(),
        });
      }
      return;
    }

    await this.pool.query(
      `UPDATE live_gift_outbox
       SET status = $2,
           next_attempt_at = NOW() + ($3::BIGINT * INTERVAL '1 millisecond'),
           locked_by = NULL,
           locked_at = NULL,
           last_error = $4,
           updated_at = NOW()
       WHERE id = $1`,
      [outboxId, deadLetter ? 'DEAD_LETTER' : 'PENDING', Math.max(0, backoffMs), errorMessage.slice(0, 500)],
    );
  }

  async listOutboxStatusSummary(): Promise<{
    pending: number;
    processing: number;
    delivered: number;
    deadLetter: number;
  }> {
    if (!this.pool) {
      let pending = 0;
      let processing = 0;
      let delivered = 0;
      let deadLetter = 0;
      for (const row of this.fallback.outbox.values()) {
        if (row.status === 'PENDING') pending += 1;
        else if (row.status === 'PROCESSING') processing += 1;
        else if (row.status === 'DELIVERED') delivered += 1;
        else if (row.status === 'DEAD_LETTER') deadLetter += 1;
      }
      return { pending, processing, delivered, deadLetter };
    }
    const res = await this.pool.query(
      `SELECT
         COUNT(*) FILTER (WHERE status = 'PENDING')::int AS pending,
         COUNT(*) FILTER (WHERE status = 'PROCESSING')::int AS processing,
         COUNT(*) FILTER (WHERE status = 'DELIVERED')::int AS delivered,
         COUNT(*) FILTER (WHERE status = 'DEAD_LETTER')::int AS dead_letter
       FROM live_gift_outbox`,
    );
    const row = res.rows[0] ?? {};
    return {
      pending: Number(row.pending ?? 0),
      processing: Number(row.processing ?? 0),
      delivered: Number(row.delivered ?? 0),
      deadLetter: Number(row.dead_letter ?? 0),
    };
  }

  async createBattleRoom(input: {
    hostLiveId: string;
    hostUserId: string;
    hostDisplayName: string;
    hostHandle?: string | null;
    hostAvatarUrl?: string | null;
    title: string;
    mode?: CreatorBattleMode;
    durationSeconds?: number;
    invitedCreators: Array<{
      userId: string;
      displayName: string;
      handle?: string | null;
      avatarUrl?: string | null;
      team?: CreatorBattleTeam | null;
    }>;
  }): Promise<CreatorBattleRoomRecord> {
    const hostUserId = input.hostUserId?.trim();
    const hostLiveId = input.hostLiveId?.trim();
    if (!hostUserId) throw new BadRequestException('Authenticated host userId is required.');
    if (!hostLiveId) throw new BadRequestException('hostLiveId is required.');

    const dedupedInvites: Array<{
      userId: string;
      displayName: string;
      handle?: string | null;
      avatarUrl?: string | null;
      team?: CreatorBattleTeam | null;
    }> = [];
    const seenIds = new Set<string>([hostUserId.toLowerCase()]);

    for (const inv of input.invitedCreators ?? []) {
      const uid = inv.userId?.trim();
      if (!uid) continue;
      if (seenIds.has(uid.toLowerCase())) {
        throw new BadRequestException(`Duplicate or self creator invite rejected: ${uid}`);
      }
      seenIds.add(uid.toLowerCase());
      dedupedInvites.push({
        userId: uid,
        displayName: inv.displayName?.trim() || uid,
        handle: inv.handle?.trim() || null,
        avatarUrl: inv.avatarUrl?.trim() || null,
        team: inv.team ?? null,
      });
    }

    if (dedupedInvites.length === 0) {
      throw new BadRequestException('Invite at least 1 challenger creator to create a battle room.');
    }
    if (dedupedInvites.length > 3) {
      throw new BadRequestException(
        'Four-creator battle supports a maximum of 4 creators (1 host + 3 challengers).',
      );
    }

    const mode: CreatorBattleMode = input.mode === '2V2' ? '2V2' : 'FFA';
    const durationSeconds = Math.max(30, Math.min(3600, Math.trunc(input.durationSeconds ?? 180)));
    const battleId = `croom_${crypto.randomUUID()}`;
    const sfuRoomId = `sfu_${battleId}`;
    const title = input.title?.trim() || '4-Creator Live Battle';
    const nowIso = new Date().toISOString();

    const participantsToCreate: Array<{
      id: string;
      slotIndex: number;
      userId: string;
      displayName: string;
      handle: string | null;
      avatarUrl: string | null;
      liveId: string | null;
      role: 'HOST' | 'CHALLENGER';
      team: CreatorBattleTeam | null;
      status: 'JOINED' | 'INVITED';
      connectionState: BattleConnectionState;
    }> = [
      {
        id: `cbp_${crypto.randomUUID()}`,
        slotIndex: 0,
        userId: hostUserId,
        displayName: input.hostDisplayName?.trim() || hostUserId,
        handle: input.hostHandle?.trim() || null,
        avatarUrl: input.hostAvatarUrl?.trim() || null,
        liveId: hostLiveId,
        role: 'HOST',
        team: mode === '2V2' ? 'ALPHA' : null,
        status: 'JOINED',
        connectionState: 'CONNECTED',
      },
      ...dedupedInvites.map((inv, idx) => ({
        id: `cbp_${crypto.randomUUID()}`,
        slotIndex: idx + 1,
        userId: inv.userId,
        displayName: inv.displayName,
        handle: inv.handle ?? null,
        avatarUrl: inv.avatarUrl ?? null,
        liveId: null,
        role: 'CHALLENGER' as const,
        team:
          mode === '2V2'
            ? inv.team ?? (idx === 0 ? 'ALPHA' : 'BETA')
            : null,
        status: 'INVITED' as const,
        connectionState: 'IDLE' as BattleConnectionState,
      })),
    ];

    if (!this.pool) {
      this.assertNonProductionFallback('createBattleRoom');
      const participants: CreatorBattleParticipantRecord[] = participantsToCreate.map((p) => ({
        id: p.id,
        battleId,
        slotIndex: p.slotIndex,
        userId: p.userId,
        displayName: p.displayName,
        handle: p.handle,
        avatarUrl: p.avatarUrl,
        liveId: p.liveId,
        role: p.role,
        team: p.team,
        status: p.status,
        audioMuted: false,
        videoEnabled: true,
        connectionState: p.connectionState,
        scoreJap: 0,
        scoreRaw: '0',
        giftsCount: 0,
        invitedAt: nowIso,
        respondedAt: p.role === 'HOST' ? nowIso : null,
        joinedAt: p.role === 'HOST' ? nowIso : null,
        lastSeenAt: p.role === 'HOST' ? nowIso : null,
        updatedAt: nowIso,
      }));
      const room: CreatorBattleRoomRecord = {
        id: battleId,
        hostLiveId,
        hostUserId,
        title,
        mode,
        durationSeconds,
        status: 'LOBBY',
        winnerUserId: null,
        winningTeam: null,
        totalPotJap: 0,
        sfuProvider: 'WEBRTC_SFU',
        sfuRoomId,
        startsAt: null,
        endsAt: null,
        endedAt: null,
        createdAt: nowIso,
        updatedAt: nowIso,
        participants,
        teamAlphaScoreJap: 0,
        teamBetaScoreJap: 0,
      };
      this.fallback.battleRooms.set(battleId, room);
      return room;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `INSERT INTO creator_battle_rooms (
           id, host_live_id, host_user_id, title, mode, duration_seconds,
           status, total_pot_jap, sfu_provider, sfu_room_id, created_at, updated_at
         ) VALUES ($1,$2,$3,$4,$5,$6,'LOBBY',0,'WEBRTC_SFU',$7,NOW(),NOW())
         RETURNING *`,
        [battleId, hostLiveId, hostUserId, title, mode, durationSeconds, sfuRoomId],
      );

      const createdParticipants: CreatorBattleParticipantRecord[] = [];
      for (const p of participantsToCreate) {
        const pRes = await client.query(
          `INSERT INTO creator_battle_participants (
             id, battle_id, slot_index, user_id, display_name, handle, avatar_url,
             live_id, role, team, status, audio_muted, video_enabled, connection_state,
             score_jap, score_raw, gifts_count, invited_at, responded_at, joined_at, last_seen_at, updated_at
           ) VALUES (
             $1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,FALSE,TRUE,$12,
             0,0,0,NOW(),
             CASE WHEN $11 = 'JOINED' THEN NOW() ELSE NULL END,
             CASE WHEN $11 = 'JOINED' THEN NOW() ELSE NULL END,
             CASE WHEN $11 = 'JOINED' THEN NOW() ELSE NULL END,
             NOW()
           )
           RETURNING *`,
          [
            p.id,
            battleId,
            p.slotIndex,
            p.userId,
            p.displayName,
            p.handle,
            p.avatarUrl,
            p.liveId,
            p.role,
            p.team,
            p.status,
            p.connectionState,
          ],
        );
        createdParticipants.push(mapBattleParticipantRow(pRes.rows[0]));
      }
      return assembleBattleRoomRecord(roomRes.rows[0], createdParticipants);
    });
  }

  async getBattleRoomById(battleId: string): Promise<CreatorBattleRoomRecord | null> {
    if (!this.pool) {
      return this.fallback.battleRooms.get(battleId) ?? null;
    }
    const roomRes = await this.pool.query(
      `SELECT * FROM creator_battle_rooms WHERE id = $1 LIMIT 1`,
      [battleId],
    );
    if (roomRes.rows.length === 0) return null;
    const partRes = await this.pool.query(
      `SELECT * FROM creator_battle_participants WHERE battle_id = $1 ORDER BY slot_index ASC`,
      [battleId],
    );
    return assembleBattleRoomRecord(
      roomRes.rows[0],
      partRes.rows.map(mapBattleParticipantRow),
    );
  }

  async getActiveBattleRoomForLive(liveId: string): Promise<CreatorBattleRoomRecord | null> {
    if (!this.pool) {
      const candidates = [...this.fallback.battleRooms.values()]
        .filter(
          (r) =>
            (r.hostLiveId === liveId || r.participants.some((p) => p.liveId === liveId)) &&
            (r.status === 'ACTIVE' || r.status === 'LOBBY'),
        )
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      return candidates[0] ?? null;
    }
    const roomRes = await this.pool.query(
      `SELECT DISTINCT r.*
       FROM creator_battle_rooms r
       LEFT JOIN creator_battle_participants p ON p.battle_id = r.id
       WHERE (r.host_live_id = $1 OR p.live_id = $1)
         AND r.status IN ('ACTIVE', 'LOBBY')
       ORDER BY r.created_at DESC
       LIMIT 1`,
      [liveId],
    );
    if (roomRes.rows.length === 0) return null;
    const partRes = await this.pool.query(
      `SELECT * FROM creator_battle_participants WHERE battle_id = $1 ORDER BY slot_index ASC`,
      [String(roomRes.rows[0].id)],
    );
    return assembleBattleRoomRecord(
      roomRes.rows[0],
      partRes.rows.map(mapBattleParticipantRow),
    );
  }

  async listBattleInvitationsForUser(userId: string): Promise<CreatorBattleInvitationRecord[]> {
    const cleanUid = userId?.trim();
    if (!cleanUid) return [];
    if (!this.pool) {
      const results: CreatorBattleInvitationRecord[] = [];
      for (const room of this.fallback.battleRooms.values()) {
        if (room.status === 'ENDED' || room.status === 'CANCELLED') continue;
        const p = room.participants.find(
          (item) =>
            item.userId === cleanUid &&
            (item.status === 'INVITED' || item.status === 'ACCEPTED'),
        );
        if (p) {
          results.push({
            battleId: room.id,
            hostLiveId: room.hostLiveId,
            hostUserId: room.hostUserId,
            title: room.title,
            mode: room.mode,
            durationSeconds: room.durationSeconds,
            roomStatus: room.status,
            slotIndex: p.slotIndex,
            team: p.team,
            participantStatus: p.status,
            invitedAt: p.invitedAt,
          });
        }
      }
      return results.sort((a, b) => b.invitedAt.localeCompare(a.invitedAt));
    }

    const res = await this.pool.query(
      `SELECT
         r.id AS battle_id, r.host_live_id, r.host_user_id, r.title, r.mode,
         r.duration_seconds, r.status AS room_status,
         p.slot_index, p.team, p.status AS participant_status, p.invited_at
       FROM creator_battle_participants p
       JOIN creator_battle_rooms r ON r.id = p.battle_id
       WHERE p.user_id = $1
         AND p.status IN ('INVITED', 'ACCEPTED')
         AND r.status IN ('LOBBY', 'ACTIVE')
       ORDER BY p.invited_at DESC`,
      [cleanUid],
    );
    return res.rows.map((row) => ({
      battleId: String(row.battle_id),
      hostLiveId: String(row.host_live_id),
      hostUserId: String(row.host_user_id),
      title: String(row.title),
      mode: String(row.mode ?? 'FFA') as CreatorBattleMode,
      durationSeconds: Number(row.duration_seconds ?? 180),
      roomStatus: String(row.room_status) as CreatorBattleRoomRecord['status'],
      slotIndex: Number(row.slot_index),
      team: row.team ? (String(row.team) as CreatorBattleTeam) : null,
      participantStatus: String(row.participant_status) as CreatorBattleParticipantRecord['status'],
      invitedAt: new Date(String(row.invited_at)).toISOString(),
    }));
  }

  async listBattleRoomHistory(
    filter: { userId?: string; liveId?: string; limit?: number } = {},
  ): Promise<CreatorBattleRoomRecord[]> {
    const limit = Math.max(1, Math.min(50, filter.limit ?? 20));
    if (!this.pool) {
      return [...this.fallback.battleRooms.values()]
        .filter((r) => {
          if (filter.liveId && r.hostLiveId !== filter.liveId) return false;
          if (
            filter.userId &&
            r.hostUserId !== filter.userId &&
            !r.participants.some((p) => p.userId === filter.userId)
          ) {
            return false;
          }
          return true;
        })
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .slice(0, limit);
    }

    const roomRes = filter.userId
      ? await this.pool.query(
          `SELECT DISTINCT r.*
           FROM creator_battle_rooms r
           LEFT JOIN creator_battle_participants p ON p.battle_id = r.id
           WHERE r.host_user_id = $1 OR p.user_id = $1
           ORDER BY r.created_at DESC
           LIMIT $2`,
          [filter.userId, limit],
        )
      : filter.liveId
      ? await this.pool.query(
          `SELECT * FROM creator_battle_rooms WHERE host_live_id = $1 ORDER BY created_at DESC LIMIT $2`,
          [filter.liveId, limit],
        )
      : await this.pool.query(
          `SELECT * FROM creator_battle_rooms ORDER BY created_at DESC LIMIT $1`,
          [limit],
        );

    const out: CreatorBattleRoomRecord[] = [];
    for (const row of roomRes.rows) {
      const partRes = await this.pool.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 ORDER BY slot_index ASC`,
        [String(row.id)],
      );
      out.push(assembleBattleRoomRecord(row, partRes.rows.map(mapBattleParticipantRow)));
    }
    return out;
  }

  async respondToBattleInvitation(
    battleId: string,
    userId: string,
    accept: boolean,
  ): Promise<CreatorBattleRoomRecord> {
    const cleanUid = userId?.trim();
    if (!cleanUid) throw new BadRequestException('Authenticated userId is required.');

    if (!this.pool) {
      this.assertNonProductionFallback('respondToBattleInvitation');
      const room = this.fallback.battleRooms.get(battleId);
      if (!room) throw new NotFoundException(`Battle room not found: ${battleId}`);
      if (room.status === 'ENDED' || room.status === 'CANCELLED') {
        throw new ConflictException(`Cannot respond to a ${room.status} battle room.`);
      }
      const pIdx = room.participants.findIndex((p) => p.userId === cleanUid);
      if (pIdx < 0) {
        throw new ForbiddenException('You were not invited to this creator battle room.');
      }
      const target = room.participants[pIdx];
      if (target.role === 'HOST') {
        throw new BadRequestException('Host is already part of the battle room.');
      }
      if (target.status === 'REJECTED' && accept) {
        throw new ConflictException('Invitation was already rejected.');
      }
      const nowIso = new Date().toISOString();
      const nextStatus = accept
        ? target.status === 'JOINED'
          ? 'JOINED'
          : 'ACCEPTED'
        : 'REJECTED';
      const updatedRoom: CreatorBattleRoomRecord = {
        ...room,
        updatedAt: nowIso,
        participants: room.participants.map((p, idx) =>
          idx === pIdx
            ? { ...p, status: nextStatus, respondedAt: p.respondedAt ?? nowIso, updatedAt: nowIso }
            : p,
        ),
      };
      this.fallback.battleRooms.set(battleId, updatedRoom);
      return updatedRoom;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `SELECT * FROM creator_battle_rooms WHERE id = $1 FOR UPDATE`,
        [battleId],
      );
      if (roomRes.rows.length === 0) {
        throw new NotFoundException(`Battle room not found: ${battleId}`);
      }
      const roomRow = roomRes.rows[0];
      const roomStatus = String(roomRow.status);
      if (roomStatus === 'ENDED' || roomStatus === 'CANCELLED') {
        throw new ConflictException(`Cannot respond to a ${roomStatus} battle room.`);
      }

      const partRes = await client.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 FOR UPDATE`,
        [battleId],
      );
      const participants = partRes.rows.map(mapBattleParticipantRow);
      const target = participants.find((p) => p.userId === cleanUid);
      if (!target) {
        throw new ForbiddenException('You were not invited to this creator battle room.');
      }
      if (target.role === 'HOST') {
        throw new BadRequestException('Host is already part of the battle room.');
      }
      if (target.status === 'REJECTED' && accept) {
        throw new ConflictException('Invitation was already rejected.');
      }

      const nextStatus = accept
        ? target.status === 'JOINED'
          ? 'JOINED'
          : 'ACCEPTED'
        : 'REJECTED';
      const upd = await client.query(
        `UPDATE creator_battle_participants
         SET status = $2,
             responded_at = COALESCE(responded_at, NOW()),
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [target.id, nextStatus],
      );
      const updatedPart = mapBattleParticipantRow(upd.rows[0]);
      return assembleBattleRoomRecord(
        roomRow,
        participants.map((p) => (p.id === updatedPart.id ? updatedPart : p)),
      );
    });
  }

  async joinOrReconnectBattleRoom(
    battleId: string,
    userId: string,
    options: { liveId?: string; isReconnect?: boolean } = {},
  ): Promise<CreatorBattleRoomRecord> {
    const cleanUid = userId?.trim();
    if (!cleanUid) throw new BadRequestException('Authenticated userId is required.');

    if (!this.pool) {
      this.assertNonProductionFallback('joinOrReconnectBattleRoom');
      const room = this.fallback.battleRooms.get(battleId);
      if (!room) throw new NotFoundException(`Battle room not found: ${battleId}`);
      if (room.status === 'ENDED' || room.status === 'CANCELLED') {
        throw new ConflictException(`Cannot join a ${room.status} battle room.`);
      }
      const pIdx = room.participants.findIndex((p) => p.userId === cleanUid);
      if (pIdx < 0) {
        throw new ForbiddenException(
          'Only authenticated creators invited to and accepted in this battle may join.',
        );
      }
      const target = room.participants[pIdx];
      if (target.status === 'INVITED' || target.status === 'REJECTED') {
        throw new ForbiddenException(
          `Participant status ${target.status} cannot join battle stage until invitation is accepted.`,
        );
      }
      if (target.status === 'LEFT' && !options.isReconnect) {
        throw new ConflictException('Participant left this battle room; use reconnect to rejoin slot.');
      }
      const nowIso = new Date().toISOString();
      const updatedRoom: CreatorBattleRoomRecord = {
        ...room,
        updatedAt: nowIso,
        participants: room.participants.map((p, idx) =>
          idx === pIdx
            ? {
                ...p,
                liveId: options.liveId?.trim() || p.liveId,
                status: 'JOINED',
                connectionState: 'CONNECTED',
                joinedAt: p.joinedAt ?? nowIso,
                lastSeenAt: nowIso,
                updatedAt: nowIso,
              }
            : p,
        ),
      };
      this.fallback.battleRooms.set(battleId, updatedRoom);
      return updatedRoom;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `SELECT * FROM creator_battle_rooms WHERE id = $1 FOR UPDATE`,
        [battleId],
      );
      if (roomRes.rows.length === 0) {
        throw new NotFoundException(`Battle room not found: ${battleId}`);
      }
      const roomRow = roomRes.rows[0];
      const roomStatus = String(roomRow.status);
      if (roomStatus === 'ENDED' || roomStatus === 'CANCELLED') {
        throw new ConflictException(`Cannot join a ${roomStatus} battle room.`);
      }

      const partRes = await client.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 FOR UPDATE`,
        [battleId],
      );
      const participants = partRes.rows.map(mapBattleParticipantRow);
      const target = participants.find((p) => p.userId === cleanUid);
      if (!target) {
        throw new ForbiddenException(
          'Only authenticated creators invited to and accepted in this battle may join.',
        );
      }
      if (target.status === 'INVITED' || target.status === 'REJECTED') {
        throw new ForbiddenException(
          `Participant status ${target.status} cannot join battle stage until invitation is accepted.`,
        );
      }
      if (target.status === 'LEFT' && !options.isReconnect) {
        throw new ConflictException('Participant left this battle room; use reconnect to rejoin slot.');
      }

      const upd = await client.query(
        `UPDATE creator_battle_participants
         SET status = 'JOINED',
             connection_state = 'CONNECTED',
             live_id = COALESCE($2, live_id),
             joined_at = COALESCE(joined_at, NOW()),
             last_seen_at = NOW(),
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [target.id, options.liveId?.trim() || null],
      );
      const updatedPart = mapBattleParticipantRow(upd.rows[0]);
      return assembleBattleRoomRecord(
        roomRow,
        participants.map((p) => (p.id === updatedPart.id ? updatedPart : p)),
      );
    });
  }

  async leaveBattleRoom(
    battleId: string,
    userId: string,
    disconnected = false,
  ): Promise<CreatorBattleRoomRecord> {
    const cleanUid = userId?.trim();
    const nextStatus = disconnected ? 'DISCONNECTED' : 'LEFT';
    const nextConn: BattleConnectionState = 'DISCONNECTED';

    if (!this.pool) {
      this.assertNonProductionFallback('leaveBattleRoom');
      const room = this.fallback.battleRooms.get(battleId);
      if (!room) throw new NotFoundException(`Battle room not found: ${battleId}`);
      const pIdx = room.participants.findIndex((p) => p.userId === cleanUid);
      if (pIdx < 0) throw new ForbiddenException('Not a participant in this battle room.');
      const nowIso = new Date().toISOString();
      const updatedRoom: CreatorBattleRoomRecord = {
        ...room,
        updatedAt: nowIso,
        participants: room.participants.map((p, idx) =>
          idx === pIdx
            ? { ...p, status: nextStatus, connectionState: nextConn, lastSeenAt: nowIso, updatedAt: nowIso }
            : p,
        ),
      };
      this.fallback.battleRooms.set(battleId, updatedRoom);
      return updatedRoom;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `SELECT * FROM creator_battle_rooms WHERE id = $1 FOR UPDATE`,
        [battleId],
      );
      if (roomRes.rows.length === 0) throw new NotFoundException(`Battle room not found: ${battleId}`);
      const partRes = await client.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 FOR UPDATE`,
        [battleId],
      );
      const participants = partRes.rows.map(mapBattleParticipantRow);
      const target = participants.find((p) => p.userId === cleanUid);
      if (!target) throw new ForbiddenException('Not a participant in this battle room.');

      const upd = await client.query(
        `UPDATE creator_battle_participants
         SET status = $2,
             connection_state = $3,
             last_seen_at = NOW(),
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [target.id, nextStatus, nextConn],
      );
      const updatedPart = mapBattleParticipantRow(upd.rows[0]);
      return assembleBattleRoomRecord(
        roomRes.rows[0],
        participants.map((p) => (p.id === updatedPart.id ? updatedPart : p)),
      );
    });
  }

  async updateParticipantMediaState(
    battleId: string,
    userId: string,
    patch: {
      audioMuted?: boolean;
      videoEnabled?: boolean;
      connectionState?: BattleConnectionState;
    },
  ): Promise<CreatorBattleRoomRecord> {
    const cleanUid = userId?.trim();
    if (!this.pool) {
      this.assertNonProductionFallback('updateParticipantMediaState');
      const room = this.fallback.battleRooms.get(battleId);
      if (!room) throw new NotFoundException(`Battle room not found: ${battleId}`);
      const pIdx = room.participants.findIndex((p) => p.userId === cleanUid);
      if (pIdx < 0) throw new ForbiddenException('Not a participant in this battle room.');
      const target = room.participants[pIdx];
      if (target.status === 'INVITED' || target.status === 'REJECTED') {
        throw new ForbiddenException('Must accept battle invitation before updating media state.');
      }
      const nowIso = new Date().toISOString();
      const nextStatus =
        patch.connectionState === 'DISCONNECTED'
          ? 'DISCONNECTED'
          : patch.connectionState === 'CONNECTED' && target.status === 'DISCONNECTED'
          ? 'JOINED'
          : target.status;
      const updatedRoom: CreatorBattleRoomRecord = {
        ...room,
        updatedAt: nowIso,
        participants: room.participants.map((p, idx) =>
          idx === pIdx
            ? {
                ...p,
                audioMuted: patch.audioMuted ?? p.audioMuted,
                videoEnabled: patch.videoEnabled ?? p.videoEnabled,
                connectionState: patch.connectionState ?? p.connectionState,
                status: nextStatus,
                lastSeenAt: nowIso,
                updatedAt: nowIso,
              }
            : p,
        ),
      };
      this.fallback.battleRooms.set(battleId, updatedRoom);
      return updatedRoom;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `SELECT * FROM creator_battle_rooms WHERE id = $1 FOR UPDATE`,
        [battleId],
      );
      if (roomRes.rows.length === 0) throw new NotFoundException(`Battle room not found: ${battleId}`);
      const partRes = await client.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 FOR UPDATE`,
        [battleId],
      );
      const participants = partRes.rows.map(mapBattleParticipantRow);
      const target = participants.find((p) => p.userId === cleanUid);
      if (!target) throw new ForbiddenException('Not a participant in this battle room.');
      if (target.status === 'INVITED' || target.status === 'REJECTED') {
        throw new ForbiddenException('Must accept battle invitation before updating media state.');
      }
      const nextStatus =
        patch.connectionState === 'DISCONNECTED'
          ? 'DISCONNECTED'
          : patch.connectionState === 'CONNECTED' && target.status === 'DISCONNECTED'
          ? 'JOINED'
          : target.status;

      const upd = await client.query(
        `UPDATE creator_battle_participants
         SET audio_muted = $2,
             video_enabled = $3,
             connection_state = $4,
             status = $5,
             last_seen_at = NOW(),
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [
          target.id,
          patch.audioMuted ?? target.audioMuted,
          patch.videoEnabled ?? target.videoEnabled,
          patch.connectionState ?? target.connectionState,
          nextStatus,
        ],
      );
      const updatedPart = mapBattleParticipantRow(upd.rows[0]);
      return assembleBattleRoomRecord(
        roomRes.rows[0],
        participants.map((p) => (p.id === updatedPart.id ? updatedPart : p)),
      );
    });
  }

  async startBattleRoom(
    battleId: string,
    hostUserId: string,
    durationSecondsOverride?: number,
  ): Promise<CreatorBattleRoomRecord> {
    const cleanHost = hostUserId?.trim();
    if (!this.pool) {
      this.assertNonProductionFallback('startBattleRoom');
      const room = this.fallback.battleRooms.get(battleId);
      if (!room) throw new NotFoundException(`Battle room not found: ${battleId}`);
      if (room.hostUserId !== cleanHost) {
        throw new ForbiddenException('Only the battle host can start the battle.');
      }
      if (room.status === 'ACTIVE') return room;
      if (room.status !== 'LOBBY') {
        throw new ConflictException(`Cannot start battle room from status ${room.status}.`);
      }
      const readyChallengers = room.participants.filter(
        (p) => p.role === 'CHALLENGER' && (p.status === 'ACCEPTED' || p.status === 'JOINED'),
      );
      if (readyChallengers.length === 0) {
        throw new BadRequestException(
          'At least 1 challenger must accept or join before starting the battle.',
        );
      }
      const duration = Math.max(
        30,
        Math.min(3600, Math.trunc(durationSecondsOverride ?? room.durationSeconds)),
      );
      const nowMs = Date.now();
      const updated: CreatorBattleRoomRecord = {
        ...room,
        durationSeconds: duration,
        status: 'ACTIVE',
        startsAt: new Date(nowMs).toISOString(),
        endsAt: new Date(nowMs + duration * 1000).toISOString(),
        updatedAt: new Date(nowMs).toISOString(),
      };
      this.fallback.battleRooms.set(battleId, updated);
      return updated;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `SELECT * FROM creator_battle_rooms WHERE id = $1 FOR UPDATE`,
        [battleId],
      );
      if (roomRes.rows.length === 0) throw new NotFoundException(`Battle room not found: ${battleId}`);
      const roomRow = roomRes.rows[0];
      if (String(roomRow.host_user_id) !== cleanHost) {
        throw new ForbiddenException('Only the battle host can start the battle.');
      }
      const partRes = await client.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 FOR UPDATE`,
        [battleId],
      );
      const participants = partRes.rows.map(mapBattleParticipantRow);
      if (String(roomRow.status) === 'ACTIVE') {
        return assembleBattleRoomRecord(roomRow, participants);
      }
      if (String(roomRow.status) !== 'LOBBY') {
        throw new ConflictException(`Cannot start battle room from status ${roomRow.status}.`);
      }
      const readyChallengers = participants.filter(
        (p) => p.role === 'CHALLENGER' && (p.status === 'ACCEPTED' || p.status === 'JOINED'),
      );
      if (readyChallengers.length === 0) {
        throw new BadRequestException(
          'At least 1 challenger must accept or join before starting the battle.',
        );
      }
      const duration = Math.max(
        30,
        Math.min(3600, Math.trunc(durationSecondsOverride ?? Number(roomRow.duration_seconds ?? 180))),
      );
      const nowMs = Date.now();
      const startsAt = new Date(nowMs).toISOString();
      const endsAt = new Date(nowMs + duration * 1000).toISOString();
      const upd = await client.query(
        `UPDATE creator_battle_rooms
         SET status = 'ACTIVE',
             duration_seconds = $2,
             starts_at = $3,
             ends_at = $4,
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [battleId, duration, startsAt, endsAt],
      );
      return assembleBattleRoomRecord(upd.rows[0], participants);
    });
  }

  private resolveBattleWinners(
    mode: CreatorBattleMode,
    participants: CreatorBattleParticipantRecord[],
  ): { winnerUserId: string | null; winningTeam: CreatorBattleTeam | null; totalPotJap: number } {
    const totalPotJap = participants.reduce((s, p) => s + p.scoreJap, 0);
    const ranked = [...participants].sort((a, b) => b.scoreJap - a.scoreJap);
    const top = ranked[0];
    const second = ranked[1];
    const winnerUserId =
      top && top.scoreJap > 0 && (!second || top.scoreJap > second.scoreJap) ? top.userId : null;
    if (mode === '2V2') {
      const alpha = participants
        .filter((p) => p.team === 'ALPHA')
        .reduce((s, p) => s + p.scoreJap, 0);
      const beta = participants
        .filter((p) => p.team === 'BETA')
        .reduce((s, p) => s + p.scoreJap, 0);
      const winningTeam: CreatorBattleTeam | null =
        alpha > beta ? 'ALPHA' : beta > alpha ? 'BETA' : null;
      return { winnerUserId, winningTeam, totalPotJap };
    }
    return { winnerUserId, winningTeam: null, totalPotJap };
  }

  async endBattleRoom(
    battleId: string,
    requesterUserId?: string,
    cancelOnly = false,
  ): Promise<CreatorBattleRoomRecord> {
    const cleanUid = requesterUserId?.trim();
    if (!this.pool) {
      this.assertNonProductionFallback('endBattleRoom');
      const room = this.fallback.battleRooms.get(battleId);
      if (!room) throw new NotFoundException(`Battle room not found: ${battleId}`);
      if (cleanUid && room.hostUserId !== cleanUid) {
        throw new ForbiddenException('Only the battle host can end or cancel this battle.');
      }
      if (room.status === 'ENDED' || room.status === 'CANCELLED') {
        return room;
      }
      const nextStatus = cancelOnly || room.status === 'LOBBY' ? 'CANCELLED' : 'ENDED';
      const winners =
        nextStatus === 'ENDED'
          ? this.resolveBattleWinners(room.mode, room.participants)
          : { winnerUserId: null, winningTeam: null, totalPotJap: room.totalPotJap };
      const nowIso = new Date().toISOString();
      const updated: CreatorBattleRoomRecord = {
        ...room,
        status: nextStatus,
        winnerUserId: winners.winnerUserId,
        winningTeam: winners.winningTeam,
        totalPotJap: winners.totalPotJap,
        endedAt: nowIso,
        updatedAt: nowIso,
      };
      this.fallback.battleRooms.set(battleId, updated);
      return updated;
    }

    return withPgTransaction(this.pool, async (client) => {
      const roomRes = await client.query(
        `SELECT * FROM creator_battle_rooms WHERE id = $1 FOR UPDATE`,
        [battleId],
      );
      if (roomRes.rows.length === 0) throw new NotFoundException(`Battle room not found: ${battleId}`);
      const roomRow = roomRes.rows[0];
      if (cleanUid && String(roomRow.host_user_id) !== cleanUid) {
        throw new ForbiddenException('Only the battle host can end or cancel this battle.');
      }
      const partRes = await client.query(
        `SELECT * FROM creator_battle_participants WHERE battle_id = $1 ORDER BY slot_index ASC`,
        [battleId],
      );
      const participants = partRes.rows.map(mapBattleParticipantRow);
      const curStatus = String(roomRow.status);
      if (curStatus === 'ENDED' || curStatus === 'CANCELLED') {
        return assembleBattleRoomRecord(roomRow, participants);
      }
      const nextStatus = cancelOnly || curStatus === 'LOBBY' ? 'CANCELLED' : 'ENDED';
      const mode = String(roomRow.mode ?? 'FFA') as CreatorBattleMode;
      const winners =
        nextStatus === 'ENDED'
          ? this.resolveBattleWinners(mode, participants)
          : { winnerUserId: null, winningTeam: null, totalPotJap: Number(roomRow.total_pot_jap ?? 0) };

      const upd = await client.query(
        `UPDATE creator_battle_rooms
         SET status = $2,
             winner_user_id = $3,
             winning_team = $4,
             total_pot_jap = $5,
             ended_at = NOW(),
             updated_at = NOW()
         WHERE id = $1
         RETURNING *`,
        [battleId, nextStatus, winners.winnerUserId, winners.winningTeam, winners.totalPotJap],
      );
      return assembleBattleRoomRecord(upd.rows[0], participants);
    });
  }

  async recordLiveKitWebhookEvent(event: Record<string, any>): Promise<void> {
    if (!this.pool) return;
    try {
      await this.pool.query(
        `INSERT INTO livekit_webhook_events (event_id, event_type, room_id, participant_identity, payload, created_at)
         VALUES ($1, $2, $3, $4, $5, NOW())
         ON CONFLICT DO NOTHING`,
        [
          event.id ?? crypto.randomUUID(),
          event.event ?? 'unknown',
          event.room?.name ?? event.room_id ?? null,
          event.participant?.identity ?? null,
          JSON.stringify(event),
        ],
      );
    } catch {
      // non-blocking if table migration 009 isn't applied yet
    }
  }

  async checkLedgerConsistency(): Promise<LedgerConsistencyReport> {
    return runLedgerConsistencyCheck(this.pool, this.fallback);
  }

  async verifyDatabaseSchemaAndIntegrity(): Promise<DatabaseSchemaHealthReport> {
    return runDatabaseSchemaHealthCheck(this.pool, this.fallback);
  }
}

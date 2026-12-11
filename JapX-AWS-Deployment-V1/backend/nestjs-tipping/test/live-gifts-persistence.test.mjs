import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import ts from 'node:module';

/**
 * TRANSACTION DRIVER & OUTBOX UNIT TESTS (Non-PostgreSQL Sandbox Harness)
 * Tests LiveGiftsRepository SQL transaction boundaries (BEGIN/COMMIT/ROLLBACK),
 * production DATABASE_URL enforcement, 23505 concurrency handling, multi-table atomic writes,
 * and LiveGiftOutboxWorker retry/backoff/dead-letter/restart recovery using an instrumented
 * PgPoolLike test driver. Live PostgreSQL server verification remains separate in
 * test/live-gifts-postgres.integration.test.mjs.
 */

const projectRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const stubCache = new Map();

function loadTsModule(relPath) {
  const fullPath = path.resolve(projectRoot, relPath);
  if (stubCache.has(fullPath)) return stubCache.get(fullPath);

  const source = fs.readFileSync(fullPath, 'utf8');
  const stripped = ts.stripTypeScriptTypes
    ? ts.stripTypeScriptTypes(source, { mode: 'transform' })
    : source;

  const nestAndRxShim = `
    class HttpError extends Error {
      constructor(message, statusCode) { super(message); this.statusCode = statusCode; }
    }
    class BadRequestException extends HttpError { constructor(m) { super(m, 400); } }
    class ForbiddenException extends HttpError { constructor(m) { super(m, 403); } }
    class NotFoundException extends HttpError { constructor(m) { super(m, 404); } }
    class UnauthorizedException extends HttpError { constructor(m) { super(m, 401); } }
    class ConflictException extends HttpError { constructor(m) { super(m, 409); } }
    const Injectable = () => (target) => target;
    class Pool { constructor() {} async end() {} }
    class Subject {
      constructor() { this.subs = []; this.observed = false; }
      asObservable() {
        const self = this;
        return {
          subscribe(fn) { self.subs.push(fn); self.observed = true; return { unsubscribe() {} }; },
          pipe() { return this; }
        };
      }
      next(v) { this.subs.forEach((fn) => fn(v)); }
    }
  `;

  const transformed = stripped
    .replace(/^import .*from '@nestjs\/common';\s*$/gm, '')
    .replace(/^import .*from 'pg';\s*$/gm, '')
    .replace(/^import .*from 'rxjs';\s*$/gm, '')
    .replace(/^export type .*$/gm, '')
    .replace(/^\s*@Injectable\(\)\s*$/gm, '')
    .replace(/import \* as crypto from 'node:crypto';/g, "const crypto = require('node:crypto');")
    .replace(/import \{([^}]+)\} from '([^']+)';/g, (_m, imports, spec) => {
      if (spec.startsWith('.')) {
        const target = path.relative(
          projectRoot,
          path.resolve(path.dirname(fullPath), spec + '.ts'),
        );
        return `const {${imports}} = __loadLocal(${JSON.stringify(target)});`;
      }
      return '';
    })
    .replace(/export async function /g, 'async function ')
    .replace(/export function /g, 'function ')
    .replace(/export class /g, 'class ')
    .replace(/export const /g, 'const ');

  const exportNames = [
    ...source.matchAll(/export (?:async )?(?:function|class|const) (\w+)/g),
  ].map((m) => m[1]);

  const wrapperCode = `
    'use strict';
    ${nestAndRxShim}
    ${transformed}
    return { ${exportNames.join(', ')} };
  `;

  const factory = new Function(
    'require',
    '__loadLocal',
    'process',
    'Buffer',
    'Uint8Array',
    wrapperCode,
  );
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    loadTsModule,
    process,
    Buffer,
    Uint8Array,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

const typesMod = loadTsModule('src/gifts/live-gifts.types.ts');
const solanaMod = loadTsModule('src/solana/solana-jap.service.ts');
const repoMod = loadTsModule('src/gifts/live-gifts.repository.ts');
const workerMod = loadTsModule('src/gifts/live-gift-outbox.worker.ts');
const svcMod = loadTsModule('src/gifts/live-gifts.service.ts');

/**
 * Instrumented PgPoolLike driver that captures SQL statements & transaction lifecycle
 * (BEGIN / COMMIT / ROLLBACK) and supports injecting faults or SQLSTATE 23505 races.
 */
function createInstrumentedPgDriver({ failOnSqlSubstring = null, simulate23505OnInsert = false } = {}) {
  const executedSql = [];
  const committedSnapshots = {
    txsById: new Map(),
    txsBySig: new Map(),
    txsByIdem: new Map(),
    earningsCount: 0,
    balances: new Map(),
    outboxRows: new Map(),
    realtimeEvents: new Map(),
    creatorWallets: new Map(),
  };

  function makeRow(params) {
    return {
      id: params[0],
      live_id: params[1],
      sender_user_id: params[2],
      sender_display_name: params[3],
      creator_user_id: params[4],
      creator_display_name: params[5],
      sender_solana_address: params[6],
      recipient_solana_address: params[7],
      gift_id: params[8],
      gift_name: params[9],
      quantity: params[10],
      unit_price_jap: params[11],
      total_price_jap: params[12],
      total_jap_raw: params[13],
      decimals: params[14],
      platform_fee_bps: params[15],
      platform_fee_raw: params[16],
      creator_net_raw: params[17],
      asset_id: 'sol_jap',
      mint_or_contract_address: params[18],
      transaction_signature: params[19],
      idempotency_key: params[20],
      status: 'CONFIRMED',
      failure_reason: null,
      battle_id: params[21],
      replay_highlight: params[22],
      created_at: new Date().toISOString(),
      confirmed_at: params[23],
    };
  }

  function handleQuery(sql, params = [], txStaging = null) {
    executedSql.push(sql.trim().split('\n')[0]);

    if (failOnSqlSubstring && sql.includes(failOnSqlSubstring)) {
      const err = new Error(`Simulated DB error on ${failOnSqlSubstring}`);
      err.code = '40001';
      throw err;
    }

    if (sql.startsWith('BEGIN') || sql.startsWith('COMMIT') || sql.startsWith('ROLLBACK')) {
      return { rows: [], rowCount: 0 };
    }

    if (sql.includes('FROM live_gift_transactions WHERE transaction_signature = $1')) {
      const sig = params[0];
      const hit = committedSnapshots.txsBySig.get(sig);
      return { rows: hit ? [hit] : [], rowCount: hit ? 1 : 0 };
    }

    if (sql.includes('FROM live_gift_transactions WHERE idempotency_key = $1')) {
      const hit = committedSnapshots.txsByIdem.get(params[0]);
      return { rows: hit ? [hit] : [], rowCount: hit ? 1 : 0 };
    }

    if (sql.includes('INSERT INTO live_gift_transactions') && sql.includes("'CONFIRMED'")) {
      if (simulate23505OnInsert) {
        const dup = new Error('duplicate key value violates unique constraint "uq_live_gift_tx_signature"');
        dup.code = '23505';
        throw dup;
      }
      const row = makeRow(params);
      if (txStaging) {
        txStaging.tx = row;
      }
      return { rows: [row], rowCount: 1 };
    }

    if (sql.includes('INSERT INTO creator_gift_earnings')) {
      if (txStaging) txStaging.earningsDelta += 1;
      return { rows: [], rowCount: 1 };
    }

    if (sql.includes('INSERT INTO creator_gift_balances')) {
      const totalJap = Number(params[2]);
      if (txStaging) txStaging.creatorGrossDelta += totalJap;
      return { rows: [{ total_gross_jap: totalJap }], rowCount: 1 };
    }

    if (sql.includes('INSERT INTO live_gift_realtime_events')) {
      if (txStaging) {
        txStaging.realtimeEvent = {
          eventId: params[0],
          payloadJson: params[4],
        };
      }
      return { rows: [], rowCount: 1 };
    }

    if (sql.includes('INSERT INTO live_gift_outbox')) {
      if (txStaging) {
        txStaging.outboxRow = {
          id: params[0],
          event_id: params[1],
          aggregate_type: 'LIVE_GIFT',
          aggregate_id: params[2],
          live_id: params[3],
          topic: params[4],
          payload_json: params[5],
          status: 'PENDING',
          attempts: 0,
          max_attempts: 10,
          next_attempt_at: new Date().toISOString(),
          locked_by: null,
          locked_at: null,
          last_error: null,
          delivered_at: null,
          created_at: new Date().toISOString(),
          updated_at: new Date().toISOString(),
        };
      }
      return { rows: [], rowCount: 1 };
    }

    if (sql.includes('SELECT user_id FROM creator_wallets WHERE solana_address = $1 AND user_id <> $2')) {
      const [addr, uid] = params;
      for (const [k, row] of committedSnapshots.creatorWallets.entries()) {
        if (k !== uid && row.solana_address === addr) {
          return { rows: [{ user_id: k }], rowCount: 1 };
        }
      }
      return { rows: [], rowCount: 0 };
    }

    if (sql.includes('FROM creator_wallets WHERE user_id = $1')) {
      const hit = committedSnapshots.creatorWallets.get(params[0]);
      return { rows: hit ? [hit] : [], rowCount: hit ? 1 : 0 };
    }

    if (sql.includes('INSERT INTO creator_wallets')) {
      const row = {
        user_id: params[0],
        solana_address: params[1],
        ethereum_address: null,
      };
      if (txStaging) txStaging.walletUpsert = row;
      return { rows: [row], rowCount: 1 };
    }

    if (sql.includes('UPDATE creator_wallets')) {
      const existing = committedSnapshots.creatorWallets.get(params[0]) ?? {
        user_id: params[0],
        ethereum_address: null,
      };
      const row = { ...existing, solana_address: params[1] };
      if (txStaging) txStaging.walletUpsert = row;
      return { rows: [row], rowCount: 1 };
    }

    return { rows: [], rowCount: 0 };
  }

  return {
    executedSql,
    committedSnapshots,
    pool: {
      async query(sql, params) {
        return handleQuery(sql, params, null);
      },
      async connect() {
        const staging = {
          tx: null,
          earningsDelta: 0,
          creatorGrossDelta: 0,
          realtimeEvent: null,
          outboxRow: null,
          walletUpsert: null,
        };
        return {
          async query(sql, params) {
            if (sql.trim() === 'COMMIT') {
              executedSql.push('COMMIT');
              if (staging.tx) {
                committedSnapshots.txsById.set(staging.tx.id, staging.tx);
                committedSnapshots.txsBySig.set(staging.tx.transaction_signature, staging.tx);
                committedSnapshots.txsByIdem.set(staging.tx.idempotency_key, staging.tx);
              }
              committedSnapshots.earningsCount += staging.earningsDelta;
              if (staging.realtimeEvent) {
                committedSnapshots.realtimeEvents.set(
                  staging.realtimeEvent.eventId,
                  staging.realtimeEvent,
                );
              }
              if (staging.outboxRow) {
                committedSnapshots.outboxRows.set(staging.outboxRow.id, staging.outboxRow);
              }
              if (staging.walletUpsert) {
                committedSnapshots.creatorWallets.set(
                  staging.walletUpsert.user_id,
                  staging.walletUpsert,
                );
              }
              return { rows: [], rowCount: 0 };
            }
            if (sql.trim() === 'ROLLBACK') {
              executedSql.push('ROLLBACK');
              staging.tx = null;
              staging.earningsDelta = 0;
              staging.creatorGrossDelta = 0;
              staging.realtimeEvent = null;
              staging.outboxRow = null;
              staging.walletUpsert = null;
              return { rows: [], rowCount: 0 };
            }
            return handleQuery(sql, params, staging);
          },
          release() {},
        };
      },
      async end() {},
    },
  };
}

test('Production guard refuses initializing LiveGiftsRepository without DATABASE_URL', () => {
  const prevEnv = process.env.NODE_ENV;
  try {
    process.env.NODE_ENV = 'production';
    assert.throws(() => new repoMod.LiveGiftsRepository(''), /DATABASE_URL is required in production/);
  } finally {
    if (prevEnv === undefined) delete process.env.NODE_ENV;
    else process.env.NODE_ENV = prevEnv;
  }
});

test('Atomic SQL transaction commits all tables together AND rolls back completely on mid-transaction DB failure', async () => {
  const blossom = typesMod.INITIAL_LIVE_GIFT_CATALOG.find((g) => g.giftId === 'jap_blossom');
  const sigSuccess = 'S'.repeat(86);
  const sigFail = 'F'.repeat(86);

  // 1. Success path touches all core financial + reward + outbox tables in one BEGIN..COMMIT
  const okDriver = createInstrumentedPgDriver();
  const repoOk = new repoMod.LiveGiftsRepository(undefined, okDriver.pool);
  const confirmed = await repoOk.confirmGiftTransaction({
    createIfMissing: {
      liveId: 'live_tx_1',
      senderUserId: 'sup_1',
      senderDisplayName: 'Supporter 1',
      creatorUserId: 'creator_1',
      creatorDisplayName: 'Creator 1',
      senderSolanaAddress: '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin',
      recipientSolanaAddress: '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4',
      giftId: 'jap_blossom',
      giftName: 'Jap Blossom',
      quantity: 1,
      unitPriceJap: 10,
      totalPriceJap: 10,
      totalJapRaw: '10000000',
      decimals: 6,
      platformFeeBps: 0,
      platformFeeRaw: '0',
      creatorNetRaw: '10000000',
      mintOrContractAddress: 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz',
      idempotencyKey: 'idem_atom_1',
      battleId: null,
      replayHighlight: false,
    },
    transactionSignature: sigSuccess,
    confirmedAt: new Date().toISOString(),
    gift: blossom,
    buildRealtimeEvent: (tx) => ({
      eventId: `evt_${tx.id}`,
      liveId: tx.liveId,
      transactionId: tx.id,
      giftId: tx.giftId,
      giftName: tx.giftName,
      quantity: tx.quantity,
      totalPriceJap: tx.totalPriceJap,
      senderUserId: tx.senderUserId,
      senderDisplayName: tx.senderDisplayName,
      creatorUserId: tx.creatorUserId,
      creatorDisplayName: tx.creatorDisplayName,
      celebrationType: blossom.celebrationType,
      durationMs: blossom.durationMs,
      elephantClubAwarded: false,
      transactionSignature: sigSuccess,
      serverTimestamp: tx.confirmedAt,
      serverSignature: 'hmac_test_sig',
    }),
  });

  assert.equal(confirmed.created, true);
  assert.equal(okDriver.committedSnapshots.earningsCount, 1);
  assert.equal(okDriver.committedSnapshots.outboxRows.size, 1);
  assert.ok(okDriver.executedSql.some((s) => s.startsWith('BEGIN')));
  assert.ok(okDriver.executedSql.some((s) => s.includes('INSERT INTO supporter_gift_totals')));
  assert.ok(okDriver.executedSql.some((s) => s.includes('INSERT INTO live_gift_outbox')));
  assert.ok(okDriver.executedSql.some((s) => s.startsWith('COMMIT')));

  // 2. Failure on outbox insert rolls back gift tx + creator earnings completely (0 committed writes)
  const failDriver = createInstrumentedPgDriver({ failOnSqlSubstring: 'INSERT INTO live_gift_outbox' });
  const repoFail = new repoMod.LiveGiftsRepository(undefined, failDriver.pool);
  await assert.rejects(
    () =>
      repoFail.confirmGiftTransaction({
        createIfMissing: {
          liveId: 'live_tx_fail',
          senderUserId: 'sup_1',
          senderDisplayName: 'Supporter 1',
          creatorUserId: 'creator_1',
          creatorDisplayName: 'Creator 1',
          senderSolanaAddress: '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin',
          recipientSolanaAddress: '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4',
          giftId: 'jap_blossom',
          giftName: 'Jap Blossom',
          quantity: 1,
          unitPriceJap: 10,
          totalPriceJap: 10,
          totalJapRaw: '10000000',
          decimals: 6,
          platformFeeBps: 0,
          platformFeeRaw: '0',
          creatorNetRaw: '10000000',
          mintOrContractAddress: 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz',
          idempotencyKey: 'idem_atom_fail',
          battleId: null,
          replayHighlight: false,
        },
        transactionSignature: sigFail,
        confirmedAt: new Date().toISOString(),
        gift: blossom,
        buildRealtimeEvent: (tx) => ({
          eventId: `evt_${tx.id}`,
          liveId: tx.liveId,
          transactionId: tx.id,
          giftId: tx.giftId,
          giftName: tx.giftName,
          quantity: tx.quantity,
          totalPriceJap: tx.totalPriceJap,
          senderUserId: tx.senderUserId,
          senderDisplayName: tx.senderDisplayName,
          creatorUserId: tx.creatorUserId,
          creatorDisplayName: tx.creatorDisplayName,
          celebrationType: blossom.celebrationType,
          durationMs: blossom.durationMs,
          elephantClubAwarded: false,
          transactionSignature: sigFail,
          serverTimestamp: tx.confirmedAt,
          serverSignature: 'hmac_test_sig',
        }),
      }),
    /Simulated DB error/,
  );

  assert.equal(failDriver.committedSnapshots.txsById.size, 0);
  assert.equal(failDriver.committedSnapshots.earningsCount, 0);
  assert.equal(failDriver.committedSnapshots.outboxRows.size, 0);
  assert.ok(failDriver.executedSql.some((s) => s.startsWith('ROLLBACK')));
});

test('PG SQLSTATE 23505 unique constraint violation on concurrent duplicate signature triggers ConflictException & rollback', async () => {
  const blossom = typesMod.INITIAL_LIVE_GIFT_CATALOG.find((g) => g.giftId === 'jap_blossom');
  const dupDriver = createInstrumentedPgDriver({ simulate23505OnInsert: true });
  const repoDup = new repoMod.LiveGiftsRepository(undefined, dupDriver.pool);

  await assert.rejects(
    () =>
      repoDup.confirmGiftTransaction({
        createIfMissing: {
          liveId: 'live_race',
          senderUserId: 'sup_race',
          senderDisplayName: 'RaceUser',
          creatorUserId: 'creator_race',
          creatorDisplayName: 'RaceCreator',
          senderSolanaAddress: '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin',
          recipientSolanaAddress: '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4',
          giftId: 'jap_blossom',
          giftName: 'Jap Blossom',
          quantity: 1,
          unitPriceJap: 10,
          totalPriceJap: 10,
          totalJapRaw: '10000000',
          decimals: 6,
          platformFeeBps: 0,
          platformFeeRaw: '0',
          creatorNetRaw: '10000000',
          mintOrContractAddress: 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz',
          idempotencyKey: 'idem_race_new',
          battleId: null,
          replayHighlight: false,
        },
        transactionSignature: 'R'.repeat(86),
        confirmedAt: new Date().toISOString(),
        gift: blossom,
      }),
    /Duplicate transactionSignature rejected/,
  );

  assert.ok(dupDriver.executedSql.some((s) => s.startsWith('ROLLBACK')));
  assert.equal(dupDriver.committedSnapshots.earningsCount, 0);
});

test('Outbox worker handles retry backoff, dead-lettering, duplicate suppression, and restart recovery', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  const worker1 = new workerMod.LiveGiftOutboxWorker(repo);
  const blossom = typesMod.INITIAL_LIVE_GIFT_CATALOG.find((g) => g.giftId === 'jap_blossom');
  const sig = 'O'.repeat(86);

  // Commit gift + pending outbox row (simulating backend crash before worker runs)
  const confirmed = await repo.confirmGiftTransaction({
    createIfMissing: {
      liveId: 'live_outbox',
      senderUserId: 'sup_ob',
      senderDisplayName: 'OutboxFan',
      creatorUserId: 'creator_ob',
      creatorDisplayName: 'OutboxCreator',
      senderSolanaAddress: '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin',
      recipientSolanaAddress: '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4',
      giftId: 'jap_blossom',
      giftName: 'Jap Blossom',
      quantity: 1,
      unitPriceJap: 10,
      totalPriceJap: 10,
      totalJapRaw: '10000000',
      decimals: 6,
      platformFeeBps: 0,
      platformFeeRaw: '0',
      creatorNetRaw: '10000000',
      mintOrContractAddress: 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz',
      idempotencyKey: 'idem_outbox_1',
      battleId: null,
      replayHighlight: false,
    },
    transactionSignature: sig,
    confirmedAt: new Date().toISOString(),
    gift: blossom,
    buildRealtimeEvent: (tx) => ({
      eventId: `evt_${tx.id}`,
      liveId: tx.liveId,
      transactionId: tx.id,
      giftId: tx.giftId,
      giftName: tx.giftName,
      quantity: tx.quantity,
      totalPriceJap: tx.totalPriceJap,
      senderUserId: tx.senderUserId,
      senderDisplayName: tx.senderDisplayName,
      creatorUserId: tx.creatorUserId,
      creatorDisplayName: tx.creatorDisplayName,
      celebrationType: blossom.celebrationType,
      durationMs: blossom.durationMs,
      elephantClubAwarded: false,
      transactionSignature: sig,
      serverTimestamp: tx.confirmedAt,
      serverSignature: 'hmac_outbox_sig',
    }),
  });
  assert.equal((await repo.listOutboxStatusSummary()).pending, 1);

  // First attempt fails -> queued back as PENDING with error recorded & attempts = 1
  worker1.registerTransportHandler(() => {
    throw new Error('Transient SSE broker timeout');
  });
  const firstRun = await worker1.processPendingBatch(10);
  assert.equal(firstRun.claimed, 1);
  assert.equal(firstRun.failed, 1);
  assert.equal((await repo.listOutboxStatusSummary()).pending, 1);

  // Make nextAttemptAt immediately due to simulate backoff elapsed & restart with fresh worker2
  for (const row of repo.fallback.outbox.values()) {
    row.nextAttemptAt = new Date(Date.now() - 1000).toISOString();
  }

  const workerRestarted = new workerMod.LiveGiftOutboxWorker(repo);
  const deliveredEvents = [];
  workerRestarted.verifiedEvents$.subscribe((e) => deliveredEvents.push(e));
  const secondRun = await workerRestarted.processPendingBatch(10);
  assert.equal(secondRun.delivered, 1);
  assert.equal(deliveredEvents.length, 1);
  assert.equal(deliveredEvents[0].transactionId, confirmed.record.id);
  assert.equal((await repo.listOutboxStatusSummary()).delivered, 1);

  // Subsequent batch claims 0 rows (no duplicate broadcast)
  const thirdRun = await workerRestarted.processPendingBatch(10);
  assert.equal(thirdRun.claimed, 0);
  assert.equal(deliveredEvents.length, 1);
});

test('Creator wallet registration persists in PostgreSQL driver, prevents duplicates/conflicts, and survives restart', async () => {
  const driver = createInstrumentedPgDriver();
  const CREATOR_SOL_1 = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
  const CREATOR_SOL_2 = '7AyX49YBLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK';

  // Pre-seed existing EVM-only creator wallet row to verify non-destructive Solana update
  driver.committedSnapshots.creatorWallets.set('creator_evm_first', {
    user_id: 'creator_evm_first',
    solana_address: null,
    ethereum_address: '0x3c69d9f4E22d4C2D51817075C12229fbFE7B78f8',
  });

  const repo1 = new repoMod.LiveGiftsRepository(undefined, driver.pool);
  const firstReg = await repo1.registerCreatorWallet('creator_sol_1', CREATOR_SOL_1);
  assert.equal(firstReg.created, true);

  // Idempotent repeat registration with identical creator & address succeeds with created=false
  const dupSame = await repo1.registerCreatorWallet('creator_sol_1', CREATOR_SOL_1);
  assert.equal(dupSame.created, false);

  // Overwriting existing Solana address or claiming another creator's wallet rejects cleanly
  await assert.rejects(
    () => repo1.registerCreatorWallet('creator_sol_1', CREATOR_SOL_2),
    /already has a registered Solana wallet/,
  );
  await assert.rejects(
    () => repo1.registerCreatorWallet('creator_intruder', CREATOR_SOL_1),
    /already registered to a different creator/,
  );

  // Updating EVM-only row preserves ethereum_address while setting solana_address
  await repo1.registerCreatorWallet('creator_evm_first', CREATOR_SOL_2);
  assert.equal(
    driver.committedSnapshots.creatorWallets.get('creator_evm_first').ethereum_address,
    '0x3c69d9f4E22d4C2D51817075C12229fbFE7B78f8',
  );

  // Restarted repository instance reads registered Solana wallet directly from PostgreSQL driver
  const repoRestarted = new repoMod.LiveGiftsRepository(undefined, driver.pool);
  assert.equal(await repoRestarted.getCreatorSolanaWallet('creator_sol_1'), CREATOR_SOL_1);
  assert.equal(await repoRestarted.getCreatorSolanaWallet('creator_evm_first'), CREATOR_SOL_2);
});

test('Production HMAC guard requires LIVE_GIFT_EVENT_HMAC_SECRET and outbox dead-letters tampered events', async () => {
  const prevEnv = process.env.NODE_ENV;
  const prevSecret = process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
  const driver = createInstrumentedPgDriver();

  try {
    process.env.NODE_ENV = 'production';
    delete process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
    const prodRepo = new repoMod.LiveGiftsRepository(undefined, driver.pool);
    const prodSolSvc = new solanaMod.SolanaJapService('https://rpc.example');
    assert.throws(
      () => new svcMod.LiveGiftsService(prodSolSvc, prodRepo),
      /LIVE_GIFT_EVENT_HMAC_SECRET is required in production/,
    );
  } finally {
    if (prevEnv === undefined) delete process.env.NODE_ENV;
    else process.env.NODE_ENV = prevEnv;
    if (prevSecret === undefined) delete process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
    else process.env.LIVE_GIFT_EVENT_HMAC_SECRET = prevSecret;
  }

  // Non-production outbox validator test: tampered HMAC payload is dead-lettered and NEVER emitted
  const repo = new repoMod.LiveGiftsRepository('');
  const worker = new workerMod.LiveGiftOutboxWorker(repo);
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example');
  const svc = new svcMod.LiveGiftsService(solSvc, repo, worker);
  const blossom = typesMod.INITIAL_LIVE_GIFT_CATALOG.find((g) => g.giftId === 'jap_blossom');

  const emitted = [];
  svc.verifiedEvents$.subscribe((e) => emitted.push(e));

  await repo.confirmGiftTransaction({
    createIfMissing: {
      liveId: 'live_tamper',
      senderUserId: 'sup_tamper',
      senderDisplayName: 'TamperCheck',
      creatorUserId: 'creator_tamper',
      creatorDisplayName: 'CreatorTamper',
      senderSolanaAddress: '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin',
      recipientSolanaAddress: '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4',
      giftId: 'jap_blossom',
      giftName: 'Jap Blossom',
      quantity: 1,
      unitPriceJap: 10,
      totalPriceJap: 10,
      totalJapRaw: '10000000',
      decimals: 6,
      platformFeeBps: 0,
      platformFeeRaw: '0',
      creatorNetRaw: '10000000',
      mintOrContractAddress: 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz',
      idempotencyKey: 'idem_tamper_1',
      battleId: null,
      replayHighlight: false,
    },
    transactionSignature: 'T'.repeat(86),
    confirmedAt: new Date().toISOString(),
    gift: blossom,
    buildRealtimeEvent: (tx) => ({
      eventId: `evt_${tx.id}`,
      liveId: tx.liveId,
      transactionId: tx.id,
      giftId: tx.giftId,
      giftName: tx.giftName,
      quantity: tx.quantity,
      totalPriceJap: tx.totalPriceJap,
      senderUserId: tx.senderUserId,
      senderDisplayName: tx.senderDisplayName,
      creatorUserId: tx.creatorUserId,
      creatorDisplayName: tx.creatorDisplayName,
      celebrationType: blossom.celebrationType,
      durationMs: blossom.durationMs,
      elephantClubAwarded: false,
      transactionSignature: 'T'.repeat(86),
      serverTimestamp: tx.confirmedAt,
      serverSignature: 'forged_or_tampered_signature',
    }),
  });

  const batch = await worker.processPendingBatch(10);
  assert.equal(batch.claimed, 1);
  assert.equal(batch.delivered, 0);
  assert.equal(batch.failed, 1);
  assert.equal(emitted.length, 0);
  assert.equal((await repo.listOutboxStatusSummary()).deadLetter, 1);
});

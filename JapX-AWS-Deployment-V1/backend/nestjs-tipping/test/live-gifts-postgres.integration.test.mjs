import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import ts from 'node:module';

/**
 * REAL POSTGRESQL INTEGRATION TEST SUITE (Milestone 3)
 * Executes sql/004_live_gifts.sql, sql/005_live_gifts_persistence_and_outbox.sql,
 * and sql/006_creator_wallets.sql inside an isolated PostgreSQL schema when
 * TEST_DATABASE_URL / STAGING_DATABASE_URL / DATABASE_URL and the `pg` driver are available.
 * Never uses in-memory Maps or mocked PG drivers.
 */

const projectRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const pgConn =
  (process.env.TEST_DATABASE_URL || process.env.STAGING_DATABASE_URL || process.env.DATABASE_URL || '').trim();

let pgModule = null;
try {
  pgModule = await import('pg');
} catch {
  pgModule = null;
}

const pgAvailable = Boolean(pgConn && pgModule && process.env.NODE_ENV !== 'production');
const skipReason = !pgModule
  ? 'BLOCKED: pg driver not installed in sandbox (node_modules absent).'
  : !pgConn
  ? 'BLOCKED: No TEST_DATABASE_URL / STAGING_DATABASE_URL / DATABASE_URL configured.'
  : process.env.NODE_ENV === 'production'
  ? 'BLOCKED: Refusing to run PostgreSQL integration tests with NODE_ENV=production.'
  : false;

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

  const PoolCtor = pgModule?.Pool ?? class Pool {};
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
    const Pool = __Pool;
    ${nestAndRxShim}
    ${transformed}
    return { ${exportNames.join(', ')} };
  `;

  const factory = new Function(
    'require',
    '__loadLocal',
    '__Pool',
    'process',
    'Buffer',
    'Uint8Array',
    wrapperCode,
  );
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    loadTsModule,
    PoolCtor,
    process,
    Buffer,
    Uint8Array,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

test(
  'Real PostgreSQL Live Gifts Suite: migrations 004+005+006, creator wallets, rollback, outbox lease/retry/DLQ, concurrency & restart recovery',
  { skip: skipReason },
  async () => {
    assert.ok(pgAvailable);
    const prevSecret = process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
    process.env.LIVE_GIFT_EVENT_HMAC_SECRET = 'staging_test_shared_hmac_secret_value_32b';

    const { Pool } = pgModule;
    const schemaName = `japx_gift_test_${crypto.randomUUID().replace(/-/g, '')}`;
    const adminPool = new Pool({ connectionString: pgConn });
    await adminPool.query(`CREATE SCHEMA ${schemaName}`);

    const schemaPool = new Pool({
      connectionString: pgConn,
      max: 12,
      options: `-c search_path=${schemaName},public`,
    });

    try {
      const versionRes = await schemaPool.query('SELECT version() AS ver, current_schema() AS sch');
      assert.ok(String(versionRes.rows[0].ver).includes('PostgreSQL'));
      assert.equal(versionRes.rows[0].sch, schemaName);

      const sql004 = fs.readFileSync(path.resolve(projectRoot, 'sql/004_live_gifts.sql'), 'utf8');
      const sql005 = fs.readFileSync(
        path.resolve(projectRoot, 'sql/005_live_gifts_persistence_and_outbox.sql'),
        'utf8',
      );
      const sql006 = fs.readFileSync(path.resolve(projectRoot, 'sql/006_creator_wallets.sql'), 'utf8');
      await schemaPool.query(sql004);
      await schemaPool.query(sql005);
      await schemaPool.query(sql006);

      const registryMod = loadTsModule('src/wallet/wallet-assets.registry.ts');
      const solanaMod = loadTsModule('src/solana/solana-jap.service.ts');
      const repoMod = loadTsModule('src/gifts/live-gifts.repository.ts');
      const workerMod = loadTsModule('src/gifts/live-gift-outbox.worker.ts');
      const svcMod = loadTsModule('src/gifts/live-gifts.service.ts');

      const SENDER_1 = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
      const SENDER_2 = '4Nd1mBQtrMJVYVfKf2PJy9NZUZdTAsp7D4xWLs4gDB4T';
      const CREATOR_1 = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
      const CREATOR_ALT = '7AyX49YBLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK';
      const destAta = solanaMod.deriveAssociatedTokenAddress(
        CREATOR_1,
        registryMod.SOLANA_JAP_MINT,
        registryMod.SOLANA_TOKEN_PROGRAM_ID,
      );

      const sigMap = new Map();
      const mockRpc = async (_url, method, params) => {
        if (method === 'getAccountInfo') {
          return {
            value: {
              owner: registryMod.SOLANA_TOKEN_PROGRAM_ID,
              data: { parsed: { type: 'mint', info: { decimals: 6, isInitialized: true, extensions: [] } } },
            },
          };
        }
        if (method === 'getTransaction') {
          const entry = sigMap.get(params[0]);
          if (!entry) return null;
          return {
            slot: 400001,
            blockTime: 1765009000,
            meta: { err: entry.failed ? { InstructionError: [0, 'Err'] } : null, innerInstructions: [] },
            transaction: {
              message: {
                instructions: [
                  {
                    programId: registryMod.SOLANA_TOKEN_PROGRAM_ID,
                    parsed: {
                      type: 'transferChecked',
                      info: {
                        mint: registryMod.SOLANA_JAP_MINT,
                        authority: entry.sender,
                        destination: destAta,
                        tokenAmount: { amount: entry.raw, decimals: 6 },
                      },
                    },
                  },
                ],
              },
            },
          };
        }
        return null;
      };

      const repo1 = new repoMod.LiveGiftsRepository(undefined, schemaPool);
      const worker1 = new workerMod.LiveGiftOutboxWorker(repo1);
      const solSvc = new solanaMod.SolanaJapService('https://rpc.example', mockRpc);
      const svc1 = new svcMod.LiveGiftsService(solSvc, repo1, worker1);

      // 1. Verify schema health & defaults across 004, 005, 006
      const schemaHealth = await repo1.verifyDatabaseSchemaAndIntegrity();
      assert.equal(schemaHealth.migration004Applied, true);
      assert.equal(schemaHealth.migration005Applied, true);
      assert.equal(schemaHealth.migration006Applied, true);
      assert.equal(schemaHealth.catalogCount, 15);
      assert.equal(schemaHealth.flowerPriceJap, 10);
      assert.equal(schemaHealth.elephantPriceJap, 500000);
      assert.equal(schemaHealth.fixedPricesProtected, true);
      const settings = await repo1.getSettings();
      assert.equal(settings.platformFeeBps, 0);
      assert.equal(settings.commissionApproved, false);

      // 2. Creator wallet persistence, duplicate idempotency, conflict protection, restart persistence
      const reg1 = await repo1.registerCreatorWallet('creator_pg', CREATOR_1);
      assert.equal(reg1.created, true);
      const regDupSame = await repo1.registerCreatorWallet('creator_pg', CREATOR_1);
      assert.equal(regDupSame.created, false);
      await assert.rejects(
        () => repo1.registerCreatorWallet('creator_pg', CREATOR_ALT),
        /already has a registered Solana wallet/,
      );
      await assert.rejects(
        () => repo1.registerCreatorWallet('other_creator', CREATOR_1),
        /already registered to a different creator/,
      );
      const repoWalletRestart = new repoMod.LiveGiftsRepository(undefined, schemaPool);
      assert.equal(await repoWalletRestart.getCreatorSolanaWallet('creator_pg'), CREATOR_1);

      // Prepare live goal + battle for rollback & confirmed tests
      await svc1.createGoal('creator_pg', 'live_pg_1', {
        title: 'PG Goal',
        goalType: 'JAP_TOTAL',
        targetAmount: 1000,
      });
      const battle = await svc1.createBattle('live_pg_1', {
        leftCreatorId: 'creator_pg',
        leftCreatorName: 'CreatorPG',
        rightCreatorId: 'creator_other',
        rightCreatorName: 'Other',
        durationSeconds: 300,
      });

      // 3. REAL POSTGRESQL ROLLBACK TEST via injected BEFORE INSERT trigger on live_gift_outbox
      await schemaPool.query(`
        CREATE OR REPLACE FUNCTION ${schemaName}.fail_outbox_insert()
        RETURNS TRIGGER AS $$
        BEGIN
          RAISE EXCEPTION 'Injected staging DB fault on live_gift_outbox';
        END;
        $$ LANGUAGE plpgsql;

        CREATE TRIGGER trg_inject_outbox_fail
        BEFORE INSERT ON live_gift_outbox
        FOR EACH ROW
        EXECUTE FUNCTION ${schemaName}.fail_outbox_insert();
      `);

      const sigRollback = 'Z'.repeat(86);
      sigMap.set(sigRollback, { sender: SENDER_1, raw: '500000000000' });

      await assert.rejects(
        () =>
          svc1.confirmGiftTransfer('sup_rollback', 'live_pg_1', {
            giftId: 'great_elephant',
            quantity: 1,
            creatorUserId: 'creator_pg',
            senderDisplayName: 'RollbackTester',
            senderSolanaAddress: SENDER_1,
            recipientSolanaAddress: CREATOR_1,
            assetId: 'sol_jap',
            assetSymbol: 'JAP',
            network: 'Solana',
            mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
            transactionSignature: sigRollback,
            idempotencyKey: 'idem_pg_rollback',
            battleId: battle.id,
          }),
        /Injected staging DB fault/,
      );

      // Verify ZERO partial records left across all 10 persistence domains
      const countsAfterRollback = await schemaPool.query(`
        SELECT
          (SELECT COUNT(*)::int FROM live_gift_transactions WHERE transaction_signature = $1 OR idempotency_key = 'idem_pg_rollback') AS tx_c,
          (SELECT COUNT(*)::int FROM creator_gift_earnings) AS earn_c,
          (SELECT COUNT(*)::int FROM creator_gift_balances) AS bal_c,
          (SELECT COUNT(*)::int FROM supporter_gift_totals) AS sup_c,
          (SELECT COUNT(*)::int FROM creator_gift_milestones) AS ms_c,
          (SELECT COUNT(*)::int FROM creator_elephant_club) AS ele_c,
          (SELECT COUNT(*)::int FROM live_gift_replay_highlights) AS rep_c,
          (SELECT COUNT(*)::int FROM live_gift_realtime_events) AS evt_c,
          (SELECT COUNT(*)::int FROM live_gift_outbox) AS ob_c,
          (SELECT current_amount::int FROM live_gift_goals WHERE live_id = 'live_pg_1' LIMIT 1) AS goal_amt,
          (SELECT left_score_jap::int FROM live_creator_battles WHERE id = $2) AS battle_score
      `, [sigRollback, battle.id]);
      const rb = countsAfterRollback.rows[0];
      assert.equal(rb.tx_c, 0);
      assert.equal(rb.earn_c, 0);
      assert.equal(rb.bal_c, 0);
      assert.equal(rb.sup_c, 0);
      assert.equal(rb.ms_c, 0);
      assert.equal(rb.ele_c, 0);
      assert.equal(rb.rep_c, 0);
      assert.equal(rb.evt_c, 0);
      assert.equal(rb.ob_c, 0);
      assert.equal(rb.goal_amt, 0);
      assert.equal(rb.battle_score, 0);

      // Remove injected fault trigger & confirm subsequent valid transactions succeed
      await schemaPool.query(`DROP TRIGGER trg_inject_outbox_fail ON live_gift_outbox;`);

      // Unconfirmed / failed transaction check: produces 0 earnings
      const sigFailed = 'F'.repeat(86);
      sigMap.set(sigFailed, { sender: SENDER_1, raw: '10000000', failed: true });
      await assert.rejects(
        () =>
          svc1.confirmGiftTransfer('sup_fail', 'live_pg_1', {
            giftId: 'jap_blossom',
            quantity: 1,
            creatorUserId: 'creator_pg',
            senderSolanaAddress: SENDER_1,
            recipientSolanaAddress: CREATOR_1,
            assetId: 'sol_jap',
            assetSymbol: 'JAP',
            network: 'Solana',
            mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
            transactionSignature: sigFailed,
            idempotencyKey: 'idem_pg_failed',
          }),
        /failed on-chain/,
      );

      // 4. CONCURRENT DUPLICATE + MULTIPLE SIMULTANEOUS SUPPORTERS (Flower 10 + Great Elephant 500,000 + Heart 1,000)
      const sigElephant = 'A'.repeat(86);
      const sigBlossom = 'B'.repeat(86);
      const sigHeart = 'C'.repeat(86);
      sigMap.set(sigElephant, { sender: SENDER_1, raw: '500000000000' });
      sigMap.set(sigBlossom, { sender: SENDER_2, raw: '10000000' });
      sigMap.set(sigHeart, { sender: SENDER_2, raw: '1000000000' });

      const [r1, r2, r3, r4] = await Promise.allSettled([
        svc1.confirmGiftTransfer('sup_pg_1', 'live_pg_1', {
          giftId: 'great_elephant',
          quantity: 1,
          creatorUserId: 'creator_pg',
          senderDisplayName: 'WhalePG',
          senderSolanaAddress: SENDER_1,
          recipientSolanaAddress: CREATOR_1,
          assetId: 'sol_jap',
          assetSymbol: 'JAP',
          network: 'Solana',
          mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
          transactionSignature: sigElephant,
          idempotencyKey: 'idem_pg_ele',
          battleId: battle.id,
        }),
        svc1.confirmGiftTransfer('sup_pg_dup_attacker', 'live_pg_1', {
          giftId: 'great_elephant',
          quantity: 1,
          creatorUserId: 'creator_pg',
          senderSolanaAddress: SENDER_1,
          recipientSolanaAddress: CREATOR_1,
          assetId: 'sol_jap',
          assetSymbol: 'JAP',
          network: 'Solana',
          mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
          transactionSignature: sigElephant,
          idempotencyKey: 'idem_pg_dup_diff_key',
          battleId: battle.id,
        }),
        svc1.confirmGiftTransfer('sup_pg_2', 'live_pg_1', {
          giftId: 'jap_blossom',
          quantity: 1,
          creatorUserId: 'creator_pg',
          senderDisplayName: 'FanPG',
          senderSolanaAddress: SENDER_2,
          recipientSolanaAddress: CREATOR_1,
          assetId: 'sol_jap',
          assetSymbol: 'JAP',
          network: 'Solana',
          mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
          transactionSignature: sigBlossom,
          idempotencyKey: 'idem_pg_blossom',
          battleId: battle.id,
        }),
        svc1.confirmGiftTransfer('sup_pg_2', 'live_pg_1', {
          giftId: 'heart_of_jap',
          quantity: 1,
          creatorUserId: 'creator_pg',
          senderDisplayName: 'FanPG',
          senderSolanaAddress: SENDER_2,
          recipientSolanaAddress: CREATOR_1,
          assetId: 'sol_jap',
          assetSymbol: 'JAP',
          network: 'Solana',
          mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
          transactionSignature: sigHeart,
          idempotencyKey: 'idem_pg_heart',
          battleId: battle.id,
        }),
      ]);

      assert.equal(r1.status, 'fulfilled');
      assert.equal(r2.status, 'rejected');
      assert.equal(r3.status, 'fulfilled');
      assert.equal(r4.status, 'fulfilled');

      // Validate HMAC event verification & tampered rejection against real PG
      assert.equal(await svc1.validateRealtimeEvent(r1.value.realtimeEvent), true);
      assert.equal(
        await svc1.validateRealtimeEvent({ ...r1.value.realtimeEvent, serverSignature: '0'.repeat(64) }),
        false,
      );

      // 5. OUTBOX LEASE ACQUISITION, COMPETING WORKERS, STALE LEASE RECOVERY, RETRY & DEAD-LETTER
      // Reset outbox rows to PENDING to test competing workers claiming simultaneously
      await schemaPool.query(
        `UPDATE live_gift_outbox SET status = 'PENDING', locked_by = NULL, locked_at = NULL, attempts = 0, next_attempt_at = NOW()`,
      );
      const repoA = new repoMod.LiveGiftsRepository(undefined, schemaPool);
      const repoB = new repoMod.LiveGiftsRepository(undefined, schemaPool);
      const workerA = new workerMod.LiveGiftOutboxWorker(repoA);
      const workerB = new workerMod.LiveGiftOutboxWorker(repoB);
      const deliveredByA = [];
      const deliveredByB = [];
      workerA.registerTransportHandler((e) => {
        deliveredByA.push(e.eventId);
      });
      workerB.registerTransportHandler((e) => {
        deliveredByB.push(e.eventId);
      });

      const [claimA, claimB] = await Promise.all([
        workerA.processPendingBatch(10),
        workerB.processPendingBatch(10),
      ]);
      assert.equal(claimA.delivered + claimB.delivered, 3);
      const allDeliveredIds = [...deliveredByA, ...deliveredByB];
      assert.equal(new Set(allDeliveredIds).size, 3);

      // Test stale lease recovery (worker crash) + retry backoff + dead-lettering
      await schemaPool.query(
        `UPDATE live_gift_outbox
         SET status = 'PROCESSING',
             locked_by = 'crashed_worker_pid_999',
             locked_at = NOW() - INTERVAL '45 seconds',
             attempts = 1,
             max_attempts = 2
         WHERE event_id = $1`,
        [r3.value.realtimeEvent.eventId],
      );
      const workerRecover = new workerMod.LiveGiftOutboxWorker(repoA);
      let failDelivery = true;
      workerRecover.registerTransportHandler(() => {
        if (failDelivery) throw new Error('Simulated SSE downstream outage');
      });
      // Reclaims stale lease -> attempts becomes 2 == max_attempts -> moves to DEAD_LETTER
      const dlqRun = await workerRecover.processPendingBatch(5);
      assert.equal(dlqRun.claimed, 1);
      assert.equal(dlqRun.failed, 1);
      const dlqRow = await schemaPool.query(
        `SELECT status, attempts, last_error FROM live_gift_outbox WHERE event_id = $1`,
        [r3.value.realtimeEvent.eventId],
      );
      assert.equal(dlqRow.rows[0].status, 'DEAD_LETTER');
      assert.equal(Number(dlqRow.rows[0].attempts), 2);
      assert.ok(String(dlqRow.rows[0].last_error).includes('Simulated SSE downstream outage'));

      // 6. BACKEND RESTART RECOVERY: fresh repository & service pointing ONLY to PostgreSQL
      const repoRestarted = new repoMod.LiveGiftsRepository(undefined, schemaPool);
      const dash = await repoRestarted.getCreatorDashboard('creator_pg');
      assert.equal(dash.totalGrossJap, 501010);
      assert.equal(dash.totalCreatorNetRaw, '501010000000');
      assert.equal(dash.totalPlatformFeeRaw, '0');
      assert.ok(dash.elephantClubBadge);
      const supHist = await repoRestarted.listSupporterGiftHistory('sup_pg_2');
      assert.equal(supHist.totals.lifetimeJap, 1010);
      assert.equal(supHist.totals.supporterRank, 'Jap Patron');
      const replays = await repoRestarted.getReplayHighlights('live_pg_1');
      assert.equal(replays.length, 2); // Great Elephant + Heart of Jap
      const goalsAfter = await repoRestarted.listGoalsForLive('live_pg_1');
      assert.equal(goalsAfter[0].status, 'COMPLETED');
      const battleAfter = await repoRestarted.getActiveBattleForLive('live_pg_1');
      assert.equal(battleAfter.leftScoreJap, 501010);
      const ledger = await repoRestarted.checkLedgerConsistency();
      assert.equal(ledger.consistent, true);
      assert.equal(ledger.confirmedTransactionsCount, 3);
    } finally {
      if (prevSecret === undefined) delete process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
      else process.env.LIVE_GIFT_EVENT_HMAC_SECRET = prevSecret;
      await schemaPool.end().catch(() => undefined);
      await adminPool.query(`DROP SCHEMA IF EXISTS ${schemaName} CASCADE`).catch(() => undefined);
      await adminPool.end().catch(() => undefined);
    }
  },
);

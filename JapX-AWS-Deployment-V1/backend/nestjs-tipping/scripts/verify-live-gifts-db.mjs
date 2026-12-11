#!/usr/bin/env node
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import ts from 'node:module';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const projectRoot = path.resolve(__dirname, '..');

function loadTsModule(relPath, cache = new Map()) {
  const fullPath = path.resolve(projectRoot, relPath);
  if (cache.has(fullPath)) return cache.get(fullPath);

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
    const UseGuards = () => () => {};
    const Controller = () => (target) => target;
    const Get = () => () => {};
    const Post = () => () => {};
    const Patch = () => () => {};
    const Sse = () => () => {};
    const Body = () => () => {};
    const Query = () => () => {};
    const Param = () => () => {};
    const Req = () => () => {};
    const Headers = () => () => {};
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
    const filter = () => () => {};
    const map = () => () => {};
  `;

  const transformed = stripped
    .replace(/^import .*from '@nestjs\/common';\s*$/gm, '')
    .replace(/^import .*from 'pg';\s*$/gm, '')
    .replace(/^import .*from 'rxjs';\s*$/gm, '')
    .replace(/^@Injectable\(\)\s*$/gm, '')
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

  const factory = new Function('require', '__loadLocal', 'process', 'Buffer', 'Uint8Array', wrapperCode);
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    (rel) => loadTsModule(rel, cache),
    process,
    Buffer,
    Uint8Array,
  );
  cache.set(fullPath, exportsObj);
  return exportsObj;
}

export async function runDatabaseVerification() {
  const checks = [];
  const addCheck = (id, name, status, detail) => {
    checks.push({ id, name, status, detail });
  };

  if (process.env.NODE_ENV === 'production') {
    addCheck(
      'db_env_guard',
      'Refuse running staging DB verification against production environment',
      'BLOCKED',
      'NODE_ENV=production detected; staging verification aborted to protect production DB.',
    );
    return {
      phase: 'PHASE_2_DATABASE_VERIFICATION',
      overallStatus: 'BLOCKED',
      checks,
    };
  }

  // 1. Verify SQL Migration 004_live_gifts.sql
  const sqlPath = path.resolve(projectRoot, 'sql/004_live_gifts.sql');
  const sqlExists = fs.existsSync(sqlPath);
  const sqlContent = sqlExists ? fs.readFileSync(sqlPath, 'utf8') : '';

  const requiredTables = [
    'live_gift_catalog',
    'live_gift_settings',
    'live_gift_transactions',
    'live_gift_goals',
    'live_creator_battles',
    'creator_elephant_club',
  ];
  const missingSqlTables = requiredTables.filter(
    (t) => !new RegExp(`CREATE\\s+TABLE\\s+IF\\s+NOT\\s+EXISTS\\s+${t}`, 'i').test(sqlContent),
  );
  const hasSigUniqueIndex = /CREATE\s+UNIQUE\s+INDEX\s+IF\s+NOT\s+EXISTS\s+uq_live_gift_tx_signature/i.test(
    sqlContent,
  );
  const hasNumeric78 = /total_jap_raw\s+NUMERIC\(78,\s*0\)/i.test(sqlContent) &&
    /creator_net_raw\s+NUMERIC\(78,\s*0\)/i.test(sqlContent);
  const hasSeedIds = [
    'jap_blossom',
    'golden_butterfly',
    'creator_crown',
    'rhythm_drum',
    'phoenix_flame',
    'heart_of_jap',
    'royal_lion',
    'japx_rocket',
    'ocean_voyager',
    'treasure_drop',
    'sky_emperor',
    'dragon_spirit',
    'tree_of_life',
    'galaxy_throne',
    'great_elephant',
  ].every((id) => sqlContent.includes(`'${id}'`));

  const sqlOk =
    sqlExists &&
    missingSqlTables.length === 0 &&
    hasSigUniqueIndex &&
    hasNumeric78 &&
    hasSeedIds &&
    sqlContent.includes("'jap_blossom', 'Jap Blossom', 'Starter', 'Common', 10, TRUE") &&
    sqlContent.includes("'great_elephant', 'THE GREAT ELEPHANT', 'Legendary', 'Grand Sovereign', 500000, TRUE");

  addCheck(
    'db_migration_004_sql',
    'Verify 004_live_gifts.sql schema, 15 gift seed rows, unique tx signature index, and NUMERIC(78,0)',
    sqlOk ? 'PASS' : 'FAIL',
    sqlOk
      ? 'All 6 tables, uq_live_gift_tx_signature, NUMERIC(78,0), and all 15 seed gifts verified in 004_live_gifts.sql.'
      : `Missing SQL elements: tables=[${missingSqlTables.join(', ')}] sigIndex=${hasSigUniqueIndex} seedIds=${hasSeedIds}`,
  );

  // 1b. Verify SQL Migration 005_live_gifts_persistence_and_outbox.sql
  const sql005Path = path.resolve(projectRoot, 'sql/005_live_gifts_persistence_and_outbox.sql');
  const sql005Exists = fs.existsSync(sql005Path);
  const sql005Content = sql005Exists ? fs.readFileSync(sql005Path, 'utf8') : '';
  const m005Tables = [
    'creator_gift_earnings',
    'creator_gift_balances',
    'supporter_gift_totals',
    'creator_gift_milestones',
    'live_gift_replay_highlights',
    'live_gift_realtime_events',
    'live_gift_outbox',
  ];
  const missing005Tables = m005Tables.filter(
    (t) => !new RegExp(`CREATE\\s+TABLE\\s+IF\\s+NOT\\s+EXISTS\\s+${t}`, 'i').test(sql005Content),
  );
  const hasOutboxPendingIdx = /CREATE\s+INDEX\s+IF\s+NOT\s+EXISTS\s+idx_live_gift_outbox_pending/i.test(
    sql005Content,
  );
  const sql005Ok = sql005Exists && missing005Tables.length === 0 && hasOutboxPendingIdx;
  addCheck(
    'db_migration_005_sql',
    'Verify 005_live_gifts_persistence_and_outbox.sql tables (earnings, balances, supporter totals, milestones, replays, realtime events, outbox) & indexes',
    sql005Ok ? 'PASS' : 'FAIL',
    sql005Ok
      ? 'All 7 Milestone 2 tables and outbox pending partial index verified in 005_live_gifts_persistence_and_outbox.sql.'
      : `Missing 005 SQL elements: tables=[${missing005Tables.join(', ')}] outboxIdx=${hasOutboxPendingIdx}`,
  );

  // 1c. Verify SQL Migration 006_creator_wallets.sql
  const sql006Path = path.resolve(projectRoot, 'sql/006_creator_wallets.sql');
  const sql006Exists = fs.existsSync(sql006Path);
  const sql006Content = sql006Exists ? fs.readFileSync(sql006Path, 'utf8') : '';
  const sql006Ok =
    sql006Exists &&
    /CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS\s+creator_wallets/i.test(sql006Content) &&
    /solana_address/i.test(sql006Content) &&
    /CREATE\s+INDEX\s+IF\s+NOT\s+EXISTS\s+idx_creator_wallets_solana/i.test(sql006Content);
  addCheck(
    'db_migration_006_sql',
    'Verify 006_creator_wallets.sql additive creator_wallets schema & idx_creator_wallets_solana',
    sql006Ok ? 'PASS' : 'FAIL',
    sql006Ok
      ? 'creator_wallets table & idx_creator_wallets_solana verified in 006_creator_wallets.sql.'
      : 'Missing or invalid 006_creator_wallets.sql.',
  );

  // 2. Verify repository invariants in isolated memory store
  const cache = new Map();
  const registryMod = loadTsModule('src/wallet/wallet-assets.registry.ts', cache);
  const solanaMod = loadTsModule('src/solana/solana-jap.service.ts', cache);
  const repoMod = loadTsModule('src/gifts/live-gifts.repository.ts', cache);
  const svcMod = loadTsModule('src/gifts/live-gifts.service.ts', cache);

  const SENDER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
  const CREATOR_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
  const destAta = solanaMod.deriveAssociatedTokenAddress(
    CREATOR_SOL,
    registryMod.SOLANA_JAP_MINT,
    registryMod.SOLANA_TOKEN_PROGRAM_ID,
  );
  const mockTransport = async (_url, method) => {
    if (method === 'getAccountInfo') {
      return {
        value: {
          owner: registryMod.SOLANA_TOKEN_PROGRAM_ID,
          data: {
            parsed: {
              type: 'mint',
              info: { decimals: 6, isInitialized: true, supply: '1000000000000000', extensions: [] },
            },
          },
        },
      };
    }
    if (method === 'getTransaction') {
      return {
        slot: 310000002,
        blockTime: 1765002000,
        meta: { err: null, innerInstructions: [] },
        transaction: {
          message: {
            instructions: [
              {
                programId: registryMod.SOLANA_TOKEN_PROGRAM_ID,
                parsed: {
                  type: 'transferChecked',
                  info: {
                    mint: registryMod.SOLANA_JAP_MINT,
                    authority: SENDER_SOL,
                    destination: destAta,
                    tokenAmount: { amount: '10000000', decimals: 6 },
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

  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_db_check', CREATOR_SOL);
  const solSvc = new solanaMod.SolanaJapService('http://127.0.0.1:0', mockTransport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  const catalogRes = await svc.getCatalog(true);
  const flower = catalogRes.items.find((g) => g.giftId === 'jap_blossom');
  const elephant = catalogRes.items.find((g) => g.giftId === 'great_elephant');

  const catalogPricesOk =
    catalogRes.items.length === 15 &&
    flower?.priceJap === 10 &&
    flower?.isFixedPrice === true &&
    elephant?.priceJap === 500000 &&
    elephant?.isFixedPrice === true;

  addCheck(
    'db_catalog_15_and_fixed_prices',
    'All 15 gifts exist, Flower = 10 JAP, Great Elephant = 500,000 JAP',
    catalogPricesOk ? 'PASS' : 'FAIL',
    `count=${catalogRes.items.length}, flower=${flower?.priceJap}, elephant=${elephant?.priceJap}`,
  );

  // Fixed gift prices cannot be edited
  let fixedPricesImmutable = true;
  try {
    await svc.updateCatalogItem('jap_blossom', { priceJap: 99 });
    fixedPricesImmutable = false;
  } catch {
    // expected
  }
  try {
    await svc.updateCatalogItem('great_elephant', { priceJap: 999999 });
    fixedPricesImmutable = false;
  } catch {
    // expected
  }
  addCheck(
    'db_fixed_prices_immutable',
    'Fixed gift prices (Jap Blossom & Great Elephant) cannot be edited',
    fixedPricesImmutable ? 'PASS' : 'FAIL',
    fixedPricesImmutable ? 'Fixed price mutation rejected for both gifts.' : 'Fixed price edit was allowed!',
  );

  // Disabled gifts cannot be sent
  await svc.updateCatalogItem('golden_butterfly', { enabled: false });
  let disabledRejected = false;
  try {
    await svc.createPendingGiftIntent('sender_db', 'live_db', {
      giftId: 'golden_butterfly',
      quantity: 1,
      creatorUserId: 'creator_db_check',
      senderSolanaAddress: SENDER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    });
  } catch {
    disabledRejected = true;
  }
  addCheck(
    'db_disabled_gifts_rejected',
    'Disabled gifts cannot be sent',
    disabledRejected ? 'PASS' : 'FAIL',
    disabledRejected ? 'Disabled gift blocked at intent creation.' : 'Disabled gift was permitted!',
  );

  // Signature uniqueness constraint + ledger consistency
  const sig = 'D'.repeat(86);
  await svc.confirmGiftTransfer('sender_db', 'live_db', {
    giftId: 'jap_blossom',
    quantity: 1,
    creatorUserId: 'creator_db_check',
    senderSolanaAddress: SENDER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    expectedAmountRaw: '10000000',
    expectedDecimals: 6,
    transactionSignature: sig,
    idempotencyKey: 'db_verify_idem_1',
  });

  let duplicateRejected = false;
  try {
    await svc.confirmGiftTransfer('sender_db', 'live_db', {
      giftId: 'jap_blossom',
      quantity: 1,
      creatorUserId: 'creator_db_check',
      senderSolanaAddress: SENDER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
      expectedAmountRaw: '10000000',
      expectedDecimals: 6,
      transactionSignature: sig,
      idempotencyKey: 'db_verify_idem_2_replay',
    });
  } catch {
    duplicateRejected = true;
  }

  const ledgerCheck = await repo.checkLedgerConsistency();
  const dash = await svc.getCreatorDashboard('creator_db_check');
  const ledgerConsistent =
    duplicateRejected &&
    ledgerCheck.consistent &&
    ledgerCheck.totalGrossRaw === dash.totalGrossRaw &&
    ledgerCheck.totalCreatorNetRaw === dash.totalCreatorNetRaw;

  addCheck(
    'db_signature_uniqueness_and_ledger_consistency',
    'Unique signature constraint & creator earnings ledger consistency',
    ledgerConsistent ? 'PASS' : 'FAIL',
    `duplicateRejected=${duplicateRejected}, consistent=${ledgerCheck.consistent}, totalCreatorNetRaw=${dash.totalCreatorNetRaw}`,
  );

  // 3. Optional live staging PostgreSQL check when STAGING_DATABASE_URL / DATABASE_URL is configured
  const stagingConn = process.env.STAGING_DATABASE_URL || process.env.DATABASE_URL || '';
  if (!stagingConn.trim()) {
    addCheck(
      'db_live_staging_postgres',
      'Live staging PostgreSQL migration & seeded data verification',
      'BLOCKED',
      'No STAGING_DATABASE_URL or DATABASE_URL configured in sandbox environment; live PostgreSQL verification skipped without modifying production DBs.',
    );
  } else {
    try {
      const pg = await import('pg');
      const liveRepo = new repoMod.LiveGiftsRepository(stagingConn);
      const schemaHealth = await liveRepo.verifyDatabaseSchemaAndIntegrity();
      const liveLedger = await liveRepo.checkLedgerConsistency();
      await liveRepo.onModuleDestroy();

      const liveOk =
        schemaHealth.databaseConnected &&
        schemaHealth.migration004Applied &&
        schemaHealth.migration005Applied &&
        schemaHealth.catalogCount === 15 &&
        schemaHealth.flowerPriceJap === 10 &&
        schemaHealth.elephantPriceJap === 500000 &&
        schemaHealth.fixedPricesProtected &&
        schemaHealth.uniqueSignatureIndexPresent &&
        schemaHealth.outboxPendingIndexPresent &&
        liveLedger.consistent;

      addCheck(
        'db_live_staging_postgres',
        'Live staging PostgreSQL migration & seeded data verification',
        liveOk ? 'PASS' : 'FAIL',
        JSON.stringify({ schemaHealth, liveLedger }),
      );
      void pg;
    } catch (err) {
      addCheck(
        'db_live_staging_postgres',
        'Live staging PostgreSQL migration & seeded data verification',
        'FAIL',
        err instanceof Error ? err.message : 'Staging PostgreSQL verification failed.',
      );
    }
  }

  const hasFail = checks.some((c) => c.status === 'FAIL');
  const hasBlocked = checks.some((c) => c.status === 'BLOCKED');

  return {
    phase: 'PHASE_2_DATABASE_VERIFICATION',
    overallStatus: hasFail ? 'FAIL' : hasBlocked ? 'BLOCKED' : 'PASS',
    checks,
  };
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const report = await runDatabaseVerification();
  console.log(JSON.stringify(report, null, 2));
  if (report.overallStatus === 'FAIL') {
    process.exitCode = 1;
  }
}

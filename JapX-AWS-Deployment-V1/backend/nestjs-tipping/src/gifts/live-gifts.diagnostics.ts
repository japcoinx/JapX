import { EphemeralMemoryGiftStore } from './live-gifts.memory-fallback';
import { LIVE_GIFT_ALL_TABLES, LIVE_GIFT_MIGRATION_008_TABLES } from './live-gifts.mappers';
import { PgPoolLike } from './live-gifts.types';

export interface LedgerConsistencyReport {
  consistent: boolean;
  confirmedTransactionsCount: number;
  totalGrossRaw: string;
  totalCreatorNetRaw: string;
  totalPlatformFeeRaw: string;
  earningsRowsCount: number;
  realtimeEventsCount: number;
  outboxRowsCount: number;
  inconsistencies: string[];
}

export interface DatabaseSchemaHealthReport {
  databaseConfigured: boolean;
  databaseConnected: boolean;
  migration004Applied: boolean;
  migration005Applied: boolean;
  migration006Applied: boolean;
  migration008Applied: boolean;
  tablesFound: string[];
  missingTables: string[];
  uniqueSignatureIndexPresent: boolean;
  outboxPendingIndexPresent: boolean;
  catalogCount: number;
  enabledCatalogCount: number;
  flowerPriceJap: number | null;
  elephantPriceJap: number | null;
  fixedPricesProtected: boolean;
  error: string | null;
}

export async function runLedgerConsistencyCheck(
  pool: PgPoolLike | null,
  fallback: EphemeralMemoryGiftStore,
): Promise<LedgerConsistencyReport> {
  const inconsistencies: string[] = [];

  if (pool) {
    try {
      const txRes = await pool.query(
        `SELECT
           COUNT(*)::int AS confirmed_count,
           COALESCE(SUM(total_jap_raw), 0)::text AS gross_sum,
           COALESCE(SUM(creator_net_raw), 0)::text AS net_sum,
           COALESCE(SUM(platform_fee_raw), 0)::text AS fee_sum,
           COUNT(*) FILTER (WHERE total_jap_raw <> (platform_fee_raw + creator_net_raw))::int AS split_mismatches,
           COUNT(*) FILTER (WHERE platform_fee_bps = 0 AND platform_fee_raw <> 0)::int AS zero_bps_mismatches
         FROM live_gift_transactions
         WHERE status = 'CONFIRMED'`,
      );
      const txRow = txRes.rows[0] ?? {};
      const confirmedCount = Number(txRow.confirmed_count ?? 0);
      const splitMismatches = Number(txRow.split_mismatches ?? 0);
      const zeroBpsMismatches = Number(txRow.zero_bps_mismatches ?? 0);

      if (splitMismatches > 0) {
        inconsistencies.push(`PostgreSQL detected ${splitMismatches} split math mismatch(es).`);
      }
      if (zeroBpsMismatches > 0) {
        inconsistencies.push(`PostgreSQL detected ${zeroBpsMismatches} zero-bps fee mismatch(es).`);
      }

      const earnRes = await pool.query(
        `SELECT
           COUNT(*)::int AS earnings_count,
           COALESCE(SUM(creator_net_raw), 0)::text AS earnings_net_sum
         FROM creator_gift_earnings`,
      );
      const earnRow = earnRes.rows[0] ?? {};
      const earningsCount = Number(earnRow.earnings_count ?? 0);
      if (earningsCount !== confirmedCount) {
        inconsistencies.push(
          `creator_gift_earnings count (${earningsCount}) != confirmed transactions count (${confirmedCount}).`,
        );
      }
      if (String(earnRow.earnings_net_sum ?? '0') !== String(txRow.net_sum ?? '0')) {
        inconsistencies.push(
          `creator_gift_earnings net sum (${earnRow.earnings_net_sum}) != transactions net sum (${txRow.net_sum}).`,
        );
      }

      const balRes = await pool.query(
        `SELECT COALESCE(SUM(total_creator_net_raw), 0)::text AS bal_net_sum FROM creator_gift_balances`,
      );
      const balNetSum = String(balRes.rows[0]?.bal_net_sum ?? '0');
      if (balNetSum !== String(txRow.net_sum ?? '0')) {
        inconsistencies.push(
          `creator_gift_balances net sum (${balNetSum}) != transactions net sum (${txRow.net_sum}).`,
        );
      }

      const evtRes = await pool.query(
        `SELECT
           (SELECT COUNT(*)::int FROM live_gift_realtime_events) AS evt_count,
           (SELECT COUNT(*)::int FROM live_gift_outbox) AS outbox_count`,
      );
      const evtCount = Number(evtRes.rows[0]?.evt_count ?? 0);
      const outboxCount = Number(evtRes.rows[0]?.outbox_count ?? 0);

      if (evtCount < confirmedCount) {
        inconsistencies.push(
          `live_gift_realtime_events count (${evtCount}) < confirmed transactions (${confirmedCount}).`,
        );
      }
      if (outboxCount < evtCount) {
        inconsistencies.push(
          `live_gift_outbox count (${outboxCount}) < realtime events (${evtCount}).`,
        );
      }

      return {
        consistent: inconsistencies.length === 0,
        confirmedTransactionsCount: confirmedCount,
        totalGrossRaw: String(txRow.gross_sum ?? '0'),
        totalCreatorNetRaw: String(txRow.net_sum ?? '0'),
        totalPlatformFeeRaw: String(txRow.fee_sum ?? '0'),
        earningsRowsCount: earningsCount,
        realtimeEventsCount: evtCount,
        outboxRowsCount: outboxCount,
        inconsistencies,
      };
    } catch (err) {
      inconsistencies.push(
        `PostgreSQL ledger check error: ${err instanceof Error ? err.message : 'unknown error'}`,
      );
      return {
        consistent: false,
        confirmedTransactionsCount: 0,
        totalGrossRaw: '0',
        totalCreatorNetRaw: '0',
        totalPlatformFeeRaw: '0',
        earningsRowsCount: 0,
        realtimeEventsCount: 0,
        outboxRowsCount: 0,
        inconsistencies,
      };
    }
  }

  let totalGrossRaw = 0n;
  let totalCreatorNetRaw = 0n;
  let totalPlatformFeeRaw = 0n;
  const seenSigs = new Set<string>();
  const confirmed = [...fallback.transactions.values()].filter((t) => t.status === 'CONFIRMED');

  for (const tx of confirmed) {
    const gross = BigInt(tx.totalJapRaw);
    const fee = BigInt(tx.platformFeeRaw);
    const net = BigInt(tx.creatorNetRaw);

    if (gross !== fee + net) {
      inconsistencies.push(`tx ${tx.id}: gross(${gross}) != fee(${fee}) + net(${net})`);
    }
    if (tx.platformFeeBps === 0 && fee !== 0n) {
      inconsistencies.push(`tx ${tx.id}: platformFeeBps=0 but platformFeeRaw=${fee}`);
    }
    if (!tx.transactionSignature) {
      inconsistencies.push(`tx ${tx.id}: confirmed transaction missing signature`);
    } else if (seenSigs.has(tx.transactionSignature)) {
      inconsistencies.push(`duplicate confirmed signature detected: ${tx.transactionSignature}`);
    } else {
      seenSigs.add(tx.transactionSignature);
    }

    totalGrossRaw += gross;
    totalCreatorNetRaw += net;
    totalPlatformFeeRaw += fee;
  }

  if (fallback.earnings.size !== confirmed.length) {
    inconsistencies.push(
      `earnings rows (${fallback.earnings.size}) != confirmed tx (${confirmed.length})`,
    );
  }

  return {
    consistent: inconsistencies.length === 0,
    confirmedTransactionsCount: confirmed.length,
    totalGrossRaw: totalGrossRaw.toString(),
    totalCreatorNetRaw: totalCreatorNetRaw.toString(),
    totalPlatformFeeRaw: totalPlatformFeeRaw.toString(),
    earningsRowsCount: fallback.earnings.size,
    realtimeEventsCount: fallback.realtimeEvents.size,
    outboxRowsCount: fallback.outbox.size,
    inconsistencies,
  };
}

export async function runDatabaseSchemaHealthCheck(
  pool: PgPoolLike | null,
  fallback: EphemeralMemoryGiftStore,
): Promise<DatabaseSchemaHealthReport> {
  const migration004Tables = LIVE_GIFT_ALL_TABLES.slice(0, 6);
  const migration005Tables = LIVE_GIFT_ALL_TABLES.slice(6, 13);
  const migration006Tables = LIVE_GIFT_ALL_TABLES.slice(13);

  if (!pool) {
    const inMemCatalog = fallback.listCatalog(true);
    const flower = inMemCatalog.find((g) => g.giftId === 'jap_blossom');
    const elephant = inMemCatalog.find((g) => g.giftId === 'great_elephant');
    return {
      databaseConfigured: false,
      databaseConnected: false,
      migration004Applied: false,
      migration005Applied: false,
      migration006Applied: false,
      migration008Applied: false,
      tablesFound: [],
      missingTables: [...LIVE_GIFT_ALL_TABLES],
      uniqueSignatureIndexPresent: false,
      outboxPendingIndexPresent: false,
      catalogCount: inMemCatalog.length,
      enabledCatalogCount: inMemCatalog.filter((g) => g.enabled).length,
      flowerPriceJap: flower?.priceJap ?? null,
      elephantPriceJap: elephant?.priceJap ?? null,
      fixedPricesProtected:
        Boolean(flower?.isFixedPrice) &&
        flower?.priceJap === 10 &&
        Boolean(elephant?.isFixedPrice) &&
        elephant?.priceJap === 500000,
      error: 'DATABASE_URL not configured in environment.',
    };
  }

  try {
    await pool.query('SELECT 1');
    const allTablesToCheck = [...LIVE_GIFT_ALL_TABLES, ...LIVE_GIFT_MIGRATION_008_TABLES];
    const tablesRes = await pool.query(
      `SELECT table_name FROM information_schema.tables
       WHERE table_schema = current_schema() AND table_name = ANY($1::text[])`,
      [allTablesToCheck],
    );
    const tablesFound = tablesRes.rows.map((r) => String(r.table_name));
    const missingTables = LIVE_GIFT_ALL_TABLES.filter((t) => !tablesFound.includes(t));

    const idxRes = await pool.query(
      `SELECT indexname FROM pg_indexes
       WHERE schemaname = current_schema()
         AND indexname IN ('uq_live_gift_tx_signature', 'idx_live_gift_outbox_pending')`,
    );
    const idxNames = idxRes.rows.map((r) => String(r.indexname));
    const uniqueSignatureIndexPresent = idxNames.includes('uq_live_gift_tx_signature');
    const outboxPendingIndexPresent = idxNames.includes('idx_live_gift_outbox_pending');

    let catalogCount = 0;
    let enabledCatalogCount = 0;
    let flowerPriceJap: number | null = null;
    let elephantPriceJap: number | null = null;
    let fixedPricesProtected = false;

    if (tablesFound.includes('live_gift_catalog')) {
      const catRes = await pool.query(
        `SELECT gift_id, price_jap, is_fixed_price, enabled FROM live_gift_catalog`,
      );
      catalogCount = catRes.rows.length;
      enabledCatalogCount = catRes.rows.filter((r) => Boolean(r.enabled)).length;
      const flower = catRes.rows.find((r) => r.gift_id === 'jap_blossom');
      const elephant = catRes.rows.find((r) => r.gift_id === 'great_elephant');
      flowerPriceJap = flower ? Number(flower.price_jap) : null;
      elephantPriceJap = elephant ? Number(elephant.price_jap) : null;
      fixedPricesProtected =
        Boolean(flower?.is_fixed_price) &&
        flowerPriceJap === 10 &&
        Boolean(elephant?.is_fixed_price) &&
        elephantPriceJap === 500000;
    }

    const m004Ok =
      migration004Tables.every((t) => tablesFound.includes(t)) && uniqueSignatureIndexPresent;
    const m005Ok =
      migration005Tables.every((t) => tablesFound.includes(t)) && outboxPendingIndexPresent;
    const m006Ok = migration006Tables.every((t) => tablesFound.includes(t));
    const m008Ok = LIVE_GIFT_MIGRATION_008_TABLES.every((t) => tablesFound.includes(t));

    return {
      databaseConfigured: true,
      databaseConnected: true,
      migration004Applied: m004Ok,
      migration005Applied: m005Ok,
      migration006Applied: m006Ok,
      migration008Applied: m008Ok,
      tablesFound,
      missingTables,
      uniqueSignatureIndexPresent,
      outboxPendingIndexPresent,
      catalogCount,
      enabledCatalogCount,
      flowerPriceJap,
      elephantPriceJap,
      fixedPricesProtected,
      error: null,
    };
  } catch (err) {
    return {
      databaseConfigured: true,
      databaseConnected: false,
      migration004Applied: false,
      migration005Applied: false,
      migration006Applied: false,
      migration008Applied: false,
      tablesFound: [],
      missingTables: [...LIVE_GIFT_ALL_TABLES],
      uniqueSignatureIndexPresent: false,
      outboxPendingIndexPresent: false,
      catalogCount: 0,
      enabledCatalogCount: 0,
      flowerPriceJap: null,
      elephantPriceJap: null,
      fixedPricesProtected: false,
      error: err instanceof Error ? err.message : 'Database connection check failed.',
    };
  }
}

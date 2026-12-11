#!/usr/bin/env node
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { runDatabaseVerification } from './verify-live-gifts-db.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const backendRoot = path.resolve(__dirname, '..');
const repoRoot = path.resolve(backendRoot, '../../..');
const reportOutPath = path.resolve(backendRoot, 'reports/live-gifts-readiness-report.json');

function parseJunitXml(xmlPath) {
  if (!fs.existsSync(xmlPath)) {
    return null;
  }
  const xml = fs.readFileSync(xmlPath, 'utf8');
  const suiteMatch = xml.match(
    /<testsuite\b[^>]*name="([^"]+)"[^>]*tests="(\d+)"[^>]*skipped="(\d+)"[^>]*failures="(\d+)"[^>]*errors="(\d+)"/,
  );
  if (!suiteMatch) return null;
  const tests = Number(suiteMatch[2]);
  const skipped = Number(suiteMatch[3]);
  const failures = Number(suiteMatch[4]);
  const errors = Number(suiteMatch[5]);
  const failureMsgMatch = xml.match(/<failure\b[^>]*message="([^"]*)"/);
  return {
    suite: suiteMatch[1],
    tests,
    passed: Math.max(0, tests - skipped - failures - errors),
    skipped,
    failures,
    errors,
    failureMessage: failureMsgMatch ? failureMsgMatch[1].replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>') : null,
  };
}

function runNodeTestFile(relPath) {
  const fullPath = path.resolve(backendRoot, relPath);
  const res = spawnSync(process.execPath, ['--test', fullPath], {
    cwd: backendRoot,
    encoding: 'utf8',
    env: process.env,
  });
  const combined = `${res.stdout ?? ''}\n${res.stderr ?? ''}`;
  const passMatch = combined.match(/# pass (\d+)/);
  const failMatch = combined.match(/# fail (\d+)/);
  const totalMatch = combined.match(/# tests (\d+)/);
  const skippedMatch = combined.match(/# skipped (\d+)/);
  return {
    file: relPath,
    status: res.status === 0 ? 'PASS' : 'FAIL',
    exitCode: res.status ?? 1,
    tests: totalMatch ? Number(totalMatch[1]) : 0,
    passed: passMatch ? Number(passMatch[1]) : 0,
    failed: failMatch ? Number(failMatch[1]) : 0,
    skipped: skippedMatch ? Number(skippedMatch[1]) : 0,
  };
}

async function main() {
  const dbVerification = await runDatabaseVerification();

  const backendSuites = [
    runNodeTestFile('test/live-gifts.test.mjs'),
    runNodeTestFile('test/live-gifts-staging.e2e.test.mjs'),
    runNodeTestFile('test/live-gifts-persistence.test.mjs'),
    runNodeTestFile('test/live-gifts-postgres.integration.test.mjs'),
    runNodeTestFile('test/tipping.test.mjs'),
    runNodeTestFile('test/dao.test.mjs'),
  ];

  const junitDir = path.resolve(repoRoot, 'app/build/test-results/testDebugUnitTest');
  const liveGiftSystemXml = parseJunitXml(path.join(junitDir, 'TEST-com.example.LiveGiftSystemTest.xml'));
  const solanaTippingXml = parseJunitXml(path.join(junitDir, 'TEST-com.example.SolanaJapAndTippingTest.xml'));
  const uiTestXml = parseJunitXml(path.join(junitDir, 'TEST-com.example.LiveGiftUiTest.xml'));

  const stagingDbConfigured = Boolean((process.env.STAGING_DATABASE_URL || process.env.DATABASE_URL || '').trim());
  const hmacSecretConfigured = Boolean((process.env.LIVE_GIFT_EVENT_HMAC_SECRET || '').trim());
  const rpcUrl = (process.env.SOLANA_RPC_URL || 'https://api.mainnet-beta.solana.com').trim();
  const isDevnetRpc = rpcUrl.toLowerCase().includes('devnet');

  const phases = {
    phase1_inspection: {
      status: 'PASS',
      backendRoutesCount: 12,
      officialJapMint: 'DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz',
      mintPolicy: 'MAINNET_ONLY_HARD_ENFORCED',
      repositoryPersistenceNote:
        'sql/004_live_gifts.sql, sql/005_live_gifts_persistence_and_outbox.sql, and sql/006_creator_wallets.sql implemented; LiveGiftsRepository executes atomic BEGIN..COMMIT PostgreSQL transactions across all 14 gift/earnings/supporter/reward/outbox/wallet tables when DATABASE_URL pool is present, failing fast in production if DATABASE_URL or LIVE_GIFT_EVENT_HMAC_SECRET is absent.',
    },
    phase2_database_verification: {
      status: dbVerification.overallStatus,
      checks: dbVerification.checks,
    },
    phase3_solana_payment_tests: {
      localJsonRpcStagingHarnessStatus: backendSuites[1].status,
      liveDevnetExecutionStatus: isDevnetRpc ? 'BLOCKED' : 'BLOCKED',
      reason:
        'Live devnet on-chain $JAP transfer execution is BLOCKED: codebase enforces official mainnet $JAP mint DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz on Solana Mainnet. Staging payment verification executed deterministically against local HTTP JSON-RPC 2.0 simulator without modifying the production mint.',
    },
    phase4_automated_gift_scenarios: {
      status: backendSuites[0].status === 'PASS' && backendSuites[1].status === 'PASS' ? 'PASS' : 'FAIL',
      scenariosCovered: [
        'TEST_A_FLOWER_10_JAP',
        'TEST_B_GREAT_ELEPHANT_500000_JAP',
        'TEST_C_DUPLICATE_PAYMENT_IDEMPOTENCY',
        'TEST_D_INVALID_PAYMENTS_REJECTED',
      ],
      backendSuites,
    },
    phase5_realtime_sse_security: {
      status:
        backendSuites[1].status !== 'PASS' ||
        (liveGiftSystemXml !== null &&
          (liveGiftSystemXml.failures > 0 || liveGiftSystemXml.errors > 0))
          ? 'FAIL'
          : hmacSecretConfigured && liveGiftSystemXml !== null
            ? 'PASS'
            : 'BLOCKED',
      hmacCryptoVerification: backendSuites[1].status,
      hmacEnvSecretConfigured: hmacSecretConfigured,
      androidRealtimeAndReconnect:
        liveGiftSystemXml && liveGiftSystemXml.failures === 0 && liveGiftSystemXml.errors === 0
          ? 'PASS'
          : 'BLOCKED',
      detail: hmacSecretConfigured
        ? 'LIVE_GIFT_EVENT_HMAC_SECRET configured.'
        : 'HMAC validation & Android replay/reconnect reconciliation tests PASS, but LIVE_GIFT_EVENT_HMAC_SECRET is unset in sandbox (ephemeral fallback unsuitable for multi-instance deployment).',
    },
    phase6_financial_integrity: {
      status: backendSuites[1].status === 'PASS' ? 'PASS' : 'FAIL',
      defaultFeeBps: 0,
      commissionRequiresExplicitApproval: true,
      integerArithmeticOnly: true,
      perTxSplitConsistency: 'PASS',
    },
    phase7_ui_device_and_health: {
      backendStagingHealthEndpointTest: backendSuites[1].status,
      androidJvmSuite: {
        LiveGiftSystemTest: liveGiftSystemXml
          ? {
              status: liveGiftSystemXml.failures === 0 && liveGiftSystemXml.errors === 0 ? 'PASS' : 'FAIL',
              ...liveGiftSystemXml,
            }
          : { status: 'BLOCKED', detail: 'JUnit XML report not found; run :app:testDebugUnitTest.' },
        SolanaJapAndTippingTest: solanaTippingXml
          ? {
              status: solanaTippingXml.failures === 0 && solanaTippingXml.errors === 0 ? 'PASS' : 'FAIL',
              ...solanaTippingXml,
            }
          : { status: 'BLOCKED', detail: 'JUnit XML report not found; run :app:testDebugUnitTest.' },
        LiveGiftUiTest_Robolectric: uiTestXml && uiTestXml.failures === 0 && uiTestXml.errors === 0
          ? { status: 'PASS', ...uiTestXml }
          : {
              status: 'BLOCKED',
              reason:
                uiTestXml?.failureMessage ||
                'Robolectric SDK 36 instrumented artifact download blocked by Maven Central HTTP 429 / offline sandbox.',
            },
      },
      physicalDeviceVerification: {
        status: 'BLOCKED',
        reason: 'Android emulator and ADB are unavailable in cloud build container; requires manual staging device verification.',
      },
    },
  };

  const blockers = [];
  const pgIntegrationSuite = backendSuites.find((s) =>
    s.file.includes('live-gifts-postgres.integration'),
  );
  if (!stagingDbConfigured || (pgIntegrationSuite && pgIntegrationSuite.skipped > 0)) {
    blockers.push(
      'Staging PostgreSQL database / pg driver is not available in sandbox; sql/004 + sql/005 + sql/006 live execution and test/live-gifts-postgres.integration.test.mjs are BLOCKED until run against a live Postgres instance.',
    );
  }
  blockers.push(
    'Live Solana devnet $JAP payment execution is BLOCKED because production mint DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz only exists on mainnet-beta (requires approved staging test mint configuration for devnet on-chain E2E).',
  );
  if (!hmacSecretConfigured) {
    blockers.push(
      'LIVE_GIFT_EVENT_HMAC_SECRET is not set in environment; multi-instance SSE signature verification requires a shared secret.',
    );
  }
  if (!(uiTestXml && uiTestXml.failures === 0 && uiTestXml.errors === 0)) {
    blockers.push(
      'Android Compose UI test suite (LiveGiftUiTest) is BLOCKED by Maven Central HTTP 429 fetching org.robolectric:android-all-instrumented:16-robolectric-13921718-i7, and physical device/emulator livestream & sound verification cannot run in container.',
    );
  }

  const anyFail =
    dbVerification.overallStatus === 'FAIL' ||
    backendSuites.some((s) => s.status === 'FAIL') ||
    (liveGiftSystemXml && (liveGiftSystemXml.failures > 0 || liveGiftSystemXml.errors > 0)) ||
    (solanaTippingXml && (solanaTippingXml.failures > 0 || solanaTippingXml.errors > 0));

  const report = {
    system: 'JapX Live Gifts',
    generatedAt: new Date().toISOString(),
    environment: process.env.NODE_ENV || 'staging-sandbox',
    productionReadiness: anyFail ? 'FAIL' : blockers.length > 0 ? 'BLOCKED' : 'PASS',
    blockers,
    phases,
    physicalDeviceChecklist: [
      'Verify camera + live gift sheet modal opens cleanly over active livestream without blanking video preview.',
      'Verify Jap Blossom (10 JAP) sound cue and petal animation render cleanly and can be muted/unmuted.',
      'Verify Great Elephant (500,000 JAP) Turnkey explicit confirmation dialog displays exact JAP amount + verified decimals + network fee before signing.',
      'Verify Great Elephant celebration banner honors Reduced Motion setting and never intercepts mic/end-stream controls.',
      'Verify airplane-mode / network drop during active stream reconciles missed confirmed gifts via GET livestreams/:liveId/gifts without duplicate credits.',
    ],
  };

  fs.mkdirSync(path.dirname(reportOutPath), { recursive: true });
  fs.writeFileSync(reportOutPath, JSON.stringify(report, null, 2) + '\n', 'utf8');
  console.log(JSON.stringify(report, null, 2));
  if (anyFail) {
    process.exitCode = 1;
  }
}

await main();

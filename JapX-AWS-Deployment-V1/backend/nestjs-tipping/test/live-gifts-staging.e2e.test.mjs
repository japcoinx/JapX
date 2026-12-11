import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import ts from 'node:module';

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
    .replace(/^\s*@(?:Injectable|Controller|UseGuards|Get|Post|Patch|Sse)\([^\n]*\)\s*$/gm, '')
    .replace(/@(?:Body|Query|Param|Req|Headers)\([^\n)]*\)\s*/g, '')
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

  const factory = new Function('require', '__loadLocal', 'process', 'Buffer', 'Uint8Array', 'fetch', wrapperCode);
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    loadTsModule,
    process,
    Buffer,
    Uint8Array,
    globalThis.fetch,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

const registryMod = loadTsModule('src/wallet/wallet-assets.registry.ts');
const solanaMod = loadTsModule('src/solana/solana-jap.service.ts');
const repoMod = loadTsModule('src/gifts/live-gifts.repository.ts');
const svcMod = loadTsModule('src/gifts/live-gifts.service.ts');
const ctrlMod = loadTsModule('src/gifts/live-gifts.controller.ts');

const SUPPORTER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const CREATOR_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
const WRONG_CREATOR_SOL = '4Nd1mBQtrMJVYVfKf2PJy9NZUZdTAsp7D4xWLs4gDB4T';
const WRONG_MINT = 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v';

function makeSig(ch) {
  return ch.repeat(86);
}

/**
 * Local JSON-RPC 2.0 staging simulator for Solana SPL transfers.
 * Exercises real HTTP fetch() transport inside SolanaJapService without using production funds.
 */
async function withMockSolanaRpcServer(txRegistry, decimals = 6, fn) {
  const server = http.createServer((req, res) => {
    let rawBody = '';
    req.on('data', (chunk) => {
      rawBody += chunk;
    });
    req.on('end', () => {
      const payload = JSON.parse(rawBody || '{}');
      const { id, method, params } = payload;
      let result = null;

      if (method === 'getAccountInfo') {
        const mintAddr = params?.[0];
        if (mintAddr === registryMod.SOLANA_JAP_MINT) {
          result = {
            value: {
              owner: registryMod.SOLANA_TOKEN_PROGRAM_ID,
              data: {
                parsed: {
                  type: 'mint',
                  info: {
                    decimals,
                    isInitialized: true,
                    supply: '1000000000000000',
                    mintAuthority: null,
                    freezeAuthority: null,
                    extensions: [],
                  },
                },
              },
            },
          };
        } else {
          result = { value: null };
        }
      } else if (method === 'getTransaction') {
        const sig = params?.[0];
        const entry = txRegistry.get(sig);
        if (!entry) {
          result = null;
        } else {
          const destAta = solanaMod.deriveAssociatedTokenAddress(
            entry.recipientOwner,
            entry.mint,
            registryMod.SOLANA_TOKEN_PROGRAM_ID,
          );
          result = {
            slot: entry.slot ?? 320001001,
            blockTime: entry.blockTime ?? 1765005000,
            meta: {
              err: entry.failed ? { InstructionError: [0, 'InsufficientFunds'] } : null,
              innerInstructions: [],
            },
            transaction: {
              message: {
                instructions: [
                  {
                    programId: registryMod.SOLANA_TOKEN_PROGRAM_ID,
                    parsed: {
                      type: 'transferChecked',
                      info: {
                        mint: entry.mint,
                        authority: entry.senderOwner ?? SUPPORTER_SOL,
                        destination: destAta,
                        tokenAmount: {
                          amount: entry.amountRaw,
                          decimals: entry.decimals ?? decimals,
                        },
                      },
                    },
                  },
                ],
              },
            },
          };
        }
      }

      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ jsonrpc: '2.0', id, result }));
    });
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const addr = server.address();
  const rpcUrl = `http://127.0.0.1:${addr.port}`;
  try {
    await fn(rpcUrl);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

test('PHASE 4 — TEST A (FLOWER): 10 JAP Flower creates 1 ledger entry, 1 earnings credit, 1 signed SSE event, and +10 JAP leaderboard', async () => {
  const sigFlower = makeSig('F');
  const txMap = new Map([
    [
      sigFlower,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '10000000', // 10 JAP * 10^6 decimals
        decimals: 6,
      },
    ],
  ]);

  await withMockSolanaRpcServer(txMap, 6, async (rpcUrl) => {
    const repo = new repoMod.LiveGiftsRepository('');
    await repo.registerCreatorWallet('creator_stage', CREATOR_SOL);
    const solSvc = new solanaMod.SolanaJapService(rpcUrl);
    const svc = new svcMod.LiveGiftsService(solSvc, repo);
    const ctrl = new ctrlMod.LiveGiftsController(svc);

    const emittedEvents = [];
    svc.verifiedEvents$.subscribe((e) => emittedEvents.push(e));

    // Step 1: Pending intent -> 0 earnings, 0 SSE events
    const intentRes = await ctrl.createPendingIntent(
      'live_stage_1',
      { user: { userId: 'supporter_stage' } },
      undefined,
      {
        giftId: 'jap_blossom',
        quantity: 1,
        creatorUserId: 'creator_stage',
        creatorDisplayName: 'StageCreator',
        senderDisplayName: 'StageSupporter',
        senderSolanaAddress: SUPPORTER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        idempotencyKey: 'stage_flower_idem_1',
      },
    );
    assert.equal(intentRes.success, true);
    assert.equal(intentRes.data.intent.status, 'PENDING');
    assert.equal(emittedEvents.length, 0);

    // Step 2: Confirm on-chain via mock Solana HTTP JSON-RPC server
    const confirmRes = await ctrl.confirmGift(
      'live_stage_1',
      { user: { userId: 'supporter_stage' } },
      undefined,
      {
        intentId: intentRes.data.intent.id,
        giftId: 'jap_blossom',
        quantity: 1,
        creatorUserId: 'creator_stage',
        creatorDisplayName: 'StageCreator',
        senderDisplayName: 'StageSupporter',
        senderSolanaAddress: SUPPORTER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        expectedAmountRaw: '10000000',
        expectedDecimals: 6,
        transactionSignature: sigFlower,
        idempotencyKey: 'stage_flower_idem_1',
      },
    );

    assert.equal(confirmRes.success, true);
    assert.equal(confirmRes.data.created, true);
    assert.equal(confirmRes.data.transaction.status, 'CONFIRMED');
    assert.equal(confirmRes.data.transaction.totalPriceJap, 10);
    assert.equal(confirmRes.data.transaction.totalJapRaw, '10000000');

    // Step 3: Verify 1 gift ledger entry, 1 creator earnings entry, 1 realtime event, +10 leaderboard
    const liveSummary = await ctrl.getLivestreamGifts('live_stage_1', 'creator_stage');
    assert.equal(liveSummary.data.gifts.length, 1);
    assert.equal(liveSummary.data.totalJap, 10);
    assert.equal(liveSummary.data.leaderboard[0].senderUserId, 'supporter_stage');
    assert.equal(liveSummary.data.leaderboard[0].totalJap, 10);

    const dashboard = await ctrl.getCreatorDashboard('creator_stage');
    assert.equal(dashboard.data.totalConfirmedGifts, 1);
    assert.equal(dashboard.data.totalGrossJap, 10);
    assert.equal(dashboard.data.totalCreatorNetRaw, '10000000');
    assert.equal(dashboard.data.totalPlatformFeeRaw, '0');

    assert.equal(emittedEvents.length, 1);
    assert.equal(await svc.validateRealtimeEvent(emittedEvents[0]), true);
  });
});

test('PHASE 4 — TEST B (GREAT ELEPHANT): 500,000 JAP awards Elephant Club, increments leaderboard, and emits celebration strictly AFTER confirmation', async () => {
  const sigElephant = makeSig('G');
  const txMap = new Map([
    [
      sigElephant,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '500000000000', // 500,000 * 10^6
        decimals: 6,
      },
    ],
  ]);

  await withMockSolanaRpcServer(txMap, 6, async (rpcUrl) => {
    const repo = new repoMod.LiveGiftsRepository('');
    await repo.registerCreatorWallet('creator_ele', CREATOR_SOL);
    const solSvc = new solanaMod.SolanaJapService(rpcUrl);
    const svc = new svcMod.LiveGiftsService(solSvc, repo);

    const emitted = [];
    svc.verifiedEvents$.subscribe((e) => emitted.push(e));

    const { intent } = await svc.createPendingGiftIntent('whale_stage', 'live_ele_stage', {
      giftId: 'great_elephant',
      quantity: 1,
      creatorUserId: 'creator_ele',
      creatorDisplayName: 'ElephantCreator',
      senderDisplayName: 'WhaleStage',
      senderSolanaAddress: SUPPORTER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    });

    // Strictly 0 celebration events while transaction is unconfirmed/pending
    assert.equal(intent.status, 'PENDING');
    assert.equal(emitted.length, 0);

    const confirmed = await svc.confirmGiftTransfer('whale_stage', 'live_ele_stage', {
      intentId: intent.id,
      giftId: 'great_elephant',
      quantity: 1,
      creatorUserId: 'creator_ele',
      creatorDisplayName: 'ElephantCreator',
      senderDisplayName: 'WhaleStage',
      senderSolanaAddress: SUPPORTER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
      expectedAmountRaw: '500000000000',
      expectedDecimals: 6,
      transactionSignature: sigElephant,
      idempotencyKey: intent.idempotencyKey,
    });

    assert.equal(confirmed.transaction.status, 'CONFIRMED');
    assert.equal(emitted.length, 1);
    assert.equal(emitted[0].celebrationType, 'GREAT_ELEPHANT_EXTRAVAGANZA');
    assert.equal(emitted[0].elephantClubAwarded, true);

    const summary = await svc.getLivestreamGiftSummary('live_ele_stage', 'creator_ele');
    assert.equal(summary.totalJap, 500000);
    assert.equal(summary.leaderboard[0].totalJap, 500000);
    assert.equal(summary.leaderboard[0].rank, 'Elephant Legend');
    assert.ok(summary.elephantClubBadge);

    const dash = await svc.getCreatorDashboard('creator_ele');
    assert.equal(dash.totalGrossRaw, '500000000000');
    assert.equal(dash.totalCreatorNetRaw, '500000000000');
    assert.ok(dash.elephantClubBadge);
  });
});

test('PHASE 4 — TEST C (DUPLICATE PAYMENT): submitting same signature twice produces 1 record, 1 credit, 1 leaderboard increment, no duplicate celebration', async () => {
  const sigDup = makeSig('H');
  const txMap = new Map([
    [
      sigDup,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '10000000',
        decimals: 6,
      },
    ],
  ]);

  await withMockSolanaRpcServer(txMap, 6, async (rpcUrl) => {
    const repo = new repoMod.LiveGiftsRepository('');
    await repo.registerCreatorWallet('creator_dup', CREATOR_SOL);
    const solSvc = new solanaMod.SolanaJapService(rpcUrl);
    const svc = new svcMod.LiveGiftsService(solSvc, repo);

    const emitted = [];
    svc.verifiedEvents$.subscribe((e) => emitted.push(e));

    const payload = {
      giftId: 'jap_blossom',
      quantity: 1,
      creatorUserId: 'creator_dup',
      senderSolanaAddress: SUPPORTER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
      expectedAmountRaw: '10000000',
      expectedDecimals: 6,
      transactionSignature: sigDup,
      idempotencyKey: 'dup_idem_same',
    };

    const first = await svc.confirmGiftTransfer('fan_dup', 'live_dup', payload);
    assert.equal(first.created, true);

    // Same idempotency key + signature
    const secondIdempotent = await svc.confirmGiftTransfer('fan_dup', 'live_dup', payload);
    assert.equal(secondIdempotent.created, false);

    // Different idempotency key + same signature -> 409 Conflict
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('fan_dup', 'live_dup', {
          ...payload,
          idempotencyKey: 'dup_idem_different',
        }),
      /Duplicate transactionSignature/,
    );

    const summary = await svc.getLivestreamGiftSummary('live_dup', 'creator_dup');
    const dash = await svc.getCreatorDashboard('creator_dup');
    assert.equal(summary.gifts.length, 1);
    assert.equal(dash.totalConfirmedGifts, 1);
    assert.equal(dash.totalGrossJap, 10);
    assert.equal(summary.leaderboard[0].totalJap, 10);
    assert.equal(emitted.length, 1);
  });
});

test('PHASE 4 — TEST D (INVALID PAYMENTS): wrong mint, wrong amount, failed tx, wrong creator, unconfirmed tx, replay -> 0 credit, 0 animation', async () => {
  const sigWrongMint = makeSig('M');
  const sigWrongAmount = makeSig('N');
  const sigFailedTx = makeSig('P');
  const sigWrongCreator = makeSig('Q');
  const sigUnconfirmed = makeSig('R');

  const txMap = new Map([
    [
      sigWrongMint,
      {
        mint: WRONG_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '10000000',
        decimals: 6,
      },
    ],
    [
      sigWrongAmount,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '1000', // underpaid
        decimals: 6,
      },
    ],
    [
      sigFailedTx,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '10000000',
        decimals: 6,
        failed: true,
      },
    ],
    [
      sigWrongCreator,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: WRONG_CREATOR_SOL,
        amountRaw: '10000000',
        decimals: 6,
      },
    ],
  ]);

  await withMockSolanaRpcServer(txMap, 6, async (rpcUrl) => {
    const repo = new repoMod.LiveGiftsRepository('');
    await repo.registerCreatorWallet('creator_inv', CREATOR_SOL);
    const solSvc = new solanaMod.SolanaJapService(rpcUrl);
    const svc = new svcMod.LiveGiftsService(solSvc, repo);

    const emitted = [];
    svc.verifiedEvents$.subscribe((e) => emitted.push(e));

    const base = {
      giftId: 'jap_blossom',
      quantity: 1,
      creatorUserId: 'creator_inv',
      senderSolanaAddress: SUPPORTER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    };

    // 1. Wrong mint in request payload & on-chain
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          mintOrContractAddress: WRONG_MINT,
          transactionSignature: sigWrongMint,
        }),
      /Invalid \$JAP mint address/,
    );
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          transactionSignature: sigWrongMint,
        }),
      /does not contain a matching verified SPL transfer/,
    );

    // 2. Incorrect amount on-chain
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          transactionSignature: sigWrongAmount,
        }),
      /does not contain a matching verified SPL transfer/,
    );

    // 3. Failed transaction on-chain (meta.err != null)
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          transactionSignature: sigFailedTx,
        }),
      /failed on-chain/,
    );

    // 4. Wrong creator address (both registered mismatch & wrong ATA on-chain)
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          recipientSolanaAddress: WRONG_CREATOR_SOL,
          transactionSignature: sigWrongCreator,
        }),
      /registered Solana wallet/,
    );
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          transactionSignature: sigWrongCreator,
        }),
      /does not contain a matching verified SPL transfer/,
    );

    // 5. Unconfirmed / missing transaction
    await assert.rejects(
      () =>
        svc.confirmGiftTransfer('bad_user', 'live_inv', {
          ...base,
          transactionSignature: sigUnconfirmed,
        }),
      /not found or not yet confirmed/,
    );

    // Verify zero creator credits, zero leaderboard entries, zero animations
    const dash = await svc.getCreatorDashboard('creator_inv');
    const summary = await svc.getLivestreamGiftSummary('live_inv', 'creator_inv');
    assert.equal(dash.totalConfirmedGifts, 0);
    assert.equal(dash.totalGrossJap, 0);
    assert.equal(dash.totalCreatorNetRaw, '0');
    assert.equal(summary.leaderboard.length, 0);
    assert.equal(emitted.length, 0);
  });
});

test('PHASE 5 & 6 — HMAC anti-spoofing, integer financial math (0 bps default + approved commission), and ledger consistency', async () => {
  const sig1 = makeSig('X');
  const sig2 = makeSig('Y');
  const txMap = new Map([
    [
      sig1,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '10000000000', // 10 JAP at 9 decimals
        decimals: 9,
      },
    ],
    [
      sig2,
      {
        mint: registryMod.SOLANA_JAP_MINT,
        senderOwner: SUPPORTER_SOL,
        recipientOwner: CREATOR_SOL,
        amountRaw: '500000000000000', // 500,000 JAP at 9 decimals
        decimals: 9,
      },
    ],
  ]);

  await withMockSolanaRpcServer(txMap, 9, async (rpcUrl) => {
    const repo = new repoMod.LiveGiftsRepository('');
    await repo.registerCreatorWallet('creator_fin', CREATOR_SOL);
    const solSvc = new solanaMod.SolanaJapService(rpcUrl);
    const svc = new svcMod.LiveGiftsService(solSvc, repo);

    // Default 0 bps & commissionApproved = false
    const initialSettings = await repo.getSettings();
    assert.equal(initialSettings.platformFeeBps, 0);
    assert.equal(initialSettings.commissionApproved, false);

    // Confirm 10 JAP at 0 bps -> 100% creator credit
    const res1 = await svc.confirmGiftTransfer('sup_1', 'live_fin', {
      giftId: 'jap_blossom',
      quantity: 1,
      creatorUserId: 'creator_fin',
      senderSolanaAddress: SUPPORTER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
      expectedAmountRaw: '10000000000',
      expectedDecimals: 9,
      transactionSignature: sig1,
    });
    assert.equal(res1.transaction.platformFeeBps, 0);
    assert.equal(res1.transaction.platformFeeRaw, '0');
    assert.equal(res1.transaction.creatorNetRaw, '10000000000');

    // Forged HMAC event rejected
    assert.equal(await svc.validateRealtimeEvent(res1.realtimeEvent), true);
    assert.equal(
      await svc.validateRealtimeEvent({
        ...res1.realtimeEvent,
        serverSignature: 'deadbeef'.repeat(8),
      }),
      false,
    );
    assert.equal(
      await svc.validateRealtimeEvent({
        ...res1.realtimeEvent,
        totalPriceJap: 500000,
      }),
      false,
    );

    // If platformFeeBps > 0 WITHOUT commissionApproved, effective split stays 0 bps
    await svc.updateCommissionSettings({
      platformFeeBps: 500,
      commissionApproved: false,
      adminUserId: 'admin_fin',
    });

    // Explicitly approve 5% (500 bps) commission and confirm Great Elephant
    await svc.updateCommissionSettings({
      platformFeeBps: 500,
      commissionApproved: true,
      adminUserId: 'admin_fin',
    });

    const res2 = await svc.confirmGiftTransfer('sup_2', 'live_fin', {
      giftId: 'great_elephant',
      quantity: 1,
      creatorUserId: 'creator_fin',
      senderSolanaAddress: SUPPORTER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      assetId: 'sol_jap',
      assetSymbol: 'JAP',
      network: 'Solana',
      mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
      expectedAmountRaw: '500000000000000',
      expectedDecimals: 9,
      transactionSignature: sig2,
    });
    // 5% of 500,000,000,000,000 = 25,000,000,000,000; creator net = 475,000,000,000,000
    assert.equal(res2.transaction.platformFeeBps, 500);
    assert.equal(res2.transaction.platformFeeRaw, '25000000000000');
    assert.equal(res2.transaction.creatorNetRaw, '475000000000000');

    const dash = await svc.getCreatorDashboard('creator_fin');
    assert.equal(dash.totalGrossRaw, '500010000000000');
    assert.equal(dash.totalPlatformFeeRaw, '25000000000000');
    assert.equal(dash.totalCreatorNetRaw, '475010000000000');

    const consistency = await repo.checkLedgerConsistency();
    assert.equal(consistency.consistent, true);
    assert.equal(consistency.inconsistencies.length, 0);
  });
});

test('PHASE 7 — Staging health endpoint verifies readiness without exposing secrets and forbids production access', async () => {
  await withMockSolanaRpcServer(new Map(), 6, async (rpcUrl) => {
    const prevEnv = process.env.NODE_ENV;
    const prevSecret = process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
    const prevRpc = process.env.SOLANA_RPC_URL;

    try {
      process.env.NODE_ENV = 'staging';
      process.env.LIVE_GIFT_EVENT_HMAC_SECRET = 'super-sensitive-staging-hmac-do-not-leak';
      process.env.SOLANA_RPC_URL = `${rpcUrl}?api-key=secret-rpc-token-123`;

      const repo = new repoMod.LiveGiftsRepository('');
      const solSvc = new solanaMod.SolanaJapService(rpcUrl);
      const svc = new svcMod.LiveGiftsService(solSvc, repo);
      const ctrl = new ctrlMod.LiveGiftsController(svc);

      const healthRes = await ctrl.getStagingHealth();
      assert.equal(healthRes.success, true);
      assert.equal(healthRes.data.catalog.totalCount, 15);
      assert.equal(healthRes.data.catalog.flowerPriceJap, 10);
      assert.equal(healthRes.data.catalog.elephantPriceJap, 500000);
      assert.equal(healthRes.data.solana.rpcReachable, true);
      assert.equal(healthRes.data.solana.mintVerified, true);
      assert.equal(healthRes.data.solana.decimals, 6);
      assert.equal(healthRes.data.hmac.configuredFromEnv, true);
      assert.equal(healthRes.data.ledger.consistent, true);

      // Verify zero leakage of secrets, API keys, or HMAC values
      const serialized = JSON.stringify(healthRes);
      assert.equal(serialized.includes('super-sensitive-staging-hmac-do-not-leak'), false);
      assert.equal(serialized.includes('secret-rpc-token-123'), false);

      // Verify production guard refuses access
      process.env.NODE_ENV = 'production';
      delete process.env.ALLOW_STAGING_DIAGNOSTICS;
      await assert.rejects(() => ctrl.getStagingHealth(), /disabled in production/);
    } finally {
      if (prevEnv === undefined) delete process.env.NODE_ENV;
      else process.env.NODE_ENV = prevEnv;
      if (prevSecret === undefined) delete process.env.LIVE_GIFT_EVENT_HMAC_SECRET;
      else process.env.LIVE_GIFT_EVENT_HMAC_SECRET = prevSecret;
      if (prevRpc === undefined) delete process.env.SOLANA_RPC_URL;
      else process.env.SOLANA_RPC_URL = prevRpc;
    }
  });
});

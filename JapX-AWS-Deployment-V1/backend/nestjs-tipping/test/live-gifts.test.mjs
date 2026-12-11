import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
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
      constructor() { this.subs = []; }
      asObservable() {
        const self = this;
        return {
          subscribe(fn) { self.subs.push(fn); return { unsubscribe() {} }; },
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
    loadTsModule,
    process,
    Buffer,
    Uint8Array,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

const registryMod = loadTsModule('src/wallet/wallet-assets.registry.ts');
const solanaMod = loadTsModule('src/solana/solana-jap.service.ts');
const typesMod = loadTsModule('src/gifts/live-gifts.types.ts');
const repoMod = loadTsModule('src/gifts/live-gifts.repository.ts');
const svcMod = loadTsModule('src/gifts/live-gifts.service.ts');

const SENDER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const CREATOR_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
const WRONG_CREATOR_SOL = '4Nd1mBQtrMJVYVfKf2PJy9NZUZdTAsp7D4xWLs4gDB4T';

function sigWithChar(ch) {
  return ch.repeat(86);
}

function createGiftRpcTransport({
  tokenProgram = registryMod.SOLANA_TOKEN_PROGRAM_ID,
  decimals = 6,
  extensions = [],
  txAmountRaw = '10000000',
  txMint = registryMod.SOLANA_JAP_MINT,
  txStatusOk = true,
  txMissing = false,
  recipientOwner = CREATOR_SOL,
} = {}) {
  const destAta = solanaMod.deriveAssociatedTokenAddress(
    recipientOwner,
    txMint,
    tokenProgram,
  );
  return async (_url, method) => {
    if (method === 'getAccountInfo') {
      return {
        value: {
          owner: tokenProgram,
          data: {
            parsed: {
              type: 'mint',
              info: {
                decimals,
                isInitialized: true,
                supply: '1000000000000000',
                mintAuthority: null,
                freezeAuthority: null,
                extensions,
              },
            },
          },
        },
      };
    }
    if (method === 'getTransaction') {
      if (txMissing) return null;
      return {
        slot: 310000001,
        blockTime: 1765001000,
        meta: { err: txStatusOk ? null : { InstructionError: [0, 'Custom'] }, innerInstructions: [] },
        transaction: {
          message: {
            instructions: [
              {
                programId: tokenProgram,
                parsed: {
                  type: 'transferChecked',
                  info: {
                    mint: txMint,
                    authority: SENDER_SOL,
                    destination: destAta,
                    tokenAmount: { amount: txAmountRaw, decimals },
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
}

test('Catalog includes all 15 gifts, fixed Blossom(10) & Elephant(500,000), and japUnitsToRaw never confuses JAP with lamports', () => {
  assert.equal(typesMod.INITIAL_LIVE_GIFT_CATALOG.length, 15);
  const blossom = typesMod.INITIAL_LIVE_GIFT_CATALOG.find((g) => g.giftId === 'jap_blossom');
  const elephant = typesMod.INITIAL_LIVE_GIFT_CATALOG.find((g) => g.giftId === 'great_elephant');
  assert.equal(blossom.priceJap, 10);
  assert.equal(blossom.isFixedPrice, true);
  assert.equal(elephant.priceJap, 500000);
  assert.equal(elephant.isFixedPrice, true);

  assert.equal(typesMod.japUnitsToRaw(10, 1, 6), 10000000n);
  assert.equal(typesMod.japUnitsToRaw(500000, 1, 6), 500000000000n);
  assert.equal(typesMod.japUnitsToRaw(500000, 1, 9), 500000000000000n);
});

test('Admin cannot alter fixed prices (Jap Blossom=10, Elephant=500000), but can configure other gifts and commission split', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', createGiftRpcTransport());
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  await assert.rejects(
    () => svc.updateCatalogItem('jap_blossom', { priceJap: 25 }),
    /fixed/,
  );
  await assert.rejects(
    () => svc.updateCatalogItem('great_elephant', { priceJap: 123456 }),
    /fixed/,
  );

  const updated = await svc.updateCatalogItem('golden_butterfly', { priceJap: 75 });
  assert.equal(updated.priceJap, 75);

  const initialSettings = await repo.getSettings();
  assert.equal(initialSettings.platformFeeBps, 0);
  assert.equal(initialSettings.commissionApproved, false);

  const split = await svc.updateCommissionSettings({
    platformFeeBps: 500,
    commissionApproved: true,
    adminUserId: 'admin_1',
  });
  assert.equal(split.platformFeeBps, 500);
  assert.equal(split.commissionApproved, true);
});

test('LiveGiftsService rejects wrong assets (USDC, SOL, ETH JAP), wrong mint, wrong Token-2022 extensions, and wrong recipient', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', createGiftRpcTransport());
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  // Reject USDC / ETH / SOL
  for (const bad of [
    { assetId: 'sol_usdc', assetSymbol: 'USDC', network: 'Solana', mint: 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v' },
    { assetId: 'sol_native', assetSymbol: 'SOL', network: 'Solana', mint: '' },
    { assetId: 'eth_jap', assetSymbol: 'JAP', network: 'Ethereum', mint: '0x372cefcddf87ddb5e1d5de8399a47afda2d8e189' },
    { assetId: 'sol_jap', assetSymbol: 'JAP', network: 'Solana', mint: 'So11111111111111111111111111111111111111112' },
  ]) {
    await assert.rejects(
      () =>
        svc.createPendingGiftIntent('sender_1', 'live_1', {
          giftId: 'jap_blossom',
          quantity: 1,
          creatorUserId: 'creator_1',
          senderSolanaAddress: SENDER_SOL,
          recipientSolanaAddress: CREATOR_SOL,
          assetId: bad.assetId,
          assetSymbol: bad.assetSymbol,
          network: bad.network,
          mintOrContractAddress: bad.mint,
        }),
      /(Solana \$JAP|official Solana \$JAP mint|Solana Mainnet)/,
    );
  }

  // Reject wrong recipient wallet vs registered creator wallet
  await assert.rejects(
    () =>
      svc.createPendingGiftIntent('sender_1', 'live_1', {
        giftId: 'jap_blossom',
        quantity: 1,
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: WRONG_CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
      }),
    /registered Solana wallet/,
  );

  // Reject Token-2022 nonTransferable mint
  const blockedSolSvc = new solanaMod.SolanaJapService(
    'https://rpc.example',
    createGiftRpcTransport({
      tokenProgram: registryMod.SOLANA_TOKEN_2022_PROGRAM_ID,
      extensions: [{ extension: 'nonTransferable' }],
    }),
  );
  const blockedGiftSvc = new svcMod.LiveGiftsService(blockedSolSvc, repo);
  await assert.rejects(
    () =>
      blockedGiftSvc.confirmGiftTransfer('sender_1', 'live_1', {
        giftId: 'jap_blossom',
        quantity: 1,
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        transactionSignature: sigWithChar('A'),
      }),
    /nonTransferable/,
  );
});

test('Pending and failed transactions NEVER credit creator earnings, goals, battles, or emit realtime events', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  const solSvc = new solanaMod.SolanaJapService(
    'https://rpc.example',
    createGiftRpcTransport({ txStatusOk: false }),
  );
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  let emittedCount = 0;
  svc.verifiedEvents$.subscribe(() => {
    emittedCount += 1;
  });

  await svc.createGoal('creator_1', 'live_goal_1', {
    title: 'Goal 1',
    goalType: 'JAP_TOTAL',
    targetAmount: 100,
  });

  const { intent } = await svc.createPendingGiftIntent('sender_1', 'live_goal_1', {
    giftId: 'jap_blossom',
    quantity: 1,
    creatorUserId: 'creator_1',
    senderSolanaAddress: SENDER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
  });
  assert.equal(intent.status, 'PENDING');
  assert.equal((await svc.getCreatorDashboard('creator_1')).totalGrossJap, 0);
  assert.equal(emittedCount, 0);

  // Confirm with failing on-chain transaction -> transitions to FAILED and credits 0
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer('sender_1', 'live_goal_1', {
        intentId: intent.id,
        giftId: 'jap_blossom',
        quantity: 1,
        creatorUserId: 'creator_1',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        transactionSignature: sigWithChar('B'),
      }),
    /failed on-chain/,
  );

  const failedTx = await repo.getTransactionById(intent.id);
  assert.equal(failedTx.status, 'FAILED');
  assert.equal((await svc.getCreatorDashboard('creator_1')).totalGrossJap, 0);
  const goals = await repo.listGoalsForLive('live_goal_1');
  assert.equal(goals[0].currentAmount, 0);
  assert.equal(emittedCount, 0);
});

test('Confirmed gift verifies on-chain amount, prevents duplicate signature replays, awards Elephant Club, and verifies HMAC events', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_2', CREATOR_SOL);

  // Great Elephant = 500,000 JAP = 500,000,000,000 raw units at 6 decimals
  const elephantTransport = createGiftRpcTransport({
    decimals: 6,
    txAmountRaw: '500000000000',
  });
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', elephantTransport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  const emitted = [];
  svc.verifiedEvents$.subscribe((e) => emitted.push(e));

  const battle = await svc.createBattle('live_ele', {
    leftCreatorId: 'creator_2',
    leftCreatorName: 'Creator Two',
    rightCreatorId: 'creator_rival',
    rightCreatorName: 'Rival',
    durationSeconds: 180,
  });

  // Wrong expectedAmountRaw fails
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer('whale_1', 'live_ele', {
        giftId: 'great_elephant',
        quantity: 1,
        creatorUserId: 'creator_2',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        expectedAmountRaw: '500000', // lamport confusion attempt
        expectedDecimals: 6,
        transactionSignature: sigWithChar('C'),
      }),
    /Gift amount mismatch/,
  );

  const sig = sigWithChar('E');
  const first = await svc.confirmGiftTransfer('whale_1', 'live_ele', {
    giftId: 'great_elephant',
    quantity: 1,
    creatorUserId: 'creator_2',
    creatorDisplayName: 'Creator Two',
    senderDisplayName: 'WhaleOne',
    senderSolanaAddress: SENDER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    expectedAmountRaw: '500000000000',
    expectedDecimals: 6,
    transactionSignature: sig,
    idempotencyKey: 'idem_ele_1',
    battleId: battle.id,
  });

  assert.equal(first.created, true);
  assert.equal(first.transaction.status, 'CONFIRMED');
  assert.equal(first.transaction.totalPriceJap, 500000);
  assert.equal(first.realtimeEvent.elephantClubAwarded, true);
  assert.equal(emitted.length, 1);

  // Realtime event anti-spoofing check
  assert.equal(await svc.validateRealtimeEvent(first.realtimeEvent), true);
  assert.equal(
    await svc.validateRealtimeEvent({ ...first.realtimeEvent, totalPriceJap: 999999 }),
    false,
  );
  assert.equal(
    await svc.validateRealtimeEvent({ ...first.realtimeEvent, serverSignature: 'forged_sig' }),
    false,
  );

  // Idempotent retry returns same record & does NOT emit duplicate realtime event
  const idempotentRetry = await svc.confirmGiftTransfer('whale_1', 'live_ele', {
    giftId: 'great_elephant',
    quantity: 1,
    creatorUserId: 'creator_2',
    senderSolanaAddress: SENDER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    transactionSignature: sig,
    idempotencyKey: 'idem_ele_1',
  });
  assert.equal(idempotentRetry.created, false);
  assert.equal(emitted.length, 1);

  // Different idempotencyKey trying to replay same Solana tx signature -> 409 Conflict
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer('attacker', 'live_ele', {
        giftId: 'great_elephant',
        quantity: 1,
        creatorUserId: 'creator_2',
        senderSolanaAddress: SENDER_SOL,
        recipientSolanaAddress: CREATOR_SOL,
        assetId: 'sol_jap',
        assetSymbol: 'JAP',
        network: 'Solana',
        mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
        transactionSignature: sig,
        idempotencyKey: 'idem_replay_different_key',
      }),
    /Duplicate transactionSignature/,
  );

  // Creator dashboard reflects Elephant Club badge, Elephant Sovereign milestone, battle score, and exact total
  const dash = await svc.getCreatorDashboard('creator_2');
  assert.equal(dash.totalGrossJap, 500000);
  assert.equal(dash.totalCreatorNetRaw, '500000000000');
  assert.ok(dash.elephantClubBadge);
  assert.equal(dash.topSupporters[0].rank, 'Elephant Legend');
  const activeBattle = await repo.getActiveBattleForLive('live_ele');
  assert.equal(activeBattle.leftScoreJap, 500000);
});

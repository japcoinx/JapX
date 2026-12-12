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
      constructor(message, statusCode) {
        super(typeof message === 'string' ? message : (message?.message ?? 'Error'));
        this.statusCode = statusCode;
        this.response = typeof message === 'object' ? message : undefined;
      }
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
    .replace(/^\s*@Injectable\(\)\s*$/gm, '')
    .replace(/^\s*@Controller\(\)\s*$/gm, '')
    .replace(/^\s*@(?:UseGuards|Get|Post|Patch|Sse)\([^)]*\)\s*$/gm, '')
    .replace(/@(?:Param|Body|Query|Req|Headers)\([^)]*\)\s*/g, '')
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
const ctrlMod = loadTsModule('src/gifts/live-gifts.controller.ts');

const VIEWER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const CREATOR_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
const CREATOR_SECOND_SOL = '4Nd1mBQtrMJVYVfKf2PJy9NZUZdTAsp7D4xWLs4gDB4T';

function createCountingRpcTransport(recipientOwner = CREATOR_SOL, senderOwner = VIEWER_SOL) {
  let rpcCallCount = 0;
  const destAta = solanaMod.deriveAssociatedTokenAddress(
    recipientOwner,
    registryMod.SOLANA_JAP_MINT,
    registryMod.SOLANA_TOKEN_PROGRAM_ID,
  );

  const transport = async (_url, method) => {
    rpcCallCount += 1;
    if (method === 'getAccountInfo') {
      return {
        value: {
          owner: registryMod.SOLANA_TOKEN_PROGRAM_ID,
          data: {
            parsed: {
              type: 'mint',
              info: {
                decimals: 6,
                isInitialized: true,
                supply: '1000000000000',
                mintAuthority: null,
                freezeAuthority: null,
                extensions: [],
              },
            },
          },
        },
      };
    }
    if (method === 'getTransaction') {
      return {
        slot: 310000500,
        blockTime: 1765005000,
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
                    authority: senderOwner,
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

  return { transport, getRpcCount: () => rpcCallCount };
}

function makeGiftPayload(overrides = {}) {
  return {
    giftId: 'jap_blossom',
    quantity: 1,
    creatorUserId: 'creator_1',
    creatorDisplayName: 'CreatorOne',
    senderDisplayName: 'TestSender',
    senderSolanaAddress: VIEWER_SOL,
    recipientSolanaAddress: CREATOR_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    transactionSignature: 'S'.repeat(86),
    ...overrides,
  };
}

test('Creator cannot send gift to own JapX account on intent or confirm before RPC or ledger mutations', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  const { transport, getRpcCount } = createCountingRpcTransport();
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);
  const ctrl = new ctrlMod.LiveGiftsController(svc);

  await assert.rejects(
    () =>
      ctrl.createPendingIntent(
        'live_self_1',
        { headers: {}, user: { userId: 'creator_1', email: 'c1@japx.app' } },
        undefined,
        makeGiftPayload({ senderSolanaAddress: VIEWER_SOL, recipientSolanaAddress: CREATOR_SOL }),
      ),
    (err) => {
      assert.equal(err.code, typesMod.SELF_GIFT_NOT_ALLOWED);
      assert.match(err.message, /SELF_GIFT_NOT_ALLOWED/);
      return true;
    },
  );

  await assert.rejects(
    () =>
      ctrl.confirmGift(
        'live_self_1',
        { headers: {}, user: { userId: 'creator_1', email: 'c1@japx.app' } },
        undefined,
        makeGiftPayload({ senderSolanaAddress: VIEWER_SOL, recipientSolanaAddress: CREATOR_SOL }),
      ),
    (err) => err.code === typesMod.SELF_GIFT_NOT_ALLOWED && /SELF_GIFT_NOT_ALLOWED/.test(err.message),
  );

  assert.equal(getRpcCount(), 0);
  assert.equal((await svc.getCreatorDashboard('creator_1')).totalGrossJap, 0);
  assert.equal((await repo.listConfirmedByLive('live_self_1')).length, 0);
});

test('Same sending & receiving Solana wallet address and linked creator wallets are blocked as SELF_GIFT_NOT_ALLOWED', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  await repo.linkUserWallet('creator_1', CREATOR_SECOND_SOL, 'LINKED');
  const { transport, getRpcCount } = createCountingRpcTransport();
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  // 1. Different userId trying to send from creator's registered Solana address -> blocked
  await assert.rejects(
    () =>
      svc.createPendingGiftIntent(
        'alt_account',
        'live_self_2',
        makeGiftPayload({
          senderSolanaAddress: CREATOR_SOL,
          recipientSolanaAddress: CREATOR_SOL,
        }),
      ),
    (err) => err.code === typesMod.SELF_GIFT_NOT_ALLOWED,
  );

  // 2. Different userId trying to send from creator's secondary linked Solana wallet -> blocked
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer(
        'alt_account',
        'live_self_2',
        makeGiftPayload({
          senderSolanaAddress: CREATOR_SECOND_SOL,
          recipientSolanaAddress: CREATOR_SOL,
        }),
      ),
    (err) => err.code === typesMod.SELF_GIFT_NOT_ALLOWED,
  );

  // 3. Creator trying to send from their secondary linked wallet to themselves -> blocked
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer(
        'creator_1',
        'live_self_2',
        makeGiftPayload({
          senderSolanaAddress: CREATOR_SECOND_SOL,
          recipientSolanaAddress: CREATOR_SOL,
        }),
      ),
    (err) => err.code === typesMod.SELF_GIFT_NOT_ALLOWED,
  );

  assert.equal(getRpcCount(), 0);
});

test('Client-spoofed senderUserId and identity alias overlap (email/handle in users table) are rejected before settlement', async () => {
  const aliasPool = {
    async query(sql, params) {
      if (sql.includes('FROM creator_wallets WHERE user_id = $1')) {
        return { rows: [{ solana_address: CREATOR_SOL }], rowCount: 1 };
      }
      if (sql.includes('FROM creator_wallets WHERE solana_address = $1')) {
        return { rows: [{ user_id: 'creator_uuid_1' }], rowCount: 1 };
      }
      if (sql.includes('FROM user_linked_wallets')) {
        return { rows: [], rowCount: 0 };
      }
      if (sql.includes('FROM users WHERE')) {
        const key = String(params?.[0] ?? '');
        if (key === 'creator_uuid_1' || key === '@creatorone' || key === 'creator1@japx.app') {
          return {
            rows: [{ id: 'creator_uuid_1', email: 'creator1@japx.app', handle: '@creatorone' }],
            rowCount: 1,
          };
        }
        return { rows: [], rowCount: 0 };
      }
      return { rows: [], rowCount: 0 };
    },
    async connect() {
      throw new Error('Not expected');
    },
    async end() {},
  };

  const repo = new repoMod.LiveGiftsRepository(undefined, aliasPool);
  const { transport, getRpcCount } = createCountingRpcTransport();
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  // Alias match: sender authenticated with email matching creator's handle/UUID
  await assert.rejects(
    () =>
      svc.createPendingGiftIntent(
        { userId: 'sender_alias_uuid', email: 'creator1@japx.app', handle: '@creatorone' },
        'live_alias',
        makeGiftPayload({
          creatorUserId: 'creator_uuid_1',
          senderSolanaAddress: VIEWER_SOL,
          recipientSolanaAddress: CREATOR_SOL,
        }),
      ),
    (err) => err.code === typesMod.SELF_GIFT_NOT_ALLOWED,
  );

  // Forged client-supplied senderUserId in payload rejected even with different user
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer(
        { userId: 'attacker_jwt_uid' },
        'live_alias',
        makeGiftPayload({
          senderUserId: 'innocent_viewer_uid',
          creatorUserId: 'creator_uuid_1',
          senderSolanaAddress: VIEWER_SOL,
          recipientSolanaAddress: CREATOR_SOL,
        }),
      ),
    /does not match client-supplied senderUserId/,
  );

  assert.equal(getRpcCount(), 0);
});

test('Legitimate viewer-to-creator gifts continue succeeding normally with full earnings & event emission', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  const { transport, getRpcCount } = createCountingRpcTransport(CREATOR_SOL, VIEWER_SOL);
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);
  const ctrl = new ctrlMod.LiveGiftsController(svc);

  const intentRes = await ctrl.createPendingIntent(
    'live_valid_1',
    { headers: {}, user: { userId: 'viewer_1', email: 'viewer@japx.app' } },
    undefined,
    makeGiftPayload({
      creatorUserId: 'creator_1',
      senderSolanaAddress: VIEWER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
    }),
  );
  assert.equal(intentRes.success, true);

  const confirmRes = await ctrl.confirmGift(
    'live_valid_1',
    { headers: {}, user: { userId: 'viewer_1', email: 'viewer@japx.app' } },
    undefined,
    makeGiftPayload({
      intentId: intentRes.data.intent.id,
      creatorUserId: 'creator_1',
      senderSolanaAddress: VIEWER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
      transactionSignature: 'V'.repeat(86),
    }),
  );
  assert.equal(confirmRes.success, true);
  assert.equal(confirmRes.data.transaction.status, 'CONFIRMED');
  assert.equal(getRpcCount() >= 2, true);
  assert.equal((await svc.getCreatorDashboard('creator_1')).totalGrossJap, 10);
});

test('Stale pending intent is blocked with SELF_GIFT_NOT_ALLOWED when wallet is linked after intent creation (0 RPC calls)', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  const { transport, getRpcCount } = createCountingRpcTransport(CREATOR_SOL, VIEWER_SOL);
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  // Create legitimate pending intent first
  const intentRes = await svc.createPendingGiftIntent(
    { userId: 'sender_delayed_self', email: 'delay@japx.app' },
    'live_stale_1',
    makeGiftPayload({
      creatorUserId: 'creator_1',
      senderSolanaAddress: VIEWER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
    }),
  );
  assert.equal(intentRes.created, true);

  // Now sender links sender_delayed_self with a wallet; another account cannot link the same wallet
  await repo.linkUserWallet('sender_delayed_self', VIEWER_SOL, 'LINKED');
  await assert.rejects(
    () => repo.linkUserWallet('creator_1', VIEWER_SOL, 'LINKED'),
    /already linked to a different user/,
  );

  // Creator_2 links freshSenderWallet AFTER pending intent creation
  const creator2Wallet = '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU';
  const freshSenderWallet = '3n1V3u6nL8r9M2bV4x7qT5p9kJ8w2h6F4c5D8e9aB1cD';
  await repo.registerCreatorWallet('creator_2', creator2Wallet);
  const staleIntent = await svc.createPendingGiftIntent(
    { userId: 'viewer_late_link' },
    'live_stale_2',
    makeGiftPayload({
      creatorUserId: 'creator_2',
      senderSolanaAddress: freshSenderWallet,
      recipientSolanaAddress: creator2Wallet,
    }),
  );
  // Creator_2 links freshSenderWallet AFTER pending intent creation
  await repo.linkUserWallet('creator_2', freshSenderWallet, 'LINKED');

  const rpcBeforeConfirm = getRpcCount();
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer(
        { userId: 'viewer_late_link' },
        'live_stale_2',
        makeGiftPayload({
          intentId: staleIntent.intent.id,
          creatorUserId: 'creator_2',
          senderSolanaAddress: freshSenderWallet,
          recipientSolanaAddress: creator2Wallet,
          transactionSignature: 'L'.repeat(86),
        }),
      ),
    (err) => err.code === typesMod.SELF_GIFT_NOT_ALLOWED && /SELF_GIFT_NOT_ALLOWED/.test(err.message),
  );
  assert.equal(getRpcCount(), rpcBeforeConfirm);
  assert.equal((await svc.getCreatorDashboard('creator_2')).totalGrossJap, 0);
});

test('Malicious intentId payload-swap or missing intentId is rejected BEFORE Solana RPC or ledger update', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('creator_1', CREATOR_SOL);
  const creator2Wallet = '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU';
  await repo.registerCreatorWallet('creator_2', creator2Wallet);

  const { transport, getRpcCount } = createCountingRpcTransport(creator2Wallet, VIEWER_SOL);
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo);

  const intentForC1 = await svc.createPendingGiftIntent(
    { userId: 'viewer_1' },
    'live_swap_1',
    makeGiftPayload({
      creatorUserId: 'creator_1',
      senderSolanaAddress: VIEWER_SOL,
      recipientSolanaAddress: CREATOR_SOL,
    }),
  );

  const rpcBeforeConfirm = getRpcCount();

  // Swap creatorUserId & recipientSolanaAddress during confirmation -> blocked before RPC
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer(
        { userId: 'viewer_1' },
        'live_swap_1',
        makeGiftPayload({
          intentId: intentForC1.intent.id,
          creatorUserId: 'creator_2',
          senderSolanaAddress: VIEWER_SOL,
          recipientSolanaAddress: creator2Wallet,
          transactionSignature: 'M'.repeat(86),
        }),
      ),
    /does not match confirmation request/,
  );

  // Non-existent intentId -> NotFound BEFORE Solana RPC
  await assert.rejects(
    () =>
      svc.confirmGiftTransfer(
        { userId: 'viewer_1' },
        'live_swap_1',
        makeGiftPayload({
          intentId: 'gift_missing_id',
          creatorUserId: 'creator_1',
          senderSolanaAddress: VIEWER_SOL,
          recipientSolanaAddress: CREATOR_SOL,
          transactionSignature: 'N'.repeat(86),
        }),
      ),
    /Pending gift intent not found/,
  );

  assert.equal(getRpcCount(), rpcBeforeConfirm);
  assert.equal((await svc.getCreatorDashboard('creator_1')).totalGrossJap, 0);
  assert.equal((await svc.getCreatorDashboard('creator_2')).totalGrossJap, 0);
});


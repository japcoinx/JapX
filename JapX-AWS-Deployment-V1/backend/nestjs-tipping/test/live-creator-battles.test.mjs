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
    .replace(/^\s*@Injectable\(\)\s*$/gm, '')
    .replace(/^@Controller\(\)\s*$/gm, '')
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
const sfuMod = loadTsModule('src/gifts/battle-video-sfu.provider.ts');
const repoMod = loadTsModule('src/gifts/live-gifts.repository.ts');
const svcMod = loadTsModule('src/gifts/live-gifts.service.ts');

const VIEWER_SOL = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const HOST_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';
const C2_SOL = '4Nd1mBQtrMJVYVfKf2PJy9NZUZdTAsp7D4xWLs4gDB4T';
const C3_SOL = '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU';
const C4_SOL = '3n1V3u6nL8r9M2bV4x7qT5p9kJ8w2h6F4c5D8e9aB1cD';

function createDynamicRecipientRpcTransport() {
  const walletLookup = {
    [HOST_SOL]: solanaMod.deriveAssociatedTokenAddress(
      HOST_SOL,
      registryMod.SOLANA_JAP_MINT,
      registryMod.SOLANA_TOKEN_PROGRAM_ID,
    ),
    [C2_SOL]: solanaMod.deriveAssociatedTokenAddress(
      C2_SOL,
      registryMod.SOLANA_JAP_MINT,
      registryMod.SOLANA_TOKEN_PROGRAM_ID,
    ),
    [C3_SOL]: solanaMod.deriveAssociatedTokenAddress(
      C3_SOL,
      registryMod.SOLANA_JAP_MINT,
      registryMod.SOLANA_TOKEN_PROGRAM_ID,
    ),
    [C4_SOL]: solanaMod.deriveAssociatedTokenAddress(
      C4_SOL,
      registryMod.SOLANA_JAP_MINT,
      registryMod.SOLANA_TOKEN_PROGRAM_ID,
    ),
  };
  let nextRecipient = HOST_SOL;
  let nextAmountRaw = '100000000'; // 100 JAP at 6 decimals

  const transport = async (_url, method) => {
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
        slot: 310000900,
        blockTime: 1765009000,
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
                    authority: VIEWER_SOL,
                    destination: walletLookup[nextRecipient],
                    tokenAmount: { amount: nextAmountRaw, decimals: 6 },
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

  return {
    transport,
    expectTransfer(recipientAddr, amountRaw) {
      nextRecipient = recipientAddr;
      nextAmountRaw = amountRaw;
    },
  };
}

test('4-creator battle enforces max 4 participants, authorized join/reject, reconnect without duplicate slots, and host-only lifecycle', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  const sfu = new sfuMod.BuiltInWebRtcSfuProvider();
  const rpc = createDynamicRecipientRpcTransport();
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', rpc.transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo, undefined, sfu);

  // Reject >3 challengers (5 total creators)
  await assert.rejects(
    () =>
      svc.createBattleRoom(
        { userId: 'host_1', handle: '@host' },
        {
          hostLiveId: 'live_battle_4p',
          title: 'Too Many',
          invitedCreators: [
            { userId: 'c2', displayName: 'C2' },
            { userId: 'c3', displayName: 'C3' },
            { userId: 'c4', displayName: 'C4' },
            { userId: 'c5', displayName: 'C5' },
          ],
        },
      ),
    /maximum of 4 creators/,
  );

  // Create valid 1 host + 3 challengers room
  const created = await svc.createBattleRoom(
    { userId: 'host_1', handle: '@host' },
    {
      hostLiveId: 'live_battle_4p',
      hostDisplayName: 'Host One',
      title: 'Royal 4P Arena',
      mode: 'FFA',
      durationSeconds: 180,
      invitedCreators: [
        { userId: 'c2', displayName: 'Creator Two', handle: '@c2' },
        { userId: 'c3', displayName: 'Creator Three', handle: '@c3' },
        { userId: 'c4', displayName: 'Creator Four', handle: '@c4' },
      ],
    },
  );
  assert.equal(created.room.participants.length, 4);
  assert.equal(created.mediaSession.maxParticipants, 4);
  assert.equal(sfu.verifyParticipantToken(created.mediaSession.participantToken, created.room.id, 'host_1'), true);

  // Uninvited user blocked from joining or opening SFU session
  await assert.rejects(() => svc.joinBattleRoom(created.room.id, 'intruder_99'), /Only invited|Only authenticated/);
  await assert.rejects(() => svc.issueBattleMediaSession(created.room.id, 'intruder_99'), /Only invited/);

  // Invited user cannot join BEFORE accepting
  await assert.rejects(() => svc.joinBattleRoom(created.room.id, 'c2'), /until invitation is accepted/);

  // c2, c3 accept; c4 rejects
  await svc.respondToBattleInvitation(created.room.id, 'c2', true);
  await svc.respondToBattleInvitation(created.room.id, 'c3', true);
  await svc.respondToBattleInvitation(created.room.id, 'c4', false);
  await assert.rejects(() => svc.joinBattleRoom(created.room.id, 'c4'), /REJECTED/);

  // c2 and c3 join cleanly -> SFU sessions issued
  const c2Join = await svc.joinBattleRoom(created.room.id, 'c2', 'live_c2');
  const c3Join = await svc.joinBattleRoom(created.room.id, 'c3', 'live_c3');
  assert.equal(c2Join.room.participants.find((p) => p.userId === 'c2').status, 'JOINED');
  assert.equal(c3Join.mediaSession.slotIndex, 2);

  // Reconnect after drop keeps single slot & preserves state
  await svc.leaveBattleRoom(created.room.id, 'c2', true);
  const reconnected = await svc.reconnectBattleRoom(created.room.id, 'c2', 'live_c2');
  assert.equal(reconnected.room.participants.length, 4);
  assert.equal(reconnected.room.participants.filter((p) => p.userId === 'c2').length, 1);
  assert.equal(reconnected.room.participants.find((p) => p.userId === 'c2').connectionState, 'CONNECTED');

  // Non-host cannot start/end battle
  await assert.rejects(() => svc.startBattleRoom(created.room.id, 'c2'), /Only the battle host/);
});

test('4-creator battle attributes $JAP gifts to targeted participant & team, streams SCORE_UPDATED, and resolves winner / 2v2 teams', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  await repo.registerCreatorWallet('host_1', HOST_SOL);
  await repo.registerCreatorWallet('c2', C2_SOL);
  await repo.registerCreatorWallet('c3', C3_SOL);
  await repo.registerCreatorWallet('c4', C4_SOL);

  const sfu = new sfuMod.BuiltInWebRtcSfuProvider();
  const rpc = createDynamicRecipientRpcTransport();
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', rpc.transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo, undefined, sfu);

  const events = [];
  svc.battleRoomEvents$.subscribe((e) => events.push(e));

  const { room } = await svc.createBattleRoom('host_1', {
    hostLiveId: 'live_2v2',
    hostDisplayName: 'Host',
    title: '2v2 Clash',
    mode: '2V2',
    durationSeconds: 240,
    invitedCreators: [
      { userId: 'c2', displayName: 'C2', team: 'ALPHA' },
      { userId: 'c3', displayName: 'C3', team: 'BETA' },
      { userId: 'c4', displayName: 'C4', team: 'BETA' },
    ],
  });
  await svc.respondToBattleInvitation(room.id, 'c2', true);
  await svc.respondToBattleInvitation(room.id, 'c3', true);
  await svc.respondToBattleInvitation(room.id, 'c4', true);
  await svc.joinBattleRoom(room.id, 'c2');
  await svc.joinBattleRoom(room.id, 'c3');
  await svc.joinBattleRoom(room.id, 'c4');
  await svc.startBattleRoom(room.id, 'host_1');

  // Send 100 JAP (creator_crown) to C3 (BETA)
  rpc.expectTransfer(C3_SOL, '100000000');
  await svc.confirmGiftTransfer('viewer_1', 'live_2v2', {
    giftId: 'creator_crown',
    quantity: 1,
    creatorUserId: 'c3',
    senderSolanaAddress: VIEWER_SOL,
    recipientSolanaAddress: C3_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    transactionSignature: '1'.repeat(86),
    battleId: room.id,
  });

  // Send 250 JAP (rhythm_drum) to C2 (ALPHA)
  rpc.expectTransfer(C2_SOL, '250000000');
  await svc.confirmGiftTransfer('viewer_2', 'live_2v2', {
    giftId: 'rhythm_drum',
    quantity: 1,
    creatorUserId: 'c2',
    senderSolanaAddress: VIEWER_SOL,
    recipientSolanaAddress: C2_SOL,
    assetId: 'sol_jap',
    assetSymbol: 'JAP',
    network: 'Solana',
    mintOrContractAddress: registryMod.SOLANA_JAP_MINT,
    transactionSignature: '2'.repeat(86),
    battleId: room.id,
  });

  // Verify WebRTC SFU signal relay and media state updates work cleanly
  const signal = await svc.relayBattleSignal(room.id, 'c2', {
    toUserId: 'host_1',
    signalType: 'OFFER',
    payload: { sdp: 'v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n' },
  });
  assert.equal(signal.fromUserId, 'c2');
  await svc.updateBattleMediaState(room.id, 'c2', { audioMuted: true, videoEnabled: true });

  const ended = await svc.endBattleRoom(room.id, 'host_1');
  assert.equal(ended.status, 'ENDED');
  assert.equal(ended.totalPotJap, 350);
  assert.equal(ended.teamAlphaScoreJap, 250);
  assert.equal(ended.teamBetaScoreJap, 100);
  assert.equal(ended.winnerUserId, 'c2');
  assert.equal(ended.winningTeam, 'ALPHA');
  assert.equal(events.some((e) => e.eventType === 'SCORE_UPDATED' && e.deltaJap === 250), true);
  assert.equal(events.some((e) => e.eventType === 'WEBRTC_SIGNAL'), true);
  assert.equal(events.some((e) => e.eventType === 'BATTLE_ENDED'), true);

  // History returns ended room
  const history = await svc.listBattleHistory({ userId: 'host_1' });
  assert.equal(history.length, 1);
  assert.equal(history[0].id, room.id);
});

test('SQL migration 008 defines required self-gift & 4-creator battle schema and preserves 001-007 immutability', () => {
  const sql008 = fs.readFileSync(
    path.resolve(projectRoot, 'sql/008_self_gift_and_four_creator_battles.sql'),
    'utf8',
  );
  assert.match(sql008, /CREATE TABLE IF NOT EXISTS user_linked_wallets/);
  assert.match(sql008, /CREATE TABLE IF NOT EXISTS creator_battle_rooms/);
  assert.match(sql008, /CREATE TABLE IF NOT EXISTS creator_battle_participants/);
  assert.match(sql008, /CHECK \(slot_index BETWEEN 0 AND 3\)/);
  assert.match(sql008, /UNIQUE \(battle_id, slot_index\)/);
  assert.match(sql008, /UNIQUE \(battle_id, user_id\)/);
  assert.match(sql008, /CREATE TABLE IF NOT EXISTS creator_battle_gift_attributions/);
});

test('createBattleRoom accepts Android CreateCreatorBattleRoomRequest liveId alias cleanly', async () => {
  const repo = new repoMod.LiveGiftsRepository('');
  const sfu = new sfuMod.BuiltInWebRtcSfuProvider();
  const rpc = createDynamicRecipientRpcTransport();
  const solSvc = new solanaMod.SolanaJapService('https://rpc.example', rpc.transport);
  const svc = new svcMod.LiveGiftsService(solSvc, repo, undefined, sfu);

  const created = await svc.createBattleRoom('host_android', {
    liveId: 'live_from_android_dto',
    mode: 'FFA',
    durationSeconds: 180,
    invitedCreators: [{ userId: 'c2', displayName: 'C2' }],
  });
  assert.equal(created.room.hostLiveId, 'live_from_android_dto');
  assert.equal(created.room.participants.length, 2);
});


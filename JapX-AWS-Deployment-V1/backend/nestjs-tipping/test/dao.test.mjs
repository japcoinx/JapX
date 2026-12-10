import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import ts from 'node:module';
import crypto from 'node:crypto';

const projectRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const cache = new Map();

function loadTsModule(relPath) {
  const fullPath = path.resolve(projectRoot, relPath);
  if (cache.has(fullPath)) return cache.get(fullPath);

  const source = fs.readFileSync(fullPath, 'utf8');
  const stripped = ts.stripTypeScriptTypes
    ? ts.stripTypeScriptTypes(source, { mode: 'transform' })
    : source;

  const nestShim = `
    class HttpError extends Error {
      constructor(message, statusCode) { super(message); this.statusCode = statusCode; }
    }
    class BadRequestException extends HttpError { constructor(m) { super(m, 400); } }
    class UnauthorizedException extends HttpError { constructor(m) { super(m, 401); } }
    class ForbiddenException extends HttpError { constructor(m) { super(m, 403); } }
    class ConflictException extends HttpError { constructor(m) { super(m, 409); } }
    const Injectable = () => (target) => target;
    const UseGuards = () => () => {};
    const Controller = () => (target) => target;
    const Get = () => () => {};
    const Post = () => () => {};
    const Body = () => () => {};
    const Query = () => () => {};
    const Param = () => () => {};
    const Req = () => () => {};
    class Pool { constructor() {} async end() {} }
  `;

  const transformed = stripped
    .replace(/^import .*from '@nestjs\/common';\s*$/gm, '')
    .replace(/^import .*from 'pg';\s*$/gm, '')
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
    ${nestShim}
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
  cache.set(fullPath, exportsObj);
  return exportsObj;
}

const daoTypes = loadTsModule('src/dao/dao.types.ts');
const daoRepoMod = loadTsModule('src/dao/dao.repository.ts');
const daoServiceMod = loadTsModule('src/dao/dao.service.ts');
const solanaMod = loadTsModule('src/solana/solana-jap.service.ts');

const SOL_TREASURY = '9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin';
const VOTER_SOL = '2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4';

function createDaoTestService(overrides = {}) {
  const repo = new daoRepoMod.DaoRepository('');
  const solanaSvc = new solanaMod.SolanaJapService('http://unused');
  const verifier =
    overrides.verifier ??
    (async (input) => ({
      signature: input.signature,
      slot: 312000441,
      blockTimeIso: '2026-12-09T06:00:00.000Z',
      verifiedAmountRaw: input.expectedAmountRaw,
      verifiedDecimals: input.expectedDecimals,
    }));
  const service = new daoServiceMod.DaoService(repo, solanaSvc, verifier);
  return { repo, service };
}

test('parseDecimalToRawUnits converts fractional JAP amounts deterministically without floats', () => {
  assert.equal(daoTypes.parseDecimalToRawUnits('1', 9), 1_000_000_000n);
  assert.equal(daoTypes.parseDecimalToRawUnits('0.5', 9), 500_000_000n);
  assert.equal(daoTypes.parseDecimalToRawUnits('2.25', 18), 2_250_000_000_000_000_000n);
});

test('listCauses returns seeded ecosystem causes and configured treasury addresses', async () => {
  const prevSol = process.env.DAO_TREASURY_SOLANA;
  process.env.DAO_TREASURY_SOLANA = SOL_TREASURY;
  try {
    const { service } = createDaoTestService();
    const res = await service.listCauses();
    assert.ok(res.items.length >= 6);
    assert.equal(res.treasuryConfig.solanaTreasuryAddress, SOL_TREASURY);
  } finally {
    process.env.DAO_TREASURY_SOLANA = prevSol;
  }
});

test('castVote rejects missing JAP ID, disabled polygon_jap asset, and unconfigured treasury', async () => {
  const prevSol = process.env.DAO_TREASURY_SOLANA;
  process.env.DAO_TREASURY_SOLANA = '';
  try {
    const { service } = createDaoTestService();
    await assert.rejects(
      service.castVote('usr_1', 'cause-jip-101-creator-pool', {
        choice: 'FOR',
        japIdDomain: '',
        voterWalletAddress: VOTER_SOL,
        assetId: 'sol_jap',
        feeAmountRaw: '1000000000',
        feeDecimals: 9,
        transactionSignature: 'sig_missing_id',
        ballotMessage: 'msg',
        ballotSignatureProof: 'proof',
      }),
      /JAP ID domain/,
    );

    await assert.rejects(
      service.castVote('usr_1', 'cause-jip-101-creator-pool', {
        choice: 'FOR',
        japIdDomain: 'alice.jap',
        voterWalletAddress: VOTER_SOL,
        assetId: 'polygon_jap',
        feeAmountRaw: '1000000000',
        feeDecimals: 9,
        transactionSignature: 'sig_polygon',
        ballotMessage: 'msg',
        ballotSignatureProof: 'proof',
      }),
      /Unsupported voting fee asset/,
    );

    await assert.rejects(
      service.castVote('usr_1', 'cause-jip-101-creator-pool', {
        choice: 'FOR',
        japIdDomain: 'alice.jap',
        voterWalletAddress: VOTER_SOL,
        assetId: 'sol_jap',
        feeAmountRaw: '1000000000',
        feeDecimals: 9,
        transactionSignature: 'sig_no_treasury',
        ballotMessage: 'msg',
        ballotSignatureProof: 'proof',
      }),
      /treasury address/,
    );
  } finally {
    process.env.DAO_TREASURY_SOLANA = prevSol;
  }
});

test('user with connected JAP ID & wallet can vote across multiple causes with fee tally, idempotency, and duplicate rejection', async () => {
  const prevSol = process.env.DAO_TREASURY_SOLANA;
  process.env.DAO_TREASURY_SOLANA = SOL_TREASURY;
  try {
    const { repo, service } = createDaoTestService();

    const vote1 = await service.castVote('usr_alice', 'cause-jip-101-creator-pool', {
      choice: 'FOR',
      japIdDomain: 'alice.jap',
      voterWalletAddress: VOTER_SOL,
      assetId: 'sol_jap',
      feeAmountRaw: '1000000000',
      feeDecimals: 9,
      transactionSignature: 'tx_sig_cause_101_for',
      ballotMessage: 'JAPX-DAO-VOTE|v1|cause-jip-101-creator-pool|FOR|alice.jap',
      ballotSignatureProof: 'turnkey_proof_101',
      idempotencyKey: 'idem_alice_101',
    });
    assert.equal(vote1.created, true);
    assert.equal(vote1.receipt.choice, 'FOR');
    assert.equal(vote1.receipt.voterJapId, 'alice.jap');

    // Idempotent retry returns the same receipt with created=false
    const retry1 = await service.castVote('usr_alice', 'cause-jip-101-creator-pool', {
      choice: 'FOR',
      japIdDomain: 'alice.jap',
      voterWalletAddress: VOTER_SOL,
      assetId: 'sol_jap',
      feeAmountRaw: '1000000000',
      feeDecimals: 9,
      transactionSignature: 'tx_sig_cause_101_for',
      ballotMessage: 'JAPX-DAO-VOTE|v1|cause-jip-101-creator-pool|FOR|alice.jap',
      ballotSignatureProof: 'turnkey_proof_101',
      idempotencyKey: 'idem_alice_101',
    });
    assert.equal(retry1.created, false);
    assert.equal(retry1.receipt.id, vote1.receipt.id);

    // Duplicate vote on the same cause with different signature is rejected
    await assert.rejects(
      service.castVote('usr_alice', 'cause-jip-101-creator-pool', {
        choice: 'AGAINST',
        japIdDomain: 'alice.jap',
        voterWalletAddress: VOTER_SOL,
        assetId: 'sol_jap',
        feeAmountRaw: '1000000000',
        feeDecimals: 9,
        transactionSignature: 'tx_sig_cause_101_duplicate',
        ballotMessage: 'msg2',
        ballotSignatureProof: 'proof2',
        idempotencyKey: 'idem_alice_101_dup',
      }),
      /already cast a verified vote/,
    );

    // Voting on a second cause (0.5 JAP fee) succeeds cleanly
    const vote2 = await service.castVote('usr_alice', 'cause-jip-102-east-africa-fund', {
      choice: 'AGAINST',
      japIdDomain: 'alice.jap',
      voterWalletAddress: VOTER_SOL,
      assetId: 'sol_jap',
      feeAmountRaw: '500000000',
      feeDecimals: 9,
      transactionSignature: 'tx_sig_cause_102_against',
      ballotMessage: 'JAPX-DAO-VOTE|v1|cause-jip-102-east-africa-fund|AGAINST|alice.jap',
      ballotSignatureProof: 'turnkey_proof_102',
      idempotencyKey: 'idem_alice_102',
    });
    assert.equal(vote2.created, true);
    assert.equal(vote2.receipt.choice, 'AGAINST');

    const myVotes = await service.listVotesForUser('usr_alice');
    assert.equal(myVotes.length, 2);

    const updatedCause1 = await repo.getCauseById('cause-jip-101-creator-pool');
    assert.equal(updatedCause1.votesFor, 185);
    assert.equal(updatedCause1.totalFeeCollectedRaw, '1000000000');

    const updatedCause2 = await repo.getCauseById('cause-jip-102-east-africa-fund');
    assert.equal(updatedCause2.votesAgainst, 20);
    assert.equal(updatedCause2.totalFeeCollectedRaw, '500000000');
  } finally {
    process.env.DAO_TREASURY_SOLANA = prevSol;
  }
});

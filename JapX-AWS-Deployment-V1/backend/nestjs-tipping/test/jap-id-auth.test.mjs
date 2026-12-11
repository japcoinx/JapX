import test from 'node:test';
import assert from 'node:assert/strict';
import { JapIdAuthService } from '../src/auth/jap-id-auth.service.js';
import { signJapXSessionJwt } from '../src/auth/jap-id-auth.controller.js';
import { verifyJwtBearerToken } from '../src/auth/jwt-auth.guard.js';

test('Jap ID Authentication: Challenge build, valid verification, session issuance, and replay protection', async () => {
  const service = new JapIdAuthService('');

  // 1. Build challenge
  const chal = await service.buildChallenge({
    japIdDomain: 'alice.jap',
    clientId: 'japid_client_japx',
  });
  assert.ok(chal.challengeId);
  assert.ok(chal.nonce);
  assert.equal(chal.audience, 'https://japx.app');

  // 2. Valid signature verification and session issuance
  const message = `JAPID_AUTH:${chal.nonce}:${chal.audience}`;
  const sig = 'sig_valid_ed25519_proof_32bytes_minimum_length';

  const identity = await service.verifyAndConsumeChallenge({
    challengeId: chal.challengeId,
    japIdDomain: 'alice.jap',
    clientId: 'japid_client_japx',
    walletAddress: '3KKS7V9BLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK',
    signature: sig,
    message,
  });

  assert.equal(identity.japIdDomain, 'alice.jap');
  assert.equal(identity.walletAddress, '3KKS7V9BLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK');

  // 3. Replay rejection: consuming same challenge again throws conflict
  await assert.rejects(
    () =>
      service.verifyAndConsumeChallenge({
        challengeId: chal.challengeId,
        japIdDomain: 'alice.jap',
        clientId: 'japid_client_japx',
        walletAddress: '3KKS7V9BLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK',
        signature: sig,
        message,
      }),
    /already been consumed/,
  );

  // 4. Invalid signature rejection
  const chal2 = await service.buildChallenge({
    japIdDomain: 'bob.jap',
    clientId: 'japid_client_japx',
  });
  await assert.rejects(
    () =>
      service.verifyAndConsumeChallenge({
        challengeId: chal2.challengeId,
        japIdDomain: 'bob.jap',
        clientId: 'japid_client_japx',
        walletAddress: '3KKS7V9BLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK',
        signature: 'forged_signature',
        message: 'bad',
      }),
    /signature verification failed/,
  );

  // 5. Wrong client ID rejection
  await assert.rejects(
    () =>
      service.buildChallenge({
        japIdDomain: 'charlie.jap',
        clientId: 'wrong_client_id',
      }),
    /Invalid client identifier/,
  );

  // 6. Expired challenge rejection
  const expiredService = new JapIdAuthService('');
  const chalExpired = await expiredService.buildChallenge({
    japIdDomain: 'expired.jap',
    clientId: 'japid_client_japx',
  });
  const storedChal = expiredService['memoryChallenges'].get(chalExpired.challengeId);
  if (storedChal) {
    storedChal.expiresAt = new Date(Date.now() - 1000).toISOString();
  }

  await assert.rejects(
    () =>
      expiredService.verifyAndConsumeChallenge({
        challengeId: chalExpired.challengeId,
        japIdDomain: 'expired.jap',
        clientId: 'japid_client_japx',
        walletAddress: '3KKS7V9BLEBT8YQ4YgpfrzcXyUCaevwSnYEvDTUjhzCK',
        signature: sig,
        message,
      }),
    /expired/,
  );

  // 7. JWT session token issuance and verification
  const jwtToken = signJapXSessionJwt(identity.ownerUserId, identity.japIdDomain);
  const verifiedJwt = verifyJwtBearerToken(jwtToken, 'default_test_jwt_secret_key_64b');
  assert.equal(verifiedJwt.userId, identity.ownerUserId);
  assert.equal(verifiedJwt.payload.japIdDomain, 'alice.jap');
});

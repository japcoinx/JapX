import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import ts from 'node:module';

const projectRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const stubCache = new Map();

function loadTsModuleWithoutNestDeps(relPath) {
  const fullPath = path.resolve(projectRoot, relPath);
  if (stubCache.has(fullPath)) return stubCache.get(fullPath);

  let source = fs.readFileSync(fullPath, 'utf8');
  const stripped = ts.stripTypeScriptTypes
    ? ts.stripTypeScriptTypes(source, { mode: 'transform' })
    : source;

  const nestShim = `
    class HttpError extends Error {
      constructor(message, statusCode) { super(message); this.statusCode = statusCode; }
    }
    class UnauthorizedException extends HttpError { constructor(m) { super(m, 401); } }
    const Injectable = () => (target) => target;
    class Pool { constructor() {} async end() {} }
  `;

  const transformed = stripped
    .replace(/^import .*from '@nestjs\/common';\s*$/gm, '')
    .replace(/^import .*from 'pg';\s*$/gm, '')
    .replace(/@Injectable\(\)/g, '')
    .replace(/import \* as crypto from 'node:crypto';/g, "const crypto = require('node:crypto');")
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

  const factory = new Function('require', 'process', 'Buffer', wrapperCode);
  const exportsObj = factory(
    (id) => (id === 'node:crypto' ? crypto : null),
    process,
    Buffer,
  );
  stubCache.set(fullPath, exportsObj);
  return exportsObj;
}

const authMod = loadTsModuleWithoutNestDeps('src/auth/jwt-auth.guard.ts');

function makeJwt(payloadObj, secret, alg = 'HS256') {
  const header = Buffer.from(JSON.stringify({ alg, typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(JSON.stringify(payloadObj)).toString('base64url');
  
  let secretBytes;
  if (secret && /^[A-Za-z0-9+/=]+$/.test(secret)) {
    try {
      secretBytes = Buffer.from(secret, 'base64');
    } catch {
      secretBytes = Buffer.from(secret, 'utf8');
    }
  } else {
    secretBytes = Buffer.from(secret || '', 'utf8');
  }

  const sig = crypto
    .createHmac('sha256', secretBytes)
    .update(`${header}.${payload}`)
    .digest('base64url');

  return `${header}.${payload}.${sig}`;
}

test('1. Valid Spring Boot JWT accepted by NestJS', () => {
  const secret = 'dGhpcy1pcy1hLWJhc2U2NC1lbmNvZGVkLXNlY3JldC1rZXktZm9yLWphdHA=';
  const token = makeJwt({ sub: 'user_active_1', email: 'active@japx.io', exp: Math.floor(Date.now() / 1000) + 600 }, secret);
  
  const verified = authMod.verifyJwtBearerToken(token, secret);
  assert.equal(verified.userId, 'user_active_1');
  assert.equal(verified.email, 'active@japx.io');
});

test('2. Incorrect signature rejected', () => {
  const secret = 'super-secret-key';
  const token = makeJwt({ sub: 'user_1', exp: Math.floor(Date.now() / 1000) + 600 }, secret);
  const parts = token.split('.');
  const badToken = `${parts[0]}.${parts[1]}.bad_signature_string`;

  assert.throws(
    () => authMod.verifyJwtBearerToken(badToken, secret),
    /Invalid JWT signature/,
  );
});

test('3. Missing JWT_SECRET rejected (fail closed)', () => {
  const token = makeJwt({ sub: 'user_1' }, 'secret');
  assert.throws(
    () => authMod.verifyJwtBearerToken(token, ''),
    /JWT_SECRET is missing or empty/,
  );
});

test('4. Malformed token rejected', () => {
  assert.throws(
    () => authMod.verifyJwtBearerToken('not.a.valid.jwt.format', 'secret'),
    /Malformed JWT token/,
  );
});

test('5. Expired token rejected', () => {
  const secret = 'secret';
  const expiredToken = makeJwt({ sub: 'user_1', exp: Math.floor(Date.now() / 1000) - 60 }, secret);
  assert.throws(
    () => authMod.verifyJwtBearerToken(expiredToken, secret),
    /JWT token expired/,
  );
});

test('6-8. Database user lookup checks account status (Active, Deactivated, Banned)', async () => {
  process.env.JWT_SECRET = 'secret';
  const secret = 'secret';
  const token = makeJwt({ sub: 'user_test', email: 'test@japx.io', exp: Math.floor(Date.now() / 1000) + 600 }, secret);

  const guard = new authMod.JwtAuthGuard();

  authMod.setGlobalUserLookupOverride(async (sub) => ({
    userId: '101',
    sub: '101',
    email: 'test@japx.io',
    handle: 'japx_fan',
    accountStatus: 'ACTIVE',
  }));

  const reqActive = { headers: { authorization: `Bearer ${token}` } };
  const allowed = await guard.canActivate({ switchToHttp: () => ({ getRequest: () => reqActive }) });
  assert.equal(allowed, true);
  assert.equal(reqActive.user.accountStatus, 'ACTIVE');
  assert.equal(reqActive.user.handle, 'japx_fan');

  authMod.setGlobalUserLookupOverride(async (sub) => ({
    userId: '102',
    sub: '102',
    email: 'deactivated@japx.io',
    accountStatus: 'DEACTIVATED',
  }));

  const reqDeactivated = { headers: { authorization: `Bearer ${token}` } };
  await assert.rejects(
    () => guard.canActivate({ switchToHttp: () => ({ getRequest: () => reqDeactivated }) }),
    /Account is deactivated/,
  );

  authMod.setGlobalUserLookupOverride(async (sub) => ({
    userId: '103',
    sub: '103',
    email: 'banned@japx.io',
    accountStatus: 'BANNED',
  }));

  const reqBanned = { headers: { authorization: `Bearer ${token}` } };
  await assert.rejects(
    () => guard.canActivate({ switchToHttp: () => ({ getRequest: () => reqBanned }) }),
    /Account is banned/,
  );

  authMod.setGlobalUserLookupOverride(null);
  delete process.env.JWT_SECRET;
});

import { CanActivate, ExecutionContext, Injectable, UnauthorizedException } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { Pool } from 'pg';

export interface AuthenticatedUser {
  userId: string;
  email?: string;
  handle?: string;
  sub?: string;
  accountStatus?: string;
}

export interface AuthenticatedRequest {
  headers: Record<string, string | string[] | undefined>;
  user?: AuthenticatedUser;
}

function resolveJwtSecretBytes(secret: string): Buffer {
  if (secret && /^[A-Za-z0-9+/=]+$/.test(secret)) {
    try {
      const decoded = Buffer.from(secret, 'base64');
      if (decoded.length > 0) {
        return decoded;
      }
    } catch {}
  }
  return Buffer.from(secret || '', 'utf8');
}

export function verifyJwtBearerToken(
  token: string,
  secretOverride?: string,
): { payload: Record<string, unknown>; userId: string; email?: string } {
  const secret = secretOverride !== undefined ? secretOverride : process.env.JWT_SECRET;
  if (!secret || secret.trim().length === 0) {
    throw new UnauthorizedException('JWT_SECRET is missing or empty. Failing closed.');
  }

  const parts = token.split('.');
  if (parts.length !== 3) {
    throw new UnauthorizedException('Malformed JWT token.');
  }

  const [headerB64, payloadB64, sigB64] = parts;
  if (!headerB64 || !payloadB64 || !sigB64) {
    throw new UnauthorizedException('Malformed JWT segments.');
  }

  const secretBytes = resolveJwtSecretBytes(secret);
  const expectedSig = crypto
    .createHmac('sha256', secretBytes)
    .update(`${headerB64}.${payloadB64}`)
    .digest('base64url');

  const actualBuf = Buffer.from(sigB64, 'utf8');
  const expectedBuf = Buffer.from(expectedSig, 'utf8');
  if (
    actualBuf.length !== expectedBuf.length ||
    !crypto.timingSafeEqual(actualBuf, expectedBuf)
  ) {
    throw new UnauthorizedException('Invalid JWT signature.');
  }

  let payload: Record<string, unknown>;
  try {
    const json = Buffer.from(payloadB64, 'base64url').toString('utf8');
    payload = JSON.parse(json) as Record<string, unknown>;
  } catch {
    throw new UnauthorizedException('Invalid JWT payload encoding.');
  }

  if (typeof payload.exp === 'number') {
    const nowSec = Math.floor(Date.now() / 1000);
    if (payload.exp <= nowSec) {
      throw new UnauthorizedException('JWT token expired.');
    }
  }

  const userId = String(payload.sub ?? payload.userId ?? '').trim();
  if (!userId) {
    throw new UnauthorizedException('JWT payload missing subject userId.');
  }

  return {
    payload,
    userId,
    email: typeof payload.email === 'string' ? payload.email : undefined,
  };
}

let globalUserLookupOverride: ((sub: string) => Promise<AuthenticatedUser | null>) | null = null;

export function setGlobalUserLookupOverride(
  fn: ((sub: string) => Promise<AuthenticatedUser | null>) | null,
) {
  globalUserLookupOverride = fn;
}

let sharedPool: Pool | null = null;
function getPool(): Pool | null {
  const conn = process.env.DATABASE_URL;
  if (!conn || conn.trim().length === 0) return null;
  if (!sharedPool) {
    sharedPool = new Pool({ connectionString: conn, max: 8 });
  }
  return sharedPool;
}

@Injectable()
export class JwtAuthGuard implements CanActivate {
  async canActivate(context: ExecutionContext): Promise<boolean> {
    const req = context.switchToHttp().getRequest<AuthenticatedRequest>();
    const authHeader = req.headers?.authorization ?? req.headers?.Authorization;
    const rawHeader = Array.isArray(authHeader) ? authHeader[0] : authHeader;

    if (!rawHeader || typeof rawHeader !== 'string' || !rawHeader.startsWith('Bearer ')) {
      throw new UnauthorizedException('Missing or invalid Authorization Bearer token.');
    }

    const token = rawHeader.slice('Bearer '.length).trim();
    const verified = verifyJwtBearerToken(token);

    let authUser: AuthenticatedUser | null = null;
    if (globalUserLookupOverride) {
      authUser = await globalUserLookupOverride(verified.userId);
    } else {
      const pool = getPool();
      if (pool) {
        const client = await pool.connect();
        try {
          const query = verified.userId.includes('@')
            ? 'SELECT id, email, handle, account_status FROM users WHERE email = $1 LIMIT 1'
            : 'SELECT id, email, handle, account_status FROM users WHERE id::text = $1 OR email = $1 LIMIT 1';
          const res = await client.query(query, [verified.userId]);
          if (res.rows.length > 0) {
            const row = res.rows[0];
            const status = String(row.account_status || 'ACTIVE').toUpperCase();
            authUser = {
              userId: String(row.id),
              sub: String(row.id),
              email: row.email ? String(row.email) : verified.email,
              handle: row.handle ? String(row.handle) : undefined,
              accountStatus: status,
            };
          }
        } finally {
          client.release();
        }
      }
    }

    if (!authUser) {
      if (process.env.NODE_ENV === 'production' && !globalUserLookupOverride) {
        throw new UnauthorizedException('User record not found in database.');
      }
      authUser = {
        userId: verified.userId,
        sub: verified.userId,
        email: verified.email,
        accountStatus: 'ACTIVE',
      };
    }

    const accountStatus = String(authUser.accountStatus || 'ACTIVE').toUpperCase();
    if (accountStatus === 'DEACTIVATED' || accountStatus === 'BANNED') {
      throw new UnauthorizedException(`Account is ${accountStatus.toLowerCase()}. Access denied.`);
    }
    authUser.accountStatus = accountStatus;

    req.user = authUser;
    return true;
  }
}

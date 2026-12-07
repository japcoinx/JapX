import { CanActivate, ExecutionContext, Injectable, UnauthorizedException } from '@nestjs/common';
import * as crypto from 'node:crypto';

export interface AuthenticatedUser {
  userId: string;
  email?: string;
  sub?: string;
}

export interface AuthenticatedRequest {
  headers: Record<string, string | string[] | undefined>;
  user?: AuthenticatedUser;
}

@Injectable()
export class JwtAuthGuard implements CanActivate {
  canActivate(context: ExecutionContext): boolean {
    const req = context.switchToHttp().getRequest<AuthenticatedRequest>();
    const authHeader = req.headers?.authorization ?? req.headers?.Authorization;
    const rawHeader = Array.isArray(authHeader) ? authHeader[0] : authHeader;

    if (!rawHeader || typeof rawHeader !== 'string' || !rawHeader.startsWith('Bearer ')) {
      throw new UnauthorizedException('Missing or invalid Authorization Bearer token.');
    }

    const token = rawHeader.slice('Bearer '.length).trim();
    const user = verifyJwtBearerToken(token, process.env.JWT_SECRET);
    req.user = user;
    return true;
  }
}

export function verifyJwtBearerToken(token: string, hmacSecret?: string): AuthenticatedUser {
  const parts = token.split('.');
  if (parts.length !== 3) {
    throw new UnauthorizedException('Malformed JWT token.');
  }

  const [headerB64, payloadB64, sigB64] = parts;
  if (!headerB64 || !payloadB64 || !sigB64) {
    throw new UnauthorizedException('Malformed JWT segments.');
  }

  if (hmacSecret && hmacSecret.trim().length > 0) {
    const expectedSig = crypto
      .createHmac('sha256', hmacSecret)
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
    userId,
    sub: userId,
    email: typeof payload.email === 'string' ? payload.email : undefined,
  };
}

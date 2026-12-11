import { Body, Controller, Post } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { JapIdAuthService } from './jap-id-auth.service';

export interface BuildChallengeDto {
  japIdDomain: string;
  clientId: string;
  audience?: string;
}

export interface VerifyChallengeDto {
  challengeId: string;
  japIdDomain: string;
  clientId: string;
  walletAddress: string;
  signature: string;
  message: string;
}

function resolveJwtSecretBytes(secret: string): Buffer {
  if (secret && /^[A-Za-z0-9+/=]+$/.test(secret)) {
    try {
      const decoded = Buffer.from(secret, 'base64');
      if (decoded.length > 0) return decoded;
    } catch {}
  }
  return Buffer.from(secret || '', 'utf8');
}

export function signJapXSessionJwt(userId: string, japIdDomain: string): string {
  const secret = process.env.JWT_SECRET || 'default_test_jwt_secret_key_64b';
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(
    JSON.stringify({
      sub: userId,
      userId,
      japIdDomain,
      iss: 'https://api.japx.app',
      aud: 'https://japx.app',
      exp: Math.floor(Date.now() / 1000) + 86400, // 24 hours
    }),
  ).toString('base64url');

  const sig = crypto
    .createHmac('sha256', resolveJwtSecretBytes(secret))
    .update(`${header}.${payload}`)
    .digest('base64url');

  return `${header}.${payload}.${sig}`;
}

@Controller('japid')
export class JapIdAuthController {
  constructor(private readonly japIdAuthService: JapIdAuthService) {}

  @Post('challenges/build')
  async buildChallenge(@Body() dto: BuildChallengeDto) {
    const result = await this.japIdAuthService.buildChallenge(dto);
    return {
      success: true,
      ...result,
    };
  }

  @Post('verify')
  async verifyChallenge(@Body() dto: VerifyChallengeDto) {
    const identity = await this.japIdAuthService.verifyAndConsumeChallenge(dto);
    return {
      success: true,
      verified: true,
      identity,
    };
  }

  @Post('session')
  async issueSession(@Body() dto: VerifyChallengeDto) {
    const identity = await this.japIdAuthService.verifyAndConsumeChallenge(dto);
    const accessToken = signJapXSessionJwt(identity.ownerUserId, identity.japIdDomain);
    return {
      success: true,
      accessToken,
      tokenType: 'Bearer',
      expiresIn: 86400,
      user: {
        userId: identity.ownerUserId,
        japIdDomain: identity.japIdDomain,
        walletAddress: identity.walletAddress,
        verificationLevel: identity.verificationLevel,
        reputationScore: identity.reputationScore,
      },
    };
  }
}

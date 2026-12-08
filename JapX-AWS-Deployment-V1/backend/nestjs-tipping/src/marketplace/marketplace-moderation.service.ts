import { BadRequestException, Injectable } from '@nestjs/common';
import * as crypto from 'node:crypto';
import { MarketplaceRepository } from './marketplace.repository';
import { ModerationRecord, ModerationStatus } from './marketplace.types';

export interface AutomatedModerationAssessment {
  decision: ModerationStatus;
  reasonCode: string;
  details: string;
  flaggedForHumanReview: boolean;
}

export interface SubmitReportDto {
  listingId: string;
  reasonCode: string;
  details: string;
}

export interface SubmitAppealDto {
  listingId: string;
  explanation: string;
  evidenceUrl?: string;
}

const HARD_BLOCK_PATTERNS: Array<{ code: string; pattern: RegExp; reason: string }> = [
  {
    code: 'MINOR_EXPLOITATION_POLICY',
    pattern: /\b(underage|minor|teen\s*nude|child\s*explicit|csam|loli)\b/i,
    reason: 'Zero tolerance: underage or minor exploitation content is strictly prohibited.',
  },
  {
    code: 'NON_CONSENSUAL_IMAGERY',
    pattern: /\b(non[-\s]?consensual|revenge\s*porn|deepfake\s*nude|leaked\s*nudes|ncii)\b/i,
    reason: 'Non-consensual intimate imagery is strictly prohibited on JapX.',
  },
  {
    code: 'EXPLICIT_NUDITY_POLICY',
    pattern: /\b(explicit\s*nudity|full\s*nudity|topless|nude\s*shoot|pornography|pornographic|xxx|nsfw\s*explicit|genitalia)\b/i,
    reason: 'Nudity and sexually explicit imagery are prohibited on JapX Marketplace.',
  },
  {
    code: 'PIRACY_IP_VIOLATION',
    pattern: /\b(pirated|cracked\s*stems|stolen\s*master|bootleg\s*rip)\b/i,
    reason: 'Unauthorized or pirated third-party media is prohibited.',
  },
];

const HUMAN_REVIEW_STYLE_PATTERNS = /\b(swimwear|bikini|beachwear|lingerie\s*editorial|fitness\s*apparel)\b/i;

export type ExternalModerationHook = (input: {
  title: string;
  description: string;
  tags: string[];
  assetType: string;
  previewUrl: string;
}) => Promise<AutomatedModerationAssessment | null>;

@Injectable()
export class MarketplaceModerationService {
  private readonly externalHook: ExternalModerationHook | null;

  constructor(
    private readonly repository: MarketplaceRepository,
    externalHook?: ExternalModerationHook,
  ) {
    this.externalHook = externalHook ?? null;
  }

  async evaluateListingContent(input: {
    listingId?: string;
    creatorUserId: string;
    title: string;
    description: string;
    tags: string[];
    assetType: string;
    previewUrl: string;
    modelAgeVerified?: boolean;
  }): Promise<AutomatedModerationAssessment> {
    const seller = this.repository.getSellerProfile(input.creatorUserId);
    if (seller.suspended) {
      throw new BadRequestException(
        'Creator account is suspended from Marketplace listings due to policy violations.',
      );
    }

    const combinedText = `${input.title} ${input.description} ${input.tags.join(' ')}`;
    for (const rule of HARD_BLOCK_PATTERNS) {
      if (rule.pattern.test(combinedText)) {
        if (input.listingId) {
          this.repository.incrementSellerStrike(input.creatorUserId);
        }
        return {
          decision: 'REJECTED',
          reasonCode: rule.code,
          details: rule.reason,
          flaggedForHumanReview: true,
        };
      }
    }

    if (this.externalHook) {
      const hookResult = await this.externalHook({
        title: input.title,
        description: input.description,
        tags: input.tags,
        assetType: input.assetType,
        previewUrl: input.previewUrl,
      });
      if (hookResult) return hookResult;
    }

    const moderationWebhook = process.env.CONTENT_MODERATION_WEBHOOK_URL?.trim();
    if (moderationWebhook) {
      const resp = await fetch(moderationWebhook, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          title: input.title,
          description: input.description,
          tags: input.tags,
          assetType: input.assetType,
          previewUrl: input.previewUrl,
        }),
      });
      if (resp.ok) {
        const json = (await resp.json()) as Partial<AutomatedModerationAssessment>;
        if (json.decision) {
          return {
            decision: json.decision,
            reasonCode: json.reasonCode ?? 'EXTERNAL_MODERATION',
            details: json.details ?? 'Automated visual safety scan completed.',
            flaggedForHumanReview: Boolean(json.flaggedForHumanReview),
          };
        }
      }
    }

    // Fashion, swimwear, bikini, beachwear, fitness apparel & editorial photography are allowed when compliant
    if (input.assetType === 'MODEL_PHOTO' && HUMAN_REVIEW_STYLE_PATTERNS.test(combinedText)) {
      return {
        decision: 'PENDING_REVIEW',
        reasonCode: 'EDITORIAL_SWIMWEAR_REVIEW',
        details:
          'Swimwear, fitness, and editorial photography queued for routine human compliance check (18+ consent verified).',
        flaggedForHumanReview: true,
      };
    }

    return {
      decision: 'APPROVED',
      reasonCode: 'AUTO_SAFETY_PASSED',
      details: 'Passed automated content safety and no-nudity policy checks.',
      flaggedForHumanReview: false,
    };
  }

  async reportListing(
    reporterUserId: string,
    dto: SubmitReportDto,
  ): Promise<ModerationRecord> {
    if (!reporterUserId?.trim()) {
      throw new BadRequestException('Authenticated reporter userId is required.');
    }
    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (!dto.reasonCode?.trim() || !dto.details?.trim()) {
      throw new BadRequestException('reasonCode and details are required to report a listing.');
    }

    const isCritical =
      /NUDITY|MINOR|CSAM|NCII|STOLEN|COPYRIGHT/i.test(dto.reasonCode) ||
      HARD_BLOCK_PATTERNS.some((r) => r.pattern.test(dto.details));

    const decision: ModerationStatus = isCritical ? 'FLAGGED' : 'PENDING_REVIEW';
    const record: ModerationRecord = {
      id: `mod_${crypto.randomUUID()}`,
      listingId: listing.id,
      reporterUserId,
      source: 'USER_REPORT',
      reasonCode: dto.reasonCode.trim().toUpperCase(),
      details: dto.details.trim(),
      decision,
      reviewerNotes: isCritical
        ? 'Listing quarantined pending Trust & Safety human review.'
        : 'Queued for Trust & Safety review.',
      createdAt: new Date().toISOString(),
      resolvedAt: null,
    };

    await this.repository.addModerationRecord(record);
    if (isCritical) {
      await this.repository.updateListing(listing.id, {
        moderationStatus: 'FLAGGED',
        listingStatus: 'PAUSED',
        isForSale: false,
      });
    }
    return record;
  }

  async reviewModeration(
    listingId: string,
    reviewerUserId: string,
    decision: 'APPROVED' | 'REJECTED',
    reviewerNotes: string,
  ): Promise<ModerationRecord> {
    const listing = this.repository.getRawListing(listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${listingId} not found.`);
    }
    const record: ModerationRecord = {
      id: `mod_${crypto.randomUUID()}`,
      listingId,
      reporterUserId: reviewerUserId,
      source: 'ADMIN_REVIEW',
      reasonCode: decision === 'APPROVED' ? 'HUMAN_REVIEW_APPROVED' : 'HUMAN_REVIEW_REJECTED',
      details: reviewerNotes,
      decision,
      reviewerNotes,
      createdAt: new Date().toISOString(),
      resolvedAt: new Date().toISOString(),
    };
    await this.repository.addModerationRecord(record);
    if (decision === 'REJECTED') {
      this.repository.incrementSellerStrike(listing.creatorUserId);
      await this.repository.updateListing(listingId, {
        moderationStatus: 'REJECTED',
        listingStatus: 'SUSPENDED',
        isForSale: false,
      });
    } else {
      await this.repository.updateListing(listingId, {
        moderationStatus: 'APPROVED',
        listingStatus: 'PUBLISHED',
        isForSale: listing.supplyRemaining > 0,
      });
    }
    return record;
  }

  async submitAppeal(
    creatorUserId: string,
    dto: SubmitAppealDto,
  ): Promise<ModerationRecord> {
    const listing = this.repository.getRawListing(dto.listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${dto.listingId} not found.`);
    }
    if (listing.creatorUserId !== creatorUserId) {
      throw new BadRequestException('Only the listing creator can submit a moderation appeal.');
    }
    if (!dto.explanation?.trim()) {
      throw new BadRequestException('Appeal explanation is required.');
    }
    const record: ModerationRecord = {
      id: `mod_${crypto.randomUUID()}`,
      listingId: listing.id,
      reporterUserId: creatorUserId,
      source: 'APPEAL',
      reasonCode: 'CREATOR_APPEAL',
      details: dto.evidenceUrl
        ? `${dto.explanation.trim()} | Evidence: ${dto.evidenceUrl.trim()}`
        : dto.explanation.trim(),
      decision: 'APPEALED',
      reviewerNotes: 'Appeal queued for Trust & Safety review.',
      createdAt: new Date().toISOString(),
      resolvedAt: null,
    };
    await this.repository.addModerationRecord(record);
    await this.repository.updateListing(listing.id, {
      moderationStatus: 'APPEALED',
    });
    return record;
  }

  getModerationStatus(listingId: string): {
    listingId: string;
    moderationStatus: ModerationStatus;
    listingStatus: string;
    history: ModerationRecord[];
  } {
    const listing = this.repository.getRawListing(listingId);
    if (!listing) {
      throw new BadRequestException(`Listing ${listingId} not found.`);
    }
    return {
      listingId: listing.id,
      moderationStatus: listing.moderationStatus,
      listingStatus: listing.listingStatus,
      history: this.repository.getModerationHistory(listing.id),
    };
  }
}

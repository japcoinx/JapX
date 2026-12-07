import { Body, Controller, Get, Headers, Param, Post, Req, UseGuards } from '@nestjs/common';
import { AuthenticatedRequest, JwtAuthGuard } from '../auth/jwt-auth.guard';
import { LiveTipService, SubmitLiveTipDto } from './live-tip.service';

@Controller('livestreams')
export class LiveTipController {
  constructor(private readonly liveTipService: LiveTipService) {}

  @UseGuards(JwtAuthGuard)
  @Post(':liveId/tips')
  async createLiveTip(
    @Param('liveId') liveId: string,
    @Req() req: AuthenticatedRequest,
    @Headers('x-idempotency-key') idempotencyHeader: string | undefined,
    @Body() body: SubmitLiveTipDto,
  ) {
    const senderUserId = req.user!.userId;
    return this.liveTipService.submitLivestreamTip(senderUserId, liveId, {
      ...body,
      idempotencyKey: body.idempotencyKey ?? idempotencyHeader,
    });
  }

  @Get(':liveId/tips')
  async listLiveTips(@Param('liveId') liveId: string) {
    const tips = await this.liveTipService.getLivestreamTips(liveId);
    return { liveId, tips };
  }
}

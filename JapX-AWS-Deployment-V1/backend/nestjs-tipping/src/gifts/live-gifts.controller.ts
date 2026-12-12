import {
  Body,
  Controller,
  Get,
  Headers,
  Param,
  Patch,
  Post,
  Query,
  Req,
  Sse,
  UseGuards,
} from '@nestjs/common';
import { Observable, filter, map } from 'rxjs';
import { AuthenticatedRequest, JwtAuthGuard } from '../auth/jwt-auth.guard';
import {
  ConfirmLiveGiftDto,
  CreateBattleRoomDto,
  CreateGiftIntentDto,
  LiveGiftsService,
  VerifiedRealtimeGiftEvent,
} from './live-gifts.service';
import {
  BattleConnectionState,
  BattleSfuSignalMessage,
  LinkedWalletRecord,
  SenderIdentityContext,
} from './live-gifts.types';

@Controller()
export class LiveGiftsController {
  constructor(private readonly liveGiftsService: LiveGiftsService) {}

  private toSenderContext(req: AuthenticatedRequest): SenderIdentityContext {
    return {
      userId: req.user!.userId,
      email: req.user!.email,
      handle: req.user!.handle,
    };
  }

  @Get('gifts/catalog')
  async getCatalog(@Query('includeDisabled') includeDisabled?: string) {
    const data = await this.liveGiftsService.getCatalog(includeDisabled === 'true');
    return { success: true, data };
  }

  @UseGuards(JwtAuthGuard)
  @Patch('gifts/catalog/:giftId')
  async updateCatalogItem(
    @Param('giftId') giftId: string,
    @Body()
    body: {
      priceJap?: number;
      enabled?: boolean;
      sortOrder?: number;
      durationMs?: number;
    },
  ) {
    const item = await this.liveGiftsService.updateCatalogItem(giftId, body);
    return { success: true, data: item };
  }

  @UseGuards(JwtAuthGuard)
  @Patch('gifts/settings')
  async updateCommissionSettings(
    @Req() req: AuthenticatedRequest,
    @Body() body: { platformFeeBps: number; commissionApproved: boolean },
  ) {
    const settings = await this.liveGiftsService.updateCommissionSettings({
      platformFeeBps: body.platformFeeBps,
      commissionApproved: body.commissionApproved,
      adminUserId: req.user!.userId,
    });
    return { success: true, data: settings };
  }

  @UseGuards(JwtAuthGuard)
  @Post('gifts/wallets/link')
  async linkMyWallet(
    @Req() req: AuthenticatedRequest,
    @Body() body: { solanaAddress: string; walletRole?: LinkedWalletRecord['walletRole'] },
  ) {
    const data = await this.liveGiftsService.linkUserWallet(
      req.user!.userId,
      body.solanaAddress,
      body.walletRole ?? 'LINKED',
    );
    return { success: true, data };
  }

  @UseGuards(JwtAuthGuard)
  @Get('gifts/wallets/me')
  async getMyLinkedWallets(@Req() req: AuthenticatedRequest) {
    const wallets = await this.liveGiftsService.getUserLinkedWallets(req.user!.userId);
    return { success: true, data: { userId: req.user!.userId, wallets } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('livestreams/:liveId/gifts/intent')
  async createPendingIntent(
    @Param('liveId') liveId: string,
    @Req() req: AuthenticatedRequest,
    @Headers('x-idempotency-key') idempotencyHeader: string | undefined,
    @Body() body: CreateGiftIntentDto,
  ) {
    const data = await this.liveGiftsService.createPendingGiftIntent(
      this.toSenderContext(req),
      liveId,
      {
        ...body,
        idempotencyKey: body.idempotencyKey ?? idempotencyHeader,
      },
    );
    return { success: true, data };
  }

  @UseGuards(JwtAuthGuard)
  @Post('livestreams/:liveId/gifts/confirm')
  async confirmGift(
    @Param('liveId') liveId: string,
    @Req() req: AuthenticatedRequest,
    @Headers('x-idempotency-key') idempotencyHeader: string | undefined,
    @Body() body: ConfirmLiveGiftDto,
  ) {
    const data = await this.liveGiftsService.confirmGiftTransfer(
      this.toSenderContext(req),
      liveId,
      {
        ...body,
        idempotencyKey: body.idempotencyKey ?? idempotencyHeader,
      },
    );
    return { success: true, data };
  }

  @Get('livestreams/:liveId/gifts')
  async getLivestreamGifts(
    @Param('liveId') liveId: string,
    @Query('creatorUserId') creatorUserId?: string,
  ) {
    const data = await this.liveGiftsService.getLivestreamGiftSummary(liveId, creatorUserId);
    return { success: true, data };
  }

  @Sse('livestreams/:liveId/gifts/events')
  streamVerifiedGiftEvents(@Param('liveId') liveId: string): Observable<{ data: unknown }> {
    return this.liveGiftsService.verifiedEvents$.pipe(
      filter((evt) => evt.liveId === liveId),
      map((evt) => ({ data: evt })),
    );
  }

  @UseGuards(JwtAuthGuard)
  @Post('livestreams/:liveId/gifts/events/verify')
  async verifyRealtimeGiftEvent(
    @Param('liveId') liveId: string,
    @Body() body: VerifiedRealtimeGiftEvent,
  ) {
    const valid =
      body?.liveId === liveId && (await this.liveGiftsService.validateRealtimeEvent(body));
    return { success: true, data: { valid } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('livestreams/:liveId/gifts/goals')
  async createGoal(
    @Param('liveId') liveId: string,
    @Req() req: AuthenticatedRequest,
    @Body()
    body: {
      title: string;
      goalType: 'JAP_TOTAL' | 'GIFT_COUNT';
      targetGiftId?: string | null;
      targetAmount: number;
    },
  ) {
    const goal = await this.liveGiftsService.createGoal(req.user!.userId, liveId, body);
    return { success: true, data: goal };
  }

  @UseGuards(JwtAuthGuard)
  @Post('livestreams/:liveId/battles')
  async createBattle(
    @Param('liveId') liveId: string,
    @Body()
    body: {
      leftCreatorId: string;
      leftCreatorName: string;
      rightCreatorId: string;
      rightCreatorName: string;
      durationSeconds: number;
    },
  ) {
    const battle = await this.liveGiftsService.createBattle(liveId, body);
    return { success: true, data: battle };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/rooms')
  async createBattleRoom(
    @Req() req: AuthenticatedRequest,
    @Body() body: CreateBattleRoomDto,
  ) {
    const data = await this.liveGiftsService.createBattleRoom(this.toSenderContext(req), body);
    return { success: true, data };
  }

  @UseGuards(JwtAuthGuard)
  @Get('battles/invitations/me')
  async getMyBattleInvitations(@Req() req: AuthenticatedRequest) {
    const items = await this.liveGiftsService.listMyBattleInvitations(req.user!.userId);
    return { success: true, data: { items } };
  }

  @Get('battles/history')
  async getBattleHistory(
    @Query('userId') userId?: string,
    @Query('liveId') liveId?: string,
    @Query('limit') limit?: string,
  ) {
    const parsedLimit = limit ? Number(limit) : 20;
    const items = await this.liveGiftsService.listBattleHistory({
      userId,
      liveId,
      limit: Number.isFinite(parsedLimit) ? parsedLimit : 20,
    });
    return { success: true, data: { items } };
  }

  @Get('livestreams/:liveId/battle-room')
  async getActiveBattleRoomForLive(@Param('liveId') liveId: string) {
    const room = await this.liveGiftsService.getActiveBattleRoomForLive(liveId);
    return { success: true, data: { room } };
  }

  @Get('battles/:battleId')
  async getBattleRoom(@Param('battleId') battleId: string) {
    const room = await this.liveGiftsService.getBattleRoom(battleId);
    return { success: true, data: { room } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/invitations/respond')
  async respondToBattleInvitation(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body() body: { accept: boolean },
  ) {
    const room = await this.liveGiftsService.respondToBattleInvitation(
      battleId,
      req.user!.userId,
      Boolean(body?.accept),
    );
    return { success: true, data: { room } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/join')
  async joinBattleRoom(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body() body: { liveId?: string },
  ) {
    const data = await this.liveGiftsService.joinBattleRoom(
      battleId,
      req.user!.userId,
      body?.liveId,
    );
    return { success: true, data };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/reconnect')
  async reconnectBattleRoom(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body() body: { liveId?: string },
  ) {
    const data = await this.liveGiftsService.reconnectBattleRoom(
      battleId,
      req.user!.userId,
      body?.liveId,
    );
    return { success: true, data };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/leave')
  async leaveBattleRoom(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body() body?: { disconnected?: boolean },
  ) {
    const room = await this.liveGiftsService.leaveBattleRoom(
      battleId,
      req.user!.userId,
      Boolean(body?.disconnected),
    );
    return { success: true, data: { room } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/start')
  async startBattleRoom(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body() body?: { durationSeconds?: number },
  ) {
    const room = await this.liveGiftsService.startBattleRoom(
      battleId,
      req.user!.userId,
      body?.durationSeconds,
    );
    return { success: true, data: { room } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/end')
  async endBattleRoom(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
  ) {
    const room = await this.liveGiftsService.endBattleRoom(battleId, req.user!.userId);
    return { success: true, data: { room } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/cancel')
  async cancelBattleRoom(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
  ) {
    const room = await this.liveGiftsService.cancelBattleRoom(battleId, req.user!.userId);
    return { success: true, data: { room } };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/media/session')
  async issueBattleMediaSession(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
  ) {
    const session = await this.liveGiftsService.issueBattleMediaSession(
      battleId,
      req.user!.userId,
    );
    return { success: true, data: { session } };
  }

  @Post('battles/:battleId/media/viewer-session')
  async issueViewerBattleMediaSession(
    @Param('battleId') battleId: string,
    @Body() body?: { viewerUserId?: string },
  ) {
    const session = await this.liveGiftsService.issueViewerBattleMediaSession(
      battleId,
      body?.viewerUserId,
    );
    return { success: true, data: { session } };
  }

  @Post('battles/livekit/webhook')
  async handleLiveKitWebhook(
    @Req() req: any,
    @Headers('authorization') authHeader: string,
  ) {
    const rawBody = req.rawBody ?? req.body;
    const result = await this.liveGiftsService.handleLiveKitWebhook(rawBody, authHeader ?? '');
    return { success: true, data: result };
  }

  @UseGuards(JwtAuthGuard)
  @Post('battles/:battleId/media/signal')
  async relayBattleSignal(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body()
    body: {
      toUserId?: string | null;
      signalType: BattleSfuSignalMessage['signalType'];
      payload: Record<string, unknown>;
    },
  ) {
    const signal = await this.liveGiftsService.relayBattleSignal(battleId, req.user!.userId, body);
    return { success: true, data: { signal } };
  }

  @UseGuards(JwtAuthGuard)
  @Patch('battles/:battleId/media/state')
  async updateBattleMediaState(
    @Param('battleId') battleId: string,
    @Req() req: AuthenticatedRequest,
    @Body()
    body: {
      audioMuted?: boolean;
      videoEnabled?: boolean;
      connectionState?: BattleConnectionState;
    },
  ) {
    const room = await this.liveGiftsService.updateBattleMediaState(
      battleId,
      req.user!.userId,
      body ?? {},
    );
    return { success: true, data: { room } };
  }

  @Sse('battles/:battleId/events')
  streamBattleRoomEvents(@Param('battleId') battleId: string): Observable<{ data: unknown }> {
    return this.liveGiftsService.battleRoomEvents$.pipe(
      filter((evt) => evt.battleId === battleId),
      map((evt) => ({ data: evt })),
    );
  }

  @Get('creators/:creatorId/gifts/dashboard')
  async getCreatorDashboard(@Param('creatorId') creatorId: string) {
    const dashboard = await this.liveGiftsService.getCreatorDashboard(creatorId);
    return { success: true, data: dashboard };
  }

  @UseGuards(JwtAuthGuard)
  @Get('supporters/me/gifts')
  async getMySupporterGiftHistory(
    @Req() req: AuthenticatedRequest,
    @Query('limit') limit?: string,
  ) {
    const parsedLimit = limit ? Number(limit) : 100;
    const data = await this.liveGiftsService.getSupporterHistory(
      req.user!.userId,
      Number.isFinite(parsedLimit) ? parsedLimit : 100,
    );
    return { success: true, data };
  }

  @Get('livestreams/:liveId/gifts/replay')
  async getReplayHighlights(
    @Param('liveId') liveId: string,
    @Query('allowReplay') allowReplay?: string,
  ) {
    const items = await this.liveGiftsService.getReplayHighlights(liveId, allowReplay !== 'false');
    return { success: true, data: { liveId, items } };
  }

  @UseGuards(JwtAuthGuard)
  @Get('gifts/staging/health')
  async getStagingHealth() {
    const data = await this.liveGiftsService.getStagingReadinessHealth();
    return { success: true, data };
  }
}

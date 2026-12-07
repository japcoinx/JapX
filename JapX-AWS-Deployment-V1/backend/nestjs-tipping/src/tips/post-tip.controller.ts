import { Body, Controller, Get, Headers, Param, Post, Req, UseGuards } from '@nestjs/common';
import { AuthenticatedRequest, JwtAuthGuard } from '../auth/jwt-auth.guard';
import { PostTipService, SubmitPostTipDto } from './post-tip.service';

@Controller()
export class PostTipController {
  constructor(private readonly postTipService: PostTipService) {}

  @UseGuards(JwtAuthGuard)
  @Post('posts/:postId/tips')
  async createPostTip(
    @Param('postId') postId: string,
    @Req() req: AuthenticatedRequest,
    @Headers('x-idempotency-key') idempotencyHeader: string | undefined,
    @Body() body: SubmitPostTipDto,
  ) {
    const senderUserId = req.user!.userId;
    return this.postTipService.submitPostTip(senderUserId, postId, {
      ...body,
      idempotencyKey: body.idempotencyKey ?? idempotencyHeader,
    });
  }

  @Get('posts/:postId/tips')
  async listPostTips(@Param('postId') postId: string) {
    const tips = await this.postTipService.getPostTips(postId);
    return { postId, tips };
  }

  @Get('users/:userId/tips/received')
  async listCreatorReceivedTips(@Param('userId') userId: string) {
    const tips = await this.postTipService.getCreatorReceivedTips(userId);
    return { userId, tips };
  }
}

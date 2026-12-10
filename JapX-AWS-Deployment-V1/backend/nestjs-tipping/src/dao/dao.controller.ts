import { Body, Controller, Get, Param, Post, Query, Req, UseGuards } from '@nestjs/common';
import { AuthenticatedRequest, JwtAuthGuard } from '../auth/jwt-auth.guard';
import { DaoService } from './dao.service';
import { CastDaoVoteDto } from './dao.types';

@Controller('dao')
export class DaoController {
  constructor(private readonly daoService: DaoService) {}

  @Get('causes')
  async listCauses(@Query('category') category?: string) {
    const data = await this.daoService.listCauses(category);
    return { success: true, data };
  }

  @Post('causes/:causeId/vote')
  @UseGuards(JwtAuthGuard)
  async castVote(
    @Req() req: AuthenticatedRequest,
    @Param('causeId') causeId: string,
    @Body() body: CastDaoVoteDto,
  ) {
    const result = await this.daoService.castVote(req.user!.userId, causeId, body);
    return { success: true, data: result.receipt, created: result.created };
  }

  @Get('votes/me')
  @UseGuards(JwtAuthGuard)
  async listMyVotes(@Req() req: AuthenticatedRequest) {
    const items = await this.daoService.listVotesForUser(req.user!.userId);
    return { success: true, data: { items } };
  }
}

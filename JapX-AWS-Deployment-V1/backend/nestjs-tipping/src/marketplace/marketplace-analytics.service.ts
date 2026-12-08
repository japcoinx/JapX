import { Injectable } from '@nestjs/common';
import { MarketplaceRepository } from './marketplace.repository';
import { JAP_DECIMALS, formatJapRaw } from './marketplace.types';

@Injectable()
export class MarketplaceAnalyticsService {
  constructor(private readonly repository: MarketplaceRepository) {}

  getCreatorDashboard(userId: string) {
    const listings = this.repository
      .listAllRawListings()
      .filter((l) => l.creatorUserId === userId);
    const sales = this.repository.listPurchasesBySeller(userId);
    const purchases = this.repository.listPurchasesByBuyer(userId);

    const totalViews = listings.reduce((acc, l) => acc + l.viewsCount, 0);
    const totalPreviews = listings.reduce((acc, l) => acc + l.previewPlaysCount, 0);
    const totalSalesCount = sales.length;
    const grossVolumeRaw = sales.reduce((acc, s) => acc + BigInt(s.totalPaidRaw), 0n);
    const platformFeesRaw = sales.reduce((acc, s) => acc + BigInt(s.platformFeeRaw), 0n);
    const netEarningsRaw = sales.reduce((acc, s) => acc + BigInt(s.sellerPayoutRaw), 0n);
    const royaltyEarningsRaw = sales.reduce((acc, s) => acc + BigInt(s.royaltyAmountRaw), 0n);
    const conversionRatePercent =
      totalViews > 0 ? Number(((totalSalesCount / totalViews) * 100).toFixed(2)) : 0;

    const myCollection = purchases.map((p) => ({
      purchase: p,
      certificate: this.repository.getLicenceCertificate(p.id),
      listing: this.repository.getRawListing(p.listingId),
    }));

    return {
      userId,
      summary: {
        totalListings: listings.length,
        publishedListings: listings.filter((l) => l.listingStatus === 'PUBLISHED').length,
        pendingReviewListings: listings.filter((l) => l.moderationStatus === 'PENDING_REVIEW').length,
        totalViews,
        totalPreviews,
        totalSalesCount,
        conversionRatePercent,
        grossVolumeRaw: grossVolumeRaw.toString(),
        grossVolumeFormatted: formatJapRaw(grossVolumeRaw, JAP_DECIMALS),
        platformFeesRaw: platformFeesRaw.toString(),
        platformFeesFormatted: formatJapRaw(platformFeesRaw, JAP_DECIMALS),
        netEarningsRaw: netEarningsRaw.toString(),
        netEarningsFormatted: formatJapRaw(netEarningsRaw, JAP_DECIMALS),
        royaltyEarningsRaw: royaltyEarningsRaw.toString(),
        royaltyEarningsFormatted: formatJapRaw(royaltyEarningsRaw, JAP_DECIMALS),
      },
      myListings: listings,
      mySales: sales,
      myCollection,
    };
  }

  getCreatorSales(userId: string) {
    const sales = this.repository.listPurchasesBySeller(userId);
    const grossVolumeRaw = sales.reduce((acc, s) => acc + BigInt(s.totalPaidRaw), 0n);
    const netEarningsRaw = sales.reduce((acc, s) => acc + BigInt(s.sellerPayoutRaw), 0n);
    return {
      sales,
      totalCount: sales.length,
      grossVolumeFormatted: formatJapRaw(grossVolumeRaw, JAP_DECIMALS),
      netEarningsFormatted: formatJapRaw(netEarningsRaw, JAP_DECIMALS),
    };
  }
}

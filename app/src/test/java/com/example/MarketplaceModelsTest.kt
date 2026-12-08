package com.example

import com.example.features.marketplace.model.MarketplaceFormatting
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigInteger

class MarketplaceModelsTest {

    @Test
    fun readableLicenceLabelsFormatCleanly() {
        assertEquals("Commercial Licence", MarketplaceFormatting.readableLicence("COMMERCIAL_LICENCE"))
        assertEquals("Magazine Cover Licence", MarketplaceFormatting.readableLicence("MAGAZINE_COVER_LICENCE"))
        assertEquals("Sync Licence", MarketplaceFormatting.readableLicence("SYNC_LICENCE"))
        assertEquals("Digital Collectible", MarketplaceFormatting.readableLicence("DIGITAL_COLLECTIBLE"))
        assertEquals("Exclusive Image Rights", MarketplaceFormatting.readableLicence("EXCLUSIVE_IMAGE_RIGHTS"))
    }

    @Test
    fun checkoutBreakdownUsesExactIntegerJapUnits() {
        // 1000 JAP at 6 decimals = 1_000_000_000 raw units, 5% fee = 50 JAP, 10% royalty = 95 JAP, seller = 855 JAP
        val breakdown = MarketplaceFormatting.calculateBreakdown(
            priceRaw = "1000000000",
            royaltyBps = 1000,
            decimals = 6
        )
        assertEquals(BigInteger.valueOf(50_000_000L), breakdown.platformFeeRaw)
        assertEquals(BigInteger.valueOf(95_000_000L), breakdown.royaltyAmountRaw)
        assertEquals(BigInteger.valueOf(855_000_000L), breakdown.sellerPayoutRaw)
        assertEquals("50", breakdown.formatUnits(breakdown.platformFeeRaw))
        assertEquals("95", breakdown.formatUnits(breakdown.royaltyAmountRaw))
        assertEquals("855", breakdown.formatUnits(breakdown.sellerPayoutRaw))
    }
}

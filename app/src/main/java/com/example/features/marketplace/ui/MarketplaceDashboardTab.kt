package com.example.features.marketplace.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.LicenceCertificateDto
import com.example.core.network.MarketplaceCreatorDashboardDto
import com.example.features.marketplace.model.DashboardSubTab
import com.example.features.marketplace.model.MarketplaceFormatting
import com.example.ui.theme.*

@Composable
fun MarketplaceDashboardTab(
    dashboard: MarketplaceCreatorDashboardDto?,
    activeSubTab: DashboardSubTab,
    isLoading: Boolean,
    latestCertificate: LicenceCertificateDto?,
    onSelectSubTab: (DashboardSubTab) -> Unit,
    onCreateListingClick: () -> Unit,
    onToggleForSale: (String, Boolean) -> Unit,
    onRemoveListing: (String) -> Unit,
    onViewCertificate: (String) -> Unit,
    onDismissCertificate: () -> Unit,
    onRefresh: () -> Unit
) {
    if (latestCertificate != null) {
        AlertDialog(
            onDismissRequest = onDismissCertificate,
            containerColor = Slate900,
            title = {
                Text(
                    text = "JapX Licence Certificate",
                    color = Gold400,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Code: ${latestCertificate.certificateCode}", color = Slate50, fontWeight = FontWeight.Bold)
                    Text("Asset: ${latestCertificate.assetTitle}", color = Slate200)
                    Text("Rights: ${latestCertificate.licenceDisplayLabel}", color = Emerald400)
                    Text("Territory: ${latestCertificate.territory} • ${latestCertificate.durationTerm}", color = Slate300, fontSize = 12.sp)
                    Text(latestCertificate.rightsSummary, color = Slate300, fontSize = 12.sp)
                    Text("Tx: ${latestCertificate.transactionSignature.take(24)}…", color = Slate400, fontSize = 11.sp)
                    latestCertificate.unlockedDownloadKey?.let { key ->
                        Text("Unlocked Delivery Key: $key", color = Gold400, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissCertificate) {
                    Text("Close", color = Gold400)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        ScrollableTabRow(
            selectedTabIndex = activeSubTab.ordinal,
            containerColor = Slate950,
            contentColor = Gold400,
            edgePadding = 0.dp,
            divider = {}
        ) {
            DashboardSubTab.entries.forEach { tab ->
                Tab(
                    selected = activeSubTab == tab,
                    onClick = { onSelectSubTab(tab) },
                    text = {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeSubTab == tab) Gold400 else Slate400
                        )
                    },
                    modifier = Modifier.testTag("marketplace_dashboard_tab_${tab.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading && dashboard == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Gold400)
            }
            return
        }

        if (dashboard == null) {
            Surface(
                color = Slate900,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Sign in to manage listings, sales, and acquired rights.", color = Slate200)
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950)
                    ) {
                        Text("Retry Load", fontWeight = FontWeight.Bold)
                    }
                }
            }
            return
        }

        when (activeSubTab) {
            DashboardSubTab.MY_LISTINGS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${dashboard.myListings.size} Creator Listings",
                        color = Slate200,
                        fontWeight = FontWeight.SemiBold
                    )
                    FilledTonalButton(
                        onClick = onCreateListingClick,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Gold600,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("marketplace_dashboard_new_listing_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create Listing", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Listing", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(dashboard.myListings, key = { it.id }) { item ->
                        Surface(
                            color = Slate900,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Slate800)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        "${MarketplaceFormatting.readableLicence(item.licenceType)} • ${item.priceJapFormatted} JAP",
                                        color = Gold400,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        "Status: ${item.listingStatus} • Moderation: ${item.moderationStatus} • Sales: ${item.purchasesCount}",
                                        color = Slate400,
                                        fontSize = 11.sp
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { onToggleForSale(item.id, item.isForSale) },
                                        modifier = Modifier.testTag("marketplace_toggle_sale_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (item.isForSale) Icons.Default.PauseCircleOutline else Icons.Default.PlayCircleOutline,
                                            contentDescription = if (item.isForSale) "Pause Listing" else "Activate Listing",
                                            tint = Gold400
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveListing(item.id) },
                                        modifier = Modifier.testTag("marketplace_remove_listing_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Remove Listing",
                                            tint = Rose400
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DashboardSubTab.MY_SALES -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(dashboard.mySales, key = { it.id }) { sale ->
                        Surface(color = Slate900, shape = RoundedCornerShape(12.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(sale.listingTitle, color = Slate50, fontWeight = FontWeight.Bold)
                                Text(
                                    "Net Payout: ${sale.sellerPayoutFormatted} JAP (Gross ${sale.totalPaidFormatted} JAP • Fee ${sale.platformFeeFormatted} JAP)",
                                    color = Emerald400,
                                    fontSize = 12.sp
                                )
                                Text(
                                    "Settlement: ${sale.settlementState} • Escrow: ${sale.escrowStatus}",
                                    color = Slate400,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            DashboardSubTab.MY_COLLECTION -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(dashboard.myCollection, key = { it.purchase.id }) { owned ->
                        Surface(color = Slate900, shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(owned.purchase.listingTitle, color = Slate50, fontWeight = FontWeight.Bold)
                                    Text(
                                        owned.certificate?.licenceDisplayLabel ?: "Verified Licence",
                                        color = Gold400,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        "Paid ${owned.purchase.totalPaidFormatted} JAP • ${owned.purchase.settlementState}",
                                        color = Slate400,
                                        fontSize = 11.sp
                                    )
                                }
                                TextButton(
                                    onClick = { onViewCertificate(owned.purchase.id) },
                                    modifier = Modifier.testTag("marketplace_view_cert_${owned.purchase.id}")
                                ) {
                                    Icon(Icons.Default.Badge, contentDescription = "View Certificate", tint = Gold400, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Certificate", color = Gold400, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            DashboardSubTab.ANALYTICS -> {
                val sum = dashboard.summary
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Net Earnings", "${sum.netEarningsFormatted} JAP", Emerald400, Modifier.weight(1f))
                        KpiCard("Gross Sales", "${sum.grossVolumeFormatted} JAP", Gold400, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Total Views", "${sum.totalViews}", Slate50, Modifier.weight(1f))
                        KpiCard("Preview Plays", "${sum.totalPreviews}", Slate50, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Conversion Rate", "${sum.conversionRatePercent}%", Gold400, Modifier.weight(1f))
                        KpiCard("Royalties Earned", "${sum.royaltyEarningsFormatted} JAP", Emerald400, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Surface(
        color = Slate900,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Slate800),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = Slate400, fontSize = 11.sp)
            Text(value, color = valueColor, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

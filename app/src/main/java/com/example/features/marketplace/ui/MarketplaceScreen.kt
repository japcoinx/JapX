package com.example.features.marketplace.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.core.network.MarketplaceListingDto
import com.example.features.marketplace.model.MarketplaceFormatting
import com.example.features.marketplace.model.MarketplaceSortOption
import com.example.features.marketplace.model.MarketplaceTopTab
import com.example.ui.components.JapXBrandLogo
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    onBack: () -> Unit = {},
    onNavigateToWallet: () -> Unit = {},
    onNavigateToCreatorProfile: (String) -> Unit = {},
    viewModel: MarketplaceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val licenceFilters = listOf(
        "ALL" to "All Rights",
        "COMMERCIAL_LICENCE" to "Commercial",
        "EXCLUSIVE_LICENCE" to "Exclusive",
        "MAGAZINE_COVER_LICENCE" to "Cover Rights",
        "SYNC_LICENCE" to "Sync",
        "DIGITAL_COLLECTIBLE" to "Collectible"
    )

    Scaffold(
        containerColor = Slate950,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("marketplace_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Slate50
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        JapXBrandLogo(modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "JAPX MARKETPLACE",
                                color = Slate50,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = "Discover. Create. Own. License. Earn.",
                                color = Gold400,
                                fontSize = 11.sp
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (state.activeTab == MarketplaceTopTab.MY_MARKETPLACE) {
                                viewModel.refreshDashboard()
                            } else {
                                viewModel.refreshCatalog()
                            }
                        },
                        modifier = Modifier.testTag("marketplace_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Marketplace",
                            tint = Gold400
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.openUploadSheet() },
                containerColor = Gold600,
                contentColor = Slate950,
                modifier = Modifier.testTag("marketplace_create_listing_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "List Digital Asset")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = state.activeTab.ordinal,
                containerColor = Slate950,
                contentColor = Gold400,
                edgePadding = 16.dp,
                divider = {}
            ) {
                MarketplaceTopTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = tab.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.activeTab == tab) Gold400 else Slate400
                            )
                        },
                        modifier = Modifier.testTag("marketplace_top_tab_${tab.name.lowercase()}")
                    )
                }
            }

            if (!state.statusMessage.isNullOrBlank()) {
                Surface(
                    color = Emerald600.copy(alpha = 0.2f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = state.statusMessage!!,
                        color = Emerald400,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (state.activeTab == MarketplaceTopTab.MY_MARKETPLACE) {
                MarketplaceDashboardTab(
                    dashboard = state.dashboard,
                    activeSubTab = state.activeDashboardTab,
                    isLoading = state.isLoading,
                    latestCertificate = state.latestCertificate,
                    onSelectSubTab = viewModel::selectDashboardTab,
                    onCreateListingClick = viewModel::openUploadSheet,
                    onToggleForSale = viewModel::toggleListingForSale,
                    onRemoveListing = viewModel::removeListing,
                    onViewCertificate = viewModel::viewPurchaseCertificate,
                    onDismissCertificate = viewModel::dismissCertificate,
                    onRefresh = viewModel::refreshDashboard
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(2) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Live Wallet JAP Pill
                            Surface(
                                color = Slate900,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToWallet() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Spendable JAP Balance", color = Slate300, fontSize = 12.sp)
                                    Text(
                                        text = if (state.isWalletAuthenticated) {
                                            "${"%.4f".format(state.spendableTotalJap)} JAP"
                                        } else {
                                            "Connect Wallet ->"
                                        },
                                        color = Gold400,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Slate400) },
                                placeholder = { Text("Search NFTs, music rights, models, video…", color = Slate400, fontSize = 13.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Gold400,
                                    unfocusedBorderColor = Slate700,
                                    focusedTextColor = Slate50,
                                    unfocusedTextColor = Slate50
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("marketplace_search_input")
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(licenceFilters) { (code, label) ->
                                    FilterChip(
                                        selected = state.selectedLicenceFilter == code,
                                        onClick = { viewModel.updateLicenceFilter(code) },
                                        label = { Text(label, fontSize = 12.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Gold600,
                                            selectedLabelColor = Slate950,
                                            containerColor = Slate800,
                                            labelColor = Slate200
                                        ),
                                        border = null
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = state.verifiedOnly,
                                    onClick = viewModel::toggleVerifiedOnly,
                                    label = { Text("Verified Sellers", fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Emerald600,
                                        selectedLabelColor = Slate50,
                                        containerColor = Slate800,
                                        labelColor = Slate300
                                    ),
                                    border = null,
                                    modifier = Modifier.testTag("marketplace_verified_filter_chip")
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MarketplaceSortOption.entries.forEach { opt ->
                                        val selected = state.sortOption == opt
                                        TextButton(
                                            onClick = { viewModel.updateSortOption(opt) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = opt.label.substringBefore(":"),
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) Gold400 else Slate400
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.featuredVerifiedSellers.isNotEmpty()) {
                                Text("Featured Verified Sellers", color = Slate200, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(state.featuredVerifiedSellers) { seller ->
                                        AssistChip(
                                            onClick = { onNavigateToCreatorProfile(seller.creatorUserId) },
                                            label = { Text(seller.creatorHandle, color = Slate50, fontSize = 12.sp) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.Verified,
                                                    contentDescription = "Verified",
                                                    tint = Emerald400,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.isLoading && state.listings.isEmpty()) {
                        item(span = { GridItemSpan(2) }) {
                            Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Gold400)
                            }
                        }
                    } else if (state.listings.isEmpty()) {
                        item(span = { GridItemSpan(2) }) {
                            Surface(
                                color = Slate900,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = state.errorMessage ?: "No verified live listings match this filter yet.",
                                        color = Slate300,
                                        fontSize = 14.sp
                                    )
                                    Button(
                                        onClick = { viewModel.openUploadSheet() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950)
                                    ) {
                                        Text("Be the First to List", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(state.listings, key = { it.id }) { listing ->
                            MarketplaceAssetCard(
                                listing = listing,
                                onOpenDetail = { viewModel.openDetail(listing) },
                                onAcquireClick = { viewModel.openCheckout(listing) }
                            )
                        }
                    }
                }
            }
        }
    }

    state.selectedListingForDetail?.let { detailListing ->
        MarketplaceDetailSheet(
            listing = detailListing,
            onDismiss = viewModel::closeDetail,
            onBuyOrLicenseClick = viewModel::openCheckout,
            onCreatorClick = onNavigateToCreatorProfile,
            onTrackPreview = viewModel::trackPreviewPlay,
            onReportListing = viewModel::reportListing
        )
    }

    state.selectedListingForCheckout?.let { checkoutListing ->
        MarketplaceCheckoutSheet(
            listing = checkoutListing,
            spendableSolJap = state.spendableSolJap,
            spendableEthJap = state.spendableEthJap,
            isWalletAuthenticated = state.isWalletAuthenticated,
            isSubmitting = state.isSubmitting,
            latestCertificate = state.latestCertificate,
            errorMessage = state.errorMessage,
            onDismiss = viewModel::closeCheckout,
            onConfirmPurchase = viewModel::submitPurchase,
            onNavigateToWallet = {
                viewModel.closeCheckout()
                onNavigateToWallet()
            }
        )
    }

    if (state.isUploadSheetOpen) {
        MarketplaceUploadSheet(
            configuredContracts = state.configuredNftContracts,
            isSubmitting = state.isSubmitting,
            errorMessage = state.errorMessage,
            onDismiss = viewModel::closeUploadSheet,
            onSubmitUpload = { form, previewUri, masterUri, releaseDocUri ->
                viewModel.submitListingUpload(context, form, previewUri, masterUri, releaseDocUri)
            }
        )
    }
}

@Composable
private fun MarketplaceAssetCard(
    listing: MarketplaceListingDto,
    onOpenDetail: () -> Unit,
    onAcquireClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Slate800),
        onClick = onOpenDetail,
        modifier = Modifier.testTag("marketplace_asset_card_${listing.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Slate800)
            ) {
                AsyncImage(
                    model = listing.previewImageUrl,
                    contentDescription = listing.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .align(Alignment.TopStart)
                ) {
                    Text(
                        text = MarketplaceFormatting.readableLicence(listing.licenceType),
                        color = Gold400,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (listing.nft?.mintStatus == "MINTED") {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Emerald600.copy(alpha = 0.9f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .align(Alignment.BottomStart)
                    ) {
                        Text("On-Chain NFT", color = Slate50, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = listing.title,
                    color = Slate50,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(listing.creatorHandle, color = Slate400, fontSize = 11.sp, maxLines = 1)
                    if (listing.isVerifiedSeller && listing.verificationStatus == "VERIFIED") {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified Seller",
                            tint = Emerald400,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Text(
                    text = "${listing.priceJapFormatted} JAP",
                    color = Gold400,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAcquireClick,
                    enabled = listing.isForSale && listing.supplyRemaining > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold600,
                        contentColor = Slate950,
                        disabledContainerColor = Slate700
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .testTag("marketplace_card_buy_${listing.id}")
                ) {
                    Text(
                        text = if (listing.isForSale && listing.supplyRemaining > 0) "Buy / License" else "Sold Out",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

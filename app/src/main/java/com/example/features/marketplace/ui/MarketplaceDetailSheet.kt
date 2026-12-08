package com.example.features.marketplace.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.network.MarketplaceListingDto
import com.example.features.marketplace.model.MarketplaceFormatting
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceDetailSheet(
    listing: MarketplaceListingDto,
    onDismiss: () -> Unit,
    onBuyOrLicenseClick: (MarketplaceListingDto) -> Unit,
    onCreatorClick: (String) -> Unit,
    onTrackPreview: (String) -> Unit,
    onReportListing: (String, String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("IP_OWNERSHIP_DISPUTE") }
    var reportDetails by remember { mutableStateOf("") }
    var previewPlaying by remember { mutableStateOf(false) }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            containerColor = Slate900,
            title = { Text("Report Listing", color = Slate50, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Report policy violations (nudity, minor safety, stolen IP, or deceptive rights).",
                        color = Slate300,
                        fontSize = 13.sp
                    )
                    listOf(
                        "IP_OWNERSHIP_DISPUTE" to "Stolen / Unauthorized IP",
                        "NUDITY_OR_EXPLICIT" to "Nudity or Explicit Content",
                        "MISLEADING_LICENCE" to "Misleading Rights Terms"
                    ).forEach { (code, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = reportReason == code,
                                onClick = { reportReason = code },
                                colors = RadioButtonDefaults.colors(selectedColor = Gold400)
                            )
                            Text(label, color = Slate100, fontSize = 13.sp)
                        }
                    }
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        label = { Text("Details") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("marketplace_report_details_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold400,
                            unfocusedBorderColor = Slate700,
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reportDetails.isNotBlank()) {
                            onReportListing(listing.id, reportReason, reportDetails)
                            showReportDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Rose600),
                    modifier = Modifier.testTag("marketplace_submit_report_button")
                ) {
                    Text("Submit Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel", color = Slate400)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Slate800)
            ) {
                AsyncImage(
                    model = listing.previewImageUrl,
                    contentDescription = listing.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Slate950.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = MarketplaceFormatting.readableAssetType(listing.assetType),
                        color = Gold400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (listing.assetType == "MUSIC" || listing.assetType == "VIDEO") {
                    FilledTonalButton(
                        onClick = {
                            previewPlaying = !previewPlaying
                            onTrackPreview(listing.id)
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Slate950.copy(alpha = 0.85f),
                            contentColor = Gold400
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .testTag("marketplace_preview_button")
                    ) {
                        Icon(
                            imageVector = if (listing.assetType == "MUSIC") Icons.Default.AudioFile else Icons.Default.PlayArrow,
                            contentDescription = "Protected Preview",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (previewPlaying) "Preview Active (Protected)" else "Protected Preview", fontSize = 12.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = listing.title,
                        color = Slate50,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = { onCreatorClick(listing.creatorUserId) },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.testTag("marketplace_detail_creator_button")
                    ) {
                        Text(listing.creatorHandle, color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (listing.isVerifiedSeller && listing.verificationStatus == "VERIFIED") {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Seller",
                                tint = Emerald400,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${listing.priceJapFormatted} JAP",
                        color = Gold400,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${listing.supplyRemaining} of ${listing.supplyTotal} available",
                        color = Slate400,
                        fontSize = 11.sp
                    )
                }
            }

            if (listing.description.isNotBlank()) {
                Text(listing.description, color = Slate300, fontSize = 14.sp, lineHeight = 20.sp)
            }

            // Rights & Licence Card
            Surface(
                color = Slate800,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Licence Scope",
                            tint = Gold400,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = MarketplaceFormatting.readableLicence(listing.licenceType),
                            color = Slate50,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = listing.rightsSummary.ifBlank { "Standard JapX marketplace rights schedule." },
                        color = Slate300,
                        fontSize = 13.sp
                    )
                    if (listing.copyrightNotice.isNotBlank()) {
                        Text(
                            text = listing.copyrightNotice,
                            color = Slate400,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "Creator Royalty on Secondary / Split: ${listing.royaltyBps / 100}%",
                        color = Emerald400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Asset-Specific Verification Disclosures
            listing.musicRights?.let { music ->
                Surface(color = Slate800.copy(alpha = 0.7f), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Music Rights Disclosure", color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Artist: ${music.artistName} • Track: ${music.trackTitle}", color = Slate200, fontSize = 12.sp)
                        Text(
                            "Master Split: ${music.masterSplitBps / 100}% • Publishing Split: ${music.publishingSplitBps / 100}% • Territory: ${music.territory}",
                            color = Slate300,
                            fontSize = 12.sp
                        )
                        Text(
                            "Full high-res master stays locked until verified settlement.",
                            color = Emerald400,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            listing.photoRights?.let { photo ->
                Surface(color = Slate800.copy(alpha = 0.7f), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("JAPX Models & Cover Rights", color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Model: ${photo.modelName} • Photographer: ${photo.photographerName}", color = Slate200, fontSize = 12.sp)
                        Text("Usage: ${photo.usageScope} (${photo.territory}, ${photo.durationTerm})", color = Slate300, fontSize = 12.sp)
                        Text(
                            "18+ Adult Consent Verified • Release ID: ${photo.modelReleaseId}",
                            color = Emerald400,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            listing.videoRights?.let { video ->
                Surface(color = Slate800.copy(alpha = 0.7f), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Video Media Specifications", color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${video.resolution} • ${video.frameRate} fps • ${video.durationSeconds}s • ${video.aspectRatio}",
                            color = Slate200,
                            fontSize = 12.sp
                        )
                        Text("Territory: ${video.territory} • Term: ${video.durationTerm}", color = Slate300, fontSize = 12.sp)
                    }
                }
            }

            listing.nft?.let { nft ->
                Surface(color = Slate800.copy(alpha = 0.7f), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "On-chain status", tint = if (nft.mintStatus == "MINTED") Emerald400 else Gold400, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "On-Chain NFT (${nft.tokenStandard} on ${nft.network}) — ${nft.mintStatus}",
                                color = Slate50,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("Contract: ${nft.contractAddress}", color = Slate300, fontSize = 11.sp)
                        nft.tokenId?.let { Text("Token ID: #$it", color = Emerald400, fontSize = 12.sp) }
                        Text("SHA-256 Content Hash: ${nft.contentHash.take(18)}…", color = Slate400, fontSize = 11.sp)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showReportDialog = true },
                    border = BorderStroke(1.dp, Slate700),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("marketplace_detail_report_button")
                ) {
                    Icon(Icons.Default.Flag, contentDescription = "Report", tint = Rose400, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Report", color = Slate200)
                }

                Button(
                    onClick = { onBuyOrLicenseClick(listing) },
                    enabled = listing.isForSale && listing.supplyRemaining > 0 && listing.moderationStatus == "APPROVED",
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold600,
                        contentColor = Slate950,
                        disabledContainerColor = Slate700
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("marketplace_detail_buy_button")
                ) {
                    Text(
                        text = if (listing.isForSale && listing.supplyRemaining > 0) {
                            "Acquire Rights (${listing.priceJapFormatted} JAP)"
                        } else {
                            "Unavailable"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

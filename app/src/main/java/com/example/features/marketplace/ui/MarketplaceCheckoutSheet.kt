package com.example.features.marketplace.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.network.LicenceCertificateDto
import com.example.core.network.MarketplaceListingDto
import com.example.features.marketplace.model.MarketplaceFormatting
import com.example.ui.theme.*
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceCheckoutSheet(
    listing: MarketplaceListingDto,
    spendableSolJap: Double,
    spendableEthJap: Double,
    isWalletAuthenticated: Boolean,
    isSubmitting: Boolean,
    latestCertificate: LicenceCertificateDto?,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirmPurchase: (MarketplaceListingDto, Boolean) -> Unit,
    onNavigateToWallet: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var licenceAccepted by remember { mutableStateOf(false) }

    val availableAssetJap = if (listing.paymentAssetId == "eth_jap") spendableEthJap else spendableSolJap
    val priceBigDec = listing.priceJapFormatted.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val hasSufficientBalance = isWalletAuthenticated &&
        BigDecimal.valueOf(availableAssetJap) >= priceBigDec &&
        priceBigDec > BigDecimal.ZERO

    val breakdown = remember(listing.priceJapRaw, listing.royaltyBps, listing.priceJapDecimals) {
        MarketplaceFormatting.calculateBreakdown(
            priceRaw = listing.priceJapRaw,
            royaltyBps = listing.royaltyBps,
            decimals = listing.priceJapDecimals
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
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (latestCertificate != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Settlement Complete",
                        tint = Emerald400,
                        modifier = Modifier.size(60.dp)
                    )
                    Text(
                        text = "On-Chain Settlement Confirmed",
                        color = Slate50,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Certificate Code: ${latestCertificate.certificateCode}",
                        color = Gold400,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = Slate800,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Asset: ${latestCertificate.assetTitle}", color = Slate50, fontWeight = FontWeight.SemiBold)
                            Text("Licence: ${latestCertificate.licenceDisplayLabel}", color = Gold400, fontSize = 13.sp)
                            Text("Territory: ${latestCertificate.territory} • Term: ${latestCertificate.durationTerm}", color = Slate300, fontSize = 12.sp)
                            Text(latestCertificate.rightsSummary, color = Slate300, fontSize = 12.sp)
                            Text("Tx Proof: ${latestCertificate.transactionSignature.take(22)}…", color = Slate400, fontSize = 11.sp)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("marketplace_checkout_done_button")
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "JapX Wallet Checkout",
                        color = Slate50,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Turnkey Hardware Signing",
                            tint = Emerald400,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Turnkey Signed", color = Emerald400, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = listing.previewImageUrl,
                        contentDescription = listing.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Slate800)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(listing.title, color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Creator: ${listing.creatorHandle} (${listing.network})", color = Slate400, fontSize = 12.sp)
                    }
                }

                Surface(
                    color = Slate800,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = MarketplaceFormatting.readableLicence(listing.licenceType),
                            color = Gold400,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = listing.rightsSummary,
                            color = Slate300,
                            fontSize = 13.sp
                        )
                    }
                }

                HorizontalDivider(color = Slate800)

                CheckoutRow("Total Asset Price", "${listing.priceJapFormatted} JAP", Gold400, isTotal = true)
                CheckoutRow("Creator Payout", "${breakdown.formatUnits(breakdown.sellerPayoutRaw)} JAP", Slate200)
                CheckoutRow("Collaborator / Royalty Split", "${breakdown.formatUnits(breakdown.royaltyAmountRaw)} JAP", Slate300)
                CheckoutRow("Platform Service Fee (5%)", "${breakdown.formatUnits(breakdown.platformFeeRaw)} JAP", Slate400)

                HorizontalDivider(color = Slate800)

                Surface(
                    color = if (hasSufficientBalance) Slate800 else Rose600.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Available ${listing.network} JAP Balance",
                                color = Slate300,
                                fontSize = 12.sp
                            )
                            Text(
                                text = if (isWalletAuthenticated) "${"%.4f".format(availableAssetJap)} JAP" else "Wallet not signed in",
                                color = if (hasSufficientBalance) Emerald400 else Rose400,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!hasSufficientBalance) {
                            TextButton(
                                onClick = onNavigateToWallet,
                                modifier = Modifier.testTag("marketplace_checkout_fund_wallet_button")
                            ) {
                                Icon(Icons.Default.AccountBalanceWallet, contentDescription = "Open Wallet", tint = Gold400, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add JAP", color = Gold400, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = Rose600.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = "Error", tint = Rose400, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(errorMessage, color = Rose400, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = licenceAccepted,
                        onCheckedChange = { licenceAccepted = it },
                        colors = CheckboxDefaults.colors(checkedColor = Gold400),
                        modifier = Modifier.testTag("marketplace_checkout_accept_terms_checkbox")
                    )
                    Text(
                        text = "I have reviewed and accept the ${MarketplaceFormatting.readableLicence(listing.licenceType)} terms and non-reversible on-chain JAP settlement.",
                        color = Slate300,
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = { onConfirmPurchase(listing, licenceAccepted) },
                    enabled = !isSubmitting && hasSufficientBalance && licenceAccepted,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold600,
                        contentColor = Slate950,
                        disabledContainerColor = Slate700,
                        disabledContentColor = Slate400
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("marketplace_checkout_confirm_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Slate50,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Signing & Verifying On-Chain…", fontWeight = FontWeight.Bold)
                    } else {
                        Text(
                            text = when {
                                !isWalletAuthenticated -> "Sign In to Wallet First"
                                !hasSufficientBalance -> "Insufficient JAP Balance"
                                !licenceAccepted -> "Accept Licence Terms to Continue"
                                else -> "Sign & Pay ${listing.priceJapFormatted} JAP"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CheckoutRow(
    label: String,
    value: String,
    valueColor: Color = Slate50,
    isTotal: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (isTotal) Slate50 else Slate300,
            fontSize = if (isTotal) 15.sp else 13.sp,
            fontWeight = if (isTotal) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = if (isTotal) 17.sp else 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

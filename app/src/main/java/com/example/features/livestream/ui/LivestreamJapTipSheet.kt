package com.example.features.livestream.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.SolanaMintInfo
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletUiState
import com.example.features.wallet.ui.TokenLogo
import com.example.services.tipping.LiveTipQuote
import com.example.services.tipping.LiveTipService
import com.example.services.tipping.TipExecutionResult
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Rose400
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.launch
import java.math.BigInteger

/**
 * Exclusive Livestream Solana $JAP Tip Sheet.
 * Intentionally omits any asset selector so livestream tipping uses ONLY verified Solana $JAP.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivestreamJapTipSheet(
    liveId: String,
    creatorUserId: String,
    creatorSolanaAddress: String?,
    walletState: WalletUiState,
    liveTipService: LiveTipService = remember { LiveTipService() },
    onTipConfirmed: (TipExecutionResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var mintInfo by remember { mutableStateOf<SolanaMintInfo?>(null) }
    var liveRawBalance by remember { mutableStateOf<BigInteger?>(null) }
    var isLoadingBalance by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var tipAmountInput by remember { mutableStateOf("") }
    var isPreparingQuote by remember { mutableStateOf(false) }
    var pendingQuote by remember { mutableStateOf<LiveTipQuote?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var confirmedResult by remember { mutableStateOf<TipExecutionResult?>(null) }

    val loadViewerBalance: () -> Unit = {
        coroutineScope.launch {
            isLoadingBalance = true
            loadError = null
            liveTipService.loadViewerLiveJapState()
                .onSuccess { (info, raw) ->
                    mintInfo = info
                    liveRawBalance = raw
                }
                .onFailure { err ->
                    loadError = err.localizedMessage ?: "Unable to verify Solana JAP mint and live balance."
                }
            isLoadingBalance = false
        }
    }

    LaunchedEffect(liveId, walletState.isAuthenticated, walletState.solanaAddress) {
        loadViewerBalance()
    }

    val decimals = mintInfo?.decimals ?: 6
    val formattedLiveJap = liveRawBalance?.let {
        WalletAssetRegistry.formatTokenBalance(it, decimals)
    } ?: "--"
    val parsedRawInput = remember(tipAmountInput, decimals) {
        WalletAssetRegistry.parseExactDecimalToRawUnits(tipAmountInput, decimals)
    }
    val hasValidPositiveAmount = parsedRawInput != null && parsedRawInput > BigInteger.ZERO
    val exceedsLiveBalance = liveRawBalance != null && parsedRawInput != null && parsedRawInput > liveRawBalance!!

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        containerColor = Slate950,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate700) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (confirmedResult != null) {
                val res = confirmedResult!!
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Tip Confirmed",
                    tint = Emerald400,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Livestream JAP Tip Confirmed!",
                    color = Slate50,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Sent ${res.formattedAmount} JAP on Solana Mainnet",
                    color = Gold400,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = res.transactionSignature,
                    color = Emerald400,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center
                )
                res.backendSyncWarning?.let { warning ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "On-chain confirmed (ledger sync note: $warning)",
                        color = Slate400,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.explorerUrl)))
                        }
                    },
                    border = BorderStroke(1.dp, Gold500),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Gold400)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View on Solscan", color = Gold400, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Done", color = Slate50, fontWeight = FontWeight.Bold)
                }
            } else {
                // Header: Official JAP — Solana branding only (NO asset picker)
                Surface(
                    color = Slate900,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TokenLogo(asset = WalletAssetRegistry.SOLANA_JAP, size = 46.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "JAP — Solana",
                                    color = Slate50,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = "Verified Solana Mint",
                                    tint = Emerald400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = buildString {
                                    append("Solana Mainnet")
                                    mintInfo?.let {
                                        append(" · ")
                                        append(if (it.isToken2022) "Token-2022" else "SPL Token")
                                        append(" · ")
                                        append("${it.decimals}d")
                                    }
                                },
                                color = Gold400,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        IconButton(
                            onClick = loadViewerBalance,
                            enabled = !isLoadingBalance && !isSubmitting,
                            modifier = Modifier.testTag("live_tip_refresh_balance_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh JAP Balance", tint = Gold400)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Live Balance & Creator Recipient Card
                Surface(
                    color = Slate900.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Slate800),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Available Solana JAP", color = Slate400, fontSize = 12.sp)
                            if (isLoadingBalance) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        color = Gold400,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Fetching live RPC…", color = Slate400, fontSize = 12.sp)
                                }
                            } else {
                                Text(
                                    text = "$formattedLiveJap JAP",
                                    color = Emerald400,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Creator Solana Wallet", color = Slate400, fontSize = 12.sp)
                            Text(
                                text = creatorSolanaAddress?.takeIf { it.isNotBlank() }?.let {
                                    "${it.take(8)}…${it.takeLast(6)}"
                                } ?: "Unavailable",
                                color = if (creatorSolanaAddress.isNullOrBlank()) Rose400 else Slate300,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                if (loadError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = loadError!!,
                        color = Rose400,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Preset JAP Amounts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("5", "10", "25", "100").forEach { preset ->
                        val selected = tipAmountInput == preset
                        Surface(
                            color = if (selected) Gold600 else Slate900,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (selected) Gold400 else Slate800),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    tipAmountInput = preset
                                    submitError = null
                                }
                                .testTag("live_tip_preset_$preset")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "$preset",
                                    color = if (selected) Slate950 else Slate50,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "JAP",
                                    color = if (selected) Slate950 else Gold400,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = tipAmountInput,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) {
                            tipAmountInput = filtered
                            submitError = null
                        }
                    },
                    placeholder = { Text("Enter custom JAP amount", color = Slate500) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    leadingIcon = {
                        Text(
                            text = "JAP",
                            color = Gold400,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, end = 6.dp)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700,
                        focusedContainerColor = Slate900,
                        unfocusedContainerColor = Slate900
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_tip_amount_input")
                )

                if (exceedsLiveBalance) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Amount exceeds your available Solana JAP balance ($formattedLiveJap JAP).",
                        color = Rose400,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (submitError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = submitError!!,
                        color = Rose400,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        coroutineScope.launch {
                            isPreparingQuote = true
                            submitError = null
                            liveTipService.prepareLiveTip(
                                liveId = liveId,
                                creatorUserId = creatorUserId,
                                creatorSolanaAddress = creatorSolanaAddress,
                                amountInput = tipAmountInput
                            ).onSuccess { quote ->
                                pendingQuote = quote
                            }.onFailure { err ->
                                submitError = err.localizedMessage ?: "Unable to prepare Solana JAP tip."
                            }
                            isPreparingQuote = false
                        }
                    },
                    enabled = !isLoadingBalance &&
                        !isPreparingQuote &&
                        !isSubmitting &&
                        walletState.isAuthenticated &&
                        mintInfo?.isVerified == true &&
                        hasValidPositiveAmount &&
                        !exceedsLiveBalance,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("live_tip_review_button")
                ) {
                    if (isPreparingQuote || isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Slate950,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isSubmitting) "Signing & Confirming…" else "Checking Fees…",
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = if (tipAmountInput.isNotBlank() && hasValidPositiveAmount) {
                                "Review $tipAmountInput JAP Tip"
                            } else {
                                "TIP WITH JAP"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    if (pendingQuote != null) {
        val quote = pendingQuote!!
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) pendingQuote = null },
            containerColor = Slate900,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TokenLogo(asset = WalletAssetRegistry.SOLANA_JAP, size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Confirm Solana JAP Tip", color = Slate50, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Asset", color = Slate400, fontSize = 13.sp)
                        Text("JAP — Solana", color = Gold400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tip Amount", color = Slate400, fontSize = 13.sp)
                        Text("${quote.requestedAmountFormatted} JAP", color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Solana Fee", color = Slate400, fontSize = 13.sp)
                        Text(
                            "${quote.totalSolFeeRequired.stripTrailingZeros().toPlainString()} SOL",
                            color = Slate300,
                            fontSize = 13.sp
                        )
                    }
                    if (quote.transferPlan.needsAtaCreation) {
                        Text(
                            text = "Note: Includes ~${quote.ataCreationRentSol.stripTrailingZeros().toPlainString()} SOL refundable rent to initialize the creator's JAP token account (ATA).",
                            color = Gold400,
                            fontSize = 11.sp
                        )
                    }
                    Text("Creator Solana Address:", color = Slate400, fontSize = 12.sp)
                    Text(
                        text = quote.creatorSolanaAddress,
                        color = Slate50,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        coroutineScope.launch {
                            isSubmitting = true
                            submitError = null
                            pendingQuote = null
                            liveTipService.sendLiveTip(
                                liveId = quote.liveId,
                                creatorUserId = quote.creatorUserId,
                                creatorSolanaAddress = quote.creatorSolanaAddress,
                                amountInput = quote.requestedAmountFormatted
                            ).onSuccess { result ->
                                confirmedResult = result
                                onTipConfirmed(result)
                                Toast.makeText(
                                    context,
                                    "Confirmed ${result.formattedAmount} JAP tip!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }.onFailure { err ->
                                submitError = err.localizedMessage ?: "Solana JAP transfer failed."
                            }
                            isSubmitting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    modifier = Modifier.testTag("live_tip_confirm_sign_button")
                ) {
                    Text("Sign & Confirm", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !isSubmitting, onClick = { pendingQuote = null }) {
                    Text("Cancel", color = Slate400)
                }
            }
        )
    }
}

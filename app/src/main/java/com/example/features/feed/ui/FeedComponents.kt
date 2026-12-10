package com.example.features.feed.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.data.VideoCommentEntity
import com.example.services.notifications.NotificationService
import com.example.services.video.VideoModel
import com.example.services.wallet.WalletService
import com.example.ui.components.shimmerEffect
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.ui.TokenLogo
import com.example.services.tipping.EligiblePostTipAsset
import com.example.services.tipping.PostTipQuote
import com.example.services.tipping.PostTipService
import com.example.services.tipping.TipExecutionResult
import com.example.ui.theme.Rose400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Purple400
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigInteger

@Composable
fun FeedSkeleton() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Slate950.copy(alpha = 0.8f)),
                        startY = 0f,
                        endY = 2000f
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .shimmerEffect()
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
                .fillMaxWidth(0.7f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .shimmerEffect()
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .height(20.dp)
                        .width(120.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmerEffect()
                )
            }
            Box(
                modifier = Modifier
                    .height(16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .shimmerEffect()
            )
            Box(
                modifier = Modifier
                    .height(16.dp)
                    .fillMaxWidth(0.6f)
                    .clip(RoundedCornerShape(4.dp))
                    .shimmerEffect()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoCommentsBottomSheet(
    video: VideoModel,
    comments: List<VideoCommentEntity>,
    onAddComment: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 520.dp)
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = "Comments (${comments.size})",
                color = Slate50,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Slate800)

            if (comments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No comments yet. Be the first to comment!",
                        color = Slate400,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(comments, key = { it.id }) { comment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Slate800),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = comment.authorName.removePrefix("@").take(1).uppercase(),
                                    color = Gold400,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = comment.authorName,
                                    color = Slate300,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = comment.text,
                                    color = Slate50,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Slate800)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = { Text("Add a comment...", color = Slate500, fontSize = 14.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("video_comment_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Slate950,
                        unfocusedContainerColor = Slate950,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700,
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (commentText.isNotBlank()) {
                            onAddComment(commentText.trim())
                            commentText = ""
                        }
                    },
                    enabled = commentText.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (commentText.isNotBlank()) Gold500 else Slate800)
                        .testTag("send_comment_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send comment",
                        tint = if (commentText.isNotBlank()) Slate950 else Slate500
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipBottomSheet(
    video: VideoModel,
    walletService: WalletService,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val walletState by TurnkeyWalletManager.uiState.collectAsState()
    val postTipService = remember { PostTipService() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var isLoadingAssets by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var eligibleAssets by remember { mutableStateOf<List<EligiblePostTipAsset>>(emptyList()) }
    var selectedAssetId by remember { mutableStateOf<String?>(null) }
    var customAmountInput by remember { mutableStateOf("") }

    var isPreparingQuote by remember { mutableStateOf(false) }
    var pendingQuote by remember { mutableStateOf<PostTipQuote?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var confirmedResult by remember { mutableStateOf<TipExecutionResult?>(null) }

    val refreshEligibleAssets: () -> Unit = {
        coroutineScope.launch {
            isLoadingAssets = true
            loadError = null
            postTipService.loadEligibleAssetsForPost(creatorUserId = video.authorName)
                .onSuccess { list ->
                    eligibleAssets = list
                    if (selectedAssetId == null || list.none { it.asset.id == selectedAssetId }) {
                        selectedAssetId = list.firstOrNull { it.isCreatorCompatible }?.asset?.id
                            ?: list.firstOrNull()?.asset?.id
                    }
                }
                .onFailure { err ->
                    eligibleAssets = emptyList()
                    loadError = err.localizedMessage ?: "Unable to fetch live spendable balances."
                }
            isLoadingAssets = false
        }
    }

    LaunchedEffect(video.id, walletState.isAuthenticated) {
        refreshEligibleAssets()
    }

    val selectedEntry = remember(eligibleAssets, selectedAssetId) {
        eligibleAssets.firstOrNull { it.asset.id == selectedAssetId }
    }
    val parsedRawAmount = remember(customAmountInput, selectedEntry) {
        selectedEntry?.let { entry ->
            WalletAssetRegistry.parseExactDecimalToRawUnits(customAmountInput, entry.decimals)
        }
    }
    val hasValidPositiveAmount = parsedRawAmount != null && parsedRawAmount > BigInteger.ZERO
    val exceedsBalance = selectedEntry != null && parsedRawAmount != null && parsedRawAmount > selectedEntry.rawBalance

    ModalBottomSheet(
        onDismissRequest = { if (!isSending) onDismiss() },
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
                    text = "Tip Confirmed On-Chain!",
                    color = Slate50,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Sent ${res.formattedAmount} ${res.assetSymbol} (${res.network.displayName}) to ${video.authorName}",
                    color = Gold400,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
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
                    Spacer(modifier = Modifier.height(6.dp))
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
                    Text("View Transaction on Explorer", color = Gold400, fontWeight = FontWeight.SemiBold)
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tip ${video.authorName}",
                            color = Slate50,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Select any eligible asset with spendable balance",
                            color = Slate400,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = refreshEligibleAssets,
                        enabled = !isLoadingAssets && !isSending,
                        modifier = Modifier.testTag("post_tip_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Balances", tint = Gold400)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isLoadingAssets) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Gold400,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Checking live multichain balances…", color = Slate300, fontSize = 13.sp)
                    }
                } else if (loadError != null) {
                    Surface(
                        color = Slate900,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Rose400.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = loadError!!,
                            color = Rose400,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else if (eligibleAssets.isEmpty()) {
                    Surface(
                        color = Slate900,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Slate800),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No spendable balances available to tip yet.",
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Deposit BTC, ETH, SOL, POL, JAP, USDT, or USDC in your JapX Wallet first.",
                                color = Slate400,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Eligible Spendable Assets (${eligibleAssets.size})",
                        color = Slate300,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        eligibleAssets.forEach { entry ->
                            val isSelected = entry.asset.id == selectedAssetId
                            val borderColor = when {
                                isSelected && entry.isCreatorCompatible -> Gold500
                                isSelected -> Rose400
                                else -> Slate800
                            }
                            Surface(
                                color = if (isSelected) Slate800 else Slate900,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isSending) {
                                        selectedAssetId = entry.asset.id
                                        submitError = null
                                    }
                                    .testTag("post_tip_asset_${entry.asset.id}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TokenLogo(asset = entry.asset, size = 38.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.asset.displayNetworkTitle,
                                                color = if (entry.isCreatorCompatible) Slate50 else Slate400,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                            Text(
                                                text = "${entry.asset.name} · ${entry.asset.standard.label}",
                                                color = Slate400,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${entry.formattedBalance} ${entry.asset.symbol}",
                                                color = Emerald400,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = if (entry.isCreatorCompatible) "Creator Ready" else "Incompatible",
                                                color = if (entry.isCreatorCompatible) Gold400 else Rose400,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (!entry.isCreatorCompatible && entry.incompatibilityReason != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "${entry.incompatibilityReason} Network auto-conversion is disabled.",
                                            color = Rose400,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedEntry != null) {
                        Spacer(modifier = Modifier.height(14.dp))

                        val presets = when {
                            selectedEntry.asset.symbol == "BTC" -> listOf("0.0001", "0.0005", "0.001", "0.005")
                            selectedEntry.asset.symbol == "ETH" -> listOf("0.001", "0.005", "0.01", "0.05")
                            selectedEntry.asset.symbol == "SOL" -> listOf("0.05", "0.1", "0.5", "1")
                            else -> listOf("1", "5", "10", "50")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { preset ->
                                val selected = customAmountInput == preset
                                Surface(
                                    color = if (selected) Gold600 else Slate900,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (selected) Gold400 else Slate800),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = selectedEntry.isCreatorCompatible && !isSending) {
                                            customAmountInput = preset
                                            submitError = null
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(
                                            text = "$preset",
                                            color = if (selected) Slate950 else Slate200,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = customAmountInput,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() || it == '.' }
                                if (filtered.count { it == '.' } <= 1) {
                                    customAmountInput = filtered
                                    submitError = null
                                }
                            },
                            placeholder = {
                                Text("Amount in ${selectedEntry.asset.symbol}", color = Slate500)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            trailingIcon = {
                                Text(
                                    text = selectedEntry.asset.symbol,
                                    color = Gold400,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 14.dp)
                                )
                            },
                            singleLine = true,
                            enabled = selectedEntry.isCreatorCompatible && !isSending,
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
                                .testTag("post_tip_amount_input")
                        )

                        if (exceedsBalance) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Exceeds live spendable balance (${selectedEntry.formattedBalance} ${selectedEntry.asset.symbol}).",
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
                                val entry = selectedEntry
                                coroutineScope.launch {
                                    isPreparingQuote = true
                                    submitError = null
                                    postTipService.preparePostTip(
                                        postId = video.id,
                                        creatorUserId = video.authorName,
                                        asset = entry.asset,
                                        amountInput = customAmountInput
                                    ).onSuccess { quote ->
                                        pendingQuote = quote
                                    }.onFailure { err ->
                                        submitError = err.localizedMessage ?: "Unable to prepare tip."
                                    }
                                    isPreparingQuote = false
                                }
                            },
                            enabled = selectedEntry.isCreatorCompatible &&
                                !isPreparingQuote &&
                                !isSending &&
                                hasValidPositiveAmount &&
                                !exceedsBalance,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("post_tip_review_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Gold600,
                                contentColor = Slate950
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isPreparingQuote || isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Slate950,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (isSending) "Signing & Confirming…" else "Checking Fees…",
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    text = if (!selectedEntry.isCreatorCompatible) {
                                        "Creator ${selectedEntry.asset.network.displayName} Address Required"
                                    } else {
                                        "Review Tip (${selectedEntry.asset.displayNetworkTitle})"
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingQuote != null) {
        val quote = pendingQuote!!
        AlertDialog(
            onDismissRequest = { if (!isSending) pendingQuote = null },
            containerColor = Slate900,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TokenLogo(asset = quote.asset, size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Confirm Post Tip", color = Slate50, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Asset", color = Slate400, fontSize = 13.sp)
                        Text(quote.asset.displayNetworkTitle, color = Gold400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Amount", color = Slate400, fontSize = 13.sp)
                        Text("${quote.requestedAmountFormatted} ${quote.asset.symbol}", color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Estimated Fee", color = Slate400, fontSize = 13.sp)
                        Text(quote.estimatedFeeDisplay, color = Slate300, fontSize = 12.sp)
                    }
                    quote.ataCreationNotice?.let { notice ->
                        Text(notice, color = Gold400, fontSize = 11.sp)
                    }
                    Text("Creator ${quote.asset.network.displayName} Wallet:", color = Slate400, fontSize = 12.sp)
                    Text(
                        text = quote.recipientAddress,
                        color = Slate50,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSending,
                    onClick = {
                        coroutineScope.launch {
                            isSending = true
                            submitError = null
                            pendingQuote = null
                            postTipService.sendPostTip(
                                postId = quote.postId,
                                creatorUserId = quote.creatorUserId,
                                asset = quote.asset,
                                amountInput = quote.requestedAmountFormatted
                            ).onSuccess { result ->
                                confirmedResult = result
                                android.widget.Toast.makeText(
                                    context,
                                    "Confirmed ${result.formattedAmount} ${result.assetSymbol} tip!",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }.onFailure { err ->
                                submitError = err.localizedMessage ?: "Tip transfer failed."
                            }
                            isSending = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    modifier = Modifier.testTag("post_tip_confirm_sign_button")
                ) {
                    Text("Sign & Confirm", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !isSending, onClick = { pendingQuote = null }) {
                    Text("Cancel", color = Slate400)
                }
            }
        )
    }
}

data class StoryModel(
    val id: String,
    val authorName: String,
    val authorImageUrl: String,
    val isCloseFriends: Boolean = false,
    val isViewed: Boolean = false,
    val isAddButton: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Composable
fun StoryItem(story: StoryModel, onClick: () -> Unit) {
    var remainingTime by remember(story.timestamp) {
        mutableStateOf(maxOf(0L, (story.timestamp + 24 * 60 * 60 * 1000L) - System.currentTimeMillis()))
    }

    LaunchedEffect(story.timestamp) {
        while (remainingTime > 0) {
            delay(60000)
            remainingTime = maxOf(0L, (story.timestamp + 24 * 60 * 60 * 1000L) - System.currentTimeMillis())
        }
    }

    val hours = remainingTime / (1000 * 60 * 60)
    val minutes = (remainingTime % (1000 * 60 * 60)) / (1000 * 60)
    val timeString = if (hours > 0) "${hours}h" else "${minutes}m"

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (story.isAddButton) SolidColor(Slate800)
                        else if (story.isCloseFriends && !story.isViewed) SolidColor(Emerald500)
                        else if (!story.isViewed) Brush.linearGradient(listOf(Purple400, Gold500))
                        else SolidColor(Slate700)
                    )
                    .padding(if (story.isAddButton) 0.dp else 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Slate950)
                        .padding(if (story.isAddButton) 0.dp else 2.dp)
                ) {
                    if (story.isAddButton) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Slate800),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Story", tint = Slate300, modifier = Modifier.size(26.dp))
                        }
                    } else {
                        AsyncImage(
                            model = story.authorImageUrl,
                            contentDescription = "Story from ${story.authorName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                }
            }

            if (!story.isAddButton && remainingTime > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 6.dp)
                        .background(Slate900, RoundedCornerShape(8.dp))
                        .border(1.dp, Slate700, RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "⏳ $timeString",
                        color = Slate200,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = story.authorName,
            color = Slate300,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStoryDialog(
    onDismiss: () -> Unit,
    onAddStory: (Boolean) -> Unit
) {
    var isCloseFriends by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Slate900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Add Story", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Stories disappear after 24 hours.", color = Slate400, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(32.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = { isCloseFriends = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isCloseFriends) Gold600 else Slate800
                    )
                ) {
                    Text("Public", color = Slate50)
                }

                Button(
                    onClick = { isCloseFriends = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCloseFriends) Emerald600 else Slate800
                    )
                ) {
                    Text("Close Friends", color = Slate50)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = { onAddStory(isCloseFriends) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold500),
                shape = RoundedCornerShape(25.dp)
            ) {
                Text("Upload Story", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun StoryViewerDialog(
    story: StoryModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val notificationService = remember { NotificationService(context) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AsyncImage(
                model = story.authorImageUrl,
                contentDescription = "Story Content",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                AsyncImage(
                    model = story.authorImageUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(story.authorName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (story.isCloseFriends) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(Emerald500, RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text("Close Friends", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(24.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val emojis = listOf("❤️", "😂", "😮", "😢", "🔥")
                emojis.forEach { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 28.sp,
                        modifier = Modifier.clickable {
                            notificationService.notifyStoryReaction(story.authorName, emoji)
                            android.widget.Toast.makeText(context, "Reaction sent!", android.widget.Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TrendingHashtagsSidebar(
    trendingHashtags: List<String>,
    onHashtagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (trendingHashtags.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .padding(start = 16.dp)
            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(8.dp)
            .animateContentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { expanded = !expanded }
        ) {
            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = "Trending", tint = Gold400, modifier = Modifier.size(20.dp))
            if (expanded) {
                Spacer(modifier = Modifier.width(8.dp))
                Text("Trending", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            trendingHashtags.forEach { hashtag ->
                Text(
                    text = hashtag,
                    color = Slate100,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .clickable { onHashtagClick(hashtag) }
                )
            }
        }
    }
}

private val VibelyPink = Color(0xFFFE2C55)

@Composable
fun VibelyTopBar(
    activeTab: com.example.services.video.FeedTab,
    onTabChanged: (com.example.services.video.FeedTab) -> Unit,
    onSearchTap: () -> Unit,
    onLiveTap: () -> Unit,
    onPulseTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onLiveTap,
            modifier = Modifier
                .size(48.dp)
                .testTag("vibely_live_button")
        ) {
            Box(
                modifier = Modifier
                    .border(1.5.dp, Color.White, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp
                )
            }
        }

        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
        ) {
            items(com.example.services.video.FeedTab.entries) { tab ->
                val selected = tab == activeTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onTabChanged(tab) }
                        .padding(horizontal = 3.dp, vertical = 6.dp)
                        .testTag("vibely_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(if (selected) Color.White else Color.Transparent)
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Gold500.copy(alpha = 0.20f))
                    .border(1.dp, Gold400.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .clickable { onPulseTap() }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                    .testTag("vibely_pulse_button")
            ) {
                Text(
                    text = "PULSE",
                    color = Gold400,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }

            IconButton(
                onClick = onSearchTap,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("vibely_search_button")
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.Search,
                    contentDescription = "Search videos",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun VibelyActionRail(
    video: VideoModel,
    isLiked: Boolean,
    likesCount: Int,
    isBookmarked: Boolean,
    bookmarksCount: Int,
    sharesCount: Int,
    isFollowing: Boolean,
    isMuted: Boolean,
    isPlaybackSpinning: Boolean,
    onToggleMute: () -> Unit,
    onFollowTap: () -> Unit,
    onProfileTap: () -> Unit,
    onLikeTap: () -> Unit,
    onCommentTap: () -> Unit,
    onBookmarkTap: () -> Unit,
    onShareTap: () -> Unit,
    onTipTap: () -> Unit,
    onUploadTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Creator Avatar with floating + Follow Badge (Vibely _AvatarFollowButton)
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White, CircleShape)
                    .background(Slate800)
                    .clickable { onProfileTap() },
                contentAlignment = Alignment.Center
            ) {
                if (video.authorAvatarUrl.isNotEmpty()) {
                    AsyncImage(
                        model = video.authorAvatarUrl,
                        contentDescription = "Creator ${video.authorName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = video.authorName.removePrefix("@").take(1).uppercase(),
                        color = Gold400,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .offset(y = 14.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onFollowTap() }
                    .testTag("vibely_follow_badge"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isFollowing) Emerald500 else VibelyPink)
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFollowing) androidx.compose.material.icons.Icons.Default.Check else Icons.Default.Add,
                        contentDescription = if (isFollowing) "Following" else "Follow creator",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Mute / Unmute Audio
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.35f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .testTag("vibely_mute_button")
        ) {
            Icon(
                imageVector = if (isMuted) androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeOff else androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isMuted) "Unmute video" else "Mute video",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        // Like Action
        VibelyRailActionItem(
            icon = androidx.compose.material.icons.Icons.Default.Favorite,
            contentDescription = "Like video",
            tint = if (isLiked) VibelyPink else Color.White,
            countText = com.example.core.data.formatCompactCount(likesCount),
            onClick = onLikeTap,
            testTag = "like_video_button"
        )

        // Comment Action
        VibelyRailActionItem(
            icon = androidx.compose.material.icons.Icons.AutoMirrored.Filled.Chat,
            contentDescription = "Comments",
            tint = Color.White,
            countText = com.example.core.data.formatCompactCount(video.commentsCount),
            onClick = onCommentTap,
            testTag = "comment_video_button"
        )

        // Bookmark / Save Action
        VibelyRailActionItem(
            icon = if (isBookmarked) androidx.compose.material.icons.Icons.Default.Bookmark else androidx.compose.material.icons.Icons.Default.BookmarkBorder,
            contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark video",
            tint = if (isBookmarked) Gold400 else Color.White,
            countText = com.example.core.data.formatCompactCount(bookmarksCount),
            onClick = onBookmarkTap,
            testTag = "vibely_bookmark_button"
        )

        // Share / Repost Action
        VibelyRailActionItem(
            icon = androidx.compose.material.icons.Icons.Default.Share,
            contentDescription = "Share video",
            tint = Color.White,
            countText = com.example.core.data.formatCompactCount(sharesCount),
            onClick = onShareTap,
            testTag = "vibely_share_button"
        )

        // JAP Creator Tip
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = onTipTap,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Gold600)
                    .border(1.dp, Gold400.copy(alpha = 0.7f), CircleShape)
                    .testTag("vibely_tip_button")
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.CardGiftcard,
                    contentDescription = "Send JAP tip",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = "TIP",
                color = Gold400,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Upload / Post Shortcut
        IconButton(
            onClick = onUploadTap,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, Gold500.copy(alpha = 0.7f), CircleShape)
                .testTag("feed_rail_upload_button")
        ) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Default.CloudUpload,
                contentDescription = "Upload short video",
                tint = Gold400,
                modifier = Modifier.size(22.dp)
            )
        }

        // Vibely Spinning Music Disc
        VibelyMusicDisc(
            avatarUrl = video.authorAvatarUrl,
            isSpinning = isPlaybackSpinning
        )
    }
}

@Composable
private fun VibelyRailActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    countText: String,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.30f))
                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(25.dp)
            )
        }
        Text(
            text = countText,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
fun VibelyMusicDisc(
    avatarUrl: String,
    isSpinning: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "music_disc")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "disc_rotation"
    )
    val effectiveRotation = if (isSpinning) rotation else 0f

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black)
            .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .padding(6.dp)
            .graphicsLayer {
                rotationZ = effectiveRotation % 360f
            },
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl.isNotEmpty()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Audio disc art",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Purple400, Gold500))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.MusicNote,
                    contentDescription = "Audio track",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun EngagementItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.36f), RoundedCornerShape(999.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = "${com.example.core.data.formatCompactCount(count)} $label",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun VibelyVideoInfo(
    video: VideoModel,
    onAuthorClick: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onHideClick: (() -> Unit)? = null,
    isFollowing: Boolean = video.isFollowingAuthor,
    onFollowClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    post: com.example.services.video.PostEngagement = com.example.services.video.PostEngagement(
        viewsCount = video.viewsCount,
        likesCount = video.likesCount,
        savesCount = video.savesCount,
        sharesCount = video.sharesCount,
        isLiked = video.isLiked,
        isSaved = video.isBookmarked,
        isCloudSynced = video.publicId != null
    )
) {
    val cleanHandle = if (video.authorName.startsWith("@")) video.authorName else "@${video.authorName}"
    val classifiedTopic = remember(video.id, video.description, video.topic) {
        com.example.core.pulse.JapXTopicsEngine.classifyContent(
            description = video.description,
            explicitTopic = video.topic
        ).primaryTopic
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 84.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onAuthorClick() }
            ) {
                Text(
                    text = cleanHandle,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (video.isVerified) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified Creator",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (onFollowClick != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isFollowing) Emerald500.copy(alpha = 0.24f) else VibelyPink)
                        .border(
                            width = 1.dp,
                            color = if (isFollowing) Emerald400 else Color.White.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(999.dp)
                        )
                        .clickable { onFollowClick() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("feed_follow_pill_button")
                ) {
                    Text(
                        text = if (isFollowing) "Following" else "Follow",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .background(Slate900.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                    .border(1.dp, Gold500.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = classifiedTopic.name,
                    color = Gold400,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            if (onHideClick != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
                        .clickable { onHideClick() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("hide_post_chip_${video.id}")
                ) {
                    Text(
                        text = "Hide",
                        color = Slate300,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (video.description.isNotBlank()) {
            com.example.ui.components.HashtagText(
                text = video.description,
                textColor = Color.White.copy(alpha = 0.95f),
                hashtagColor = Gold400,
                onHashtagClick = onHashtagClick
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EngagementItem(
                icon = Icons.Default.Visibility,
                count = post.viewsCount,
                label = "Views"
            )

            EngagementItem(
                icon = Icons.Default.Favorite,
                count = post.likesCount,
                label = "Likes"
            )

            EngagementItem(
                icon = Icons.Default.Bookmark,
                count = post.savesCount,
                label = "Saves"
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Default.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = video.audioTrack,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}


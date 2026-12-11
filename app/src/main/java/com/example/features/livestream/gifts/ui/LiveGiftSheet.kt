package com.example.features.livestream.gifts.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.SolanaMintInfo
import com.example.features.livestream.gifts.GiftCategory
import com.example.features.livestream.gifts.LiveGiftCatalogItem
import com.example.features.livestream.gifts.LiveGiftSoundEngine
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletUiState
import com.example.features.wallet.ui.TokenLogo
import com.example.services.tipping.LiveGiftExecutionResult
import com.example.services.tipping.LiveGiftQuote
import com.example.services.tipping.LiveGiftService
import com.example.services.tipping.LiveTipService
import com.example.services.tipping.SELF_GIFT_NOT_ALLOWED_CODE
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Purple400
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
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

data class BattleGiftRecipientOption(
    val userId: String,
    val displayName: String,
    val solanaAddress: String? = null,
    val team: String? = null,
    val isSelf: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveGiftSheet(
    liveId: String,
    creatorUserId: String,
    creatorDisplayName: String,
    creatorSolanaAddress: String?,
    walletState: WalletUiState,
    liveGiftService: LiveGiftService = remember { LiveGiftService() },
    liveTipService: LiveTipService = remember { LiveTipService() },
    battleId: String? = null,
    battleRecipients: List<BattleGiftRecipientOption> = emptyList(),
    onGiftConfirmed: (LiveGiftExecutionResult) -> Unit,
    onOpenCustomTip: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate950,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate700) }
    ) {
        LiveGiftSheetContent(
            liveId = liveId,
            creatorUserId = creatorUserId,
            creatorDisplayName = creatorDisplayName,
            creatorSolanaAddress = creatorSolanaAddress,
            walletState = walletState,
            liveGiftService = liveGiftService,
            liveTipService = liveTipService,
            battleId = battleId,
            battleRecipients = battleRecipients,
            onGiftConfirmed = onGiftConfirmed,
            onOpenCustomTip = onOpenCustomTip,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun LiveGiftSheetContent(
    liveId: String,
    creatorUserId: String,
    creatorDisplayName: String,
    creatorSolanaAddress: String?,
    walletState: WalletUiState,
    liveGiftService: LiveGiftService = remember { LiveGiftService() },
    liveTipService: LiveTipService = remember { LiveTipService() },
    battleId: String? = null,
    battleRecipients: List<BattleGiftRecipientOption> = emptyList(),
    onGiftConfirmed: (LiveGiftExecutionResult) -> Unit,
    onOpenCustomTip: (() -> Unit)? = null,
    onDismiss: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val catalog by LiveGiftStore.catalog.collectAsState()
    val settings by LiveGiftStore.settings.collectAsState()
    val confirmedTxs by LiveGiftStore.confirmedTransactions.collectAsState()
    val goals by LiveGiftStore.goals.collectAsState()
    val activeBattle by LiveGiftStore.activeBattle.collectAsState()
    val soundMuted by LiveGiftStore.soundMuted.collectAsState()
    val reducedMotion by LiveGiftStore.reducedMotionEnabled.collectAsState()
    val replayOptIn by LiveGiftStore.replayHighlightsEnabled.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf(GiftCategory.ALL) }
    var selectedGiftId by remember { mutableStateOf(catalog.firstOrNull { it.enabled }?.giftId ?: "jap_blossom") }
    var quantity by remember { mutableIntStateOf(1) }

    var mintInfo by remember { mutableStateOf<SolanaMintInfo?>(null) }
    var liveRawBalance by remember { mutableStateOf<BigInteger?>(null) }
    var isLoadingBalance by remember { mutableStateOf(true) }
    var balanceError by remember { mutableStateOf<String?>(null) }

    var selectedRecipientUserId by remember(creatorUserId, battleRecipients) {
        mutableStateOf(
            battleRecipients.firstOrNull { it.userId == creatorUserId }?.userId
                ?: battleRecipients.firstOrNull { !it.isSelf }?.userId
                ?: creatorUserId
        )
    }
    val selectedBattleRecipient = battleRecipients.firstOrNull { it.userId == selectedRecipientUserId }
    val targetCreatorUserId = selectedBattleRecipient?.userId ?: creatorUserId
    val targetCreatorDisplayName = selectedBattleRecipient?.displayName ?: creatorDisplayName
    val targetCreatorSolanaAddress = selectedBattleRecipient?.solanaAddress ?: creatorSolanaAddress
    val effectiveBattleId = battleId ?: activeBattle?.id
    val currentSession = JapXCloudSessionStore.sessionFlow.collectAsState().value
    val resolvedSenderUserId = currentSession?.userId?.takeIf { it.isNotBlank() }
        ?: walletState.userEmail?.substringBefore("@")?.takeIf { it.isNotBlank() }
        ?: walletState.solanaAddress
        ?: "viewer"
    val resolvedSenderDisplayName = currentSession?.displayName?.takeIf { it.isNotBlank() }
        ?: walletState.userEmail?.substringBefore("@")?.takeIf { it.isNotBlank() }
        ?: "JapX Supporter"
    val isSelfGiftBlocked = remember(
        targetCreatorUserId,
        targetCreatorSolanaAddress,
        resolvedSenderUserId,
        walletState.solanaAddress,
        currentSession
    ) {
        liveGiftService.isSelfGiftTarget(
            creatorUserId = targetCreatorUserId,
            creatorSolanaAddress = targetCreatorSolanaAddress,
            senderUserId = resolvedSenderUserId,
            senderSolanaAddress = walletState.solanaAddress
        )
    }

    var isPreparingQuote by remember { mutableStateOf(false) }
    var pendingQuote by remember { mutableStateOf<LiveGiftQuote?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var lastSuccessResult by remember { mutableStateOf<LiveGiftExecutionResult?>(null) }

    val loadBalance: () -> Unit = {
        coroutineScope.launch {
            isLoadingBalance = true
            balanceError = null
            liveTipService.loadViewerLiveJapState()
                .onSuccess { (info, raw) ->
                    mintInfo = info
                    liveRawBalance = raw
                }
                .onFailure { err ->
                    balanceError = err.localizedMessage ?: "Unable to verify Solana \$JAP balance."
                }
            isLoadingBalance = false
        }
    }

    LaunchedEffect(liveId, walletState.isAuthenticated, walletState.solanaAddress) {
        LiveGiftStore.init(context)
        LiveGiftStore.syncCatalogFromCloud()
        loadBalance()
    }

    val selectedGift = catalog.firstOrNull { it.giftId == selectedGiftId } ?: catalog.first()
    val decimals = mintInfo?.decimals ?: 6
    val formattedLiveJap = liveRawBalance?.let { WalletAssetRegistry.formatTokenBalance(it, decimals) } ?: "--"
    val totalJapCost = selectedGift.priceJap * quantity.toLong()
    val totalRawRequired = remember(selectedGift, quantity, decimals) {
        selectedGift.rawCostUnits(quantity.coerceAtLeast(1), decimals)
    }
    val hasInsufficientBalance = liveRawBalance != null && liveRawBalance!! < totalRawRequired
    val leaderboard = remember(confirmedTxs, liveId) { LiveGiftStore.getLeaderboardForLive(liveId) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("live_gift_sheet_root")
    ) {
        // Header: Verified Solana $JAP ONLY + Sound & Motion Controls
        Surface(
            color = Slate900,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Gold500.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TokenLogo(asset = WalletAssetRegistry.SOLANA_JAP, size = 40.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "JapX Live Gifts",
                            color = Slate50,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            Icons.Default.VerifiedUser,
                            contentDescription = "Verified Solana \$JAP Mint",
                            tint = Emerald400,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = "Solana \$JAP ONLY • Available: $formattedLiveJap JAP",
                        color = Gold400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = { LiveGiftStore.toggleSoundMuted() },
                    modifier = Modifier.testTag("live_gift_sound_mute_button")
                ) {
                    Icon(
                        imageVector = if (soundMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (soundMuted) "Unmute gift sounds" else "Mute gift sounds",
                        tint = if (soundMuted) Rose400 else Emerald400
                    )
                }
                IconButton(
                    onClick = loadBalance,
                    enabled = !isLoadingBalance && !isSubmitting,
                    modifier = Modifier.testTag("live_gift_refresh_balance_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Solana JAP balance", tint = Gold400)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val tabs = listOf("Gifts", "Goals & Ranks", "Battle", "History", "Admin")
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = Slate950,
            contentColor = Gold400,
            edgePadding = 0.dp,
            indicator = { positions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(positions[selectedTab]),
                    color = Gold400
                )
            },
            divider = {}
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("live_gift_tab_$idx"),
                    text = {
                        Text(
                            text = label,
                            color = if (selectedTab == idx) Gold400 else Slate400,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (selectedTab) {
            0 -> {
                if (lastSuccessResult != null) {
                    val res = lastSuccessResult!!
                    Surface(
                        color = Emerald400.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald400)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sent ${res.transaction.quantity}x ${res.transaction.giftName} (%,d JAP)!".format(res.transaction.totalPriceJap),
                                    color = Slate50,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = res.transaction.transactionSignature.orEmpty().take(20) + "…",
                                    color = Emerald400,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            IconButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.explorerUrl)))
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "View on Solscan", tint = Gold400)
                            }
                        }
                    }
                }

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GiftCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Gold500,
                                selectedLabelColor = Slate950,
                                containerColor = Slate900,
                                labelColor = Slate300
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Selected Gift Live Preview & Quantity Bar
                Surface(
                    color = Slate900,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (selectedGift.giftId == "great_elephant") Gold400 else Slate800
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveGiftArtworkBadge(
                            giftId = selectedGift.giftId,
                            size = 64.dp,
                            animate = !reducedMotion
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = selectedGift.name,
                                    color = Slate50,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                )
                                if (selectedGift.isFixedPrice) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(color = Gold600.copy(alpha = 0.25f), shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "FIXED",
                                            color = Gold400,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${selectedGift.rarity} • ${selectedGift.durationMs / 1000.0}s FX",
                                color = Emerald400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { if (quantity > 1) quantity -= 1 },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(Slate800, CircleShape)
                                        .testTag("live_gift_qty_minus")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease quantity", tint = Slate50, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = "${quantity}x",
                                    color = Gold400,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                )
                                IconButton(
                                    onClick = { if (quantity < 100) quantity += 1 },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(Slate800, CircleShape)
                                        .testTag("live_gift_qty_plus")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase quantity", tint = Slate50, modifier = Modifier.size(16.dp))
                                }
                                listOf(1, 5, 10).forEach { q ->
                                    Surface(
                                        color = if (quantity == q) Gold500 else Slate800,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable { quantity = q }
                                    ) {
                                        Text(
                                            text = "${q}x",
                                            color = if (quantity == q) Slate950 else Slate300,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                LiveGiftSoundEngine.playGiftSound(selectedGift.soundAssetKey, priority = true)
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .background(Gold600.copy(alpha = 0.2f), CircleShape)
                                .testTag("live_gift_preview_sound_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Preview gift sound", tint = Gold400)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3-Column Gift Catalogue Grid (only enabled gifts in Gifts tab)
                val visibleGifts = catalog
                    .filter { it.enabled && (selectedCategory == GiftCategory.ALL || it.category == selectedCategory) }
                    .sortedBy { it.sortOrder }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleGifts.chunked(3).forEach { rowGifts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowGifts.forEach { gift ->
                                val isSelected = gift.giftId == selectedGift.giftId
                                Surface(
                                    color = if (isSelected) Slate800 else Slate900,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = when {
                                            isSelected -> Gold400
                                            gift.giftId == "great_elephant" -> Gold600.copy(alpha = 0.6f)
                                            else -> Slate800
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            selectedGiftId = gift.giftId
                                            actionError = null
                                        }
                                        .testTag("live_gift_item_${gift.giftId}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        LiveGiftArtworkBadge(
                                            giftId = gift.giftId,
                                            size = 48.dp,
                                            animate = isSelected && !reducedMotion,
                                            showJapWatermark = false
                                        )
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = gift.name,
                                            color = Slate50,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = gift.formattedPrice(),
                                            color = Gold400,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "${gift.durationMs / 1000.0}s",
                                            color = Slate400,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowGifts.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (battleRecipients.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Battle Recipient",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        battleRecipients.forEach { option ->
                            val isSelectedRecipient = option.userId == targetCreatorUserId
                            FilterChip(
                                selected = isSelectedRecipient,
                                enabled = !option.isSelf,
                                onClick = {
                                    selectedRecipientUserId = option.userId
                                    actionError = null
                                },
                                label = {
                                    val teamPrefix = option.team?.let { "[$it] " } ?: ""
                                    val suffix = if (option.isSelf) " (You)" else ""
                                    Text("$teamPrefix${option.displayName}$suffix", fontSize = 11.sp)
                                },
                                modifier = Modifier.testTag("live_gift_recipient_${option.userId}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald400,
                                    selectedLabelColor = Slate950,
                                    containerColor = Slate900,
                                    labelColor = Slate200
                                )
                            )
                        }
                    }
                }

                if (balanceError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(balanceError!!, color = Rose400, fontSize = 12.sp)
                }
                if (hasInsufficientBalance) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Insufficient Solana \$JAP balance: %,d JAP needed, you have %s JAP.".format(totalJapCost, formattedLiveJap),
                        color = Rose400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("live_gift_insufficient_balance_text")
                    )
                }

                val isSelfErrorBanner = isSelfGiftBlocked ||
                    actionError?.contains(SELF_GIFT_NOT_ALLOWED_CODE, ignoreCase = true) == true
                if (isSelfErrorBanner) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = Rose500.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Rose500.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_gift_self_gift_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = "Self-gift blocked",
                                tint = Rose400,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = actionError?.takeIf {
                                    it.contains(SELF_GIFT_NOT_ALLOWED_CODE, ignoreCase = true)
                                } ?: "$SELF_GIFT_NOT_ALLOWED_CODE: You cannot send a Live Gift to your own account or linked wallet.",
                                color = Rose400,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else if (actionError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = actionError!!,
                        color = Rose400,
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("live_gift_action_error")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        coroutineScope.launch {
                            isPreparingQuote = true
                            actionError = null
                            liveGiftService.prepareGiftPurchase(
                                liveId = liveId,
                                gift = selectedGift,
                                quantity = quantity,
                                creatorUserId = targetCreatorUserId,
                                creatorDisplayName = targetCreatorDisplayName,
                                creatorSolanaAddress = targetCreatorSolanaAddress,
                                senderUserId = resolvedSenderUserId,
                                senderDisplayName = resolvedSenderDisplayName,
                                battleId = effectiveBattleId
                            ).onSuccess { quote ->
                                pendingQuote = quote
                            }.onFailure { err ->
                                actionError = err.localizedMessage ?: "Unable to prepare gift transfer."
                            }
                            isPreparingQuote = false
                        }
                    },
                    enabled = !isPreparingQuote && !isSubmitting && selectedGift.enabled,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("live_gift_send_button")
                ) {
                    if (isPreparingQuote || isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Slate950, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isSubmitting) "Signing via JapX Wallet…" else "Verifying Solana Mint…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.CardGiftcard, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Send ${quantity}x ${selectedGift.name} (%,d JAP)".format(totalJapCost),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }

                if (onOpenCustomTip != null) {
                    TextButton(
                        onClick = onOpenCustomTip,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("live_gift_custom_tip_link")
                    ) {
                        Text("Send Custom JAP Amount Instead", color = Slate400, fontSize = 12.sp)
                    }
                }
            }

            1 -> {
                GoalsAndLeaderboardTab(
                    liveId = liveId,
                    creatorUserId = creatorUserId,
                    goals = goals.filter { it.liveId == liveId },
                    leaderboard = leaderboard
                )
            }

            2 -> {
                BattleTab(
                    liveId = liveId,
                    creatorUserId = creatorUserId,
                    creatorDisplayName = creatorDisplayName,
                    activeBattle = activeBattle
                )
            }

            3 -> {
                HistoryAndReplayTab(
                    txs = confirmedTxs.filter { it.liveId == liveId },
                    replayOptIn = replayOptIn,
                    reducedMotion = reducedMotion,
                    onToggleReplayOptIn = { LiveGiftStore.setReplayHighlightsEnabled(it) },
                    onToggleReducedMotion = { LiveGiftStore.setReducedMotion(it) }
                )
            }

            4 -> {
                AdminGiftConfigTab(catalog = catalog, currentCommissionBps = settings.platformFeeBps, commissionApproved = settings.commissionApproved)
            }
        }
    }

    // Mandatory Explicit Pre-Sign Confirmation Dialog (never auto-charges!)
    pendingQuote?.let { quote ->
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) pendingQuote = null },
            containerColor = Slate900,
            modifier = Modifier.testTag("live_gift_confirm_sign_dialog"),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveGiftArtworkBadge(giftId = quote.gift.giftId, size = 36.dp, animate = false, showJapWatermark = false)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Approve Solana \$JAP Gift", color = Slate50, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    ConfirmRow("Gift", "${quote.quantity}x ${quote.gift.name}")
                    ConfirmRow("Recipient", quote.creatorDisplayName)
                    ConfirmRow("Token", "Solana \$JAP ONLY (${quote.mintInfo.decimals}d)")
                    ConfirmRow("Total Cost", "%,d JAP".format(quote.totalPriceJap), Gold400)
                    ConfirmRow(
                        "SOL Network Fee",
                        "${quote.totalSolFeeRequired.stripTrailingZeros().toPlainString()} SOL",
                        Slate300
                    )
                    if (quote.transferPlan.needsAtaCreation) {
                        Text(
                            text = "Includes refundable ~${quote.ataCreationRentSol.stripTrailingZeros().toPlainString()} SOL ATA rent for creator's JAP token account.",
                            color = Gold400,
                            fontSize = 11.sp
                        )
                    }
                    Text("Creator Solana Address:", color = Slate400, fontSize = 11.sp)
                    Text(quote.creatorSolanaAddress, color = Slate200, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        coroutineScope.launch {
                            isSubmitting = true
                            actionError = null
                            pendingQuote = null
                            liveGiftService.confirmAndSendGift(
                                quote = quote,
                                userConfirmedExplicitly = true
                            ).onSuccess { result ->
                                lastSuccessResult = result
                                onGiftConfirmed(result)
                                Toast.makeText(
                                    context,
                                    "Sent ${result.transaction.quantity}x ${result.transaction.giftName}!",
                                    Toast.LENGTH_SHORT
                                ).show()
                                loadBalance()
                            }.onFailure { err ->
                                actionError = err.localizedMessage ?: "Solana \$JAP gift transfer failed."
                            }
                            isSubmitting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    modifier = Modifier.testTag("live_gift_confirm_sign_button")
                ) {
                    Text("Approve & Sign", fontWeight = FontWeight.Bold)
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

@Composable
private fun ConfirmRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = Slate50) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Slate400, fontSize = 12.sp)
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun GoalsAndLeaderboardTab(
    liveId: String,
    creatorUserId: String,
    goals: List<com.example.features.livestream.gifts.LiveGiftGoal>,
    leaderboard: List<com.example.features.livestream.gifts.SupporterLeaderboardEntry>
) {
    val coroutineScope = rememberCoroutineScope()
    var goalTitle by remember { mutableStateOf("Launch Special Goal") }
    var goalTarget by remember { mutableStateOf("5000") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Live Gift Goals", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (goals.isEmpty()) {
            Text("No active gift goals yet for this stream.", color = Slate400, fontSize = 12.sp)
        } else {
            goals.forEach { goal ->
                Surface(
                    color = Slate900,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Slate800),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(goal.title, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("%,d / %,d JAP".format(goal.currentAmount, goal.targetAmount), color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(
                            progress = { goal.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = Emerald400,
                            trackColor = Slate800
                        )
                    }
                }
            }
        }

        Surface(
            color = Slate900,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Slate800),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create New Gift Goal (JAP)", color = Gold400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                OutlinedTextField(
                    value = goalTitle,
                    onValueChange = { goalTitle = it },
                    label = { Text("Goal Title", color = Slate400) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = goalTarget,
                    onValueChange = { goalTarget = it.filter(Char::isDigit) },
                    label = { Text("Target JAP", color = Slate400) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val target = goalTarget.toLongOrNull() ?: return@Button
                        coroutineScope.launch {
                            LiveGiftStore.createGoal(
                                liveId = liveId,
                                creatorUserId = creatorUserId,
                                title = goalTitle,
                                goalType = "JAP_TOTAL",
                                targetAmount = target
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Activate Live Goal", fontWeight = FontWeight.Bold)
                }
            }
        }

        Text("Verified Supporter Leaderboard", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (leaderboard.isEmpty()) {
            Text("Send a verified Solana \$JAP gift to lead the rankings.", color = Slate400, fontSize = 12.sp)
        } else {
            leaderboard.forEachIndexed { index, entry ->
                Surface(
                    color = Slate900,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (entry.isTopSupporter) Gold400 else Slate800),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text("#${index + 1}", color = Gold400, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.senderDisplayName, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    if (entry.isTopSupporter) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Default.EmojiEvents, contentDescription = "Top Supporter", tint = Gold400, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text("${entry.rank.title} • ${entry.giftCount} gifts", color = Purple400, fontSize = 11.sp)
                            }
                        }
                        Text("%,d JAP".format(entry.totalJap), color = Emerald400, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleTab(
    liveId: String,
    creatorUserId: String,
    creatorDisplayName: String,
    activeBattle: com.example.features.livestream.gifts.CreatorBattleState?
) {
    val coroutineScope = rememberCoroutineScope()
    var challengerName by remember { mutableStateOf("JapX Challenger") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Creator Live Battle Mode", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (activeBattle != null) {
            Surface(
                color = Slate900,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, Gold500),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(activeBattle.leftCreatorName, color = Gold400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("%,d JAP".format(activeBattle.leftScoreJap), color = Slate50, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                        Text("VS", color = Rose400, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Column(horizontalAlignment = Alignment.End) {
                            Text(activeBattle.rightCreatorName, color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("%,d JAP".format(activeBattle.rightScoreJap), color = Slate50, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                    }
                    val total = (activeBattle.leftScoreJap + activeBattle.rightScoreJap).coerceAtLeast(1L)
                    LinearProgressIndicator(
                        progress = { activeBattle.leftScoreJap.toFloat() / total.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                        color = Gold400,
                        trackColor = Emerald400
                    )
                }
            }
        }
        OutlinedTextField(
            value = challengerName,
            onValueChange = { challengerName = it },
            label = { Text("Challenger Creator Name", color = Slate400) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Slate50,
                unfocusedTextColor = Slate50,
                focusedBorderColor = Gold500,
                unfocusedBorderColor = Slate700
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                coroutineScope.launch {
                    LiveGiftStore.startBattle(
                        liveId = liveId,
                        leftCreatorId = creatorUserId,
                        leftCreatorName = creatorDisplayName,
                        rightCreatorId = "challenger_${challengerName.lowercase().replace(" ", "_")}",
                        rightCreatorName = challengerName.ifBlank { "Challenger" }
                    )
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Start 3-Minute Battle", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HistoryAndReplayTab(
    txs: List<com.example.features.livestream.gifts.LiveGiftTransactionRecord>,
    replayOptIn: Boolean,
    reducedMotion: Boolean,
    onToggleReplayOptIn: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = Slate900,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Include Replay Gift Highlights", color = Slate200, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = replayOptIn,
                        onCheckedChange = onToggleReplayOptIn,
                        colors = SwitchDefaults.colors(checkedTrackColor = Gold600, checkedThumbColor = Slate50)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Reduced Motion Mode", color = Slate200, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = reducedMotion,
                        onCheckedChange = onToggleReducedMotion,
                        colors = SwitchDefaults.colors(checkedTrackColor = Gold600, checkedThumbColor = Slate50)
                    )
                }
            }
        }

        Text("Verified Solana Gift Ledger (${txs.size})", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        if (txs.isEmpty()) {
            Text("No confirmed gifts recorded in this stream yet.", color = Slate400, fontSize = 12.sp)
        } else {
            txs.forEach { tx ->
                Surface(
                    color = Slate900,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (tx.replayHighlight) Gold500.copy(alpha = 0.6f) else Slate800),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tx.senderDisplayName} → ${tx.quantity}x ${tx.giftName}", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Sig: ${tx.transactionSignature.orEmpty().take(16)}…", color = Slate400, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("%,d JAP".format(tx.totalPriceJap), color = Gold400, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            if (tx.replayHighlight) {
                                Text("Replay Highlight", color = Emerald400, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminGiftConfigTab(
    catalog: List<LiveGiftCatalogItem>,
    currentCommissionBps: Int,
    commissionApproved: Boolean
) {
    val coroutineScope = rememberCoroutineScope()
    var adminError by remember { mutableStateOf<String?>(null) }
    var feeBpsInput by remember(currentCommissionBps) { mutableStateOf(currentCommissionBps.toString()) }
    var approvedToggle by remember(commissionApproved) { mutableStateOf(commissionApproved) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Admin Gift Catalogue & Commission", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            text = "Jap Blossom (10 JAP) and THE GREAT ELEPHANT (500,000 JAP) are fixed initial prices. Other gifts & creator/platform split can be configured here.",
            color = Slate400,
            fontSize = 11.sp
        )

        Surface(
            color = Slate900,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Slate800),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Creator / Platform Commission Split", color = Gold400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                OutlinedTextField(
                    value = feeBpsInput,
                    onValueChange = { feeBpsInput = it.filter(Char::isDigit) },
                    label = { Text("Platform Fee (bps: 0 = 0%, 500 = 5%)", color = Slate400) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Slate50, unfocusedTextColor = Slate50),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Commission Approved by Admin", color = Slate200, fontSize = 12.sp)
                    Switch(checked = approvedToggle, onCheckedChange = { approvedToggle = it })
                }
                Button(
                    onClick = {
                        val bps = feeBpsInput.toIntOrNull() ?: 0
                        coroutineScope.launch {
                            LiveGiftStore.updateCommissionSettings(bps, approvedToggle, "admin")
                                .onFailure { adminError = it.localizedMessage }
                                .onSuccess { adminError = null }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Commission Rule", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (adminError != null) {
            Text(adminError!!, color = Rose400, fontSize = 12.sp)
        }

        catalog.forEach { item ->
            var priceText by remember(item.giftId, item.priceJap) { mutableStateOf(item.priceJap.toString()) }
            Surface(
                color = Slate900,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Slate800),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveGiftArtworkBadge(giftId = item.giftId, size = 34.dp, animate = false, showJapWatermark = false)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(if (item.isFixedPrice) "Fixed Price" else "Editable Price", color = if (item.isFixedPrice) Gold400 else Slate400, fontSize = 10.sp)
                    }
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter(Char::isDigit) },
                        enabled = !item.isFixedPrice,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Slate50, unfocusedTextColor = Slate50),
                        modifier = Modifier.width(96.dp)
                    )
                    if (!item.isFixedPrice) {
                        Button(
                            onClick = {
                                val next = priceText.toLongOrNull() ?: return@Button
                                coroutineScope.launch {
                                    LiveGiftStore.updateAdminCatalogPrice(item.giftId, next, item.enabled)
                                        .onFailure { adminError = it.localizedMessage }
                                        .onSuccess { adminError = null }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold400),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("Save", fontSize = 11.sp)
                        }
                    }
                    Switch(
                        checked = item.enabled,
                        onCheckedChange = { nextEnabled ->
                            coroutineScope.launch {
                                LiveGiftStore.updateAdminCatalogPrice(item.giftId, null, nextEnabled)
                                    .onFailure { adminError = it.localizedMessage }
                            }
                        }
                    )
                }
            }
        }
    }
}

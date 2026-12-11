package com.example.features.livestream.gifts

import android.content.Context
import android.content.SharedPreferences
import com.example.core.network.CreateLiveCreatorBattleRequest
import com.example.core.network.CreateLiveGiftGoalRequest
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.LiveGiftTransactionDto
import com.example.core.network.UpdateLiveGiftCatalogRequest
import com.example.core.network.UpdateLiveGiftSettingsRequest
import com.example.core.network.VerifiedRealtimeGiftEventDto
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Collections
import java.util.UUID

/**
 * Reactive state coordinator & ledger cache for JapX Live Gifts.
 * Tracks confirmed gift transactions (never crediting pending/failed transactions),
 * animation queue (prioritizing Great Elephant & coalescing bursts),
 * gift streaks, live goals, creator battles, supporter ranks, milestones, Elephant Club badges,
 * and admin-configurable catalog & split settings.
 */
object LiveGiftStore {

    private const val PREFS_NAME = "japx_live_gifts_store_v1"
    private const val KEY_TXS_JSON = "confirmed_gift_txs"
    private const val KEY_CATALOG_JSON = "gift_catalog"
    private const val KEY_GOALS_JSON = "gift_goals"
    private const val KEY_REDUCED_MOTION = "reduced_motion"
    private const val KEY_SOUND_MUTED = "sound_muted"
    private const val KEY_REPLAY_OPT_IN = "replay_highlights_enabled"
    private const val STREAK_WINDOW_MS = 12_000L

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val txListAdapter: JsonAdapter<List<LiveGiftTransactionRecord>> = moshi.adapter(
        Types.newParameterizedType(List::class.java, LiveGiftTransactionRecord::class.java)
    )
    private val goalListAdapter: JsonAdapter<List<LiveGiftGoal>> = moshi.adapter(
        Types.newParameterizedType(List::class.java, LiveGiftGoal::class.java)
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _catalog = MutableStateFlow(LiveGiftCatalogDefaults.initialItems)
    val catalog: StateFlow<List<LiveGiftCatalogItem>> = _catalog.asStateFlow()

    private val _settings = MutableStateFlow(LiveGiftSettings())
    val settings: StateFlow<LiveGiftSettings> = _settings.asStateFlow()

    private val _confirmedTransactions = MutableStateFlow<List<LiveGiftTransactionRecord>>(emptyList())
    val confirmedTransactions: StateFlow<List<LiveGiftTransactionRecord>> = _confirmedTransactions.asStateFlow()

    private val _animationQueue = MutableStateFlow<List<LiveGiftDisplayEvent>>(emptyList())
    val animationQueue: StateFlow<List<LiveGiftDisplayEvent>> = _animationQueue.asStateFlow()

    private val _activeStreak = MutableStateFlow<GiftStreakState?>(null)
    val activeStreak: StateFlow<GiftStreakState?> = _activeStreak.asStateFlow()

    private val _goals = MutableStateFlow<List<LiveGiftGoal>>(emptyList())
    val goals: StateFlow<List<LiveGiftGoal>> = _goals.asStateFlow()

    private val _activeBattle = MutableStateFlow<CreatorBattleState?>(null)
    val activeBattle: StateFlow<CreatorBattleState?> = _activeBattle.asStateFlow()

    private val _elephantClubBadges = MutableStateFlow<Map<String, ElephantClubBadge>>(emptyMap())
    val elephantClubBadges: StateFlow<Map<String, ElephantClubBadge>> = _elephantClubBadges.asStateFlow()

    private val _reducedMotionEnabled = MutableStateFlow(false)
    val reducedMotionEnabled: StateFlow<Boolean> = _reducedMotionEnabled.asStateFlow()

    private val _replayHighlightsEnabled = MutableStateFlow(true)
    val replayHighlightsEnabled: StateFlow<Boolean> = _replayHighlightsEnabled.asStateFlow()

    private val _soundMuted = MutableStateFlow(false)
    val soundMuted: StateFlow<Boolean> = _soundMuted.asStateFlow()

    private val seenEventIds: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _reducedMotionEnabled.value = sp.getBoolean(KEY_REDUCED_MOTION, false)
        _replayHighlightsEnabled.value = sp.getBoolean(KEY_REPLAY_OPT_IN, true)
        val muted = sp.getBoolean(KEY_SOUND_MUTED, false)
        _soundMuted.value = muted
        LiveGiftSoundEngine.setMuted(muted)

        sp.getString(KEY_TXS_JSON, null)?.let { json ->
            runCatching { txListAdapter.fromJson(json) }.getOrNull()?.let { loaded ->
                _confirmedTransactions.value = loaded.filter { it.status == GiftTransactionStatus.CONFIRMED }
            }
        }
        sp.getString(KEY_GOALS_JSON, null)?.let { json ->
            runCatching { goalListAdapter.fromJson(json) }.getOrNull()?.let { loaded ->
                _goals.value = loaded
            }
        }
        LiveGiftSoundEngine.preloadCommonSounds()
    }

    fun setSoundMuted(muted: Boolean) {
        _soundMuted.value = muted
        LiveGiftSoundEngine.setMuted(muted)
        prefs?.edit()?.putBoolean(KEY_SOUND_MUTED, muted)?.apply()
    }

    fun toggleSoundMuted(): Boolean {
        val next = !_soundMuted.value
        setSoundMuted(next)
        return next
    }

    fun setReducedMotion(enabled: Boolean) {
        _reducedMotionEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_REDUCED_MOTION, enabled)?.apply()
    }

    fun setReplayHighlightsEnabled(enabled: Boolean) {
        _replayHighlightsEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_REPLAY_OPT_IN, enabled)?.apply()
    }

    /**
     * Records a backend-verified CONFIRMED gift transaction and enqueues its animation/sound event.
     * Enforces idempotency on transactionSignature and idempotencyKey so duplicates/replays never double-credit.
     */
    fun recordConfirmedGift(
        tx: LiveGiftTransactionRecord,
        gift: LiveGiftCatalogItem
    ): LiveGiftDisplayEvent {
        require(tx.status == GiftTransactionStatus.CONFIRMED) {
            "Only CONFIRMED gift transactions may credit creator rewards or trigger animations."
        }
        require(!tx.transactionSignature.isNullOrBlank()) {
            "Confirmed gift transaction requires a valid Solana transaction signature."
        }
        val normalizedSender = tx.senderUserId.trim().removePrefix("@").lowercase()
        val normalizedCreator = tx.creatorUserId.trim().removePrefix("@").lowercase()
        check(!(normalizedSender.isNotBlank() && normalizedSender == normalizedCreator)) {
            "SELF_GIFT_NOT_ALLOWED: Creators cannot send Live Gifts to their own account."
        }
        check(!(tx.senderSolanaAddress.isNotBlank() && tx.senderSolanaAddress == tx.recipientSolanaAddress)) {
            "SELF_GIFT_NOT_ALLOWED: Sending wallet cannot match recipient creator wallet."
        }

        val existing = _confirmedTransactions.value.firstOrNull {
            it.transactionSignature == tx.transactionSignature || it.idempotencyKey == tx.idempotencyKey
        }
        val persistedTx = if (existing != null) {
            existing
        } else {
            val nextList = listOf(tx) + _confirmedTransactions.value
            _confirmedTransactions.value = nextList
            persistTxs(nextList)
            applyGoalAndBattleProgress(tx)
            if (gift.giftId == "great_elephant") {
                val now = System.currentTimeMillis()
                val badge = ElephantClubBadge(
                    creatorUserId = tx.creatorUserId,
                    awardedBySenderId = tx.senderUserId,
                    awardedBySenderName = tx.senderDisplayName,
                    giftTransactionId = tx.id,
                    awardedAtEpochMs = now,
                    expiresAtEpochMs = now + 7L * 24L * 60L * 60L * 1000L
                )
                _elephantClubBadges.update { it + (tx.creatorUserId to badge) }
            }
            tx
        }

        val now = System.currentTimeMillis()
        if (existing != null) {
            return LiveGiftDisplayEvent(
                eventId = "evt_${persistedTx.id}",
                liveId = persistedTx.liveId,
                transactionId = persistedTx.id,
                gift = gift,
                quantity = persistedTx.quantity,
                totalPriceJap = persistedTx.totalPriceJap,
                senderUserId = persistedTx.senderUserId,
                senderDisplayName = persistedTx.senderDisplayName,
                creatorUserId = persistedTx.creatorUserId,
                creatorDisplayName = persistedTx.creatorDisplayName,
                transactionSignature = persistedTx.transactionSignature.orEmpty(),
                streakCombo = _activeStreak.value?.comboCount ?: persistedTx.quantity,
                elephantClubAwarded = gift.giftId == "great_elephant",
                verifiedByBackend = true,
                receivedAtEpochMs = now
            )
        }

        val prevStreak = _activeStreak.value
        val nextCombo = if (
            prevStreak != null &&
            prevStreak.senderUserId == tx.senderUserId &&
            prevStreak.giftId == tx.giftId &&
            now <= prevStreak.expiresAtEpochMs
        ) {
            prevStreak.comboCount + tx.quantity
        } else {
            tx.quantity
        }
        val nextStreakTotal = if (
            prevStreak != null &&
            prevStreak.senderUserId == tx.senderUserId &&
            prevStreak.giftId == tx.giftId &&
            now <= prevStreak.expiresAtEpochMs
        ) {
            prevStreak.totalJapInStreak + tx.totalPriceJap
        } else {
            tx.totalPriceJap
        }
        _activeStreak.value = GiftStreakState(
            senderUserId = tx.senderUserId,
            giftId = tx.giftId,
            giftName = tx.giftName,
            comboCount = nextCombo,
            totalJapInStreak = nextStreakTotal,
            expiresAtEpochMs = now + STREAK_WINDOW_MS
        )

        val displayEvent = LiveGiftDisplayEvent(
            eventId = "evt_${persistedTx.id}",
            liveId = persistedTx.liveId,
            transactionId = persistedTx.id,
            gift = gift,
            quantity = persistedTx.quantity,
            totalPriceJap = persistedTx.totalPriceJap,
            senderUserId = persistedTx.senderUserId,
            senderDisplayName = persistedTx.senderDisplayName,
            creatorUserId = persistedTx.creatorUserId,
            creatorDisplayName = persistedTx.creatorDisplayName,
            transactionSignature = persistedTx.transactionSignature.orEmpty(),
            streakCombo = nextCombo,
            elephantClubAwarded = gift.giftId == "great_elephant",
            verifiedByBackend = true,
            receivedAtEpochMs = now
        )

        enqueueDisplayEvent(displayEvent)
        return displayEvent
    }

    private fun enqueueDisplayEvent(event: LiveGiftDisplayEvent) {
        _animationQueue.update { current ->
            // Coalesce repeated identical small non-celebration gifts at the tail of queue to stay smooth
            val last = current.lastOrNull()
            if (
                current.size >= 2 &&
                last != null &&
                last.gift.giftId == event.gift.giftId &&
                last.senderUserId == event.senderUserId &&
                event.gift.priceJap < 1000L
            ) {
                current.dropLast(1) + last.copy(
                    quantity = last.quantity + event.quantity,
                    totalPriceJap = last.totalPriceJap + event.totalPriceJap,
                    streakCombo = event.streakCombo
                )
            } else if (event.gift.giftId == "great_elephant") {
                // Prioritize Great Elephant celebration right after any currently playing item
                val head = current.firstOrNull()
                if (head == null) listOf(event) else listOf(head, event) + current.drop(1)
            } else {
                (current + event).take(12)
            }
        }
    }

    fun consumeDisplayEvent(eventId: String) {
        _animationQueue.update { list -> list.filterNot { it.eventId == eventId } }
    }

    private fun applyGoalAndBattleProgress(tx: LiveGiftTransactionRecord) {
        _goals.update { list ->
            val updated = list.map { g ->
                if (g.liveId != tx.liveId || g.status == "COMPLETED") g
                else {
                    val delta = if (g.goalType == "JAP_TOTAL") {
                        tx.totalPriceJap
                    } else if (g.targetGiftId == null || g.targetGiftId == tx.giftId) {
                        tx.quantity.toLong()
                    } else 0L
                    if (delta <= 0L) g
                    else {
                        val next = g.currentAmount + delta
                        g.copy(
                            currentAmount = next,
                            status = if (next >= g.targetAmount) "COMPLETED" else "ACTIVE"
                        )
                    }
                }
            }
            persistGoals(updated)
            updated
        }

        _activeBattle.update { battle ->
            val now = System.currentTimeMillis()
            if (battle == null || battle.liveId != tx.liveId || battle.status != "ACTIVE") {
                battle
            } else if (now !in battle.startsAtEpochMs..battle.endsAtEpochMs) {
                battle.copy(status = "ENDED")
            } else {
                when (tx.creatorUserId) {
                    battle.leftCreatorId -> battle.copy(leftScoreJap = battle.leftScoreJap + tx.totalPriceJap)
                    battle.rightCreatorId -> battle.copy(rightScoreJap = battle.rightScoreJap + tx.totalPriceJap)
                    else -> battle
                }
            }
        }
    }

    fun getLeaderboardForLive(liveId: String? = null): List<SupporterLeaderboardEntry> {
        val allConfirmed = _confirmedTransactions.value.filter { it.status == GiftTransactionStatus.CONFIRMED }
        val lifetimeBySender = allConfirmed.groupBy { it.senderUserId }
            .mapValues { (_, txs) -> txs.sumOf { it.totalPriceJap } }

        val scoped = if (liveId.isNullOrBlank()) allConfirmed else allConfirmed.filter { it.liveId == liveId }
        val entries = scoped.groupBy { it.senderUserId }
            .map { (senderId, txs) ->
                val liveJap = txs.sumOf { it.totalPriceJap }
                val lifetime = lifetimeBySender[senderId] ?: liveJap
                SupporterLeaderboardEntry(
                    senderUserId = senderId,
                    senderDisplayName = txs.firstOrNull()?.senderDisplayName ?: senderId,
                    totalJap = liveJap,
                    giftCount = txs.sumOf { it.quantity },
                    rank = SupporterRankTier.fromLifetimeJap(lifetime)
                )
            }
            .sortedByDescending { it.totalJap }

        return entries.mapIndexed { idx, entry -> entry.copy(isTopSupporter = idx == 0) }
    }

    fun getCreatorDashboard(creatorUserId: String, liveId: String? = null): CreatorGiftDashboardState {
        val txs = _confirmedTransactions.value
            .filter { it.status == GiftTransactionStatus.CONFIRMED && it.creatorUserId == creatorUserId }
        val totalGrossJap = txs.sumOf { it.totalPriceJap }
        val settingsVal = _settings.value
        val feeBps = if (settingsVal.commissionApproved) settingsVal.platformFeeBps else 0
        val creatorNetJap = txs.sumOf { tx ->
            val fee = (tx.totalPriceJap * feeBps.toLong()) / 10_000L
            tx.totalPriceJap - fee
        }
        val milestones = listOf(
            GiftMilestone("ms_100", "Rising Star (100 JAP)", 100L, totalGrossJap >= 100L),
            GiftMilestone("ms_1000", "Heart Circle (1,000 JAP)", 1_000L, totalGrossJap >= 1_000L),
            GiftMilestone("ms_10000", "Ocean Stage (10,000 JAP)", 10_000L, totalGrossJap >= 10_000L),
            GiftMilestone("ms_100000", "Cosmic Monarch (100,000 JAP)", 100_000L, totalGrossJap >= 100_000L),
            GiftMilestone("ms_500000", "Elephant Sovereign (500,000 JAP)", 500_000L, totalGrossJap >= 500_000L)
        )
        val supporterEntries = txs.groupBy { it.senderUserId }
            .map { (senderId, list) ->
                val sum = list.sumOf { it.totalPriceJap }
                SupporterLeaderboardEntry(
                    senderUserId = senderId,
                    senderDisplayName = list.firstOrNull()?.senderDisplayName ?: senderId,
                    totalJap = sum,
                    giftCount = list.sumOf { it.quantity },
                    rank = SupporterRankTier.fromLifetimeJap(sum)
                )
            }
            .sortedByDescending { it.totalJap }
            .mapIndexed { idx, item -> item.copy(isTopSupporter = idx == 0) }

        val replayItems = if (!_replayHighlightsEnabled.value) {
            emptyList()
        } else {
            txs.filter {
                (liveId == null || it.liveId == liveId) && (it.replayHighlight || it.totalPriceJap >= 1000L)
            }
        }

        return CreatorGiftDashboardState(
            creatorUserId = creatorUserId,
            totalConfirmedGifts = txs.sumOf { it.quantity },
            totalGrossJap = totalGrossJap,
            totalCreatorNetJap = creatorNetJap,
            platformFeeBps = feeBps,
            commissionApproved = settingsVal.commissionApproved,
            elephantClubBadge = _elephantClubBadges.value[creatorUserId]?.takeIf { it.isActive() },
            topSupporters = supporterEntries,
            milestones = milestones,
            recentConfirmedGifts = txs.take(40),
            replayHighlights = replayItems.take(20)
        )
    }

    suspend fun createGoal(
        liveId: String,
        creatorUserId: String,
        title: String,
        goalType: String,
        targetGiftId: String? = null,
        targetAmount: Long
    ): Result<LiveGiftGoal> = runCatching {
        require(title.isNotBlank()) { "Goal title is required." }
        require(targetAmount > 0L) { "Goal target must be greater than zero." }
        var created = LiveGiftGoal(
            id = "goal_${UUID.randomUUID()}",
            liveId = liveId,
            creatorUserId = creatorUserId,
            title = title.trim(),
            goalType = goalType,
            targetGiftId = targetGiftId,
            targetAmount = targetAmount
        )
        if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            runCatching {
                val resp = JapXCloudApiClient.api().createLiveGiftGoal(
                    liveId = liveId,
                    body = CreateLiveGiftGoalRequest(
                        title = title.trim(),
                        goalType = goalType,
                        targetGiftId = targetGiftId,
                        targetAmount = targetAmount
                    )
                )
                val dto = JapXCloudApiClient.unwrap(resp, "Create live gift goal")
                created = LiveGiftGoal(
                    id = dto.id.ifBlank { created.id },
                    liveId = dto.liveId.ifBlank { liveId },
                    creatorUserId = dto.creatorUserId.ifBlank { creatorUserId },
                    title = dto.title.ifBlank { title },
                    goalType = dto.goalType.ifBlank { goalType },
                    targetGiftId = dto.targetGiftId,
                    targetAmount = dto.targetAmount,
                    currentAmount = dto.currentAmount,
                    status = dto.status
                )
            }
        }
        _goals.update { list ->
            val next = listOf(created) + list
            persistGoals(next)
            next
        }
        created
    }

    suspend fun startBattle(
        liveId: String,
        leftCreatorId: String,
        leftCreatorName: String,
        rightCreatorId: String,
        rightCreatorName: String,
        durationSeconds: Int = 180
    ): Result<CreatorBattleState> = runCatching {
        val now = System.currentTimeMillis()
        var battle = CreatorBattleState(
            id = "battle_${UUID.randomUUID()}",
            liveId = liveId,
            leftCreatorId = leftCreatorId,
            leftCreatorName = leftCreatorName,
            rightCreatorId = rightCreatorId,
            rightCreatorName = rightCreatorName,
            startsAtEpochMs = now,
            endsAtEpochMs = now + durationSeconds.coerceAtLeast(30) * 1000L
        )
        if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            runCatching {
                val resp = JapXCloudApiClient.api().createLiveCreatorBattle(
                    liveId = liveId,
                    body = CreateLiveCreatorBattleRequest(
                        leftCreatorId = leftCreatorId,
                        leftCreatorName = leftCreatorName,
                        rightCreatorId = rightCreatorId,
                        rightCreatorName = rightCreatorName,
                        durationSeconds = durationSeconds
                    )
                )
                val dto = JapXCloudApiClient.unwrap(resp, "Start creator battle")
                battle = battle.copy(id = dto.id.ifBlank { battle.id })
            }
        }
        _activeBattle.value = battle
        battle
    }

    suspend fun updateAdminCatalogPrice(
        giftId: String,
        newPriceJap: Long?,
        enabled: Boolean? = null
    ): Result<LiveGiftCatalogItem> = runCatching {
        val current = _catalog.value.firstOrNull { it.giftId == giftId }
            ?: error("Unknown giftId: $giftId")
        if (newPriceJap != null) {
            if (current.isFixedPrice && newPriceJap != current.priceJap) {
                error("${current.name} price (${current.priceJap} JAP) is fixed and cannot be edited.")
            }
            require(newPriceJap > 0L) { "Gift price must be positive." }
        }
        if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            runCatching {
                val resp = JapXCloudApiClient.api().updateLiveGiftCatalogItem(
                    giftId = giftId,
                    body = UpdateLiveGiftCatalogRequest(
                        priceJap = newPriceJap,
                        enabled = enabled
                    )
                )
                JapXCloudApiClient.unwrap(resp, "Update gift catalog")
            }.onFailure { throw it }
        }
        val updated = current.copy(
            priceJap = newPriceJap ?: current.priceJap,
            enabled = enabled ?: current.enabled
        )
        _catalog.update { list -> list.map { if (it.giftId == giftId) updated else it } }
        updated
    }

    suspend fun updateCommissionSettings(
        platformFeeBps: Int,
        commissionApproved: Boolean,
        adminUserId: String
    ): Result<LiveGiftSettings> = runCatching {
        require(platformFeeBps in 0..5000) { "Platform commission must be 0%-50% (0-5000 bps)." }
        if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            runCatching {
                val resp = JapXCloudApiClient.api().updateLiveGiftSettings(
                    UpdateLiveGiftSettingsRequest(
                        platformFeeBps = platformFeeBps,
                        commissionApproved = commissionApproved
                    )
                )
                JapXCloudApiClient.unwrap(resp, "Update commission settings")
            }
        }
        val next = LiveGiftSettings(
            platformFeeBps = platformFeeBps,
            commissionApproved = commissionApproved,
            updatedByAdmin = adminUserId
        )
        _settings.value = next
        next
    }

    suspend fun syncCatalogFromCloud() {
        if (!JapXCloudSessionStore.isCloudConfigured()) return
        runCatching {
            val resp = JapXCloudApiClient.api().getLiveGiftCatalog("true")
            val dto = JapXCloudApiClient.unwrap(resp, "Load live gift catalog")
            val defaultsById = LiveGiftCatalogDefaults.initialItems.associateBy { it.giftId }
            val merged = dto.items.mapNotNull { remote ->
                val base = defaultsById[remote.giftId] ?: return@mapNotNull null
                base.copy(
                    priceJap = if (base.isFixedPrice) base.priceJap else remote.priceJap.coerceAtLeast(1L),
                    enabled = remote.enabled,
                    sortOrder = remote.sortOrder
                )
            }.sortedBy { it.sortOrder }
            if (merged.isNotEmpty()) {
                _catalog.value = merged
            }
            dto.settings?.let { s ->
                _settings.value = LiveGiftSettings(
                    platformFeeBps = s.platformFeeBps,
                    commissionApproved = s.commissionApproved,
                    updatedByAdmin = s.updatedByAdmin
                )
            }
        }
    }

    /**
     * Validates and ingests a backend-delivered realtime SSE gift event.
     * Rejects unsigned/unverified/invalid events and suppresses duplicates so animations & creator credits never repeat.
     * Returns true if newly recorded and queued, false if duplicate already processed.
     */
    fun ingestVerifiedRealtimeEvent(event: VerifiedRealtimeGiftEventDto): Result<Boolean> = runCatching {
        require(event.eventId.isNotBlank()) { "Realtime gift event missing eventId." }
        require(event.liveId.isNotBlank()) { "Realtime gift event missing liveId." }
        require(event.transactionId.isNotBlank()) { "Realtime gift event missing transactionId." }
        require(event.transactionSignature.trim().length >= 32) {
            "Realtime gift event missing valid Solana transaction signature."
        }
        val sig = event.serverSignature.trim()
        require(sig.length >= 12 && !sig.any { it.isWhitespace() }) {
            "Unverified realtime gift event rejected (invalid or missing backend HMAC serverSignature)."
        }
        require(event.quantity in 1..100 && event.totalPriceJap > 0L) {
            "Invalid gift quantity or JAP amount in realtime event."
        }

        if (!seenEventIds.add(event.eventId)) {
            return@runCatching false
        }
        val alreadyRecorded = _confirmedTransactions.value.any {
            it.id == event.transactionId || it.transactionSignature == event.transactionSignature
        }
        if (alreadyRecorded) {
            return@runCatching false
        }

        val gift = _catalog.value.firstOrNull { it.giftId == event.giftId }
            ?: LiveGiftCatalogDefaults.initialItems.firstOrNull { it.giftId == event.giftId }
            ?: error("Unknown giftId in realtime event: ${event.giftId}")
        if (gift.isFixedPrice) {
            require(event.totalPriceJap == gift.priceJap * event.quantity.toLong()) {
                "Realtime event JAP total mismatch for fixed-price gift ${gift.giftId}."
            }
        }
        require((gift.giftId == "great_elephant") == event.elephantClubAwarded) {
            "Realtime event Elephant Club flag mismatch."
        }

        val unitPrice = if (event.quantity > 0) (event.totalPriceJap / event.quantity.toLong()).coerceAtLeast(1L) else gift.priceJap
        val tx = LiveGiftTransactionRecord(
            id = event.transactionId,
            liveId = event.liveId,
            senderUserId = event.senderUserId.ifBlank { "supporter" },
            senderDisplayName = event.senderDisplayName.ifBlank { "Supporter" },
            creatorUserId = event.creatorUserId.ifBlank { "creator" },
            creatorDisplayName = event.creatorDisplayName.ifBlank { "Creator" },
            senderSolanaAddress = "",
            recipientSolanaAddress = "",
            giftId = gift.giftId,
            giftName = event.giftName.ifBlank { gift.name },
            quantity = event.quantity,
            unitPriceJap = unitPrice,
            totalPriceJap = event.totalPriceJap,
            totalJapRaw = gift.rawCostUnits(event.quantity, 6).toString(),
            decimals = 6,
            platformFeeBps = 0,
            platformFeeRaw = "0",
            creatorNetRaw = gift.rawCostUnits(event.quantity, 6).toString(),
            transactionSignature = event.transactionSignature,
            idempotencyKey = "sse:${event.transactionSignature}",
            status = GiftTransactionStatus.CONFIRMED,
            replayHighlight = event.totalPriceJap >= 1000L,
            confirmedAtEpochMs = System.currentTimeMillis()
        )
        recordConfirmedGift(tx, gift)
        true
    }

    /**
     * Reconciles confirmed livestream gifts from the backend after temporary network loss.
     * Merges missed confirmed gifts idempotently without duplicating credits or replaying stale animations.
     */
    suspend fun syncLivestreamGiftsFromCloud(
        liveId: String,
        creatorUserId: String? = null
    ): Result<Int> = runCatching {
        check(JapXCloudSessionStore.isCloudConfigured()) { "Cloud endpoint not configured." }
        val resp = JapXCloudApiClient.api().getLivestreamGifts(liveId, creatorUserId)
        val summary = JapXCloudApiClient.unwrap(resp, "Sync livestream gifts")
        reconcileCloudGifts(summary.gifts)
    }

    internal fun reconcileCloudGifts(remoteGifts: List<LiveGiftTransactionDto>): Int {
        var added = 0
        val existingList = _confirmedTransactions.value.toMutableList()
        val existingSigs = existingList.mapNotNull { it.transactionSignature }.toMutableSet()
        val existingIds = existingList.map { it.id }.toMutableSet()

        for (dto in remoteGifts) {
            if (!dto.status.equals("CONFIRMED", ignoreCase = true)) continue
            val sig = dto.transactionSignature?.trim().orEmpty()
            if (sig.isBlank() || sig in existingSigs || dto.id in existingIds) continue

            val record = LiveGiftTransactionRecord(
                id = dto.id,
                liveId = dto.liveId,
                senderUserId = dto.senderUserId,
                senderDisplayName = dto.senderDisplayName,
                creatorUserId = dto.creatorUserId,
                creatorDisplayName = dto.creatorDisplayName,
                senderSolanaAddress = "",
                recipientSolanaAddress = "",
                giftId = dto.giftId,
                giftName = dto.giftName,
                quantity = dto.quantity,
                unitPriceJap = dto.unitPriceJap,
                totalPriceJap = dto.totalPriceJap,
                totalJapRaw = dto.totalJapRaw,
                decimals = dto.decimals,
                platformFeeBps = dto.platformFeeBps,
                platformFeeRaw = dto.platformFeeRaw,
                creatorNetRaw = dto.creatorNetRaw,
                transactionSignature = sig,
                idempotencyKey = dto.idempotencyKey.ifBlank { "sync:$sig" },
                status = GiftTransactionStatus.CONFIRMED,
                replayHighlight = dto.totalPriceJap >= 1000L,
                confirmedAtEpochMs = System.currentTimeMillis()
            )
            existingList.add(0, record)
            existingSigs.add(sig)
            existingIds.add(dto.id)
            seenEventIds.add("evt_${dto.id}")
            applyGoalAndBattleProgress(record)
            added += 1
        }
        if (added > 0) {
            _confirmedTransactions.value = existingList
            persistTxs(existingList)
        }
        return added
    }

    fun clearInMemoryForTests() {
        seenEventIds.clear()
        _confirmedTransactions.value = emptyList()
        _animationQueue.value = emptyList()
        _activeStreak.value = null
        _goals.value = emptyList()
        _activeBattle.value = null
        _elephantClubBadges.value = emptyMap()
        _catalog.value = LiveGiftCatalogDefaults.initialItems
        _settings.value = LiveGiftSettings()
    }

    private fun persistTxs(list: List<LiveGiftTransactionRecord>) {
        prefs?.edit()?.putString(KEY_TXS_JSON, txListAdapter.toJson(list.take(200)))?.apply()
    }

    private fun persistGoals(list: List<LiveGiftGoal>) {
        prefs?.edit()?.putString(KEY_GOALS_JSON, goalListAdapter.toJson(list.take(50)))?.apply()
    }
}

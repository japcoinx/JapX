package com.example.core.pulse

import com.example.services.video.VideoModel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Normalized 0..1 engagement and relevance signals for a JapX post.
 */
data class ContentSignals(
    val completionRate: Float,
    val averageWatchRatio: Float,
    val likeRate: Float,
    val shareRate: Float,
    val saveRate: Float,
    val commentRate: Float,
    val replayRate: Float,
    val topicMatch: Float,
    val recencyFactor: Float = 1.0f,
    val hideOrReportPenalty: Float = 0.0f,
    val suspiciousEngagementPenalty: Float = 0.0f,
    val creatorExposurePenalty: Float = 0.0f
)

enum class FeedSourceBucket(val label: String, val targetShare: Float) {
    PERSONAL_INTERESTS("Personal Interests", 0.40f),
    TRENDING_TOPICS("Trending Topics", 0.20f),
    NEW_CREATORS("New Creator Boost", 0.15f),
    FOLLOWED_CREATORS("Followed Creators", 0.15f),
    SURPRISE_DISCOVERY("Surprise Discovery", 0.10f)
}

enum class ViralDistributionStage(
    val stageNumber: Int,
    val title: String,
    val description: String
) {
    STAGE_1_INITIAL_TESTING(
        stageNumber = 1,
        title = "Stage 1 · Initial Testing",
        description = "Shown to a focused early audience matching topic keywords"
    ),
    STAGE_2_PERFORMANCE_EVALUATION(
        stageNumber = 2,
        title = "Stage 2 · Performance Check",
        description = "Measuring completion, watch ratio, saves, shares & feedback"
    ),
    STAGE_3_WIDER_DISTRIBUTION(
        stageNumber = 3,
        title = "Stage 3 · Wider Reach",
        description = "Strong retention unlocks broader discovery cohorts"
    ),
    STAGE_4_TRENDING_ELIGIBILITY(
        stageNumber = 4,
        title = "Stage 4 · Trending Eligible",
        description = "Entering topic feeds and regional city pulse"
    ),
    STAGE_5_GLOBAL_DISCOVERY(
        stageNumber = 5,
        title = "Stage 5 · Global Discovery",
        description = "Recommended internationally across JapX Pulse"
    )
}

data class PulseFeedAllocation(
    val personalInterests: Float = 0.40f,
    val trendingTopics: Float = 0.20f,
    val newCreators: Float = 0.15f,
    val followedCreators: Float = 0.15f,
    val surpriseDiscovery: Float = 0.10f
)

data class PulseRankedItem(
    val video: VideoModel,
    val pulseScore: Float,
    val normalizedScorePercent: Int,
    val bucket: FeedSourceBucket,
    val topic: PulseTopic,
    val viralStage: ViralDistributionStage,
    val signals: ContentSignals,
    val regionTag: String
)

data class CreatorPulseMetadata(
    val followerCount: Int = 50,
    val publishedAgeHours: Float = 12f,
    val averageCompletionRate: Float? = null,
    val averageWatchRatio: Float? = null,
    val replayRate: Float? = null,
    val hideReportsCount: Int = 0,
    val regionTag: String = "Global"
)

/**
 * JapX Pulse — Algorithm V1
 *
 * Implements the five-source hybrid feed architecture:
 * 40% Personal Interests, 20% Trending Topics, 15% New Creators (with strong discovery boost),
 * 15% Followed Creators, 10% Surprise Discovery — distributed globally from day one.
 *
 * Ensures views alone never make low-retention posts go viral: completion rate (25%),
 * watch ratio (15%), shares (15%), saves (15%), likes (15%), comments (10%), replays (5% scaled),
 * plus topic relevance (10%), recency decay, negative feedback penalties, and integrity guards.
 */
object JapXPulseEngine {

    val supportedCities: List<String> = listOf("Global", "Nairobi", "Dubai", "Lagos", "London")

    /**
     * Core JapX Pulse formula matching the V1 specification:
     *   (completionRate * 0.25 + averageWatchRatio * 0.15 + likeRate * 0.15 +
     *    shareRate * 0.15 + saveRate * 0.15 + commentRate * 0.10 + replayRate * 0.05) * 0.90
     *   + topicMatch * 0.10
     */
    fun calculateJapXPulseScore(s: ContentSignals): Float {
        val completion = s.completionRate.coerceIn(0f, 1f)
        val watchRatio = s.averageWatchRatio.coerceIn(0f, 1f)
        val like = s.likeRate.coerceIn(0f, 1f)
        val share = s.shareRate.coerceIn(0f, 1f)
        val save = s.saveRate.coerceIn(0f, 1f)
        val comment = s.commentRate.coerceIn(0f, 1f)
        val replay = s.replayRate.coerceIn(0f, 1f)
        val topicMatch = s.topicMatch.coerceIn(0f, 1f)

        val qualityCore = (
            completion * 0.25f +
                watchRatio * 0.15f +
                like * 0.15f +
                share * 0.15f +
                save * 0.15f +
                comment * 0.10f +
                replay * 0.05f
            ) * 0.90f + topicMatch * 0.10f

        // Views alone cannot overcome terrible retention (e.g., 2s swipe-away drop-offs):
        val retentionGate = (0.35f + 0.65f * ((completion * 0.65f + watchRatio * 0.35f).coerceIn(0f, 1f)))
        val recencyMultiplier = (0.65f + 0.35f * s.recencyFactor.coerceIn(0f, 1f))
        val penaltyMultiplier = (
            1.0f -
                s.hideOrReportPenalty.coerceIn(0f, 0.85f) * 0.70f -
                s.suspiciousEngagementPenalty.coerceIn(0f, 0.85f) * 0.60f -
                s.creatorExposurePenalty.coerceIn(0f, 0.60f) * 0.40f
            ).coerceIn(0.05f, 1.0f)

        return (qualityCore * retentionGate * recencyMultiplier * penaltyMultiplier).coerceIn(0f, 1f)
    }

    /**
     * Dynamically adapts the 40/20/15/15/10 starter mix as viewer interaction history matures.
     */
    fun adaptiveAllocation(interactionCount: Int, followedCount: Int): PulseFeedAllocation {
        if (interactionCount < 5) {
            return PulseFeedAllocation()
        }
        val personal = (0.40f + (interactionCount.coerceAtMost(40) / 40f) * 0.05f).coerceIn(0.35f, 0.45f)
        val followed = if (followedCount > 0) 0.15f else 0.08f
        val newCreators = if (followedCount == 0) 0.20f else 0.15f
        val trending = 0.20f
        val surprise = (1.0f - (personal + trending + newCreators + followed)).coerceAtLeast(0.08f)
        val sum = personal + trending + newCreators + followed + surprise
        return PulseFeedAllocation(
            personalInterests = personal / sum,
            trendingTopics = trending / sum,
            newCreators = newCreators / sum,
            followedCreators = followed / sum,
            surpriseDiscovery = surprise / sum
        )
    }

    fun deriveSignals(
        video: VideoModel,
        preferences: Map<String, Float>,
        creatorMeta: CreatorPulseMetadata = inferCreatorMetadata(video),
        creatorOccurrencesSoFar: Int = 0
    ): Pair<ContentSignals, PulseTopic> {
        val classification = JapXTopicsEngine.classifyContent(
            title = "",
            description = video.description,
            explicitTopic = video.topic
        )
        val topic = classification.primaryTopic
        val eligibleViewers = maxOf(video.viewsCount, video.likesCount * 4, 120).toFloat()

        val likeRate = (video.likesCount / eligibleViewers).coerceIn(0f, 0.35f) / 0.35f
        val shareRate = (video.sharesCount / eligibleViewers).coerceIn(0f, 0.08f) / 0.08f
        val saveRate = (video.savesCount / eligibleViewers).coerceIn(0f, 0.12f) / 0.12f
        val commentRate = (video.commentsCount / eligibleViewers).coerceIn(0f, 0.06f) / 0.06f

        val inferredCompletion = creatorMeta.averageCompletionRate
            ?: (0.36f + likeRate * 0.28f + saveRate * 0.26f + shareRate * 0.10f).coerceIn(0.15f, 0.96f)
        val inferredWatchRatio = creatorMeta.averageWatchRatio
            ?: (inferredCompletion * 0.90f + 0.08f).coerceIn(0.15f, 1.0f)
        val inferredReplay = creatorMeta.replayRate
            ?: ((saveRate * 0.55f + shareRate * 0.45f) * 0.85f).coerceIn(0f, 1f)

        val authorPref = preferences["author:${video.authorName}"] ?: 0f
        val topicPref = preferences["topic:${topic.id}"] ?: 0f
        val kwPref = classification.matchedKeywords.sumOf { kw ->
            (preferences["kw:$kw"] ?: 0f).toDouble()
        }.toFloat()
        val rawMatch = (authorPref * 0.4f + topicPref * 0.5f + kwPref * 0.35f) / 8.0f
        val topicMatch = maxOf(rawMatch.coerceIn(0f, 1f), classification.confidence * 0.45f).coerceIn(0f, 1f)

        // Exponential recency factor: fresh posts stay near 1.0, decaying gently over days
        val recencyFactor = exp(-creatorMeta.publishedAgeHours.coerceAtLeast(0f) / 72f).coerceIn(0.20f, 1.0f)

        val negativeCount = creatorMeta.hideReportsCount + (preferences["hide:${video.id}"]?.toInt() ?: 0)
        val hidePenalty = (negativeCount / 5f).coerceIn(0f, 0.85f)

        // Guard against artificial view inflation (huge view count with near-zero completion/engagement)
        val engagementDensity = (likeRate + saveRate + shareRate) / 3f
        val suspiciousPenalty = if (video.viewsCount > 10_000 && (inferredCompletion < 0.18f || engagementDensity < 0.04f)) {
            0.55f
        } else {
            0f
        }

        val exposurePenalty = if (creatorOccurrencesSoFar > 0) {
            (creatorOccurrencesSoFar * 0.22f).coerceIn(0f, 0.60f)
        } else {
            0f
        }

        return ContentSignals(
            completionRate = inferredCompletion,
            averageWatchRatio = inferredWatchRatio,
            likeRate = likeRate,
            shareRate = shareRate,
            saveRate = saveRate,
            commentRate = commentRate,
            replayRate = inferredReplay,
            topicMatch = topicMatch,
            recencyFactor = recencyFactor,
            hideOrReportPenalty = hidePenalty,
            suspiciousEngagementPenalty = suspiciousPenalty,
            creatorExposurePenalty = exposurePenalty
        ) to topic
    }

    fun evaluateViralStage(
        video: VideoModel,
        signals: ContentSignals,
        topic: PulseTopic
    ): ViralDistributionStage {
        val coreScore = calculateJapXPulseScore(signals)
        val qualitySignalsPass = signals.completionRate >= 0.48f && signals.hideOrReportPenalty < 0.20f
        return when {
            coreScore >= 0.56f && qualitySignalsPass && (video.savesCount + video.sharesCount >= 1200 || topic.isTrending) ->
                ViralDistributionStage.STAGE_5_GLOBAL_DISCOVERY
            coreScore >= 0.45f && qualitySignalsPass ->
                ViralDistributionStage.STAGE_4_TRENDING_ELIGIBILITY
            coreScore >= 0.34f && signals.completionRate >= 0.35f ->
                ViralDistributionStage.STAGE_3_WIDER_DISTRIBUTION
            video.viewsCount >= 50 || video.likesCount + video.savesCount >= 10 ->
                ViralDistributionStage.STAGE_2_PERFORMANCE_EVALUATION
            else ->
                ViralDistributionStage.STAGE_1_INITIAL_TESTING
        }
    }

    /**
     * Ranks candidate posts into the five hybrid Pulse buckets using strong new-creator boost
     * and global-from-day-one discovery.
     */
    fun buildHybridPulseFeed(
        videos: List<VideoModel>,
        preferences: Map<String, Float>,
        followedAuthors: Set<String> = emptySet(),
        hiddenVideoIds: Set<String> = emptySet(),
        regionFilter: String = "Global",
        metadataByVideoId: Map<String, CreatorPulseMetadata> = emptyMap(),
        interactionCount: Int = 0
    ): List<PulseRankedItem> {
        val visible = videos.filterNot { it.id in hiddenVideoIds || (preferences["hide:${it.id}"] ?: 0f) > 0f }
        if (visible.isEmpty()) return emptyList()

        val allFollowing = followedAuthors + visible.filter { it.isFollowingAuthor }.map { it.authorName }
        val scoredCandidates = visible.map { video ->
            val meta = metadataByVideoId[video.id] ?: inferCreatorMetadata(video)
            val (signals, topic) = deriveSignals(video, preferences, meta)
            val baseScore = calculateJapXPulseScore(signals)

            // Strong new-creator discovery boost for V1: follower count does not gate reach
            val isNewCreator = meta.followerCount < 1_000 || video.isUserUploaded || video.viewsCount < 25_000
            val newCreatorBoost = if (isNewCreator && signals.completionRate >= 0.35f) 0.14f else 0f

            val regionBoost = if (
                regionFilter.equals("Global", ignoreCase = true) ||
                meta.regionTag.equals(regionFilter, ignoreCase = true) ||
                topic.geoRelevance.any { it.equals(regionFilter, ignoreCase = true) }
            ) {
                0.06f
            } else {
                0f
            }

            val finalScore = (baseScore + newCreatorBoost + regionBoost).coerceIn(0f, 1f)
            val isFollowed = video.authorName in allFollowing
            val bucket = when {
                isNewCreator -> FeedSourceBucket.NEW_CREATORS
                isFollowed && signals.topicMatch < 0.65f -> FeedSourceBucket.FOLLOWED_CREATORS
                signals.topicMatch >= 0.50f -> FeedSourceBucket.PERSONAL_INTERESTS
                topic.isTrending -> FeedSourceBucket.TRENDING_TOPICS
                else -> FeedSourceBucket.SURPRISE_DISCOVERY
            }

            PulseRankedItem(
                video = video,
                pulseScore = finalScore,
                normalizedScorePercent = (finalScore * 100f).roundToInt().coerceIn(1, 99),
                bucket = bucket,
                topic = topic,
                viralStage = evaluateViralStage(video, signals, topic),
                signals = signals,
                regionTag = meta.regionTag
            )
        }.sortedByDescending { it.pulseScore }

        val allocation = adaptiveAllocation(interactionCount, allFollowing.size)
        return interleaveByAllocation(scoredCandidates, allocation)
    }

    private fun interleaveByAllocation(
        candidates: List<PulseRankedItem>,
        allocation: PulseFeedAllocation
    ): List<PulseRankedItem> {
        val byBucket = candidates.groupBy { it.bucket }.mapValues { it.value.toMutableList() }
        val fallbackPool = candidates.toMutableList()
        val selected = mutableListOf<PulseRankedItem>()
        val usedIds = HashSet<String>()

        // 20-slot repeating allocation cycle approximates 40 / 20 / 15 / 15 / 10
        val cycle = buildList {
            val personalSlots = (allocation.personalInterests * 20f).roundToInt().coerceAtLeast(1)
            val trendingSlots = (allocation.trendingTopics * 20f).roundToInt().coerceAtLeast(1)
            val newCreatorSlots = (allocation.newCreators * 20f).roundToInt().coerceAtLeast(1)
            val followedSlots = (allocation.followedCreators * 20f).roundToInt().coerceAtLeast(1)
            val surpriseSlots = (20 - personalSlots - trendingSlots - newCreatorSlots - followedSlots).coerceAtLeast(1)

            val queues = listOf(
                FeedSourceBucket.PERSONAL_INTERESTS to personalSlots,
                FeedSourceBucket.TRENDING_TOPICS to trendingSlots,
                FeedSourceBucket.NEW_CREATORS to newCreatorSlots,
                FeedSourceBucket.FOLLOWED_CREATORS to followedSlots,
                FeedSourceBucket.SURPRISE_DISCOVERY to surpriseSlots
            ).map { it.first to it.second }.toMutableList()

            val remaining = queues.map { it.second }.toIntArray()
            while (remaining.any { it > 0 }) {
                for (i in queues.indices) {
                    if (remaining[i] > 0) {
                        add(queues[i].first)
                        remaining[i]--
                    }
                }
            }
        }

        var cursor = 0
        while (selected.size < candidates.size && cursor < candidates.size * 3) {
            val targetBucket = cycle[cursor % cycle.size]
            cursor++
            val lastAuthor = selected.lastOrNull()?.video?.authorName
            val pool = byBucket[targetBucket]
            val candidate = pool?.firstOrNull { it.video.id !in usedIds && it.video.authorName != lastAuthor }
                ?: pool?.firstOrNull { it.video.id !in usedIds }
                ?: fallbackPool.firstOrNull { it.video.id !in usedIds && it.video.authorName != lastAuthor }
                ?: fallbackPool.firstOrNull { it.video.id !in usedIds }

            if (candidate != null) {
                usedIds.add(candidate.video.id)
                selected.add(candidate)
            }
        }
        return selected
    }

    private fun inferCreatorMetadata(video: VideoModel): CreatorPulseMetadata {
        val city = when (abs(video.id.hashCode()) % 5) {
            0 -> "Dubai"
            1 -> "Nairobi"
            2 -> "Lagos"
            3 -> "London"
            else -> "Global"
        }
        val estimatedFollowers = if (video.isUserUploaded || video.viewsCount < 5_000) 50 else 18_400
        return CreatorPulseMetadata(
            followerCount = estimatedFollowers,
            publishedAgeHours = if (video.isUserUploaded) 2f else 18f,
            regionTag = city
        )
    }
}

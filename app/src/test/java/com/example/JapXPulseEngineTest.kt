package com.example

import com.example.core.data.InteractionManager
import com.example.core.data.InteractionType
import com.example.core.data.VideoEntity
import com.example.core.data.toVideoModel
import com.example.core.navigation.DeepLinkRouter
import com.example.core.navigation.DeepLinkTarget
import com.example.core.navigation.Destinations
import com.example.core.pulse.ContentSignals
import com.example.core.pulse.CreatorPulseMetadata
import com.example.core.pulse.FeedSourceBucket
import com.example.core.pulse.JapXPulseEngine
import com.example.core.pulse.JapXTopicsEngine
import com.example.core.pulse.ViralDistributionStage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JapXPulseEngineTest {

    @Before
    fun setUp() {
        InteractionManager.resetForTest()
    }

    @After
    fun tearDown() {
        InteractionManager.resetForTest()
    }

    @Test
    fun `calculateJapXPulseScore rewards completion and high-intent engagement over two-second views`() {
        val highRetention = ContentSignals(
            completionRate = 0.88f,
            averageWatchRatio = 0.92f,
            likeRate = 0.65f,
            shareRate = 0.70f,
            saveRate = 0.75f,
            commentRate = 0.45f,
            replayRate = 0.40f,
            topicMatch = 0.80f
        )
        val lowRetentionDropOff = ContentSignals(
            completionRate = 0.08f,
            averageWatchRatio = 0.12f,
            likeRate = 0.05f,
            shareRate = 0.02f,
            saveRate = 0.01f,
            commentRate = 0.01f,
            replayRate = 0.0f,
            topicMatch = 0.80f,
            suspiciousEngagementPenalty = 0.55f
        )

        val highScore = JapXPulseEngine.calculateJapXPulseScore(highRetention)
        val dropOffScore = JapXPulseEngine.calculateJapXPulseScore(lowRetentionDropOff)

        assertTrue(highScore > 0.65f)
        assertTrue(dropOffScore < 0.15f)
        assertTrue(highScore > dropOffScore * 4f)
    }

    @Test
    fun `views alone without completion do not outrank completed saved posts`() {
        val inflatedViewsPost = VideoEntity(
            id = "inflated_views",
            videoUri = "https://example.com/inflated.mp4",
            authorName = "@clickbait",
            description = "Shocking crypto trick",
            viewsCount = 50_000,
            likesCount = 12,
            commentsCount = 1,
            bookmarksCount = 0,
            sharesCount = 0
        ).toVideoModel()

        val qualityPost = VideoEntity(
            id = "quality_creator",
            videoUri = "https://example.com/quality.mp4",
            authorName = "@newbuilder",
            description = "Deep dive into AI agents and developer tooling",
            viewsCount = 850,
            likesCount = 180,
            commentsCount = 24,
            bookmarksCount = 95,
            sharesCount = 48,
            isUserUploaded = true
        ).toVideoModel()

        val ranked = JapXPulseEngine.buildHybridPulseFeed(
            videos = listOf(inflatedViewsPost, qualityPost),
            preferences = emptyMap(),
            metadataByVideoId = mapOf(
                inflatedViewsPost.id to CreatorPulseMetadata(
                    followerCount = 40_000,
                    publishedAgeHours = 6f,
                    averageCompletionRate = 0.09f,
                    averageWatchRatio = 0.10f
                ),
                qualityPost.id to CreatorPulseMetadata(
                    followerCount = 50,
                    publishedAgeHours = 3f,
                    averageCompletionRate = 0.84f,
                    averageWatchRatio = 0.90f
                )
            )
        )

        assertEquals(2, ranked.size)
        assertEquals("quality_creator", ranked.first().video.id)
        assertTrue(ranked.first().pulseScore > ranked.last().pulseScore)
    }

    @Test
    fun `hide and report interactions remove post from feed and penalize score`() {
        val postA = VideoEntity(
            id = "post_a",
            videoUri = "https://example.com/a.mp4",
            authorName = "@creator_a",
            description = "AI agents workflow"
        ).toVideoModel()
        val postB = VideoEntity(
            id = "post_b",
            videoUri = "https://example.com/b.mp4",
            authorName = "@creator_b",
            description = "Startup launch breakdown"
        ).toVideoModel()

        InteractionManager.logInteraction(
            videoId = "post_a",
            type = InteractionType.HIDE,
            authorName = "@creator_a",
            description = "AI agents workflow"
        )

        val prefs = InteractionManager.getUserPreferences()
        val ranked = JapXPulseEngine.buildHybridPulseFeed(
            videos = listOf(postA, postB),
            preferences = prefs,
            hiddenVideoIds = InteractionManager.hiddenVideoIds.value
        )

        assertEquals(1, ranked.size)
        assertEquals("post_b", ranked.first().video.id)
        assertFalse(ranked.any { it.video.id == "post_a" })

        val cleanScore = JapXPulseEngine.calculateJapXPulseScore(
            ContentSignals(0.7f, 0.75f, 0.4f, 0.3f, 0.35f, 0.2f, 0.2f, 0.6f)
        )
        val penalizedScore = JapXPulseEngine.calculateJapXPulseScore(
            ContentSignals(0.7f, 0.75f, 0.4f, 0.3f, 0.35f, 0.2f, 0.2f, 0.6f, hideOrReportPenalty = 0.6f)
        )
        assertTrue(penalizedScore < cleanScore)
    }

    @Test
    fun `JapXTopicsEngine classifies content without standardized hashtags`() {
        assertEquals(10, JapXTopicsEngine.canonicalTopics.size)

        val aiResult = JapXTopicsEngine.classifyContent(
            title = "Building autonomous workflows",
            description = "Exploring artificial intelligence, machine learning, and AI agents on mobile"
        )
        assertEquals("tech_ai", aiResult.primaryTopic.id)
        assertEquals("Technology & AI", aiResult.primaryTopic.name)
        assertTrue(aiResult.matchedKeywords.contains("ai agents"))

        val cryptoResult = JapXTopicsEngine.classifyContent(
            description = "Non-custodial JAP DeFi staking walkthrough with passkey wallet"
        )
        assertEquals("crypto_web3", cryptoResult.primaryTopic.id)
        assertEquals("Crypto & Web3", cryptoResult.primaryTopic.name)
    }

    @Test
    fun `buildHybridPulseFeed interleaves starter buckets, boosts new creators, and evaluates viral stages`() {
        val candidates = listOf(
            VideoEntity(
                id = "new_creator_1",
                videoUri = "https://example.com/1.mp4",
                authorName = "@rookie_kenya",
                description = "Nairobi street tech builders using AI agents",
                viewsCount = 420,
                likesCount = 110,
                bookmarksCount = 65,
                sharesCount = 32,
                commentsCount = 14
            ).toVideoModel(),
            VideoEntity(
                id = "followed_1",
                videoUri = "https://example.com/2.mp4",
                authorName = "@followed_pro",
                description = "Daily studio setup recap",
                viewsCount = 30_000,
                likesCount = 1_500,
                bookmarksCount = 240,
                sharesCount = 110,
                isFollowingAuthor = true
            ).toVideoModel(),
            VideoEntity(
                id = "trending_1",
                videoUri = "https://example.com/3.mp4",
                authorName = "@global_crypto",
                description = "JapCoin DeFi liquidity expansion in Dubai and London",
                viewsCount = 95_000,
                likesCount = 16_000,
                bookmarksCount = 6_400,
                sharesCount = 4_100,
                commentsCount = 1_900
            ).toVideoModel(),
            VideoEntity(
                id = "surprise_1",
                videoUri = "https://example.com/4.mp4",
                authorName = "@lagos_fashion",
                description = "Minimalist streetwear lookbook from Lagos",
                viewsCount = 26_000,
                likesCount = 2_400,
                bookmarksCount = 720,
                sharesCount = 260,
                commentsCount = 190
            ).toVideoModel()
        )

        val feed = JapXPulseEngine.buildHybridPulseFeed(
            videos = candidates,
            preferences = mapOf("topic:tech_ai" to 6.0f),
            followedAuthors = setOf("@followed_pro"),
            regionFilter = "Nairobi",
            metadataByVideoId = mapOf(
                "new_creator_1" to CreatorPulseMetadata(
                    followerCount = 50,
                    publishedAgeHours = 2f,
                    averageCompletionRate = 0.85f,
                    averageWatchRatio = 0.90f,
                    regionTag = "Nairobi"
                ),
                "followed_1" to CreatorPulseMetadata(followerCount = 50_000, regionTag = "London"),
                "trending_1" to CreatorPulseMetadata(
                    followerCount = 120_000,
                    publishedAgeHours = 4f,
                    averageCompletionRate = 0.88f,
                    averageWatchRatio = 0.91f,
                    regionTag = "Dubai"
                ),
                "surprise_1" to CreatorPulseMetadata(followerCount = 35_000, regionTag = "Lagos")
            )
        )

        assertEquals(4, feed.size)
        val newCreatorItem = feed.first { it.video.id == "new_creator_1" }
        assertEquals(FeedSourceBucket.NEW_CREATORS, newCreatorItem.bucket)

        val viralItem = feed.first { it.video.id == "trending_1" }
        assertEquals(ViralDistributionStage.STAGE_5_GLOBAL_DISCOVERY, viralItem.viralStage)

        val starterMix = JapXPulseEngine.adaptiveAllocation(interactionCount = 0, followedCount = 0)
        assertEquals(0.40f, starterMix.personalInterests, 0.001f)
        assertEquals(0.20f, starterMix.trendingTopics, 0.001f)
        assertEquals(0.15f, starterMix.newCreators, 0.001f)
        assertEquals(0.15f, starterMix.followedCreators, 0.001f)
        assertEquals(0.10f, starterMix.surpriseDiscovery, 0.001f)
    }

    @Test
    fun `DeepLinkRouter resolves pulse and radar links to PULSE destination`() {
        assertEquals(
            DeepLinkTarget.Route(Destinations.PULSE),
            DeepLinkRouter.parse("japx://pulse")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.PULSE),
            DeepLinkRouter.parse("https://japx.app/radar")
        )
    }
}

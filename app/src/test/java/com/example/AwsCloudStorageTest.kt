package com.example

import com.example.core.data.VideoEntity
import com.example.core.data.toVideoModel
import com.example.core.network.ApiResponse
import com.example.core.network.AuthInterceptor
import com.example.core.network.EngagementStatsDto
import com.example.core.network.FeedPageResponse
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.JapXPlaybackUrlResolver
import com.example.core.network.PresignedUploadResponse
import com.example.core.network.VideoCreateRequest
import com.example.core.network.VideoItemDto
import com.example.features.mediastudio.VibelyVideoPublisher
import com.example.services.video.CloudEngagementSync
import com.example.services.video.VideoModel
import com.example.services.video.VideoService.Companion.toVideoModelOrNull
import com.squareup.moshi.Types
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AwsCloudStorageTest {

    @Test
    fun `default API_BASE_URL is configured and BuildConfig hides internal AWS infra details`() {
        assertEquals(
            "https://ohq7kl23r2.execute-api.us-east-1.amazonaws.com/prod/Japx/",
            JapXCloudSessionStore.defaultBaseUrl()
        )
        val exposedAwsFields = BuildConfig::class.java.fields
            .map { it.name }
            .filter { it.startsWith("AWS_", ignoreCase = true) }
        assertTrue(
            "Expected no AWS_* infra fields in client BuildConfig, found $exposedAwsFields",
            exposedAwsFields.isEmpty()
        )
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("https://ohq7kl23r2.execute-api.us-east-1.amazonaws.com/prod/Japx"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("https://api.japx.app"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("https://staging.api.japx.app/"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("http://10.0.2.2:8080"))
        assertFalse(JapXCloudSessionStore.isValidApiBaseUrl("http://api.japx.app"))
        assertFalse(JapXCloudSessionStore.isValidApiBaseUrl("ftp://api.japx.app"))
        assertEquals("https://api.japx.app/", JapXCloudSessionStore.normalizeBaseUrl("api.japx.app"))
        assertEquals("", JapXCloudSessionStore.normalizeBaseUrl("   "))
    }

    @Test
    fun `calculateMultipartRanges enforces minimum 5 MiB S3 part size and covers exact file length`() {
        val total = 25L * 1024L * 1024L
        val ranges = VibelyVideoPublisher.calculateMultipartRanges(total, 10L * 1024L * 1024L)
        assertEquals(3, ranges.size)
        assertEquals(0L to 10L * 1024L * 1024L, ranges[0])
        assertEquals(10L * 1024L * 1024L to 10L * 1024L * 1024L, ranges[1])
        assertEquals(20L * 1024L * 1024L to 5L * 1024L * 1024L, ranges[2])
        assertEquals(total, ranges.sumOf { it.second })

        // Below 5 MiB requested part size gets clamped up to 5 MiB minimum S3 limit
        val clamped = VibelyVideoPublisher.calculateMultipartRanges(12L * 1024L * 1024L, 1024L)
        assertEquals(3, clamped.size)
        assertEquals(5L * 1024L * 1024L, clamped[0].second)
    }

    @Test
    fun `validateMultipartInputs accepts large files up to 50 GiB and rejects missing auth or invalid URL`() {
        val tenGiB = 10L * 1024L * 1024L * 1024L
        assertNull(
            VibelyVideoPublisher.validateMultipartInputs(
                apiBaseUrl = "https://api.japx.app/",
                token = "jwt_abc",
                title = "Large 4K Studio Clip",
                fileSizeBytes = tenGiB
            )
        )
        assertNotNull(
            VibelyVideoPublisher.validateMultipartInputs(
                apiBaseUrl = "http://insecure.japx.app",
                token = "jwt_abc",
                title = "Title",
                fileSizeBytes = tenGiB
            )
        )
        assertNotNull(
            VibelyVideoPublisher.validateMultipartInputs(
                apiBaseUrl = "https://api.japx.app/",
                token = "",
                title = "Title",
                fileSizeBytes = tenGiB
            )
        )
        assertNotNull(
            VibelyVideoPublisher.validateMultipartInputs(
                apiBaseUrl = "https://api.japx.app/",
                token = "jwt_abc",
                title = "Title",
                fileSizeBytes = VibelyVideoPublisher.MAX_MULTIPART_BYTES + 1L
            )
        )
    }

    @Test
    fun `Moshi serializes VideoCreateRequest and parses wrapped FeedPageResponse`() {
        val createReq = VideoCreateRequest(
            title = "JapX AWS Launch",
            description = "Real S3 storage live #JapX",
            videoUrl = "https://cdn.japx.app/media/clip.mp4",
            durationSeconds = 42,
            thumbnailUrl = "https://cdn.japx.app/media/thumb.jpg",
            studioDraft = false,
            privacy = "everyone",
            mediaKind = "VIDEO"
        )
        val reqJson = JapXCloudApiClient.moshi.adapter(VideoCreateRequest::class.java).toJson(createReq)
        assertTrue(reqJson.contains("\"mediaKind\":\"VIDEO\""))
        assertTrue(reqJson.contains("\"durationSeconds\":42"))

        val feedJson = """
            {
              "success": true,
              "data": {
                "items": [
                  {
                    "publicId": "vid_901",
                    "title": "Hello US East",
                    "description": "Streaming from us-east-1",
                    "playbackUrl": "https://cdn.japx.app/media/vid_901.mp4",
                    "thumbnailUrl": "https://cdn.japx.app/media/vid_901.jpg",
                    "authorHandle": "@dubai_creator",
                    "processingStatus": "READY",
                    "likesCount": 1200,
                    "commentsCount": 45
                  }
                ],
                "nextCursor": "cur_2",
                "hasMore": true
              }
            }
        """.trimIndent()
        val type = Types.newParameterizedType(ApiResponse::class.java, FeedPageResponse::class.java)
        val adapter = JapXCloudApiClient.moshi.adapter<ApiResponse<FeedPageResponse>>(type)
        val parsed = adapter.fromJson(feedJson)!!
        assertTrue(parsed.success)
        val page = parsed.data!!
        assertEquals("cur_2", page.resolvedNextCursor())
        val videoModel = page.resolvedItems().first().toVideoModelOrNull()!!
        assertEquals("vid_901", videoModel.publicId)
        assertEquals("@dubai_creator", videoModel.authorName)
        assertEquals("1.2k", videoModel.likes)
        assertFalse(videoModel.isLocalDraft)
    }

    @Test
    fun `VideoEntity offline draft vs published mapping preserves syncStatus`() {
        val draft = VideoEntity(
            id = "user_local_1",
            videoUri = "file:///local/draft.mp4",
            authorName = "Offline Creator",
            description = "Pending cloud sync",
            isUserUploaded = true,
            publicId = null,
            syncStatus = "LOCAL_DRAFT"
        ).toVideoModel()
        assertTrue(draft.isLocalDraft)
        assertNull(draft.publicId)

        val published = VideoEntity(
            id = "user_cloud_1",
            videoUri = "file:///local/pub.mp4",
            authorName = "@creator",
            description = "Synced",
            isUserUploaded = true,
            publicId = "pub_777",
            syncStatus = "READY",
            cloudVideoUrl = "https://api.japx.app/media/pub_777.mp4"
        ).toVideoModel()
        assertFalse(published.isLocalDraft)
        assertEquals("pub_777", published.publicId)
    }

    @Test
    fun `Moshi parses viewsCount and savesCount and CloudEngagementSync converges across devices`() {
        CloudEngagementSync.resetForTest()
        val feedJson = """
            {
              "success": true,
              "data": {
                "items": [
                  {
                    "publicId": "vid_live_sync",
                    "title": "Real-time AWS stats",
                    "description": "Synced across devices #JapX",
                    "playbackUrl": "https://cdn.japx.app/media/vid_live_sync.mp4",
                    "authorHandle": "@dubai_creator",
                    "viewsCount": 420,
                    "likesCount": 88,
                    "savesCount": 19,
                    "sharesCount": 7
                  }
                ],
                "hasMore": false
              }
            }
        """.trimIndent()
        val type = Types.newParameterizedType(ApiResponse::class.java, FeedPageResponse::class.java)
        val parsed = JapXCloudApiClient.moshi.adapter<ApiResponse<FeedPageResponse>>(type).fromJson(feedJson)!!
        val video = parsed.data!!.resolvedItems().first().toVideoModelOrNull()!!
        assertEquals(420, video.viewsCount)
        assertEquals(88, video.likesCount)
        assertEquals(19, video.savesCount)
        assertEquals(7, video.sharesCount)

        CloudEngagementSync.seedFromCloudFeed(listOf(video))
        val initial = CloudEngagementSync.resolveFor(video)
        assertTrue(initial.isCloudSynced)
        assertEquals(420, initial.viewsCount)
        assertEquals(88, initial.likesCount)
        assertEquals(19, initial.savesCount)

        // Simulate second device recording views, likes, saves, and shares on AWS backend
        val updatedStats = EngagementStatsDto(
            publicId = "vid_live_sync",
            viewsCount = 425,
            likesCount = 91,
            savesCount = 21,
            sharesCount = 9,
            isLiked = true,
            isBookmarked = true
        )
        val converged = CloudEngagementSync.applyServerStatsForTest(video, updatedStats)
        assertEquals(425, converged.viewsCount)
        assertEquals(91, converged.likesCount)
        assertEquals(21, converged.savesCount)
        assertEquals(9, converged.sharesCount)
        assertTrue(converged.isLiked)
        assertTrue(converged.isSaved)

        val stored = CloudEngagementSync.engagementMap.value[CloudEngagementSync.engagementKey(video)]
        assertEquals(425, stored?.viewsCount)
        assertEquals(21, stored?.savesCount)
        CloudEngagementSync.resetForTest()
    }

    @Test
    fun `JapXPlaybackUrlResolver resolves relative paths and protects presigned S3 URLs from Authorization 403`() {
        val base = "https://api.japx.app/prod/Japx/"
        assertEquals(
            "https://api.japx.app/media/vid_123.mp4",
            JapXPlaybackUrlResolver.resolve("/media/vid_123.mp4", apiBaseUrl = base)
        )
        assertEquals(
            "https://api.japx.app/prod/Japx/media/vid_123.mp4",
            JapXPlaybackUrlResolver.resolve("media/vid_123.mp4", apiBaseUrl = base)
        )
        assertEquals(
            "https://cdn.example.com/clip.mp4",
            JapXPlaybackUrlResolver.resolve("https://cdn.example.com/clip.mp4", apiBaseUrl = base)
        )

        val apiHeaders = JapXPlaybackUrlResolver.headersForPlaybackUrl(
            url = "https://api.japx.app/prod/Japx/api/videos/v1/stream",
            apiBaseUrl = base,
            token = "jwt_secret_123"
        )
        assertEquals("Bearer jwt_secret_123", apiHeaders["Authorization"])

        val s3PresignedHeaders = JapXPlaybackUrlResolver.headersForPlaybackUrl(
            url = "https://api.japx.app/bucket/clip.mp4?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=abc",
            apiBaseUrl = base,
            token = "jwt_secret_123"
        )
        assertTrue(s3PresignedHeaders.isEmpty())

        val externalCdnHeaders = JapXPlaybackUrlResolver.headersForPlaybackUrl(
            url = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4",
            apiBaseUrl = base,
            token = "jwt_secret_123"
        )
        assertTrue(externalCdnHeaders.isEmpty())
    }
}

package com.example

import com.example.core.data.VideoEntity
import com.example.core.data.toVideoModel
import com.example.core.network.ApiResponse
import com.example.core.network.AuthInterceptor
import com.example.core.network.FeedPageResponse
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.PresignedUploadResponse
import com.example.core.network.VideoCreateRequest
import com.example.core.network.VideoItemDto
import com.example.features.mediastudio.VibelyVideoPublisher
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
    fun `default API_BASE_URL targets us-east-1 API Gateway and validates AWS endpoints and future custom domain`() {
        assertEquals("https://r6j71u7crc.execute-api.us-east-1.amazonaws.com/", JapXCloudSessionStore.defaultBaseUrl())
        assertEquals("arn:aws:apigateway:us-east-1::/apis/r6j71u7crc", JapXCloudSessionStore.apiGatewayArn())
        assertEquals("us-east-1", JapXCloudSessionStore.awsRegion())
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("https://r6j71u7crc.execute-api.us-east-1.amazonaws.com"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("http://japx-api-alb-123.us-east-1.elb.amazonaws.com"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("https://api.japx.app"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("https://staging.api.japx.app/"))
        assertTrue(JapXCloudSessionStore.isValidApiBaseUrl("http://10.0.2.2:8080"))
        assertFalse(JapXCloudSessionStore.isValidApiBaseUrl("http://api.japx.app"))
        assertFalse(JapXCloudSessionStore.isValidApiBaseUrl("ftp://api.japx.app"))
        assertEquals(
            "http://japx-api-alb-123.us-east-1.elb.amazonaws.com/",
            JapXCloudSessionStore.normalizeBaseUrl("japx-api-alb-123.us-east-1.elb.amazonaws.com")
        )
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
}

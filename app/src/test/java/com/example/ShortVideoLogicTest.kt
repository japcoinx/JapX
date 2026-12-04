package com.example

import com.example.core.data.InteractionManager
import com.example.core.data.InteractionType
import com.example.core.data.RecommendationEngine
import com.example.core.data.VideoEntity
import com.example.core.data.VideoMetadata
import com.example.core.data.VideoStorageHelper
import com.example.core.data.formatCompactCount
import com.example.core.data.toVideoModel
import com.example.core.navigation.Destinations
import com.example.features.mediastudio.VibelyVideoPublisher
import com.example.services.video.VideoService
import com.japx.media.camera.JapXCameraUiState
import com.japx.media.camera.StudioFilterPreset
import com.japx.media.camera.StudioResolutionPreset
import com.japx.media.publishing.MediaPublishManager
import com.japx.media.upload.UploadStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortVideoLogicTest {

    @Test
    fun `formatCompactCount formats counts cleanly`() {
        assertEquals("0", formatCompactCount(0))
        assertEquals("999", formatCompactCount(999))
        assertEquals("1.2k", formatCompactCount(1200))
        assertEquals("1.5M", formatCompactCount(1_500_000))
    }

    @Test
    fun `VideoEntity maps to VideoModel with Vibely metadata, bookmarks, shares, and aspect fit`() {
        val entity = VideoEntity(
            id = "user_1",
            videoUri = "file:///videos/test.mp4",
            thumbnailPath = "file:///thumbnails/test.jpg",
            authorName = "@japcoinx",
            description = "Testing short upload #JapX",
            topic = "Crypto",
            audioTrack = "Original Sound - @japcoinx",
            likesCount = 1500,
            isLiked = true,
            commentsCount = 12,
            bookmarksCount = 42,
            isBookmarked = true,
            sharesCount = 9,
            isFollowingAuthor = true,
            authorAvatarUrl = "https://example.com/avatar.jpg",
            sourceWidthPx = 1920,
            sourceHeightPx = 1080,
            trimStartMs = 1000L,
            trimEndMs = 8000L,
            volume = 0.75f,
            textOverlay = "Live Now",
            isUserUploaded = true
        )

        val model = entity.toVideoModel()
        assertEquals("user_1", model.id)
        assertEquals("file:///videos/test.mp4", model.url)
        assertEquals("file:///thumbnails/test.jpg", model.thumbnailUrl)
        assertEquals("1.5k", model.likes)
        assertEquals("12", model.comments)
        assertEquals(42, model.bookmarksCount)
        assertTrue(model.isBookmarked)
        assertEquals(9, model.sharesCount)
        assertTrue(model.isFollowingAuthor)
        assertEquals("https://example.com/avatar.jpg", model.authorAvatarUrl)
        assertTrue(model.prefersContainFit)
        assertEquals(1000L, model.trimStartMs)
        assertEquals(8000L, model.trimEndMs)
        assertEquals(0.75f, model.volume, 0.001f)
        assertEquals("Live Now", model.textOverlay)
        assertTrue(model.isUserUploaded)
        assertTrue(model.isLiked)
    }

    @Test
    fun `Portrait VideoModel prefers cover fill over contain fit`() {
        val portrait = VideoEntity(
            id = "portrait_1",
            videoUri = VideoService.buildVibelyDemoUri(),
            authorName = "creator",
            description = "Vertical",
            sourceWidthPx = 1080,
            sourceHeightPx = 1920
        ).toVideoModel()
        assertFalse(portrait.prefersContainFit)
        assertEquals("android.resource://com.aistudio.japx.rxtz/raw/vibely_feed_demo", portrait.url)
    }

    @Test
    fun `RecommendationEngine prioritizes preferred creators and topics`() {
        InteractionManager.logInteraction(
            videoId = "v_test",
            type = InteractionType.LIKE,
            authorName = "@japcoinx",
            description = "Crypto short video"
        )
        val prefs = InteractionManager.getUserPreferences()
        val v1 = VideoEntity(
            id = "1",
            videoUri = "https://example.com/1.mp4",
            authorName = "@other",
            description = "Cooking recipe"
        ).toVideoModel()
        val v2 = VideoEntity(
            id = "2",
            videoUri = "https://example.com/2.mp4",
            authorName = "@japcoinx",
            description = "Crypto short update"
        ).toVideoModel()

        val ranked = RecommendationEngine.rankVideos(listOf(v1, v2), prefs)
        assertEquals("2", ranked.first().id)
    }

    @Test
    fun `VideoMetadata qualityLabel detects 4K, 1080p, 720p and formatFileSize formats MB and KB`() {
        assertEquals("4K", VideoMetadata(width = 2160, height = 3840).qualityLabel)
        assertEquals("1080p", VideoMetadata(width = 1080, height = 1920).qualityLabel)
        assertEquals("720p", VideoMetadata(width = 1280, height = 720).qualityLabel)
        assertEquals("", VideoMetadata(width = 0, height = 0).qualityLabel)

        assertEquals("", VideoStorageHelper.formatFileSize(0L))
        assertEquals("512 KB", VideoStorageHelper.formatFileSize(512 * 1024L))
        assertEquals("2.5 MB", VideoStorageHelper.formatFileSize((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `validateVideoSelection enforces Vibely upload constraints`() {
        val validMeta = VideoMetadata(durationMs = 15_000L, width = 1080, height = 1920, fileSizeBytes = 1_200_000L, isReadable = true)
        assertNull(VideoStorageHelper.validateVideoSelection(validMeta, "video/mp4", "clip.mp4"))

        val emptyMeta = VideoMetadata(durationMs = 0L, fileSizeBytes = 0L, isReadable = true)
        assertNotNull(VideoStorageHelper.validateVideoSelection(emptyMeta, "video/mp4", "empty.mp4"))

        val tooLongMeta = VideoMetadata(durationMs = 61L * 60L * 1000L, fileSizeBytes = 5_000_000L, isReadable = true)
        assertNotNull(VideoStorageHelper.validateVideoSelection(tooLongMeta, "video/mp4", "long.mp4"))

        assertNotNull(VideoStorageHelper.validateVideoSelection(validMeta, "image/png", "photo.png"))
    }

    @Test
    fun `JapX Studio presets, upload stage states, and publish validation work accurately`() {
        assertEquals(1080, StudioResolutionPreset.FHD_1080.shortSide)
        assertEquals(720, StudioResolutionPreset.HD_720.shortSide)
        assertEquals(6, StudioFilterPreset.entries.size)
        assertEquals(1, StudioFilterPreset.GRAYSCALE.filterMode)
        assertEquals(2, StudioFilterPreset.SEPIA.filterMode)
        assertEquals(3, StudioFilterPreset.HIGH_CONTRAST.filterMode)
        assertEquals(1.0f, JapXCameraUiState().filterIntensity, 0.001f)

        assertTrue(UploadStage.TRIMMING.isActive)
        assertTrue(UploadStage.UPLOADING.isActive)
        assertFalse(UploadStage.TRIMMING.isTerminal)
        assertTrue(UploadStage.PUBLISHED.isTerminal)
        assertTrue(UploadStage.FAILED.isTerminal)
        assertTrue(UploadStage.CANCELLED.isTerminal)

        assertNotNull(MediaPublishManager.validateBeforePublish(null, copyrightAccepted = true))
    }

    @Test
    fun `VibelyVideoPublisher validates credentials, title, 5 GiB limit, and Media Studio route`() {
        assertEquals("media_studio", Destinations.MEDIA_STUDIO)
        assertNotNull(VibelyVideoPublisher.validatePublishInputs("", "tok", "Title", 1024L))
        assertNotNull(VibelyVideoPublisher.validatePublishInputs("https://api.example.com", "", "Title", 1024L))
        assertNotNull(VibelyVideoPublisher.validatePublishInputs("https://api.example.com", "tok", "   ", 1024L))
        assertNotNull(VibelyVideoPublisher.validatePublishInputs("https://api.example.com", "tok", "Title", 0L))
        assertNotNull(
            VibelyVideoPublisher.validatePublishInputs(
                "https://api.example.com",
                "tok",
                "Title",
                VibelyVideoPublisher.MAX_SINGLE_PUT_BYTES
            )
        )
        assertNull(VibelyVideoPublisher.validatePublishInputs("https://api.example.com", "tok", "Title", 4096L))
    }
}

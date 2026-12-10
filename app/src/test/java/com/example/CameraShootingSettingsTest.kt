package com.example

import android.view.Surface
import com.japx.media.camera.CameraShootingSettings
import com.japx.media.camera.StudioResolutionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraShootingSettingsTest {

    @Test
    fun uprightAndTargetEncoderDimensionsMatchPortraitAndLandscapeShooting() {
        // Standard back camera (1920x1080 buffer, 90deg sensor rotation -> upright portrait 1080x1920)
        assertEquals(
            1080 to 1920,
            CameraShootingSettings.computeUprightStreamDimensions(1920, 1080, 90)
        )
        assertEquals(
            1080 to 1920,
            CameraShootingSettings.computeTargetEncoderDimensions(
                streamWidth = 1920,
                streamHeight = 1080,
                rotationDegrees = 90,
                preset = StudioResolutionPreset.FHD_1080
            )
        )
        // Front camera (1280x720 buffer, 270deg rotation -> upright portrait 720x1280)
        assertEquals(
            720 to 1280,
            CameraShootingSettings.computeTargetEncoderDimensions(
                streamWidth = 1280,
                streamHeight = 720,
                rotationDegrees = 270,
                preset = StudioResolutionPreset.HD_720
            )
        )
        // Landscape shooting (rotation 0deg or 180deg) -> landscape output
        assertEquals(
            1920 to 1080,
            CameraShootingSettings.computeTargetEncoderDimensions(
                streamWidth = 1920,
                streamHeight = 1080,
                rotationDegrees = 0,
                preset = StudioResolutionPreset.FHD_1080
            )
        )
        // Portrait buffer rotated 90deg becomes landscape
        assertEquals(
            1280 to 720,
            CameraShootingSettings.computeTargetEncoderDimensions(
                streamWidth = 720,
                streamHeight = 1280,
                rotationDegrees = 90,
                preset = StudioResolutionPreset.HD_720
            )
        )
    }

    @Test
    fun hasBakedQuarterTurnRotationDetectsRotatedVsUnrotatedSurfaceTextureMatrices() {
        val standardYFlipMatrix = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, -1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 1f, 0f, 1f
        )
        val rotated180Matrix = floatArrayOf(
            -1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            1f, 0f, 0f, 1f
        )
        val baked90Matrix = floatArrayOf(
            0f, 1f, 0f, 0f,
            1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        val baked270Matrix = floatArrayOf(
            0f, -1f, 0f, 0f,
            -1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            1f, 1f, 0f, 1f
        )

        assertFalse(CameraShootingSettings.hasBakedQuarterTurnRotation(standardYFlipMatrix))
        assertFalse(CameraShootingSettings.hasBakedQuarterTurnRotation(rotated180Matrix))
        assertTrue(CameraShootingSettings.hasBakedQuarterTurnRotation(baked90Matrix))
        assertTrue(CameraShootingSettings.hasBakedQuarterTurnRotation(baked270Matrix))
    }

    @Test
    fun computeTextureRotationDegreesPreventsDoubleRotationInPortraitAndLandscape() {
        val unrotatedYFlip = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, -1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 1f, 0f, 1f
        )
        val preRotatedSamsungFront = floatArrayOf(
            0f, -1f, 0f, 0f,
            -1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            1f, 1f, 0f, 1f
        )

        // When stMatrix is unrotated, portrait front (270) and back (90) must apply full rotation
        assertEquals(
            270,
            CameraShootingSettings.computeTextureRotationDegrees(
                sensorRotationDegrees = 270,
                displayRotationDegrees = 0,
                stMatrix = unrotatedYFlip
            )
        )
        assertEquals(
            90,
            CameraShootingSettings.computeTextureRotationDegrees(
                sensorRotationDegrees = 90,
                displayRotationDegrees = 0,
                stMatrix = unrotatedYFlip
            )
        )

        // When stMatrix already baked the quarter-turn rotation, portrait must NOT double-rotate
        assertEquals(
            0,
            CameraShootingSettings.computeTextureRotationDegrees(
                sensorRotationDegrees = 270,
                displayRotationDegrees = 0,
                stMatrix = preRotatedSamsungFront
            )
        )
        assertEquals(
            0,
            CameraShootingSettings.computeTextureRotationDegrees(
                sensorRotationDegrees = 90,
                displayRotationDegrees = 0,
                stMatrix = preRotatedSamsungFront
            )
        )

        // Landscape rotation compensates display rotation relative to pre-rotated portrait stMatrix
        assertEquals(
            270,
            CameraShootingSettings.computeTextureRotationDegrees(
                sensorRotationDegrees = 0,
                displayRotationDegrees = 90,
                stMatrix = preRotatedSamsungFront
            )
        )
        assertEquals(
            90,
            CameraShootingSettings.computeTextureRotationDegrees(
                sensorRotationDegrees = 180,
                displayRotationDegrees = 270,
                stMatrix = preRotatedSamsungFront
            )
        )
    }

    @Test
    fun surfaceRotationToDegreesMapsAllAndroidSurfaceRotations() {
        assertEquals(0, CameraShootingSettings.surfaceRotationToDegrees(Surface.ROTATION_0))
        assertEquals(90, CameraShootingSettings.surfaceRotationToDegrees(Surface.ROTATION_90))
        assertEquals(180, CameraShootingSettings.surfaceRotationToDegrees(Surface.ROTATION_180))
        assertEquals(270, CameraShootingSettings.surfaceRotationToDegrees(Surface.ROTATION_270))
    }

    @Test
    fun encoderSizeFallbackPreservesAspectRatioInsteadOfSquishing() {
        // Hardware encoder supports up to 1920x1088 in landscape, rejecting 1080x1920 portrait
        val resolved = CameraShootingSettings.clampEncoderSizePreservingAspect(
            desiredWidth = 1080,
            desiredHeight = 1920,
            minWidth = 16,
            maxWidth = 1920,
            minHeight = 16,
            maxHeight = 1088,
            widthAlignment = 2,
            heightAlignment = 2,
            isSupported = { w, h -> w <= 1920 && h <= 1088 }
        )
        assertEquals(540 to 960, resolved)
        val aspect = resolved.second.toFloat() / resolved.first.toFloat()
        assertTrue("Expected 9:16 portrait aspect, got $aspect", aspect in 1.75f..1.80f)
    }

    @Test
    fun selectBestVideoFpsRangePrefers30fpsOver60Or120fps() {
        val chosen = CameraShootingSettings.selectBestVideoFpsRangePairs(
            listOf(
                15 to 30,
                24 to 30,
                30 to 30,
                30 to 60,
                60 to 60,
                30 to 120
            )
        )
        assertEquals(30 to 30, chosen)

        val variableOnly = CameraShootingSettings.selectBestVideoFpsRangePairs(
            listOf(15 to 30, 30 to 60)
        )
        assertEquals(15 to 30, variableOnly)

        assertNull(CameraShootingSettings.selectBestVideoFpsRangePairs(listOf(7 to 15)))
    }

    @Test
    fun viewportScalePreservesFullCropAndMirrorCorrectly() {
        // Portrait 9:16 frame inside tall 9:20 viewport with Full Crop (fitCenter=false)
        val (sx, sy) = CameraShootingSettings.computeViewportScale(
            streamWidth = 1920,
            streamHeight = 1080,
            rotationDegrees = 90,
            targetWidth = 1080,
            targetHeight = 2400,
            fitCenter = false,
            mirrorHorizontal = false
        )
        assertEquals(1.25f, sx, 0.01f)
        assertEquals(1.0f, sy, 0.01f)

        // Mirrored selfie preview flips X scale only
        val (msx, msy) = CameraShootingSettings.computeViewportScale(
            streamWidth = 1920,
            streamHeight = 1080,
            rotationDegrees = 270,
            targetWidth = 1080,
            targetHeight = 2400,
            fitCenter = false,
            mirrorHorizontal = true
        )
        assertEquals(-1.25f, msx, 0.01f)
        assertEquals(1.0f, msy, 0.01f)
    }
}

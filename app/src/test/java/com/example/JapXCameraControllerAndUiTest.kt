package com.example

import android.Manifest
import android.app.Application
import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.features.livestream.ui.LivestreamScreen
import com.japx.media.camera.CameraPreview
import com.japx.media.camera.CameraRecordingManager
import com.japx.media.camera.JapXCameraController
import com.japx.media.camera.StudioFilterPreset
import com.japx.media.camera.StudioResolutionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JapXCameraControllerAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun controllerLensSwitchAndPresetSettingsUpdateCleanly() {
        val controller = JapXCameraController()
        val initial = controller.uiState.value
        assertFalse(initial.useFrontCamera)
        assertTrue(initial.canSwitchCamera)
        assertEquals(StudioResolutionPreset.FHD_1080, initial.preset)
        assertEquals(StudioFilterPreset.NATURAL, initial.activeFilter)
        assertTrue(initial.isMicEnabled)

        controller.switchLens()
        assertTrue(controller.uiState.value.useFrontCamera)
        assertFalse(controller.uiState.value.isTorchEnabled)

        controller.switchLens()
        assertFalse(controller.uiState.value.useFrontCamera)

        controller.selectPreset(StudioResolutionPreset.HD_720)
        assertEquals(StudioResolutionPreset.HD_720, controller.uiState.value.preset)

        controller.selectFilter(StudioFilterPreset.GOLD)
        controller.setFilterIntensity(0.75f)
        assertEquals(StudioFilterPreset.GOLD, controller.uiState.value.activeFilter)
        assertEquals(0.75f, controller.uiState.value.filterIntensity, 0.001f)

        controller.toggleMic()
        assertFalse(controller.uiState.value.isMicEnabled)
    }

    @Test
    fun recordingManagerHandlesTransformAndGuardedSurfaceReleaseSafely() {
        val manager = CameraRecordingManager()
        manager.updateTransformInfo(rotationDegrees = -90, frontMirror = true, displayDegrees = 90)
        val dummyTex = SurfaceTexture(0)
        val dummySurface = Surface(dummyTex)
        manager.releaseCameraStream(dummySurface)
        dummySurface.release()
        dummyTex.release()
    }

    @Test
    fun cameraPreviewRendersMinimalCoreControlsWithoutClutterTools() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
        val controller = JapXCameraController()

        composeRule.setContent {
            CameraPreview(
                onVideoRecorded = {},
                onClose = {},
                cameraController = controller
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("recorder_close_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_flash_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_shutter_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_switch_button").assertIsDisplayed()

        // Verify unstable / cluttered camera tools were minimized out
        composeRule.onNodeWithTag("camera_sharpness_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_framing_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_mirror_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_exposure_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("gemini_camera_status_pill").assertDoesNotExist()

        composeRule.onNodeWithTag("camera_switch_button").performClick()
        composeRule.waitForIdle()
        assertTrue(controller.uiState.value.useFrontCamera)
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun livestreamScreenRendersPortraitSetupAndFlipCameraButton() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )

        composeRule.setContent {
            LivestreamScreen(
                onBack = {},
                followerCount = 1500
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("livestream_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("livestream_title_input").assertIsDisplayed()
        composeRule.onNodeWithTag("livestream_start_button").assertIsDisplayed()
        composeRule.onNodeWithTag("livestream_flip_camera_button").assertIsDisplayed()
        composeRule.onNodeWithTag("livestream_flip_camera_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("livestream_flip_camera_button").assertIsDisplayed()
    }
}

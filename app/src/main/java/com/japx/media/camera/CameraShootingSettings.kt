package com.japx.media.camera

import android.util.Range
import android.util.Size
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure, device-independent camera shooting math & parameter selection helpers
 * shared across JapX Studio camera, Livestream camera, and GPU encoder pipeline.
 */
object CameraShootingSettings {

    fun isWidescreenAspect(width: Int, height: Int): Boolean {
        val longSide = max(width, height).toFloat()
        val shortSide = min(width, height).coerceAtLeast(1).toFloat()
        return (longSide / shortSide) >= 1.55f
    }

    fun isWidescreenSize(size: Size): Boolean = isWidescreenAspect(size.width, size.height)

    /**
     * Returns upright pixel dimensions of the camera buffer after applying [rotationDegrees].
     */
    fun computeUprightStreamDimensions(
        streamWidth: Int,
        streamHeight: Int,
        rotationDegrees: Int
    ): Pair<Int, Int> {
        val normalized = ((rotationDegrees % 360) + 360) % 360
        return if (normalized % 180 != 0) {
            streamHeight.coerceAtLeast(2) to streamWidth.coerceAtLeast(2)
        } else {
            streamWidth.coerceAtLeast(2) to streamHeight.coerceAtLeast(2)
        }
    }

    /**
     * Computes target H.264 encoder dimensions matching upright stream orientation.
     */
    fun computeTargetEncoderDimensions(
        streamWidth: Int,
        streamHeight: Int,
        rotationDegrees: Int,
        preset: StudioResolutionPreset
    ): Pair<Int, Int> {
        val (uprightW, uprightH) = computeUprightStreamDimensions(streamWidth, streamHeight, rotationDegrees)
        val isLandscapeOutput = uprightW > uprightH
        val targetW = if (isLandscapeOutput) preset.longSide else preset.shortSide
        val targetH = if (isLandscapeOutput) preset.shortSide else preset.longSide
        return targetW to targetH
    }

    fun surfaceRotationToDegrees(surfaceRotation: Int): Int = when (surfaceRotation) {
        android.view.Surface.ROTATION_90 -> 90
        android.view.Surface.ROTATION_180 -> 180
        android.view.Surface.ROTATION_270 -> 270
        else -> 0
    }

    /**
     * Detects whether SurfaceTexture.getTransformMatrix(stMatrix) already includes a 90° or 270°
     * rotation (swapping X and Y texture axes). Many Camera2/Samsung HALs write NATIVE_WINDOW_TRANSFORM
     * directly into SurfaceTexture buffers, whereas emulators and some devices only apply a Y-flip.
     */
    fun hasBakedQuarterTurnRotation(stMatrix: FloatArray): Boolean {
        if (stMatrix.size < 6) return false
        return abs(stMatrix[0]) < 0.1f &&
            abs(stMatrix[1]) > 0.5f &&
            abs(stMatrix[4]) > 0.5f &&
            abs(stMatrix[5]) < 0.1f
    }

    /**
     * Computes the remaining clockwise GL texture rotation needed to make the camera frame upright.
     * - If stMatrix has NOT baked a 90°/270° transform, applies CameraX's full [sensorRotationDegrees].
     * - If stMatrix ALREADY baked the natural portrait sensor quarter-turn, avoids double rotation in
     *   portrait (returns 0°) and only compensates for non-zero [displayRotationDegrees].
     */
    fun computeTextureRotationDegrees(
        sensorRotationDegrees: Int,
        displayRotationDegrees: Int,
        stMatrix: FloatArray
    ): Int {
        val normalizedSensor = ((sensorRotationDegrees % 360) + 360) % 360
        val normalizedDisplay = ((displayRotationDegrees % 360) + 360) % 360
        return if (hasBakedQuarterTurnRotation(stMatrix)) {
            (360 - normalizedDisplay) % 360
        } else {
            normalizedSensor
        }
    }

    /**
     * Computes OpenGL scale (sx, sy) applied after rotation for preview/encoder viewports.
     */
    fun computeViewportScale(
        streamWidth: Int,
        streamHeight: Int,
        rotationDegrees: Int,
        targetWidth: Int,
        targetHeight: Int,
        fitCenter: Boolean,
        mirrorHorizontal: Boolean
    ): Pair<Float, Float> {
        val (uprightW, uprightH) = computeUprightStreamDimensions(streamWidth, streamHeight, rotationDegrees)
        val frameAspect = uprightW.toFloat() / uprightH.coerceAtLeast(1).toFloat()
        val targetAspect = targetWidth.toFloat() / targetHeight.coerceAtLeast(1).toFloat()

        var sx = 1f
        var sy = 1f
        if (fitCenter) {
            if (frameAspect > targetAspect) {
                sy = targetAspect / frameAspect
            } else {
                sx = frameAspect / targetAspect
            }
        } else {
            if (frameAspect > targetAspect) {
                sx = frameAspect / targetAspect
            } else {
                sy = targetAspect / frameAspect
            }
        }
        if (mirrorHorizontal) {
            sx = -sx
        }
        return sx to sy
    }

    /**
     * Finds a hardware-supported encoder resolution without breaking aspect ratio
     * (never squishing 1080x1920 into 1080x1088 when portrait height exceeds encoder limit).
     */
    fun clampEncoderSizePreservingAspect(
        desiredWidth: Int,
        desiredHeight: Int,
        minWidth: Int,
        maxWidth: Int,
        minHeight: Int,
        maxHeight: Int,
        widthAlignment: Int,
        heightAlignment: Int,
        isSupported: (Int, Int) -> Boolean
    ): Pair<Int, Int> {
        val alignW = max(2, widthAlignment)
        val alignH = max(2, heightAlignment)
        val evenDesiredW = ((desiredWidth / alignW) * alignW).coerceAtLeast(alignW)
        val evenDesiredH = ((desiredHeight / alignH) * alignH).coerceAtLeast(alignH)
        if (evenDesiredW in minWidth..maxWidth &&
            evenDesiredH in minHeight..maxHeight &&
            isSupported(evenDesiredW, evenDesiredH)
        ) {
            return evenDesiredW to evenDesiredH
        }

        val isLandscape = desiredWidth > desiredHeight
        val fallbackPairs = if (isLandscape) {
            listOf(
                1920 to 1080,
                1280 to 720,
                960 to 540,
                854 to 480,
                640 to 360
            )
        } else {
            listOf(
                1080 to 1920,
                720 to 1280,
                540 to 960,
                480 to 854,
                360 to 640
            )
        }
        for ((candW, candH) in fallbackPairs) {
            if (candW > desiredWidth || candH > desiredHeight) continue
            if (candW < minWidth || candW > maxWidth || candH < minHeight || candH > maxHeight) continue
            val alignedW = ((candW / alignW) * alignW).coerceIn(minWidth, maxWidth)
            val alignedH = ((candH / alignH) * alignH).coerceIn(minHeight, maxHeight)
            if (isSupported(alignedW, alignedH)) {
                return alignedW to alignedH
            }
        }

        // Last resort: proportional uniform scale inside [maxWidth x maxHeight]
        val scale = min(
            maxWidth.toFloat() / desiredWidth.coerceAtLeast(2).toFloat(),
            maxHeight.toFloat() / desiredHeight.coerceAtLeast(2).toFloat()
        ).coerceAtMost(1f)
        val scaledW = (((desiredWidth * scale).roundToInt() / alignW) * alignW).coerceIn(minWidth, maxWidth)
        val scaledH = (((desiredHeight * scale).roundToInt() / alignH) * alignH).coerceIn(minHeight, maxHeight)
        return scaledW to scaledH
    }

    /**
     * Selects the optimal FPS range for smooth 30fps video shooting:
     * - Strongly prefers upper == 30 (e.g. [30, 30], [24, 30], [15, 30]) so exposure stays bright
     *   and EIS/VideoStabilization & 30fps MediaCodec stay in lockstep.
     * - Never picks 60fps/120fps ranges over a 30fps range.
     */
    fun selectBestVideoFpsRangePairs(ranges: List<Pair<Int, Int>>): Pair<Int, Int>? {
        val valid = ranges.filter { it.first > 0 && it.second >= 24 }
        if (valid.isEmpty()) return null

        val standardVideoRanges = valid.filter { it.second in 24..30 }
        if (standardVideoRanges.isNotEmpty()) {
            return standardVideoRanges.maxWithOrNull(
                compareBy<Pair<Int, Int>> { it.second }
                    .thenBy { it.first }
            )
        }
        // Fallback when only high-fps ranges exist: pick lowest upper >= 24, preferring lower <= 30
        return valid.minWithOrNull(
            compareBy<Pair<Int, Int>> { it.second }
                .thenByDescending { it.first }
        )
    }

    fun selectBestVideoFpsRange(ranges: Array<Range<Int>?>?): Range<Int>? {
        val pairs = ranges.orEmpty().mapNotNull { r -> r?.let { it.lower to it.upper } }
        val chosen = selectBestVideoFpsRangePairs(pairs) ?: return null
        return Range(chosen.first, chosen.second)
    }

    fun rankSizesForPreset(sizes: List<Size>, preset: StudioResolutionPreset): List<Size> {
        if (sizes.isEmpty()) return emptyList()
        val maxTargetLong = if (preset == StudioResolutionPreset.FHD_1080) 2560 else 1920
        val maxTargetShort = if (preset == StudioResolutionPreset.FHD_1080) 1440 else 1080
        val desiredArea = (preset.longSide * preset.shortSide).toLong()
        return sizes.sortedWith(
            compareByDescending<Size> {
                val s = min(it.width, it.height)
                val l = max(it.width, it.height)
                if (s >= preset.shortSide && l <= maxTargetLong && s <= maxTargetShort) 1 else 0
            }.thenByDescending {
                val s = min(it.width, it.height)
                if (s >= 720) 1 else 0
            }.thenByDescending {
                if (isWidescreenSize(it)) 1 else 0
            }.thenBy {
                val area = (it.width * it.height).toLong()
                abs(area - desiredArea)
            }.thenByDescending {
                it.width * it.height
            }
        )
    }
}

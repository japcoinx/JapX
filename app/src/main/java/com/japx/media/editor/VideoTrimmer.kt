package com.japx.media.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

object JapXVideoTrimmer {

    suspend fun extractTimelineFrames(
        context: Context,
        uri: Uri,
        count: Int = 8,
        maxWidth: Int = 180,
        maxHeight: Int = 320
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (count <= 0) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(1L) ?: return@withContext emptyList()
            val stepUs = (durationMs * 1000L) / count.coerceAtLeast(1)
            for (i in 0 until count) {
                val timeUs = (i * stepUs + stepUs / 3L).coerceIn(0L, durationMs * 1000L)
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        maxWidth,
                        maxHeight
                    ) ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bmp != null) frames.add(bmp)
            }
            frames
        } catch (_: Exception) {
            frames
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Keyframe-aligned lossless MP4 clip trim using MediaExtractor + MediaMuxer.
     * Preserves rotation metadata and shifts timestamps monotonically from 0us.
     */
    suspend fun exportTrimmedVideo(
        context: Context,
        sourceUri: Uri,
        destFile: File,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        if (endMs <= startMs || startMs < 0L) return@withContext false

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        val retriever = MediaMetadataRetriever()
        var muxerStarted = false

        try {
            val rotation = runCatching {
                if (sourceUri.scheme == "file" && sourceUri.path != null) {
                    retriever.setDataSource(sourceUri.path)
                } else {
                    retriever.setDataSource(context, sourceUri)
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
            }.getOrDefault(0).also {
                runCatching { retriever.release() }
            }

            if (sourceUri.scheme == "file" && sourceUri.path != null) {
                extractor.setDataSource(sourceUri.path!!)
            } else {
                extractor.setDataSource(context, sourceUri, null)
            }

            val trackCount = extractor.trackCount
            if (trackCount <= 0) return@withContext false

            muxer = MediaMuxer(destFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotation == 90 || rotation == 180 || rotation == 270) {
                muxer.setOrientationHint(rotation)
            }

            val trackMap = HashMap<Int, Int>()
            var maxBufferSize = 1024 * 1024

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstIndex = muxer.addTrack(format)
                    trackMap[i] = dstIndex
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                }
            }

            if (trackMap.isEmpty()) return@withContext false

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            val clipDurationUs = (endUs - startUs).coerceAtLeast(1L)

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocateDirect(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            val lastTrackPts = HashMap<Int, Long>()
            var basePtsUs = -1L
            var lastReported = 0f

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    bufferInfo.size = 0
                    break
                }

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) break
                if (sampleTimeUs > endUs) break

                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackMap[srcTrack]
                if (dstTrack != null) {
                    if (basePtsUs < 0L) basePtsUs = sampleTimeUs
                    val normalizedPts = (sampleTimeUs - basePtsUs).coerceAtLeast(0L)
                    val prevPts = lastTrackPts[dstTrack] ?: -1L
                    val safePts = if (normalizedPts <= prevPts) prevPts + 1L else normalizedPts
                    lastTrackPts[dstTrack] = safePts

                    bufferInfo.presentationTimeUs = safePts
                    @Suppress("DEPRECATION")
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)

                    val frac = ((sampleTimeUs - startUs).toFloat() / clipDurationUs.toFloat()).coerceIn(0f, 1f)
                    if (frac - lastReported >= 0.04f) {
                        lastReported = frac
                        onProgress(frac)
                    }
                }
                extractor.advance()
            }

            if (lastTrackPts.isEmpty()) {
                return@withContext false
            }

            onProgress(1f)
            true
        } catch (_: Exception) {
            false
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            if (!destFile.exists() || destFile.length() <= 0L) {
                runCatching { destFile.delete() }
            }
        }
    }
}

@Composable
fun VideoTrimmer(
    durationMs: Long,
    trimRange: ClosedFloatingPointRange<Float>,
    onTrimRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    timelineFrames: List<Bitmap>,
    trimStartMs: Long,
    trimEndMs: Long,
    modifier: Modifier = Modifier
) {
    val effectiveEndMs = if (trimEndMs > 0L) trimEndMs else durationMs
    val selectedDurationMs = (effectiveEndMs - trimStartMs).coerceAtLeast(0L)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Slate950)
            .border(1.dp, Slate800, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Precision Trim",
                color = Slate50,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            val durationBadge = if (durationMs > 0L) {
                String.format(
                    Locale.US,
                    "%.1fs selected (%.1fs – %.1fs)",
                    selectedDurationMs / 1000f,
                    trimStartMs / 1000f,
                    effectiveEndMs / 1000f
                )
            } else {
                "${trimRange.start.toInt()}% – ${trimRange.endInclusive.toInt()}%"
            }
            Text(
                text = durationBadge,
                color = Emerald400,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Timeline frame strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Slate900)
                .border(1.dp, Slate700, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (timelineFrames.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    timelineFrames.forEach { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                Text(
                    text = "Timeline thumbnails",
                    color = Slate400,
                    fontSize = 11.sp
                )
            }

            // Left / right dim overlays indicating cut sections
            Row(modifier = Modifier.fillMaxSize()) {
                val leftFrac = (trimRange.start / 100f).coerceIn(0f, 1f)
                val centerFrac = ((trimRange.endInclusive - trimRange.start) / 100f).coerceIn(0.01f, 1f)
                val rightFrac = (1f - leftFrac - centerFrac).coerceIn(0f, 1f)
                if (leftFrac > 0.005f) {
                    Box(
                        modifier = Modifier
                            .weight(leftFrac)
                            .fillMaxHeight()
                            .background(Color.Black.copy(alpha = 0.68f))
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(centerFrac)
                        .fillMaxHeight()
                        .border(2.dp, Gold400, RoundedCornerShape(4.dp))
                )
                if (rightFrac > 0.005f) {
                    Box(
                        modifier = Modifier
                            .weight(rightFrac)
                            .fillMaxHeight()
                            .background(Color.Black.copy(alpha = 0.68f))
                    )
                }
            }
        }

        RangeSlider(
            value = trimRange,
            onValueChange = { newRange ->
                if (newRange.endInclusive - newRange.start >= 4f) {
                    onTrimRangeChange(newRange)
                }
            },
            valueRange = 0f..100f,
            modifier = Modifier.testTag("video_trim_slider"),
            colors = SliderDefaults.colors(
                thumbColor = Gold400,
                activeTrackColor = Gold500,
                inactiveTrackColor = Slate800
            )
        )

        // Quick preset buttons
        val presets = buildList {
            add("Full" to (0f..100f))
            if (durationMs > 16_000L) {
                val pct = ((15_000f / durationMs.toFloat()) * 100f).coerceIn(8f, 99f)
                add("15s Cut" to (0f..pct))
            }
            if (durationMs > 31_000L) {
                val pct = ((30_000f / durationMs.toFloat()) * 100f).coerceIn(8f, 99f)
                add("30s Cut" to (0f..pct))
            }
            if (durationMs > 61_000L) {
                val pct = ((60_000f / durationMs.toFloat()) * 100f).coerceIn(8f, 99f)
                add("60s Short" to (0f..pct))
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(presets) { (label, range) ->
                val isSelected = kotlin.math.abs(trimRange.start - range.start) < 1f &&
                    kotlin.math.abs(trimRange.endInclusive - range.endInclusive) < 1f
                Surface(
                    color = if (isSelected) Gold500 else Slate900,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isSelected) Gold400 else Slate700),
                    modifier = Modifier.clickable { onTrimRangeChange(range) }
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Slate950 else Slate300,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

package com.example.features.creator.ui

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import androidx.camera.core.ImageProxy
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware/software MediaCodec + MediaMuxer H.264/AAC recorder fed directly by CameraX ImageAnalysis.
 *
 * - Completely bypasses CamcorderProfile and CameraX CapabilitiesByQuality.
 * - Accumulates full 1024-sample (2048-byte) 44.1kHz AAC-LC frames and advances audio PTS only on
 *   successfully queued frames so ExoPlayer never sees audio timestamp discontinuities.
 * - Defers creating and starting MediaMuxer until every enabled track has both its MediaFormat
 *   and at least one encoded sample, and waits for audio shutdown before stopping MediaMuxer.
 */
class FallbackCameraVideoEncoder(
    private val outputFile: File,
    private val targetBitrate: Int,
    private val recordAudio: Boolean = false,
    private val maxDurationMs: Long = 60_000L,
    private val onStatusMs: (Long) -> Unit,
    private val onMaxDurationReached: () -> Unit
) {
    private val isActive = AtomicBoolean(true)
    private val isStopping = AtomicBoolean(false)
    private val videoLock = Any()
    private val muxerLock = Any()

    private var videoCodec: MediaCodec? = null
    private var audioCodec: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null

    private var muxer: MediaMuxer? = null
    private var orientationHintDegrees = 0
    private var audioTrackExpected = false
    private var videoOutputFormat: MediaFormat? = null
    private var audioOutputFormat: MediaFormat? = null
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var hasWrittenVideoSample = false
    private var hasWrittenAudioSample = false

    private val pendingVideoSamples = ArrayList<QueuedSample>()
    private val pendingAudioSamples = ArrayList<QueuedSample>()

    private var encWidth = 0
    private var encHeight = 0
    private var isSemiPlanar = true
    private var frameBuffer: ByteArray? = null
    private var startTimeNs = -1L
    private var lastVideoInputPtsUs = -1L
    private var lastMuxedVideoPtsUs = -1L
    private var lastMuxedAudioPtsUs = -1L
    private var maxTriggered = false

    private data class QueuedSample(
        val data: ByteArray,
        val size: Int,
        val presentationTimeUs: Long,
        val flags: Int
    )

    fun onFrame(imageProxy: ImageProxy) {
        try {
            if (!isActive.get() || isStopping.get()) return
            synchronized(videoLock) {
                if (!isActive.get() || isStopping.get()) return

                if (videoCodec == null) {
                    val crop = imageProxy.cropRect
                    val frameW = if (crop.width() > 0 && crop.width() <= imageProxy.width) crop.width() else imageProxy.width
                    val frameH = if (crop.height() > 0 && crop.height() <= imageProxy.height) crop.height() else imageProxy.height
                    val initialized = initializeLocked(
                        rawWidth = frameW,
                        rawHeight = frameH,
                        rotationDegrees = imageProxy.imageInfo.rotationDegrees
                    )
                    if (!initialized) {
                        isActive.set(false)
                        return
                    }
                }

                val activeCodec = videoCodec ?: return
                val nowNs = System.nanoTime()
                if (startTimeNs < 0L) {
                    startTimeNs = nowNs
                }
                val rawPtsUs = ((nowNs - startTimeNs).coerceAtLeast(0L)) / 1000L
                val ptsUs = if (rawPtsUs <= lastVideoInputPtsUs) lastVideoInputPtsUs + 1L else rawPtsUs
                lastVideoInputPtsUs = ptsUs

                val inputIndex = activeCodec.dequeueInputBuffer(10_000L)
                if (inputIndex >= 0) {
                    val inputBuffer = activeCodec.getInputBuffer(inputIndex)
                    val bufferBytes = frameBuffer
                    if (inputBuffer != null && bufferBytes != null) {
                        fillYuvFrame(imageProxy, bufferBytes)
                        inputBuffer.clear()
                        val bytesToCopy = minOf(bufferBytes.size, inputBuffer.remaining())
                        inputBuffer.put(bufferBytes, 0, bytesToCopy)
                        activeCodec.queueInputBuffer(inputIndex, 0, bytesToCopy, ptsUs, 0)
                    } else {
                        activeCodec.queueInputBuffer(inputIndex, 0, 0, ptsUs, 0)
                    }
                }

                drainVideoEncoderLocked(endOfStream = false)

                val elapsedMs = ptsUs / 1000L
                onStatusMs(elapsedMs)
                if (elapsedMs >= maxDurationMs && !maxTriggered) {
                    maxTriggered = true
                    onMaxDurationReached()
                }
            }
        } finally {
            imageProxy.close()
        }
    }

    fun stopAndFinalize(): Boolean {
        if (!isStopping.compareAndSet(false, true)) {
            return hasWrittenVideoSample && outputFile.exists() && outputFile.length() > 0L
        }
        isActive.set(false)

        // Wait cleanly for the audio encoder thread to drain EOS before stopping MediaMuxer
        runCatching { audioRecord?.stop() }
        runCatching { audioThread?.join(3_000L) }
        audioThread = null

        synchronized(videoLock) {
            try {
                val activeCodec = videoCodec
                if (activeCodec != null) {
                    val inputIndex = runCatching { activeCodec.dequeueInputBuffer(10_000L) }.getOrDefault(-1)
                    if (inputIndex >= 0) {
                        val eosPts = (lastVideoInputPtsUs + 1L).coerceAtLeast(0L)
                        runCatching {
                            activeCodec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                eosPts,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        }
                    }
                    runCatching { drainVideoEncoderLocked(endOfStream = true) }
                }

                // If audio never produced a sample during a short clip, flush buffered video-only samples cleanly
                synchronized(muxerLock) {
                    if (!muxerStarted) {
                        startMuxerIfReadyLocked(allowVideoOnly = true)
                    }
                }
            } finally {
                releaseAll()
            }
            return hasWrittenVideoSample && outputFile.exists() && outputFile.length() > 0L
        }
    }

    fun cancel() {
        isActive.set(false)
        isStopping.set(true)
        runCatching { audioRecord?.stop() }
        runCatching { audioThread?.join(1_500L) }
        audioThread = null
        synchronized(videoLock) {
            releaseAll()
            runCatching { outputFile.delete() }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun initializeLocked(rawWidth: Int, rawHeight: Int, rotationDegrees: Int): Boolean {
        val w = (rawWidth / 2) * 2
        val h = (rawHeight / 2) * 2
        if (w <= 0 || h <= 0) return false

        val candidate = findAvcEncoder(w, h)
        val selectedNames = buildList {
            if (candidate != null) add(candidate.name)
            add(null)
        }

        for (codecName in selectedNames) {
            var createdCodec: MediaCodec? = null
            try {
                createdCodec = if (codecName != null) {
                    MediaCodec.createByCodecName(codecName)
                } else {
                    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                }

                val caps = createdCodec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val supportedFormats = caps.colorFormats.toSet()
                val chosenFormat = when {
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar in supportedFormats -> {
                        isSemiPlanar = true
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                    }
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar in supportedFormats -> {
                        isSemiPlanar = false
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
                    }
                    else -> {
                        isSemiPlanar = true
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                    }
                }

                val safeBitrate = (w * h * 8).coerceIn(3_000_000, maxOf(targetBitrate, 6_000_000))
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, chosenFormat)
                    setInteger(MediaFormat.KEY_BIT_RATE, safeBitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                createdCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                createdCodec.start()

                encWidth = w
                encHeight = h
                orientationHintDegrees = rotationDegrees
                frameBuffer = ByteArray(w * h * 3 / 2)
                videoCodec = createdCodec

                audioTrackExpected = if (recordAudio) tryStartAudioCapture() else false
                return true
            } catch (_: Exception) {
                runCatching { createdCodec?.release() }
            }
        }
        return false
    }

    @SuppressLint("MissingPermission")
    private fun tryStartAudioCapture(): Boolean {
        val sampleRate = AUDIO_SAMPLE_RATE
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) return false

        var recorder: AudioRecord? = null
        var aacCodec: MediaCodec? = null
        return try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                maxOf(minBuf * 2, AUDIO_FRAME_BYTES * 4)
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return false
            }

            val aacFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            aacCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aacCodec.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aacCodec.start()
            recorder.startRecording()

            audioRecord = recorder
            audioCodec = aacCodec

            // Accumulate exact 1024-sample (2048-byte) AAC-LC frames so timestamps never drift or gap
            val frameAccumulator = ByteArray(AUDIO_FRAME_BYTES)
            val thread = Thread({
                var totalQueuedSamples = 0L
                var accumulatedBytes = 0
                val loopStartNs = System.nanoTime()
                var lastRealAudioNs = loopStartNs

                try {
                    while (isActive.get() && !isStopping.get()) {
                        val remainingToRead = AUDIO_FRAME_BYTES - accumulatedBytes
                        val readBytes = recorder.read(
                            frameAccumulator,
                            accumulatedBytes,
                            remainingToRead,
                            AudioRecord.READ_NON_BLOCKING
                        )

                        if (readBytes > 0) {
                            accumulatedBytes += readBytes
                            lastRealAudioNs = System.nanoTime()
                        } else {
                            val silentElapsedMs = (System.nanoTime() - lastRealAudioNs) / 1_000_000L
                            if (silentElapsedMs >= 60L) {
                                // Emulator/virtual mic produced no PCM; pad one real-time-paced silent AAC frame
                                val elapsedSamples = ((System.nanoTime() - loopStartNs).coerceAtLeast(0L) * sampleRate) / 1_000_000_000L
                                if (totalQueuedSamples + AUDIO_SAMPLES_PER_FRAME <= elapsedSamples) {
                                    frameAccumulator.fill(0, accumulatedBytes, AUDIO_FRAME_BYTES)
                                    accumulatedBytes = AUDIO_FRAME_BYTES
                                } else {
                                    Thread.sleep(6)
                                    continue
                                }
                            } else {
                                Thread.sleep(5)
                                continue
                            }
                        }

                        if (accumulatedBytes == AUDIO_FRAME_BYTES) {
                            var queued = false
                            var attempts = 0
                            while (!queued && isActive.get() && !isStopping.get() && attempts < 20) {
                                drainAudioEncoderLocked(aacCodec, endOfStream = false)
                                val inIdx = aacCodec.dequeueInputBuffer(10_000L)
                                if (inIdx >= 0) {
                                    val inBuf = aacCodec.getInputBuffer(inIdx)
                                    val ptsUs = (totalQueuedSamples * 1_000_000L) / sampleRate
                                    if (inBuf != null) {
                                        inBuf.clear()
                                        val clamped = minOf(AUDIO_FRAME_BYTES, inBuf.remaining())
                                        inBuf.put(frameAccumulator, 0, clamped)
                                        aacCodec.queueInputBuffer(inIdx, 0, clamped, ptsUs, 0)
                                        totalQueuedSamples += (clamped / AUDIO_BYTES_PER_SAMPLE)
                                    } else {
                                        aacCodec.queueInputBuffer(inIdx, 0, 0, ptsUs, 0)
                                    }
                                    queued = true
                                } else {
                                    attempts++
                                }
                            }
                            accumulatedBytes = 0
                            drainAudioEncoderLocked(aacCodec, endOfStream = false)
                        }
                    }

                    val eosPtsUs = (totalQueuedSamples * 1_000_000L) / sampleRate
                    val eosIdx = runCatching { aacCodec.dequeueInputBuffer(10_000L) }.getOrDefault(-1)
                    if (eosIdx >= 0) {
                        runCatching {
                            aacCodec.queueInputBuffer(
                                eosIdx,
                                0,
                                0,
                                eosPtsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        }
                    }
                    runCatching { drainAudioEncoderLocked(aacCodec, endOfStream = true) }
                } catch (_: Exception) {
                    // Best-effort audio; video stream continues unaffected
                } finally {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
            }, "JapXAudioEncoder")
            audioThread = thread
            thread.start()
            true
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            runCatching { aacCodec?.release() }
            audioRecord = null
            audioCodec = null
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun findAvcEncoder(width: Int, height: Int): MediaCodecInfo? {
        val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
        }
        return encoders.firstOrNull { info ->
            runCatching {
                val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val videoCaps = caps.videoCapabilities
                val supportsSize = videoCaps == null || videoCaps.isSizeSupported(width, height)
                val supportsYuv = caps.colorFormats.any {
                    it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
                        it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
                }
                supportsSize && supportsYuv
            }.getOrDefault(false)
        } ?: encoders.firstOrNull()
    }

    private fun fillYuvFrame(image: ImageProxy, dst: ByteArray) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf: ByteBuffer = yPlane.buffer.duplicate()
        val uBuf: ByteBuffer = uPlane.buffer.duplicate()
        val vBuf: ByteBuffer = vPlane.buffer.duplicate()

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        val yLimit = yBuf.limit()
        val uLimit = uBuf.limit()
        val vLimit = vBuf.limit()

        val crop = image.cropRect
        val cropLeft = (crop.left.coerceIn(0, maxOf(0, image.width - encWidth)) / 2) * 2
        val cropTop = (crop.top.coerceIn(0, maxOf(0, image.height - encHeight)) / 2) * 2

        for (row in 0 until encHeight) {
            val srcRow = cropTop + row
            val rowOffset = srcRow * yRowStride + cropLeft * yPixelStride
            val dstOffset = row * encWidth
            if (yPixelStride == 1 && rowOffset >= 0 && rowOffset + encWidth <= yLimit) {
                yBuf.position(rowOffset)
                yBuf.get(dst, dstOffset, encWidth)
            } else {
                for (col in 0 until encWidth) {
                    val idx = rowOffset + col * yPixelStride
                    dst[dstOffset + col] = if (idx in 0 until yLimit) yBuf.get(idx) else 0
                }
            }
        }

        val chromaWidth = encWidth / 2
        val chromaHeight = encHeight / 2
        val chromaLeft = cropLeft / 2
        val chromaTop = cropTop / 2
        val ySize = encWidth * encHeight
        val uvPlaneSize = chromaWidth * chromaHeight

        if (isSemiPlanar) {
            var dstIdx = ySize
            for (row in 0 until chromaHeight) {
                val srcRow = chromaTop + row
                val uRowOff = srcRow * uRowStride + chromaLeft * uPixelStride
                val vRowOff = srcRow * vRowStride + chromaLeft * vPixelStride
                for (col in 0 until chromaWidth) {
                    val uIdx = uRowOff + col * uPixelStride
                    val vIdx = vRowOff + col * vPixelStride
                    dst[dstIdx++] = if (uIdx in 0 until uLimit) uBuf.get(uIdx) else 128.toByte()
                    dst[dstIdx++] = if (vIdx in 0 until vLimit) vBuf.get(vIdx) else 128.toByte()
                }
            }
        } else {
            for (row in 0 until chromaHeight) {
                val srcRow = chromaTop + row
                val uRowOff = srcRow * uRowStride + chromaLeft * uPixelStride
                val vRowOff = srcRow * vRowStride + chromaLeft * vPixelStride
                val uDstRow = ySize + row * chromaWidth
                val vDstRow = ySize + uvPlaneSize + row * chromaWidth
                if (uPixelStride == 1 && vPixelStride == 1 &&
                    uRowOff >= 0 && uRowOff + chromaWidth <= uLimit &&
                    vRowOff >= 0 && vRowOff + chromaWidth <= vLimit
                ) {
                    uBuf.position(uRowOff)
                    uBuf.get(dst, uDstRow, chromaWidth)
                    vBuf.position(vRowOff)
                    vBuf.get(dst, vDstRow, chromaWidth)
                } else {
                    for (col in 0 until chromaWidth) {
                        val uIdx = uRowOff + col * uPixelStride
                        val vIdx = vRowOff + col * vPixelStride
                        dst[uDstRow + col] = if (uIdx in 0 until uLimit) uBuf.get(uIdx) else 128.toByte()
                        dst[vDstRow + col] = if (vIdx in 0 until vLimit) vBuf.get(vIdx) else 128.toByte()
                    }
                }
            }
        }
    }

    private fun drainVideoEncoderLocked(endOfStream: Boolean) {
        val activeCodec = videoCodec ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var eosWaitCount = 0

        while (true) {
            val outIndex = activeCodec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    eosWaitCount++
                    if (eosWaitCount > 40) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoOutputFormat == null) {
                            videoOutputFormat = activeCodec.outputFormat
                        }
                        startMuxerIfReadyLocked(allowVideoOnly = false)
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = activeCodec.getOutputBuffer(outIndex)
                    val safeFlags = bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME
                    if (encodedData != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        synchronized(muxerLock) {
                            val activeMuxer = muxer
                            if (muxerStarted && activeMuxer != null) {
                                bufferInfo.flags = safeFlags
                                writeVideoSampleLocked(activeMuxer, encodedData, bufferInfo)
                            } else {
                                val bytes = ByteArray(bufferInfo.size)
                                encodedData.position(bufferInfo.offset)
                                encodedData.get(bytes)
                                pendingVideoSamples.add(
                                    QueuedSample(
                                        data = bytes,
                                        size = bufferInfo.size,
                                        presentationTimeUs = bufferInfo.presentationTimeUs.coerceAtLeast(0L),
                                        flags = safeFlags
                                    )
                                )
                                val allowVideoFallback = pendingVideoSamples.size >= MAX_PENDING_VIDEO_SAMPLES
                                startMuxerIfReadyLocked(allowVideoOnly = allowVideoFallback)
                            }
                        }
                    }
                    activeCodec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun drainAudioEncoderLocked(aacCodec: MediaCodec, endOfStream: Boolean) {
        val bufferInfo = MediaCodec.BufferInfo()
        var eosWaitCount = 0

        while (true) {
            val outIndex = aacCodec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    eosWaitCount++
                    if (eosWaitCount > 25) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (audioOutputFormat == null) {
                            audioOutputFormat = aacCodec.outputFormat
                        }
                        startMuxerIfReadyLocked(allowVideoOnly = false)
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = aacCodec.getOutputBuffer(outIndex)
                    val safeFlags = bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME
                    if (encodedData != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        synchronized(muxerLock) {
                            val activeMuxer = muxer
                            if (muxerStarted && activeMuxer != null && audioTrackIndex >= 0) {
                                bufferInfo.flags = safeFlags
                                writeAudioSampleLocked(activeMuxer, encodedData, bufferInfo)
                            } else if (audioTrackExpected && !muxerStarted) {
                                val bytes = ByteArray(bufferInfo.size)
                                encodedData.position(bufferInfo.offset)
                                encodedData.get(bytes)
                                pendingAudioSamples.add(
                                    QueuedSample(
                                        data = bytes,
                                        size = bufferInfo.size,
                                        presentationTimeUs = bufferInfo.presentationTimeUs.coerceAtLeast(0L),
                                        flags = safeFlags
                                    )
                                )
                                startMuxerIfReadyLocked(allowVideoOnly = false)
                            }
                        }
                    }
                    aacCodec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    /**
     * Creates and starts MediaMuxer ONLY after every added track has both its MediaFormat
     * and at least one buffered encoded sample, guaranteeing MPEG4Writer never sees an empty track on stop().
     */
    private fun startMuxerIfReadyLocked(allowVideoOnly: Boolean) {
        if (muxerStarted) return
        val vFormat = videoOutputFormat ?: return
        if (pendingVideoSamples.isEmpty()) return

        val aFormat = audioOutputFormat
        val hasAudioReady = audioTrackExpected && aFormat != null && pendingAudioSamples.isNotEmpty()
        if (audioTrackExpected && !hasAudioReady && !allowVideoOnly) {
            return
        }

        val includeAudio = hasAudioReady
        if (!includeAudio) {
            audioTrackExpected = false
            pendingAudioSamples.clear()
        }

        val createdMuxer = runCatching {
            MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply {
                setOrientationHint(orientationHintDegrees)
            }
        }.getOrNull() ?: return

        try {
            val vIdx = createdMuxer.addTrack(vFormat)
            val aIdx = if (includeAudio && aFormat != null) {
                createdMuxer.addTrack(aFormat)
            } else {
                -1
            }

            createdMuxer.start()
            muxer = createdMuxer
            videoTrackIndex = vIdx
            audioTrackIndex = aIdx
            muxerStarted = true

            val info = MediaCodec.BufferInfo()
            for (sample in pendingVideoSamples) {
                info.set(0, sample.size, sample.presentationTimeUs, sample.flags)
                val direct = ByteBuffer.allocateDirect(sample.size).apply {
                    put(sample.data, 0, sample.size)
                    flip()
                }
                writeVideoSampleLocked(createdMuxer, direct, info)
            }
            pendingVideoSamples.clear()

            if (aIdx >= 0) {
                for (sample in pendingAudioSamples) {
                    info.set(0, sample.size, sample.presentationTimeUs, sample.flags)
                    val direct = ByteBuffer.allocateDirect(sample.size).apply {
                        put(sample.data, 0, sample.size)
                        flip()
                    }
                    writeAudioSampleLocked(createdMuxer, direct, info)
                }
            }
            pendingAudioSamples.clear()
        } catch (_: Exception) {
            muxer = null
            muxerStarted = false
            videoTrackIndex = -1
            audioTrackIndex = -1
            runCatching { createdMuxer.release() }
        }
    }

    private fun writeVideoSampleLocked(activeMuxer: MediaMuxer, buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (videoTrackIndex < 0) return
        val safePts = info.presentationTimeUs.coerceAtLeast(0L)
        info.presentationTimeUs = if (safePts <= lastMuxedVideoPtsUs) lastMuxedVideoPtsUs + 1L else safePts
        lastMuxedVideoPtsUs = info.presentationTimeUs
        if (buffer.position() != info.offset) {
            buffer.position(info.offset)
        }
        buffer.limit(info.offset + info.size)
        activeMuxer.writeSampleData(videoTrackIndex, buffer, info)
        hasWrittenVideoSample = true
    }

    private fun writeAudioSampleLocked(activeMuxer: MediaMuxer, buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (audioTrackIndex < 0) return
        val safePts = info.presentationTimeUs.coerceAtLeast(0L)
        info.presentationTimeUs = if (safePts <= lastMuxedAudioPtsUs) lastMuxedAudioPtsUs + 1L else safePts
        lastMuxedAudioPtsUs = info.presentationTimeUs
        if (buffer.position() != info.offset) {
            buffer.position(info.offset)
        }
        buffer.limit(info.offset + info.size)
        activeMuxer.writeSampleData(audioTrackIndex, buffer, info)
        hasWrittenAudioSample = true
    }

    private fun releaseAll() {
        runCatching { videoCodec?.stop() }
        runCatching { videoCodec?.release() }
        videoCodec = null

        runCatching { audioCodec?.stop() }
        runCatching { audioCodec?.release() }
        audioCodec = null

        audioRecord = null

        synchronized(muxerLock) {
            val activeMuxer = muxer
            if (activeMuxer != null) {
                val allTracksHaveSamples = hasWrittenVideoSample &&
                    (audioTrackIndex < 0 || hasWrittenAudioSample)
                if (muxerStarted && allTracksHaveSamples) {
                    runCatching { activeMuxer.stop() }
                }
                runCatching { activeMuxer.release() }
            }
            muxer = null
            muxerStarted = false
            videoTrackIndex = -1
            audioTrackIndex = -1
            videoOutputFormat = null
            audioOutputFormat = null
            pendingVideoSamples.clear()
            pendingAudioSamples.clear()
        }
    }

    companion object {
        private const val AUDIO_SAMPLE_RATE = 44_100
        private const val AUDIO_BYTES_PER_SAMPLE = 2
        private const val AUDIO_SAMPLES_PER_FRAME = 1024
        private const val AUDIO_FRAME_BYTES = AUDIO_SAMPLES_PER_FRAME * AUDIO_BYTES_PER_SAMPLE
        private const val MAX_PENDING_VIDEO_SAMPLES = 45
    }
}

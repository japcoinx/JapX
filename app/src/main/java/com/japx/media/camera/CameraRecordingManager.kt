package com.japx.media.camera

import android.annotation.SuppressLint
import android.graphics.SurfaceTexture
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

enum class StudioFilterPreset(val label: String, val filterMode: Int) {
    NATURAL("Natural", 0),
    GRAYSCALE("Grayscale", 1),
    SEPIA("Sepia", 2),
    HIGH_CONTRAST("High Contrast", 3),
    VIVID("Vivid", 4),
    GOLD("JapX Gold", 5)
}

enum class StudioSharpnessMode(val label: String, val amount: Float) {
    STANDARD("Natural", 0.0f),
    CRISP("HD Crisp", 0.55f),
    ULTRA("Ultra Sharp", 0.95f)
}

enum class StudioResolutionPreset(val label: String, val shortSide: Int, val longSide: Int, val bitrate: Int) {
    FHD_1080("1080p", 1080, 1920, 16_000_000),
    HD_720("720p", 720, 1280, 9_500_000)
}

/**
 * GPU-accelerated EGL14 + OpenGL ES 2.0 camera distributor and H.264/AAC recorder.
 *
 * Renders the single CameraX Preview OES SurfaceTexture directly into:
 * 1. The live TextureView preview surface (zero-copy GPU sharpness, aspect-correct Fit/Fill, live filters)
 * 2. MediaCodec.createInputSurface() (`COLOR_FormatSurface`) during recording
 *
 * This completely eliminates CamcorderProfile/CapabilitiesByQuality failures AND eliminates
 * CPU YUV_420_888 stride/NV12-NV21 chroma bugs that cause green/brown distortion.
 */
class CameraRecordingManager {

    private val glLock = Any()
    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null

    private var eglDisplay: EGLDisplay? = null
    private var eglContext: EGLContext? = null
    private var eglConfig: EGLConfig? = null
    private var dummyPbufferSurface: EGLSurface? = null
    @Volatile private var supportsPresentationTime = false

    private var previewEglSurface: EGLSurface? = null
    private var previewSurface: Surface? = null
    @Volatile private var previewWidth = 0
    @Volatile private var previewHeight = 0

    private var oesTextureId = 0
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var cameraInputSurface: Surface? = null
    @Volatile private var streamWidth = 1280
    @Volatile private var streamHeight = 720
    @Volatile private var sensorRotationDegrees = 90
    @Volatile private var displayRotationDegrees = 0
    @Volatile private var isFrontMirror = false
    @Volatile private var mirrorFrontRecording = false
    @Volatile private var useFitFraming = false
    @Volatile private var activeFilterMode = StudioFilterPreset.NATURAL.filterMode
    @Volatile private var activeFilterIntensity = 1.0f
    @Volatile private var activeSharpnessAmount = StudioSharpnessMode.STANDARD.amount
    @Volatile private var isAudioMuted = false

    private var shaderProgram = 0
    private var aPositionLoc = -1
    private var aTexCoordLoc = -1
    private var uMvpMatrixLoc = -1
    private var uTexMatrixLoc = -1
    private var uFilterModeLoc = -1
    private var uFilterIntensityLoc = -1
    private var uTexelSizeLoc = -1
    private var uSharpnessLoc = -1

    private val stMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val rotateMatrix = FloatArray(16)
    private val scaleMatrix = FloatArray(16)

    private val quadVertices: FloatBuffer = ByteBuffer.allocateDirect(QUAD_COORDS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_COORDS)
            position(0)
        }

    private val activeSession = AtomicReference<ActiveEncoderSession?>(null)
    private var onFirstFrameRendered: (() -> Unit)? = null
    private var notifiedFirstFrame = false

    fun setFirstFrameCallback(callback: () -> Unit) {
        onFirstFrameRendered = callback
    }

    fun updateFraming(fitCenter: Boolean) {
        useFitFraming = fitCenter
    }

    fun updateFilter(filter: StudioFilterPreset, intensity: Float = activeFilterIntensity) {
        activeFilterMode = filter.filterMode
        activeFilterIntensity = intensity.coerceIn(0f, 1f)
    }

    fun updateFilterIntensity(intensity: Float) {
        activeFilterIntensity = intensity.coerceIn(0f, 1f)
    }

    fun updateSharpness(mode: StudioSharpnessMode) {
        activeSharpnessAmount = mode.amount.coerceIn(0f, 1.2f)
    }

    fun setAudioMuted(muted: Boolean) {
        isAudioMuted = muted
    }

    fun updateTransformInfo(
        rotationDegrees: Int,
        frontMirror: Boolean,
        displayDegrees: Int = displayRotationDegrees
    ) {
        sensorRotationDegrees = ((rotationDegrees % 360) + 360) % 360
        displayRotationDegrees = ((displayDegrees % 360) + 360) % 360
        isFrontMirror = frontMirror
    }

    fun updateMirrorFrontRecording(mirror: Boolean) {
        mirrorFrontRecording = mirror
    }

    fun setPreviewTexture(surfaceTexture: SurfaceTexture?, width: Int, height: Int) {
        ensureGlThread()
        val handler = glHandler ?: return
        val latch = if (surfaceTexture == null) CountDownLatch(1) else null
        handler.post {
            synchronized(glLock) {
                releasePreviewSurfaceLocked()
                if (surfaceTexture != null && width > 0 && height > 0) {
                    initEglIfNeededLocked()
                    val display = eglDisplay
                    if (display != null && display != EGL14.EGL_NO_DISPLAY) {
                        previewWidth = width
                        previewHeight = height
                        val surf = runCatching { Surface(surfaceTexture) }.getOrNull()
                        if (surf != null) {
                            val cfg = eglConfig
                            if (cfg != null) {
                                val eglSurf = runCatching {
                                    EGL14.eglCreateWindowSurface(
                                        display,
                                        cfg,
                                        surf,
                                        intArrayOf(EGL14.EGL_NONE),
                                        0
                                    )
                                }.getOrNull()
                                if (eglSurf != null && eglSurf != EGL14.EGL_NO_SURFACE) {
                                    previewSurface = surf
                                    previewEglSurface = eglSurf
                                } else {
                                    surf.release()
                                }
                            } else {
                                surf.release()
                            }
                        }
                    }
                } else {
                    previewWidth = 0
                    previewHeight = 0
                }
            }
            latch?.countDown()
        }
        latch?.await(400L, TimeUnit.MILLISECONDS)
    }

    fun resizePreview(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val handler = glHandler
        if (handler != null) {
            handler.post {
                synchronized(glLock) {
                    previewWidth = width
                    previewHeight = height
                }
            }
        } else {
            previewWidth = width
            previewHeight = height
        }
    }

    fun createCameraInputSurface(width: Int, height: Int): Surface? {
        ensureGlThread()
        val handler = glHandler ?: return null
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<Surface?>(null)
        handler.post {
            synchronized(glLock) {
                initEglIfNeededLocked()
                streamWidth = max(2, width)
                streamHeight = max(2, height)
                notifiedFirstFrame = false
                releaseCameraInputLocked()

                if (eglDisplay != null && eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    makeCurrentPbufferLocked()
                    ensureProgramLocked()
                    oesTextureId = createOesTexture()
                    val st = SurfaceTexture(oesTextureId).apply {
                        setDefaultBufferSize(streamWidth, streamHeight)
                        setOnFrameAvailableListener({ texture ->
                            renderAvailableFrame(texture)
                        }, handler)
                    }
                    cameraSurfaceTexture = st
                    val surf = Surface(st)
                    cameraInputSurface = surf
                    resultRef.set(surf)
                }
            }
            latch.countDown()
        }
        latch.await(2, TimeUnit.SECONDS)
        return resultRef.get()
    }

    fun startRecording(
        outputFile: File,
        preset: StudioResolutionPreset,
        bitrateOverride: Int,
        recordAudio: Boolean,
        maxDurationMs: Long,
        onDurationMs: (Long) -> Unit,
        onMaxDurationReached: () -> Unit
    ): Boolean {
        if (activeSession.get() != null) return false
        ensureGlThread()
        val handler = glHandler ?: return false

        val (targetW, targetH) = CameraShootingSettings.computeTargetEncoderDimensions(
            streamWidth = streamWidth,
            streamHeight = streamHeight,
            rotationDegrees = sensorRotationDegrees,
            preset = preset
        )
        val effectiveBitrate = max(if (bitrateOverride > 0) bitrateOverride else preset.bitrate, 5_000_000)

        val latch = CountDownLatch(1)
        val started = AtomicBoolean(false)
        handler.post {
            synchronized(glLock) {
                initEglIfNeededLocked()
                val recCfg = eglConfig
                val display = eglDisplay
                if (recCfg == null || display == null || display == EGL14.EGL_NO_DISPLAY) {
                    latch.countDown()
                    return@post
                }
                val session = ActiveEncoderSession(
                    outputFile = outputFile,
                    encWidth = targetW,
                    encHeight = targetH,
                    targetBitrate = effectiveBitrate,
                    recordAudio = recordAudio,
                    maxDurationMs = maxDurationMs,
                    eglDisplay = display,
                    eglConfig = recCfg,
                    onDurationMs = onDurationMs,
                    onMaxDurationReached = onMaxDurationReached,
                    isAudioMutedProvider = { isAudioMuted }
                )
                if (session.start()) {
                    activeSession.set(session)
                    started.set(true)
                } else {
                    session.cancel()
                }
            }
            latch.countDown()
        }
        latch.await(2, TimeUnit.SECONDS)
        return started.get()
    }

    fun stopRecording(): Boolean {
        val session = activeSession.getAndSet(null) ?: return false
        val handler = glHandler
        if (handler != null) {
            val latch = CountDownLatch(1)
            handler.post {
                synchronized(glLock) {
                    session.detachEncoderEglSurface()
                }
                latch.countDown()
            }
            latch.await(1, TimeUnit.SECONDS)
        }
        return session.stopAndFinalize()
    }

    fun cancelRecording() {
        val session = activeSession.getAndSet(null) ?: return
        val handler = glHandler
        if (handler != null) {
            val latch = CountDownLatch(1)
            handler.post {
                synchronized(glLock) {
                    session.detachEncoderEglSurface()
                }
                latch.countDown()
            }
            latch.await(1, TimeUnit.SECONDS)
        }
        session.cancel()
    }

    fun releaseCameraStream(expectedSurface: Surface? = null) {
        val handler = glHandler ?: return
        val latch = CountDownLatch(1)
        handler.post {
            synchronized(glLock) {
                if (expectedSurface == null || cameraInputSurface === expectedSurface) {
                    releaseCameraInputLocked()
                }
            }
            latch.countDown()
        }
        latch.await(1, TimeUnit.SECONDS)
    }

    fun releaseAll() {
        cancelRecording()
        val handler = glHandler
        if (handler != null) {
            val latch = CountDownLatch(1)
            handler.post {
                synchronized(glLock) {
                    releaseCameraInputLocked()
                    releasePreviewSurfaceLocked()
                    if (shaderProgram != 0) {
                        makeCurrentPbufferLocked()
                        GLES20.glDeleteProgram(shaderProgram)
                        shaderProgram = 0
                    }
                    val display = eglDisplay
                    if (display != null && display != EGL14.EGL_NO_DISPLAY) {
                        EGL14.eglMakeCurrent(
                            display,
                            EGL14.EGL_NO_SURFACE,
                            EGL14.EGL_NO_SURFACE,
                            EGL14.EGL_NO_CONTEXT
                        )
                        val pbuf = dummyPbufferSurface
                        if (pbuf != null && pbuf != EGL14.EGL_NO_SURFACE) {
                            EGL14.eglDestroySurface(display, pbuf)
                            dummyPbufferSurface = null
                        }
                        val ctx = eglContext
                        if (ctx != null && ctx != EGL14.EGL_NO_CONTEXT) {
                            EGL14.eglDestroyContext(display, ctx)
                            eglContext = null
                        }
                        eglConfig = null
                        supportsPresentationTime = false
                        // Never call eglTerminate(EGL_DEFAULT_DISPLAY): it is shared process-wide
                        // with HWUI RenderThread, Compose, and Media3/ExoPlayer.
                        EGL14.eglReleaseThread()
                        eglDisplay = null
                    }
                }
                latch.countDown()
            }
            latch.await(2, TimeUnit.SECONDS)
        }
        glThread?.quitSafely()
        glThread = null
        glHandler = null
    }

    private fun renderAvailableFrame(texture: SurfaceTexture) {
        synchronized(glLock) {
            val display = eglDisplay
            val ctx = eglContext
            if (display == null || display == EGL14.EGL_NO_DISPLAY || ctx == null || cameraSurfaceTexture !== texture) return
            makeCurrentPbufferLocked()
            runCatching { texture.updateTexImage() }.onFailure { return }
            texture.getTransformMatrix(stMatrix)

            if (!notifiedFirstFrame) {
                notifiedFirstFrame = true
                onFirstFrameRendered?.invoke()
            }

            val prevEglSurf = previewEglSurface
            if (prevEglSurf != null && prevEglSurf != EGL14.EGL_NO_SURFACE && previewWidth > 0 && previewHeight > 0) {
                if (EGL14.eglMakeCurrent(display, prevEglSurf, prevEglSurf, ctx)) {
                    drawFrameToViewport(
                        targetWidth = previewWidth,
                        targetHeight = previewHeight,
                        fitCenter = useFitFraming,
                        mirrorHorizontal = isFrontMirror
                    )
                    EGL14.eglSwapBuffers(display, prevEglSurf)
                }
            }

            val session = activeSession.get()
            if (session != null && session.isRecordingActive()) {
                val encEglSurf = session.encoderEglSurface
                if (encEglSurf != null && encEglSurf != EGL14.EGL_NO_SURFACE &&
                    EGL14.eglMakeCurrent(display, encEglSurf, encEglSurf, ctx)
                ) {
                    val frameNs = session.computeNextFrameTimeNs()
                    drawFrameToViewport(
                        targetWidth = session.encWidth,
                        targetHeight = session.encHeight,
                        fitCenter = useFitFraming,
                        mirrorHorizontal = isFrontMirror && mirrorFrontRecording
                    )
                    if (supportsPresentationTime) {
                        EGLExt.eglPresentationTimeANDROID(display, encEglSurf, frameNs)
                    }
                    EGL14.eglSwapBuffers(display, encEglSurf)
                    session.drainAndReport(frameNs)
                }
            }
        }
    }

    private fun drawFrameToViewport(
        targetWidth: Int,
        targetHeight: Int,
        fitCenter: Boolean,
        mirrorHorizontal: Boolean
    ) {
        GLES20.glViewport(0, 0, targetWidth, targetHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val (sx, sy) = CameraShootingSettings.computeViewportScale(
            streamWidth = streamWidth,
            streamHeight = streamHeight,
            rotationDegrees = sensorRotationDegrees,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            fitCenter = fitCenter,
            mirrorHorizontal = false
        )

        val localTexMatrix = FloatArray(16)
        System.arraycopy(stMatrix, 0, localTexMatrix, 0, 16)

        val textureRotation = CameraShootingSettings.computeTextureRotationDegrees(
            sensorRotationDegrees = sensorRotationDegrees,
            displayRotationDegrees = displayRotationDegrees,
            stMatrix = stMatrix
        )
        if (textureRotation != 0) {
            Matrix.translateM(localTexMatrix, 0, 0.5f, 0.5f, 0f)
            Matrix.rotateM(localTexMatrix, 0, textureRotation.toFloat(), 0f, 0f, 1f)
            Matrix.translateM(localTexMatrix, 0, -0.5f, -0.5f, 0f)
        }

        Matrix.setIdentityM(scaleMatrix, 0)
        Matrix.scaleM(scaleMatrix, 0, if (mirrorHorizontal) -sx else sx, sy, 1f)
        System.arraycopy(scaleMatrix, 0, mvpMatrix, 0, 16)

        GLES20.glUseProgram(shaderProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)

        quadVertices.position(0)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
        GLES20.glEnableVertexAttribArray(aPositionLoc)

        quadVertices.position(2)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)

        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, localTexMatrix, 0)
        GLES20.glUniform1i(uFilterModeLoc, activeFilterMode)
        GLES20.glUniform1f(uFilterIntensityLoc, activeFilterIntensity)
        GLES20.glUniform2f(
            uTexelSizeLoc,
            1f / streamWidth.coerceAtLeast(2).toFloat(),
            1f / streamHeight.coerceAtLeast(2).toFloat()
        )
        GLES20.glUniform1f(uSharpnessLoc, activeSharpnessAmount)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aTexCoordLoc)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
    }

    private fun ensureGlThread() {
        if (glThread == null) {
            glThread = HandlerThread("JapXCameraGlThread").apply { start() }
            glHandler = Handler(glThread!!.looper)
        }
    }

    private fun initEglIfNeededLocked() {
        val currentDisplay = eglDisplay
        if (currentDisplay != null && currentDisplay != EGL14.EGL_NO_DISPLAY) return
        val display = runCatching { EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY) }.getOrNull() ?: return
        if (display == EGL14.EGL_NO_DISPLAY) return
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return

        val eglExts = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS).orEmpty()
        val supportsRecordable = eglExts.contains("EGL_ANDROID_recordable")
        supportsPresentationTime = eglExts.contains("EGL_ANDROID_presentation_time")

        val recordableWindowPbufferAttrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )
        val previewWindowPbufferAttrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val recordableWindowOnlyAttrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )
        val windowOnlyAttrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE
        )

        val isEmulator = android.os.Build.FINGERPRINT.contains("generic") ||
            android.os.Build.MODEL.contains("google_sdk") ||
            android.os.Build.HARDWARE.contains("goldfish") ||
            android.os.Build.HARDWARE.contains("ranchu")

        val unifiedCfg = (if (supportsRecordable && !isEmulator) chooseConfig(display, recordableWindowPbufferAttrs) else null)
            ?: chooseConfig(display, previewWindowPbufferAttrs)
            ?: (if (supportsRecordable && !isEmulator) chooseConfig(display, recordableWindowOnlyAttrs) else null)
            ?: chooseConfig(display, windowOnlyAttrs)
            ?: return

        val ctx = EGL14.eglCreateContext(
            display,
            unifiedCfg,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0
        )
        if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) {
            while (EGL14.eglGetError() != EGL14.EGL_SUCCESS) { }
            return
        }

        val pbuf = runCatching {
            EGL14.eglCreatePbufferSurface(
                display,
                unifiedCfg,
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
                0
            )
        }.getOrNull()
        while (EGL14.eglGetError() != EGL14.EGL_SUCCESS) { }
        eglDisplay = display
        eglConfig = unifiedCfg
        eglContext = ctx
        dummyPbufferSurface = pbuf
    }

    private fun chooseConfig(display: EGLDisplay, attrs: IntArray): EGLConfig? {
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, numConfigs, 0)) {
            EGL14.eglGetError()
            return null
        }
        return if (numConfigs[0] > 0) configs[0] else null
    }

    private fun makeCurrentPbufferLocked() {
        val display = eglDisplay
        val pbuf = dummyPbufferSurface
        val ctx = eglContext
        if (display != null && display != EGL14.EGL_NO_DISPLAY && pbuf != null && pbuf != EGL14.EGL_NO_SURFACE && ctx != null) {
            EGL14.eglMakeCurrent(display, pbuf, pbuf, ctx)
        }
    }

    private fun ensureProgramLocked() {
        if (shaderProgram != 0) return
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        shaderProgram = program
        aPositionLoc = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoordLoc = GLES20.glGetAttribLocation(program, "aTexCoord")
        uMvpMatrixLoc = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
        uFilterModeLoc = GLES20.glGetUniformLocation(program, "uFilterMode")
        uFilterIntensityLoc = GLES20.glGetUniformLocation(program, "uFilterIntensity")
        uTexelSizeLoc = GLES20.glGetUniformLocation(program, "uTexelSize")
        uSharpnessLoc = GLES20.glGetUniformLocation(program, "uSharpness")
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun createOesTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        return texId
    }

    private fun releaseCameraInputLocked() {
        runCatching { cameraSurfaceTexture?.setOnFrameAvailableListener(null) }
        runCatching { cameraInputSurface?.release() }
        cameraInputSurface = null
        runCatching { cameraSurfaceTexture?.release() }
        cameraSurfaceTexture = null
        if (oesTextureId != 0) {
            val display = eglDisplay
            if (display != null && display != EGL14.EGL_NO_DISPLAY) {
                makeCurrentPbufferLocked()
                GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
            }
            oesTextureId = 0
        }
    }

    private fun releasePreviewSurfaceLocked() {
        val prevSurf = previewEglSurface
        val display = eglDisplay
        if (prevSurf != null && prevSurf != EGL14.EGL_NO_SURFACE && display != null && display != EGL14.EGL_NO_DISPLAY) {
            val pbuf = dummyPbufferSurface
            if (pbuf != null && pbuf != EGL14.EGL_NO_SURFACE) {
                makeCurrentPbufferLocked()
            } else {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
            }
            EGL14.eglDestroySurface(display, prevSurf)
        }
        previewEglSurface = null
        runCatching { previewSurface?.release() }
        previewSurface = null
    }

    private class ActiveEncoderSession(
        val outputFile: File,
        encWidth: Int,
        encHeight: Int,
        private val targetBitrate: Int,
        private val recordAudio: Boolean,
        private val maxDurationMs: Long,
        private val eglDisplay: EGLDisplay,
        private val eglConfig: EGLConfig,
        private val onDurationMs: (Long) -> Unit,
        private val onMaxDurationReached: () -> Unit,
        private val isAudioMutedProvider: () -> Boolean = { false }
    ) {
        var encWidth: Int = (encWidth / 2) * 2
            private set
        var encHeight: Int = (encHeight / 2) * 2
            private set

        private val isActive = AtomicBoolean(false)
        private val isStopping = AtomicBoolean(false)
        private val muxerLock = Any()

        private var videoCodec: MediaCodec? = null
        private var codecInputSurface: Surface? = null
        var encoderEglSurface: EGLSurface? = null
            private set

        private var audioCodec: MediaCodec? = null
        private var audioRecord: AudioRecord? = null
        private var audioThread: Thread? = null

        private var muxer: MediaMuxer? = null
        private var audioTrackExpected = false
        private var videoOutputFormat: MediaFormat? = null
        private var audioOutputFormat: MediaFormat? = null
        private var videoTrackIndex = -1
        private var audioTrackIndex = -1
        private var muxerStarted = false
        private var hasWrittenVideoSample = false
        private var hasWrittenAudioSample = false
        private var lastMuxedVideoPtsUs = -1L
        private var lastMuxedAudioPtsUs = -1L

        private val pendingVideoSamples = ArrayList<QueuedSample>()
        private val pendingAudioSamples = ArrayList<QueuedSample>()

        private var firstFrameNs = -1L
        private var lastFrameNs = -1L
        private var maxTriggered = false

        private data class QueuedSample(
            val data: ByteArray,
            val size: Int,
            val presentationTimeUs: Long,
            val flags: Int
        )

        fun isRecordingActive(): Boolean = isActive.get() && !isStopping.get()

        fun computeNextFrameTimeNs(): Long {
            val now = System.nanoTime()
            if (firstFrameNs < 0L) {
                firstFrameNs = now
            }
            val rel = (now - firstFrameNs).coerceAtLeast(0L)
            val monotonic = if (rel <= lastFrameNs) lastFrameNs + 1_000_000L else rel
            lastFrameNs = monotonic
            return monotonic
        }

        @Suppress("DEPRECATION")
        fun start(): Boolean {
            val candidate = findSurfaceAvcEncoder(encWidth, encHeight)
            val codecNames = buildList {
                if (candidate != null) add(candidate.name)
                add(null)
            }
            for (name in codecNames) {
                var codec: MediaCodec? = null
                var inputSurf: Surface? = null
                try {
                    codec = if (name != null) {
                        MediaCodec.createByCodecName(name)
                    } else {
                        MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                    }
                    val vCaps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                    if (vCaps != null && !vCaps.isSizeSupported(encWidth, encHeight)) {
                        val (resolvedW, resolvedH) = CameraShootingSettings.clampEncoderSizePreservingAspect(
                            desiredWidth = encWidth,
                            desiredHeight = encHeight,
                            minWidth = vCaps.supportedWidths.lower,
                            maxWidth = vCaps.supportedWidths.upper,
                            minHeight = vCaps.supportedHeights.lower,
                            maxHeight = vCaps.supportedHeights.upper,
                            widthAlignment = vCaps.widthAlignment,
                            heightAlignment = vCaps.heightAlignment,
                            isSupported = { w, h -> vCaps.isSizeSupported(w, h) }
                        )
                        encWidth = resolvedW
                        encHeight = resolvedH
                    }

                    val baseFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encWidth, encHeight).apply {
                        setInteger(
                            MediaFormat.KEY_COLOR_FORMAT,
                            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                        )
                        setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                        setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    }
                    val configuredHigh = runCatching {
                        val avcCaps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                        val highLevel = avcCaps.profileLevels
                            .filter { it.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh }
                            .maxByOrNull { it.level }
                            ?.level
                        val supportsVbr = avcCaps.encoderCapabilities?.isBitrateModeSupported(
                            MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
                        ) == true
                        val highFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encWidth, encHeight).apply {
                            setInteger(
                                MediaFormat.KEY_COLOR_FORMAT,
                                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                            )
                            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                            if (supportsVbr) {
                                setInteger(
                                    MediaFormat.KEY_BITRATE_MODE,
                                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
                                )
                            }
                            if (highLevel != null) {
                                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                                setInteger(MediaFormat.KEY_LEVEL, highLevel)
                            }
                        }
                        codec.configure(highFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        true
                    }.getOrDefault(false)

                    if (!configuredHigh) {
                        codec.reset()
                        codec.configure(baseFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    }
                    inputSurf = codec.createInputSurface()
                    val eglSurf = EGL14.eglCreateWindowSurface(
                        eglDisplay,
                        eglConfig,
                        inputSurf,
                        intArrayOf(EGL14.EGL_NONE),
                        0
                    )
                    if (eglSurf == EGL14.EGL_NO_SURFACE) {
                        throw IllegalStateException("Unable to create encoder EGL surface")
                    }
                    codec.start()

                    videoCodec = codec
                    codecInputSurface = inputSurf
                    encoderEglSurface = eglSurf
                    isActive.set(true)
                    audioTrackExpected = if (recordAudio) tryStartAudioCapture() else false
                    return true
                } catch (e: Exception) {
                    Log.w(TAG, "Surface encoder setup failed for $name: ${e.message}")
                    runCatching { inputSurf?.release() }
                    runCatching { codec?.release() }
                }
            }
            return false
        }

        fun drainAndReport(frameNs: Long) {
            drainVideoEncoderLocked(endOfStream = false)
            val elapsedMs = frameNs / 1_000_000L
            onDurationMs(elapsedMs)
            if (elapsedMs >= maxDurationMs && !maxTriggered) {
                maxTriggered = true
                onMaxDurationReached()
            }
        }

        fun detachEncoderEglSurface() {
            val surf = encoderEglSurface
            if (surf != null && surf != EGL14.EGL_NO_SURFACE && eglDisplay != EGL14.EGL_NO_DISPLAY) {
                runCatching { EGL14.eglDestroySurface(eglDisplay, surf) }
                encoderEglSurface = null
            }
        }

        fun stopAndFinalize(): Boolean {
            if (!isStopping.compareAndSet(false, true)) {
                return hasWrittenVideoSample && outputFile.exists() && outputFile.length() > 0L
            }
            isActive.set(false)

            runCatching { audioRecord?.stop() }
            runCatching { audioThread?.join(3_000L) }
            audioThread = null

            try {
                val codec = videoCodec
                if (codec != null) {
                    runCatching { codec.signalEndOfInputStream() }
                    runCatching { drainVideoEncoderLocked(endOfStream = true) }
                }
                synchronized(muxerLock) {
                    if (!muxerStarted) {
                        startMuxerIfReadyLocked(allowVideoOnly = true)
                    }
                }
            } finally {
                releaseAllResources()
            }
            return hasWrittenVideoSample && outputFile.exists() && outputFile.length() > 0L
        }

        fun cancel() {
            isActive.set(false)
            isStopping.set(true)
            runCatching { audioRecord?.stop() }
            runCatching { audioThread?.join(1_500L) }
            audioThread = null
            releaseAllResources()
            runCatching { outputFile.delete() }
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
                val bufBytes = maxOf(minBuf * 2, AUDIO_FRAME_BYTES * 4)
                val sources = intArrayOf(
                    MediaRecorder.AudioSource.CAMCORDER,
                    MediaRecorder.AudioSource.MIC
                )
                for (source in sources) {
                    val candidateRecorder = runCatching {
                        AudioRecord(source, sampleRate, channelConfig, audioFormat, bufBytes)
                    }.getOrNull()
                    if (candidateRecorder != null && candidateRecorder.state == AudioRecord.STATE_INITIALIZED) {
                        recorder = candidateRecorder
                        break
                    } else {
                        runCatching { candidateRecorder?.release() }
                    }
                }
                if (recorder == null) {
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

                val frameAccumulator = ByteArray(AUDIO_FRAME_BYTES)
                val thread = Thread({
                    var totalQueuedSamples = 0L
                    var accumulatedBytes = 0
                    val loopStartNs = System.nanoTime()
                    var lastRealAudioNs = loopStartNs

                    try {
                        while (isActive.get() && !isStopping.get()) {
                            val remaining = AUDIO_FRAME_BYTES - accumulatedBytes
                            val readBytes = recorder.read(
                                frameAccumulator,
                                accumulatedBytes,
                                remaining,
                                AudioRecord.READ_NON_BLOCKING
                            )
                            if (readBytes > 0) {
                                accumulatedBytes += readBytes
                                lastRealAudioNs = System.nanoTime()
                            } else {
                                val silentMs = (System.nanoTime() - lastRealAudioNs) / 1_000_000L
                                if (silentMs >= 60L) {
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
                                            if (isAudioMutedProvider()) {
                                                frameAccumulator.fill(0, 0, clamped)
                                            }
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
                                aacCodec.queueInputBuffer(eosIdx, 0, 0, eosPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        }
                        runCatching { drainAudioEncoderLocked(aacCodec, endOfStream = true) }
                    } catch (_: Exception) {
                    } finally {
                        runCatching { recorder.stop() }
                        runCatching { recorder.release() }
                    }
                }, "JapXStudioAudioThread")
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

        private fun drainVideoEncoderLocked(endOfStream: Boolean) {
            val activeCodec = videoCodec ?: return
            val info = MediaCodec.BufferInfo()
            var waits = 0
            while (true) {
                val outIndex = activeCodec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        waits++
                        if (waits > 40) break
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
                        val safeFlags = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME
                        if (encodedData != null && info.size > 0 &&
                            (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            synchronized(muxerLock) {
                                val activeMuxer = muxer
                                if (muxerStarted && activeMuxer != null) {
                                    info.flags = safeFlags
                                    writeVideoSampleLocked(activeMuxer, encodedData, info)
                                } else {
                                    val bytes = ByteArray(info.size)
                                    encodedData.position(info.offset)
                                    encodedData.get(bytes)
                                    pendingVideoSamples.add(
                                        QueuedSample(
                                            data = bytes,
                                            size = info.size,
                                            presentationTimeUs = info.presentationTimeUs.coerceAtLeast(0L),
                                            flags = safeFlags
                                        )
                                    )
                                    startMuxerIfReadyLocked(
                                        allowVideoOnly = pendingVideoSamples.size >= MAX_PENDING_VIDEO_SAMPLES
                                    )
                                }
                            }
                        }
                        activeCodec.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        private fun drainAudioEncoderLocked(aacCodec: MediaCodec, endOfStream: Boolean) {
            val info = MediaCodec.BufferInfo()
            var waits = 0
            while (true) {
                val outIndex = aacCodec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        waits++
                        if (waits > 25) break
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
                        val safeFlags = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME
                        if (encodedData != null && info.size > 0 &&
                            (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            synchronized(muxerLock) {
                                val activeMuxer = muxer
                                if (muxerStarted && activeMuxer != null && audioTrackIndex >= 0) {
                                    info.flags = safeFlags
                                    writeAudioSampleLocked(activeMuxer, encodedData, info)
                                } else if (audioTrackExpected && !muxerStarted) {
                                    val bytes = ByteArray(info.size)
                                    encodedData.position(info.offset)
                                    encodedData.get(bytes)
                                    pendingAudioSamples.add(
                                        QueuedSample(
                                            data = bytes,
                                            size = info.size,
                                            presentationTimeUs = info.presentationTimeUs.coerceAtLeast(0L),
                                            flags = safeFlags
                                        )
                                    )
                                    startMuxerIfReadyLocked(allowVideoOnly = false)
                                }
                            }
                        }
                        aacCodec.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        private fun startMuxerIfReadyLocked(allowVideoOnly: Boolean) {
            if (muxerStarted) return
            val vFormat = videoOutputFormat ?: return
            if (pendingVideoSamples.isEmpty()) return

            val aFormat = audioOutputFormat
            val hasAudioReady = audioTrackExpected && aFormat != null && pendingAudioSamples.isNotEmpty()
            if (audioTrackExpected && !hasAudioReady && !allowVideoOnly) return

            if (!hasAudioReady) {
                audioTrackExpected = false
                pendingAudioSamples.clear()
            }

            val createdMuxer = runCatching {
                MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply {
                    setOrientationHint(0)
                }
            }.getOrNull() ?: return

            try {
                val vIdx = createdMuxer.addTrack(vFormat)
                val aIdx = if (hasAudioReady && aFormat != null) createdMuxer.addTrack(aFormat) else -1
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

        private fun releaseAllResources() {
            detachEncoderEglSurface()
            runCatching { videoCodec?.stop() }
            runCatching { videoCodec?.release() }
            videoCodec = null

            runCatching { codecInputSurface?.release() }
            codecInputSurface = null

            runCatching { audioCodec?.stop() }
            runCatching { audioCodec?.release() }
            audioCodec = null

            audioRecord = null

            synchronized(muxerLock) {
                val activeMuxer = muxer
                if (activeMuxer != null) {
                    val ready = hasWrittenVideoSample && (audioTrackIndex < 0 || hasWrittenAudioSample)
                    if (muxerStarted && ready) {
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

        @Suppress("DEPRECATION")
        private fun findSurfaceAvcEncoder(width: Int, height: Int): MediaCodecInfo? {
            val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder && info.supportedTypes.any {
                    it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)
                }
            }.sortedBy { info ->
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    if (info.isSoftwareOnly) 1 else 0
                } else {
                    val lower = info.name.lowercase()
                    if (lower.startsWith("omx.google.") || lower.startsWith("c2.android.")) 1 else 0
                }
            }
            return encoders.firstOrNull { info ->
                runCatching {
                    val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                    val supportsSurface = MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in caps.colorFormats
                    val supportsSize = caps.videoCapabilities?.isSizeSupported(width, height) ?: true
                    supportsSurface && supportsSize
                }.getOrDefault(false)
            } ?: encoders.firstOrNull { info ->
                runCatching {
                    val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in caps.colorFormats
                }.getOrDefault(false)
            } ?: encoders.firstOrNull()
        }
    }

    companion object {
        private const val TAG = "JapXCamRecorder"
        private const val AUDIO_SAMPLE_RATE = 44_100
        private const val AUDIO_BYTES_PER_SAMPLE = 2
        private const val AUDIO_SAMPLES_PER_FRAME = 1024
        private const val AUDIO_FRAME_BYTES = AUDIO_SAMPLES_PER_FRAME * AUDIO_BYTES_PER_SAMPLE
        private const val MAX_PENDING_VIDEO_SAMPLES = 45

        private val QUAD_COORDS = floatArrayOf(
            // X, Y, U, V
            -1f, -1f, 0f, 0f,
            1f, -1f, 1f, 0f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 1f, 1f
        )

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uMvpMatrix;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = uMvpMatrix * aPosition;
                vTexCoord = (uTexMatrix * aTexCoord).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES sTexture;
            uniform int uFilterMode;
            uniform float uFilterIntensity;
            uniform vec2 uTexelSize;
            uniform float uSharpness;
            varying vec2 vTexCoord;
            void main() {
                vec3 center = texture2D(sTexture, vTexCoord).rgb;
                vec3 baseRgb = center;
                if (uSharpness > 0.01) {
                    vec3 n = texture2D(sTexture, vTexCoord + vec2(0.0, uTexelSize.y)).rgb;
                    vec3 s = texture2D(sTexture, vTexCoord - vec2(0.0, uTexelSize.y)).rgb;
                    vec3 e = texture2D(sTexture, vTexCoord + vec2(uTexelSize.x, 0.0)).rgb;
                    vec3 w = texture2D(sTexture, vTexCoord - vec2(uTexelSize.x, 0.0)).rgb;
                    vec3 blur = (n + s + e + w) * 0.25;
                    vec3 detail = clamp(center - blur, vec3(-0.20), vec3(0.20));
                    baseRgb = clamp(center + detail * uSharpness, 0.0, 1.0);
                }
                vec3 filteredRgb = baseRgb;
                if (uFilterMode == 1) {
                    // Real-time Grayscale (ITU-R BT.601 luma)
                    float luma = dot(baseRgb, vec3(0.299, 0.587, 0.114));
                    filteredRgb = vec3(luma);
                } else if (uFilterMode == 2) {
                    // Real-time Sepia warm vintage matrix
                    float sr = dot(baseRgb, vec3(0.393, 0.769, 0.189));
                    float sg = dot(baseRgb, vec3(0.349, 0.686, 0.168));
                    float sb = dot(baseRgb, vec3(0.272, 0.534, 0.131));
                    filteredRgb = clamp(vec3(sr, sg, sb), 0.0, 1.0);
                } else if (uFilterMode == 3) {
                    // Real-time High-Contrast punch
                    vec3 contrasted = clamp((baseRgb - 0.5) * 1.55 + 0.5, 0.0, 1.0);
                    float cAvg = (contrasted.r + contrasted.g + contrasted.b) / 3.0;
                    filteredRgb = clamp(mix(vec3(cAvg), contrasted, 1.15), 0.0, 1.0);
                } else if (uFilterMode == 4) {
                    // Vivid clarity boost
                    float vAvg = (baseRgb.r + baseRgb.g + baseRgb.b) / 3.0;
                    vec3 sat = mix(vec3(vAvg), baseRgb, 1.28);
                    filteredRgb = clamp((sat - 0.5) * 1.10 + 0.5, 0.0, 1.0);
                } else if (uFilterMode == 5) {
                    // JapX Gold warm grade
                    filteredRgb = clamp(
                        vec3(baseRgb.r * 1.08 + 0.03, baseRgb.g * 1.03 + 0.01, baseRgb.b * 0.90),
                        0.0,
                        1.0
                    );
                }
                float strength = clamp(uFilterIntensity, 0.0, 1.0);
                vec3 outRgb = (uFilterMode == 0) ? baseRgb : mix(baseRgb, filteredRgb, strength);
                gl_FragColor = vec4(clamp(outRgb, 0.0, 1.0), 1.0);
            }
        """
    }
}

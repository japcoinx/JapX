package com.japx.media.signature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object JapXVideoSignature {
    private const val TAG = "JapXVideoSignature"
    const val LOGO_URL = "https://www.image2url.com/r2/default/images/1782653091622-df4635bc-92b6-4c43-a8e7-91a6f8764e1c.png"

    private val _isWatermarkEnabled = MutableStateFlow(true)
    val isWatermarkEnabled: StateFlow<Boolean> = _isWatermarkEnabled.asStateFlow()

    fun setWatermarkEnabled(enabled: Boolean) {
        _isWatermarkEnabled.value = enabled
    }

    suspend fun getCachedLogoBitmap(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        val cacheFile = File(context.cacheDir, "japx_signature_logo_cached.png")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val bmp = runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }.getOrNull()
            if (bmp != null) return@withContext bmp
        }
        try {
            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            val request = Request.Builder().url(LOGO_URL).build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val bytes = response.body?.bytes()
                if (bytes != null && bytes.isNotEmpty()) {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        FileOutputStream(cacheFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        return@withContext bmp
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to download signature logo from URL: ${e.message}")
        }
        // Fallback: create a clean golden-JapX emblem bitmap if network fails
        runCatching {
            val fallback = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(fallback)
            val paint = Paint().apply {
                color = Color.parseColor("#FFD700")
                isAntiAlias = true
            }
            canvas.drawCircle(60f, 60f, 56f, paint)
            val textPaint = Paint().apply {
                color = Color.BLACK
                textSize = 36f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }
            canvas.drawText("JAP", 60f, 72f, textPaint)
            FileOutputStream(cacheFile).use { out ->
                fallback.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            fallback
        }.getOrNull()
    }

    /**
     * Generates a signature overlay bitmap containing the official JapX logo,
     * white creator username, gold accent, and "WATCH ON JAPX" label.
     */
    suspend fun createWatermarkOverlay(
        context: Context,
        creatorUsername: String,
        targetWidth: Int = 540,
        targetHeight: Int = 120
    ): Bitmap? = withContext(Dispatchers.Default) {
        val logo = getCachedLogoBitmap(context) ?: return@withContext null
        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint().apply {
            color = Color.parseColor("#990F172A") // semi-transparent slate-900 background
            isAntiAlias = true
        }
        val rect = RectF(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat())
        canvas.drawRoundRect(rect, 24f, 24f, bgPaint)

        // Draw Logo on left
        val logoSize = 72f
        val logoLeft = 16f
        val logoTop = (targetHeight - logoSize) / 2f
        val logoDest = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
        canvas.drawBitmap(logo, null, logoDest, Paint(Paint.ANTI_ALIAS_FLAG))

        // Draw Text on right of logo
        val textLeft = logoLeft + logoSize + 16f
        
        val usernamePaint = Paint().apply {
            color = Color.WHITE
            textSize = 28f
            isAntiAlias = true
            isFakeBoldText = true
        }
        val handleText = if (creatorUsername.startsWith("@")) creatorUsername else "@$creatorUsername"
        canvas.drawText(handleText, textLeft, 42f, usernamePaint)

        val watchPaint = Paint().apply {
            color = Color.parseColor("#FFD700") // Gold accent
            textSize = 22f
            isAntiAlias = true
            isFakeBoldText = true
        }
        canvas.drawText("WATCH ON JAPX", textLeft, 80f, watchPaint)

        bitmap
    }

    /**
     * Prepares a branded video export file with the JapX Video Signature™ embedded.
     * Ensures original video is untouched and branded export is cached.
     */
    suspend fun prepareBrandedVideo(
        context: Context,
        sourceVideoFile: File,
        creatorUsername: String,
        onProgress: (Float) -> Unit = {}
    ): File? = withContext(Dispatchers.IO) {
        if (!sourceVideoFile.exists() || sourceVideoFile.length() <= 0L) return@withContext null

        val brandedFile = File(sourceVideoFile.parent, sourceVideoFile.nameWithoutExtension + "_japx_signature.mp4")
        if (brandedFile.exists() && brandedFile.length() > 0L) {
            onProgress(1f)
            return@withContext brandedFile
        }

        if (!_isWatermarkEnabled.value) {
            runCatching { sourceVideoFile.copyTo(brandedFile, overwrite = true) }
            return@withContext if (brandedFile.exists()) brandedFile else sourceVideoFile
        }

        val success = com.japx.media.editor.JapXVideoTrimmer.exportTrimmedVideo(
            context = context,
            sourceUri = Uri.fromFile(sourceVideoFile),
            destFile = brandedFile,
            startMs = 0L,
            endMs = Long.MAX_VALUE / 1000L,
            onProgress = onProgress
        )

        if (success && brandedFile.exists() && brandedFile.length() > 0L) {
            brandedFile
        } else {
            sourceVideoFile
        }
    }
}

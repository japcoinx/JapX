package com.japx.media.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import com.japx.media.picker.JapXPickerMediaType
import com.japx.media.picker.MediaUriResolver
import com.japx.media.picker.rememberJapXPhotoPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

object JapXCoverStorage {

    suspend fun saveCoverBitmap(context: Context, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
        val thumbFile = File(thumbsDir, "cover_${UUID.randomUUID()}.jpg")
        FileOutputStream(thumbFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        Uri.fromFile(thumbFile).toString()
    }

    suspend fun copyCoverImageUri(context: Context, imageUri: Uri): String = withContext(Dispatchers.IO) {
        val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
        val thumbFile = File(thumbsDir, "cover_${UUID.randomUUID()}.jpg")
        val decoded = runCatching {
            context.contentResolver.openInputStream(imageUri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()

        if (decoded != null) {
            FileOutputStream(thumbFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            decoded.recycle()
            return@withContext Uri.fromFile(thumbFile).toString()
        }

        val copied = MediaUriResolver.copyToFile(context, imageUri, thumbFile)
        if (copied) Uri.fromFile(thumbFile).toString() else ""
    }
}

@Composable
fun CoverImageSelector(
    videoUri: Uri,
    durationMs: Long,
    selectedFrameBitmap: Bitmap?,
    customCoverUri: Uri?,
    onFrameBitmapSelected: (Bitmap) -> Unit,
    onCustomCoverUriSelected: (Uri?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var framePercent by remember(videoUri) { mutableFloatStateOf(5f) }

    val imagePicker = rememberJapXPhotoPicker(
        mediaType = JapXPickerMediaType.IMAGE_ONLY
    ) { pickedUri ->
        onCustomCoverUriSelected(pickedUri)
    }

    LaunchedEffect(videoUri, framePercent, customCoverUri) {
        if (customCoverUri != null || durationMs <= 0L) return@LaunchedEffect
        delay(80L)
        val timeUs = ((framePercent / 100f) * durationMs * 1000f).toLong().coerceIn(0L, durationMs * 1000L)
        val bmp = MediaUriResolver.extractFrameAtTime(context, videoUri, timeUs, maxWidth = 720, maxHeight = 1280)
        if (bmp != null) {
            onFrameBitmapSelected(bmp)
        }
    }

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
                text = "Cover Image",
                color = Slate50,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (customCoverUri != null) {
                    "Custom Photo"
                } else if (durationMs > 0L) {
                    val sec = ((framePercent / 100f) * durationMs) / 1000f
                    String.format(Locale.US, "Frame @ %.1fs", sec)
                } else {
                    "Auto Frame"
                },
                color = Gold400,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Slate900)
                    .border(1.dp, Gold500.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    customCoverUri != null -> {
                        AsyncImage(
                            model = customCoverUri,
                            contentDescription = "Selected custom cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    selectedFrameBitmap != null -> {
                        Image(
                            bitmap = selectedFrameBitmap.asImageBitmap(),
                            contentDescription = "Selected video cover frame",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        Text("Cover", color = Slate400, fontSize = 11.sp)
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (customCoverUri != null) {
                        "Using custom photo as your JapX feed cover."
                    } else {
                        "Scrub the slider to pick any video frame as your feed cover."
                    },
                    color = Slate300,
                    fontSize = 12.sp
                )

                if (customCoverUri == null && durationMs > 0L) {
                    Slider(
                        value = framePercent,
                        onValueChange = { framePercent = it },
                        valueRange = 0f..100f,
                        modifier = Modifier.testTag("cover_frame_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = Gold400,
                            activeTrackColor = Gold500,
                            inactiveTrackColor = Slate800
                        )
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { imagePicker.launchSystemPhotoPicker() },
                        border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("pick_custom_cover_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Custom Cover", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    if (customCoverUri != null) {
                        OutlinedButton(
                            onClick = { onCustomCoverUriSelected(null) },
                            border = BorderStroke(1.dp, Slate700),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate300),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Use Frame", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

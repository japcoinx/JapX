package com.japx.media.publishing

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.services.video.VideoModel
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
import com.japx.media.upload.UploadStage
import com.japx.media.upload.UploadTaskState

enum class ProcessingStepState {
    PENDING,
    ACTIVE,
    COMPLETED,
    FAILED
}

data class ProcessingStep(
    val label: String,
    val state: ProcessingStepState
)

data class MediaProcessingStatus(
    val taskId: String,
    val stage: UploadStage,
    val progressPercent: Float,
    val headline: String,
    val detail: String,
    val errorMessage: String? = null,
    val steps: List<ProcessingStep> = emptyList(),
    val publishedVideo: VideoModel? = null
)

fun UploadTaskState.toProcessingStatus(): MediaProcessingStatus {
    val stepIndex = when (stage) {
        UploadStage.IDLE -> -1
        UploadStage.PREPARING -> 0
        UploadStage.TRIMMING -> 1
        UploadStage.UPLOADING -> 2
        UploadStage.PROCESSING -> 3
        UploadStage.PUBLISHED -> 5
        UploadStage.FAILED, UploadStage.CANCELLED -> when {
            progress >= 80f -> 3
            progress >= 45f -> 2
            progress >= 15f -> 1
            else -> 0
        }
    }

    val labels = listOf(
        "Validate & Read Media",
        "Trim & Optimize Clip",
        "Encode Cover & Save Studio Copy",
        "Publish to JapX Feed"
    )

    val steps = labels.mapIndexed { idx, label ->
        val state = when {
            stage == UploadStage.PUBLISHED -> ProcessingStepState.COMPLETED
            (stage == UploadStage.FAILED || stage == UploadStage.CANCELLED) && idx == stepIndex -> ProcessingStepState.FAILED
            idx < stepIndex -> ProcessingStepState.COMPLETED
            idx == stepIndex && stage.isActive -> ProcessingStepState.ACTIVE
            else -> ProcessingStepState.PENDING
        }
        ProcessingStep(label = label, state = state)
    }

    val headline = when (stage) {
        UploadStage.IDLE -> "Ready to Publish"
        UploadStage.PREPARING -> "Preparing Studio Media..."
        UploadStage.TRIMMING -> "Applying Trim Cut..."
        UploadStage.UPLOADING -> "Saving Studio Copy..."
        UploadStage.PROCESSING -> "Publishing to Feed..."
        UploadStage.PUBLISHED -> "Live on JapX Feed"
        UploadStage.FAILED -> "Publish Failed"
        UploadStage.CANCELLED -> "Publish Cancelled"
    }

    return MediaProcessingStatus(
        taskId = taskId,
        stage = stage,
        progressPercent = progress.coerceIn(0f, 100f),
        headline = headline,
        detail = statusDetail,
        errorMessage = errorMessage,
        steps = steps,
        publishedVideo = publishedVideo
    )
}

@Composable
fun MediaProcessingStatusCard(
    status: MediaProcessingStatus,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (status.progressPercent / 100f).coerceIn(0f, 1f),
        label = "studio_publish_progress"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            when (status.stage) {
                UploadStage.PUBLISHED -> Emerald400.copy(alpha = 0.55f)
                UploadStage.FAILED -> Color(0xFFF87171).copy(alpha = 0.55f)
                else -> Gold500.copy(alpha = 0.45f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("media_processing_status_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = status.headline,
                    color = Slate50,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${status.progressPercent.toInt()}%",
                    color = if (status.stage == UploadStage.PUBLISHED) Emerald400 else Gold400,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (status.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = status.detail,
                    color = Slate400,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = when (status.stage) {
                    UploadStage.PUBLISHED -> Emerald400
                    UploadStage.FAILED -> Color(0xFFF87171)
                    else -> Gold500
                },
                trackColor = Slate800
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                status.steps.forEach { step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (step.state) {
                            ProcessingStepState.COMPLETED -> {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Emerald400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            ProcessingStepState.ACTIVE -> {
                                CircularProgressIndicator(
                                    color = Gold400,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            ProcessingStepState.FAILED -> {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFF87171),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            ProcessingStepState.PENDING -> {
                                Icon(
                                    imageVector = if (status.stage.isActive) Icons.Default.HourglassTop else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = Slate400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = step.label,
                            color = when (step.state) {
                                ProcessingStepState.COMPLETED -> Slate50
                                ProcessingStepState.ACTIVE -> Gold400
                                ProcessingStepState.FAILED -> Color(0xFFFCA5A5)
                                ProcessingStepState.PENDING -> Slate400
                            },
                            fontSize = 12.sp,
                            fontWeight = if (step.state == ProcessingStepState.ACTIVE) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            if (!status.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = status.errorMessage,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF7F1D1D).copy(alpha = 0.45f))
                        .padding(10.dp)
                )
            }

            if (status.stage.isActive) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, Slate700),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate300),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Text("Cancel Upload", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            } else if (status.stage == UploadStage.FAILED || status.stage == UploadStage.CANCELLED) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry Publish", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

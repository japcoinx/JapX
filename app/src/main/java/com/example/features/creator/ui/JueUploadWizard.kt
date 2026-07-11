package com.example.features.creator.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JueUploadWizard(modifier: Modifier = Modifier) {
    var step by remember { mutableIntStateOf(1) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var trimRange by remember { mutableStateOf(0f..100f) }
    var audioVolume by remember { mutableFloatStateOf(100f) }
    var textOverlay by remember { mutableStateOf("") }
    
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) selectedVideoUri = uri
    }

    Column(modifier = modifier.fillMaxSize().background(Slate950)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Upload Content", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        
        Box(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (selectedVideoUri == null) {
                    Button(
                        onClick = { galleryLauncher.launch("video/*") },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate900)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.CloudUpload, contentDescription = "Upload", modifier = Modifier.size(48.dp), tint = Gold400)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Tap to Browse", color = Slate300)
                        }
                    }
                } else {
                    VideoEditorComponent(
                        selectedVideoUri = selectedVideoUri,
                        onRemove = { selectedVideoUri = null },
                        trimRange = trimRange,
                        onTrimRangeChange = { trimRange = it },
                        audioVolume = audioVolume,
                        onAudioVolumeChange = { audioVolume = it },
                        textOverlay = textOverlay,
                        onTextOverlayChange = { textOverlay = it }
                    )
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    val coroutineScope = rememberCoroutineScope()
                    var isUploading by remember { mutableStateOf(false) }
                    var musicCopyrightAccepted by remember { mutableStateOf(false) }
                    var uploadJobId by remember { mutableStateOf<String?>(null) }
                    val engine = remember { com.example.services.backend.SocialMediaEngine() }
                    val jobs by engine.uploadJobs.collectAsState()
                    val currentJob = jobs.find { it.jobId == uploadJobId }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(currentJob?.status) {
        if (currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED) {
            android.widget.Toast.makeText(context, "Upload published successfully!", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

                    if (currentJob != null) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                            Text("Status: \${currentJob.status}", color = Slate50, fontSize = 16.sp)
                            LinearProgressIndicator(
                                progress = { currentJob.progress / 100f },
                                modifier = Modifier.fillMaxWidth().height(8.dp).padding(vertical = 8.dp),
                                color = Gold500,
                                trackColor = Slate800,
                            )
                            Text("\${currentJob.progress.toInt()}%", color = Slate300, fontSize = 14.sp)
                        }
                    }
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable { musicCopyrightAccepted = !musicCopyrightAccepted }
                    ) {
                        Checkbox(
                            checked = musicCopyrightAccepted,
                            onCheckedChange = { musicCopyrightAccepted = it },
                            colors = CheckboxDefaults.colors(checkedColor = Gold500, uncheckedColor = Slate500)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("I accept the music \uD83C\uDFB6 copyrights \u00A9\uFE0F", color = Slate300, fontSize = 14.sp)
                    }

                    Button(
                        onClick = {
                            isUploading = true
                            coroutineScope.launch {
                                uploadJobId = engine.uploadVideo(
                                    videoUri = selectedVideoUri.toString(),
                                    title = "My Video",
                                    description = textOverlay,
                                    authorId = "current_user"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                        enabled = (!isUploading || currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED) && musicCopyrightAccepted
                    ) {
                        Text(if (currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED) "Uploaded Successfully!" else "Upload & Publish", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
fun VideoEditorComponent(
    selectedVideoUri: Uri?,
    onRemove: () -> Unit,
    trimRange: ClosedFloatingPointRange<Float>,
    onTrimRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    audioVolume: Float,
    onAudioVolumeChange: (Float) -> Unit,
    textOverlay: String,
    onTextOverlayChange: (String) -> Unit
) {
    Column {
        Box(
            modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Slate900),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayCircleOutline, contentDescription = "Video", tint = Gold500, modifier = Modifier.size(64.dp))
            if (textOverlay.isNotEmpty()) {
                Text(
                    text = textOverlay,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).background(Color.Black.copy(alpha=0.5f), RoundedCornerShape(8.dp)).padding(horizontal=12.dp, vertical=4.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White)
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Video Editor", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Trim Video (\${trimRange.start.toInt()}% - \${trimRange.endInclusive.toInt()}%)", color = Slate300, fontSize = 14.sp)
                RangeSlider(
                    value = trimRange,
                    onValueChange = onTrimRangeChange,
                    valueRange = 0f..100f
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Audio Volume (\${audioVolume.toInt()}%)", color = Slate300, fontSize = 14.sp)
                Slider(
                    value = audioVolume,
                    onValueChange = onAudioVolumeChange,
                    valueRange = 0f..200f
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Text Overlay", color = Slate300, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = textOverlay,
                    onValueChange = onTextOverlayChange,
                    placeholder = { Text("Add text to video", color = Slate500) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Slate950,
                        unfocusedContainerColor = Slate950,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate800,
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}

package com.example.features.mediastudio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import com.japx.media.camera.CameraPreview
import kotlinx.coroutines.launch

/**
 * JapX Media Studio V2.
 *
 * - Media selection (Photo Picker / SAF OpenMultipleDocuments) is intentionally independent from camera permission.
 * - Camera capture runs the GPU OpenGL shader pipeline (Natural, Grayscale, Sepia, High Contrast, Vivid, JapX Gold)
 *   avoiding YUV chroma corruption and hardware EncoderProfiles crashes while saving directly to MediaStore.
 * - Publishing requires a real HTTP 2xx response from VibelyVideoPublisher; no fake/simulated completions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JapXMediaStudioScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onPublish: ((List<Uri>) -> Unit)? = null,
    onEditVideo: ((Uri) -> Unit)? = null,
    onPublishedSuccess: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selected by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var cameraVisible by remember { mutableStateOf(false) }
    var cameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    val cloudSession by JapXCloudSessionStore.sessionFlow.collectAsStateWithLifecycle()
    val savedBaseUrl by JapXCloudSessionStore.apiBaseUrlFlow.collectAsStateWithLifecycle()

    var showEndpointConfig by remember { mutableStateOf(false) }
    var apiBaseUrlInput by remember(savedBaseUrl) { mutableStateOf(savedBaseUrl) }
    var emailInput by remember(cloudSession?.email) { mutableStateOf(cloudSession?.email.orEmpty()) }
    var passwordInput by remember { mutableStateOf("") }
    var sessionTokenInput by remember { mutableStateOf("") }
    var authBusy by remember { mutableStateOf(false) }
    var serverHealthLabel by remember { mutableStateOf<String?>(null) }

    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableIntStateOf(0) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    var publishedId by remember { mutableStateOf<String?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selected = (selected + uris).distinct()
            infoMessage = "${uris.size} item(s) added from Gallery"
            uploadError = null
            publishedId = null
        }
    }

    val filesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            selected = (selected + uris).distinct()
            infoMessage = "${uris.size} file(s) added"
            uploadError = null
            publishedId = null
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraPermission = granted
        if (granted) {
            cameraVisible = true
        } else {
            infoMessage = "Camera permission is required to record. Gallery and Files still work."
        }
    }

    if (cameraVisible) {
        CameraPreview(
            onVideoRecorded = { recordedUri ->
                selected = (selected + recordedUri).distinct()
                cameraVisible = false
                infoMessage = "GPU Studio recording saved to your device and added to this draft."
                uploadError = null
                publishedId = null
            },
            onClose = { cameraVisible = false },
            modifier = modifier
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Slate950,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("JapX Media Studio", color = Slate50, fontWeight = FontWeight.Bold)
                        Text("Camera • Gallery • Vibely Upload", color = Gold400, fontSize = 11.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("media_studio_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Slate50
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showEndpointConfig = !showEndpointConfig },
                        modifier = Modifier.testTag("media_studio_config_toggle")
                    ) {
                        val hasSession = cloudSession != null || sessionTokenInput.isNotBlank()
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "JapX Cloud account and endpoint settings",
                            tint = if (apiBaseUrlInput.isNotBlank() && hasSession) Emerald400 else Gold400
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                Text(
                    text = "Create with real-time GPU camera filters or pick photos and videos already on your phone.",
                    color = Slate300,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioAction(
                        label = "Camera",
                        icon = Icons.Default.Videocam,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_studio_camera_button")
                    ) {
                        if (cameraPermission) {
                            cameraVisible = true
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }

                    StudioAction(
                        label = "Gallery",
                        icon = Icons.Default.PhotoLibrary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_studio_gallery_button")
                    ) {
                        galleryPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }

                    StudioAction(
                        label = "Files",
                        icon = Icons.Default.FolderOpen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_studio_files_button")
                    ) {
                        filesPicker.launch(
                            arrayOf("image/*", "video/mp4", "video/webm", "video/quicktime")
                        )
                    }
                }
            }

            if (showEndpointConfig) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Slate800)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AWS Cloud Connection", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = when {
                                        cloudSession != null -> "Signed in: ${cloudSession!!.authorLabel}"
                                        apiBaseUrlInput.isNotBlank() -> "AWS URL set"
                                        else -> "Offline"
                                    },
                                    color = if (cloudSession != null) Emerald400 else Gold400,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            OutlinedTextField(
                                value = apiBaseUrlInput,
                                onValueChange = { apiBaseUrlInput = it },
                                label = { Text("AWS API Gateway / ALB URL") },
                                placeholder = { Text("https://r6j71u7crc.execute-api.us-east-1.amazonaws.com", color = Slate500) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Slate950,
                                    unfocusedContainerColor = Slate950,
                                    focusedBorderColor = Gold500,
                                    unfocusedBorderColor = Slate800,
                                    focusedTextColor = Slate50,
                                    unfocusedTextColor = Slate50
                                )
                            )
                            Text(
                                text = "Region: ${JapXCloudSessionStore.awsRegion()} • ${JapXCloudSessionStore.apiGatewayArn()} • Aurora DSQL ready. Custom domain api.japx.app can be swapped here later.",
                                color = Slate400,
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            authBusy = true
                                            val health = JapXCloudApiClient.checkHealth(apiBaseUrlInput)
                                            serverHealthLabel = health.fold(
                                                onSuccess = { "Connected (${it.status})" },
                                                onFailure = { it.message ?: "Unreachable" }
                                            )
                                            authBusy = false
                                        }
                                    },
                                    enabled = !authBusy && apiBaseUrlInput.isNotBlank()
                                ) {
                                    Text("Connect & Test", color = Gold400, fontSize = 12.sp)
                                }
                                if (serverHealthLabel != null) {
                                    Text(
                                        text = serverHealthLabel!!,
                                        color = Slate300,
                                        fontSize = 11.sp,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }
                            }
                            if (cloudSession == null) {
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Account Email") },
                                    placeholder = { Text("you@japx.app", color = Slate500) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Slate950,
                                        unfocusedContainerColor = Slate950,
                                        focusedBorderColor = Gold500,
                                        unfocusedBorderColor = Slate800,
                                        focusedTextColor = Slate50,
                                        unfocusedTextColor = Slate50
                                    )
                                )
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Slate950,
                                        unfocusedContainerColor = Slate950,
                                        focusedBorderColor = Gold500,
                                        unfocusedBorderColor = Slate800,
                                        focusedTextColor = Slate50,
                                        unfocusedTextColor = Slate50
                                    )
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            coroutineScope.launch {
                                                authBusy = true
                                                uploadError = null
                                                val res = JapXCloudApiClient.signIn(emailInput, passwordInput, apiBaseUrlInput)
                                                res.onSuccess {
                                                    passwordInput = ""
                                                    infoMessage = "Signed in as ${it.authorLabel}"
                                                }.onFailure {
                                                    uploadError = it.message ?: "Sign-in failed."
                                                }
                                                authBusy = false
                                            }
                                        },
                                        enabled = !authBusy && emailInput.isNotBlank() && passwordInput.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (authBusy) "Signing in..." else "Sign In", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val manual = sessionTokenInput.trim()
                                            if (manual.isNotBlank()) {
                                                runCatching {
                                                    JapXCloudSessionStore.saveSession(
                                                        token = manual,
                                                        email = emailInput,
                                                        apiBaseUrl = apiBaseUrlInput
                                                    )
                                                    sessionTokenInput = ""
                                                    infoMessage = "Encrypted session token saved."
                                                }.onFailure { uploadError = it.message }
                                            }
                                        },
                                        enabled = !authBusy && sessionTokenInput.isNotBlank()
                                    ) {
                                        Text("Use Token", color = Gold400, fontSize = 12.sp)
                                    }
                                }
                                OutlinedTextField(
                                    value = sessionTokenInput,
                                    onValueChange = { sessionTokenInput = it },
                                    label = { Text("Or Bearer Token (optional)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Slate950,
                                        unfocusedContainerColor = Slate950,
                                        focusedBorderColor = Gold500,
                                        unfocusedBorderColor = Slate800,
                                        focusedTextColor = Slate50,
                                        unfocusedTextColor = Slate50
                                    )
                                )
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        JapXCloudSessionStore.clearSession()
                                        infoMessage = "Signed out of JapX Cloud."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Sign Out (${cloudSession!!.email.ifBlank { cloudSession!!.authorLabel }})", color = Gold400)
                                }
                            }
                            Text(
                                text = "Tokens are encrypted on-device with Android Keystore and attached only to your configured JapX API host.",
                                color = Slate400,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Selected media (${selected.size})",
                    color = Slate50,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (selected.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Slate900)
                            .border(1.dp, Slate800, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No media selected yet", color = Slate300)
                    }
                }
            } else {
                items(selected, key = { it.toString() }) { uri ->
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    val isVideo = mime.startsWith("video/") ||
                        uri.toString().endsWith(".mp4", ignoreCase = true) ||
                        uri.toString().endsWith(".mov", ignoreCase = true) ||
                        uri.toString().endsWith(".webm", ignoreCase = true)

                    SelectedMediaRow(
                        uri = uri,
                        isVideo = isVideo,
                        onEdit = if (isVideo && onEditVideo != null) {
                            { onEditVideo(uri) }
                        } else null,
                        onRemove = {
                            selected = selected.filterNot { it == uri }
                            uploadError = null
                        }
                    )
                }
            }

            if (infoMessage != null) {
                item {
                    Text(
                        text = infoMessage!!,
                        color = Gold400,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (selected.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Slate800)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Post Details", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("Title (required for Vibely)") },
                                placeholder = { Text("Enter a crisp title for your post", color = Slate500) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_studio_title_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Slate950,
                                    unfocusedContainerColor = Slate950,
                                    focusedBorderColor = Gold500,
                                    unfocusedBorderColor = Slate800,
                                    focusedTextColor = Slate50,
                                    unfocusedTextColor = Slate50
                                )
                            )
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text("Description & Hashtags") },
                                placeholder = { Text("Add context or #JapX tags", color = Slate500) },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_studio_description_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Slate950,
                                    unfocusedContainerColor = Slate950,
                                    focusedBorderColor = Gold500,
                                    unfocusedBorderColor = Slate800,
                                    focusedTextColor = Slate50,
                                    unfocusedTextColor = Slate50
                                )
                            )
                        }
                    }
                }
            }

            if (isUploading) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Slate900)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Uploading via Vibely Presign...", color = Slate50, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("$uploadProgress%", color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(
                            progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Gold500,
                            trackColor = Slate800
                        )
                    }
                }
            }

            if (uploadError != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF7F1D1D).copy(alpha = 0.55f))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFCA5A5))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(uploadError!!, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                }
            }

            if (publishedId != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Emerald600.copy(alpha = 0.2f))
                            .border(1.dp, Emerald400.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald400)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Published cleanly to Vibely (ID: $publishedId)",
                            color = Slate50,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        if (onPublish != null) {
                            onPublish(selected)
                            return@Button
                        }
                        uploadError = null
                        publishedId = null
                        val firstUri = selected.firstOrNull() ?: return@Button
                        val allImages = selected.all { uri ->
                            context.contentResolver.getType(uri).orEmpty().startsWith("image/")
                        }
                        coroutineScope.launch {
                            isUploading = true
                            uploadProgress = 0
                            try {
                                val activeToken = sessionTokenInput.trim().ifBlank {
                                    JapXCloudSessionStore.currentToken()
                                }
                                val publisher = VibelyVideoPublisher(
                                    context = context,
                                    apiBaseUrl = apiBaseUrlInput,
                                    accessToken = { activeToken }
                                )
                                val result = if (allImages) {
                                    publisher.publishPhotoPost(
                                        uris = selected,
                                        title = title,
                                        description = description,
                                        onProgress = { uploadProgress = it }
                                    )
                                } else {
                                    publisher.publishVideo(
                                        uri = firstUri,
                                        title = title,
                                        description = description,
                                        onProgress = { uploadProgress = it }
                                    )
                                }
                                publishedId = result.publicId ?: "live"
                                infoMessage = "Upload & server create-post succeeded!"
                                onPublishedSuccess?.invoke()
                            } catch (e: Exception) {
                                uploadError = e.message ?: "Upload failed."
                                if (apiBaseUrlInput.isBlank() || (sessionTokenInput.isBlank() && !JapXCloudSessionStore.isSignedIn())) {
                                    showEndpointConfig = true
                                }
                            } finally {
                                isUploading = false
                            }
                        }
                    },
                    enabled = selected.isNotEmpty() && !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("media_studio_continue_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold500,
                        contentColor = Slate950
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUploading) "Uploading..." else "Continue to upload",
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Publishing is completed only after authenticated upload and server-side processing succeed.",
                    color = Slate400,
                    style = MaterialTheme.typography.labelSmall
                )

                val firstVideo = selected.firstOrNull { uri ->
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    mime.startsWith("video/") || uri.toString().endsWith(".mp4", ignoreCase = true)
                }
                if (firstVideo != null && onEditVideo != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onEditVideo(firstVideo) },
                        border = BorderStroke(1.dp, Gold500.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("media_studio_edit_trim_button")
                    ) {
                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Trim, Cover & Publish to Local Feed", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(76.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Slate700),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Slate900,
            contentColor = Slate50
        ),
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = Gold400)
            Spacer(modifier = Modifier.height(4.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SelectedMediaRow(
    uri: Uri,
    isVideo: Boolean,
    onEdit: (() -> Unit)?,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val name = remember(uri) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else uri.lastPathSegment }
        }.getOrNull() ?: uri.lastPathSegment ?: "Selected media"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Slate900)
            .border(1.dp, Slate800, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Slate950),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = if (isVideo) Icons.Default.PermMedia else Icons.Default.Image,
                contentDescription = null,
                tint = Gold400.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = Slate50,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                color = Slate800,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = if (isVideo) "Video" else "Photo",
                    color = Gold400,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (onEdit != null) {
            TextButton(onClick = onEdit) {
                Text("Edit", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Close, contentDescription = "Remove", tint = Slate300)
        }
    }
}

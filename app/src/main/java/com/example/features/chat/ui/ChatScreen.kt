package com.example.features.chat.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocalActivity
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.blur
import com.example.ui.theme.*
import com.example.core.data.MessageEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import android.net.Uri
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

data class Message(
    val id: String,
    val text: String,
    val isFromMe: Boolean,
    val timestamp: String,
    val isEncrypted: Boolean = true,
    val isVoiceNote: Boolean = false,
    val voiceNoteDuration: String = "",
    val status: MessageStatus = MessageStatus.SENT,
    val tipAmount: Int = 0,
    val isPrivateMedia: Boolean = false,
    val mediaPrice: Int = 0,
    val mediaUrl: String = ""
)

enum class MessageStatus {
    SENT, DELIVERED, READ
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    contactName: String = "Alice (Encrypted)",
    viewModel: ChatViewModel,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState()
    val isBlocked = blockedUsers.contains(contactName)
    val prefs = remember { context.getSharedPreferences("drafts", Context.MODE_PRIVATE) }
    
    val messageEntities by remember(contactName) { viewModel.getMessages(contactName) }.collectAsState()
    val dateFormat = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    
    var isRecording by remember { mutableStateOf(false) }
    var recordingDuration by remember { mutableStateOf(0) }
    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000)
            recordingDuration++
        }
    }
    var messageText by remember { 
        mutableStateOf(prefs.getString("draft_\$contactName", "") ?: "")
    }

    val unlockedMessageIds = remember { mutableStateListOf<String>() }
    var unlockTargetMessage by remember { mutableStateOf<Message?>(null) }

    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showTipDialog by remember { mutableStateOf(false) }
    var showMediaDialog by remember { mutableStateOf(false) }
    var selectedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val onPickedAttachmentUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val persisted = com.example.core.data.MediaAccessHelper.persistMediaUriToInternal(context, uri)
                selectedMediaUri = persisted?.let { Uri.parse(it) } ?: uri
                showMediaDialog = true
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onPickedAttachmentUri
    )

    val googlePhotosLauncher = rememberLauncherForActivityResult(
        contract = com.example.core.data.PickGooglePhotosContract("image/*"),
        onResult = onPickedAttachmentUri
    )

    val galleryMediaLauncher = rememberLauncherForActivityResult(
        contract = com.example.core.data.PickGalleryMediaContract("image/*"),
        onResult = onPickedAttachmentUri
    )

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val target = pendingCameraPhotoUri
            if (success && target != null) {
                onPickedAttachmentUri(target)
            }
        }
    )

    val launchCameraCapture: () -> Unit = {
        runCatching {
            val uri = com.example.core.data.MediaAccessHelper.createTempCameraPhotoUri(context)
            pendingCameraPhotoUri = uri
            takePhotoLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Unable to open device camera", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                launchCameraCapture()
            } else {
                Toast.makeText(context, "Camera permission is required to capture media", Toast.LENGTH_SHORT).show()
            }
        }
    )

    DisposableEffect(Unit) {
        onDispose {
            prefs.edit().putString("draft_\$contactName", messageText).apply()
        }
    }

    var showSecuritySheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val isVerifiedContact = remember(contactName) { viewModel.isContactVerified(context, contactName) }
    var contactVerifiedState by remember { mutableStateOf(isVerifiedContact) }

    val cleanName = if (contactName.startsWith("@")) contactName else "@$contactName"
    val avatarUrl = when {
        cleanName.contains("satoshi", true) -> "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=500&q=80"
        cleanName.contains("crypto", true) -> "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=500&q=80"
        cleanName.contains("solana", true) -> "https://images.unsplash.com/photo-1570295999919-56ceb5ecca61?w=500&q=80"
        cleanName.contains("vitalik", true) -> "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=500&q=80"
        else -> "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSecuritySheet = true }
                    ) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = cleanName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(1.dp, Slate700, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(cleanName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Slate50, maxLines = 1)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Verified Creator",
                                    tint = Gold400,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = "Encrypted", tint = Emerald400, modifier = Modifier.size(11.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    if (contactVerifiedState) "E2EE v2 • Verified" else "E2EE v2 (Tap to verify)",
                                    fontSize = 11.sp,
                                    color = if (contactVerifiedState) Emerald400 else Slate400
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Slate50)
                    }
                },
                actions = {
                    IconButton(onClick = { showSecuritySheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Security Verification",
                            tint = if (contactVerifiedState) Emerald400 else Gold400
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate900
                )
            )
        },
        containerColor = Slate950,
        bottomBar = {
            if (isBlocked) {
                Surface(color = Slate900, tonalElevation = 2.dp) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
                        Text("You have blocked this user.", color = com.example.ui.theme.Slate400)
                    }
                }
            } else {
                Surface(
                    color = Slate900,
                    tonalElevation = 2.dp
                ) {
                    Column {
                        if (showAttachmentMenu) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable { showTipDialog = true; showAttachmentMenu = false }
                                        .testTag("chat_attach_tip")
                                ) {
                                    Box(modifier = Modifier.size(48.dp).background(Slate800, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Favorite, contentDescription = "Tip", tint = Gold400)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Send Tip", color = Slate50, fontSize = 11.sp)
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable {
                                            showAttachmentMenu = false
                                            val hasCam = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasCam) {
                                                launchCameraCapture()
                                            } else {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                        }
                                        .testTag("chat_attach_camera")
                                ) {
                                    Box(modifier = Modifier.size(48.dp).background(Slate800, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = "Camera", tint = Gold400)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Camera", color = Slate50, fontSize = 11.sp)
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable {
                                            showAttachmentMenu = false
                                            try {
                                                if (com.example.core.data.MediaAccessHelper.isGooglePhotosInstalled(context)) {
                                                    googlePhotosLauncher.launch(Unit)
                                                } else {
                                                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                                }
                                            } catch (_: Exception) {
                                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            }
                                        }
                                        .testTag("chat_attach_google_photos")
                                ) {
                                    Box(modifier = Modifier.size(48.dp).background(Slate800, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Google Photos", tint = Emerald400)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Google Photos", color = Slate50, fontSize = 11.sp)
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable {
                                            showAttachmentMenu = false
                                            try {
                                                galleryMediaLauncher.launch(Unit)
                                            } catch (_: Exception) {
                                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                            }
                                        }
                                        .testTag("chat_attach_gallery")
                                ) {
                                    Box(modifier = Modifier.size(48.dp).background(Slate800, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = "Gallery", tint = Gold400)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Gallery", color = Slate50, fontSize = 11.sp)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .navigationBarsPadding().imePadding(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showAttachmentMenu = !showAttachmentMenu }) {
                                Icon(Icons.Default.Add, contentDescription = "Attach", tint = Slate400)
                            }
                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { messageText = it },
                                modifier = Modifier.weight(1f),
                                placeholder = {
                                    if (isRecording) {
                                        val mins = recordingDuration / 60
                                        val secs = recordingDuration % 60
                                        Text("Recording... %d:%02d".format(mins, secs), color = Emerald400)
                                    } else {
                                        Text("Encrypted DM...", color = Slate400)
                                    }
                                },
                                enabled = !isRecording,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Gold400,
                                    unfocusedBorderColor = Slate700,
                                    focusedTextColor = Slate50,
                                    unfocusedTextColor = Slate50
                                ),
                                shape = RoundedCornerShape(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val isMic = messageText.isBlank()
                            val scale by animateFloatAsState(if (isRecording) 1.2f else 1f)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .scale(scale)
                                    .background(if (isRecording) Emerald500 else Gold600, CircleShape)
                                    .pointerInput(isMic) {
                                        if (isMic) {
                                            detectTapGestures(
                                                onPress = {
                                                    isRecording = true
                                                    recordingDuration = 0
                                                    tryAwaitRelease()
                                                    isRecording = false
                                                    if (recordingDuration > 0) {
                                                        val mins = recordingDuration / 60
                                                        val secs = recordingDuration % 60
                                                        viewModel.sendMessage(contactName, "[VOICE_NOTE] %d:%02d".format(mins, secs), true)
                                                    }
                                                    recordingDuration = 0
                                                }
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isMic) {
                                    Icon(Icons.Default.Mic, contentDescription = "Record", tint = Slate50)
                                } else {
                                    IconButton(onClick = {
                                        viewModel.sendMessage(contactName, messageText, true)
                                        messageText = ""
                                    }) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Slate50)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messageEntities) { entity ->
                val status = when (entity.status) {
                    "DELIVERED" -> MessageStatus.DELIVERED
                    "READ" -> MessageStatus.READ
                    else -> MessageStatus.SENT
                }
                val isVoice = entity.text.startsWith("[VOICE_NOTE]")
                val text = if (isVoice) "" else entity.text
                val duration = if (isVoice) entity.text.removePrefix("[VOICE_NOTE]").trim() else ""
                val msg = Message(
                    id = entity.id.toString(),
                    text = text,
                    isFromMe = entity.isFromMe,
                    timestamp = dateFormat.format(Date(entity.timestamp)),
                    status = status,
                    isVoiceNote = isVoice,
                    voiceNoteDuration = duration,
                    tipAmount = entity.tipAmount,
                    isPrivateMedia = entity.isPrivateMedia,
                    mediaPrice = entity.mediaPrice,
                    mediaUrl = entity.mediaUrl
                )
                MessageBubble(
                    message = msg,
                    isUnlocked = unlockedMessageIds.contains(msg.id),
                    onUnlockClick = { unlockTargetMessage = msg }
                )
            }
        }
    }

    if (showTipDialog) {
        var amount by remember { mutableStateOf("50") }
        AlertDialog(
            onDismissRequest = { showTipDialog = false },
            title = { Text("Send a Tip 😍", color = Slate50) },
            text = { 
                Column {
                    Text("Send \$JAP to get their attention!", color = Slate300)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount (\$JAP)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold400,
                            unfocusedBorderColor = Slate700,
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50
                        )
                    )
                }
            },
            confirmButton = {
                Button(onClick = { 
                    viewModel.sendMessage(contactName, "Sent a tip!", true, tipAmount = amount.toIntOrNull() ?: 50)
                    showTipDialog = false 
                }, colors = ButtonDefaults.buttonColors(containerColor = Gold600)) {
                    Text("Send", color = Slate50)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTipDialog = false }) {
                    Text("Cancel", color = Slate400)
                }
            },
            containerColor = Slate900,
            titleContentColor = Slate50,
            textContentColor = Slate300
        )
    }

    if (showMediaDialog) {
        var price by remember { mutableStateOf("100") }
        AlertDialog(
            onDismissRequest = { 
                showMediaDialog = false 
                selectedMediaUri = null
            },
            title = { Text("Sell Private Media 🔒", color = Slate50) },
            text = { 
                Column {
                    if (selectedMediaUri != null) {
                        AsyncImage(
                            model = selectedMediaUri,
                            contentDescription = "Selected Media",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                    Text("Set a price for your private picture/video.", color = Slate300)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it },
                        label = { Text("Price (\$JAP)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Gold400,
                            unfocusedBorderColor = Slate700,
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50
                        )
                    )
                }
            },
            confirmButton = {
                Button(onClick = { 
                    viewModel.sendMessage(contactName, "Sent private media", true, isPrivateMedia = true, mediaPrice = price.toIntOrNull() ?: 100, mediaUrl = selectedMediaUri?.toString() ?: "")
                    showMediaDialog = false 
                    selectedMediaUri = null
                }, colors = ButtonDefaults.buttonColors(containerColor = Gold600)) {
                    Text("Send", color = Slate50)
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    showMediaDialog = false 
                    selectedMediaUri = null
                }) {
                    Text("Cancel", color = Slate400)
                }
            },
            containerColor = Slate900,
            titleContentColor = Slate50,
            textContentColor = Slate300
        )
    }

    if (unlockTargetMessage != null) {
        val target = unlockTargetMessage!!
        AlertDialog(
            onDismissRequest = { unlockTargetMessage = null },
            title = { Text("Unlock Private Media 🔒", color = Slate50) },
            text = { 
                Text("Are you sure you want to spend ${target.mediaPrice} \$JAP to unlock this private media?", color = Slate300)
            },
            confirmButton = {
                Button(onClick = { 
                    unlockedMessageIds.add(target.id)
                    unlockTargetMessage = null
                }, colors = ButtonDefaults.buttonColors(containerColor = Gold600)) {
                    Text("Unlock (${target.mediaPrice} \$JAP)", color = Slate50)
                }
            },
            dismissButton = {
                TextButton(onClick = { unlockTargetMessage = null }) {
                    Text("Cancel", color = Slate400)
                }
            },
            containerColor = Slate900,
            titleContentColor = Slate50,
            textContentColor = Slate300
        )
    }

    if (showSecuritySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val safetyNumber = remember(contactName) { viewModel.getSafetyNumber(context, contactName) }
        val qrBitmap = remember(safetyNumber) {
            com.example.features.wallet.ui.QrCodeHelper.generateQrBitmap("japx-e2ee:v2:$cleanName:$safetyNumber", 380)
        }

        ModalBottomSheet(
            onDismissRequest = { showSecuritySheet = false },
            sheetState = sheetState,
            containerColor = Slate900,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = Emerald400, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("End-to-End Encryption Security", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Slate50)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Verify that this DM with $cleanName is cryptographically secure and protected against interception.",
                    color = Slate400,
                    fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = qrBitmap,
                            contentDescription = "Safety Number QR Code",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Safety Number", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = Slate950,
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
                ) {
                    Text(
                        text = safetyNumber,
                        color = Slate200,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate800)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mark Contact as Verified", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Confirm you matched safety numbers or scanned QR code", color = Slate400, fontSize = 11.sp)
                    }
                    Switch(
                        checked = contactVerifiedState,
                        onCheckedChange = { checked ->
                            contactVerifiedState = checked
                            viewModel.setContactVerified(context, contactName, checked)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Slate950,
                            checkedTrackColor = Emerald400,
                            uncheckedThumbColor = Slate400,
                            uncheckedTrackColor = Slate700
                        )
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    color = Slate950,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate800),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Cryptographic Details", color = Slate400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("• Protocol: JAPX-E2EE-V2 with Double Ratchet", color = Slate300, fontSize = 11.sp)
                        Text("• Key Agreement: ECDH NIST P-256 (secp256r1)", color = Slate300, fontSize = 11.sp)
                        Text("• Symmetric Cipher: AES-256-GCM (128-bit authentication tag)", color = Slate300, fontSize = 11.sp)
                        Text("• Forward Secrecy: Monotonic HMAC-SHA256 KDF Ratchet", color = Slate300, fontSize = 11.sp)
                        Text("• Keystore: Protected by AndroidKeyStore", color = Slate300, fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { showSecuritySheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: Message,
    isUnlocked: Boolean = false,
    onUnlockClick: () -> Unit = {}
) {
    var showReactions by remember { mutableStateOf(false) }
    var selectedReaction by remember { mutableStateOf<String?>(null) }
    val alignment = if (message.isFromMe) Alignment.CenterEnd else Alignment.CenterStart
    val backgroundColor = if (message.isFromMe) Gold600 else Slate800
    val shape = if (message.isFromMe) {
        RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
    } else {
        RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(horizontalAlignment = if (message.isFromMe) Alignment.End else Alignment.Start) {
            if (showReactions) {
                Row(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .background(Slate900, RoundedCornerShape(16.dp))
                        .border(1.dp, Slate700, RoundedCornerShape(16.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("❤️", "👍", "🔥", "🚀", "😍").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .clickable {
                                    selectedReaction = if (selectedReaction == emoji) null else emoji
                                    showReactions = false
                                }
                                .padding(2.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(backgroundColor, shape)
                    .clickable { showReactions = !showReactions }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (message.tipAmount > 0) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("💖 Sent ${message.tipAmount} \$JAP", color = Slate50, fontWeight = FontWeight.Bold)
                    }
                } else if (message.isPrivateMedia) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isUnlocked) {
                            Box {
                                val urlToUse = if (message.mediaUrl.isNotEmpty()) message.mediaUrl else "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=500&q=80"
                                AsyncImage(
                                    model = urlToUse,
                                    contentDescription = "Unlocked Media",
                                    modifier = Modifier.fillMaxWidth(0.6f).height(150.dp).clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Unlocked", color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        } else {
                            Box(modifier = Modifier.fillMaxWidth(0.6f).height(150.dp).clip(RoundedCornerShape(8.dp))) {
                                val urlToUse = if (message.mediaUrl.isNotEmpty()) message.mediaUrl else "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=500&q=80"
                                AsyncImage(
                                    model = urlToUse,
                                    contentDescription = "Locked Media",
                                    modifier = Modifier.fillMaxSize().blur(16.dp),
                                    contentScale = ContentScale.Crop
                                )
                                Box(modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha=0.6f)))
                                
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = "Locked", tint = Slate50, modifier = Modifier.size(32.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (!message.isFromMe) {
                                        Button(onClick = onUnlockClick, colors = ButtonDefaults.buttonColors(containerColor = Gold600), shape = RoundedCornerShape(24.dp)) {
                                            Text("Unlock ${message.mediaPrice} \$JAP", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    } else {
                                        Text("Priced at ${message.mediaPrice} \$JAP", color = Slate200, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else if (message.isVoiceNote) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Slate50, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f, fill = false).widthIn(min = 100.dp, max = 200.dp).height(4.dp).background(Slate400, CircleShape)) {
                            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(0.3f).background(Slate50, CircleShape))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(message.voiceNoteDuration, color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = message.text,
                        color = Slate50,
                        fontSize = 15.sp
                    )
                }
            }
            if (selectedReaction != null) {
                Surface(
                    color = Slate900,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                    modifier = Modifier.offset(y = (-4).dp)
                ) {
                    Text(selectedReaction!!, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (message.isEncrypted) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Encrypted",
                        tint = Slate400,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = message.timestamp,
                    color = Slate400,
                    fontSize = 11.sp
                )
                if (message.isFromMe) {
                    Spacer(modifier = Modifier.width(4.dp))
                    MessageStatusIndicator(status = message.status)
                }
            }
        }
    }
}

@Composable
fun MessageStatusIndicator(status: MessageStatus) {
    when (status) {
        MessageStatus.SENT -> {
            Icon(
                Icons.Default.Check,
                contentDescription = "Sent",
                tint = Slate400,
                modifier = Modifier.size(14.dp)
            )
        }
        MessageStatus.DELIVERED -> {
            Row {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Delivered",
                    tint = Slate400,
                    modifier = Modifier.size(14.dp)
                )
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = Slate400,
                    modifier = Modifier.size(14.dp).offset(x = (-6).dp)
                )
            }
        }
        MessageStatus.READ -> {
            Row {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Read",
                    tint = Gold400,
                    modifier = Modifier.size(14.dp)
                )
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = Gold400,
                    modifier = Modifier.size(14.dp).offset(x = (-6).dp)
                )
            }
        }
    }
}

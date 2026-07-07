cat << 'INNER_EOF' > app/src/main/java/com/example/features/chat/ui/ChatScreen.kt
package com.example.features.chat.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.core.data.MessageEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Message(
    val id: String,
    val text: String,
    val isFromMe: Boolean,
    val timestamp: String,
    val isEncrypted: Boolean = true,
    val status: MessageStatus = MessageStatus.SENT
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
    
    val messageEntities by viewModel.getMessages(contactName).collectAsState()
    val dateFormat = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    
    var messageText by remember { 
        mutableStateOf(prefs.getString("draft_$contactName", "") ?: "")
    }

    DisposableEffect(Unit) {
        onDispose {
            prefs.edit().putString("draft_$contactName", messageText).apply()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Gold600),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                contactName.firstOrNull()?.uppercase() ?: "?",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(contactName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Slate50)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = "Encrypted", tint = Emerald400, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("End-to-end encrypted", fontSize = 12.sp, color = Emerald400)
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Slate50)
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
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) {
                        Text("You have blocked this user.", color = com.example.ui.theme.Slate400)
                    }
                }
            } else {
                Surface(
                    color = Slate900,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .navigationBarsPadding(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = messageText,
                            onValueChange = { messageText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Encrypted DM...", color = Slate400) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Gold400,
                                unfocusedBorderColor = Slate700,
                                focusedTextColor = Slate50,
                                unfocusedTextColor = Slate50
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (messageText.isNotBlank()) {
                                    viewModel.sendMessage(contactName, messageText, true)
                                    messageText = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .background(Gold600, CircleShape)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Slate50)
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
                MessageBubble(message = Message(
                    id = entity.id.toString(),
                    text = entity.text,
                    isFromMe = entity.isFromMe,
                    timestamp = dateFormat.format(Date(entity.timestamp)),
                    status = status
                ))
            }
        }
    }
}

@Composable
fun MessageBubble(message: Message) {
    val alignment = if (message.isFromMe) Alignment.CenterEnd else Alignment.CenterStart
    val backgroundColor = if (message.isFromMe) Gold600 else Slate800
    val shape = if (message.isFromMe) {
        RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
    } else {
        RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(horizontalAlignment = if (message.isFromMe) Alignment.End else Alignment.Start) {
            Box(
                modifier = Modifier
                    .background(backgroundColor, shape)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.text,
                    color = Slate50,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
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
                    contentDescription = "Delivered",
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
                    contentDescription = "Read",
                    tint = Gold400,
                    modifier = Modifier.size(14.dp).offset(x = (-6).dp)
                )
            }
        }
    }
}
INNER_EOF

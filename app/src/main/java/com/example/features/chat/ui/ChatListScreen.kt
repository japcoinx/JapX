package com.example.features.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationService = androidx.compose.runtime.remember { com.example.services.notifications.NotificationService(context) }
    var selectedChat by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    
    val sampleChats = listOf(
        "Alice (Encrypted)" to "Are we still on for the meeting?",
        "Community Channel" to "New updates are out!",
        "Bob (Encrypted)" to "Sent you some Japcoins.",
        "Charlie" to "Thanks!"
    )

    if (selectedChat != null) {
        ChatScreen(contactName = selectedChat!!, onBack = { selectedChat = null })
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Encrypted Messages", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = com.example.ui.theme.Slate950,
                        titleContentColor = com.example.ui.theme.Slate50
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { 
                        notificationService.notifyEncryptedMessage("Alice") 
                    },
                    containerColor = com.example.ui.theme.Indigo600,
                    contentColor = com.example.ui.theme.Slate50
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Chat")
                }
            },
            containerColor = com.example.ui.theme.Slate950
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(sampleChats) { chat ->
                    ChatItem(name = chat.first, message = chat.second, onClick = { selectedChat = chat.first })
                }
            }
        }
    }
}

@Composable
fun ChatItem(name: String, message: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(com.example.ui.theme.Slate800),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.first().toString(),
                color = com.example.ui.theme.Indigo400,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = com.example.ui.theme.Slate50,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (name.contains("Encrypted")) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Encrypted",
                        modifier = Modifier.size(12.dp),
                        tint = com.example.ui.theme.Emerald400
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = com.example.ui.theme.Slate400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

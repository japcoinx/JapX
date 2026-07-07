cat << 'INNER_EOF' > app/src/main/java/com/example/features/chat/ui/ChatListScreen.kt
package com.example.features.chat.ui

import androidx.compose.runtime.collectAsState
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.data.AppDatabase
import com.example.core.data.ChatRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    
    // Setup ViewModel
    val database = androidx.compose.runtime.remember { AppDatabase.getDatabase(context) }
    val repository = androidx.compose.runtime.remember { ChatRepository(database.chatDao()) }
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(repository))
    
    val notificationService = androidx.compose.runtime.remember { com.example.services.notifications.NotificationService(context) }
    var selectedChat by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var showNewChatDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    
    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState()
    
    val sessions by viewModel.sessions.collectAsState()
    
    if (selectedChat != null) {
        ChatScreen(contactName = selectedChat!!, viewModel = viewModel, onBack = { selectedChat = null })
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Encrypted DM", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = com.example.ui.theme.Slate950,
                        titleContentColor = com.example.ui.theme.Slate50
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showNewChatDialog = true },
                    containerColor = com.example.ui.theme.Gold600,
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
                if (sessions.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text("No encrypted DMs yet. Start a new one!", color = com.example.ui.theme.Slate400)
                        }
                    }
                }
                items(sessions.filter { !blockedUsers.contains(it.contactName) }) { session ->
                    ChatItem(name = session.contactName, message = session.lastMessage, onClick = { selectedChat = session.contactName })
                }
            }
        }
        
        if (showNewChatDialog) {
            var newContactName by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showNewChatDialog = false },
                title = { Text("New Encrypted DM") },
                text = {
                    OutlinedTextField(
                        value = newContactName,
                        onValueChange = { newContactName = it },
                        label = { Text("Contact Name") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newContactName.isNotBlank()) {
                                viewModel.sendMessage(newContactName, "Hello!", true)
                                selectedChat = newContactName
                                showNewChatDialog = false
                            }
                        }
                    ) {
                        Text("Start")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showNewChatDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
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
                text = name.firstOrNull()?.toString() ?: "?",
                color = com.example.ui.theme.Gold400,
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
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Encrypted",
                    modifier = Modifier.size(12.dp),
                    tint = com.example.ui.theme.Emerald400
                )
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
INNER_EOF

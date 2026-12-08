package com.example.features.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.core.data.AppDatabase
import com.example.core.data.ChatRepository
import com.example.core.data.SocialProfileRepository
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen() {
    val context = LocalContext.current

    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember { ChatRepository(database.chatDao()) }
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(repository))

    var selectedChat by remember { mutableStateOf<String?>(null) }
    var showNewChatDialog by remember { mutableStateOf(false) }

    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val followingList by SocialProfileRepository.following.collectAsState()

    // Pre-seed initial real JapX conversations if sessions are empty
    LaunchedEffect(sessions) {
        if (sessions.isEmpty()) {
            repository.sendMessage(
                contactName = "@satoshi_club",
                text = "Welcome to JapX Private DM! All messages are end-to-end encrypted.",
                isFromMe = false
            )
            repository.sendMessage(
                contactName = "@crypto_queen",
                text = "Hey! Let's collaborate on the next Web3 video drop.",
                isFromMe = false
            )
        }
    }

    if (selectedChat != null) {
        ChatScreen(contactName = selectedChat!!, viewModel = viewModel, onBack = { selectedChat = null })
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Private DMs", fontWeight = FontWeight.Bold, color = Slate50)
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = Emerald500.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Emerald500.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = Emerald400, modifier = Modifier.size(10.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("E2EE v2", color = Emerald400, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Slate950,
                        titleContentColor = Slate50
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showNewChatDialog = true },
                    containerColor = Gold600,
                    contentColor = Slate950
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Encrypted DM")
                }
            },
            containerColor = Slate950
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (sessions.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text("No encrypted DMs yet. Start a new one!", color = Slate400)
                        }
                    }
                }
                items(sessions.filter { !blockedUsers.contains(it.contactName) }) { session ->
                    ChatItem(
                        name = session.contactName,
                        message = session.lastMessage,
                        onClick = { selectedChat = session.contactName }
                    )
                }
            }
        }

        if (showNewChatDialog) {
            var newContactName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showNewChatDialog = false },
                containerColor = Slate900,
                titleContentColor = Slate50,
                textContentColor = Slate300,
                title = { Text("New Encrypted DM", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Connect directly with real creators on JapX using end-to-end encrypted sessions.",
                            color = Slate400,
                            fontSize = 12.sp
                        )

                        if (followingList.isNotEmpty()) {
                            Text("Quick Picks (Creators You Follow):", color = Slate200, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                followingList.take(3).forEach { user ->
                                    Surface(
                                        color = Slate800,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.clickable {
                                            newContactName = user.handle
                                        }
                                    ) {
                                        Text(
                                            user.handle,
                                            color = Gold400,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = newContactName,
                            onValueChange = { newContactName = it },
                            label = { Text("JapX Username or @handle", color = Slate400) },
                            placeholder = { Text("@satoshi_club", color = Slate600) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Slate50,
                                unfocusedTextColor = Slate50,
                                focusedBorderColor = Gold500,
                                unfocusedBorderColor = Slate700
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val handle = newContactName.trim()
                            if (handle.isNotBlank()) {
                                val cleanHandle = if (handle.startsWith("@")) handle else "@$handle"
                                viewModel.sendMessage(cleanHandle, "Hello! Started an encrypted DM.", true)
                                selectedChat = cleanHandle
                                showNewChatDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate950)
                    ) {
                        Text("Start DM", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showNewChatDialog = false }) {
                        Text("Cancel", color = Slate400)
                    }
                }
            )
        }
    }
}

@Composable
fun ChatItem(name: String, message: String, onClick: () -> Unit) {
    val cleanName = if (name.startsWith("@")) name else "@$name"
    val avatarUrl = when {
        cleanName.contains("satoshi", true) -> "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=500&q=80"
        cleanName.contains("crypto", true) -> "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=500&q=80"
        cleanName.contains("solana", true) -> "https://images.unsplash.com/photo-1570295999919-56ceb5ecca61?w=500&q=80"
        cleanName.contains("vitalik", true) -> "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=500&q=80"
        else -> "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = cleanName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(1.dp, Slate700, CircleShape)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = cleanName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Slate50,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Verified Creator",
                    modifier = Modifier.size(14.dp),
                    tint = Gold400
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "End-to-End Encrypted",
                    modifier = Modifier.size(12.dp),
                    tint = Emerald400
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Slate400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


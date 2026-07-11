package com.example.features.creator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun CreatorScreen(
    onNavigateToLivestream: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Dashboard", "Create Post", "Juno AI", "Community", "Moderation")

    Scaffold(
        containerColor = Slate950,
        topBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .padding(top = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Creator Studio", color = Slate50, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    IconButton(
                        onClick = onNavigateToLivestream,
                        modifier = Modifier.background(Gold500.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Go Live", tint = Gold400)
                    }
                }
                
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = Gold400,
                    edgePadding = 24.dp,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = Gold400
                        )
                    },
                    divider = {}
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { 
                                Text(
                                    title, 
                                    color = if (selectedTab == index) Gold400 else Slate400,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                                ) 
                            }
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.padding(paddingValues)) {
            when (selectedTab) {
                0 -> DashboardTab()
                1 -> CreatePostTab()
                2 -> JunoAITab()
                3 -> CommunityTab()
                4 -> ModerationTab()
            }
        }
    }
}

@Composable
fun DashboardTab() {
    var showBoostDialog by remember { mutableStateOf(false) }
    var selectedPostToBoost by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Spacer(modifier = Modifier.height(16.dp)) }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
            ) {
                Column(modifier = Modifier.padding(24.dp).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GeneratingTokens, contentDescription = null, tint = Gold400)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Total Earnings (Solana)", color = Slate300, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("12,450.00 JAP", color = Slate50, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    Text("+450.00 JAP this week", color = Emerald400, fontSize = 14.sp)
                }
            }
        }
        
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                AnalyticsCard(title = "Followers", value = "1,050", icon = Icons.Default.People, modifier = Modifier.weight(1f))
                AnalyticsCard(title = "Views", value = "24.5K", icon = Icons.Default.Visibility, modifier = Modifier.weight(1f))
            }
        }
        
        item {
            EngagementChart()
        }
        
        item {
            Text("Recent Posts", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        }
        
        items(3) { index ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(48.dp).background(Slate800, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = Slate500)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Exclusive NFT Drop", color = Slate50, fontWeight = FontWeight.Bold)
                        Text("Published 2 days ago", color = Slate400, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("1.2K", color = Slate50, fontWeight = FontWeight.Bold)
                        Text("Views", color = Slate400, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = { 
                        selectedPostToBoost = "Post \"Exclusive NFT Drop\""
                        showBoostDialog = true 
                    }) {
                        Icon(Icons.Default.RocketLaunch, contentDescription = "Boost Post", tint = Gold400)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(100.dp)) }
    }

    if (showBoostDialog) {
        BoostPostDialog(
            postTitle = selectedPostToBoost,
            onDismiss = { showBoostDialog = false }
        )
    }
}

@Composable
fun AnalyticsCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Icon(icon, contentDescription = null, tint = Gold400, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(title, color = Slate400, fontSize = 14.sp)
            Text(value, color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CreatePostTab() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var musicCopyrightAccepted by remember { mutableStateOf(false) }
    var hasMedia by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().padding(24.dp).imePadding()) {
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = "",
            onValueChange = {},
            placeholder = { Text("What's on your mind?", color = Slate500) },
            modifier = Modifier.fillMaxWidth().height(150.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Slate900,
                unfocusedContainerColor = Slate900,
                focusedBorderColor = Gold500,
                unfocusedBorderColor = Slate800,
                focusedTextColor = Slate50,
                unfocusedTextColor = Slate50
            ),
            shape = RoundedCornerShape(16.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = { hasMedia = !hasMedia },
                colors = ButtonDefaults.buttonColors(containerColor = Slate800),
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Image, contentDescription = null, tint = Slate300)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Media", color = Slate300)
            }
            Button(
                onClick = {},
                colors = ButtonDefaults.buttonColors(containerColor = Slate800),
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Poll, contentDescription = null, tint = Slate300)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Poll", color = Slate300)
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
        if (hasMedia) {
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
        }
        Button(
            onClick = {
                android.widget.Toast.makeText(context, "Post published successfully!", android.widget.Toast.LENGTH_SHORT).show()
                hasMedia = false
                musicCopyrightAccepted = false
            },
            enabled = !hasMedia || musicCopyrightAccepted,
            colors = ButtonDefaults.buttonColors(containerColor = Gold600),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Publish Post", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun JunoAITab() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(100.dp).background(Slate900, CircleShape).border(2.dp, Gold500, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold400, modifier = Modifier.size(48.dp))
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("Juno AI Assistant", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Let Juno analyze your metrics and suggest content ideas to grow your audience.", color = Slate400, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        
        Spacer(modifier = Modifier.height(48.dp))
        Button(
            onClick = {},
            colors = ButtonDefaults.buttonColors(containerColor = Slate800),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Gold400)
            Spacer(modifier = Modifier.width(12.dp))
            Text("Generate Content Ideas", color = Slate50, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {},
            colors = ButtonDefaults.buttonColors(containerColor = Slate800),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Analytics, contentDescription = null, tint = Emerald400)
            Spacer(modifier = Modifier.width(12.dp))
            Text("Analyze Engagement", color = Slate50, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun CommunityTab() {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.People, contentDescription = null, tint = Slate500, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Community Hub", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Engage with your top supporters.", color = Slate400)
    }
}

@Composable
fun ModerationTab() {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Shield, contentDescription = null, tint = Slate500, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Moderation Tools", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Keep your community safe.", color = Slate400)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoostPostDialog(
    postTitle: String,
    onDismiss: () -> Unit
) {
    var boostAmount by remember { mutableStateOf("100") }
    var selectedAudience by remember { mutableStateOf("Global") }
    val audiences = listOf("Global", "Local", "Crypto Enthusiasts", "NFT Collectors")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = Gold400)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Boost Post", color = Slate50, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(postTitle, color = Slate400, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Target Audience", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedAudience,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Slate950,
                            unfocusedContainerColor = Slate950,
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50
                        )
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.background(Slate900)
                    ) {
                        audiences.forEach { audience ->
                            DropdownMenuItem(
                                text = { Text(audience, color = Slate50) },
                                onClick = {
                                    selectedAudience = audience
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Budget (JAP)", color = Slate300, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = boostAmount,
                    onValueChange = { boostAmount = it },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Slate950,
                        unfocusedContainerColor = Slate950,
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50
                    )
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Card(
                    colors = CardDefaults.cardColors(containerColor = Slate950),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Estimated Reach:", color = Slate400, fontSize = 14.sp)
                            Text("~${(boostAmount.toIntOrNull() ?: 0) * 15} views", color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Gold600)
            ) {
                Text("Confirm Boost", color = Slate950, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Slate400)
            }
        }
    )
}

cat << 'INNER_EOF' > app/src/main/java/com/example/features/connect/ui/JapXConnectScreen.kt
package com.example.features.connect.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.*

data class ConnectProfile(
    val id: String,
    val name: String,
    val bio: String,
    val tags: List<String>,
    val imageUrl: String,
    val purpose: ConnectPurpose
)

enum class ConnectPurpose(val label: String, val icon: ImageVector) {
    DATING("Dating", Icons.Default.Favorite),
    FRIENDSHIPS("Friendships", Icons.Default.Handshake),
    PROFESSIONAL("Professional", Icons.Default.Work),
    CREATORS("Creators", Icons.Default.Star),
    LOCAL("Local Community", Icons.Default.Groups)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JapXConnectScreen(
    onBack: () -> Unit = {},
    onNavigateToChat: (String) -> Unit = {}
) {
    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Explore", "Matches", "Requests")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("JapX Connect", fontWeight = FontWeight.Bold, color = Slate50) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Slate50)
                    }
                },
                actions = {
                    IconButton(onClick = { /* TODO: Filters */ }) {
                        Icon(Icons.Default.FilterList, contentDescription = "Filters", tint = Slate50)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        },
        containerColor = Slate950
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Slate950,
                contentColor = Gold400,
                indicator = { tabPositions ->
                    if (selectedTab < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = Gold400
                        )
                    }
                }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, color = if (selectedTab == index) Gold400 else Slate400, fontWeight = FontWeight.Bold) }
                    )
                }
            }

            when (selectedTab) {
                0 -> ExploreSection(onNavigateToChat)
                1 -> PlaceholderSection("Your Matches")
                2 -> PlaceholderSection("Connection Requests")
            }
        }
    }
}

@Composable
fun ExploreSection(onNavigateToChat: (String) -> Unit) {
    var selectedPurpose by remember { mutableStateOf(ConnectPurpose.DATING) }
    
    val allProfiles = remember {
        listOf(
            ConnectProfile("1", "Alice", "Looking for collaboration on Web3 projects", listOf("Dev", "Web3"), "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500", ConnectPurpose.PROFESSIONAL),
            ConnectProfile("2", "Bob", "Just moved to the city, let's grab coffee", listOf("Coffee", "Music"), "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d?w=500", ConnectPurpose.FRIENDSHIPS),
            ConnectProfile("3", "Charlie", "Filmmaker looking to shoot awesome shorts", listOf("Video", "Art"), "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=500", ConnectPurpose.CREATORS),
            ConnectProfile("4", "Diana", "Seeking meaningful connections", listOf("Travel", "Food"), "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=500", ConnectPurpose.DATING),
            ConnectProfile("5", "Eve", "Organizing a local meetup this weekend!", listOf("Events", "Local"), "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=500", ConnectPurpose.LOCAL)
        )
    }
    
    val filteredProfiles = remember(selectedPurpose) {
        allProfiles.filter { it.purpose == selectedPurpose }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Purpose Selector
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ConnectPurpose.values()) { purpose ->
                FilterChip(
                    selected = selectedPurpose == purpose,
                    onClick = { selectedPurpose = purpose },
                    label = { Text(purpose.label) },
                    leadingIcon = {
                        Icon(purpose.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Gold600,
                        selectedLabelColor = Slate50,
                        selectedLeadingIconColor = Slate50,
                        containerColor = Slate800,
                        labelColor = Slate300
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedPurpose == purpose,
                        borderColor = if (selectedPurpose == purpose) Gold600 else Slate700
                    )
                )
            }
        }
        
        // Profiles List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (filteredProfiles.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No profiles found for this category yet.", color = Slate400)
                    }
                }
            } else {
                items(filteredProfiles) { profile ->
                    ConnectProfileCard(
                        profile = profile,
                        onConnect = { onNavigateToChat(profile.name) }
                    )
                }
            }
        }
    }
}

@Composable
fun PlaceholderSection(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, color = Slate400, fontSize = 16.sp)
    }
}

@Composable
fun ConnectProfileCard(
    profile: ConnectProfile,
    onConnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column {
            AsyncImage(
                model = profile.imageUrl,
                contentDescription = profile.name,
                modifier = Modifier.fillMaxWidth().height(200.dp),
                contentScale = ContentScale.Crop
            )
            Column(modifier = Modifier.padding(16.dp)) {
                Text(profile.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Slate50)
                Spacer(modifier = Modifier.height(4.dp))
                Text(profile.bio, fontSize = 14.sp, color = Slate300)
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    profile.tags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .background(Slate800, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("#\$tag", color = Gold400, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onConnect,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600, contentColor = Slate50),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Connect")
                }
            }
        }
    }
}
INNER_EOF

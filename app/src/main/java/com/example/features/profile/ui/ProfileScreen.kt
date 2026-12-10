package com.example.features.profile.ui



import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Upload
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat


import kotlinx.coroutines.delay


import kotlinx.coroutines.launch


import androidx.compose.foundation.Image


import androidx.compose.foundation.background


import androidx.compose.foundation.border


import androidx.compose.foundation.layout.*


import androidx.compose.foundation.lazy.grid.GridCells


import androidx.compose.foundation.lazy.grid.LazyVerticalGrid


import androidx.compose.foundation.lazy.grid.items


import androidx.compose.foundation.shape.CircleShape


import androidx.compose.foundation.shape.RoundedCornerShape


import androidx.compose.material.icons.Icons


import androidx.compose.material.icons.filled.PlayArrow


import androidx.compose.material.icons.filled.CheckCircle


import androidx.compose.material3.*


import androidx.compose.runtime.*


import androidx.compose.ui.Alignment


import androidx.compose.ui.Modifier


import androidx.compose.ui.draw.clip


import androidx.compose.ui.graphics.Color


import androidx.compose.ui.layout.ContentScale


import androidx.compose.ui.res.painterResource


import androidx.compose.ui.text.font.FontWeight


import androidx.compose.ui.unit.dp


import androidx.compose.ui.unit.sp


import coil.compose.AsyncImage


import com.example.ui.theme.*


import com.example.ui.components.shimmerEffect



import androidx.compose.foundation.verticalScroll


import androidx.compose.foundation.rememberScrollState


import androidx.compose.material.icons.filled.ShoppingCart


import androidx.compose.material.icons.filled.List


import androidx.compose.material.icons.filled.Link


import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close


import androidx.compose.material.icons.filled.Delete


import androidx.compose.material.icons.filled.Settings


import androidx.compose.material.icons.filled.ShowChart


import androidx.compose.material.icons.filled.Public


import androidx.compose.material.icons.filled.Videocam


import com.example.ui.theme.ThemeMode



import androidx.compose.foundation.clickable


import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis


import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis


import com.patrykandpatrick.vico.compose.chart.Chart


import com.patrykandpatrick.vico.compose.chart.line.lineChart


import com.patrykandpatrick.vico.core.entry.entryModelOf


import com.patrykandpatrick.vico.compose.style.ProvideChartStyle


import com.patrykandpatrick.vico.compose.m3.style.m3ChartStyle


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onNavigateToWallet: () -> Unit = {},
    onNavigateToMarketplace: () -> Unit = {},
    onNavigateToDao: () -> Unit = {},
    onNavigateToJapId: () -> Unit = {},
    onNavigateToJapXConnect: () -> Unit = {},
    onNavigateToLivestream: () -> Unit = {},
    onNavigateToPulse: () -> Unit = {},
    onNavigateToUserProfile: (String) -> Unit = {},
    onMessage: () -> Unit = {},
    onUploadVideo: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(context) {
        com.example.core.data.SocialProfileRepository.init(context)
    }

    val profileState by com.example.core.data.SocialProfileRepository.profileState.collectAsState()
    val followersList by com.example.core.data.SocialProfileRepository.followers.collectAsState()
    val followingList by com.example.core.data.SocialProfileRepository.following.collectAsState()
    val syncStatusLabel by com.example.core.data.SocialProfileRepository.syncStatusLabel.collectAsState()

    var isRefreshing by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showQuickAddLinkDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDomainMarketplace by remember { mutableStateOf(false) }
    var showConnectionsSheet by remember { mutableStateOf(false) }
    var activeConnectionsTab by remember { mutableStateOf(ConnectionsTab.FOLLOWERS) }

    val displayName = profileState.displayName
    val bio = profileState.bio
    val profilePicture = profileState.profilePicture
    val isVerified = profileState.isVerified
    val isJapIdConnected = profileState.isJapIdConnected
    val accountType = profileState.accountType
    val bioLinks = profileState.bioLinks

    val followersCount = maxOf(followersList.size, profileState.cloudFollowersCount ?: 0)
    val followingCount = maxOf(followingList.size, profileState.cloudFollowingCount ?: 0)

    val digitalAssets = listOf(
        DigitalAsset("1", "Neon Dreams", "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=500&q=80", true, 150.0),
        DigitalAsset("2", "Abstract Motion", "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=500&q=80", false),
        DigitalAsset("3", "Future Synth", "https://images.unsplash.com/photo-1614613535308-eb5fbd3d2c17?w=500&q=80", true, 1200.0),
        DigitalAsset("4", "Cyber Punk", "https://images.unsplash.com/photo-1535295972055-1c762f4483e5?w=500&q=80", false)
    )

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Videos", "Digital Assets")

    val videoRepository = remember(context) {
        com.example.core.data.VideoRepository(com.example.core.data.AppDatabase.getDatabase(context).videoDao())
    }
    val allProfileVideos by videoRepository.allVideos.collectAsState(initial = emptyList())
    var selectedVideoToPlay by remember { mutableStateOf<com.example.services.video.VideoModel?>(null) }

    LaunchedEffect(Unit) {
        videoRepository.ensureSeeded(context.packageName)
    }

    LaunchedEffect(allProfileVideos) {
        if (allProfileVideos.isNotEmpty()) {
            com.example.core.data.SocialProfileRepository.seedFromVideos(allProfileVideos)
        }
    }

    // Real-time background polling for followers, following, and cloud profile sync
    LaunchedEffect(Unit) {
        while (true) {
            com.example.core.data.SocialProfileRepository.syncFromCloud()
            delay(6_000L)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.example.ui.components.JapXBrandLogo(
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(profileState.handle, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate950,
                    titleContentColor = Slate100
                ),
                actions = {
                    IconButton(onClick = onNavigateToPulse) {
                        Text("PULSE", color = Gold400, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                    IconButton(onClick = onUploadVideo) {
                        Icon(Icons.Default.Videocam, contentDescription = "Upload Short Video", tint = Gold400)
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Slate100)
                    }
                    IconButton(onClick = onNavigateToMarketplace) {
                        Icon(Icons.Default.ShoppingCart, contentDescription = "Marketplace", tint = Slate100)
                    }
                    IconButton(onClick = onNavigateToDao) {
                        Icon(Icons.Default.List, contentDescription = "DAO", tint = Slate100)
                    }
                    IconButton(onClick = onNavigateToWallet) {
                        Text("JAP", color = Gold400, fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        containerColor = Slate950
    ) { padding ->
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                coroutineScope.launch {
                    com.example.core.data.SocialProfileRepository.syncFromCloud()
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    // Profile Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = profilePicture,
                            contentDescription = "Profile Picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .border(2.dp, Slate800, CircleShape)
                        )

                        Spacer(modifier = Modifier.width(24.dp))

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ProfileStat(
                                count = allProfileVideos.size.toString(),
                                label = "Posts"
                            )
                            ProfileStat(
                                count = com.example.core.data.formatCompactCount(followersCount),
                                label = "Followers",
                                onClick = {
                                    activeConnectionsTab = ConnectionsTab.FOLLOWERS
                                    showConnectionsSheet = true
                                },
                                testTag = "profile_followers_stat"
                            )
                            ProfileStat(
                                count = com.example.core.data.formatCompactCount(followingCount),
                                label = "Following",
                                onClick = {
                                    activeConnectionsTab = ConnectionsTab.FOLLOWING
                                    showConnectionsSheet = true
                                },
                                testTag = "profile_following_stat"
                            )
                        }
                    }

                    // Bio & Clickable Links
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayName,
                                color = Slate100,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            if (isVerified) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Verified Badge",
                                    tint = Gold400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = bio,
                            color = Slate200,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        bioLinks.forEach { link ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val normalized = com.example.core.data.SocialProfileRepository.normalizeUrl(link)
                                            .ifEmpty { link }
                                        runCatching { uriHandler.openUri(normalized) }.onFailure {
                                            Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Link, contentDescription = "Profile link", tint = Gold400, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(link, color = Gold400, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Quick Add Link / Live Connections Pill Row
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Slate900)
                                    .border(1.dp, Gold500.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable { showQuickAddLinkDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("profile_add_link_quick_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Gold400, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (bioLinks.isEmpty()) "Add Link" else "Add Link (${bioLinks.size})",
                                    color = Gold400,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Slate900)
                                    .border(1.dp, Emerald500.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        activeConnectionsTab = ConnectionsTab.FOLLOWERS
                                        showConnectionsSheet = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("profile_live_connections_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Emerald400)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Live · $followersCount Followers · $followingCount Following",
                                    color = Slate200,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                        if (profileState.lastSavedAt > 0L || bioLinks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Profile & links saved ($syncStatusLabel)",
                                color = Emerald400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showEditProfileDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Slate800,
                                contentColor = Slate100
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(40.dp)
                                .testTag("profile_edit_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Edit Profile", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = {
                                activeConnectionsTab = ConnectionsTab.DISCOVER
                                showConnectionsSheet = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Gold600,
                                contentColor = Slate50
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("profile_discover_follow_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Follow", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = onNavigateToJapXConnect,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald600,
                                contentColor = Slate50
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Connect", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (isJapIdConnected && profileState.japIdDomain.isNotBlank()) {
                        com.example.features.japid.ui.JapIdProfileComponent(
                            profile = com.example.features.japid.ui.JapIdProfile(
                                avatarUrl = profilePicture,
                                username = profileState.japIdDomain,
                                isVerified = true,
                                verificationType = profileState.japIdVerificationLevel,
                                reputationScore = profileState.japIdReputationScore
                            ),
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .clickable { onNavigateToJapId() }
                        )
                    } else {
                        Button(
                            onClick = { onNavigateToJapId() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(48.dp)
                                .testTag("profile_connect_japid_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Gold600,
                                contentColor = Slate50
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Connect or Claim .jap ID", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    RewardStatsChart()

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Slate800, thickness = 1.dp)

                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Slate950,
                        contentColor = Gold400,
                        divider = {}
                    ) {
                        tabs.forEachIndexed { index, title ->
                            Tab(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                text = {
                                    Text(
                                        text = title,
                                        color = if (selectedTab == index) Gold400 else Slate400,
                                        fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }
                }

                if (selectedTab == 0) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${allProfileVideos.size} Short Videos",
                                color = Slate300,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Button(
                                onClick = onUploadVideo,
                                colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Upload Short", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    val videoRows = allProfileVideos.chunked(3)
                    items(videoRows.size) { rowIndex ->
                        val rowVideos = videoRows[rowIndex]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            rowVideos.forEach { video ->
                                Box(modifier = Modifier.weight(1f)) {
                                    ProfileVideoGridItem(
                                        video = video,
                                        onClick = { selectedVideoToPlay = video }
                                    )
                                }
                            }
                            repeat(3 - rowVideos.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    val assetRows = digitalAssets.chunked(2)
                    items(assetRows.size) { rowIndex ->
                        val rowAssets = assetRows[rowIndex]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowAssets.forEach { asset ->
                                Box(modifier = Modifier.weight(1f)) {
                                    DigitalAssetCard(asset)
                                }
                            }
                            if (rowAssets.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (selectedVideoToPlay != null) {
        val playVideo = selectedVideoToPlay!!
        ProfileVideoPlayerDialog(
            video = playVideo,
            onDelete = if (playVideo.isUserUploaded) {
                {
                    coroutineScope.launch {
                        videoRepository.deleteVideo(playVideo.id)
                        selectedVideoToPlay = null
                    }
                }
            } else null,
            onDismiss = { selectedVideoToPlay = null }
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = displayName,
            initialBio = bio,
            initialProfilePicture = profilePicture,
            initialAccountType = accountType,
            initialBioLinks = bioLinks,
            isJapIdConnected = isJapIdConnected,
            onDismiss = { showEditProfileDialog = false },
            onSave = { newName, newBio, newPicture, newType, newLinks ->
                coroutineScope.launch {
                    com.example.core.data.SocialProfileRepository.saveProfile(
                        displayName = newName,
                        bio = newBio,
                        profilePicture = newPicture,
                        accountType = newType,
                        bioLinks = newLinks
                    )
                    showEditProfileDialog = false
                    Toast.makeText(context, "Profile & links saved", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showQuickAddLinkDialog) {
        QuickAddLinkDialog(
            onDismiss = { showQuickAddLinkDialog = false },
            onSaveLink = { rawUrl ->
                coroutineScope.launch {
                    val added = com.example.core.data.SocialProfileRepository.addLink(rawUrl)
                    if (added) {
                        showQuickAddLinkDialog = false
                        Toast.makeText(context, "Link saved to profile", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Enter a valid website URL (e.g. japx.app)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showConnectionsSheet) {
        val connectionsSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ConnectionsBottomSheet(
            initialTab = activeConnectionsTab,
            sheetState = connectionsSheetState,
            videoRepository = videoRepository,
            onSelectUser = { userHandle ->
                onNavigateToUserProfile(userHandle)
            },
            onDismiss = { showConnectionsSheet = false }
        )
    }

    if (showSettingsSheet) {
        val settingsSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        SettingsBottomSheet(
            onDismiss = { showSettingsSheet = false },
            sheetState = settingsSheetState
        )
    }

    if (showDomainMarketplace) {
        val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        DomainMarketplaceBottomSheet(
            onDismiss = { showDomainMarketplace = false },
            sheetState = sheetState
        )
    }
}

@Composable
fun QuickAddLinkDialog(
    onDismiss: () -> Unit,
    onSaveLink: (String) -> Unit
) {
    var linkText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        titleContentColor = Slate100,
        textContentColor = Slate200,
        title = { Text("Add Profile Link", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Add a website or social link to save on your JapX profile.",
                    color = Slate300,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = linkText,
                    onValueChange = { linkText = it },
                    label = { Text("Website URL", color = Slate400) },
                    placeholder = { Text("https://japx.app", color = Slate500) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_link_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSaveLink(linkText) },
                modifier = Modifier.testTag("quick_add_link_save_button"),
                colors = ButtonDefaults.textButtonColors(contentColor = Gold500)
            ) {
                Text("Save Link", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Slate400)
            ) {
                Text("Cancel")
            }
        }
    )
}


@OptIn(ExperimentalMaterial3Api::class)

@Composable
fun EditProfileDialog(
    initialName: String,
    initialBio: String,
    initialProfilePicture: String,
    initialAccountType: String,
    initialBioLinks: List<String>,
    isJapIdConnected: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, bio: String, picture: String, accountType: String, links: List<String>) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var bio by remember { mutableStateOf(initialBio) }
    var picture by remember { mutableStateOf(initialProfilePicture) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var pendingAvatarCameraUri by remember { mutableStateOf<Uri?>(null) }

    val handleAvatarUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val persisted = com.example.core.data.MediaAccessHelper.persistMediaUriToInternal(context, uri)
                picture = persisted ?: uri.toString()
            }
        }
    }

    val imagePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
        onResult = handleAvatarUri
    )
    val googlePhotosImageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = com.example.core.data.PickGooglePhotosContract("image/*"),
        onResult = handleAvatarUri
    )
    val galleryImageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = com.example.core.data.PickGalleryMediaContract("image/*"),
        onResult = handleAvatarUri
    )
    val takeAvatarPhotoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val target = pendingAvatarCameraUri
            if (success && target != null) {
                handleAvatarUri(target)
            }
        }
    )
    val launchAvatarCamera: () -> Unit = {
        runCatching {
            val uri = com.example.core.data.MediaAccessHelper.createTempCameraPhotoUri(context)
            pendingAvatarCameraUri = uri
            takeAvatarPhotoLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Unable to open device camera", Toast.LENGTH_SHORT).show()
        }
    }
    val avatarCameraPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                launchAvatarCamera()
            } else {
                Toast.makeText(context, "Camera permission required to take photo", Toast.LENGTH_SHORT).show()
            }
        }
    )
    var accountType by remember { mutableStateOf(initialAccountType) }
    var bioLinks by remember {
        mutableStateOf(if (initialBioLinks.isEmpty()) listOf("") else initialBioLinks)
    }
    var expanded by remember { mutableStateOf(false) }

    var isInitialized by remember { mutableStateOf(false) }
    var autoSaveStatus by remember { mutableStateOf("Changes saved automatically") }

    LaunchedEffect(name, bio, picture, accountType, bioLinks) {
        if (!isInitialized) {
            isInitialized = true
            return@LaunchedEffect
        }
        autoSaveStatus = "Saving changes..."
        kotlinx.coroutines.delay(600)
        val cleanedLinks = com.example.core.data.SocialProfileRepository.sanitizeLinks(bioLinks)
        com.example.core.data.SocialProfileRepository.saveProfile(
            displayName = name,
            bio = bio,
            profilePicture = picture,
            accountType = accountType,
            bioLinks = cleanedLinks
        )
        autoSaveStatus = "Saved automatically"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        titleContentColor = Slate100,
        textContentColor = Slate200,
        title = {
            Column {
                Text("Edit Profile")
                Spacer(modifier = Modifier.height(2.dp))
                Text(autoSaveStatus, fontSize = 11.sp, color = Gold400, fontWeight = FontWeight.Normal)
            }
        },
        text = {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = accountType,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Account Type", color = Slate400) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate100,
                            unfocusedTextColor = Slate100,
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700
                        ),
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        containerColor = Slate800
                    ) {
                        listOf("Normal", "Creator", "Business", "NGO", "Public Figure", "Celebrity").forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type, color = Slate100) },
                                onClick = {
                                    accountType = type
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name", color = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_profile_name_input")
                )

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio", color = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_profile_bio_input"),
                    minLines = 3
                )

                OutlinedTextField(
                    value = picture,
                    onValueChange = { picture = it },
                    label = { Text("Profile Picture URL", color = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Avatar Source", color = Slate300, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                launchAvatarCamera()
                            } else {
                                avatarCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold500),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_avatar_camera_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Camera", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Camera", fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            try {
                                if (com.example.core.data.MediaAccessHelper.isGooglePhotosInstalled(context)) {
                                    googlePhotosImageLauncher.launch(Unit)
                                } else {
                                    imagePickerLauncher.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                }
                            } catch (_: Exception) {
                                imagePickerLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold500),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_avatar_google_photos_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Google Photos", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Photos", fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            try {
                                galleryImageLauncher.launch(Unit)
                            } catch (_: Exception) {
                                imagePickerLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold500),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_avatar_gallery_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Gallery", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Gallery", fontSize = 11.sp, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Links", color = Slate100, fontWeight = FontWeight.Bold)

                bioLinks.forEachIndexed { index, link ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = link,
                            onValueChange = { newValue ->
                                val newLinks = bioLinks.toMutableList()
                                newLinks[index] = newValue
                                bioLinks = newLinks
                            },
                            label = { Text("URL ${index + 1}", color = Slate400) },
                            placeholder = { Text("https://japx.app", color = Slate500) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Slate100,
                                unfocusedTextColor = Slate100,
                                focusedBorderColor = Gold500,
                                unfocusedBorderColor = Slate700
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_profile_link_input_$index")
                        )
                        IconButton(onClick = {
                            val newLinks = bioLinks.toMutableList()
                            newLinks.removeAt(index)
                            bioLinks = newLinks
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Link", tint = Slate400)
                        }
                    }
                }

                if (bioLinks.size < 8) {
                    TextButton(
                        onClick = {
                            bioLinks = bioLinks + ""
                        },
                        modifier = Modifier.testTag("edit_profile_add_link_button"),
                        colors = ButtonDefaults.textButtonColors(contentColor = Gold400)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Link")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanedLinks = com.example.core.data.SocialProfileRepository.sanitizeLinks(bioLinks)
                    onSave(name, bio, picture, accountType, cleanedLinks)
                },
                modifier = Modifier.testTag("edit_profile_save_button"),
                colors = ButtonDefaults.textButtonColors(contentColor = Gold500)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Slate400)
            ) {
                Text("Cancel")
            }
        }
    )
}


@Composable
fun ProfileStat(
    count: String,
    label: String,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (onClick != null) {
                    Modifier
                        .clickable(onClick = onClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                } else {
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                }
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Text(
            text = count,
            color = Slate100,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
        Text(
            text = label,
            color = Slate400,
            fontSize = 12.sp
        )
    }
}


@Composable
fun ProfileVideoGridItem(
    video: com.example.services.video.VideoModel,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .aspectRatio(3f / 4f)
            .padding(1.dp)
            .background(Slate800)
            .clickable(onClick = onClick)
    ) {
        val fallbackRes = when (video.topic.lowercase()) {
            "crypto" -> com.example.R.drawable.img_short_crypto
            "art" -> com.example.R.drawable.img_short_art
            else -> com.example.R.drawable.img_short_tech
        }
        Image(
            painter = painterResource(id = fallbackRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (video.thumbnailUrl.isNotEmpty()) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (video.isUserUploaded) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(Gold500, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text("YOURS", color = Slate950, fontSize = 8.sp, fontWeight = FontWeight.Black)
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = video.likes,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun ProfileVideoPlayerDialog(
    video: com.example.services.video.VideoModel,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val dialogFallbackRes = when (video.topic.lowercase()) {
                "crypto" -> com.example.R.drawable.img_short_crypto
                "art" -> com.example.R.drawable.img_short_art
                else -> com.example.R.drawable.img_short_tech
            }
            com.example.ui.components.ShortVideoPlayer(
                videoUrl = video.url,
                publicId = video.publicId,
                isPlaying = true,
                thumbnailUrl = video.thumbnailUrl,
                fallbackDrawableRes = dialogFallbackRes,
                volume = video.volume,
                trimStartMs = video.trimStartMs,
                trimEndMs = video.trimEndMs,
                textOverlay = video.textOverlay,
                repeatVideo = true,
                showProgressBar = true,
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Close,
                        contentDescription = "Close video",
                        tint = Color.White
                    )
                }

                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete video",
                            tint = Color(0xFFF87171)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(16.dp)
            ) {
                Text(video.authorName, color = Slate50, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(video.description, color = Slate200, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun VideoThumbnail(url: String) {
    Box(
        modifier = Modifier
            .aspectRatio(3f / 4f)
            .padding(1.dp)
            .background(Slate800)
    ) {
        AsyncImage(
            model = url,
            contentDescription = "Video Thumbnail",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // View Count / Play Icon overlay
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "1.2K",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}





@Composable
fun ProfileSkeleton() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Profile Header Skeleton
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .shimmerEffect()
            )

            Spacer(modifier = Modifier.width(24.dp))

            // Stats
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                repeat(3) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.height(20.dp).width(30.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(modifier = Modifier.height(14.dp).width(50.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
                    }
                }
            }
        }

        // Bio Skeleton
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Box(modifier = Modifier.height(20.dp).width(120.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.height(14.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).shimmerEffect())
            Spacer(modifier = Modifier.height(4.dp))
            Box(modifier = Modifier.height(14.dp).fillMaxWidth(0.7f).clip(RoundedCornerShape(4.dp)).shimmerEffect())
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action Buttons Skeleton
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp)).shimmerEffect())
            Box(modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp)).shimmerEffect())
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Slate800, thickness = 1.dp)

        // Video Grid Skeleton
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(12) {
                Box(
                    modifier = Modifier.aspectRatio(9f / 16f).shimmerEffect()
                )
            }
        }
    }
}

enum class TimeRange(val label: String) {
    SEVEN_DAYS("7 Days"),
    THIRTY_DAYS("30 Days"),
    ALL_TIME("All Time")
}


@Composable
fun RewardStatsChart() {
    var selectedRange by remember { mutableStateOf(TimeRange.SEVEN_DAYS) }
    
    val chartEntryModel = remember(selectedRange) {
        when (selectedRange) {
            TimeRange.SEVEN_DAYS -> entryModelOf(4f, 12f, 8f, 16f, 14f, 20f, 25f)
            TimeRange.THIRTY_DAYS -> entryModelOf(10f, 25f, 18f, 35f, 20f, 40f, 50f, 45f, 60f, 75f)
            TimeRange.ALL_TIME -> entryModelOf(100f, 150f, 220f, 180f, 300f, 450f, 600f)
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(Slate900, RoundedCornerShape(12.dp))
            .border(1.dp, Slate800, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "View-to-Earn & Engagement Rewards (JAP)",
            color = Slate100,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Slate800, RoundedCornerShape(8.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TimeRange.values().forEach { range ->
                val isSelected = selectedRange == range
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) Slate700 else Color.Transparent)
                        .clickable { selectedRange = range }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = range.label,
                        color = if (isSelected) Slate50 else Slate400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        ProvideChartStyle(m3ChartStyle(
            entityColors = listOf(Gold400)
        )) {
            Chart(
                chart = lineChart(),
                model = chartEntryModel,
                startAxis = rememberStartAxis(),
                bottomAxis = rememberBottomAxis(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )
        }
    }
}

data class DigitalAsset(
    val id: String,
    val title: String,
    val imageUrl: String,
    val isForSale: Boolean,
    val price: Double? = null
)


@Composable
fun DigitalAssetCard(asset: DigitalAsset) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(Slate800)
            ) {
                AsyncImage(
                    model = asset.imageUrl,
                    contentDescription = asset.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (asset.isForSale) {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Gold600.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .align(Alignment.TopEnd)
                    ) {
                        Text("For Sale", color = Slate50, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(asset.title, color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                if (asset.isForSale && asset.price != null) {
                    Text("${asset.price} JAP", color = Emerald400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text("Owned", color = Slate400, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    onDismiss: () -> Unit,
    sheetState: SheetState
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val themeMode = com.example.core.data.ThemeManager.themeMode.collectAsState()
    var twoFactorEnabled by remember { mutableStateOf(false) } // High value wallet users 2FA
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Slate50, modifier = Modifier.padding(bottom = 16.dp))
            
            // Theme Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Dark Mode", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Slate50)
                    Text("Enable dark mode theme", fontSize = 12.sp, color = Slate400)
                }
                Switch(
                    checked = themeMode.value == com.example.ui.theme.ThemeMode.DARK,
                    onCheckedChange = { com.example.core.data.ThemeManager.toggleThemeMode(context) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Slate950,
                        checkedTrackColor = Gold500,
                        uncheckedThumbColor = Slate400,
                        uncheckedTrackColor = Slate800
                    )
                )
            }
            
            HorizontalDivider(color = Slate800, modifier = Modifier.padding(vertical = 8.dp))
            
            // 2FA Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Two-Factor Authentication", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Slate50)
                    Text("Use Jap ID for 2FA to protect your high-value wallet operations", fontSize = 12.sp, color = Slate400, maxLines = 2)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Switch(
                    checked = twoFactorEnabled,
                    onCheckedChange = { twoFactorEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Slate950,
                        checkedTrackColor = Gold500,
                        uncheckedThumbColor = Slate400,
                        uncheckedTrackColor = Slate800
                    )
                )
            }

            HorizontalDivider(color = Slate800, modifier = Modifier.padding(vertical = 8.dp))

            // JapX Video Signature Toggle
            val watermarkEnabled by com.japx.media.signature.JapXVideoSignature.isWatermarkEnabled.collectAsState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("JapX Video Signature™", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Slate50)
                    Text("Embed official branding on downloaded & shared videos", fontSize = 12.sp, color = Slate400, maxLines = 2)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Switch(
                    checked = watermarkEnabled,
                    onCheckedChange = { com.japx.media.signature.JapXVideoSignature.setWatermarkEnabled(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Slate950,
                        checkedTrackColor = Gold500,
                        uncheckedThumbColor = Slate400,
                        uncheckedTrackColor = Slate800
                    )
                )
            }

            HorizontalDivider(color = Slate800, modifier = Modifier.padding(vertical = 8.dp))

            val cloudConfigured = com.example.core.network.JapXCloudSessionStore.isCloudConfigured()
            var cloudStatusMessage by remember { mutableStateOf<String?>(null) }
            var cloudTesting by remember { mutableStateOf(false) }
            val cloudScope = rememberCoroutineScope()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("JapX Cloud Sync", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Slate50)
                Text(
                    text = if (cloudConfigured) {
                        "Managed cloud media & account sync active"
                    } else {
                        "Cloud sync unavailable"
                    },
                    fontSize = 12.sp,
                    color = Slate400
                )
                Button(
                    onClick = {
                        cloudScope.launch {
                            cloudTesting = true
                            val res = com.example.core.network.JapXCloudApiClient.checkHealth()
                            cloudStatusMessage = res.fold(
                                onSuccess = { "Cloud service connected (${it.status})" },
                                onFailure = { it.message ?: "Unable to reach cloud service" }
                            )
                            cloudTesting = false
                        }
                    },
                    enabled = !cloudTesting && cloudConfigured,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950)
                ) {
                    Text(if (cloudTesting) "Checking..." else "Check Connection", fontWeight = FontWeight.Bold)
                }
                if (cloudStatusMessage != null) {
                    Text(cloudStatusMessage!!, fontSize = 12.sp, color = Gold400)
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

package com.example.features.profile.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.data.SocialConnectionUser
import com.example.core.data.SocialProfileRepository
import com.example.core.data.VideoRepository
import com.example.ui.components.AnimatedFollowButton
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ConnectionsTab(val index: Int, val label: String) {
    FOLLOWERS(0, "Followers"),
    FOLLOWING(1, "Following"),
    DISCOVER(2, "Discover")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionsBottomSheet(
    initialTab: ConnectionsTab,
    sheetState: SheetState,
    videoRepository: VideoRepository?,
    onSelectUser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val followers by SocialProfileRepository.followers.collectAsState()
    val following by SocialProfileRepository.following.collectAsState()
    val followingHandles by SocialProfileRepository.followingHandles.collectAsState()
    val knownCreators by SocialProfileRepository.knownCreators.collectAsState()
    val isSyncing by SocialProfileRepository.isSyncing.collectAsState()
    val syncStatusLabel by SocialProfileRepository.syncStatusLabel.collectAsState()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.index) }
    var searchQuery by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // Real-time cloud polling while the Connections view is open
    LaunchedEffect(Unit) {
        while (isActive) {
            SocialProfileRepository.syncFromCloud()
            delay(4_000L)
        }
    }

    val discoverUsers = remember(knownCreators) {
        knownCreators.values.sortedByDescending { it.followersCount }
    }

    val activeUsers = when (selectedTab) {
        ConnectionsTab.FOLLOWERS.index -> followers
        ConnectionsTab.FOLLOWING.index -> following
        else -> discoverUsers
    }.filter { user ->
        val q = searchQuery.trim()
        q.isEmpty() ||
            user.displayName.contains(q, ignoreCase = true) ||
            user.handle.contains(q, ignoreCase = true)
    }

    val pulseTransition = rememberInfiniteTransition(label = "live_sync_dot")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_sync_alpha"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp)
        ) {
            // Live Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Real-Time Connections",
                        color = Slate100,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(Emerald400)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = syncStatusLabel,
                            color = Emerald400,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                IconButton(
                    onClick = { scope.launch { SocialProfileRepository.syncFromCloud() } },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("connections_refresh_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = Gold400,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh connections",
                            tint = Gold400
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search handle or creator...", color = Slate400, fontSize = 14.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = Slate400)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Slate100,
                    unfocusedTextColor = Slate100,
                    focusedBorderColor = Gold500,
                    unfocusedBorderColor = Slate700,
                    focusedContainerColor = Slate950,
                    unfocusedContainerColor = Slate950
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connections_search_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            val tabs = listOf(
                "Followers (${followers.size})",
                "Following (${following.size})",
                "Discover (${discoverUsers.size})"
            )
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Slate900,
                contentColor = Gold400,
                indicator = { tabPositions ->
                    if (selectedTab < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = Gold400
                        )
                    }
                },
                divider = { HorizontalDivider(color = Slate800) }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        modifier = Modifier.testTag("connections_tab_$index"),
                        text = {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                maxLines = 1,
                                color = if (selectedTab == index) Gold400 else Slate400,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (activeUsers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (selectedTab == ConnectionsTab.FOLLOWERS.index) {
                                Icons.Default.Group
                            } else {
                                Icons.Default.PersonAdd
                            },
                            contentDescription = null,
                            tint = Slate600,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when (selectedTab) {
                                ConnectionsTab.FOLLOWERS.index -> "No followers yet"
                                ConnectionsTab.FOLLOWING.index -> "Not following anyone yet"
                                else -> "No matching creators found"
                            },
                            color = Slate100,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when (selectedTab) {
                                ConnectionsTab.FOLLOWERS.index ->
                                    "Live sync is active — anyone who follows your JapX account appears here automatically."
                                ConnectionsTab.FOLLOWING.index ->
                                    "Tap Follow on any creator in the Feed or Discover tab to see them here in real time."
                                else ->
                                    "Try clearing your search filter."
                            },
                            color = Slate400,
                            fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activeUsers, key = { SocialProfileRepository.handleKey(it.handle) }) { user ->
                        val isFollowing = SocialProfileRepository.handleKey(user.handle) in followingHandles
                        ConnectionUserRow(
                            user = user,
                            isFollowing = isFollowing,
                            isFollowerRow = selectedTab == ConnectionsTab.FOLLOWERS.index,
                            onRowClick = {
                                onDismiss()
                                onSelectUser(user.handle)
                            },
                            onToggleFollow = {
                                scope.launch {
                                    SocialProfileRepository.toggleFollow(
                                        targetHandle = user.handle,
                                        displayName = user.displayName,
                                        avatarUrl = user.avatarUrl,
                                        bio = user.bio,
                                        isVerified = user.isVerified,
                                        videoRepository = videoRepository
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionUserRow(
    user: SocialConnectionUser,
    isFollowing: Boolean,
    isFollowerRow: Boolean,
    onRowClick: () -> Unit,
    onToggleFollow: () -> Unit
) {
    val handleTag = SocialProfileRepository.handleKey(user.handle)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Slate950)
            .border(1.dp, Slate800, RoundedCornerShape(12.dp))
            .clickable(onClick = onRowClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Slate800)
                .border(1.5.dp, if (user.isVerified) Gold400.copy(alpha = 0.7f) else Slate700, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (user.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = user.avatarUrl,
                    contentDescription = user.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Text(
                    text = user.displayName.take(1).uppercase().ifBlank { "J" },
                    color = Gold400,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.displayName,
                    color = Slate100,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.isVerified) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified",
                        tint = Gold400,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = user.handle,
                color = Slate400,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isFollowerRow) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isFollowing) "Mutual" else "Follows you",
                    color = if (isFollowing) Emerald400 else Gold400,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (user.bio.isNotBlank()) {
                Text(
                    text = user.bio,
                    color = Slate300,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        AnimatedFollowButton(
            isFollowing = isFollowing,
            onClick = onToggleFollow,
            height = 40.dp,
            unfollowedWidth = 96.dp,
            followedWidth = 104.dp,
            fontSize = 12.sp,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("connection_follow_btn_$handleTag")
        )
    }
}

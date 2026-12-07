package com.example.features.profile.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.data.BlockManager
import com.example.core.data.SocialProfileRepository
import com.example.core.data.VideoRepository
import com.example.features.japid.ui.JapIdProfile
import com.example.services.video.VideoModel
import com.example.ui.components.AnimatedFollowButton
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileComponent(
    userId: String,
    displayName: String = userId.removePrefix("@"),
    japIdProfile: JapIdProfile?,
    bio: String,
    websiteUrl: String? = null,
    websiteLinks: List<String> = listOfNotNull(websiteUrl),
    followers: String,
    following: String,
    posts: String,
    videos: List<VideoModel>,
    isLoading: Boolean,
    videoRepository: VideoRepository? = null,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onMessageClick: () -> Unit = {},
    onSelectUser: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()

    val blockedUsers by BlockManager.blockedUsers.collectAsState()
    val followingHandles by SocialProfileRepository.followingHandles.collectAsState()
    val targetKey = SocialProfileRepository.handleKey(userId)
    val isBlocked = blockedUsers.contains(userId)
    val isFollowing = targetKey in followingHandles

    var showConnectionsSheet by remember { mutableStateOf(false) }
    var activeConnectionsTab by remember { mutableStateOf(ConnectionsTab.FOLLOWERS) }

    if (isLoading || japIdProfile == null) {
        Box(modifier = modifier.fillMaxSize().background(Slate950), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Gold400)
        }
        return
    }

    val allLinks = remember(websiteUrl, websiteLinks) {
        (websiteLinks + listOfNotNull(websiteUrl))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Column(modifier = modifier.fillMaxSize().background(Slate950)) {
        // Back Button & Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Slate100)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = japIdProfile.username,
                color = Slate100,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Profile Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = japIdProfile.avatarUrl,
                contentDescription = "Profile Picture",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (japIdProfile.isVerified) Gold400 else Slate800, CircleShape)
            )
            Spacer(modifier = Modifier.width(24.dp))

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProfileStat(count = posts, label = "Posts")
                ProfileStat(
                    count = followers,
                    label = "Followers",
                    onClick = {
                        activeConnectionsTab = ConnectionsTab.FOLLOWERS
                        showConnectionsSheet = true
                    },
                    testTag = "user_profile_followers_stat"
                )
                ProfileStat(
                    count = following,
                    label = "Following",
                    onClick = {
                        activeConnectionsTab = ConnectionsTab.FOLLOWING
                        showConnectionsSheet = true
                    },
                    testTag = "user_profile_following_stat"
                )
            }
        }

        // Bio Section
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayName.ifBlank { japIdProfile.username },
                    color = Slate100,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                if (japIdProfile.isVerified) {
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
            allLinks.forEach { link ->
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val normalized = SocialProfileRepository.normalizeUrl(link).ifEmpty { link }
                            runCatching { uriHandler.openUri(normalized) }.onFailure {
                                Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = "Website",
                        tint = Gold400,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = link,
                        color = Gold400,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Action Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBlocked) {
                Button(
                    onClick = { BlockManager.unblockUser(userId) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Color(0xFFF87171)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Unblock User", fontWeight = FontWeight.Bold)
                }
            } else {
                AnimatedFollowButton(
                    isFollowing = isFollowing,
                    onClick = {
                        coroutineScope.launch {
                            val nowFollowing = SocialProfileRepository.toggleFollow(
                                targetHandle = userId,
                                displayName = displayName,
                                avatarUrl = japIdProfile.avatarUrl,
                                bio = bio,
                                isVerified = japIdProfile.isVerified,
                                videoRepository = videoRepository
                            )
                            Toast.makeText(
                                context,
                                if (nowFollowing) "Following ${japIdProfile.username}" else "Unfollowed ${japIdProfile.username}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("user_profile_follow_button"),
                    height = 48.dp,
                    unfollowedWidth = 120.dp,
                    followedWidth = 120.dp,
                    fontSize = 14.sp,
                    shape = RoundedCornerShape(8.dp)
                )
                Button(
                    onClick = onMessageClick,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Slate50),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Message", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { BlockManager.blockUser(userId) },
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Slate50),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Default.Block, contentDescription = "Block")
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (isBlocked) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("This user is blocked.", color = Slate400, fontSize = 16.sp)
            }
        } else {
            Text(
                text = "Videos",
                color = Slate100,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))

            var playingVideo by remember { mutableStateOf<VideoModel?>(null) }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(videos) { video ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(9f / 16f)
                            .background(Slate900)
                            .clickable { playingVideo = video }
                    ) {
                        if (video.thumbnailUrl.isNotEmpty()) {
                            AsyncImage(
                                model = video.thumbnailUrl,
                                contentDescription = video.description,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = "▶ ${video.likes}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (playingVideo != null) {
                ProfileVideoPlayerDialog(
                    video = playingVideo!!,
                    onDismiss = { playingVideo = null }
                )
            }
        }
    }

    if (showConnectionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ConnectionsBottomSheet(
            initialTab = activeConnectionsTab,
            sheetState = sheetState,
            videoRepository = videoRepository,
            onSelectUser = onSelectUser,
            onDismiss = { showConnectionsSheet = false }
        )
    }
}

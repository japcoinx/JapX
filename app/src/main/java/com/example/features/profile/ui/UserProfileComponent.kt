package com.example.features.profile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Link
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.services.video.VideoModel
import com.example.features.japid.ui.JapIdProfile

@Composable
fun UserProfileComponent(
    userId: String,
    japIdProfile: JapIdProfile?,
    bio: String,
    websiteUrl: String? = null,
    followers: String,
    following: String,
    posts: String,
    videos: List<VideoModel>,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onMessageClick: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState()
    val isBlocked = blockedUsers.contains(userId)
    var isFollowing by remember { mutableStateOf(false) }

    if (isLoading || japIdProfile == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Gold400)
        }
        return
    }

    Column(modifier = modifier.fillMaxSize().background(Slate950)) {
        // Back Button & Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Slate100)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(japIdProfile.username, color = Slate100, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // Profile Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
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
            
            // Stats
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProfileStat(count = posts, label = "Posts")
                ProfileStat(count = followers, label = "Followers")
                ProfileStat(count = following, label = "Following")
            }
        }

        // Bio Section
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = japIdProfile.username,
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
            if (!websiteUrl.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                val uriHandler = LocalUriHandler.current
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { uriHandler.openUri(websiteUrl) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = "Website",
                        tint = Gold400,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = websiteUrl,
                        color = Gold400,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        
        // Action Buttons
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isBlocked) {
                Button(
                    onClick = { com.example.core.data.BlockManager.unblockUser(userId) },
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Color(0xFFF87171)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Unblock User", fontWeight = FontWeight.Bold)
                }
            } else {
                com.example.ui.components.AnimatedFollowButton(
                    isFollowing = isFollowing,
                    onClick = {
                        isFollowing = !isFollowing
                        if (isFollowing) {
                            android.widget.Toast.makeText(context, "Following ${japIdProfile.username}", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Unfollowed ${japIdProfile.username}", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                    unfollowedWidth = 100.dp,
                    followedWidth = 100.dp,
                    fontSize = 14.sp,
                    shape = RoundedCornerShape(8.dp)
                )
                Button(
                    onClick = onMessageClick,
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Slate50),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Message", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { com.example.core.data.BlockManager.blockUser(userId) },
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Slate50),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.Block, contentDescription = "Block")
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (isBlocked) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("This user is blocked.", color = Slate400, fontSize = 16.sp)
            }
        } else {
            // Video Gallery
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
}

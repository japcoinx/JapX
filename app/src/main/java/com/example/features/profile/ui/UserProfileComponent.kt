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
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.services.video.VideoModel
import com.example.features.japid.ui.JapIdProfile

@Composable
fun UserProfileComponent(
    userId: String,
    japIdProfile: JapIdProfile?,
    bio: String,
    followers: String,
    following: String,
    posts: String,
    videos: List<VideoModel>,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onMessageClick: () -> Unit = {}
) {
    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState()
    val isBlocked = blockedUsers.contains(userId)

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
                Button(
                    onClick = { /* Follow action */ },
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Follow", fontWeight = FontWeight.Bold)
                }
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
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(videos) { video ->
                    AsyncImage(
                        model = video.url, // Ideally a thumbnail URL, but using video URL for demo
                        contentDescription = video.description,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(9f / 16f)
                            .background(Slate900)
                    )
                }
            }
        }
    }
}

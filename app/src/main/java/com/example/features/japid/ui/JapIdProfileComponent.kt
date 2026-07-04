package com.example.features.japid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.*

data class JapIdProfile(
    val avatarUrl: String,
    val username: String, // e.g. "japcoinx.jap"
    val isVerified: Boolean,
    val verificationType: String = "Verified Human", // "Verified Human", "Verified Creator"
    val reputationScore: Int = 842
)

@Composable
fun JapIdProfileComponent(
    profile: JapIdProfile,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = androidx.compose.foundation.BorderStroke(1.dp, Slate800),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            AsyncImage(
                model = profile.avatarUrl,
                contentDescription = "Jap ID Avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (profile.isVerified) Gold400 else Slate800, CircleShape)
            )

            Spacer(modifier = Modifier.width(16.dp))

            // Details
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.username,
                        color = Slate100,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    if (profile.isVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val icon = if (profile.verificationType == "Verified Creator") Icons.Default.Stars else Icons.Default.CheckCircle
                        Icon(
                            imageVector = icon,
                            contentDescription = "Verified Badge",
                            tint = Gold400,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.verificationType,
                        color = if (profile.isVerified) Emerald400 else Slate400,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "• Rep: ${profile.reputationScore}",
                        color = Slate400,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

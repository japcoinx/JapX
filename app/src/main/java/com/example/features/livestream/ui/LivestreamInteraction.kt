package com.example.features.livestream.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

data class ChatMessage(
    val id: String,
    val username: String,
    val message: String,
    val isSystem: Boolean = false,
    val color: Color = Slate50
)

data class FloatingHeart(
    val id: Long,
    val xOffset: Float
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivestreamInteractionOverlay(
    modifier: Modifier = Modifier,
    onTipClick: () -> Unit,
    onCloseClick: () -> Unit,
    earnedJap: Double
) {
    var messages by remember { 
        mutableStateOf(listOf(
            ChatMessage("1", "CryptoWhale", "Awesome stream!"),
            ChatMessage("2", "JapFan99", "LFG 🚀"),
            ChatMessage("3", "SatoshiNak", "Sent 5 JAP via Solana!", isSystem = true, color = Gold400)
        )) 
    }
    
    var inputText by remember { mutableStateOf("") }
    var floatingHearts by remember { mutableStateOf(listOf<FloatingHeart>()) }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    
    // Auto scroll to bottom
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Floating Hearts Layer
        floatingHearts.forEach { heart ->
            AnimatedHeart(heart = heart, onAnimationEnd = { 
                floatingHearts = floatingHearts.filter { it.id != heart.id }
            })
        }
        
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Livestream Rewards Tracker
            Card(
                modifier = Modifier.fillMaxWidth(0.75f).padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(containerColor = Slate900.copy(alpha = 0.85f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Stars, contentDescription = "Rewards", tint = Gold400, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rewards Tracker (Solana)", color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${String.format("%.1f", earnedJap)} JAP", color = Gold400, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                }
            }

            // Chat List
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(0.75f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxHeight(0.4f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages) { msg ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${msg.username}: ",
                                color = if (msg.isSystem) msg.color else Slate400,
                                fontSize = 14.sp,
                                fontWeight = if (msg.isSystem) FontWeight.Bold else FontWeight.SemiBold
                            )
                            Text(
                                text = msg.message,
                                color = if (msg.isSystem) msg.color else Slate50,
                                fontSize = 14.sp,
                                fontWeight = if (msg.isSystem) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Interaction Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Chat Input
                TextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp)),
                    placeholder = { Text("Add comment...", color = Slate400, fontSize = 14.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Slate900.copy(alpha = 0.6f),
                        unfocusedContainerColor = Slate900.copy(alpha = 0.6f),
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    trailingIcon = {
                        if (inputText.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    messages = messages + ChatMessage(
                                        id = System.currentTimeMillis().toString(),
                                        username = "You",
                                        message = inputText
                                    )
                                    inputText = ""
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send", tint = Gold400)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.width(12.dp))

                // Tip Button
                IconButton(
                    onClick = onTipClick,
                    modifier = Modifier
                        .size(44.dp)
                        .background(Gold600, CircleShape)
                ) {
                    Text("🎁", fontSize = 20.sp)
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Like/Heart Button
                IconButton(
                    onClick = {
                        floatingHearts = floatingHearts + FloatingHeart(
                            id = System.currentTimeMillis(),
                            xOffset = Random.nextInt(-50, 50).toFloat()
                        )
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Rose600, CircleShape)
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = "Like", tint = Slate50)
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                // Close/Exit Button
                IconButton(
                    onClick = onCloseClick,
                    modifier = Modifier
                        .size(44.dp)
                        .background(Slate800.copy(alpha = 0.8f), CircleShape)
                ) {
                    Text("✖", color = Slate50, fontSize = 18.sp)
                }
            }
        }
    }
}

@Composable
fun AnimatedHeart(heart: FloatingHeart, onAnimationEnd: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "heart_transition")
    
    // Animate Y position upwards
    val yOffset by animateFloatAsState(
        targetValue = -800f,
        animationSpec = tween(durationMillis = 2000, easing = LinearOutSlowInEasing),
        finishedListener = { onAnimationEnd() }
    )
    
    // Animate Alpha fade out
    val alpha by animateFloatAsState(
        targetValue = 0f,
        animationSpec = tween(durationMillis = 2000, easing = FastOutLinearInEasing)
    )
    
    // Animate X wiggle
    val xWiggle by transition.animateFloat(
        initialValue = -20f,
        targetValue = 20f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heart_wiggle"
    )

    Icon(
        imageVector = Icons.Default.Favorite,
        contentDescription = null,
        tint = Color(0xFFF43F5E), // Rose500
        modifier = Modifier
            .offset { IntOffset((heart.xOffset + xWiggle).toInt(), yOffset.toInt()) }
            .alpha(alpha)
            .size(36.dp)
    )
}

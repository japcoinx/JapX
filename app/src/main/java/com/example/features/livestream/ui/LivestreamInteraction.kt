package com.example.features.livestream.ui

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.features.livestream.gifts.CreatorBattleState
import com.example.features.livestream.gifts.ElephantClubBadge
import com.example.features.livestream.gifts.GiftStreakState
import com.example.features.livestream.gifts.LiveGiftGoal
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Rose500
import com.example.ui.theme.Rose600
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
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
    val xOffset: Float,
    val tint: Color = Rose500
)

@Composable
fun LivestreamInteractionOverlay(
    modifier: Modifier = Modifier,
    messages: List<ChatMessage>,
    onSendMessage: (String) -> Unit,
    onTipClick: () -> Unit,
    onGiftClick: () -> Unit = onTipClick,
    onCloseClick: () -> Unit,
    onLikeSent: () -> Unit = {},
    isMuted: Boolean = false,
    onToggleMute: () -> Unit = {},
    isGiftSoundMuted: Boolean = false,
    onToggleGiftSoundMute: () -> Unit = {},
    activeGoal: LiveGiftGoal? = null,
    activeBattle: CreatorBattleState? = null,
    activeStreak: GiftStreakState? = null,
    elephantClubBadge: ElephantClubBadge? = null,
    earnedJap: Double,
    heartCount: Int
) {
    var inputText by remember { mutableStateOf("") }
    var floatingHearts by remember { mutableStateOf(listOf<FloatingHeart>()) }
    var nextHeartSeed by remember { mutableLongStateOf(1L) }
    val listState = rememberLazyListState()

    val quickReactions = remember { listOf("🔥 Hype", "🚀 To the Moon", "💎 Diamond", "👏 Bravo") }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Slate950.copy(alpha = 0.85f)),
                    startY = 420f
                )
            )
    ) {
        // Floating Hearts anchored near the Heart button (BottomEnd)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 74.dp, bottom = 92.dp)
        ) {
            floatingHearts.forEach { heart ->
                AnimatedHeart(
                    heart = heart,
                    onAnimationEnd = {
                        floatingHearts = floatingHearts.filterNot { it.id == heart.id }
                    }
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            if (elephantClubBadge != null && elephantClubBadge.isActive()) {
                Surface(
                    color = Gold500,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .testTag("livestream_elephant_club_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = "Elephant Club", tint = Slate950, modifier = Modifier.size(14.dp))
                        Text(
                            text = "ELEPHANT CLUB • Honored by ${elephantClubBadge.awardedBySenderName}",
                            color = Slate950,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            if (activeBattle != null && activeBattle.status == "ACTIVE") {
                Surface(
                    color = Slate900.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Gold500.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .padding(bottom = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${activeBattle.leftCreatorName}: %,d".format(activeBattle.leftScoreJap), color = Gold400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("BATTLE", color = Rose500, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${activeBattle.rightCreatorName}: %,d".format(activeBattle.rightScoreJap), color = Emerald400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        val total = (activeBattle.leftScoreJap + activeBattle.rightScoreJap).coerceAtLeast(1L)
                        LinearProgressIndicator(
                            progress = { activeBattle.leftScoreJap.toFloat() / total.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Gold400,
                            trackColor = Emerald400
                        )
                    }
                }
            }

            if (activeGoal != null) {
                Surface(
                    color = Slate900.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .padding(bottom = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(activeGoal.title, color = Slate50, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("%,d / %,d JAP".format(activeGoal.currentAmount, activeGoal.targetAmount), color = Emerald400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = { activeGoal.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Gold400,
                            trackColor = Slate800
                        )
                    }
                }
            }

            if (activeStreak != null && activeStreak.comboCount > 1 && System.currentTimeMillis() <= activeStreak.expiresAtEpochMs) {
                Surface(
                    color = Rose600.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Text(
                        text = "${activeStreak.giftName} x${activeStreak.comboCount} STREAK • %,d JAP".format(activeStreak.totalJapInStreak),
                        color = Slate50,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Verified Rewards & Engagement Pill
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(containerColor = Slate900.copy(alpha = 0.85f)),
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.Stars,
                            contentDescription = "Verified Solana Tips & Gifts",
                            tint = Gold400,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("Verified Tips & Gifts", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "${String.format("%.2f", earnedJap)} JAP",
                                color = Gold400,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                        }
                    }
                    Surface(
                        color = Rose600.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Favorite, contentDescription = null, tint = Rose500, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$heartCount", color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Live Chat Messages
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height(140.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    Surface(
                        color = if (msg.isSystem) Gold600.copy(alpha = 0.18f) else Slate950.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "${msg.username}: ",
                                color = if (msg.isSystem) Gold400 else Emerald400,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = msg.message,
                                color = if (msg.isSystem) msg.color else Slate50,
                                fontSize = 13.sp,
                                fontWeight = if (msg.isSystem) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick interactive reaction bar + Gift Sound Mute shortcut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Slate900.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (isGiftSoundMuted) Rose500 else Gold500.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clickable { onToggleGiftSoundMute() }
                        .testTag("livestream_gift_sound_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isGiftSoundMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Toggle gift sound",
                            tint = if (isGiftSoundMuted) Rose500 else Gold400,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(if (isGiftSoundMuted) "SFX Off" else "SFX On", color = Slate50, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                quickReactions.forEach { reaction ->
                    Surface(
                        color = Slate900.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Slate800),
                        modifier = Modifier.clickable { onSendMessage(reaction) }
                    ) {
                        Text(
                            text = reaction,
                            color = Slate50,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Interaction Controls Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .testTag("livestream_chat_input"),
                    placeholder = { Text("Say something live...", color = Slate400, fontSize = 13.sp) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Slate900.copy(alpha = 0.75f),
                        unfocusedContainerColor = Slate900.copy(alpha = 0.75f),
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    trailingIcon = {
                        if (inputText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    onSendMessage(inputText.trim())
                                    inputText = ""
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("livestream_chat_send_button")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send message", tint = Gold400)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (isMuted) Rose600 else Slate800.copy(alpha = 0.85f), CircleShape)
                        .testTag("livestream_mic_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isMuted) "Unmute microphone" else "Mute microphone",
                        tint = Slate50
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    onClick = onGiftClick,
                    color = Gold600,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("livestream_gifts_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.CardGiftcard,
                            contentDescription = "Live Gifts",
                            tint = Slate950,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Gifts",
                            color = Slate950,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = onTipClick,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Slate800.copy(alpha = 0.88f), CircleShape)
                        .testTag("livestream_tip_button")
                ) {
                    Icon(Icons.Default.Stars, contentDescription = "TIP WITH JAP", tint = Gold400)
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = {
                        val palette = listOf(Rose500, Gold400, Emerald400, Color(0xFFEC4899))
                        nextHeartSeed += 1L
                        floatingHearts = floatingHearts + FloatingHeart(
                            id = System.currentTimeMillis() + nextHeartSeed,
                            xOffset = Random.nextInt(-36, 36).toFloat(),
                            tint = palette[(nextHeartSeed % palette.size).toInt()]
                        )
                        onLikeSent()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Rose600, CircleShape)
                        .testTag("livestream_like_button")
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = "Send heart reaction", tint = Slate50)
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = onCloseClick,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Slate800.copy(alpha = 0.85f), CircleShape)
                        .testTag("livestream_end_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "End stream", tint = Slate50)
                }
            }
        }
    }
}

@Composable
fun AnimatedHeart(heart: FloatingHeart, onAnimationEnd: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "heart_transition")
    var triggered by remember { mutableStateOf(false) }

    LaunchedEffect(heart.id) {
        triggered = true
    }

    val yOffset by animateFloatAsState(
        targetValue = if (triggered) -420f else 0f,
        animationSpec = tween(durationMillis = 1600, easing = LinearOutSlowInEasing),
        finishedListener = { onAnimationEnd() },
        label = "heart_y"
    )

    val alpha by animateFloatAsState(
        targetValue = if (triggered) 0f else 1f,
        animationSpec = tween(durationMillis = 1600, easing = FastOutLinearInEasing),
        label = "heart_alpha"
    )

    val xWiggle by transition.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(350, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heart_wiggle"
    )

    Icon(
        imageVector = Icons.Default.Favorite,
        contentDescription = null,
        tint = heart.tint,
        modifier = Modifier
            .offset { IntOffset((heart.xOffset + xWiggle).toInt(), yOffset.toInt()) }
            .alpha(alpha)
            .size(32.dp)
    )
}

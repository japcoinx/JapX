package com.example.features.livestream.gifts.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.features.livestream.gifts.GiftCelebrationType
import com.example.features.livestream.gifts.LiveGiftDisplayEvent
import com.example.features.livestream.gifts.LiveGiftSoundEngine
import com.example.features.livestream.gifts.LiveGiftStore
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Purple400
import com.example.ui.theme.Purple600
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Non-blocking overlay stage rendering verified Live Gift animations, selective celebrations,
 * and THE GREAT ELEPHANT 12-15s grand celebration without obscuring livestream controls or stopping video.
 */
@Composable
fun GiftOverlayStage(
    queue: List<LiveGiftDisplayEvent>,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val activeEvent = queue.firstOrNull()

    LaunchedEffect(activeEvent?.eventId, reducedMotion) {
        if (activeEvent != null) {
            LiveGiftSoundEngine.playGiftSound(
                soundAssetKey = activeEvent.gift.soundAssetKey,
                priority = activeEvent.gift.priceJap >= 50_000L
            )
            val effectiveDuration = if (reducedMotion) {
                activeEvent.gift.durationMs.coerceAtMost(2_500L)
            } else {
                activeEvent.gift.durationMs.coerceIn(850L, 15_000L)
            }
            delay(effectiveDuration)
            LiveGiftStore.consumeDisplayEvent(activeEvent.eventId)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("gift_overlay_stage")
    ) {
        AnimatedVisibility(
            visible = activeEvent != null,
            enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.88f),
            exit = fadeOut(tween(320)),
            modifier = Modifier.fillMaxSize()
        ) {
            activeEvent?.let { event ->
                if (event.gift.celebrationType == GiftCelebrationType.GREAT_ELEPHANT_EXTRAVAGANZA) {
                    GreatElephantCelebrationOverlay(
                        event = event,
                        reducedMotion = reducedMotion
                    )
                } else {
                    StandardAndTieredGiftOverlay(
                        event = event,
                        reducedMotion = reducedMotion
                    )
                }
            }
        }
    }
}

@Composable
private fun StandardAndTieredGiftOverlay(
    event: LiveGiftDisplayEvent,
    reducedMotion: Boolean
) {
    val transition = rememberInfiniteTransition(label = "tier_fx_${event.eventId}")
    val particleProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (reducedMotion) 2400 else 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_progress"
    )
    val floatY by transition.animateFloat(
        initialValue = 8f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_y"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Optional subtle non-blocking cinematic tint for higher tiers (never stops live video)
        if (event.gift.celebrationConfig.dimOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Slate950.copy(alpha = 0.24f))
            )
        }

        // Selective celebration particles (kept above the bottom controls & centered nicely)
        if (!reducedMotion && event.gift.celebrationType != GiftCelebrationType.NONE) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (event.gift.celebrationType) {
                    GiftCelebrationType.SPARKLE_BURST -> drawSparkleBurst(size, particleProgress, Gold400, Emerald400)
                    GiftCelebrationType.FLAME_BURST -> drawFlameEmbers(size, particleProgress)
                    GiftCelebrationType.GOLDEN_SHOCKWAVE -> drawGoldenShockwave(size, particleProgress)
                    GiftCelebrationType.ROCKET_LAUNCH -> drawRocketFireworks(size, particleProgress)
                    GiftCelebrationType.COIN_SHOWER -> drawCoinAndConfettiShower(size, particleProgress, includeConfetti = true)
                    GiftCelebrationType.SKY_LIGHT_BURST -> drawSkyRaysAndSparkles(size, particleProgress)
                    GiftCelebrationType.DRAGON_FIRE -> drawDragonFireBurst(size, particleProgress)
                    GiftCelebrationType.COSMIC_PORTAL -> drawCosmicPortal(size, particleProgress)
                    GiftCelebrationType.NONE, GiftCelebrationType.GREAT_ELEPHANT_EXTRAVAGANZA -> Unit
                }
            }
        }

        // Compact floating gift showcase positioned in upper-middle stage so face & bottom controls stay clear
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val heroSize = when {
                event.gift.priceJap >= 50_000L -> 116.dp
                event.gift.priceJap >= 2_500L -> 96.dp
                event.gift.priceJap >= 250L -> 78.dp
                else -> 64.dp
            }

            Box(
                modifier = Modifier.offset {
                    IntOffset(0, if (reducedMotion) 0 else floatY.toInt())
                },
                contentAlignment = Alignment.Center
            ) {
                LiveGiftArtworkBadge(
                    giftId = event.gift.giftId,
                    size = heroSize,
                    animate = !reducedMotion
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                color = Slate950.copy(alpha = 0.84f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, Gold500.copy(alpha = 0.78f)),
                modifier = Modifier.testTag("gift_event_banner_${event.gift.giftId}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Verified Solana Gift",
                        tint = Emerald400,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = event.senderDisplayName,
                                color = Slate50,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "sent ${event.quantity}x ${event.gift.name}",
                                color = Gold400,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                            if (event.streakCombo > 1) {
                                Surface(
                                    color = Rose500,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "x${event.streakCombo} COMBO",
                                        color = Slate50,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "%,d JAP • Verified Solana".format(event.totalPriceJap),
                            color = Slate300,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Signature 13.5-second Celebration for THE GREAT ELEPHANT (500,000 JAP).
 * Choreographed entrance -> trunk trumpet + radial $JAP burst -> popping champagne & fireworks ->
 * creator Elephant Club recognition -> smooth exit, never locking controls or halting video.
 */
@Composable
fun GreatElephantCelebrationOverlay(
    event: LiveGiftDisplayEvent,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    var elapsedSec by remember(event.eventId) { mutableFloatStateOf(0f) }

    LaunchedEffect(event.eventId, reducedMotion) {
        val totalSec = if (reducedMotion) 2.5f else (event.gift.durationMs / 1000f).coerceIn(12f, 15f)
        val stepMs = 80L
        var current = 0f
        while (current < totalSec) {
            delay(stepMs)
            current += stepMs / 1000f
            elapsedSec = current
        }
    }

    val transition = rememberInfiniteTransition(label = "elephant_loop_${event.eventId}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "elephant_phase"
    )
    val stompScale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "elephant_stomp"
    )

    val fadeOutAlpha = if (!reducedMotion && elapsedSec > 11.8f) {
        (1f - (elapsedSec - 11.8f) / 1.7f).coerceIn(0f, 1f)
    } else 1f

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(fadeOutAlpha)
            .testTag("great_elephant_celebration_overlay")
    ) {
        // Brief dramatic vignette while keeping camera video visible underneath
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Slate950.copy(alpha = 0.18f),
                            Slate950.copy(alpha = 0.48f)
                        )
                    )
                )
        )

        if (!reducedMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawGoldenShockwave(size, phase)
                drawRocketFireworks(size, (phase + 0.35f) % 1f)
                drawCoinAndConfettiShower(size, phase, includeConfetti = true)
                drawChampagnePopBottles(size, phase)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Royal entrance announcement pill
            Surface(
                color = Gold500,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, Slate50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Celebration, contentDescription = null, tint = Slate950, modifier = Modifier.size(16.dp))
                    Text(
                        text = "THE GREAT ELEPHANT!",
                        color = Slate950,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp
                    )
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Slate950, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Hero 3D Great Elephant medallion with radial gold halo
            val entranceOffset = if (reducedMotion) 0f else ((1f - (elapsedSec / 1.4f).coerceIn(0f, 1f)) * -220f)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = entranceOffset
                        scaleX = if (reducedMotion) 1f else stompScale
                        scaleY = if (reducedMotion) 1f else stompScale
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Gold400.copy(alpha = 0.42f), Color.Transparent)
                            )
                        )
                )
                LiveGiftArtworkBadge(
                    giftId = "great_elephant",
                    size = 138.dp,
                    animate = !reducedMotion
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                color = Slate950.copy(alpha = 0.9f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, Gold400)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${event.senderDisplayName} sent %,d JAP to ${event.creatorDisplayName}".format(event.totalPriceJap),
                        color = Slate50,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = Emerald400, modifier = Modifier.size(14.dp))
                        Text(
                            text = "ELEPHANT CLUB BADGE UNLOCKED • SOLANA VERIFIED",
                            color = Gold400,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSparkleBurst(size: Size, p: Float, primary: Color, secondary: Color) {
    val cx = size.width / 2f
    val cy = size.height * 0.28f
    for (i in 0 until 14) {
        val angle = (i * 25.7f + p * 120f) * PI / 180.0
        val dist = size.minDimension * (0.12f + p * 0.28f)
        val x = cx + cos(angle).toFloat() * dist
        val y = cy + sin(angle).toFloat() * dist
        drawCircle(
            color = (if (i % 2 == 0) primary else secondary).copy(alpha = (1f - p * 0.65f)),
            radius = 5f + (i % 3) * 2.5f,
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawFlameEmbers(size: Size, p: Float) {
    for (i in 0 until 18) {
        val x = size.width * (0.15f + ((i * 37) % 70) / 100f)
        val y = size.height * 0.65f - ((p + i * 0.08f) % 1f) * size.height * 0.52f
        val color = if (i % 2 == 0) Gold400 else Rose500
        drawCircle(color.copy(alpha = 0.78f), radius = 6f + (i % 4) * 2f, center = Offset(x, y))
    }
}

private fun DrawScope.drawGoldenShockwave(size: Size, p: Float) {
    val center = Offset(size.width / 2f, size.height * 0.28f)
    val maxR = size.minDimension * 0.48f
    drawCircle(
        color = Gold400.copy(alpha = (1f - p) * 0.65f),
        radius = 40f + p * maxR,
        center = center,
        style = Stroke(width = 6f)
    )
    drawCircle(
        color = Emerald400.copy(alpha = (1f - ((p + 0.4f) % 1f)) * 0.45f),
        radius = 30f + ((p + 0.4f) % 1f) * maxR,
        center = center,
        style = Stroke(width = 4f)
    )
}

private fun DrawScope.drawRocketFireworks(size: Size, p: Float) {
    val centers = listOf(
        Offset(size.width * 0.22f, size.height * 0.2f),
        Offset(size.width * 0.78f, size.height * 0.22f),
        Offset(size.width * 0.5f, size.height * 0.14f)
    )
    centers.forEachIndexed { idx, c ->
        val localP = (p + idx * 0.3f) % 1f
        for (ray in 0 until 12) {
            val ang = ray * 30.0 * PI / 180.0
            val r = localP * size.minDimension * 0.22f
            val end = Offset(c.x + cos(ang).toFloat() * r, c.y + sin(ang).toFloat() * r)
            val col = when ((ray + idx) % 3) {
                0 -> Gold400
                1 -> Rose400
                else -> Emerald400
            }
            drawLine(
                color = col.copy(alpha = (1f - localP).coerceIn(0f, 1f)),
                start = Offset(c.x + cos(ang).toFloat() * r * 0.4f, c.y + sin(ang).toFloat() * r * 0.4f),
                end = end,
                strokeWidth = 4.5f,
                cap = StrokeCap.Round
            )
            drawCircle(col.copy(alpha = (1f - localP).coerceIn(0f, 1f)), radius = 4f, center = end)
        }
    }
}

private fun DrawScope.drawCoinAndConfettiShower(size: Size, p: Float, includeConfetti: Boolean) {
    val palette = listOf(Gold400, Emerald400, Rose500, Purple400, Slate50)
    for (i in 0 until 24) {
        val x = size.width * ((i * 19 + 7) % 94 + 3) / 100f
        val y = ((p + (i * 0.13f)) % 1f) * size.height * 0.78f
        if (i % 3 == 0) {
            // Golden $JAP coin
            drawCircle(Gold400.copy(alpha = 0.88f), radius = 10f, center = Offset(x, y))
            drawCircle(Gold600, radius = 6f, center = Offset(x, y), style = Stroke(2f))
        } else if (includeConfetti) {
            drawRoundRect(
                color = palette[i % palette.size].copy(alpha = 0.82f),
                topLeft = Offset(x, y),
                size = Size(10f, 18f),
                cornerRadius = CornerRadius(3f)
            )
        }
    }
}

private fun DrawScope.drawSkyRaysAndSparkles(size: Size, p: Float) {
    val origin = Offset(size.width / 2f, 0f)
    for (i in -2..2) {
        val targetX = size.width * (0.5f + i * 0.18f)
        drawLine(
            color = Gold400.copy(alpha = 0.22f * (0.6f + 0.4f * sin(p * 2f * PI).toFloat())),
            start = origin,
            end = Offset(targetX, size.height * 0.52f),
            strokeWidth = 28f,
            cap = StrokeCap.Round
        )
    }
    drawSparkleBurst(size, p, Gold400, Color(0xFF38BDF8))
}

private fun DrawScope.drawDragonFireBurst(size: Size, p: Float) {
    drawFlameEmbers(size, p)
    drawGoldenShockwave(size, p)
}

private fun DrawScope.drawCosmicPortal(size: Size, p: Float) {
    val center = Offset(size.width / 2f, size.height * 0.26f)
    rotate(degrees = p * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(listOf(Purple400, Gold400, Emerald400, Purple600, Purple400)),
            radius = size.minDimension * 0.28f,
            center = center,
            style = Stroke(width = 10f)
        )
    }
    drawRocketFireworks(size, p)
}

private fun DrawScope.drawChampagnePopBottles(size: Size, p: Float) {
    // Left & right popping champagne silhouettes at upper edges with golden foam arcs
    listOf(
        Pair(Offset(size.width * 0.13f, size.height * 0.34f), 28f),
        Pair(Offset(size.width * 0.87f, size.height * 0.34f), -28f)
    ).forEach { (pos, deg) ->
        rotate(degrees = deg, pivot = pos) {
            drawRoundRect(
                color = Color(0xFF065F46),
                topLeft = Offset(pos.x - 14f, pos.y - 26f),
                size = Size(28f, 52f),
                cornerRadius = CornerRadius(8f)
            )
            drawRoundRect(
                color = Gold400,
                topLeft = Offset(pos.x - 7f, pos.y - 42f),
                size = Size(14f, 18f),
                cornerRadius = CornerRadius(4f)
            )
        }
        val foamDist = p * 68f
        drawCircle(Gold400.copy(alpha = 1f - p * 0.6f), radius = 6f, center = Offset(pos.x, pos.y - 46f - foamDist))
        drawCircle(Slate50.copy(alpha = 1f - p * 0.6f), radius = 4f, center = Offset(pos.x + (if (deg > 0) 14f else -14f), pos.y - 54f - foamDist * 0.8f))
    }
}

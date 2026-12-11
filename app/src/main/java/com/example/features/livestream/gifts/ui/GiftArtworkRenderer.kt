package com.example.features.livestream.gifts.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Purple400
import com.example.ui.theme.Purple600
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Rose600
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original 3D-style JapX-branded artwork renderer for all 15 Live Gifts.
 * Pairs the 5 high-detail generated 3D renders with custom multi-layered volumetric Canvas
 * illustrations (radial highlights, specular rims, $JAP coin accents, and subtle JapX medallion).
 */
@Composable
fun LiveGiftArtworkBadge(
    giftId: String,
    size: Dp = 64.dp,
    animate: Boolean = true,
    showJapWatermark: Boolean = true,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "gift_art_$giftId")
    val pulse by if (animate) {
        transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gift_pulse"
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    val shimmerAngle by if (animate) {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gift_shimmer"
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val drawableRes = when (giftId) {
        "jap_blossom" -> R.drawable.img_gift_jap_blossom_1796889777765
        "royal_lion" -> R.drawable.img_gift_royal_lion_1796889794060
        "dragon_spirit" -> R.drawable.img_gift_dragon_spirit_1796889778028
        "galaxy_throne" -> R.drawable.img_gift_galaxy_throne_1796889774449
        "great_elephant" -> R.drawable.img_gift_great_elephant_1796889775814
        else -> null
    }

    val rimBrush = when (giftId) {
        "great_elephant", "galaxy_throne" -> Brush.sweepGradient(
            listOf(Gold400, Purple400, Gold500, Emerald400, Gold400)
        )
        "dragon_spirit", "phoenix_flame", "heart_of_jap" -> Brush.linearGradient(
            listOf(Gold400, Rose500, Gold600)
        )
        else -> Brush.linearGradient(
            listOf(Gold400, Gold600, Emerald400)
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            },
        contentAlignment = Alignment.Center
    ) {
        if (drawableRes != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Gold500.copy(alpha = 0.25f), Slate900, Slate950)
                        )
                    )
                    .border(width = (size.value * 0.045f).coerceAtLeast(1.5f).dp, brush = rimBrush, shape = CircleShape)
            ) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = giftId,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Glossy 3D top specular highlight + orbiting JAP sparkle
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawOval(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent)
                        ),
                        topLeft = Offset(this.size.width * 0.16f, this.size.height * 0.06f),
                        size = Size(this.size.width * 0.68f, this.size.height * 0.26f)
                    )
                    if (animate) {
                        val rad = (shimmerAngle * PI / 180.0)
                        val px = this.size.width * 0.5f + cos(rad).toFloat() * this.size.width * 0.42f
                        val py = this.size.height * 0.5f + sin(rad).toFloat() * this.size.height * 0.42f
                        drawCircle(Gold400, radius = this.size.minDimension * 0.045f, center = Offset(px, py))
                    }
                }
            }
        } else {
            // Volumetric 3D-shaded custom Canvas artwork on dark obsidian medallion with JapX golden accents
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .border(width = (size.value * 0.04f).coerceAtLeast(1.5f).dp, brush = rimBrush, shape = CircleShape)
            ) {
                val w = this.size.width
                val h = this.size.height
                val c = Offset(w / 2f, h / 2f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF1E293B), Slate900, Slate950),
                        center = Offset(w * 0.35f, h * 0.3f),
                        radius = w * 0.78f
                    )
                )

                // Golden JAP dust particles around medallion
                drawJapDustParticles(w, h, shimmerAngle)

                when (giftId) {
                    "golden_butterfly" -> draw3DGoldenButterfly(c, w)
                    "creator_crown" -> draw3DCreatorCrown(c, w)
                    "rhythm_drum" -> draw3DRhythmDrum(c, w)
                    "phoenix_flame" -> draw3DPhoenixFlame(c, w)
                    "heart_of_jap" -> draw3DHeartOfJap(c, w)
                    "japx_rocket" -> draw3DJapXRocket(c, w)
                    "ocean_voyager" -> draw3DOceanVoyager(c, w)
                    "treasure_drop" -> draw3DTreasureDrop(c, w)
                    "sky_emperor" -> draw3DSkyEmperor(c, w)
                    "tree_of_life" -> draw3DTreeOfLife(c, w)
                    else -> draw3DCreatorCrown(c, w)
                }

                // Top 3D glass rim highlight
                drawArc(
                    color = Color.White.copy(alpha = 0.28f),
                    startAngle = 210f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(w * 0.08f, h * 0.08f),
                    size = Size(w * 0.84f, h * 0.84f),
                    style = Stroke(width = w * 0.03f, cap = StrokeCap.Round)
                )
            }
        }

        if (showJapWatermark && size >= 48.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .background(Slate950.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
                    .border(0.75.dp, Gold400.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "JX",
                    color = Gold400,
                    fontSize = (size.value * 0.14f).coerceIn(7f, 11f).sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

private fun DrawScope.drawJapDustParticles(w: Float, h: Float, phaseDeg: Float) {
    val pts = listOf(
        Offset(w * 0.2f, h * 0.22f),
        Offset(w * 0.82f, h * 0.26f),
        Offset(w * 0.18f, h * 0.76f),
        Offset(w * 0.8f, h * 0.74f)
    )
    pts.forEachIndexed { idx, p ->
        val rad = ((phaseDeg + idx * 90f) * PI / 180.0)
        val dx = cos(rad).toFloat() * w * 0.025f
        val dy = sin(rad).toFloat() * h * 0.025f
        drawCircle(
            color = if (idx % 2 == 0) Gold400.copy(alpha = 0.85f) else Emerald400.copy(alpha = 0.7f),
            radius = w * 0.024f,
            center = Offset(p.x + dx, p.y + dy)
        )
    }
}

private fun DrawScope.draw3DGoldenButterfly(c: Offset, w: Float) {
    val wingBrush = Brush.radialGradient(
        colors = listOf(Color(0xFFFEF08A), Gold400, Gold600),
        center = Offset(c.x - w * 0.12f, c.y - w * 0.1f),
        radius = w * 0.42f
    )
    val leftUpper = Path().apply {
        moveTo(c.x, c.y)
        cubicTo(c.x - w * 0.34f, c.y - w * 0.34f, c.x - w * 0.38f, c.y + w * 0.02f, c.x - w * 0.04f, c.y + w * 0.05f)
        close()
    }
    val rightUpper = Path().apply {
        moveTo(c.x, c.y)
        cubicTo(c.x + w * 0.34f, c.y - w * 0.34f, c.x + w * 0.38f, c.y + w * 0.02f, c.x + w * 0.04f, c.y + w * 0.05f)
        close()
    }
    val leftLower = Path().apply {
        moveTo(c.x, c.y + w * 0.03f)
        cubicTo(c.x - w * 0.28f, c.y + w * 0.06f, c.x - w * 0.24f, c.y + w * 0.32f, c.x - w * 0.02f, c.y + w * 0.16f)
        close()
    }
    val rightLower = Path().apply {
        moveTo(c.x, c.y + w * 0.03f)
        cubicTo(c.x + w * 0.28f, c.y + w * 0.06f, c.x + w * 0.24f, c.y + w * 0.32f, c.x + w * 0.02f, c.y + w * 0.16f)
        close()
    }
    listOf(leftUpper, rightUpper, leftLower, rightLower).forEach {
        drawPath(it, brush = wingBrush)
        drawPath(it, color = Color.White.copy(alpha = 0.45f), style = Stroke(width = w * 0.015f))
    }
    drawRoundRect(
        color = Slate950,
        topLeft = Offset(c.x - w * 0.025f, c.y - w * 0.16f),
        size = Size(w * 0.05f, w * 0.34f),
        cornerRadius = CornerRadius(w * 0.025f)
    )
    drawCircle(Gold400, radius = w * 0.035f, center = Offset(c.x, c.y - w * 0.18f))
}

private fun DrawScope.draw3DCreatorCrown(c: Offset, w: Float) {
    val crown = Path().apply {
        moveTo(c.x - w * 0.27f, c.y + w * 0.16f)
        lineTo(c.x - w * 0.3f, c.y - w * 0.12f)
        lineTo(c.x - w * 0.12f, c.y + w * 0.02f)
        lineTo(c.x, c.y - w * 0.24f)
        lineTo(c.x + w * 0.12f, c.y + w * 0.02f)
        lineTo(c.x + w * 0.3f, c.y - w * 0.12f)
        lineTo(c.x + w * 0.27f, c.y + w * 0.16f)
        close()
    }
    drawPath(
        crown,
        brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), Gold400, Gold600))
    )
    drawPath(crown, color = Color.White.copy(alpha = 0.4f), style = Stroke(width = w * 0.018f))
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(Gold600, Gold400, Gold600)),
        topLeft = Offset(c.x - w * 0.28f, c.y + w * 0.15f),
        size = Size(w * 0.56f, w * 0.09f),
        cornerRadius = CornerRadius(w * 0.04f)
    )
    // Jewels
    drawCircle(Rose500, radius = w * 0.042f, center = Offset(c.x, c.y + w * 0.04f))
    drawCircle(Emerald400, radius = w * 0.03f, center = Offset(c.x - w * 0.17f, c.y + w * 0.06f))
    drawCircle(Emerald400, radius = w * 0.03f, center = Offset(c.x + w * 0.17f, c.y + w * 0.06f))
}

private fun DrawScope.draw3DRhythmDrum(c: Offset, w: Float) {
    // 3D drum body
    drawRoundRect(
        brush = Brush.horizontalGradient(listOf(Rose600, Rose400, Rose600)),
        topLeft = Offset(c.x - w * 0.26f, c.y - w * 0.08f),
        size = Size(w * 0.52f, w * 0.3f),
        cornerRadius = CornerRadius(w * 0.08f)
    )
    // Top drum head
    drawOval(
        brush = Brush.radialGradient(listOf(Slate50, Color(0xFFE2E8F0), Gold400)),
        topLeft = Offset(c.x - w * 0.26f, c.y - w * 0.17f),
        size = Size(w * 0.52f, w * 0.18f)
    )
    drawOval(
        color = Gold500,
        topLeft = Offset(c.x - w * 0.26f, c.y - w * 0.17f),
        size = Size(w * 0.52f, w * 0.18f),
        style = Stroke(width = w * 0.025f)
    )
    // Crossed golden drumsticks
    drawLine(Gold400, Offset(c.x - w * 0.28f, c.y - w * 0.28f), Offset(c.x + w * 0.08f, c.y - w * 0.06f), strokeWidth = w * 0.032f, cap = StrokeCap.Round)
    drawLine(Gold400, Offset(c.x + w * 0.28f, c.y - w * 0.28f), Offset(c.x - w * 0.08f, c.y - w * 0.06f), strokeWidth = w * 0.032f, cap = StrokeCap.Round)
}

private fun DrawScope.draw3DPhoenixFlame(c: Offset, w: Float) {
    val outer = Path().apply {
        moveTo(c.x, c.y - w * 0.34f)
        cubicTo(c.x + w * 0.26f, c.y - w * 0.12f, c.x + w * 0.32f, c.y + w * 0.28f, c.x, c.y + w * 0.32f)
        cubicTo(c.x - w * 0.32f, c.y + w * 0.28f, c.x - w * 0.26f, c.y - w * 0.12f, c.x, c.y - w * 0.34f)
        close()
    }
    drawPath(outer, brush = Brush.verticalGradient(listOf(Gold400, Gold600, Rose600)))
    val inner = Path().apply {
        moveTo(c.x, c.y - w * 0.16f)
        cubicTo(c.x + w * 0.15f, c.y - w * 0.02f, c.x + w * 0.16f, c.y + w * 0.2f, c.x, c.y + w * 0.25f)
        cubicTo(c.x - w * 0.16f, c.y + w * 0.2f, c.x - w * 0.15f, c.y - w * 0.02f, c.x, c.y - w * 0.16f)
        close()
    }
    drawPath(inner, brush = Brush.verticalGradient(listOf(Color(0xFFFEF9C3), Gold400)))
}

private fun DrawScope.draw3DHeartOfJap(c: Offset, w: Float) {
    val heart = Path().apply {
        moveTo(c.x, c.y + w * 0.28f)
        cubicTo(c.x - w * 0.38f, c.y + w * 0.05f, c.x - w * 0.34f, c.y - w * 0.28f, c.x, c.y - w * 0.08f)
        cubicTo(c.x + w * 0.34f, c.y - w * 0.28f, c.x + w * 0.38f, c.y + w * 0.05f, c.x, c.y + w * 0.28f)
        close()
    }
    drawPath(heart, brush = Brush.radialGradient(listOf(Rose400, Rose600, Color(0xFF881337)), center = Offset(c.x - w * 0.08f, c.y - w * 0.1f)))
    drawPath(heart, color = Gold400, style = Stroke(width = w * 0.024f))
    drawCircle(Gold400, radius = w * 0.06f, center = Offset(c.x - w * 0.1f, c.y - w * 0.08f), alpha = 0.6f)
}

private fun DrawScope.draw3DJapXRocket(c: Offset, w: Float) {
    rotate(degrees = -35f, pivot = c) {
        // Exhaust flame
        val exhaust = Path().apply {
            moveTo(c.x - w * 0.07f, c.y + w * 0.18f)
            lineTo(c.x, c.y + w * 0.36f)
            lineTo(c.x + w * 0.07f, c.y + w * 0.18f)
            close()
        }
        drawPath(exhaust, brush = Brush.verticalGradient(listOf(Gold400, Rose500)))
        // Fins
        val leftFin = Path().apply {
            moveTo(c.x - w * 0.1f, c.y + w * 0.06f)
            lineTo(c.x - w * 0.22f, c.y + w * 0.2f)
            lineTo(c.x - w * 0.09f, c.y + w * 0.18f)
            close()
        }
        val rightFin = Path().apply {
            moveTo(c.x + w * 0.1f, c.y + w * 0.06f)
            lineTo(c.x + w * 0.22f, c.y + w * 0.2f)
            lineTo(c.x + w * 0.09f, c.y + w * 0.18f)
            close()
        }
        drawPath(leftFin, color = Gold500)
        drawPath(rightFin, color = Gold500)
        // Fuselage
        val body = Path().apply {
            moveTo(c.x, c.y - w * 0.3f)
            cubicTo(c.x + w * 0.16f, c.y - w * 0.1f, c.x + w * 0.14f, c.y + w * 0.18f, c.x + w * 0.09f, c.y + w * 0.2f)
            lineTo(c.x - w * 0.09f, c.y + w * 0.2f)
            cubicTo(c.x - w * 0.14f, c.y + w * 0.18f, c.x - w * 0.16f, c.y - w * 0.1f, c.x, c.y - w * 0.3f)
            close()
        }
        drawPath(body, brush = Brush.horizontalGradient(listOf(Slate300, Slate50, Gold400)))
        drawCircle(Emerald400, radius = w * 0.055f, center = Offset(c.x, c.y - w * 0.04f))
        drawCircle(Gold500, radius = w * 0.055f, center = Offset(c.x, c.y - w * 0.04f), style = Stroke(width = w * 0.015f))
    }
}

private fun DrawScope.draw3DOceanVoyager(c: Offset, w: Float) {
    // Ocean waves
    drawArc(
        color = Color(0xFF38BDF8),
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(c.x - w * 0.34f, c.y + w * 0.12f),
        size = Size(w * 0.68f, w * 0.18f),
        style = Stroke(width = w * 0.04f, cap = StrokeCap.Round)
    )
    // Golden hull
    val hull = Path().apply {
        moveTo(c.x - w * 0.28f, c.y + w * 0.1f)
        lineTo(c.x + w * 0.28f, c.y + w * 0.1f)
        lineTo(c.x + w * 0.18f, c.y + w * 0.22f)
        lineTo(c.x - w * 0.18f, c.y + w * 0.22f)
        close()
    }
    drawPath(hull, brush = Brush.horizontalGradient(listOf(Gold600, Gold400, Gold600)))
    // Main sail + jib
    val mainSail = Path().apply {
        moveTo(c.x, c.y - w * 0.28f)
        lineTo(c.x + w * 0.24f, c.y + w * 0.07f)
        lineTo(c.x, c.y + w * 0.07f)
        close()
    }
    val jibSail = Path().apply {
        moveTo(c.x - w * 0.03f, c.y - w * 0.2f)
        lineTo(c.x - w * 0.22f, c.y + w * 0.07f)
        lineTo(c.x - w * 0.03f, c.y + w * 0.07f)
        close()
    }
    drawPath(mainSail, brush = Brush.verticalGradient(listOf(Slate50, Color(0xFFBAE6FD))))
    drawPath(jibSail, brush = Brush.verticalGradient(listOf(Gold400, Gold600)))
}

private fun DrawScope.draw3DTreasureDrop(c: Offset, w: Float) {
    // 3D Chest base
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Gold500, Color(0xFF78350F))),
        topLeft = Offset(c.x - w * 0.26f, c.y - w * 0.02f),
        size = Size(w * 0.52f, w * 0.24f),
        cornerRadius = CornerRadius(w * 0.04f)
    )
    // Open lid
    drawArc(
        brush = Brush.verticalGradient(listOf(Gold400, Gold600)),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(c.x - w * 0.26f, c.y - w * 0.22f),
        size = Size(w * 0.52f, w * 0.24f)
    )
    // Overflowing JAP golden coins
    listOf(
        Offset(c.x - w * 0.14f, c.y - w * 0.02f),
        Offset(c.x, c.y - w * 0.06f),
        Offset(c.x + w * 0.14f, c.y - w * 0.02f),
        Offset(c.x - w * 0.06f, c.y - w * 0.11f),
        Offset(c.x + w * 0.08f, c.y - w * 0.11f)
    ).forEach { center ->
        drawCircle(Gold400, radius = w * 0.065f, center = center)
        drawCircle(Color(0xFFFEF08A), radius = w * 0.035f, center = Offset(center.x - w * 0.01f, center.y - w * 0.01f))
    }
}

private fun DrawScope.draw3DSkyEmperor(c: Offset, w: Float) {
    val wings = Path().apply {
        moveTo(c.x, c.y - w * 0.04f)
        cubicTo(c.x - w * 0.18f, c.y - w * 0.28f, c.x - w * 0.36f, c.y - w * 0.2f, c.x - w * 0.34f, c.y + w * 0.02f)
        lineTo(c.x - w * 0.12f, c.y + w * 0.08f)
        lineTo(c.x, c.y + w * 0.24f)
        lineTo(c.x + w * 0.12f, c.y + w * 0.08f)
        lineTo(c.x + w * 0.34f, c.y + w * 0.02f)
        cubicTo(c.x + w * 0.36f, c.y - w * 0.2f, c.x + w * 0.18f, c.y - w * 0.28f, c.x, c.y - w * 0.04f)
        close()
    }
    drawPath(wings, brush = Brush.radialGradient(listOf(Color(0xFFFEF08A), Gold400, Gold600)))
    drawCircle(Slate50, radius = w * 0.075f, center = Offset(c.x, c.y - w * 0.12f))
    drawCircle(Gold500, radius = w * 0.035f, center = Offset(c.x, c.y - w * 0.12f))
}

private fun DrawScope.draw3DTreeOfLife(c: Offset, w: Float) {
    // Trunk
    val trunk = Path().apply {
        moveTo(c.x - w * 0.06f, c.y + w * 0.26f)
        lineTo(c.x - w * 0.03f, c.y - w * 0.02f)
        lineTo(c.x + w * 0.03f, c.y - w * 0.02f)
        lineTo(c.x + w * 0.06f, c.y + w * 0.26f)
        close()
    }
    drawPath(trunk, brush = Brush.verticalGradient(listOf(Gold500, Color(0xFF78350F))))
    // Layered glowing emerald-gold canopy
    drawCircle(
        brush = Brush.radialGradient(listOf(Emerald400, Emerald600)),
        radius = w * 0.22f,
        center = Offset(c.x, c.y - w * 0.12f)
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(Emerald400, Emerald600)),
        radius = w * 0.15f,
        center = Offset(c.x - w * 0.15f, c.y - w * 0.03f)
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(Emerald400, Emerald600)),
        radius = w * 0.15f,
        center = Offset(c.x + w * 0.15f, c.y - w * 0.03f)
    )
    // Golden fruit orbs
    drawCircle(Gold400, radius = w * 0.035f, center = Offset(c.x - w * 0.09f, c.y - w * 0.14f))
    drawCircle(Gold400, radius = w * 0.035f, center = Offset(c.x + w * 0.1f, c.y - w * 0.1f))
    drawCircle(Gold400, radius = w * 0.035f, center = Offset(c.x, c.y - w * 0.22f))
}

package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate800

@Composable
fun AnimatedFollowButton(
    isFollowing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    unfollowedWidth: Dp = 80.dp,
    followedWidth: Dp = 100.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 10.sp,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
) {
    val targetColor = if (isFollowing) Slate800 else Gold500
    val targetWidth = if (isFollowing) followedWidth else unfollowedWidth
    
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 300),
        label = "FollowButtonColor"
    )
    
    val animatedWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = tween(durationMillis = 300),
        label = "FollowButtonWidth"
    )

    Button(
        onClick = onClick,
        modifier = modifier.height(height).width(animatedWidth),
        contentPadding = contentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = animatedColor,
            contentColor = Slate50
        ),
        shape = shape
    ) {
        AnimatedContent(
            targetState = isFollowing,
            transitionSpec = {
                if (targetState) {
                    (slideInVertically { height -> height } + fadeIn()).togetherWith(slideOutVertically { height -> -height } + fadeOut())
                } else {
                    (slideInVertically { height -> -height } + fadeIn()).togetherWith(slideOutVertically { height -> height } + fadeOut())
                }.using(
                    SizeTransform(clip = false)
                )
            },
            label = "FollowButtonText"
        ) { following ->
            Text(
                text = if (following) "Following" else "Follow",
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

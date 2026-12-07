package com.example.features.pulse.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.data.formatCompactCount
import com.example.core.network.CreatorPulseAnalyticsDto
import com.example.core.pulse.FeedSourceBucket
import com.example.core.pulse.PulseAiUiState
import com.example.core.pulse.PulseFeedAllocation
import com.example.core.pulse.PulseRankedItem
import com.example.core.pulse.PulseTopic
import com.example.core.pulse.ViralDistributionStage
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold600
import com.example.ui.theme.Purple400
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlin.math.roundToInt

@Composable
fun PulseAllocationCard(
    allocation: PulseFeedAllocation,
    modifier: Modifier = Modifier
) {
    val segments = listOf(
        Triple("Interests ${(allocation.personalInterests * 100).roundToInt()}%", allocation.personalInterests, Gold500),
        Triple("Trending ${(allocation.trendingTopics * 100).roundToInt()}%", allocation.trendingTopics, Emerald500),
        Triple("New Creators ${(allocation.newCreators * 100).roundToInt()}%", allocation.newCreators, Color(0xFF38BDF8)),
        Triple("Following ${(allocation.followedCreators * 100).roundToInt()}%", allocation.followedCreators, Purple400),
        Triple("Surprise ${(allocation.surpriseDiscovery * 100).roundToInt()}%", allocation.surpriseDiscovery, Color(0xFFFE2C55))
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = BorderStroke(1.dp, Slate800),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = Gold400, modifier = Modifier.size(18.dp))
                    Text("Hybrid Feed Mix · Global V1", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text("New Creator Boost", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
            ) {
                segments.forEach { (_, weight, color) ->
                    Box(
                        modifier = Modifier
                            .weight(weight.coerceAtLeast(0.05f))
                            .height(10.dp)
                            .background(color)
                    )
                }
            }

            PulseWrapRow(
                horizontalSpacing = 10.dp,
                verticalSpacing = 6.dp
            ) {
                segments.forEach { (label, _, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Text(label, color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun PulseRankedPostCard(
    item: PulseRankedItem,
    onWatchClick: () -> Unit,
    onHideClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bucketColor = when (item.bucket) {
        FeedSourceBucket.PERSONAL_INTERESTS -> Gold400
        FeedSourceBucket.TRENDING_TOPICS -> Emerald400
        FeedSourceBucket.NEW_CREATORS -> Color(0xFF38BDF8)
        FeedSourceBucket.FOLLOWED_CREATORS -> Purple400
        FeedSourceBucket.SURPRISE_DISCOVERY -> Color(0xFFFE2C55)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onWatchClick() }
            .testTag("pulse_post_card_${item.video.id}"),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = BorderStroke(1.dp, Slate800),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .background(bucketColor.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                            .border(1.dp, bucketColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(item.bucket.label, color = bucketColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(item.topic.name, color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .background(Gold500.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Pulse ${item.normalizedScorePercent}",
                            color = Gold400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onHideClick,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("pulse_hide_button_${item.video.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "Hide post",
                            tint = Slate400,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Text(
                text = "${item.video.authorName} · ${item.regionTag}",
                color = Slate100,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = item.video.description,
                color = Slate300,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    PulseMiniStat(Icons.Default.Visibility, formatCompactCount(item.video.viewsCount))
                    PulseMiniStat(Icons.Default.Favorite, formatCompactCount(item.video.likesCount))
                    PulseMiniStat(Icons.Default.Bookmark, formatCompactCount(item.video.savesCount))
                    Text(
                        text = "${(item.signals.completionRate * 100).roundToInt()}% watch",
                        color = Emerald400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Gold400, modifier = Modifier.size(16.dp))
                    Text(item.viralStage.title, color = Slate200, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun PulseMiniStat(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, contentDescription = null, tint = Slate400, modifier = Modifier.size(13.dp))
        Text(text, color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun PulseTopicCard(
    topic: PulseTopic,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("pulse_topic_card_${topic.id}"),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) Slate800 else Slate900),
        border = BorderStroke(1.dp, if (isSelected) Gold500 else Slate800),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(topic.name, color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${formatCompactCount(topic.postCount)} posts · ${topic.geoRelevance.take(3).joinToString(", ")}",
                        color = Slate400,
                        fontSize = 11.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (topic.isTrending) {
                        Box(
                            modifier = Modifier
                                .background(Emerald500.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = Emerald400, modifier = Modifier.size(12.dp))
                                Text("+${topic.growthRatePercent.roundToInt()}%", color = Emerald400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            PulseWrapRow(
                horizontalSpacing = 6.dp,
                verticalSpacing = 6.dp
            ) {
                topic.hashtags.take(4).forEach { tag ->
                    Box(
                        modifier = Modifier
                            .background(Slate950, RoundedCornerShape(999.dp))
                            .border(1.dp, Slate700, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(tag, color = Gold400, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            if (topic.viewerInterestScore > 0f) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Your Interest Match: ${(topic.viewerInterestScore * 100).roundToInt()}%",
                        color = Slate300,
                        fontSize = 11.sp
                    )
                    LinearProgressIndicator(
                        progress = { topic.viewerInterestScore.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = Gold500,
                        trackColor = Slate800
                    )
                }
            }
        }
    }
}

@Composable
fun CreatorIntelligencePanel(
    draftText: String,
    onDraftChange: (String) -> Unit,
    aiUiState: PulseAiUiState,
    analytics: CreatorPulseAnalyticsDto?,
    onAnalyzeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (analytics != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Creator Pulse Analytics", color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .background(Gold500.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Stage ${analytics.viralStage}/5 · Score ${analytics.pulseScore}",
                                color = Gold400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AnalyticsMetric("Views", formatCompactCount(analytics.totalViews))
                        AnalyticsMetric("Completion", "${(analytics.averageCompletionRate * 100).roundToInt()}%")
                        AnalyticsMetric("Saves", formatCompactCount(analytics.totalSaves))
                        AnalyticsMetric("Shares", formatCompactCount(analytics.totalShares))
                    }

                    HorizontalDivider(color = Slate800)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("JAP Contribution Rewards", color = Emerald400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Earned from verified watch completion, saves & shares — never inflated views.",
                                color = Slate400,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f JAP", analytics.eligibleRewardsJap),
                            color = Gold400,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, Slate800),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold400, modifier = Modifier.size(20.dp))
                    Text("JapX Creator Intelligence (AI)", color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Describe your next post to auto-classify its JapX Topic, extract semantic keywords, and optimize hook & posting timing.",
                    color = Slate400,
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = draftText,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            text = "e.g. Building autonomous AI agents on mobile hardware in Nairobi",
                            color = Slate500,
                            fontSize = 13.sp
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pulse_ai_input"),
                    minLines = 2,
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Slate950,
                        unfocusedContainerColor = Slate950,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700,
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = onAnalyzeClick,
                    enabled = aiUiState !is PulseAiUiState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pulse_ai_analyze_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (aiUiState is PulseAiUiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Slate950, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyzing Topic & Reach...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyze with JapX AI", fontWeight = FontWeight.Bold)
                    }
                }

                when (aiUiState) {
                    is PulseAiUiState.Success -> {
                        val res = aiUiState.result
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(listOf(Slate950, Slate900)),
                                    RoundedCornerShape(12.dp)
                                )
                                .border(1.dp, Emerald500.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                                Text("Topic: ${res.classifiedTopicName}", color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text("Hook Upgrade: ${res.improvedTitle}", color = Slate50, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Best Window: ${res.bestPostingWindow}", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(res.reachOptimizationTip, color = Slate300, fontSize = 12.sp)
                            PulseWrapRow(
                                horizontalSpacing = 6.dp,
                                verticalSpacing = 6.dp
                            ) {
                                res.suggestedHashtags.forEach { tag ->
                                    Box(
                                        modifier = Modifier
                                            .background(Gold500.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(tag, color = Gold400, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    is PulseAiUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF450A0A).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFFF87171).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(aiUiState.message, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                            OutlinedButton(
                                onClick = onAnalyzeClick,
                                border = BorderStroke(1.dp, Color(0xFFF87171)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5))
                            ) {
                                Text("Retry Analysis", fontSize = 12.sp)
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Slate400, fontSize = 11.sp)
    }
}

@Composable
private fun PulseWrapRow(
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 6.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hSpacePx = horizontalSpacing.roundToPx()
        val vSpacePx = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }

        val rows = mutableListOf<List<Placeable>>()
        var currentRow = mutableListOf<Placeable>()
        var currentWidth = 0

        for (placeable in placeables) {
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentWidth + hSpacePx + placeable.width
            if (currentRow.isNotEmpty() && maxWidth != Constraints.Infinity && neededWidth > maxWidth) {
                rows.add(currentRow)
                currentRow = mutableListOf(placeable)
                currentWidth = placeable.width
            } else {
                currentRow.add(placeable)
                currentWidth = neededWidth
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        val totalWidth = if (constraints.hasBoundedWidth) {
            maxWidth
        } else {
            rows.maxOfOrNull { row ->
                row.sumOf { it.width } + (row.size - 1).coerceAtLeast(0) * hSpacePx
            }?.coerceAtLeast(constraints.minWidth) ?: constraints.minWidth
        }

        val rowHeights = rows.map { row -> row.maxOfOrNull { it.height } ?: 0 }
        val totalHeight = (rowHeights.sum() + (rows.size - 1).coerceAtLeast(0) * vSpacePx)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(totalWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { rowIdx, row ->
                var x = 0
                val rowHeight = rowHeights[rowIdx]
                for (placeable in row) {
                    val yOffset = (rowHeight - placeable.height) / 2
                    placeable.placeRelative(x = x, y = y + yOffset)
                    x += placeable.width + hSpacePx
                }
                y += rowHeight + vSpacePx
            }
        }
    }
}

private val Slate500 = Color(0xFF64748B)

package com.example.features.pulse.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.data.AppDatabase
import com.example.core.data.InteractionManager
import com.example.core.data.InteractionType
import com.example.core.data.RecommendationEngine
import com.example.core.data.VideoRepository
import com.example.core.network.CreatorPulseAnalyticsDto
import com.example.core.network.JapXCloudSessionStore
import com.example.core.pulse.JapXPulseAiViewModel
import com.example.core.pulse.JapXPulseEngine
import com.example.core.pulse.JapXTopicsEngine
import com.example.core.pulse.PulseTopic
import com.example.core.pulse.ViralDistributionStage
import com.example.services.video.VideoModel
import com.example.services.video.VideoService
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950

private enum class PulseSection(val label: String) {
    HYBRID_RADAR("Pulse Feed"),
    TOPICS_ENGINE("Topics"),
    GLOBAL_PULSE("Global Pulse"),
    CREATOR_AI("Creator AI")
}

@Composable
fun JapXPulseScreen(
    onBack: () -> Unit,
    onWatchInFeed: () -> Unit,
    aiViewModel: JapXPulseAiViewModel = viewModel()
) {
    val context = LocalContext.current
    val repository = remember(context) {
        VideoRepository(AppDatabase.getDatabase(context).videoDao())
    }
    val dbVideos by repository.allVideos.collectAsState(initial = emptyList())
    val videoService = remember { VideoService() }
    val hiddenIds by InteractionManager.hiddenVideoIds.collectAsState()
    val interactions by InteractionManager.interactions.collectAsState()
    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()

    var selectedSection by remember { mutableStateOf(PulseSection.HYBRID_RADAR) }
    var selectedCity by remember { mutableStateOf("Global") }
    var selectedTopicId by remember { mutableStateOf<String?>(null) }
    var pulseTopics by remember { mutableStateOf<List<PulseTopic>>(JapXTopicsEngine.canonicalTopics) }
    var topicFilteredVideos by remember { mutableStateOf<List<VideoModel>>(emptyList()) }
    var creatorAnalytics by remember { mutableStateOf<CreatorPulseAnalyticsDto?>(null) }
    var aiDraftInput by remember { mutableStateOf("Building AI agents on Android in Nairobi #AI") }

    val baseVideos = remember(dbVideos, context.packageName) {
        if (dbVideos.isNotEmpty()) dbVideos else videoService.getPreviewVideos(context.packageName)
    }

    val preferences = remember(interactions) {
        InteractionManager.getUserPreferences()
    }

    val rankedItems = remember(baseVideos, preferences, hiddenIds, selectedCity, topicFilteredVideos, selectedTopicId) {
        val pool = if (selectedTopicId != null && topicFilteredVideos.isNotEmpty()) {
            topicFilteredVideos
        } else {
            baseVideos
        }
        RecommendationEngine.rankWithPulse(
            videos = pool,
            preferences = preferences,
            hiddenVideoIds = hiddenIds,
            regionFilter = selectedCity
        )
    }

    val allocation = remember(interactions.size) {
        JapXPulseEngine.adaptiveAllocation(
            interactionCount = interactions.size,
            followedCount = baseVideos.count { it.isFollowingAuthor }
        )
    }

    LaunchedEffect(selectedCity, interactions.size) {
        pulseTopics = videoService.fetchPulseTopics(region = selectedCity)
        creatorAnalytics = videoService.fetchCreatorAnalytics(
            creatorId = JapXCloudSessionStore.currentAuthorLabel(),
            videos = baseVideos
        )
    }

    LaunchedEffect(selectedTopicId, selectedCity) {
        val tId = selectedTopicId
        topicFilteredVideos = if (tId != null) {
            videoService.fetchTopicPosts(
                topicId = tId,
                region = selectedCity,
                packageName = context.packageName
            )
        } else {
            emptyList()
        }
    }

    Scaffold(
        containerColor = Slate950,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Slate900, Slate950))
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pulse_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Slate50
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Radar, contentDescription = null, tint = Gold400, modifier = Modifier.size(18.dp))
                                Text("JapX Pulse", color = Slate50, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Text("Discover · Create · Trend · Earn", color = Gold400, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .background(Emerald400.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Algorithm V1", color = Emerald400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PulseSection.entries) { section ->
                        val active = section == selectedSection
                        FilterChip(
                            selected = active,
                            onClick = { selectedSection = section },
                            label = {
                                Text(
                                    text = section.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("pulse_tab_${section.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Slate900,
                                labelColor = Slate300,
                                selectedContainerColor = Gold500,
                                selectedLabelColor = Slate950
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = Slate700
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(JapXPulseEngine.supportedCities) { city ->
                            val selected = city == selectedCity
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCity = city },
                                leadingIcon = {
                                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                label = { Text(city, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.testTag("pulse_city_${city.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Slate900,
                                    labelColor = Slate200,
                                    iconColor = Gold400,
                                    selectedContainerColor = Slate800,
                                    selectedLabelColor = Gold400,
                                    selectedLeadingIconColor = Gold400
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = if (selected) Gold500 else Slate700
                                )
                            )
                        }
                    }
                }

                when (selectedSection) {
                    PulseSection.HYBRID_RADAR -> {
                        item {
                            PulseAllocationCard(allocation = allocation)
                        }
                        if (selectedTopicId != null) {
                            item {
                                val topicName = JapXTopicsEngine.findByIdOrName(selectedTopicId)?.name ?: selectedTopicId.orEmpty()
                                FilterChip(
                                    selected = true,
                                    onClick = { selectedTopicId = null },
                                    label = { Text("Filtered: $topicName (Tap to clear)", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Gold500.copy(alpha = 0.2f),
                                        selectedLabelColor = Gold400
                                    )
                                )
                            }
                        }
                        items(rankedItems, key = { it.video.id }) { rankedItem ->
                            PulseRankedPostCard(
                                item = rankedItem,
                                onWatchClick = onWatchInFeed,
                                onHideClick = {
                                    InteractionManager.logInteraction(
                                        videoId = rankedItem.video.id,
                                        type = InteractionType.HIDE,
                                        authorName = rankedItem.video.authorName,
                                        description = rankedItem.video.description
                                    )
                                    Toast.makeText(context, "Hidden · JapX Pulse tuned", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }

                    PulseSection.TOPICS_ENGINE -> {
                        item {
                            Text(
                                text = "JapX Topics Engine · 10 Live Categories",
                                color = Slate200,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(pulseTopics, key = { it.id }) { topic ->
                            PulseTopicCard(
                                topic = topic,
                                isSelected = topic.id == selectedTopicId,
                                onClick = {
                                    selectedTopicId = if (selectedTopicId == topic.id) null else topic.id
                                    selectedSection = PulseSection.HYBRID_RADAR
                                }
                            )
                        }
                    }

                    PulseSection.GLOBAL_PULSE -> {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Slate900),
                                border = BorderStroke(1.dp, Gold500.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("JapX Global Pulse · $selectedCity Radar", color = Slate50, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Global from day one with strong new-creator boost. Small accounts advance Stages 1–5 solely on retention, saves & shares.",
                                        color = Slate300,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        items(ViralDistributionStage.entries, key = { it.stageNumber }) { stage ->
                            val stageCount = rankedItems.count { it.viralStage == stage }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Slate900),
                                border = BorderStroke(1.dp, Slate800),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stage.title, color = Gold400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(stage.description, color = Slate400, fontSize = 11.sp)
                                    }
                                    Text("$stageCount posts", color = Slate200, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        items(pulseTopics.filter { it.isTrending }.take(5), key = { "radar_${it.id}" }) { topic ->
                            PulseTopicCard(
                                topic = topic,
                                isSelected = false,
                                onClick = {
                                    selectedTopicId = topic.id
                                    selectedSection = PulseSection.HYBRID_RADAR
                                }
                            )
                        }
                    }

                    PulseSection.CREATOR_AI -> {
                        item {
                            CreatorIntelligencePanel(
                                draftText = aiDraftInput,
                                onDraftChange = { aiDraftInput = it },
                                aiUiState = aiUiState,
                                analytics = creatorAnalytics,
                                onAnalyzeClick = {
                                    aiViewModel.analyzePostForCreatorIntelligence(
                                        draftTitleOrCaption = aiDraftInput,
                                        targetRegion = selectedCity,
                                        analytics = creatorAnalytics
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

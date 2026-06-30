package com.example.features.creator.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis
import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis
import com.patrykandpatrick.vico.compose.chart.Chart
import com.patrykandpatrick.vico.compose.chart.line.lineChart
import com.patrykandpatrick.vico.core.entry.entryModelOf
import com.patrykandpatrick.vico.compose.style.ProvideChartStyle
import com.patrykandpatrick.vico.compose.m3.style.m3ChartStyle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("drafts", Context.MODE_PRIVATE) }
    val storyArchiveService = remember { com.example.services.story.StoryArchiveService(context) }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var archivedStories by remember { mutableStateOf<List<com.example.services.story.ArchivedStory>>(emptyList()) }

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex == 1) {
            archivedStories = storyArchiveService.getArchivedStories()
        }
    }

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var descriptionText by remember { mutableStateOf(prefs.getString("creator_draft", "") ?: "") }
    
    LaunchedEffect(descriptionText) {
        prefs.edit().putString("creator_draft", descriptionText).apply()
    }
    var isUploading by remember { mutableStateOf(false) }
    var uploadSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    var trimRange by remember { mutableStateOf(0f..100f) }
    var selectedFilter by remember { mutableStateOf("Normal") }
    val filters = listOf("Normal", "B&W", "Vintage", "Vibrant", "Cinematic")

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        selectedVideoUri = uri
        uploadSuccess = false
    }
    
    val recordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                selectedVideoUri = uri
                uploadSuccess = false
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { 
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            coil.compose.AsyncImage(
                                model = "https://www.image2url.com/r2/default/images/1782652196178-24284c21-de3a-45b3-8564-be4c97c15989.png",
                                contentDescription = "JapX Logo",
                                modifier = Modifier.height(28.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Creator Studio", fontWeight = FontWeight.Bold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Slate950,
                        titleContentColor = Slate100
                    ),
                )
                ScrollableTabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Slate950,
                    contentColor = Indigo400,
                    divider = {},
                    edgePadding = 0.dp
                ) {
                    Tab(
                        selected = selectedTabIndex == 0,
                        onClick = { selectedTabIndex = 0 },
                        text = { Text("Create Post", color = if (selectedTabIndex == 0) Indigo400 else Slate400) }
                    )
                    Tab(
                        selected = selectedTabIndex == 1,
                        onClick = { selectedTabIndex = 1 },
                        text = { Text("Juno AI", color = if (selectedTabIndex == 1) Indigo400 else Slate400) }
                    )
                    Tab(
                        selected = selectedTabIndex == 2,
                        onClick = { selectedTabIndex = 2 },
                        text = { Text("IPO", color = if (selectedTabIndex == 2) Indigo400 else Slate400) }
                    )
                    Tab(
                        selected = selectedTabIndex == 3,
                        onClick = { selectedTabIndex = 3 },
                        text = { Text("Viral Pool", color = if (selectedTabIndex == 3) Indigo400 else Slate400) }
                    )
                    Tab(
                        selected = selectedTabIndex == 4,
                        onClick = { selectedTabIndex = 4 },
                        text = { Text("Archive", color = if (selectedTabIndex == 4) Indigo400 else Slate400) }
                    )
                    Tab(
                        selected = selectedTabIndex == 5,
                        onClick = { selectedTabIndex = 5 },
                        text = { Text("Moderation", color = if (selectedTabIndex == 5) Indigo400 else Slate400) }
                    )
                }
            }
        },
        containerColor = Slate950
    ) { padding ->
        if (selectedTabIndex == 0) {
            JueUploadWizard(modifier = Modifier.padding(padding))
        } else if (selectedTabIndex == 1) {
            JunoAiTab(padding = padding)
        } else if (selectedTabIndex == 2) {
            CreatorIpoTab(padding = padding)
        } else if (selectedTabIndex == 3) {
            ViralPoolTab(padding = padding)
        } else if (selectedTabIndex == 4) {
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (archivedStories.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No archived stories yet", color = Slate400)
                        }
                    }
                } else {
                    items(archivedStories.size) { index ->
                        val story = archivedStories[index]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                coil.compose.AsyncImage(
                                    model = story.authorImageUrl,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text("Archived Story", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Expired after 24hrs", color = Slate400, fontSize = 12.sp)
                                    if (story.isCloseFriends) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Close Friends Only", color = Emerald400, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedTabIndex == 5) {
            CreatorModerationTab(padding = padding)
        } else {
            CreatorDashboard(padding = padding)
        }
    }
}

@Composable
fun JunoAiTab(padding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Indigo400, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Juno AI Copilot", style = MaterialTheme.typography.headlineMedium, color = Slate50, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Your AI assistant for content creation", color = Slate400, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        val actions = listOf("Write Captions", "Generate Subtitles", "Translate Videos", "Create Thumbnails", "Analyze Audience Behavior")
        actions.forEach { action ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = Slate900),
                border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.StarBorder, contentDescription = null, tint = Emerald400)
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(action, color = Slate100, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun CreatorIpoTab(padding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.ShowChart, contentDescription = null, tint = Emerald400, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Creator IPO", style = MaterialTheme.typography.headlineMedium, color = Slate50, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Launch your own token. Fans invest directly in you using \$JAP.", color = Slate400, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        OutlinedTextField(
            value = "",
            onValueChange = { },
            label = { Text("Token Ticker (e.g. FOOT)") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Slate50,
                unfocusedTextColor = Slate50,
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = "",
            onValueChange = { },
            label = { Text("Initial Supply") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Slate50,
                unfocusedTextColor = Slate50,
            ),
            modifier = Modifier.fillMaxWidth()
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Emerald600)
        ) {
            Text("Issue Creator Token", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(48.dp))
        Text("Trending IPOs", color = Slate50, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        Spacer(modifier = Modifier.height(16.dp))

        TrendingIpoCard(
            ticker = "\$NINJA",
            creatorName = "Crypto Ninja",
            price = "1.25 JAP",
            marketCap = "125,000 JAP",
            chartData = listOf(0.8f, 0.9f, 0.85f, 1.0f, 1.1f, 1.15f, 1.25f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        TrendingIpoCard(
            ticker = "\$CHEF",
            creatorName = "Chef Maria",
            price = "0.45 JAP",
            marketCap = "45,000 JAP",
            chartData = listOf(0.2f, 0.25f, 0.3f, 0.28f, 0.35f, 0.4f, 0.45f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        TrendingIpoCard(
            ticker = "\$GAME",
            creatorName = "Gamer Alex",
            price = "2.10 JAP",
            marketCap = "840,000 JAP",
            chartData = listOf(1.5f, 1.6f, 1.55f, 1.7f, 1.8f, 2.0f, 2.10f)
        )
    }
}

@Composable
fun TrendingIpoCard(ticker: String, creatorName: String, price: String, marketCap: String, chartData: List<Float>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(ticker, color = Indigo400, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(creatorName, color = Slate400, fontSize = 14.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(price, color = Emerald400, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("MCap: $marketCap", color = Slate500, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            
            // Recharts-like Chart visualization for 30-day performance
            val chartEntryModel = entryModelOf(*chartData.toTypedArray())
            ProvideChartStyle(m3ChartStyle(entityColors = listOf(Emerald400))) {
                Chart(
                    chart = lineChart(),
                    model = chartEntryModel,
                    startAxis = rememberStartAxis(),
                    bottomAxis = rememberBottomAxis(),
                    modifier = Modifier.height(120.dp).fillMaxWidth()
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Button(
                    onClick = {},
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Details", color = Slate200)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.weight(1f).height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                ) {
                    Text("Buy Token", color = Slate50)
                }
            }
        }
    }
}

@Composable
fun ViralPoolTab(padding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Whatshot, contentDescription = null, tint = Rose400, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Viral-to-Earn Rewards", style = MaterialTheme.typography.headlineMedium, color = Slate50, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Earn JAP automatically as your content reaches engagement milestones.", color = Slate400, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Current Active Goals", color = Slate200, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("10,000 Views", color = Slate400)
                    Text("100 JAP", color = Emerald400, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(progress = { 0.75f }, modifier = Modifier.fillMaxWidth(), color = Indigo500, trackColor = Slate800)
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("100,000 Views", color = Slate400)
                    Text("1,000 JAP", color = Emerald400, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(progress = { 0.15f }, modifier = Modifier.fillMaxWidth(), color = Indigo500, trackColor = Slate800)
            }
        }
    }
}

@Composable
fun CreatorModerationTab(padding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Security, contentDescription = null, tint = Indigo400, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("Community Moderation", style = MaterialTheme.typography.headlineMedium, color = Slate50, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Tools to keep your JapX community safe and engaging.", color = Slate400, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // Community Guidelines
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Rule, contentDescription = null, tint = Emerald400)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Community Guidelines", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Set the rules for your community members.", color = Slate400, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Edit Guidelines", color = Slate200)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Pending Content
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PendingActions, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFF59E0B))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Content Review", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Badge(containerColor = Rose500) { Text("3", color = Color.White) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Approve or reject community-submitted content.", color = Slate400, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Review Queue", color = Slate200)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Member Management
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PeopleAlt, contentDescription = null, tint = Indigo400)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Member Management", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Manage roles, ban users, and review reports.", color = Slate400, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f).height(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                    ) {
                        Text("Members", color = Slate200)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f).height(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Rose600)
                    ) {
                        Text("Bans & Reports", color = Slate50)
                    }
                }
            }
        }
    }
}

@Composable
fun CreatorDashboard(padding: PaddingValues) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Text("Story Analytics", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("See how your audience is reacting to your stories.", color = Slate400, fontSize = 14.sp)
        }
        
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Slate900),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Top Reactions", color = Slate200, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    val model = com.patrykandpatrick.vico.core.entry.entryModelOf(
                        1f to 120f,
                        2f to 80f,
                        3f to 45f,
                        4f to 25f,
                        5f to 15f
                    )
                    
                    com.patrykandpatrick.vico.compose.chart.Chart(
                        chart = com.patrykandpatrick.vico.compose.chart.column.columnChart(
                            columns = listOf(
                                com.patrykandpatrick.vico.compose.component.lineComponent(
                                    color = Indigo500,
                                    thickness = 16.dp,
                                    shape = com.patrykandpatrick.vico.core.component.shape.Shapes.roundedCornerShape(topLeftPercent = 50, topRightPercent = 50)
                                )
                            )
                        ),
                        model = model,
                        startAxis = com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis(
                            label = com.patrykandpatrick.vico.compose.component.textComponent(color = Slate400),
                            axis = null,
                            tick = null,
                            guideline = com.patrykandpatrick.vico.compose.component.lineComponent(color = Slate800, thickness = 1.dp)
                        ),
                        bottomAxis = com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis(
                            label = com.patrykandpatrick.vico.compose.component.textComponent(color = Slate400),
                            valueFormatter = { value, _ -> 
                                when(value.toInt()) {
                                    1 -> "❤️"
                                    2 -> "🔥"
                                    3 -> "😂"
                                    4 -> "😮"
                                    5 -> "😢"
                                    else -> ""
                                }
                            },
                            axis = null,
                            tick = null,
                            guideline = null
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                    )
                }
            }
        }
        
        item {
            Text("Recent Viewers", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        items(5) { index ->
            val viewers = listOf("Alice", "Bob", "Charlie", "David", "Eve")
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(Slate800),
                    contentAlignment = Alignment.Center
                ) {
                    Text(viewers[index].first().toString(), color = Slate300, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(viewers[index], color = Slate100, fontWeight = FontWeight.Bold)
                    Text("Viewed your story 2h ago", color = Slate400, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(Icons.Default.Visibility, contentDescription = "Viewed", tint = Slate500, modifier = Modifier.size(20.dp))
            }
        }
    }
}

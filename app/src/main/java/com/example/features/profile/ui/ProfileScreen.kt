package com.example.features.profile.ui



import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Upload


import kotlinx.coroutines.delay


import kotlinx.coroutines.launch


import androidx.compose.foundation.Image


import androidx.compose.foundation.background


import androidx.compose.foundation.border


import androidx.compose.foundation.layout.*


import androidx.compose.foundation.lazy.grid.GridCells


import androidx.compose.foundation.lazy.grid.LazyVerticalGrid


import androidx.compose.foundation.lazy.grid.items


import androidx.compose.foundation.shape.CircleShape


import androidx.compose.foundation.shape.RoundedCornerShape


import androidx.compose.material.icons.Icons


import androidx.compose.material.icons.filled.PlayArrow


import androidx.compose.material.icons.filled.CheckCircle


import androidx.compose.material3.*


import androidx.compose.runtime.*


import androidx.compose.ui.Alignment


import androidx.compose.ui.Modifier


import androidx.compose.ui.draw.clip


import androidx.compose.ui.graphics.Color


import androidx.compose.ui.layout.ContentScale


import androidx.compose.ui.res.painterResource


import androidx.compose.ui.text.font.FontWeight


import androidx.compose.ui.unit.dp


import androidx.compose.ui.unit.sp


import coil.compose.AsyncImage


import com.example.ui.theme.*


import com.example.ui.components.shimmerEffect



import androidx.compose.foundation.verticalScroll


import androidx.compose.foundation.rememberScrollState


import androidx.compose.material.icons.filled.ShoppingCart


import androidx.compose.material.icons.filled.List


import androidx.compose.material.icons.filled.Link


import androidx.compose.material.icons.filled.Add


import androidx.compose.material.icons.filled.Delete


import androidx.compose.material.icons.filled.Settings


import androidx.compose.material.icons.filled.ShowChart


import androidx.compose.material.icons.filled.Public


import androidx.compose.material.icons.filled.Videocam


import com.example.ui.theme.ThemeMode



import androidx.compose.foundation.clickable


import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis


import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis


import com.patrykandpatrick.vico.compose.chart.Chart


import com.patrykandpatrick.vico.compose.chart.line.lineChart


import com.patrykandpatrick.vico.core.entry.entryModelOf


import com.patrykandpatrick.vico.compose.style.ProvideChartStyle


import com.patrykandpatrick.vico.compose.m3.style.m3ChartStyle


@OptIn(ExperimentalMaterial3Api::class)

@Composable

fun ProfileScreen(
    onNavigateToWallet: () -> Unit = {},
    onNavigateToMarketplace: () -> Unit = {},
    onNavigateToDao: () -> Unit = {},
    onNavigateToJapId: () -> Unit = {},
    onNavigateToJapXConnect: () -> Unit = {},
    onNavigateToLivestream: () -> Unit = {},
    onMessage: () -> Unit = {}
) {
    var isFollowing by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var displayName by remember { mutableStateOf("Japcoin X") }
    var bio by remember { mutableStateOf("Digital creator & AI enthusiast \nBuilding the future of short-form video") }
    var profilePicture by remember { mutableStateOf("https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80") }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDomainMarketplace by remember { mutableStateOf(false) }
    var isVerified by remember { mutableStateOf(true) }
    var isJapIdConnected by remember { mutableStateOf(true) }
    var accountType by remember { mutableStateOf("Creator") }
    var bioLinks by remember { mutableStateOf(listOf<String>()) }

    LaunchedEffect(Unit) {
        delay(1500) // Simulate initial load
        isLoading = false
    }

    if (isRefreshing) {
        LaunchedEffect(true) {
            delay(1500) // Simulate network request
            isRefreshing = false
        }
    }

    val videoThumbnails = listOf(
        "https://images.unsplash.com/photo-1611162617474-5b21e879e113?w=500&q=80",
        "https://images.unsplash.com/photo-1616469829941-c7200edec809?w=500&q=80",
        "https://images.unsplash.com/photo-1516280440502-124b61b58a14?w=500&q=80",
        "https://images.unsplash.com/photo-1542204165-65bf26472b9b?w=500&q=80",
        "https://images.unsplash.com/photo-1533422902779-babfac307e0c?w=500&q=80",
        "https://images.unsplash.com/photo-1576401017056-8a7be76cb307?w=500&q=80",
        "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=500&q=80",
        "https://images.unsplash.com/photo-1522202176988-66273c2fd55f?w=500&q=80"
    )

    val digitalAssets = listOf(
        DigitalAsset("1", "Neon Dreams", "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=500&q=80", true, 150.0),
        DigitalAsset("2", "Abstract Motion", "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=500&q=80", false),
        DigitalAsset("3", "Future Synth", "https://images.unsplash.com/photo-1614613535308-eb5fbd3d2c17?w=500&q=80", true, 1200.0),
        DigitalAsset("4", "Cyber Punk", "https://images.unsplash.com/photo-1535295972055-1c762f4483e5?w=500&q=80", false)
    )

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Videos", "Digital Assets")

    val themeMode = com.example.ui.theme.LocalThemeMode.current
    val context = androidx.compose.ui.platform.LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        coil.compose.AsyncImage(
                            model = "https://www.image2url.com/r2/default/images/1782652196178-24284c21-de3a-45b3-8564-be4c97c15989.png",
                            contentDescription = "JapX Logo",
                            modifier = Modifier.height(28.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("@japcoinx", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate950,
                    titleContentColor = Slate100
                ),
                actions = {
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Slate100)
                    }
                    IconButton(onClick = onNavigateToMarketplace) {
                        Icon(Icons.Default.ShoppingCart, contentDescription = "Marketplace", tint = Slate100)
                    }
                    IconButton(onClick = onNavigateToDao) {
                        Icon(Icons.Default.List, contentDescription = "DAO", tint = Slate100)
                    }
                    IconButton(onClick = onNavigateToWallet) {
                        Text("JAP", color = Gold400, fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        containerColor = Slate950
    ) { padding ->
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { isRefreshing = true },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoading) {
                ProfileSkeleton()
            } else {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
            // Profile Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar
                AsyncImage(
                    model = profilePicture,
                    contentDescription = "Profile Picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .border(2.dp, Slate800, CircleShape)
                )

                Spacer(modifier = Modifier.width(24.dp))

                // Stats
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStat(count = "42", label = "Posts")
                    ProfileStat(count = "12.4K", label = "Followers")
                    ProfileStat(count = "890", label = "Following")
                }
            }

            // Bio
            Column(
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayName,
                        color = Slate100,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    if (isVerified) {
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
                if (bioLinks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    bioLinks.forEach { link ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = Gold400, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(link, color = Gold400, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showEditProfileDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Slate800,
                        contentColor = Slate100
                    ),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Edit Profile")
                }
                
                Button(
                    onClick = { showDomainMarketplace = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold600,
                        contentColor = Slate50
                    ),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Domains")
                }
                Button(
                    onClick = onNavigateToJapXConnect,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald600,
                        contentColor = Slate50
                    ),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Connect")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            CreatorStockCard()

            Spacer(modifier = Modifier.height(12.dp))
            var isConnectingJapId by remember { mutableStateOf(false) }
            val coroutineScope = rememberCoroutineScope()

            if (isJapIdConnected) {
                com.example.features.japid.ui.JapIdProfileComponent(
                    profile = com.example.features.japid.ui.JapIdProfile(
                        avatarUrl = profilePicture,
                        username = "${displayName.lowercase().replace(" ", "")}.jap",
                        isVerified = true,
                        verificationType = "Verified $accountType",
                        reputationScore = 942
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            } else {
                Button(
                    onClick = { onNavigateToJapId() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold600,
                        contentColor = Slate50
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Connect or Buy .jap ID", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            
            // View-to-Earn Rewards Chart
            RewardStatsChart()

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Slate800, thickness = 1.dp)

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Slate950,
                contentColor = Gold400,
                divider = {}
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { 
                            Text(
                                text = title,
                                color = if (selectedTab == index) Gold400 else Slate400,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }
            
            if (selectedTab == 0) {
                // Video Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(videoThumbnails) { thumbnailUrl ->
                        VideoThumbnail(url = thumbnailUrl)
                    }
                }
            } else {
                // Digital Assets Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(digitalAssets) { asset ->
                        DigitalAssetCard(asset)
                    }
                }
            }
                }
            }
        }
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = displayName,
            initialBio = bio,
            initialProfilePicture = profilePicture,
            initialAccountType = accountType,
            initialBioLinks = bioLinks,
            isJapIdConnected = isJapIdConnected,
            onDismiss = { showEditProfileDialog = false },
            onSave = { newName, newBio, newPicture, newType, newLinks ->
                displayName = newName
                bio = newBio
                profilePicture = newPicture
                accountType = newType
                bioLinks = newLinks
                showEditProfileDialog = false
            }
        )
    }

    if (showSettingsSheet) {
        val settingsSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        SettingsBottomSheet(
            onDismiss = { showSettingsSheet = false },
            sheetState = settingsSheetState
        )
    }

    if (showDomainMarketplace) {
        val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        DomainMarketplaceBottomSheet(
            onDismiss = { showDomainMarketplace = false },
            sheetState = sheetState
        )
    }
}


@OptIn(ExperimentalMaterial3Api::class)

@Composable
fun EditProfileDialog(
    initialName: String,
    initialBio: String,
    initialProfilePicture: String,
    initialAccountType: String,
    initialBioLinks: List<String>,
    isJapIdConnected: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, bio: String, picture: String, accountType: String, links: List<String>) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var bio by remember { mutableStateOf(initialBio) }
    var picture by remember { mutableStateOf(initialProfilePicture) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val imagePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            picture = uri.toString()
        }
    }
    var accountType by remember { mutableStateOf(initialAccountType) }
    var bioLinks by remember { mutableStateOf(initialBioLinks) }
    
    val isPremiumAccount = accountType != "Normal"
    val canAddFirstLink = isPremiumAccount || isJapIdConnected
    val canAddAdditionalLinks = isJapIdConnected
    
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate900,
        titleContentColor = Slate100,
        textContentColor = Slate200,
        title = { Text("Edit Profile") },
        text = {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = accountType,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Account Type", color = Slate400) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate100,
                            unfocusedTextColor = Slate100,
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700
                        ),
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        containerColor = Slate800
                    ) {
                        listOf("Normal", "Creator", "Business", "NGO", "Public Figure", "Celebrity").forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type, color = Slate100) },
                                onClick = { 
                                    accountType = type
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name", color = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio", color = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                
                OutlinedTextField(
                    value = picture,
                    onValueChange = { picture = it },
                    label = { Text("Profile Picture URL", color = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Slate100,
                        unfocusedTextColor = Slate100,
                        focusedBorderColor = Gold500,
                        unfocusedBorderColor = Slate700
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold500),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Upload, contentDescription = "Upload Picture", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload Avatar (PNG/JPEG)")
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                Text("Links", color = Slate100, fontWeight = FontWeight.Bold)
                
                bioLinks.forEachIndexed { index, link ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = link,
                            onValueChange = { newValue ->
                                val newLinks = bioLinks.toMutableList()
                                newLinks[index] = newValue
                                bioLinks = newLinks
                            },
                            label = { Text("URL", color = Slate400) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Slate100,
                                unfocusedTextColor = Slate100,
                                focusedBorderColor = Gold500,
                                unfocusedBorderColor = Slate700
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            val newLinks = bioLinks.toMutableList()
                            newLinks.removeAt(index)
                            bioLinks = newLinks
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Link", tint = Slate400)
                        }
                    }
                }
                
                val canAddMore = (bioLinks.isEmpty() && canAddFirstLink) || (bioLinks.isNotEmpty() && canAddAdditionalLinks)
                if (canAddMore) {
                    TextButton(
                        onClick = {
                            val newLinks = bioLinks.toMutableList()
                            newLinks.add("")
                            bioLinks = newLinks
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Gold400)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Link")
                    }
                } else {
                    if (bioLinks.isEmpty()) {
                        Text("Purchase .jap domain to add a link.", color = Slate400, fontSize = 12.sp)
                    } else {
                        Text("Purchase .jap domain to add more links.", color = Slate400, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, bio, picture, accountType, bioLinks) },
                colors = ButtonDefaults.textButtonColors(contentColor = Gold500)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = Slate400)
            ) {
                Text("Cancel")
            }
        }
    )
}


@Composable
fun ProfileStat(count: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count,
            color = Slate100,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
        Text(
            text = label,
            color = Slate400,
            fontSize = 12.sp
        )
    }
}


@Composable
fun VideoThumbnail(url: String) {
    Box(
        modifier = Modifier
            .aspectRatio(3f / 4f)
            .padding(1.dp)
            .background(Slate800)
    ) {
        AsyncImage(
            model = url,
            contentDescription = "Video Thumbnail",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // View Count / Play Icon overlay
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "1.2K",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}


@Composable
fun CreatorStockCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ShowChart, contentDescription = null, tint = Emerald400)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Creator Token IPO", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text("\$NINJA", color = Gold400, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Token Price", color = Slate400, fontSize = 12.sp)
                    Text("1.25 JAP", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Market Cap", color = Slate400, fontSize = 12.sp)
                    Text("125,000 JAP", color = Slate50, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {},
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Buy with Japcoinpay", fontWeight = FontWeight.Bold)
            }
        }
    }
}


@Composable
fun ProfileSkeleton() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Profile Header Skeleton
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .shimmerEffect()
            )

            Spacer(modifier = Modifier.width(24.dp))

            // Stats
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                repeat(3) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.height(20.dp).width(30.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(modifier = Modifier.height(14.dp).width(50.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
                    }
                }
            }
        }

        // Bio Skeleton
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Box(modifier = Modifier.height(20.dp).width(120.dp).clip(RoundedCornerShape(4.dp)).shimmerEffect())
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.height(14.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).shimmerEffect())
            Spacer(modifier = Modifier.height(4.dp))
            Box(modifier = Modifier.height(14.dp).fillMaxWidth(0.7f).clip(RoundedCornerShape(4.dp)).shimmerEffect())
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action Buttons Skeleton
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp)).shimmerEffect())
            Box(modifier = Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp)).shimmerEffect())
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Slate800, thickness = 1.dp)

        // Video Grid Skeleton
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(12) {
                Box(
                    modifier = Modifier.aspectRatio(9f / 16f).shimmerEffect()
                )
            }
        }
    }
}

enum class TimeRange(val label: String) {
    SEVEN_DAYS("7 Days"),
    THIRTY_DAYS("30 Days"),
    ALL_TIME("All Time")
}


@Composable
fun RewardStatsChart() {
    var selectedRange by remember { mutableStateOf(TimeRange.SEVEN_DAYS) }
    
    val chartEntryModel = remember(selectedRange) {
        when (selectedRange) {
            TimeRange.SEVEN_DAYS -> entryModelOf(4f, 12f, 8f, 16f, 14f, 20f, 25f)
            TimeRange.THIRTY_DAYS -> entryModelOf(10f, 25f, 18f, 35f, 20f, 40f, 50f, 45f, 60f, 75f)
            TimeRange.ALL_TIME -> entryModelOf(100f, 150f, 220f, 180f, 300f, 450f, 600f)
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(Slate900, RoundedCornerShape(12.dp))
            .border(1.dp, Slate800, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "View-to-Earn & Engagement Rewards (JAP)",
            color = Slate100,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Slate800, RoundedCornerShape(8.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TimeRange.values().forEach { range ->
                val isSelected = selectedRange == range
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) Slate700 else Color.Transparent)
                        .clickable { selectedRange = range }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = range.label,
                        color = if (isSelected) Slate50 else Slate400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        ProvideChartStyle(m3ChartStyle(
            entityColors = listOf(Gold400)
        )) {
            Chart(
                chart = lineChart(),
                model = chartEntryModel,
                startAxis = rememberStartAxis(),
                bottomAxis = rememberBottomAxis(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )
        }
    }
}

data class DigitalAsset(
    val id: String,
    val title: String,
    val imageUrl: String,
    val isForSale: Boolean,
    val price: Double? = null
)


@Composable
fun DigitalAssetCard(asset: DigitalAsset) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(Slate800)
            ) {
                AsyncImage(
                    model = asset.imageUrl,
                    contentDescription = asset.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (asset.isForSale) {
                    Box(
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Gold600.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .align(Alignment.TopEnd)
                    ) {
                        Text("For Sale", color = Slate50, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(asset.title, color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                if (asset.isForSale && asset.price != null) {
                    Text("${asset.price} JAP", color = Emerald400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text("Owned", color = Slate400, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    onDismiss: () -> Unit,
    sheetState: SheetState
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val themeMode = com.example.core.data.ThemeManager.themeMode.collectAsState()
    var twoFactorEnabled by remember { mutableStateOf(false) } // High value wallet users 2FA
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Slate50, modifier = Modifier.padding(bottom = 16.dp))
            
            // Theme Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Dark Mode", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Slate50)
                    Text("Enable dark mode theme", fontSize = 12.sp, color = Slate400)
                }
                Switch(
                    checked = themeMode.value == com.example.ui.theme.ThemeMode.DARK,
                    onCheckedChange = { com.example.core.data.ThemeManager.toggleThemeMode(context) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Slate950,
                        checkedTrackColor = Gold500,
                        uncheckedThumbColor = Slate400,
                        uncheckedTrackColor = Slate800
                    )
                )
            }
            
            HorizontalDivider(color = Slate800, modifier = Modifier.padding(vertical = 8.dp))
            
            // 2FA Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Two-Factor Authentication", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Slate50)
                    Text("Use Jap ID for 2FA to protect your high-value wallet operations", fontSize = 12.sp, color = Slate400, maxLines = 2)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Switch(
                    checked = twoFactorEnabled,
                    onCheckedChange = { twoFactorEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Slate950,
                        checkedTrackColor = Gold500,
                        uncheckedThumbColor = Slate400,
                        uncheckedTrackColor = Slate800
                    )
                )
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

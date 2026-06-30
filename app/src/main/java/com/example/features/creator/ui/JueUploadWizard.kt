package com.example.features.creator.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JueUploadWizard(modifier: Modifier = Modifier) {
    var step by remember { mutableIntStateOf(1) }
    
    // Step 1 State
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    
    // Step 2 State
    var selectedCategory by remember { mutableStateOf("") }
    
    // Step 3 State
    var selectedType by remember { mutableStateOf("") }
    
    // Step 4 State
    var selectedMonetization by remember { mutableStateOf("Full Ownership") }
    var uploadBoost by remember { mutableFloatStateOf(0f) }
    var sellOnMarketplace by remember { mutableStateOf(false) }
    var price by remember { mutableStateOf("") }
    
    // Step 5 State
    var isRegisteringOwnership by remember { mutableStateOf(false) }
    var ownershipRegistered by remember { mutableStateOf(false) }
    
    // Publish State
    var isPublishing by remember { mutableStateOf(false) }
    var isPublished by remember { mutableStateOf(false) }
    
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    
    val originalityEngine = remember { com.example.core.data.OriginalityEngine() }
    var originalityResult by remember { mutableStateOf<com.example.core.data.OriginalityResult?>(null) }
    
    LaunchedEffect(step) {
        if (step == 6 && originalityResult == null) {
            originalityResult = originalityEngine.calculateOriginalityScore(selectedVideoUri?.toString())
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) selectedVideoUri = uri
    }

    Column(modifier = modifier.fillMaxSize().background(Slate950)) {
        // Wizard Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Step $step of 6",
                color = Indigo400,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            val stepNames = listOf("", "Content", "Category", "Type", "Monetization", "Ownership", "Publish")
            Text(
                text = stepNames.getOrElse(step) { "" },
                color = Slate200,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        
        LinearProgressIndicator(
            progress = { step / 6f },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(4.dp),
            color = Indigo500,
            trackColor = Slate800,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Box(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            when (step) {
                1 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(scrollState),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Upload Content", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Select the media you want to publish.", color = Slate400)
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        if (selectedVideoUri == null) {
                            Button(
                                onClick = { galleryLauncher.launch("video/*") },
                                modifier = Modifier.fillMaxWidth().height(120.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Slate900)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = "Upload", modifier = Modifier.size(48.dp), tint = Indigo400)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Tap to Browse", color = Slate300)
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Slate900),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PlayCircleOutline, contentDescription = "Video", tint = Indigo500, modifier = Modifier.size(64.dp))
                                IconButton(
                                    onClick = { selectedVideoUri = null },
                                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text("Select Category", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(16.dp))
                        val categories = listOf("Science", "Movies", "Crypto", "Travel", "Religion", "Politics", "Education", "Comedy", "Sports", "Gaming")
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(categories) { category ->
                                Card(
                                    onClick = { selectedCategory = category },
                                    colors = CardDefaults.cardColors(containerColor = if (selectedCategory == category) Indigo600 else Slate900),
                                    modifier = Modifier.height(80.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(category, color = if (selectedCategory == category) Color.White else Slate200, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text("Content Type", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(16.dp))
                        val types = listOf("Short Video", "Long Video", "Documentary", "Podcast", "Tutorial", "Livestream")
                        types.forEach { type ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selectedType == type) Indigo600.copy(alpha = 0.2f) else Slate900)
                                    .border(1.dp, if (selectedType == type) Indigo500 else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable { selectedType = type }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedType == type, onClick = { selectedType = type }, colors = RadioButtonDefaults.colors(selectedColor = Indigo500, unselectedColor = Slate600))
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(type, color = Slate100, fontSize = 16.sp)
                            }
                        }
                    }
                }
                4 -> {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                        Text("Monetization & Rights", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Text("Rights Package", color = Slate300, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        val rights = listOf("PRIVATE", "PUBLIC", "COMMERCIAL", "EXCLUSIVE", "FULL OWNERSHIP", "ROYALTY SHARING")
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.height(200.dp)
                        ) {
                            items(rights) { right ->
                                Card(
                                    onClick = { selectedMonetization = right },
                                    colors = CardDefaults.cardColors(containerColor = if (selectedMonetization == right) Indigo600 else Slate900),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                                        Text(right, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    }
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        Divider(color = Slate800)
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("Asset Marketplace", color = Slate100, fontWeight = FontWeight.Bold)
                                Text("List content for sale", color = Slate400, fontSize = 12.sp)
                            }
                            Switch(checked = sellOnMarketplace, onCheckedChange = { sellOnMarketplace = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Indigo500))
                        }
                        
                        if (sellOnMarketplace) {
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedTextField(
                                value = price,
                                onValueChange = { price = it },
                                label = { Text("Price (JAP)", color = Slate400) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Indigo500, unfocusedBorderColor = Slate700, focusedTextColor = Slate100, unfocusedTextColor = Slate100)
                            )
                        }
                    }
                }
                5 -> {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                        Text("Ownership Registration", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Secure your content forever on the blockchain.", color = Slate400)
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Slate400, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Owner Wallet", color = Slate400, fontSize = 12.sp)
                                }
                                Text("0x7F4a...9b2E", color = Slate100, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 28.dp))
                                
                                Spacer(modifier = Modifier.height(16.dp))
                                
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Memory, contentDescription = null, tint = Slate400, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Content Hash (SHA-256)", color = Slate400, fontSize = 12.sp)
                                }
                                Text("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", color = Slate100, fontSize = 10.sp, modifier = Modifier.padding(start = 28.dp))
                                
                                Spacer(modifier = Modifier.height(16.dp))
                                
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Timer, contentDescription = null, tint = Slate400, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Timestamp", color = Slate400, fontSize = 12.sp)
                                }
                                Text("Blockchain Sync pending...", color = Slate100, fontSize = 12.sp, modifier = Modifier.padding(start = 28.dp))
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Button(
                            onClick = { 
                                isRegisteringOwnership = true
                                coroutineScope.launch {
                                    delay(2000)
                                    isRegisteringOwnership = false
                                    ownershipRegistered = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (ownershipRegistered) Color(0xFF10B981) else Indigo600),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isRegisteringOwnership) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                            } else if (ownershipRegistered) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Registered Successfully")
                            } else {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign & Register Ownership")
                            }
                        }
                    }
                }
                6 -> {
                    if (isPublished) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(80.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Content Published!", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Your content is now live on JapX.", color = Slate400)
                            
                            Spacer(modifier = Modifier.height(32.dp))
                            Button(
                                onClick = { 
                                    step = 1
                                    selectedVideoUri = null
                                    isPublished = false
                                    ownershipRegistered = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                            ) {
                                Text("Create Another Post")
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                            Text("Final Review & AI Analysis", color = Slate50, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(24.dp))
                            
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Slate900)) {
                                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Predicted Viral Score", color = Slate400, fontSize = 12.sp)
                                        Text("74%", color = Color(0xFF10B981), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Slate900)) {
                                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Originality Score", color = Slate400, fontSize = 12.sp)
                                        if (originalityResult != null) {
                                            Text("${originalityResult?.scorePercentage}%", color = Indigo400, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                        } else {
                                            CircularProgressIndicator(color = Indigo400, modifier = Modifier.size(24.dp).padding(top = 4.dp))
                                        }
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(24.dp))
                            
                            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Slate900)) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Creator Reward Calculator", color = Slate200, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Expected Views:", color = Slate400)
                                        Text("100,000", color = Slate100, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (originalityResult != null) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Originality Multiplier:", color = Slate400)
                                            Text("${originalityResult?.rewardMultiplier}x", color = Indigo400, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Estimated Revenue:", color = Slate400)
                                        val multiplier = originalityResult?.rewardMultiplier ?: 1.0f
                                        val japAmount = (2500 * multiplier).toInt()
                                        val dollarAmount = (250 * multiplier).toInt()
                                        Text("${japAmount} JAP ($${dollarAmount})", color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(24.dp))
                            
                            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Slate900)) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Upload Boost System", color = Slate200, fontWeight = FontWeight.Bold)
                                    Text("Stake JAP to guarantee impressions", color = Slate400, fontSize = 12.sp)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text("${uploadBoost.toInt()} JAP = ${uploadBoost.toInt() * 50} impressions", color = Indigo400, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = uploadBoost,
                                        onValueChange = { uploadBoost = it },
                                        valueRange = 0f..1000f,
                                        colors = SliderDefaults.colors(thumbColor = Indigo500, activeTrackColor = Indigo500)
                                    )
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(24.dp))
                            Text("Smart Hashtags", color = Slate100, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("#Crypto", "#Blockchain", "#Web3").forEach { tag ->
                                    Box(modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Slate800).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                        Text(tag, color = Indigo400, fontSize = 12.sp)
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(32.dp))
                            
                            Button(
                                onClick = { 
                                    isPublishing = true
                                    coroutineScope.launch {
                                        delay(3000)
                                        isPublishing = false
                                        isPublished = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(64.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Indigo600),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (isPublishing) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("Analyzing & Publishing...", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.RocketLaunch, contentDescription = null)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("Publish to JapX", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(modifier = Modifier.height(32.dp))
                        }
                    }
                }
            }
        }
        
        // Navigation Buttons
        if (step < 6 && !isPublished) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 1) {
                    TextButton(onClick = { step-- }) {
                        Text("Back", color = Slate400)
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                
                Button(
                    onClick = { step++ },
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600),
                    enabled = when (step) {
                        1 -> selectedVideoUri != null
                        2 -> selectedCategory.isNotEmpty()
                        3 -> selectedType.isNotEmpty()
                        5 -> ownershipRegistered
                        else -> true
                    }
                ) {
                    Text("Next Step")
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

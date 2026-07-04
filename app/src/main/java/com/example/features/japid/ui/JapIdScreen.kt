package com.example.features.japid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JapIdScreen(onBack: () -> Unit = {}) {
    var domainInput by remember { mutableStateOf("") }
    var selectedVerification by remember { mutableStateOf("Anonymous") }
    var expanded by remember { mutableStateOf(false) }
    var selectedTld by remember { mutableStateOf(".jap") }
    val tlds = listOf(".jap", ".kenya", ".dubai", ".singapore")
    
    val price = remember(domainInput, selectedTld) {
        var base = if (domainInput.isEmpty()) 0.0
        else if (domainInput.length <= 3) 500.0
        else if (domainInput.length <= 5) 100.0
        else if (domainInput.length <= 7) 20.0
        else 5.0
        
        if (selectedTld != ".jap") {
            base *= 1.5 // Other premium TLDs might cost more
        }
        base
    }

    val verifications = listOf("Anonymous", "Verified Human", "Verified Creator", "Business")

    Scaffold(
        topBar = {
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
                        Text("Claim .jap ID & Identity", fontWeight = FontWeight.Bold) 
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Slate100)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate950,
                    titleContentColor = Slate50
                )
            )
        },
        containerColor = Slate950
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Gold500, Purple500))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ".jap",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Slate50,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Secure Your Digital Identity",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Slate50
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Unlock link-in-bio features and verified status. Pricing depends on length and popularity.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Slate400,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { domainInput = it.lowercase().filter { char -> char.isLetterOrDigit() || char == '-' } },
                        label = { Text("Enter desired name", color = Slate400) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50,
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    
                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.height(56.dp).padding(top = 8.dp), // align with text field
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate700)
                        ) {
                            Text(selectedTld, fontWeight = FontWeight.Bold)
                        }
                        
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.background(Slate800)
                        ) {
                            tlds.forEach { tld ->
                                DropdownMenuItem(
                                    text = { Text(tld, color = Slate50) },
                                    onClick = {
                                        selectedTld = tld
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (domainInput.isNotEmpty()) {
                    val coroutineScope = rememberCoroutineScope()
                    var isChecking by remember { mutableStateOf(false) }
                    var isAvailable by remember { mutableStateOf<Boolean?>(null) }
                    var isPurchasing by remember { mutableStateOf(false) }
                    var purchaseSuccess by remember { mutableStateOf(false) }

                    LaunchedEffect(domainInput, selectedTld) {
                        purchaseSuccess = false
                        isChecking = true
                        isAvailable = null
                        kotlinx.coroutines.delay(800)
                        isChecking = false
                        isAvailable = domainInput != "satoshi" && domainInput != "japcoin"
                    }

                    if (isChecking) {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Gold500)
                        }
                    } else if (purchaseSuccess) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Emerald500.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Success", tint = Emerald400, modifier = Modifier.size(48.dp))
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Domain Acquired!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("You now own ${domainInput}${selectedTld}", color = Gold400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (isAvailable == true) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${domainInput}${selectedTld}", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text("Available", color = Emerald400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                                
                                Spacer(modifier = Modifier.height(16.dp))
                                
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Estimated Cost", color = Slate400, style = MaterialTheme.typography.bodyMedium)
                                        Text("$$price USDC", color = Emerald400, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Text("in \$JAP", color = Slate500, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Button(
                            onClick = { 
                                coroutineScope.launch {
                                    isPurchasing = true
                                    kotlinx.coroutines.delay(1500)
                                    isPurchasing = false
                                    purchaseSuccess = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                            shape = RoundedCornerShape(8.dp),
                            enabled = !isPurchasing
                        ) {
                            if (isPurchasing) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Processing...", color = Slate50, fontWeight = FontWeight.Medium)
                            } else {
                                Text("Purchase ${domainInput}${selectedTld}", fontWeight = FontWeight.Bold, color = Slate50)
                            }
                        }
                    } else if (isAvailable == false) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Slate900),
                            border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.Red.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${domainInput}${selectedTld}", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text("Taken", color = androidx.compose.ui.graphics.Color.Red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
                Divider(color = Slate800)
                Spacer(modifier = Modifier.height(24.dp))

                // Proof-of-Human Section
                Text(
                    text = "Proof-of-Human Verification",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Slate50,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Build a trusted, anti-bot social network. Choose your verification level.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate400,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))

                verifications.forEach { level ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedVerification == level) Slate800 else Slate900
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, 
                            if (selectedVerification == level) Gold500 else Slate800
                        ),
                        onClick = { selectedVerification = level }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val icon = when (level) {
                                "Verified Human" -> Icons.Default.Person
                                "Verified Creator" -> Icons.Default.Stars
                                "Business" -> Icons.Default.Business
                                else -> Icons.Default.CheckCircle
                            }
                            Icon(icon, contentDescription = null, tint = if (selectedVerification == level) Gold400 else Slate500)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(level, color = Slate100, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.weight(1f))
                            if (selectedVerification == level) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = Emerald400)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Profile Identity Assets
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate800)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Stars, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFF59E0B))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reputation Score", style = MaterialTheme.typography.titleMedium, color = Slate50)
                            Spacer(modifier = Modifier.weight(1f))
                            Text("842", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Emerald400)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Your JAP-ID reputation is built on follower credibility, achievements, and governance participation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate400
                        )
                    }
                }
            }
        }
    }
}


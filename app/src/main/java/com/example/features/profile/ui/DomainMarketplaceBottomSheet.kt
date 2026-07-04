package com.example.features.profile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DomainMarketplaceBottomSheet(
    onDismiss: () -> Unit,
    sheetState: SheetState
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTld by remember { mutableStateOf(".jap") }
    var expanded by remember { mutableStateOf(false) }
    var isPurchasing by remember { mutableStateOf(false) }
    var purchaseSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val tlds = listOf(".jap", ".kenya", ".dubai", ".singapore")

    val basePrice = when {
        searchQuery.isEmpty() -> 0.0
        searchQuery.length <= 3 -> 500.0
        searchQuery.length <= 5 -> 100.0
        searchQuery.length <= 7 -> 20.0
        else -> 5.0
    }

    val priceMultiplier = when (selectedTld) {
        ".jap" -> 1.0
        ".dubai" -> 2.5
        ".singapore" -> 2.0
        ".kenya" -> 1.5
        else -> 1.0
    }
    
    val finalPrice = basePrice * priceMultiplier

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate950,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate700) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            if (purchaseSuccess) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = Emerald400,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Domain Acquired!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("You now own ${searchQuery}${selectedTld}", color = Gold400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate800),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Done")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Domain Marketplace",
                        color = Slate50,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(Icons.Default.Public, contentDescription = null, tint = Gold400)
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Search and mint Web3 domains with JAP tokens.",
                    color = Slate400,
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it.lowercase().filter { char -> char.isLetterOrDigit() || char == '-' } },
                        placeholder = { Text("Search domain...", color = Slate500) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Slate400) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50,
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700,
                            focusedContainerColor = Slate900,
                            unfocusedContainerColor = Slate900
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    
                    Box {
                        Button(
                            onClick = { expanded = true },
                            modifier = Modifier.height(56.dp).padding(top = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold400)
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

                if (searchQuery.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${searchQuery}${selectedTld}", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text("Available", color = Emerald400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Price", color = Slate400, fontSize = 14.sp)
                                Text("${finalPrice} JAP", color = Gold400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        isPurchasing = true
                                        delay(1500)
                                        isPurchasing = false
                                        purchaseSuccess = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold600),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isPurchasing
                            ) {
                                if (isPurchasing) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("Processing...", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                } else {
                                    Text("Buy with Wallet", color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Start typing to search for available domains",
                            color = Slate500,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

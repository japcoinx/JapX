package com.example.features.marketplace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.services.wallet.WalletService
import kotlinx.coroutines.launch
import com.example.ui.theme.*

data class Asset(
    val id: String,
    val creatorId: String,
    val title: String,
    val assetUrl: String,
    val priceJap: Double,
    val ownershipType: String,
    val isForSale: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    onBack: () -> Unit = {}
) {
    var selectedAssetToBuy by remember { mutableStateOf<Asset?>(null) }
    val walletService = remember { WalletService() }
    
    val allAssets = remember { listOf(
        Asset("1", "creator1", "Exclusive Cyber Punk", "https://images.unsplash.com/photo-1535295972055-1c762f4483e5?w=500&q=80", 500.0, "EXCLUSIVE", true),
        Asset("2", "creator2", "Neon Dreams 4K", "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=500&q=80", 150.0, "PERSONAL", true),
        Asset("3", "creator3", "Future Synth Track", "https://images.unsplash.com/photo-1614613535308-eb5fbd3d2c17?w=500&q=80", 1200.0, "COMMERCIAL", true),
        Asset("4", "creator4", "Abstract Motion", "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=500&q=80", 3000.0, "FULL_OWNERSHIP", true)
    )}

    var searchQuery by remember { mutableStateOf("") }
    var selectedOwnershipType by remember { mutableStateOf("ALL") }
    var maxPrice by remember { mutableStateOf(5000f) }

    val ownershipTypes = listOf("ALL", "EXCLUSIVE", "PERSONAL", "COMMERCIAL", "FULL_OWNERSHIP")

    val filteredAssets = allAssets.filter { asset ->
        val matchesSearch = asset.title.contains(searchQuery, ignoreCase = true) || asset.creatorId.contains(searchQuery, ignoreCase = true)
        val matchesOwnership = selectedOwnershipType == "ALL" || asset.ownershipType == selectedOwnershipType
        val matchesPrice = asset.priceJap <= maxPrice
        matchesSearch && matchesOwnership && matchesPrice
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Marketplace", fontWeight = FontWeight.Bold, color = Slate50) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        },
        containerColor = Slate950
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = 0,
                containerColor = Slate950,
                contentColor = Indigo400,
                edgePadding = 16.dp,
                divider = {}
            ) {
                Tab(selected = true, onClick = { }, text = { Text("Trending", color = Indigo400) })
                Tab(selected = false, onClick = { }, text = { Text("Videos", color = Slate400) })
                Tab(selected = false, onClick = { }, text = { Text("Photos", color = Slate400) })
                Tab(selected = false, onClick = { }, text = { Text("Rights", color = Slate400) })
            }

            Column(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search assets...", color = Slate400) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Indigo400,
                        unfocusedBorderColor = Slate700,
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        cursorColor = Indigo400
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))
                
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ownershipTypes.size) { index ->
                        val type = ownershipTypes[index]
                        FilterChip(
                            selected = selectedOwnershipType == type,
                            onClick = { selectedOwnershipType = type },
                            label = { Text(type, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Indigo600,
                                selectedLabelColor = Slate50,
                                containerColor = Slate800,
                                labelColor = Slate300
                            ),
                            border = null
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Max Price: ${maxPrice.toInt()} JAP", color = Slate300, fontSize = 12.sp)
                Slider(
                    value = maxPrice,
                    onValueChange = { maxPrice = it },
                    valueRange = 0f..5000f,
                    colors = SliderDefaults.colors(
                        thumbColor = Indigo400,
                        activeTrackColor = Indigo400,
                        inactiveTrackColor = Slate700
                    )
                )
            }
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredAssets) { asset ->
                    AssetCard(asset, onBuyClick = { selectedAssetToBuy = asset })
                }
            }
        }
    }
    
    if (selectedAssetToBuy != null) {
        CheckoutBottomSheet(
            asset = selectedAssetToBuy!!,
            walletService = walletService,
            onDismiss = { selectedAssetToBuy = null }
        )
    }
}

@Composable
fun AssetCard(asset: Asset, onBuyClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(12.dp)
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
                    model = asset.assetUrl,
                    contentDescription = asset.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .align(Alignment.TopStart)
                ) {
                    Text(asset.ownershipType, color = Slate50, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(asset.title, color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Price: ${asset.priceJap} JAP", color = Indigo400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onBuyClick,
                    modifier = Modifier.fillMaxWidth().height(32.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                ) {
                    Text("Buy Now", fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutBottomSheet(
    asset: Asset,
    walletService: WalletService,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val balance by walletService.balance.collectAsState()
    var isPurchasing by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val networkFee = 0.5
    val totalAmount = asset.priceJap + networkFee

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Slate900,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate600) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isSuccess) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Success",
                    tint = Emerald400,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("Purchase Successful!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("You now own ${asset.title}", color = Slate300, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Done")
                }
            } else {
                Text(
                    text = "Checkout",
                    color = Slate50,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp).align(Alignment.Start)
                )
    
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = asset.assetUrl,
                        contentDescription = asset.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Slate800)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(asset.title, color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Creator ID: ${asset.creatorId}", color = Slate400, fontSize = 12.sp)
                    }
                }
    
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider(color = Slate800, thickness = 1.dp)
                Spacer(modifier = Modifier.height(24.dp))
    
                CheckoutRow(label = "Ownership Type", value = asset.ownershipType)
                Spacer(modifier = Modifier.height(12.dp))
                CheckoutRow(label = "Price", value = "${asset.priceJap} JAP", valueColor = Indigo400)
                Spacer(modifier = Modifier.height(12.dp))
                CheckoutRow(label = "Network Fee", value = "$networkFee JAP")
                
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider(color = Slate800, thickness = 1.dp)
                Spacer(modifier = Modifier.height(24.dp))
                
                CheckoutRow(
                    label = "Total (JAP)", 
                    value = "$totalAmount", 
                    valueColor = Emerald400, 
                    isTotal = true
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Current Balance: $balance JAP",
                    color = if (balance >= totalAmount) Slate400 else Color.Red.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.Start)
                )
    
                Spacer(modifier = Modifier.height(32.dp))
                
                Button(
                    onClick = {
                        if (balance >= totalAmount) {
                            isPurchasing = true
                            coroutineScope.launch {
                                val success = walletService.sendTip(asset.creatorId, totalAmount) // Reusing sendTip for transfer
                                isPurchasing = false
                                if (success) {
                                    isSuccess = true
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (balance >= totalAmount) Indigo600 else Slate700
                    ),
                    shape = RoundedCornerShape(25.dp),
                    enabled = !isPurchasing && balance >= totalAmount
                ) {
                    if (isPurchasing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = if (balance >= totalAmount) "Confirm Wallet Transfer" else "Insufficient Balance", 
                            fontSize = 16.sp, 
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun CheckoutRow(
    label: String, 
    value: String, 
    valueColor: Color = Slate50, 
    isTotal: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (isTotal) Slate50 else Slate300,
            fontSize = if (isTotal) 16.sp else 14.sp,
            fontWeight = if (isTotal) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = if (isTotal) 18.sp else 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

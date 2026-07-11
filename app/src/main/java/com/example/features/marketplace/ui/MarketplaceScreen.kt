package com.example.features.marketplace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    val isForSale: Boolean,
    val category: String,
    val isVerifiedSeller: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    onBack: () -> Unit = {}
) {
    var selectedAssetToBuy by remember { mutableStateOf<Asset?>(null) }
    val walletService = remember { WalletService() }
    
    var allAssets by remember { mutableStateOf(listOf(
        Asset("1", "creator1", "Exclusive Cyber Punk", "https://images.unsplash.com/photo-1535295972055-1c762f4483e5?w=500&q=80", 500.0, "EXCLUSIVE_RIGHTS", true, "Photos", true),
        Asset("2", "creator2", "Neon Dreams 4K", "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=500&q=80", 150.0, "PERSONAL_USE", false, "Videos", false),
        Asset("3", "creator3", "Future Synth Track", "https://images.unsplash.com/photo-1614613535308-eb5fbd3d2c17?w=500&q=80", 1200.0, "COMMERCIAL_RIGHTS", true, "Rights", true),
        Asset("4", "creator4", "Abstract Motion", "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=500&q=80", 3000.0, "FULL_OWNERSHIP", true, "Videos", true),
        Asset("5", "gameralex", "Pro Gaming Setup Course", "https://images.unsplash.com/photo-1542751371-adc38448a05e?w=500&q=80", 800.0, "REVENUE_SHARE", true, "Courses", true)
    )) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedOwnershipType by remember { mutableStateOf("ALL") }
    var maxPrice by remember { mutableStateOf(5000f) }

    var isManageMode by remember { mutableStateOf(false) }
    val selectedAssetsForManagement = remember { mutableStateListOf<String>() }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Trending", "Videos", "Photos", "Rights", "Courses", "Merch")
    
    val ownershipTypes = listOf("ALL", "COMMERCIAL_RIGHTS", "EXCLUSIVE_RIGHTS", "REVENUE_SHARE", "PERSONAL_USE", "FULL_OWNERSHIP")

    val filteredAssets = allAssets.filter { asset ->
        val matchesSearch = asset.title.contains(searchQuery, ignoreCase = true) || asset.creatorId.contains(searchQuery, ignoreCase = true)
        val matchesOwnership = selectedOwnershipType == "ALL" || asset.ownershipType == selectedOwnershipType
        val matchesPrice = asset.priceJap <= maxPrice
        val matchesTab = selectedTabIndex == 0 || asset.category == tabs[selectedTabIndex]
        val matchesSale = isManageMode || asset.isForSale
        matchesSearch && matchesOwnership && matchesPrice && matchesTab && matchesSale
    }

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
                        Text("Marketplace", fontWeight = FontWeight.Bold, color = Slate50) 
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950),
                actions = {
                    TextButton(onClick = { 
                        isManageMode = !isManageMode 
                        if (!isManageMode) selectedAssetsForManagement.clear()
                    }) {
                        Text(if (isManageMode) "Done" else "Manage", color = Gold400)
                    }
                }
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
                selectedTabIndex = selectedTabIndex,
                containerColor = Slate950,
                contentColor = Gold400,
                edgePadding = 16.dp,
                divider = {}
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(title, color = if (selectedTabIndex == index) Gold400 else Slate400) }
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search assets...", color = Slate400) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Gold400,
                        unfocusedBorderColor = Slate700,
                        focusedTextColor = Slate50,
                        unfocusedTextColor = Slate50,
                        cursorColor = Gold400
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
                                selectedContainerColor = Gold600,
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
                        thumbColor = Gold400,
                        activeTrackColor = Gold400,
                        inactiveTrackColor = Slate700
                    )
                )
            }
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredAssets) { asset ->
                    AssetCard(
                        asset = asset,
                        isManageMode = isManageMode,
                        isSelected = selectedAssetsForManagement.contains(asset.id),
                        onBuyClick = { 
                            if (isManageMode) {
                                if (selectedAssetsForManagement.contains(asset.id)) {
                                    selectedAssetsForManagement.remove(asset.id)
                                } else {
                                    selectedAssetsForManagement.add(asset.id)
                                }
                            } else {
                                selectedAssetToBuy = asset 
                            }
                        }
                    )
                }
            }
            
            if (isManageMode && selectedAssetsForManagement.isNotEmpty()) {
                Button(
                    onClick = {
                        allAssets = allAssets.map { asset ->
                            if (selectedAssetsForManagement.contains(asset.id)) {
                                asset.copy(isForSale = !asset.isForSale)
                            } else {
                                asset
                            }
                        }
                        selectedAssetsForManagement.clear()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold600)
                ) {
                    Text("Toggle 'For Sale' for Selected", fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
fun AssetCard(asset: Asset, isManageMode: Boolean, isSelected: Boolean, onBuyClick: () -> Unit) {
    var showVerificationDetails by remember { mutableStateOf(false) }

    if (showVerificationDetails) {
        AlertDialog(
            onDismissRequest = { showVerificationDetails = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified Seller",
                        tint = Emerald400,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Verified Jap ID", color = Slate50)
                }
            },
            text = {
                Column {
                    Text("Creator ID: ${asset.creatorId}", color = Slate300)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("This seller's identity has been securely verified through the centralized Jap ID system.", color = Slate400, fontSize = 14.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showVerificationDetails = false }) {
                    Text("Close", color = Gold400)
                }
            },
            containerColor = Slate900,
            titleContentColor = Slate50,
            textContentColor = Slate300
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(12.dp),
        onClick = { if (isManageMode) onBuyClick() }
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
                if (isManageMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onBuyClick() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                        colors = CheckboxDefaults.colors(checkedColor = Gold400)
                    )
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(asset.title, color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(enabled = asset.isVerifiedSeller) { showVerificationDetails = true }
                ) {
                    Text(asset.creatorId, color = Slate400, fontSize = 10.sp)
                    if (asset.isVerifiedSeller) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Verified Seller",
                            tint = Emerald400,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Price: ${asset.priceJap} JAP", color = Gold400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                if (!isManageMode) {
                    Button(
                        onClick = onBuyClick,
                        modifier = Modifier.fillMaxWidth().height(32.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold600)
                    ) {
                        Text("Buy Now", fontSize = 12.sp)
                    }
                } else {
                    Text(
                        text = if (asset.isForSale) "Status: For Sale" else "Status: Not For Sale", 
                        color = if (asset.isForSale) Emerald400 else Slate400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val networkFee = 0.5
    val totalAmount = asset.priceJap + networkFee

    val ownershipDescription = when(asset.ownershipType) {
        "EXCLUSIVE_RIGHTS" -> "Full exclusive rights. No other copies will be sold."
        "COMMERCIAL_RIGHTS" -> "Unlimited use for commercial projects and ads."
        "REVENUE_SHARE" -> "Earn a percentage of future platform revenue."
        "PERSONAL_USE" -> "For personal, non-commercial use only."
        "FULL_OWNERSHIP" -> "Complete transfer of IP and copyright."
        else -> "Standard platform license."
    }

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
                Text("Rights Acquired!", color = Slate50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("You have successfully purchased rights for:", color = Slate300, fontSize = 14.sp)
                Text(asset.title, color = Gold400, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Slate800)
                ) {
                    Text("Done")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buy Rights",
                        color = Slate50,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Secure", tint = Emerald400, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Secure Checkout", color = Emerald400, fontSize = 12.sp)
                    }
                }
    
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
                
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF312E81).copy(alpha = 0.3f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Rights Included", color = Color(0xFFC7D2FE), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(asset.ownershipType.replace("_", " "), color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(ownershipDescription, color = Slate300, fontSize = 13.sp)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
    
                CheckoutRow(label = "Asset Price", value = "${asset.priceJap} JAP")
                Spacer(modifier = Modifier.height(12.dp))
                CheckoutRow(label = "Network Fee", value = "$networkFee JAP")
                
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider(color = Slate800, thickness = 1.dp)
                Spacer(modifier = Modifier.height(24.dp))
                
                CheckoutRow(
                    label = "Total to Pay", 
                    value = "$totalAmount JAP", 
                    valueColor = Emerald400, 
                    isTotal = true
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Wallet Balance: $balance JAP",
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
                                    android.widget.Toast.makeText(context, "Purchased rights for ${asset.title}", android.widget.Toast.LENGTH_SHORT).show()
                                    isSuccess = true
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (balance >= totalAmount) Gold600 else Slate700
                    ),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isPurchasing && balance >= totalAmount
                ) {
                    if (isPurchasing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Slate50, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Processing Secure Transfer...", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    } else {
                        Text(
                            text = if (balance >= totalAmount) "Pay with Wallet" else "Insufficient Balance", 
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

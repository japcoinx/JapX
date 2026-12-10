package com.example.features.japid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.SocialProfileRepository
import com.example.core.network.BlockchainNetwork
import com.example.features.wallet.data.TurnkeyWalletManager
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JapIdScreen(
    onBack: () -> Unit = {},
    onNavigateToWallet: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        SocialProfileRepository.init(context)
    }

    val profileState by SocialProfileRepository.profileState.collectAsStateWithLifecycle()
    val walletState by TurnkeyWalletManager.uiState.collectAsStateWithLifecycle()

    val defaultSuggestion = remember(profileState.handle) {
        profileState.handle.removePrefix("@").lowercase().filter { it.isLetterOrDigit() || it == '-' }
    }
    var domainInput by remember { mutableStateOf("") }
    var selectedVerification by remember(profileState.japIdVerificationLevel) {
        mutableStateOf(
            profileState.japIdVerificationLevel.takeIf { it.isNotBlank() && it != "Anonymous" }
                ?: "Verified Human"
        )
    }
    var expanded by remember { mutableStateOf(false) }
    var selectedTld by remember { mutableStateOf(".jap") }
    var isConnecting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val tlds = listOf(".jap", ".kenya", ".dubai", ".singapore")
    val verifications = listOf("Verified Human", "Verified Creator", "Business")

    val normalizedCandidate = remember(domainInput, selectedTld) {
        SocialProfileRepository.normalizeJapIdDomain(domainInput, selectedTld)
    }
    val isReserved = remember(normalizedCandidate) {
        normalizedCandidate.isNotBlank() && SocialProfileRepository.isReservedJapId(normalizedCandidate)
    }
    val activeWalletAddr = walletState.solanaAddress ?: walletState.ethereumAddress

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.example.ui.components.JapXBrandLogo(
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("JAP ID & Identity", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("japid_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Slate100
                        )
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
                Spacer(modifier = Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .size(76.dp)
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
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Secure Your JapX Digital Identity",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Slate50,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Connect your .jap ID to authorize DAO ecosystem governance votes and verify your creator identity.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Slate400,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                if (profileState.isJapIdConnected && profileState.japIdDomain.isNotBlank()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("japid_connected_card"),
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "JAP ID Connected",
                                        tint = Emerald400,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = profileState.japIdDomain,
                                        color = Gold400,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(
                                    color = Emerald600.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        color = Emerald400,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Verification: ${profileState.japIdVerificationLevel} • Rep ${profileState.japIdReputationScore}",
                                color = Slate300,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (!profileState.japIdBoundWallet.isNullOrBlank()) {
                                    "Bound Wallet: ${profileState.japIdBoundWallet!!.take(8)}…${profileState.japIdBoundWallet!!.takeLast(6)}"
                                } else {
                                    "Wallet binding: Sign in on Wallet tab to bind cryptographic proof"
                                },
                                color = Slate400,
                                fontSize = 12.sp
                            )
                            if (!profileState.japIdIdentityProof.isNullOrBlank()) {
                                Text(
                                    text = "Turnkey Proof: ${profileState.japIdIdentityProof!!.take(18)}…",
                                    color = Emerald400,
                                    fontSize = 11.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onBack,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Gold600,
                                        contentColor = Slate950
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("japid_done_button")
                                ) {
                                    Text("Return & Vote", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        SocialProfileRepository.disconnectJapId()
                                        statusMessage = "Disconnected JAP ID."
                                    },
                                    border = BorderStroke(1.dp, Rose600.copy(alpha = 0.5f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose400),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("japid_disconnect_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LinkOff,
                                        contentDescription = "Disconnect JAP ID",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Disconnect")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }

                // Wallet link helper banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = BorderStroke(1.dp, Slate800),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (walletState.isAuthenticated && activeWalletAddr != null) {
                                    "JapX Wallet Linked"
                                } else {
                                    "JapX Wallet Not Signed In"
                                },
                                color = if (walletState.isAuthenticated) Emerald400 else Gold400,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeWalletAddr?.let { "${it.take(8)}…${it.takeLast(6)}" }
                                    ?: "Connect your wallet to sign JAP ID proofs and pay DAO voting fees.",
                                color = Slate400,
                                fontSize = 12.sp
                            )
                        }
                        if (!walletState.isAuthenticated) {
                            TextButton(
                                onClick = onNavigateToWallet,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = "Open Wallet",
                                    tint = Gold400,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Wallet", color = Gold400, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { raw ->
                            domainInput = raw.lowercase().filter { it.isLetterOrDigit() || it == '-' }
                            errorMessage = null
                        },
                        label = { Text("Desired .jap handle", color = Slate400) },
                        placeholder = { Text(defaultSuggestion.ifBlank { "creatorname" }, color = Slate500) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50,
                            focusedBorderColor = Gold500,
                            unfocusedBorderColor = Slate700
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("japid_domain_input")
                    )

                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier
                                .height(56.dp)
                                .padding(top = 8.dp),
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold400),
                            border = BorderStroke(1.dp, Slate700)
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

                if (defaultSuggestion.length >= 2 && domainInput.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { domainInput = defaultSuggestion },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Use profile handle: $defaultSuggestion$selectedTld", color = Gold400)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (normalizedCandidate.isNotBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate900),
                        border = BorderStroke(
                            1.dp,
                            if (isReserved) Rose500.copy(alpha = 0.5f) else Emerald500.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = normalizedCandidate,
                                    color = Slate50,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isReserved) {
                                        "Reserved ecosystem handle"
                                    } else if (walletState.isAuthenticated) {
                                        "Ready to bind with Turnkey cryptographic proof"
                                    } else {
                                        "Ready to claim & link to your profile"
                                    },
                                    color = Slate400,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = if (isReserved) "Reserved" else "Available",
                                color = if (isReserved) Rose400 else Emerald400,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                isConnecting = true
                                errorMessage = null
                                statusMessage = null

                                val networkForProof = when {
                                    walletState.isAuthenticated && !walletState.solanaAddress.isNullOrBlank() ->
                                        BlockchainNetwork.SOLANA
                                    walletState.isAuthenticated && !walletState.ethereumAddress.isNullOrBlank() ->
                                        BlockchainNetwork.ETHEREUM
                                    else -> null
                                }
                                val boundAddress = networkForProof?.let { walletState.addressFor(it) }
                                val proof = if (networkForProof != null) {
                                    TurnkeyWalletManager.signProofMessage(
                                        message = "JAPX-ID-LINK|$normalizedCandidate|$selectedVerification|${System.currentTimeMillis()}",
                                        network = networkForProof
                                    ).getOrNull()
                                } else {
                                    null
                                }

                                SocialProfileRepository.connectJapId(
                                    rawDomain = normalizedCandidate,
                                    verificationLevel = selectedVerification,
                                    boundWalletAddress = boundAddress,
                                    identityProof = proof
                                ).onSuccess { updated ->
                                    statusMessage = "Connected JAP ID: ${updated.japIdDomain}"
                                }.onFailure { err ->
                                    errorMessage = err.localizedMessage ?: "Failed to connect JAP ID."
                                }
                                isConnecting = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("japid_connect_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Gold600,
                            contentColor = Slate950
                        ),
                        shape = RoundedCornerShape(10.dp),
                        enabled = !isConnecting && !isReserved
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Slate950,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Connecting JAP ID…", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Connect $normalizedCandidate",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(errorMessage!!, color = Rose400, fontSize = 13.sp)
                }
                if (!statusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(statusMessage!!, color = Emerald400, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(28.dp))
                HorizontalDivider(color = Slate800)
                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Proof-of-Human Verification Tier",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Slate50,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Build a trusted anti-Sybil governance network. Select your verification tier before linking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate400,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                verifications.forEach { level ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedVerification == level) Slate800 else Slate900
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (selectedVerification == level) Gold500 else Slate800
                        ),
                        onClick = { selectedVerification = level }
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val icon = when (level) {
                                "Verified Human" -> Icons.Default.Person
                                "Verified Creator" -> Icons.Default.Stars
                                "Business" -> Icons.Default.Business
                                else -> Icons.Default.CheckCircle
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selectedVerification == level) Gold400 else Slate500
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(level, color = Slate100, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.weight(1f))
                            if (selectedVerification == level) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = Emerald400
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    border = BorderStroke(1.dp, Slate800)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Stars,
                                contentDescription = null,
                                tint = Gold400
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Reputation Score",
                                style = MaterialTheme.typography.titleMedium,
                                color = Slate50
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = profileState.japIdReputationScore.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Emerald400
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Your JAP-ID reputation reflects verified identity proofs and active JapX DAO governance participation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate400
                        )
                    }
                }
            }
        }
    }
}

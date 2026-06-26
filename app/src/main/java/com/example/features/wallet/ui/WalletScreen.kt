package com.example.features.wallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen() {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Japcoinpay", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = com.example.ui.theme.Slate950,
                    titleContentColor = com.example.ui.theme.Slate50
                )
            )
        },
        containerColor = com.example.ui.theme.Slate950
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(com.example.ui.theme.Slate900, com.example.ui.theme.Slate800)))
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TOTAL BALANCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = com.example.ui.theme.Slate400,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "1,240.50 JPC",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = com.example.ui.theme.Emerald400
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "≈ $1,240.50 USD",
                        style = MaterialTheme.typography.bodyMedium,
                        color = com.example.ui.theme.Slate400
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                WalletActionButton(
                    icon = Icons.Default.ArrowUpward,
                    label = "Send",
                    onClick = { },
                    containerColor = com.example.ui.theme.Indigo600,
                    contentColor = com.example.ui.theme.Slate50
                )
                WalletActionButton(
                    icon = Icons.Default.ArrowDownward,
                    label = "Receive",
                    onClick = { },
                    containerColor = com.example.ui.theme.Slate800,
                    contentColor = com.example.ui.theme.Slate50
                )
                WalletActionButton(
                    icon = Icons.Default.QrCode,
                    label = "Scan",
                    onClick = { },
                    containerColor = com.example.ui.theme.Slate800,
                    contentColor = com.example.ui.theme.Slate50
                )
            }
        }
    }
}

@Composable
fun WalletActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = com.example.ui.theme.Slate300)
    }
}

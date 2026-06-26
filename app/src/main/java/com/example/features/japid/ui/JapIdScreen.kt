package com.example.features.japid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JapIdScreen() {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jap ID", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = com.example.ui.theme.Slate400)
                    }
                },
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
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(com.example.ui.theme.Indigo500, com.example.ui.theme.Purple500))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "JD",
                    style = MaterialTheme.typography.displayMedium,
                    color = com.example.ui.theme.Slate50,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "John Doe",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = com.example.ui.theme.Slate50
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = "Verified ID",
                    tint = com.example.ui.theme.Emerald400,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "@johndoe",
                style = MaterialTheme.typography.bodyLarge,
                color = com.example.ui.theme.Slate400
            )

            Spacer(modifier = Modifier.height(32.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = com.example.ui.theme.Slate900),
                border = androidx.compose.foundation.BorderStroke(1.dp, com.example.ui.theme.Slate800)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Jap ID Verification Status", style = MaterialTheme.typography.titleMedium, color = com.example.ui.theme.Slate50)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Your identity is securely verified. You have full access to encrypted messaging and Japcoinpay features.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = com.example.ui.theme.Slate400
                    )
                }
            }
        }
    }
}

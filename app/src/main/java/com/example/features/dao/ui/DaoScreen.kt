package com.example.features.dao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

data class Proposal(
    val id: String,
    val title: String,
    val description: String,
    val votesFor: Int,
    val votesAgainst: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaoScreen(
    onBack: () -> Unit = {}
) {
    val proposals = remember {
        mutableStateListOf(
            Proposal("1", "Increase Creator Reward Pool", "Allocate an additional 5% of network fees to the daily creator reward pool to incentivize high-quality content.", 14500, 2300),
            Proposal("2", "Add Support for 4K Video Uploads", "Upgrade storage infrastructure to support 4K video uploads for verified creators.", 21000, 8900),
            Proposal("3", "Reduce Marketplace Transaction Fee", "Lower the fee for trading assets in the JapX Marketplace from 2.5% to 1.5%.", 34000, 1200)
        )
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
                        Text("DAO Governance", fontWeight = FontWeight.Bold, color = Slate50) 
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        },
        containerColor = Slate950
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Slate900),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Indigo500.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Community Revenue Sharing", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Your share of the platform's ad revenue, tips, and marketplace fees distributed this month.", color = Slate400, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("12,450", color = Emerald400, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("JAP", color = Emerald400, fontSize = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {},
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                        ) {
                            Text("Claim Reward", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Active Proposals",
                    color = Slate300,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            items(proposals) { proposal ->
                ProposalCard(proposal)
            }
        }
    }
}

@Composable
fun ProposalCard(proposal: Proposal) {
    var hasVoted by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(proposal.title, color = Slate50, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(proposal.description, color = Slate400, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(16.dp))
            
            val totalVotes = proposal.votesFor + proposal.votesAgainst
            val forPercentage = if (totalVotes > 0) proposal.votesFor.toFloat() / totalVotes else 0f
            
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("For: ${proposal.votesFor}", color = Emerald400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.weight(1f))
                Text("Against: ${proposal.votesAgainst}", color = Rose400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { forPercentage },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Rose400, RoundedCornerShape(4.dp)),
                color = Emerald400,
                trackColor = Rose400,
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { hasVoted = true },
                    enabled = !hasVoted,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald600)
                ) {
                    Icon(Icons.Default.ThumbUp, contentDescription = "Vote For", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Vote For")
                }
                Button(
                    onClick = { hasVoted = true },
                    enabled = !hasVoted,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Rose600)
                ) {
                    Icon(Icons.Default.ThumbDown, contentDescription = "Vote Against", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Vote Against")
                }
            }
        }
    }
}

package com.example.features.creator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis
import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis
import com.patrykandpatrick.vico.compose.chart.Chart
import com.patrykandpatrick.vico.compose.chart.line.lineChart
import com.patrykandpatrick.vico.core.entry.FloatEntry
import com.patrykandpatrick.vico.core.entry.entryModelOf

@Composable
fun EngagementChart() {
    val model = remember {
        val viewsData = listOf(4f, 12f, 8f, 16f, 24f, 20f, 32f).mapIndexed { i, value -> FloatEntry(i.toFloat(), value) }
        val likesData = listOf(1f, 3f, 2f, 4f, 6f, 5f, 8f).mapIndexed { i, value -> FloatEntry(i.toFloat(), value) }
        val sharesData = listOf(0f, 1f, 1f, 2f, 3f, 2f, 4f).mapIndexed { i, value -> FloatEntry(i.toFloat(), value) }
        entryModelOf(viewsData, likesData, sharesData)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Slate900),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Engagement Over Time", color = Slate50, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            
            Chart(
                chart = lineChart(
                    lines = listOf(
                        com.patrykandpatrick.vico.compose.chart.line.lineSpec(lineColor = Color(0xFF9ECE6A)),
                        com.patrykandpatrick.vico.compose.chart.line.lineSpec(lineColor = Color(0xFF7AA2F7)),
                        com.patrykandpatrick.vico.compose.chart.line.lineSpec(lineColor = Color(0xFFF7768E))
                    )
                ),
                model = model,
                startAxis = rememberStartAxis(),
                bottomAxis = rememberBottomAxis(),
                modifier = Modifier
                    .height(200.dp)
                    .fillMaxWidth()
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LegendItem(color = Color(0xFF9ECE6A), label = "Views")
                LegendItem(color = Color(0xFF7AA2F7), label = "Likes")
                LegendItem(color = Color(0xFFF7768E), label = "Shares")
            }
        }
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(12.dp).background(color, CircleShape))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

package com.example.features.explore.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen() {
    var searchQuery by remember { mutableStateOf("") }
    
    val thumbnails = listOf(
        "https://images.unsplash.com/photo-1542204165-65bf26472b9b?w=300&q=80",
        "https://images.unsplash.com/photo-1518770660439-4636190af475?w=300&q=80",
        "https://images.unsplash.com/photo-1498050108023-c5249f4df085?w=300&q=80",
        "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=300&q=80",
        "https://images.unsplash.com/photo-1511512578047-dfb367046420?w=300&q=80",
        "https://images.unsplash.com/photo-1552820728-8b83bb6b773f?w=300&q=80",
        "https://images.unsplash.com/photo-1614613535308-eb5fbd3d2c17?w=300&q=80",
        "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=300&q=80",
        "https://images.unsplash.com/photo-1535295972055-1c762f4483e5?w=300&q=80",
        "https://images.unsplash.com/photo-1519389950473-47ba0277781c?w=300&q=80"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search JapX...", color = Slate500) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Slate400) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).padding(end = 16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Slate700,
                            unfocusedBorderColor = Slate800,
                            focusedContainerColor = Slate900,
                            unfocusedContainerColor = Slate900,
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50
                        ),
                        shape = RoundedCornerShape(25.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Slate950)
            )
        },
        containerColor = Slate950
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            
            // Trending Tags
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("#JapCoin", "#Web3", "#Creator").forEach { tag ->
                    Box(
                        modifier = Modifier
                            .background(Slate900, RoundedCornerShape(16.dp))
                            .border(1.dp, Slate800, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(tag, color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(thumbnails) { url ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(0.7f)
                            .background(Slate900)
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = "Explore Item",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

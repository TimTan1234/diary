package com.example.diary.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.diary.navigation.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My Journal",
                style = MaterialTheme.typography.displayLarge
            )
            IconButton(onClick = { navController.navigate(Screen.Search.route) }) {
                Icon(Icons.Default.Search, contentDescription = "Search")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Mock Data for now
        val diaryEntries = listOf(
            DiaryEntryMock("March 11, 2026", "A beautiful spring morning...", "Sunny", "Home"),
            DiaryEntryMock("March 10, 2026", "Thinking about the future of AI.", "Cloudy", "Office"),
            DiaryEntryMock("March 09, 2026", "Visited the old library today.", "Rainy", "Downtown")
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(diaryEntries) { entry ->
                DiaryEntryCard(entry) {
                    navController.navigate(Screen.Editor.createRoute("id_123"))
                }
            }
        }
    }
}

@Composable
fun DiaryEntryCard(entry: DiaryEntryMock, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = entry.date,
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    text = "${entry.weather} • ${entry.location}",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = entry.preview,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2
            )
        }
    }
}

data class DiaryEntryMock(val date: String, val preview: String, val weather: String, val location: String)

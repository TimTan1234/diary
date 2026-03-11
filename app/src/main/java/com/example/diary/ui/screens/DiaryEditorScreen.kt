package com.example.diary.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.diary.ui.theme.LightSepia
import com.example.diary.ui.theme.SepiaAccent
import com.example.diary.ui.viewmodel.DiaryEditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryEditorScreen(
    navController: NavController,
    entryId: String?,
    diaryEditorViewModel: DiaryEditorViewModel = viewModel()
) {
    val uiState by diaryEditorViewModel.uiState.collectAsState()

    var manualWeather by remember { mutableStateOf<String?>(null) }
    var manualLocation by remember { mutableStateOf<String?>(null) }

    val autoWeather = "Rainy (Auto)"
    val autoLocation = "London (Auto)"

    LaunchedEffect(entryId) {
        diaryEditorViewModel.loadEntry(entryId)
    }

    LaunchedEffect(uiState.entryId) {
        manualWeather = uiState.weather.takeIf { it.isNotBlank() }
        manualLocation = uiState.location.takeIf { it.isNotBlank() }
    }

    DisposableEffect(Unit) {
        onDispose {
            diaryEditorViewModel.flushPendingAutoSave()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("March 11, 2026", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = if (uiState.isDraft) "Draft" else "Completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isDraft) SepiaAccent else Color(0xFF4CAF50)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        enabled = !uiState.isSaving,
                        onClick = {
                            if (uiState.isDraft) {
                                diaryEditorViewModel.saveEntry(onSuccess = {})
                            } else {
                                diaryEditorViewModel.markAsDraft()
                            }
                        }
                    ) {
                        Text(if (uiState.isDraft) "Finish" else "Edit")
                    }
                    IconButton(
                        enabled = !uiState.isSaving,
                        onClick = {
                            diaryEditorViewModel.saveEntry(onSuccess = {})
                        }
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save")
                    }
                }
            )
        },
        bottomBar = {
            EditorToolbar(
                onWeatherClick = {
                    val value = "Sunny"
                    manualWeather = value
                    diaryEditorViewModel.onWeatherChange(value)
                },
                onLocationClick = {
                    val value = "Paris, France"
                    manualLocation = value
                    diaryEditorViewModel.onLocationChange(value)
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            TextField(
                value = uiState.title,
                onValueChange = diaryEditorViewModel::onTitleChange,
                placeholder = { Text("Title", style = MaterialTheme.typography.headlineMedium) },
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                textStyle = MaterialTheme.typography.headlineMedium
            )

            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = Color.Gray
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$autoWeather • $autoLocation",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (manualWeather != null || manualLocation != null) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    manualWeather?.let {
                        MarkerChip(icon = Icons.Default.WbSunny, text = it) {
                            manualWeather = null
                            diaryEditorViewModel.onWeatherChange("")
                        }
                    }
                    manualLocation?.let {
                        MarkerChip(icon = Icons.Default.LocationOn, text = it) {
                            manualLocation = null
                            diaryEditorViewModel.onLocationChange("")
                        }
                    }
                }
            }

            TextField(
                value = uiState.content,
                onValueChange = diaryEditorViewModel::onContentChange,
                placeholder = { Text("Start writing...", style = MaterialTheme.typography.bodyLarge) },
                modifier = Modifier.fillMaxSize(),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                textStyle = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
fun MarkerChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onDelete: () -> Unit) {
    Surface(
        color = LightSepia,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.clickable { }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = SepiaAccent)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = SepiaAccent)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                Icons.Default.Close,
                contentDescription = "Remove",
                modifier = Modifier
                    .size(14.dp)
                    .clickable { onDelete() },
                tint = SepiaAccent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorToolbar(
    onWeatherClick: () -> Unit,
    onLocationClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        LazyRow(
            modifier = Modifier
                .padding(8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { IconButton(onClick = { }) { Icon(Icons.Default.FormatBold, "Bold") } }
            item { IconButton(onClick = { }) { Icon(Icons.Default.FormatItalic, "Italic") } }
            item { IconButton(onClick = { }) { Icon(Icons.Default.PhotoCamera, "Photo") } }
            item { IconButton(onClick = onWeatherClick) { Icon(Icons.Default.WbSunny, "Add Weather Marker") } }
            item { IconButton(onClick = onLocationClick) { Icon(Icons.Default.LocationOn, "Add Location Marker") } }
            item { IconButton(onClick = { }) { Icon(Icons.Default.SentimentSatisfied, "Mood") } }
            item { IconButton(onClick = { }) { Icon(Icons.Default.LocalOffer, "Tag") } }
        }
    }
}

@Composable
fun FlowRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    content: @Composable () -> Unit
) {
    androidx.compose.foundation.layout.Row(
        modifier = modifier,
        horizontalArrangement = horizontalArrangement,
        content = { content() }
    )
}

package com.example.diary.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import com.example.diary.ui.theme.InkColor
import com.example.diary.ui.theme.PaperBackground
import com.example.diary.ui.theme.SepiaAccent
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.*

@Composable
fun CalendarScreen(navController: NavController) {
    var selectedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val daysWithEntries = remember { setOf(1, 5, 11, 15, 20, 28) }

    if (showDatePicker) {
        MonthYearPickerDialog(
            initialMonth = selectedMonth,
            onDismiss = { showDatePicker = false },
            onConfirm = { newMonth ->
                selectedMonth = newMonth
                showDatePicker = false
            }
        )
    }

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
            IconButton(onClick = { selectedMonth = selectedMonth.minusMonths(1) }) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month")
            }
            
            Row(
                modifier = Modifier
                    .clickable { showDatePicker = true }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${selectedMonth.year}",
                    style = MaterialTheme.typography.headlineMedium
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose Date")
            }
            
            IconButton(onClick = { selectedMonth = selectedMonth.plusMonths(1) }) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next Month")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            val daysOfWeek = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            daysOfWeek.forEach { day ->
                Text(
                    text = day,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = Color.Gray
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val firstDayOfMonth = selectedMonth.atDay(1).dayOfWeek.value % 7
        val daysInMonth = selectedMonth.lengthOfMonth()
        val totalCells = 42

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.height(300.dp)
        ) {
            items(totalCells) { index ->
                val dayNumber = index - firstDayOfMonth + 1
                val isCurrentMonthDay = dayNumber in 1..daysInMonth
                
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrentMonthDay) {
                        val isSelected = selectedDate.dayOfMonth == dayNumber && 
                                        selectedDate.month == selectedMonth.month &&
                                        selectedDate.year == selectedMonth.year
                        val hasEntry = daysWithEntries.contains(dayNumber)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    color = if (isSelected) InkColor else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedDate = selectedMonth.atDay(dayNumber) },
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = dayNumber.toString(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) Color.White else InkColor,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (hasEntry) {
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .background(
                                            if (isSelected) Color.White else SepiaAccent,
                                            CircleShape
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Entries on ${selectedDate.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${selectedDate.dayOfMonth}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        if (daysWithEntries.contains(selectedDate.dayOfMonth)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Memory from ${selectedMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}",
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 18.sp)
                    )
                    Text("A beautiful day recorded in your diary.", style = MaterialTheme.typography.bodyLarge)
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No entries for this day", style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
            }
        }
    }
}

@Composable
fun MonthYearPickerDialog(
    initialMonth: YearMonth,
    onDismiss: () -> Unit,
    onConfirm: (YearMonth) -> Unit
) {
    var tempMonth by remember { mutableStateOf(initialMonth.monthValue) }
    var tempYear by remember { mutableStateOf(initialMonth.year) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Select Date", 
                    style = MaterialTheme.typography.headlineMedium, 
                    color = InkColor
                )
                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    LazyColumn(modifier = Modifier.height(200.dp).weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        items((1..12).toList()) { m ->
                            val isSelected = m == tempMonth
                            Text(
                                text = java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { tempMonth = m }
                                    .padding(8.dp)
                                    .background(if (isSelected) SepiaAccent else Color.Transparent, RoundedCornerShape(8.dp)),
                                textAlign = TextAlign.Center,
                                color = if (isSelected) Color.White else InkColor,
                                style = if (isSelected) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyLarge
                            )
                        }
                    }

                    LazyColumn(modifier = Modifier.height(200.dp).weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val currentYear = LocalDate.now().year
                        items((currentYear - 20..currentYear + 20).toList()) { y ->
                            val isSelected = y == tempYear
                            Text(
                                text = y.toString(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { tempYear = y }
                                    .padding(8.dp)
                                    .background(if (isSelected) SepiaAccent else Color.Transparent, RoundedCornerShape(8.dp)),
                                textAlign = TextAlign.Center,
                                color = if (isSelected) Color.White else InkColor,
                                style = if (isSelected) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { 
                        Text("Cancel", color = SepiaAccent) 
                    }
                    Button(
                        onClick = { onConfirm(YearMonth.of(tempYear, tempMonth)) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SepiaAccent,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Confirm", 
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

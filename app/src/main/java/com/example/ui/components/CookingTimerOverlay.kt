package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.localization.LocalizedStrings
import com.example.model.CookingTimerState
import com.example.timer.CookingTimerManager
import com.example.ui.theme.GoldenAccent
import com.example.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookingTimerSheet(
    timers: List<CookingTimerState>,
    timerManager: CookingTimerManager,
    strings: LocalizedStrings,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customMinutes by remember { mutableStateOf("8") }
    var customLabel by remember { mutableStateOf("") }

    val primaryTimer = timers.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.secondary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = GoldenAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.cookingTimer,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_timer_sheet")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            if (primaryTimer != null) {
                val progress = if (primaryTimer.totalSeconds > 0) {
                    primaryTimer.remainingSeconds.toFloat() / primaryTimer.totalSeconds.toFloat()
                } else 0f

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(186.dp)
                        .align(Alignment.CenterHorizontally)
                ) {
                    val primaryColor = if (primaryTimer.finished) GoldenAccent else MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 14.dp.toPx()
                        drawArc(
                            color = Color.White.copy(alpha = 0.16f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = primaryColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress.coerceIn(0f, 1f),
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = timerManager.formatDuration(primaryTimer.remainingSeconds),
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (primaryTimer.finished) "Time's up!" else primaryTimer.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (primaryTimer.finished) GoldenAccent else Color.White.copy(alpha = 0.75f)
                        )
                    }
                }

                // Controls row for primary timer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { timerManager.toggleStartPause(primaryTimer.id) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (primaryTimer.running) GoldenAccent else SuccessGreen,
                            contentColor = if (primaryTimer.running) Color.Black else Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("timer_primary_toggle")
                    ) {
                        Icon(
                            imageVector = if (primaryTimer.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (primaryTimer.running) strings.pause else strings.startTimer)
                    }

                    OutlinedButton(
                        onClick = { timerManager.resetTimer(primaryTimer.id) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("timer_primary_reset")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.resetTimer)
                    }
                }
            }

            // Preset chips: 5m, 10m, 15m, 30m
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf(5, 10, 15, 30).forEach { mins ->
                    FilterChip(
                        selected = primaryTimer?.totalSeconds == mins * 60,
                        onClick = { timerManager.selectPreset(mins) },
                        label = { Text("${mins}m") },
                        modifier = Modifier.testTag("timer_preset_$mins")
                    )
                }
            }

            // Custom timer adder (supports multiple simultaneous timers)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it },
                    label = { Text("Label", color = Color.White.copy(alpha = 0.7f)) },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f)
                )
                OutlinedTextField(
                    value = customMinutes,
                    onValueChange = { input -> customMinutes = input.filter { it.isDigit() }.take(3) },
                    label = { Text("Min", color = Color.White.copy(alpha = 0.7f)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
                Button(
                    onClick = {
                        val mins = customMinutes.toIntOrNull()?.coerceIn(1, 180) ?: 5
                        timerManager.addTimer(
                            label = customLabel.ifBlank { "${mins}m Timer" },
                            minutes = mins,
                            autoStart = true
                        )
                        customLabel = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("add_custom_timer_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = strings.addCustomTimer)
                }
            }

            if (timers.size > 1 || timers.any { it.finished }) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(timers, key = { it.id }) { timer ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (timer.finished) GoldenAccent.copy(alpha = 0.25f)
                                else Color.White.copy(alpha = 0.1f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (timer.finished) {
                                        Icon(
                                            Icons.Filled.NotificationsActive,
                                            contentDescription = "Timer finished",
                                            tint = GoldenAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Column {
                                        Text(timer.label, color = Color.White, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = timerManager.formatDuration(timer.remainingSeconds),
                                            color = GoldenAccent,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { timerManager.toggleStartPause(timer.id) }) {
                                        Icon(
                                            imageVector = if (timer.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (timer.running) strings.pause else strings.startTimer,
                                            tint = Color.White
                                        )
                                    }
                                    IconButton(onClick = { timerManager.resetTimer(timer.id) }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = strings.resetTimer, tint = Color.White)
                                    }
                                    if (timers.size > 1) {
                                        IconButton(onClick = { timerManager.removeTimer(timer.id) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove", tint = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

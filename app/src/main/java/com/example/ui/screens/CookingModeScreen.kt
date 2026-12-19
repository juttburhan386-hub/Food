package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.localization.LocalizedStrings
import com.example.model.CookingTimerState
import com.example.model.Recipe
import com.example.model.SupportedLanguage
import com.example.timer.CookingTimerManager
import com.example.tts.VoiceCoachManager
import com.example.tts.VoicePlayerUiState
import com.example.ui.components.RecipeHeroImage
import com.example.ui.components.VoicePlayerPanel
import com.example.ui.theme.GoldenAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookingModeScreen(
    recipe: Recipe,
    languageCode: String,
    strings: LocalizedStrings,
    voiceState: VoicePlayerUiState,
    voiceCoachManager: VoiceCoachManager,
    timers: List<CookingTimerState>,
    timerManager: CookingTimerManager,
    onOpenTimerSheet: () -> Unit,
    onBack: () -> Unit,
    isTranslating: Boolean = false,
    onOpenLanguagePicker: () -> Unit = {},
    onTranslateRecipe: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler {
        voiceCoachManager.stop()
        onBack()
    }

    val currentLanguage = remember(languageCode) { SupportedLanguage.fromCode(languageCode) }
    val localized = remember(recipe, languageCode) { recipe.localized(languageCode) }
    val needsTranslation = languageCode != "en" && !recipe.translations.containsKey(languageCode)
    val steps = localized.steps.ifEmpty { listOf(localized.description) }

    var checklistExpanded by remember { mutableStateOf(false) }
    var checkedIndices by remember(recipe.id) { mutableStateOf(setOf<Int>()) }

    LaunchedEffect(recipe.id, languageCode, needsTranslation) {
        if (needsTranslation && !isTranslating) {
            onTranslateRecipe(languageCode)
        }
    }

    LaunchedEffect(recipe.id, languageCode, steps) {
        voiceCoachManager.configureSession(
            steps = steps,
            language = currentLanguage,
            startAtStep = voiceState.currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0)),
            autoStart = !needsTranslation
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceCoachManager.stop()
        }
    }

    val currentIndex = voiceState.currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val progress = (currentIndex + 1).toFloat() / steps.size.coerceAtLeast(1).toFloat()
    val primaryTimer = timers.firstOrNull()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.cookingMode, color = Color.White) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            voiceCoachManager.stop()
                            onBack()
                        },
                        modifier = Modifier.testTag("cooking_mode_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenLanguagePicker,
                        modifier = Modifier.testTag("cooking_mode_language_button")
                    ) {
                        Icon(Icons.Filled.Translate, contentDescription = "Change language", tint = Color.White)
                    }
                    IconButton(
                        onClick = onOpenTimerSheet,
                        modifier = Modifier.testTag("cooking_mode_timer_button")
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = strings.cookingTimer, tint = GoldenAccent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.secondary
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.secondary,
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Step Progress
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.stepOf} ${currentIndex + 1} / ${steps.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldenAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = localized.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = GoldenAccent,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                }

                RecipeHeroImage(
                    imageKey = recipe.imageKey,
                    imageUrl = recipe.imageUrl,
                    contentDescription = localized.title,
                    recipeId = recipe.id,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(20.dp))
                )

                // Large Readable Active Instruction Card
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .testTag("cooking_language_pill")
                                .clickable(onClick = onOpenLanguagePicker)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isTranslating) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "Translating to ${currentLanguage.nativeName}...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${currentLanguage.flag} ${currentLanguage.nativeName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Text(
                            text = steps[currentIndex],
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                lineHeight = 32.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("cooking_step_text")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { voiceCoachManager.previousStep(speakIfActive = true) },
                                enabled = currentIndex > 0,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("cooking_prev_step")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.previous)
                            }

                            Button(
                                onClick = { voiceCoachManager.nextStep(speakIfActive = true) },
                                enabled = currentIndex + 1 < steps.size,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("cooking_next_step")
                            ) {
                                Text(strings.next)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Quick Timer Bar
                if (primaryTimer != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cooking_timer_card")
                            .clickable(onClick = onOpenTimerSheet)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = null,
                                    tint = GoldenAccent,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = strings.cookingTimer,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                    Text(
                                        text = timerManager.formatDuration(primaryTimer.remainingSeconds),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = GoldenAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Button(
                                onClick = { timerManager.toggleStartPause(primaryTimer.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text(if (primaryTimer.running) strings.pause else strings.startTimer)
                            }
                        }
                    }
                }

                // Full Voice Coach Controls
                VoicePlayerPanel(
                    voiceState = voiceState,
                    currentLanguage = currentLanguage,
                    strings = strings,
                    totalSteps = steps.size,
                    onPlay = { voiceCoachManager.play() },
                    onPause = { voiceCoachManager.pause() },
                    onResume = { voiceCoachManager.resume() },
                    onStop = { voiceCoachManager.stop() },
                    onPrevious = { voiceCoachManager.previousStep(speakIfActive = true) },
                    onNext = { voiceCoachManager.nextStep(speakIfActive = true) },
                    onRepeat = { voiceCoachManager.repeatCurrentStep() },
                    onSpeedChange = { voiceCoachManager.setSpeechRate(it) },
                    onVolumeChange = { voiceCoachManager.setVolume(it) },
                    onSelectVoice = { voiceCoachManager.selectVoice(it) }
                )

                // Collapsible Ingredient Checklist
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cooking_checklist_toggle")
                                .clickable { checklistExpanded = !checklistExpanded }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.ingredientChecklist} (${checkedIndices.size}/${localized.ingredients.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = if (checklistExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = strings.ingredientChecklist
                            )
                        }
                        AnimatedVisibility(visible = checklistExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                localized.ingredients.forEachIndexed { idx, ing ->
                                    val checked = idx in checkedIndices
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                checkedIndices = if (checked) checkedIndices - idx else checkedIndices + idx
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${ing.amount} ${ing.unit} ${ing.name}".trim(),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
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

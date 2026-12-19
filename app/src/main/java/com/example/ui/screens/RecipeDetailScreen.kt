package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalizedStrings
import com.example.model.Recipe
import com.example.model.ReviewItem
import com.example.model.SupportedLanguage
import com.example.tts.VoiceCoachManager
import com.example.tts.VoicePlayerUiState
import com.example.ui.components.DifficultyBadge
import com.example.ui.components.RecipeHeroImage
import com.example.ui.components.VoicePlayerPanel
import com.example.data.OnlineRecipeService
import com.example.ui.theme.GoldenAccent
import com.example.utils.RecipeSharePrintHelper
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    recipe: Recipe,
    languageCode: String,
    strings: LocalizedStrings,
    isFavorite: Boolean,
    isSignedIn: Boolean,
    isTranslating: Boolean,
    reviews: List<ReviewItem>,
    voiceState: VoicePlayerUiState,
    voiceCoachManager: VoiceCoachManager,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTranslateRecipe: (String) -> Unit,
    onAddIngredientsToShopping: (Int) -> Unit,
    onStartCookingMode: () -> Unit,
    onSubmitReview: (Int, String) -> Unit,
    onOpenLanguagePicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val currentLanguage = remember(languageCode) { SupportedLanguage.fromCode(languageCode) }
    val localized = remember(recipe, languageCode) { recipe.localized(languageCode) }
    val needsTranslation = languageCode != "en" && !recipe.translations.containsKey(languageCode)
    val baseServings = remember(recipe) { recipe.servings.toInt().coerceAtLeast(1) }
    var targetServings by remember(recipe.id) { mutableIntStateOf(baseServings) }
    var showVoicePanel by remember { mutableStateOf(false) }

    var reviewRating by remember { mutableIntStateOf(5) }
    var reviewComment by remember { mutableStateOf("") }

    LaunchedEffect(recipe.id, languageCode, needsTranslation) {
        if (needsTranslation && !isTranslating) {
            onTranslateRecipe(languageCode)
        }
    }

    LaunchedEffect(recipe.id, languageCode, localized.steps) {
        voiceCoachManager.configureSession(
            steps = localized.steps,
            language = currentLanguage,
            startAtStep = 0,
            autoStart = false
        )
    }

    val averageRating = remember(recipe.baseRating, reviews) {
        if (reviews.isEmpty()) recipe.baseRating
        else ((recipe.baseRating + reviews.map { it.rating.toDouble() }.average()) / 2.0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(localized.title, maxLines = 1) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenLanguagePicker,
                        modifier = Modifier.testTag("detail_language_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = "Change language",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = strings.favorites,
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { RecipeSharePrintHelper.shareRecipe(context, recipe, localized, targetServings) },
                        modifier = Modifier.testTag("detail_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = strings.shareRecipe)
                    }
                    IconButton(
                        onClick = {
                            RecipeSharePrintHelper.printRecipe(
                                context,
                                recipe,
                                localized,
                                targetServings,
                                currentLanguage.isRtl
                            )
                        },
                        modifier = Modifier.testTag("detail_print_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = strings.printRecipe)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Image
                item {
                    RecipeHeroImage(
                        imageKey = recipe.imageKey,
                        imageUrl = recipe.imageUrl,
                        contentDescription = localized.title,
                        recipeId = recipe.id,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                }

                // Title, Rating, Description
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = recipe.category,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            DifficultyBadge(difficulty = recipe.difficulty, strings = strings)
                            Spacer(modifier = Modifier.weight(1f))
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = GoldenAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f (%d)", averageRating, reviews.size + 12),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = localized.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = localized.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = onOpenLanguagePicker,
                                modifier = Modifier.testTag("detail_switch_language_chip")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("${currentLanguage.flag} ${currentLanguage.nativeName}")
                            }
                            if (needsTranslation) {
                                FilledTonalButton(
                                    onClick = { onTranslateRecipe(languageCode) },
                                    enabled = !isTranslating,
                                    modifier = Modifier.testTag("translate_online_recipe_button")
                                ) {
                                    if (isTranslating) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Translating...")
                                    } else {
                                        Text("Translate")
                                    }
                                }
                            }
                        }
                    }
                }

                // Prep / Cook / Total / Serving Adjuster Cards
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetaTile(
                            label = strings.prep,
                            value = "${recipe.prepMinutes} ${strings.min}",
                            modifier = Modifier.weight(1f)
                        )
                        MetaTile(
                            label = strings.cook,
                            value = "${recipe.cookMinutes} ${strings.min}",
                            modifier = Modifier.weight(1f)
                        )
                        MetaTile(
                            label = strings.total,
                            value = "${recipe.totalMinutes} ${strings.min}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.serves}: $targetServings",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (targetServings > 1) targetServings-- },
                                    modifier = Modifier.testTag("servings_decrease_button")
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease servings")
                                }
                                Text(
                                    text = "$targetServings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    onClick = { if (targetServings < 24) targetServings++ },
                                    modifier = Modifier.testTag("servings_increase_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase servings")
                                }
                            }
                        }
                    }
                }

                // Ingredients List + Add to Shopping List
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.ingredients,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalButton(
                                    onClick = { onAddIngredientsToShopping(targetServings) },
                                    modifier = Modifier.testTag("add_to_shopping_button")
                                ) {
                                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.addToShopping)
                                }
                            }

                            localized.ingredients.forEach { ing ->
                                val scaledAmt = ing.scaledAmount(baseServings, targetServings)
                                val qtyText = listOf(scaledAmt, ing.unit).filter { it.isNotBlank() }.joinToString(" ")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "• ${ing.name}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (qtyText.isNotBlank()) {
                                        Text(
                                            text = qtyText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Nutrition Information Card (hidden for online recipes without calorie metadata)
                if (recipe.calories > 0L) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = strings.nutrition,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    NutritionBadge(strings.calories, "${recipe.calories} kcal")
                                    NutritionBadge(strings.protein, "${recipe.proteinGrams}g")
                                    NutritionBadge(strings.carbs, "${recipe.carbsGrams}g")
                                    NutritionBadge(strings.fat, "${recipe.fatGrams}g")
                                }
                            }
                        }
                    }
                }

                // Instructions Header + Voice Toggle + Start Cooking CTA
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.instructions,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            FilledTonalButton(
                                onClick = { showVoicePanel = !showVoicePanel },
                                modifier = Modifier.testTag("toggle_voice_player_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.tapToListen)
                            }
                        }

                        Button(
                            onClick = onStartCookingMode,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("start_cooking_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.startCooking,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (showVoicePanel) {
                            VoicePlayerPanel(
                                voiceState = voiceState,
                                currentLanguage = currentLanguage,
                                strings = strings,
                                totalSteps = localized.steps.size,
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
                        }
                    }
                }

                // Step-by-step instructions (highlighting currently spoken step)
                itemsIndexed(localized.steps) { idx, stepText ->
                    val isCurrentlySpoken = voiceState.isPlaying && voiceState.currentStepIndex == idx
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrentlySpoken) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = if (isCurrentlySpoken) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isCurrentlySpoken) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = stepText,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    showVoicePanel = true
                                    voiceCoachManager.play(idx)
                                },
                                modifier = Modifier.testTag("speak_step_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Listen to step ${idx + 1}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Reviews & Ratings Section
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = strings.reviewsAndRatings,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            if (isSignedIn) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    (1..5).forEach { star ->
                                        IconButton(
                                            onClick = { reviewRating = star },
                                            modifier = Modifier.testTag("review_star_$star")
                                        ) {
                                            Icon(
                                                imageVector = if (star <= reviewRating) Icons.Filled.Star else Icons.Filled.StarBorder,
                                                contentDescription = "$star stars",
                                                tint = GoldenAccent
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = reviewComment,
                                    onValueChange = { reviewComment = it },
                                    placeholder = { Text(strings.writeReview) },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("review_comment_input")
                                )

                                Button(
                                    onClick = {
                                        onSubmitReview(reviewRating, reviewComment)
                                        reviewComment = ""
                                    },
                                    modifier = Modifier.testTag("submit_review_button")
                                ) {
                                    Text(strings.submitReview)
                                }
                            } else {
                                Text(
                                    text = "Sign in with Google from Profile to rate and review recipes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            reviews.forEach { review ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(review.authorName, fontWeight = FontWeight.Bold)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Filled.Star,
                                                    contentDescription = null,
                                                    tint = GoldenAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(" ${review.rating}")
                                            }
                                        }
                                        if (review.comment.isNotBlank()) {
                                            Text(review.comment, style = MaterialTheme.typography.bodyMedium)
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

@Composable
private fun MetaTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NutritionBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

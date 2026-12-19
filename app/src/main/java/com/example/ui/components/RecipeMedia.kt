package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.DinnerDining
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.Icecream
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalPizza
import androidx.compose.material.icons.filled.LunchDining
import androidx.compose.material.icons.filled.RamenDining
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RiceBowl
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SoupKitchen
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.RecipePhotoResolver
import com.example.localization.LocalizedStrings
import com.example.model.Recipe
import com.example.ui.theme.GoldenAccent
import com.example.ui.theme.SuccessGreen

@DrawableRes
fun drawableForImageKey(imageKey: String): Int = when (imageKey.lowercase()) {
    "biryani" -> R.drawable.img_biryani_royal
    "pizza" -> R.drawable.img_margherita_pizza
    "cake" -> R.drawable.img_chocolate_cake
    "burger" -> R.drawable.img_gourmet_burger_1797691724296
    else -> R.drawable.img_pasta_creamy
}

fun iconForCategoryKey(iconKey: String): ImageVector = when (iconKey.lowercase()) {
    "breakfast" -> Icons.Filled.FreeBreakfast
    "lunch" -> Icons.Filled.LunchDining
    "dinner" -> Icons.Filled.DinnerDining
    "fast_food" -> Icons.Filled.Fastfood
    "pizza" -> Icons.Filled.LocalPizza
    "burgers" -> Icons.Filled.LunchDining
    "desserts" -> Icons.Filled.Icecream
    "cakes" -> Icons.Filled.Cake
    "drinks" -> Icons.Filled.LocalBar
    "salads" -> Icons.Filled.Spa
    "chinese" -> Icons.Filled.RamenDining
    "pakistani" -> Icons.Filled.RiceBowl
    "indian" -> Icons.Filled.RiceBowl
    "italian" -> Icons.Filled.DinnerDining
    "snacks" -> Icons.Filled.BakeryDining
    "healthy" -> Icons.Filled.Eco
    "vegetarian" -> Icons.Filled.Eco
    "soups" -> Icons.Filled.SoupKitchen
    else -> Icons.Filled.Restaurant
}

@Composable
fun RecipeHeroImage(
    imageKey: String,
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    recipeId: String = ""
) {
    val context = LocalContext.current
    val fallbackRes = drawableForImageKey(imageKey)
    val normalizedPrimary = remember(imageUrl) { RecipePhotoResolver.normalizeImageUrl(imageUrl) }

    var resolvedFallbackUrl by remember(recipeId, contentDescription) {
        mutableStateOf(RecipePhotoResolver.getCachedUrl(recipeId, contentDescription))
    }
    var primaryFailed by remember(normalizedPrimary) { mutableStateOf(false) }

    val activeUrl = when {
        normalizedPrimary.isNotBlank() && !primaryFailed -> normalizedPrimary
        !resolvedFallbackUrl.isNullOrBlank() -> resolvedFallbackUrl.orEmpty()
        else -> ""
    }

    LaunchedEffect(recipeId, contentDescription, normalizedPrimary, primaryFailed) {
        val needsLookup = (normalizedPrimary.isBlank() || primaryFailed) && resolvedFallbackUrl.isNullOrBlank()
        if (needsLookup && contentDescription.isNotBlank()) {
            resolvedFallbackUrl = RecipePhotoResolver.resolvePhotoUrl(recipeId, contentDescription)
        }
    }

    if (activeUrl.isNotBlank() && activeUrl.startsWith("https://")) {
        val imageRequest = remember(activeUrl, context) {
            ImageRequest.Builder(context)
                .data(activeUrl)
                .crossfade(true)
                .addHeader("User-Agent", "RecipeBookAndroidApp/1.0")
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = contentDescription,
            placeholder = painterResource(fallbackRes),
            error = painterResource(fallbackRes),
            onError = {
                if (activeUrl == normalizedPrimary) {
                    primaryFailed = true
                }
            },
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(fallbackRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@Composable
fun DifficultyBadge(
    difficulty: String,
    strings: LocalizedStrings,
    modifier: Modifier = Modifier
) {
    val label = when (difficulty.lowercase()) {
        "easy" -> strings.easy
        "medium" -> strings.medium
        "hard" -> strings.hard
        else -> difficulty
    }
    val tint = when (difficulty.lowercase()) {
        "easy" -> SuccessGreen
        "medium" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun RecipeCard(
    recipe: Recipe,
    languageCode: String,
    strings: LocalizedStrings,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val localized = recipe.localized(languageCode)
    val heartColor by animateColorAsState(
        targetValue = if (isFavorite) MaterialTheme.colorScheme.primary else Color.White,
        label = "favoriteTint"
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("recipe_card_${recipe.id}")
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            ) {
                RecipeHeroImage(
                    imageKey = recipe.imageKey,
                    imageUrl = recipe.imageUrl,
                    contentDescription = localized.title,
                    recipeId = recipe.id,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.22f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.45f)
                                )
                            )
                        )
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = recipe.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .testTag("favorite_toggle_${recipe.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.35f))
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                            tint = heartColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = GoldenAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", recipe.baseRating),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = localized.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${recipe.totalMinutes} ${strings.min}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DifficultyBadge(difficulty = recipe.difficulty, strings = strings)
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.localization.LocalizedStrings
import com.example.model.CategoryItem
import com.example.model.FavoriteEntry
import com.example.model.Recipe
import com.example.model.SupportedLanguage
import com.example.ui.components.RecipeCard
import com.example.ui.components.RecipeHeroImage
import com.example.ui.components.iconForCategoryKey
import com.example.ui.theme.GoldenAccent

@Composable
fun HomeScreen(
    recipes: List<Recipe>,
    categories: List<CategoryItem>,
    favorites: List<FavoriteEntry>,
    recentlyViewedIds: List<String>,
    languageCode: String,
    strings: LocalizedStrings,
    onOpenRecipe: (String) -> Unit,
    onToggleFavorite: (Recipe) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onOpenCategory: (String?) -> Unit,
    onOpenFavoritesTab: () -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenTimerSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val favIds = remember(favorites) { favorites.map { it.recipeId }.toSet() }
    val currentLang = remember(languageCode) { SupportedLanguage.fromCode(languageCode) }

    val dailyRecipe = remember(recipes) {
        recipes.firstOrNull { it.dailySpecial } ?: recipes.firstOrNull()
    }
    val featuredRecipes = remember(recipes) { recipes.filter { it.featured }.ifEmpty { recipes.take(5) } }
    val popularRecipes = remember(recipes) { recipes.filter { it.popular }.ifEmpty { recipes.take(6) } }
    val latestRecipes = remember(recipes) {
        recipes.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(6)
    }
    val recentlyViewedRecipes = remember(recipes, recentlyViewedIds) {
        val map = recipes.associateBy { it.id }
        recentlyViewedIds.mapNotNull { map[it] }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Branded Dark Culinary Hero Header + Search Bar
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.secondary,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f)
                            )
                        ),
                        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_art),
                                contentDescription = strings.appName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                            )
                            Column {
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.tagline,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldenAccent
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenLanguagePicker,
                                modifier = Modifier.testTag("home_language_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Language,
                                    contentDescription = strings.selectLanguage,
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onOpenTimerSheet,
                                modifier = Modifier.testTag("home_timer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = strings.cookingTimer,
                                    tint = GoldenAccent
                                )
                            }
                            IconButton(
                                onClick = onOpenFavoritesTab,
                                modifier = Modifier.testTag("home_favorites_shortcut")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = strings.favorites,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    strings.searchPlaceholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = { onSearchSubmit(searchQuery) },
                                        modifier = Modifier.testTag("home_search_go")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Search"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { onSearchSubmit(searchQuery) }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_search_input")
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("home_open_filters_button")
                                .clickable { onSearchSubmit(searchQuery) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = strings.filters,
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Daily Recipe Highlight Banner
        if (dailyRecipe != null) {
            item {
                val localizedDaily = dailyRecipe.localized(languageCode)
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.dailyRecipe} · ${currentLang.flag}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_recipe_card")
                            .clickable { onOpenRecipe(dailyRecipe.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = GoldenAccent.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = strings.dailyRecipe,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldenAccent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = localizedDaily.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${dailyRecipe.totalMinutes} ${strings.min} · ${dailyRecipe.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Button(
                                    onClick = { onOpenRecipe(dailyRecipe.id) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(strings.viewRecipe, style = MaterialTheme.typography.labelLarge)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            RecipeHeroImage(
                                imageKey = dailyRecipe.imageKey,
                                imageUrl = dailyRecipe.imageUrl,
                                contentDescription = localizedDaily.title,
                                recipeId = dailyRecipe.id,
                                modifier = Modifier
                                    .size(124.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        }
                    }
                }
            }
        }

        // Recommended Categories Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = strings.recommendedCategories,
                    seeAllLabel = strings.seeAll,
                    onSeeAll = { onOpenCategory(null) }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(categories.take(10), key = { it.id }) { category ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(78.dp)
                                .testTag("home_category_${category.id}")
                                .clickable { onOpenCategory(category.name) }
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                tonalElevation = 2.dp,
                                modifier = Modifier.size(62.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = iconForCategoryKey(category.iconKey),
                                        contentDescription = category.name,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Featured Recipes Row
        item {
            RecipeCarouselSection(
                title = strings.featuredRecipes,
                seeAllLabel = strings.seeAll,
                recipes = featuredRecipes,
                favIds = favIds,
                languageCode = languageCode,
                strings = strings,
                onSeeAll = { onOpenCategory(null) },
                onOpenRecipe = onOpenRecipe,
                onToggleFavorite = onToggleFavorite
            )
        }

        // Popular Recipes Row
        item {
            RecipeCarouselSection(
                title = strings.popularRecipes,
                seeAllLabel = strings.seeAll,
                recipes = popularRecipes,
                favIds = favIds,
                languageCode = languageCode,
                strings = strings,
                onSeeAll = { onOpenCategory(null) },
                onOpenRecipe = onOpenRecipe,
                onToggleFavorite = onToggleFavorite
            )
        }

        // Recently Viewed Section
        if (recentlyViewedRecipes.isNotEmpty()) {
            item {
                RecipeCarouselSection(
                    title = strings.recentlyViewed,
                    seeAllLabel = strings.seeAll,
                    recipes = recentlyViewedRecipes,
                    favIds = favIds,
                    languageCode = languageCode,
                    strings = strings,
                    onSeeAll = { onOpenCategory(null) },
                    onOpenRecipe = onOpenRecipe,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        // Latest Recipes Row
        item {
            RecipeCarouselSection(
                title = strings.latestRecipes,
                seeAllLabel = strings.seeAll,
                recipes = latestRecipes,
                favIds = favIds,
                languageCode = languageCode,
                strings = strings,
                onSeeAll = { onOpenCategory(null) },
                onOpenRecipe = onOpenRecipe,
                onToggleFavorite = onToggleFavorite
            )
        }

        // Quick Favorites Shortcut Banner
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("home_favorites_banner")
                    .clickable(onClick = onOpenFavoritesTab)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = strings.myFavorites,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${favorites.size} saved",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = strings.myFavorites,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    seeAllLabel: String,
    onSeeAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onSeeAll) {
            Text(text = seeAllLabel, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RecipeCarouselSection(
    title: String,
    seeAllLabel: String,
    recipes: List<Recipe>,
    favIds: Set<String>,
    languageCode: String,
    strings: LocalizedStrings,
    onSeeAll: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    onToggleFavorite: (Recipe) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = title, seeAllLabel = seeAllLabel, onSeeAll = onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(recipes, key = { it.id }) { recipe ->
                RecipeCard(
                    recipe = recipe,
                    languageCode = languageCode,
                    strings = strings,
                    isFavorite = recipe.id in favIds,
                    onToggleFavorite = { onToggleFavorite(recipe) },
                    onClick = { onOpenRecipe(recipe.id) },
                    modifier = Modifier.width(214.dp)
                )
            }
        }
    }
}

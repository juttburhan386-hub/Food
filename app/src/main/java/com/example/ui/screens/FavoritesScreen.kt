package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.localization.LocalizedStrings
import com.example.model.FavoriteEntry
import com.example.model.Recipe
import com.example.ui.components.RecipeCard

@Composable
fun FavoritesScreen(
    favorites: List<FavoriteEntry>,
    allRecipes: List<Recipe>,
    languageCode: String,
    strings: LocalizedStrings,
    onOpenRecipe: (String) -> Unit,
    onToggleFavorite: (Recipe) -> Unit,
    onExploreCategories: () -> Unit,
    modifier: Modifier = Modifier
) {
    val favoriteRecipes = remember(favorites, allRecipes) {
        val recipeMap = allRecipes.associateBy { it.id }
        favorites.mapNotNull { fav -> recipeMap[fav.recipeId] }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 168.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = strings.myFavorites,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (favoriteRecipes.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = strings.emptyFavorites,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onExploreCategories,
                        modifier = Modifier.testTag("favorites_explore_button")
                    ) {
                        Text(strings.categories)
                    }
                }
            }
        } else {
            items(favoriteRecipes, key = { it.id }) { recipe ->
                RecipeCard(
                    recipe = recipe,
                    languageCode = languageCode,
                    strings = strings,
                    isFavorite = true,
                    onToggleFavorite = { onToggleFavorite(recipe) },
                    onClick = { onOpenRecipe(recipe.id) }
                )
            }
        }
    }
}

package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ResolvedSearchQuery
import com.example.localization.LocalizedStrings
import com.example.model.CategoryItem
import com.example.model.FavoriteEntry
import com.example.model.Recipe
import com.example.model.RecipeFilterState
import com.example.model.SortOption
import com.example.ui.components.RecipeCard
import com.example.ui.components.iconForCategoryKey

@Composable
fun CategoriesAndSearchScreen(
    categories: List<CategoryItem>,
    filteredRecipes: List<Recipe>,
    filterState: RecipeFilterState,
    favorites: List<FavoriteEntry>,
    languageCode: String,
    strings: LocalizedStrings,
    isSearchingOnline: Boolean,
    onlineSearchError: String?,
    resolvedQuery: ResolvedSearchQuery? = null,
    onSearchWorldNow: (String) -> Unit,
    onUpdateFilter: ((RecipeFilterState) -> RecipeFilterState) -> Unit,
    onResetFilters: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    onToggleFavorite: (Recipe) -> Unit,
    modifier: Modifier = Modifier
) {
    val favIds = remember(favorites) { favorites.map { it.recipeId }.toSet() }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showCategoryGrid by remember { mutableStateOf(true) }

    val sortLabel = when (filterState.sortOption) {
        SortOption.POPULAR -> strings.mostPopular
        SortOption.HIGHEST_RATED -> strings.highestRated
        SortOption.NEWEST -> strings.newest
        SortOption.QUICKEST -> strings.quickest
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
        // Search Bar + Toggle Categories Grid
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.categories,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { showCategoryGrid = !showCategoryGrid },
                        modifier = Modifier.testTag("toggle_category_grid")
                    ) {
                        Text(if (showCategoryGrid) "Compact" else "Show All ${categories.size}")
                    }
                }

                OutlinedTextField(
                    value = filterState.query,
                    onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
                    placeholder = { Text("Search any dish worldwide (e.g. Tacos, Biryani, Sushi)...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSearchingOnline) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .padding(end = 4.dp)
                                )
                            }
                            if (filterState.query.isNotEmpty()) {
                                IconButton(onClick = { onUpdateFilter { it.copy(query = "") } }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                                }
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (filterState.query.trim().length >= 2) {
                                onSearchWorldNow(filterState.query)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_filter_input")
                )

                // Quick worldwide suggestions + live status
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                isSearchingOnline -> "Searching worldwide recipes..."
                                !onlineSearchError.isNullOrBlank() -> onlineSearchError
                                resolvedQuery?.didCorrect == true ->
                                    "Showing results for \"${resolvedQuery.effective}\" (corrected from \"${resolvedQuery.original}\")"
                                else -> "Live worldwide search (TheMealDB • DummyJSON • Forkify)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (!onlineSearchError.isNullOrBlank() && filterState.query.trim().length >= 2) {
                            IconButton(
                                onClick = { onSearchWorldNow(filterState.query) },
                                modifier = Modifier.testTag("retry_world_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Retry search",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                if (filterState.query.isBlank() && filterState.selectedCategory == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val worldIdeas = listOf(
                            "Biryani", "Pizza", "Burger", "Pani Puri", "Karahi",
                            "Pasta", "Momos", "Tacos", "Sushi", "Cake"
                        )
                        items(worldIdeas) { dish ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onUpdateFilter { it.copy(query = dish, selectedCategory = null) }
                                    onSearchWorldNow(dish)
                                },
                                label = { Text(dish) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("world_idea_${dish.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }
        }

        // All 18 Categories Showcase (Expandable grid or compact horizontal strip)
        if (showCategoryGrid && filterState.query.isBlank() && filterState.selectedCategory == null) {
            items(categories, key = { it.id }) { category ->
                val selected = filterState.selectedCategory.equals(category.name, ignoreCase = true)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_tile_${category.id}")
                        .clickable {
                            onUpdateFilter {
                                it.copy(
                                    selectedCategory = if (selected) null else category.name
                                )
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = iconForCategoryKey(category.iconKey),
                                    contentDescription = category.name,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = filterState.selectedCategory == null,
                            onClick = { onUpdateFilter { it.copy(selectedCategory = null) } },
                            label = { Text(strings.seeAll) }
                        )
                    }
                    items(categories, key = { it.id }) { category ->
                        val isSelected = filterState.selectedCategory.equals(category.name, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onUpdateFilter {
                                    it.copy(selectedCategory = if (isSelected) null else category.name)
                                }
                            },
                            label = { Text(category.name) }
                        )
                    }
                }
            }
        }

        // Filter Chips + Sort Bar
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.filters,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            OutlinedButton(
                                onClick = { sortMenuOpen = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("sort_dropdown_button")
                            ) {
                                Text("${strings.sortBy}: $sortLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false }
                            ) {
                                listOf(
                                    SortOption.POPULAR to strings.mostPopular,
                                    SortOption.HIGHEST_RATED to strings.highestRated,
                                    SortOption.NEWEST to strings.newest,
                                    SortOption.QUICKEST to strings.quickest
                                ).forEach { (opt, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onUpdateFilter { it.copy(sortOption = opt) }
                                            sortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = onResetFilters,
                            modifier = Modifier.testTag("clear_filters_button")
                        ) {
                            Text(strings.clearAll, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val diffFilters = listOf("Easy" to strings.easy, "Medium" to strings.medium, "Hard" to strings.hard)
                    items(diffFilters) { (raw, label) ->
                        val active = filterState.difficulty == raw
                        FilterChip(
                            selected = active,
                            onClick = {
                                onUpdateFilter { it.copy(difficulty = if (active) null else raw) }
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("filter_diff_${raw.lowercase()}")
                        )
                    }
                    val timeFilters = listOf(15 to strings.under15, 30 to strings.under30, 60 to strings.under60)
                    items(timeFilters) { (mins, label) ->
                        val active = filterState.maxMinutes == mins
                        FilterChip(
                            selected = active,
                            onClick = {
                                onUpdateFilter { it.copy(maxMinutes = if (active) null else mins) }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("filter_time_$mins")
                        )
                    }
                    item {
                        val active = filterState.vegetarianFilter == true
                        FilterChip(
                            selected = active,
                            onClick = {
                                onUpdateFilter { it.copy(vegetarianFilter = if (active) null else true) }
                            },
                            label = { Text(strings.vegetarian) },
                            modifier = Modifier.testTag("filter_veg")
                        )
                    }
                    item {
                        val active = filterState.vegetarianFilter == false
                        FilterChip(
                            selected = active,
                            onClick = {
                                onUpdateFilter { it.copy(vegetarianFilter = if (active) null else false) }
                            },
                            label = { Text(strings.nonVeg) },
                            modifier = Modifier.testTag("filter_non_veg")
                        )
                    }
                }
            }
        }

        // Results Section Header
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = "${filteredRecipes.size} Recipes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (filteredRecipes.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isSearchingOnline) "Searching worldwide recipes..."
                        else "No matching recipes found.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (filterState.query.trim().length >= 2 && !isSearchingOnline) {
                        OutlinedButton(
                            onClick = { onSearchWorldNow(filterState.query) },
                            modifier = Modifier.testTag("search_world_empty_cta")
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Search \"${filterState.query.trim()}\" online")
                        }
                    }
                    OutlinedButton(onClick = onResetFilters) {
                        Text(strings.clearAll)
                    }
                }
            }
        } else {
            items(filteredRecipes, key = { "res_${it.id}" }) { recipe ->
                RecipeCard(
                    recipe = recipe,
                    languageCode = languageCode,
                    strings = strings,
                    isFavorite = recipe.id in favIds,
                    onToggleFavorite = { onToggleFavorite(recipe) },
                    onClick = { onOpenRecipe(recipe.id) }
                )
            }
        }
    }
}

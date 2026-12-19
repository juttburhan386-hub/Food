package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalizedStrings
import com.example.model.CategoryItem
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.RecipeTranslation
import com.example.model.SupportedLanguage
import com.example.model.UserProfile
import com.example.ui.theme.GoldenAccent
import com.example.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    recipes: List<Recipe>,
    categories: List<CategoryItem>,
    users: List<UserProfile>,
    strings: LocalizedStrings,
    onSaveRecipe: (Recipe, Boolean, (Boolean) -> Unit) -> Unit,
    onDeleteRecipe: (String) -> Unit,
    onToggleFlags: (Recipe, Boolean?, Boolean?, Boolean?) -> Unit,
    onSaveCategory: (String, String, (Boolean) -> Unit) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingRecipe by remember { mutableStateOf<Recipe?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.adminDashboard, color = Color.White, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondary)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 920.dp)
                    .fillMaxSize()
            ) {
                // Summary Stats Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminStatCard(
                        title = "Recipes",
                        value = "${recipes.size}",
                        icon = Icons.Filled.MenuBook,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatCard(
                        title = "Users",
                        value = "${users.size}",
                        icon = Icons.Filled.Group,
                        tint = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatCard(
                        title = "Categories",
                        value = "${categories.size}",
                        icon = Icons.Filled.Category,
                        tint = GoldenAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Quick Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            isCreatingNew = true
                            editingRecipe = Recipe(
                                id = "",
                                title = "",
                                description = "",
                                category = categories.firstOrNull()?.name ?: "Lunch",
                                cuisine = "International",
                                difficulty = "Easy",
                                prepMinutes = 10,
                                cookMinutes = 15,
                                servings = 2,
                                ingredients = listOf(Ingredient("Olive Oil", "1", "tbsp")),
                                steps = listOf("Prepare ingredients and cook until golden.")
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_add_recipe_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Recipe")
                    }
                    OutlinedButton(
                        onClick = { showAddCategoryDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_add_category_button")
                    ) {
                        Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Category")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Recipes (${recipes.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Users (${users.size})") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Categories (${categories.size})") }
                    )
                }

                when (selectedTab) {
                    0 -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(recipes, key = { it.id }) { recipe ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = recipe.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${recipe.category} · ${recipe.difficulty} · ${recipe.totalMinutes} min",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        isCreatingNew = false
                                                        editingRecipe = recipe
                                                    },
                                                    modifier = Modifier.testTag("admin_edit_${recipe.id}")
                                                ) {
                                                    Icon(Icons.Filled.Edit, contentDescription = "Edit recipe")
                                                }
                                                IconButton(
                                                    onClick = { onDeleteRecipe(recipe.id) },
                                                    modifier = Modifier.testTag("admin_delete_${recipe.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Delete recipe",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }

                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            item {
                                                FilterChip(
                                                    selected = recipe.featured,
                                                    onClick = { onToggleFlags(recipe, !recipe.featured, null, null) },
                                                    label = { Text("Featured") }
                                                )
                                            }
                                            item {
                                                FilterChip(
                                                    selected = recipe.popular,
                                                    onClick = { onToggleFlags(recipe, null, !recipe.popular, null) },
                                                    label = { Text("Popular") }
                                                )
                                            }
                                            item {
                                                FilterChip(
                                                    selected = recipe.dailySpecial,
                                                    onClick = { onToggleFlags(recipe, null, null, !recipe.dailySpecial) },
                                                    label = { Text("Daily Special") },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(users, key = { it.userId }) { user ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.displayName, fontWeight = FontWeight.Bold)
                                            Text(
                                                user.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = user.preferredLanguage.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(categories, key = { it.id }) { cat ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(cat.name, fontWeight = FontWeight.SemiBold)
                                        Text("#${cat.sortOrder}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingRecipe?.let { target ->
        RecipeEditorDialog(
            initial = target,
            categories = categories,
            isCreatingNew = isCreatingNew,
            onSave = { updated ->
                onSaveRecipe(updated, !isCreatingNew) { ok ->
                    if (ok) editingRecipe = null
                }
            },
            onDismiss = { editingRecipe = null }
        )
    }

    if (showAddCategoryDialog) {
        var newCatName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = { Text("Add Category") },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("admin_category_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCatName.isNotBlank()) {
                            onSaveCategory(newCatName, "restaurant") { ok ->
                                if (ok) showAddCategoryDialog = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("admin_category_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecipeEditorDialog(
    initial: Recipe,
    categories: List<CategoryItem>,
    isCreatingNew: Boolean,
    onSave: (Recipe) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(initial.category) }
    var cuisine by remember { mutableStateOf(initial.cuisine) }
    var difficulty by remember { mutableStateOf(initial.difficulty) }
    var prepMinutes by remember { mutableStateOf(initial.prepMinutes.toString()) }
    var cookMinutes by remember { mutableStateOf(initial.cookMinutes.toString()) }
    var servings by remember { mutableStateOf(initial.servings.toString()) }
    var vegetarian by remember { mutableStateOf(initial.vegetarian) }
    var featured by remember { mutableStateOf(initial.featured) }
    var popular by remember { mutableStateOf(initial.popular) }
    var dailySpecial by remember { mutableStateOf(initial.dailySpecial) }
    var imageUrl by remember { mutableStateOf(initial.imageUrl) }
    var ingredientsText by remember {
        mutableStateOf(
            initial.ingredients.joinToString("\n") { "${it.amount}|${it.unit}|${it.name}" }
        )
    }
    var stepsText by remember { mutableStateOf(initial.steps.joinToString("\n")) }

    // Multi-language translation state (supports editing any non-English language)
    val translationMap = remember {
        mutableStateMapOf<String, RecipeTranslation>().apply { putAll(initial.translations) }
    }
    var selectedLang by remember { mutableStateOf(SupportedLanguage.UR) }
    var langMenuOpen by remember { mutableStateOf(false) }

    val activeTrans = translationMap[selectedLang.code] ?: RecipeTranslation()
    var transTitle by remember(selectedLang) { mutableStateOf(activeTrans.title) }
    var transDesc by remember(selectedLang) { mutableStateOf(activeTrans.description) }
    var transSteps by remember(selectedLang) { mutableStateOf(activeTrans.steps.joinToString("\n")) }

    fun flushCurrentTranslation() {
        if (transTitle.isNotBlank() || transDesc.isNotBlank() || transSteps.isNotBlank()) {
            translationMap[selectedLang.code] = RecipeTranslation(
                title = transTitle.trim(),
                description = transDesc.trim(),
                ingredients = activeTrans.ingredients,
                steps = transSteps.lines().map { it.trim() }.filter { it.isNotEmpty() }
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCreatingNew) "Add Recipe" else "Edit Recipe") },
        text = {
            Column(
                modifier = Modifier
                    .height(420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Recipe Title (EN)") },
                    singleLine = true,
                    modifier = Modifier.testTag("admin_recipe_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (EN)") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (e.g. ${categories.firstOrNull()?.name ?: "Lunch"})") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = cuisine,
                    onValueChange = { cuisine = it },
                    label = { Text("Cuisine") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Easy", "Medium", "Hard").forEach { diff ->
                        FilterChip(
                            selected = difficulty == diff,
                            onClick = { difficulty = diff },
                            label = { Text(diff) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prepMinutes,
                        onValueChange = { prepMinutes = it.filter { c -> c.isDigit() } },
                        label = { Text("Prep m") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cookMinutes,
                        onValueChange = { cookMinutes = it.filter { c -> c.isDigit() } },
                        label = { Text("Cook m") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = servings,
                        onValueChange = { servings = it.filter { c -> c.isDigit() } },
                        label = { Text("Serves") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text("Image URL (optional)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = ingredientsText,
                    onValueChange = { ingredientsText = it },
                    label = { Text("Ingredients (amt|unit|name per line)") },
                    minLines = 3
                )
                OutlinedTextField(
                    value = stepsText,
                    onValueChange = { stepsText = it },
                    label = { Text("Steps (one per line)") },
                    minLines = 3
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Vegetarian")
                    Switch(checked = vegetarian, onCheckedChange = { vegetarian = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Featured")
                    Switch(checked = featured, onCheckedChange = { featured = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Popular")
                    Switch(checked = popular, onCheckedChange = { popular = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Daily Special")
                    Switch(checked = dailySpecial, onCheckedChange = { dailySpecial = it })
                }

                // Translation section
                Text("Translation Editor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { langMenuOpen = true }) {
                        Text("${selectedLang.flag} ${selectedLang.englishName} (${selectedLang.nativeName})")
                    }
                    DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                        SupportedLanguage.entries.filter { it.code != "en" }.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text("${lang.flag} ${lang.englishName} (${lang.nativeName})") },
                                onClick = {
                                    flushCurrentTranslation()
                                    selectedLang = lang
                                    langMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = transTitle,
                    onValueChange = { transTitle = it },
                    label = { Text("Title (${selectedLang.code.uppercase()})") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = transDesc,
                    onValueChange = { transDesc = it },
                    label = { Text("Description (${selectedLang.code.uppercase()})") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = transSteps,
                    onValueChange = { transSteps = it },
                    label = { Text("Steps (${selectedLang.code.uppercase()})") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    flushCurrentTranslation()
                    val parsedIngredients = ingredientsText.lines().mapNotNull { line ->
                        val trimmed = line.trim()
                        if (trimmed.isEmpty()) return@mapNotNull null
                        val parts = trimmed.split("|")
                        when {
                            parts.size >= 3 -> Ingredient(
                                name = parts[2].trim(),
                                amount = parts[0].trim(),
                                unit = parts[1].trim()
                            )
                            parts.size == 2 -> Ingredient(name = parts[1].trim(), amount = parts[0].trim(), unit = "")
                            else -> Ingredient(name = trimmed, amount = "", unit = "")
                        }
                    }
                    val parsedSteps = stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        initial.copy(
                            title = title,
                            description = description,
                            category = category,
                            cuisine = cuisine,
                            difficulty = difficulty,
                            prepMinutes = prepMinutes.toLongOrNull() ?: 10L,
                            cookMinutes = cookMinutes.toLongOrNull() ?: 15L,
                            servings = servings.toLongOrNull()?.coerceAtLeast(1L) ?: 2L,
                            vegetarian = vegetarian,
                            featured = featured,
                            popular = popular,
                            dailySpecial = dailySpecial,
                            imageUrl = imageUrl,
                            ingredients = parsedIngredients,
                            steps = parsedSteps,
                            translations = translationMap.toMap()
                        )
                    )
                },
                modifier = Modifier.testTag("admin_recipe_save_button")
            ) {
                Text("Save Recipe")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

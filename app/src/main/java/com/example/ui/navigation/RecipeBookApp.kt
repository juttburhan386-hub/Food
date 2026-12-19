package com.example.ui.navigation

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.GoogleAuthHelper
import com.example.data.FirestoreRepository
import com.example.data.PreferencesManager
import com.example.localization.AppStrings
import com.example.model.SupportedLanguage
import com.example.ui.components.CookingTimerSheet
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CategoriesAndSearchScreen
import com.example.ui.screens.CookingModeScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguageSelectorDialog
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecipeDetailScreen
import com.example.ui.screens.ShoppingListScreen
import com.example.ui.theme.RecipeBookTheme
import com.example.viewmodel.RecipeBookViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val CATEGORIES = "categories"
    const val FAVORITES = "favorites"
    const val SHOPPING = "shopping"
    const val PROFILE = "profile"
    const val RECIPE_DETAIL = "recipe_detail/{recipeId}"
    const val COOKING_MODE = "cooking_mode/{recipeId}"
    const val ADMIN_DASHBOARD = "admin_dashboard"

    fun recipeDetail(recipeId: String) = "recipe_detail/$recipeId"
    fun cookingMode(recipeId: String) = "cooking_mode/$recipeId"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun RecipeBookRoot(
    repository: FirestoreRepository,
    preferencesManager: PreferencesManager
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentUser by GoogleAuthHelper.authStateFlow().collectAsStateWithLifecycle(initialValue = null)
    var isGuestMode by rememberSaveable { mutableStateOf(false) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val preferredLanguage by preferencesManager.preferredLanguage.collectAsStateWithLifecycle(initialValue = "en")
    val darkMode by preferencesManager.darkMode.collectAsStateWithLifecycle(initialValue = false)

    val activeLanguage = remember(preferredLanguage) { SupportedLanguage.fromCode(preferredLanguage) }
    val strings = remember(preferredLanguage) { AppStrings.forLanguage(preferredLanguage) }
    val layoutDirection = if (activeLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    LaunchedEffect(currentUser?.uid) {
        if (currentUser != null) {
            isGuestMode = false
            authError = null
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        RecipeBookTheme(darkTheme = darkMode) {
            if (currentUser == null && !isGuestMode) {
                AuthScreen(
                    strings = strings,
                    isLoading = authLoading,
                    errorMessage = authError,
                    onGoogleSignIn = {
                        authLoading = true
                        authError = null
                        scope.launch {
                            GoogleAuthHelper.signInWithGoogle(context)
                                .onFailure { err -> authError = err.localizedMessage }
                            authLoading = false
                        }
                    },
                    onContinueAsGuest = {
                        isGuestMode = true
                        authError = null
                    }
                )
            } else {
                val sessionKey = currentUser?.uid ?: "guest_session"
                key(sessionKey) {
                    val viewModel: RecipeBookViewModel = viewModel(
                        key = "recipe_book_vm_$sessionKey",
                        factory = viewModelFactory {
                            initializer {
                                RecipeBookViewModel(
                                    appContext = context.applicationContext,
                                    user = currentUser,
                                    repository = repository,
                                    preferencesManager = preferencesManager
                                )
                            }
                        }
                    )
                    RecipeBookMainShell(
                        viewModel = viewModel,
                        currentUser = currentUser,
                        authLoading = authLoading,
                        onGoogleSignIn = {
                            authLoading = true
                            scope.launch {
                                GoogleAuthHelper.signInWithGoogle(context)
                                    .onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.localizedMessage ?: "Sign-in failed.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                authLoading = false
                            }
                        },
                        onSignOut = {
                            scope.launch {
                                GoogleAuthHelper.signOut(context)
                                isGuestMode = false
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeBookMainShell(
    viewModel: RecipeBookViewModel,
    currentUser: FirebaseUser?,
    authLoading: Boolean,
    onGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val recipes by viewModel.allRecipes.collectAsStateWithLifecycle()
    val filteredRecipes by viewModel.filteredRecipes.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val shoppingItems by viewModel.shoppingItems.collectAsStateWithLifecycle()
    val recentlyViewedIds by viewModel.recentlyViewedIds.collectAsStateWithLifecycle()
    val reviews by viewModel.currentRecipeReviews.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val languageCode by viewModel.preferredLanguage.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminUsers by viewModel.adminUsersList.collectAsStateWithLifecycle()
    val catalogLoaded by viewModel.catalogLoaded.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val timerStates by viewModel.timerStates.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isSearchingOnline by viewModel.isSearchingOnline.collectAsStateWithLifecycle()
    val onlineSearchError by viewModel.onlineSearchError.collectAsStateWithLifecycle()
    val resolvedSearchQuery by viewModel.resolvedSearchQuery.collectAsStateWithLifecycle()
    val translatingRecipeId by viewModel.translatingRecipeId.collectAsStateWithLifecycle()

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }

    val strings = remember(languageCode) { AppStrings.forLanguage(languageCode) }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topLevelTabs = remember(strings) {
        listOf(
            BottomTab(Routes.HOME, strings.home, Icons.Filled.Home, "nav_home"),
            BottomTab(Routes.CATEGORIES, strings.categories, Icons.Filled.Category, "nav_categories"),
            BottomTab(Routes.FAVORITES, strings.favorites, Icons.Filled.Favorite, "nav_favorites"),
            BottomTab(Routes.SHOPPING, strings.shopping, Icons.Filled.ShoppingCart, "nav_shopping"),
            BottomTab(Routes.PROFILE, strings.profile, Icons.Filled.Person, "nav_profile")
        )
    }

    val showChromeNavigation = currentRoute in topLevelTabs.map { it.route }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showChromeNavigation && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChromeNavigation && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        topLevelTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateToTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("${tab.testTag}_rail")
                            )
                        }
                    }
                }

                if (!catalogLoaded && recipes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                recipes = recipes,
                                categories = categories,
                                favorites = favorites,
                                recentlyViewedIds = recentlyViewedIds,
                                languageCode = languageCode,
                                strings = strings,
                                onOpenRecipe = { id ->
                                    viewModel.openRecipeDetails(id)
                                    navController.navigate(Routes.recipeDetail(id))
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onSearchSubmit = { query ->
                                    viewModel.updateFilter { it.copy(query = query, selectedCategory = null) }
                                    viewModel.searchWorldRecipes(query)
                                    navigateToTab(Routes.CATEGORIES)
                                },
                                onOpenCategory = { cat ->
                                    viewModel.selectCategoryForBrowse(cat)
                                    navigateToTab(Routes.CATEGORIES)
                                },
                                onOpenFavoritesTab = { navigateToTab(Routes.FAVORITES) },
                                onOpenLanguagePicker = { showLanguageDialog = true },
                                onOpenTimerSheet = { showTimerSheet = true }
                            )
                        }

                        composable(Routes.CATEGORIES) {
                            CategoriesAndSearchScreen(
                                categories = categories,
                                filteredRecipes = filteredRecipes,
                                filterState = filterState,
                                favorites = favorites,
                                languageCode = languageCode,
                                strings = strings,
                                isSearchingOnline = isSearchingOnline,
                                onlineSearchError = onlineSearchError,
                                resolvedQuery = resolvedSearchQuery,
                                onSearchWorldNow = viewModel::searchWorldRecipes,
                                onUpdateFilter = viewModel::updateFilter,
                                onResetFilters = viewModel::resetFilters,
                                onOpenRecipe = { id ->
                                    viewModel.openRecipeDetails(id)
                                    navController.navigate(Routes.recipeDetail(id))
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) }
                            )
                        }

                        composable(Routes.FAVORITES) {
                            FavoritesScreen(
                                favorites = favorites,
                                allRecipes = recipes,
                                languageCode = languageCode,
                                strings = strings,
                                onOpenRecipe = { id ->
                                    viewModel.openRecipeDetails(id)
                                    navController.navigate(Routes.recipeDetail(id))
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onExploreCategories = { navigateToTab(Routes.CATEGORIES) }
                            )
                        }

                        composable(Routes.SHOPPING) {
                            ShoppingListScreen(
                                items = shoppingItems,
                                strings = strings,
                                onAddItem = viewModel::addCustomShoppingItem,
                                onTogglePurchased = viewModel::toggleShoppingPurchased,
                                onRemoveItem = viewModel::removeShoppingItem,
                                onClearList = viewModel::clearShoppingList
                            )
                        }

                        composable(Routes.PROFILE) {
                            ProfileScreen(
                                userProfile = userProfile,
                                isSignedIn = currentUser != null,
                                isAdmin = isAdmin,
                                darkMode = darkMode,
                                languageCode = languageCode,
                                strings = strings,
                                favoritesCount = favorites.size,
                                shoppingCount = shoppingItems.size,
                                recentCount = recentlyViewedIds.size,
                                authLoading = authLoading,
                                onToggleDarkMode = viewModel::setDarkMode,
                                onOpenLanguagePicker = { showLanguageDialog = true },
                                onOpenFavorites = { navigateToTab(Routes.FAVORITES) },
                                onOpenShopping = { navigateToTab(Routes.SHOPPING) },
                                onOpenTimerSheet = { showTimerSheet = true },
                                onOpenAdminDashboard = { navController.navigate(Routes.ADMIN_DASHBOARD) },
                                onGoogleSignIn = onGoogleSignIn,
                                onSignOut = onSignOut
                            )
                        }

                        composable(
                            route = Routes.RECIPE_DETAIL,
                            arguments = listOf(navArgument("recipeId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val recipeId = backStackEntry.arguments?.getString("recipeId").orEmpty()
                            val recipe = recipes.firstOrNull { it.id == recipeId } ?: recipes.firstOrNull()
                            if (recipe == null) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Recipe not found", color = Color.Gray)
                                }
                            } else {
                                RecipeDetailScreen(
                                    recipe = recipe,
                                    languageCode = languageCode,
                                    strings = strings,
                                    isFavorite = favorites.any { it.recipeId == recipe.id },
                                    isSignedIn = currentUser != null,
                                    isTranslating = translatingRecipeId == recipe.id,
                                    reviews = reviews,
                                    voiceState = voiceState,
                                    voiceCoachManager = viewModel.voiceCoachManager,
                                    onBack = { navController.popBackStack() },
                                    onToggleFavorite = { viewModel.toggleFavorite(recipe) },
                                    onTranslateRecipe = { targetLang ->
                                        viewModel.translateOnlineRecipe(recipe.id, targetLang)
                                    },
                                    onAddIngredientsToShopping = { servings ->
                                        val localizedIngredients = recipe.localized(languageCode).ingredients
                                        viewModel.addIngredientsToShoppingList(recipe, localizedIngredients, servings)
                                    },
                                    onStartCookingMode = {
                                        navController.navigate(Routes.cookingMode(recipe.id))
                                    },
                                    onSubmitReview = { rating, comment ->
                                        viewModel.submitReview(recipe.id, rating, comment)
                                    },
                                    onOpenLanguagePicker = { showLanguageDialog = true }
                                )
                            }
                        }

                        composable(
                            route = Routes.COOKING_MODE,
                            arguments = listOf(navArgument("recipeId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val recipeId = backStackEntry.arguments?.getString("recipeId").orEmpty()
                            val recipe = recipes.firstOrNull { it.id == recipeId } ?: recipes.firstOrNull()
                            if (recipe != null) {
                                CookingModeScreen(
                                    recipe = recipe,
                                    languageCode = languageCode,
                                    strings = strings,
                                    voiceState = voiceState,
                                    voiceCoachManager = viewModel.voiceCoachManager,
                                    timers = timerStates,
                                    timerManager = viewModel.timerManager,
                                    onOpenTimerSheet = { showTimerSheet = true },
                                    onBack = { navController.popBackStack() },
                                    isTranslating = translatingRecipeId == recipe.id,
                                    onOpenLanguagePicker = { showLanguageDialog = true },
                                    onTranslateRecipe = { targetLang ->
                                        viewModel.translateOnlineRecipe(recipe.id, targetLang)
                                    }
                                )
                            }
                        }

                        composable(Routes.ADMIN_DASHBOARD) {
                            if (isAdmin) {
                                AdminDashboardScreen(
                                    recipes = recipes,
                                    categories = categories,
                                    users = adminUsers,
                                    strings = strings,
                                    onSaveRecipe = viewModel::saveRecipeAdmin,
                                    onDeleteRecipe = viewModel::deleteRecipeAdmin,
                                    onToggleFlags = viewModel::toggleRecipeFlagAdmin,
                                    onSaveCategory = viewModel::saveCategoryAdmin,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Admin access required.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        LanguageSelectorDialog(
            currentLanguageCode = languageCode,
            strings = strings,
            onApplyLanguage = viewModel::setLanguage,
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showTimerSheet) {
        CookingTimerSheet(
            timers = timerStates,
            timerManager = viewModel.timerManager,
            strings = strings,
            onDismiss = { showTimerSheet = false }
        )
    }
}

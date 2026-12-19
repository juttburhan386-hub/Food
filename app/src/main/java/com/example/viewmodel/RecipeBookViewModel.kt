package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirestoreRepository
import com.example.data.OnlineRecipeService
import com.example.data.OperationType
import com.example.data.PreferencesManager
import com.example.data.RecipeSearchMatcher
import com.example.data.ResolvedSearchQuery
import com.example.data.handleFirestoreError
import com.example.localization.SeedDataLoader
import com.example.model.CategoryItem
import com.example.model.CookingTimerState
import com.example.model.DefaultCategories
import com.example.model.FavoriteEntry
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.RecipeFilterState
import com.example.model.RecipeTranslation
import com.example.model.ReviewItem
import com.example.model.ShoppingItem
import com.example.model.SortOption
import com.example.model.SupportedLanguage
import com.example.model.UserProfile
import com.example.timer.CookingTimerManager
import com.example.tts.VoiceCoachManager
import com.example.tts.VoicePlayerUiState
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class RecipeBookViewModel(
    private val appContext: Context,
    private val user: FirebaseUser?,
    private val repository: FirestoreRepository,
    private val preferencesManager: PreferencesManager,
    private val onlineRecipeService: OnlineRecipeService = OnlineRecipeService()
) : ViewModel() {

    val voiceCoachManager = VoiceCoachManager(appContext)
    val timerManager = CookingTimerManager(appContext, viewModelScope)

    val voiceState: StateFlow<VoicePlayerUiState> = voiceCoachManager.uiState
    val timerStates: StateFlow<List<CookingTimerState>> = timerManager.timers

    private val uid: String? = user?.uid

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _seedRecipes = MutableStateFlow<List<Recipe>>(emptyList())
    private val _onlineRecipes = MutableStateFlow<Map<String, Recipe>>(emptyMap())
    private val _translatedOverrides = MutableStateFlow<Map<String, Map<String, RecipeTranslation>>>(emptyMap())
    private val _hiddenSeedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _catalogLoaded = MutableStateFlow(false)
    val catalogLoaded: StateFlow<Boolean> = _catalogLoaded.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _onlineSearchError = MutableStateFlow<String?>(null)
    val onlineSearchError: StateFlow<String?> = _onlineSearchError.asStateFlow()

    private val _lastOnlineResultCount = MutableStateFlow<Int?>(null)
    val lastOnlineResultCount: StateFlow<Int?> = _lastOnlineResultCount.asStateFlow()

    private val _translatingRecipeId = MutableStateFlow<String?>(null)
    val translatingRecipeId: StateFlow<String?> = _translatingRecipeId.asStateFlow()

    private var onlineSearchJob: Job? = null

    private val _filterState = MutableStateFlow(RecipeFilterState())
    val filterState: StateFlow<RecipeFilterState> = _filterState.asStateFlow()

    val resolvedSearchQuery: StateFlow<ResolvedSearchQuery> = _filterState
        .map { RecipeSearchMatcher.resolveQuery(it.query) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ResolvedSearchQuery("", "", false, emptyList()))

    private val _selectedRecipeIdForReviews = MutableStateFlow<String?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val preferredLanguage: StateFlow<String> = preferencesManager.preferredLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "en")

    val darkMode: StateFlow<Boolean> = preferencesManager.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val userProfile: StateFlow<UserProfile?> = if (uid != null) {
        repository.observeUserProfile(uid)
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, "users/$uid")
                emit(null)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    } else {
        MutableStateFlow<UserProfile?>(null).asStateFlow()
    }

    private val cloudRecipes: StateFlow<List<Recipe>> = if (uid != null) {
        _isAdmin.flatMapLatest { adminFlag ->
            repository.observeRecipes(includeUnpublishedForAdmin = adminFlag)
                .catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "recipes")
                    emit(emptyList())
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        MutableStateFlow<List<Recipe>>(emptyList()).asStateFlow()
    }

    val allRecipes: StateFlow<List<Recipe>> = combine(
        combine(_seedRecipes, cloudRecipes, _onlineRecipes) { s, c, o -> Triple(s, c, o) },
        _translatedOverrides,
        _hiddenSeedIds,
        _isAdmin
    ) { (seeds, cloud, onlineMap), overrides, hiddenIds, admin ->
        val mergedMap = linkedMapOf<String, Recipe>()
        seeds.filterNot { it.id in hiddenIds }.forEach { mergedMap[it.id] = it }
        cloud.forEach { mergedMap[it.id] = it }
        onlineMap.values.forEach { onlineRecipe ->
            if (!mergedMap.containsKey(onlineRecipe.id)) {
                mergedMap[onlineRecipe.id] = onlineRecipe
            }
        }
        val list = mergedMap.values.map { recipe ->
            val extra = overrides[recipe.id]
            if (extra.isNullOrEmpty()) recipe
            else recipe.copy(translations = recipe.translations + extra)
        }
        if (admin) list else list.filter { it.published }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val cloudCategories: StateFlow<List<CategoryItem>> = if (uid != null) {
        _isAdmin.flatMapLatest { adminFlag ->
            repository.observeCategories(includeUnpublishedForAdmin = adminFlag)
                .catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "categories")
                    emit(emptyList())
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        MutableStateFlow<List<CategoryItem>>(emptyList()).asStateFlow()
    }

    val categories: StateFlow<List<CategoryItem>> = cloudCategories.map { cloud ->
        val merged = linkedMapOf<String, CategoryItem>()
        DefaultCategories.all.forEach { merged[it.name.lowercase()] = it }
        cloud.forEach { merged[it.name.lowercase()] = it }
        merged.values.sortedBy { it.sortOrder }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultCategories.all)

    val favorites: StateFlow<List<FavoriteEntry>> = if (uid != null) {
        repository.observeFavorites(uid)
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "users/$uid/favorites")
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        preferencesManager.guestFavorites
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val shoppingItems: StateFlow<List<ShoppingItem>> = if (uid != null) {
        repository.observeShoppingItems(uid)
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "users/$uid/shopping_items")
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        preferencesManager.guestShoppingItems
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val recentlyViewedIds: StateFlow<List<String>> = if (uid != null) {
        repository.observeRecentlyViewed(uid)
            .map { entries -> entries.map { it.recipeId } }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "users/$uid/recently_viewed")
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        preferencesManager.guestRecentlyViewed
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val currentRecipeReviews: StateFlow<List<ReviewItem>> = if (uid != null) {
        _selectedRecipeIdForReviews.flatMapLatest { recipeId ->
            if (recipeId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeReviews(recipeId)
                    .catch { e ->
                        if (e is CancellationException) throw e
                        handleFirestoreError(e, OperationType.LIST, "recipes/$recipeId/reviews")
                        emit(emptyList())
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        MutableStateFlow<List<ReviewItem>>(emptyList()).asStateFlow()
    }

    val adminUsersList: StateFlow<List<UserProfile>> = if (uid != null) {
        _isAdmin.flatMapLatest { adminFlag ->
            if (adminFlag) {
                repository.observeUsersForAdmin()
                    .catch { e ->
                        if (e is CancellationException) throw e
                        handleFirestoreError(e, OperationType.LIST, "users")
                        emit(emptyList())
                    }
            } else {
                flowOf(emptyList())
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        MutableStateFlow<List<UserProfile>>(emptyList()).asStateFlow()
    }

    val filteredRecipes: StateFlow<List<Recipe>> = combine(
        allRecipes,
        _filterState,
        preferredLanguage
    ) { recipes, filter, lang ->
        applyFiltersAndSort(recipes, filter, lang)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            _seedRecipes.value = SeedDataLoader.loadSeedRecipes(appContext)
            _catalogLoaded.value = true
        }
        viewModelScope.launch {
            preferredLanguage.collect { code ->
                voiceCoachManager.setLanguage(SupportedLanguage.fromCode(code))
            }
        }
        // Automatically query worldwide recipe APIs as user types (debounced)
        viewModelScope.launch {
            _filterState
                .map { it.query.trim() }
                .distinctUntilChanged()
                .debounce(320L)
                .collectLatest { query ->
                    if (query.length >= 2) {
                        searchWorldRecipesInternal(query)
                    } else {
                        _onlineSearchError.value = null
                        _lastOnlineResultCount.value = null
                        _isSearchingOnline.value = false
                    }
                }
        }
        // Hydrate any saved online recipe favorites/recent items when session loads
        viewModelScope.launch {
            combine(favorites, recentlyViewedIds) { favs, recents ->
                (favs.map { it.recipeId } + recents).distinct().filter { OnlineRecipeService.isOnlineRecipe(it) }
            }.distinctUntilChanged().collect { ids ->
                ids.filterNot { _onlineRecipes.value.containsKey(it) }.take(12).forEach { id ->
                    val fetched = onlineRecipeService.getMealById(id).getOrNull()
                    if (fetched != null) {
                        _onlineRecipes.update { it + (fetched.id to fetched) }
                    }
                }
            }
        }
        if (user != null) {
            viewModelScope.launch {
                val admin = repository.checkIsAdmin(user)
                _isAdmin.value = admin
                repository.ensureUserProfile(
                    user = user,
                    preferredLanguage = preferredLanguage.value,
                    darkMode = darkMode.value
                )
            }
            viewModelScope.launch {
                userProfile.collect { profile ->
                    if (profile != null) {
                        if (profile.preferredLanguage.isNotBlank() && profile.preferredLanguage != preferredLanguage.value) {
                            preferencesManager.setPreferredLanguage(profile.preferredLanguage)
                        }
                        if (profile.darkMode != darkMode.value) {
                            preferencesManager.setDarkMode(profile.darkMode)
                        }
                    }
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setLanguage(langCode: String) {
        viewModelScope.launch {
            preferencesManager.setPreferredLanguage(langCode)
            voiceCoachManager.setLanguage(SupportedLanguage.fromCode(langCode))
            if (uid != null) {
                repository.updateUserPreferences(uid, preferredLanguage = langCode)
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setDarkMode(enabled)
            if (uid != null) {
                repository.updateUserPreferences(uid, darkMode = enabled)
            }
        }
    }

    fun updateFilter(transform: (RecipeFilterState) -> RecipeFilterState) {
        _filterState.update(transform)
    }

    fun resetFilters() {
        _filterState.value = RecipeFilterState()
    }

    fun selectCategoryForBrowse(categoryName: String?) {
        _filterState.update { it.copy(selectedCategory = categoryName) }
        if (!categoryName.isNullOrBlank()) {
            loadWorldCategory(categoryName)
        }
    }

    fun searchWorldRecipes(query: String = _filterState.value.query) {
        val clean = query.trim()
        if (clean.length < 2) return
        onlineSearchJob?.cancel()
        onlineSearchJob = viewModelScope.launch {
            searchWorldRecipesInternal(clean)
        }
    }

    private suspend fun searchWorldRecipesInternal(query: String) {
        _isSearchingOnline.value = true
        _onlineSearchError.value = null
        onlineRecipeService.searchMealsByFirstLetterOrDiscovery(query)
            .onSuccess { results ->
                if (results.isNotEmpty()) {
                    _onlineRecipes.update { current ->
                        val next = current.toMutableMap()
                        results.forEach { recipe ->
                            val existing = next[recipe.id]
                            next[recipe.id] = if (existing != null && existing.translations.isNotEmpty()) {
                                recipe.copy(translations = existing.translations)
                            } else {
                                recipe
                            }
                        }
                        next
                    }
                }
                _lastOnlineResultCount.value = results.size
            }
            .onFailure { err ->
                _onlineSearchError.value = "Could not reach worldwide recipe database. Showing saved recipes."
                _lastOnlineResultCount.value = null
            }
        _isSearchingOnline.value = false
    }

    fun loadWorldCategory(categoryName: String) {
        viewModelScope.launch {
            _isSearchingOnline.value = true
            onlineRecipeService.fetchCategoryMeals(categoryName)
                .onSuccess { results ->
                    if (results.isNotEmpty()) {
                        _onlineRecipes.update { current ->
                            val next = current.toMutableMap()
                            results.forEach { recipe ->
                                val existing = next[recipe.id]
                                next[recipe.id] = if (existing != null && existing.translations.isNotEmpty()) {
                                    recipe.copy(translations = existing.translations)
                                } else {
                                    recipe
                                }
                            }
                            next
                        }
                    }
                }
            _isSearchingOnline.value = false
        }
    }

    fun translateOnlineRecipe(recipeId: String, targetLangCode: String) {
        if (targetLangCode == "en") return
        val target = allRecipes.value.firstOrNull { it.id == recipeId }
            ?: _onlineRecipes.value[recipeId]
            ?: return
        if (target.translations.containsKey(targetLangCode)) return
        if (_translatingRecipeId.value == recipeId) return

        viewModelScope.launch {
            _translatingRecipeId.value = recipeId
            onlineRecipeService.translateRecipe(target, targetLangCode)
                .onSuccess { translation ->
                    _translatedOverrides.update { current ->
                        val existing = current[recipeId].orEmpty()
                        current + (recipeId to (existing + (targetLangCode to translation)))
                    }
                    if (_onlineRecipes.value.containsKey(recipeId)) {
                        _onlineRecipes.update { current ->
                            val base = current[recipeId] ?: target
                            current + (recipeId to base.copy(translations = base.translations + (targetLangCode to translation)))
                        }
                    }
                }
                .onFailure {
                    _statusMessage.value = "Translation service is currently unavailable. Showing English."
                }
            _translatingRecipeId.value = null
        }
    }

    fun openRecipeDetails(recipeId: String) {
        _selectedRecipeIdForReviews.value = recipeId
        val existingOnline = _onlineRecipes.value[recipeId]
        if (OnlineRecipeService.isOnlineRecipe(recipeId) &&
            (existingOnline == null || existingOnline.ingredients.isEmpty())
        ) {
            viewModelScope.launch {
                onlineRecipeService.getMealById(recipeId).getOrNull()?.let { fetched ->
                    _onlineRecipes.update { it + (fetched.id to fetched) }
                }
            }
        }
        viewModelScope.launch {
            if (uid != null) {
                repository.recordRecentlyViewed(uid, recipeId)
            } else {
                preferencesManager.recordGuestRecentlyViewed(recipeId)
            }
        }
    }

    fun toggleFavorite(recipe: Recipe) {
        val localizedTitle = recipe.localized(preferredLanguage.value).title
        val currentlyFav = favorites.value.any { it.recipeId == recipe.id }
        val entry = FavoriteEntry(
            id = recipe.id,
            recipeId = recipe.id,
            title = localizedTitle,
            category = recipe.category,
            imageKey = recipe.imageKey
        )
        viewModelScope.launch {
            if (uid != null) {
                repository.toggleFavorite(uid, entry, currentlyFav).onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Failed to update favorite."
                }
            } else {
                preferencesManager.toggleGuestFavorite(entry)
            }
        }
    }

    fun addIngredientsToShoppingList(
        recipe: Recipe,
        ingredients: List<Ingredient>,
        targetServings: Int
    ) {
        val baseServings = recipe.servings.toInt().coerceAtLeast(1)
        val recipeTitle = recipe.localized(preferredLanguage.value).title
        viewModelScope.launch {
            if (uid != null) {
                val existing = shoppingItems.value
                for (ing in ingredients) {
                    val scaledAmt = ing.scaledAmount(baseServings, targetServings)
                    val match = existing.firstOrNull {
                        it.name.equals(ing.name, ignoreCase = true) &&
                            it.unit.equals(ing.unit, ignoreCase = true) &&
                            !it.purchased
                    }
                    if (match != null) {
                        val combinedAmt = combineAmounts(match.amount, scaledAmt)
                        repository.addOrUpdateShoppingItem(
                            uid,
                            match.copy(
                                amount = combinedAmt,
                                recipeTitle = if (match.recipeTitle.contains(recipeTitle)) match.recipeTitle
                                else listOf(match.recipeTitle, recipeTitle).filter { it.isNotBlank() }.joinToString(", ").take(160)
                            ),
                            isUpdate = true
                        )
                    } else {
                        repository.addOrUpdateShoppingItem(
                            uid,
                            ShoppingItem(
                                name = ing.name,
                                amount = scaledAmt,
                                unit = ing.unit,
                                recipeTitle = recipeTitle,
                                purchased = false
                            ),
                            isUpdate = false
                        )
                    }
                }
                _statusMessage.value = "Ingredients added to Shopping List"
            } else {
                val updated = shoppingItems.value.toMutableList()
                for (ing in ingredients) {
                    val scaledAmt = ing.scaledAmount(baseServings, targetServings)
                    val idx = updated.indexOfFirst {
                        it.name.equals(ing.name, ignoreCase = true) &&
                            it.unit.equals(ing.unit, ignoreCase = true) &&
                            !it.purchased
                    }
                    if (idx >= 0) {
                        val old = updated[idx]
                        updated[idx] = old.copy(amount = combineAmounts(old.amount, scaledAmt))
                    } else {
                        updated.add(
                            0,
                            ShoppingItem(
                                id = "guest_${System.currentTimeMillis()}_${(100..999).random()}",
                                name = ing.name,
                                amount = scaledAmt,
                                unit = ing.unit,
                                recipeTitle = recipeTitle,
                                purchased = false
                            )
                        )
                    }
                }
                preferencesManager.saveGuestShoppingItems(updated)
                _statusMessage.value = "Ingredients added to Shopping List"
            }
        }
    }

    fun addCustomShoppingItem(name: String, amount: String, unit: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            if (uid != null) {
                repository.addOrUpdateShoppingItem(
                    uid,
                    ShoppingItem(
                        name = name.trim(),
                        amount = amount.trim(),
                        unit = unit.trim(),
                        recipeTitle = "Custom",
                        purchased = false
                    ),
                    isUpdate = false
                )
            } else {
                val current = shoppingItems.value.toMutableList()
                current.add(
                    0,
                    ShoppingItem(
                        id = "guest_${System.currentTimeMillis()}_${(100..999).random()}",
                        name = name.trim(),
                        amount = amount.trim(),
                        unit = unit.trim(),
                        recipeTitle = "Custom",
                        purchased = false
                    )
                )
                preferencesManager.saveGuestShoppingItems(current)
            }
        }
    }

    fun toggleShoppingPurchased(item: ShoppingItem) {
        viewModelScope.launch {
            if (uid != null) {
                repository.addOrUpdateShoppingItem(
                    uid,
                    item.copy(purchased = !item.purchased),
                    isUpdate = true
                )
            } else {
                val updated = shoppingItems.value.map {
                    if (it.id == item.id) it.copy(purchased = !it.purchased) else it
                }
                preferencesManager.saveGuestShoppingItems(updated)
            }
        }
    }

    fun removeShoppingItem(item: ShoppingItem) {
        viewModelScope.launch {
            if (uid != null) {
                repository.deleteShoppingItem(uid, item.id)
            } else {
                preferencesManager.saveGuestShoppingItems(shoppingItems.value.filterNot { it.id == item.id })
            }
        }
    }

    fun clearShoppingList() {
        viewModelScope.launch {
            if (uid != null) {
                repository.clearShoppingList(uid, shoppingItems.value.map { it.id })
            } else {
                preferencesManager.saveGuestShoppingItems(emptyList())
            }
        }
    }

    fun submitReview(recipeId: String, rating: Int, comment: String) {
        if (user == null) {
            _statusMessage.value = "Sign in with Google to leave a review."
            return
        }
        val existingMine = currentRecipeReviews.value.any { it.userId == user.uid }
        val author = userProfile.value?.displayName?.ifBlank { null }
            ?: user.displayName?.ifBlank { null }
            ?: user.email?.substringBefore("@")
            ?: "Home Chef"

        viewModelScope.launch {
            repository.submitReview(
                recipeId = recipeId,
                uid = user.uid,
                authorName = author,
                rating = rating,
                comment = comment,
                existingCreatedAtPresent = existingMine
            ).onSuccess {
                _statusMessage.value = "Review saved!"
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Unable to save review."
            }
        }
    }

    fun saveRecipeAdmin(recipe: Recipe, isUpdate: Boolean, onDone: (Boolean) -> Unit = {}) {
        val actorUid = uid ?: return onDone(false)
        viewModelScope.launch {
            repository.saveRecipe(recipe, actorUid, isUpdate)
                .onSuccess {
                    _statusMessage.value = if (isUpdate) "Recipe updated!" else "Recipe published!"
                    onDone(true)
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Failed to save recipe."
                    onDone(false)
                }
        }
    }

    fun deleteRecipeAdmin(recipeId: String) {
        if (uid == null) return
        viewModelScope.launch {
            repository.deleteRecipe(recipeId)
                .onSuccess {
                    _hiddenSeedIds.update { it + recipeId }
                    _statusMessage.value = "Recipe deleted."
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Failed to delete recipe."
                }
        }
    }

    fun toggleRecipeFlagAdmin(recipe: Recipe, featured: Boolean? = null, popular: Boolean? = null, dailySpecial: Boolean? = null) {
        val updated = recipe.copy(
            featured = featured ?: recipe.featured,
            popular = popular ?: recipe.popular,
            dailySpecial = dailySpecial ?: recipe.dailySpecial
        )
        saveRecipeAdmin(updated, isUpdate = true)
    }

    fun saveCategoryAdmin(name: String, iconKey: String, onDone: (Boolean) -> Unit = {}) {
        if (uid == null) return onDone(false)
        val nextSort = (categories.value.maxOfOrNull { it.sortOrder } ?: 18L) + 1L
        val category = CategoryItem(
            name = name.trim(),
            iconKey = iconKey,
            sortOrder = nextSort,
            published = true
        )
        viewModelScope.launch {
            repository.saveCategory(category, isUpdate = false)
                .onSuccess {
                    _statusMessage.value = "Category added!"
                    onDone(true)
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Failed to add category."
                    onDone(false)
                }
        }
    }

    private fun applyFiltersAndSort(
        recipes: List<Recipe>,
        filter: RecipeFilterState,
        langCode: String
    ): List<Recipe> {
        val resolved = RecipeSearchMatcher.resolveQuery(filter.query)
        val hasQuery = resolved.effective.isNotEmpty()

        val scored = recipes.mapNotNull { recipe ->
            val localized = recipe.localized(langCode)
            val matchesCategory = filter.selectedCategory == null ||
                recipe.category.equals(filter.selectedCategory, ignoreCase = true)
            val matchesDifficulty = filter.difficulty == null ||
                recipe.difficulty.equals(filter.difficulty, ignoreCase = true)
            val matchesTime = filter.maxMinutes == null || recipe.totalMinutes <= filter.maxMinutes
            val matchesVeg = filter.vegetarianFilter == null || recipe.vegetarian == filter.vegetarianFilter

            if (!matchesCategory || !matchesDifficulty || !matchesTime || !matchesVeg) {
                return@mapNotNull null
            }

            val score = if (hasQuery) {
                RecipeSearchMatcher.scoreRecipe(recipe, localized, resolved)
            } else {
                1
            }
            if (score <= 0) null else recipe to score
        }

        if (hasQuery) {
            return scored.sortedWith(
                compareByDescending<Pair<Recipe, Int>> { it.second }
                    .thenByDescending { it.first.popular }
                    .thenByDescending { it.first.baseRating }
            ).map { it.first }
        }

        val filtered = scored.map { it.first }
        return when (filter.sortOption) {
            SortOption.POPULAR -> filtered.sortedWith(
                compareByDescending<Recipe> { it.popular }.thenByDescending { it.baseRating }
            )
            SortOption.HIGHEST_RATED -> filtered.sortedByDescending { it.baseRating }
            SortOption.NEWEST -> filtered.sortedByDescending { it.createdAt?.seconds ?: 0L }
            SortOption.QUICKEST -> filtered.sortedBy { it.totalMinutes }
        }
    }

    private fun combineAmounts(existingAmt: String, addedAmt: String): String {
        val a = existingAmt.trim().toDoubleOrNull()
        val b = addedAmt.trim().toDoubleOrNull()
        if (a != null && b != null) {
            val sum = ((a + b) * 10.0).roundToInt() / 10.0
            return if (abs(sum - sum.toInt()) < 0.01) sum.toInt().toString() else sum.toString()
        }
        return if (existingAmt.isBlank()) addedAmt else "$existingAmt + $addedAmt".take(40)
    }

    override fun onCleared() {
        voiceCoachManager.release()
        timerManager.stopAll()
        super.onCleared()
    }
}

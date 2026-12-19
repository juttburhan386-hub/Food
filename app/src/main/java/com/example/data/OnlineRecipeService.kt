package com.example.data

import android.text.Html
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.RecipeTranslation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class OnlineRecipeService {

    private val mealCache = ConcurrentHashMap<String, Recipe>()
    private val translationCache = ConcurrentHashMap<String, String>()

    /**
     * Queries 3 free public non-AI recipe APIs in parallel (TheMealDB, DummyJSON Recipes,
     * and Forkify v2) using typo-corrected & expanded search terms, then deduplicates results.
     */
    suspend fun searchMeals(query: String): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        val resolved = RecipeSearchMatcher.resolveQuery(query)
        val primaryTerm = resolved.effective.trim()
        if (primaryTerm.length < 2) return@withContext Result.success(emptyList())

        try {
            val allResults = linkedMapOf<String, Recipe>()
            val seenTitles = mutableSetOf<String>()
            var anySuccess = false
            var lastError: Throwable? = null

            val termsToSearch = resolved.searchTerms.take(2)
            coroutineScope {
                val mealDbJobs = termsToSearch.map { term ->
                    async { searchTheMealDb(term) }
                }
                val dummyJobs = termsToSearch.map { term ->
                    async { searchDummyJson(term) }
                }
                val forkifyJob = async { searchForkify(primaryTerm) }

                (mealDbJobs + dummyJobs + listOf(forkifyJob)).forEach { job ->
                    job.await()
                        .onSuccess { list ->
                            anySuccess = true
                            list.forEach { recipe ->
                                val titleKey = normalizeTitle(recipe.title)
                                if (titleKey.isNotBlank() && seenTitles.add(titleKey)) {
                                    allResults[recipe.id] = recipe
                                    mealCache[recipe.id] = recipe
                                }
                            }
                        }
                        .onFailure { err ->
                            if (err is CancellationException) throw err
                            lastError = err
                        }
                }
            }

            if (allResults.isEmpty() && !anySuccess && lastError != null) {
                Result.failure(lastError!!)
            } else {
                Result.success(allResults.values.toList())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchMealsByFirstLetterOrDiscovery(query: String): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        val resolved = RecipeSearchMatcher.resolveQuery(query)
        val clean = resolved.effective.trim()
        val combined = searchMeals(clean)
        val list = combined.getOrDefault(emptyList())
        if (list.isNotEmpty() || combined.isFailure) return@withContext combined

        // Fallback: try ingredient filter on TheMealDB if name searches returned empty
        try {
            val encoded = URLEncoder.encode(clean.replace(" ", "_"), "UTF-8")
            val body = httpGet("https://www.themealdb.com/api/json/v1/1/filter.php?i=$encoded")
            val mealsArray = JSONObject(body).optJSONArray("meals")
                ?: return@withContext Result.success(emptyList())
            val ids = (0 until minOf(mealsArray.length(), 10)).mapNotNull { idx ->
                mealsArray.optJSONObject(idx)?.optString("idMeal")?.takeIf { it.isNotBlank() }
            }
            val fullRecipes = coroutineScope {
                ids.map { id -> async { getMealByNumericId(id).getOrNull() } }.mapNotNull { it.await() }
            }
            Result.success(fullRecipes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun searchTheMealDb(term: String): Result<List<Recipe>> {
        if (term.length < 2) return Result.success(emptyList())
        return try {
            val encoded = URLEncoder.encode(term, "UTF-8")
            val body = httpGet("https://www.themealdb.com/api/json/v1/1/search.php?s=$encoded")
            val mealsArray = JSONObject(body).optJSONArray("meals")
                ?: return Result.success(emptyList())
            val recipes = parseMealsArray(mealsArray)
            Result.success(recipes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun searchDummyJson(term: String): Result<List<Recipe>> {
        if (term.length < 2) return Result.success(emptyList())
        return try {
            val encoded = URLEncoder.encode(term, "UTF-8")
            val body = httpGet("https://dummyjson.com/recipes/search?q=$encoded&limit=25")
            val recipesArray = JSONObject(body).optJSONArray("recipes")
                ?: return Result.success(emptyList())
            val list = mutableListOf<Recipe>()
            for (i in 0 until recipesArray.length()) {
                val obj = recipesArray.optJSONObject(i) ?: continue
                parseDummyJsonRecipe(obj)?.let { list.add(it) }
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun searchForkify(term: String): Result<List<Recipe>> {
        if (term.length < 3) return Result.success(emptyList())
        return try {
            val encoded = URLEncoder.encode(term, "UTF-8")
            val body = httpGet("https://forkify-api.jonas.io/api/v2/recipes?search=$encoded")
            val recipesArray = JSONObject(body).optJSONObject("data")?.optJSONArray("recipes")
                ?: return Result.success(emptyList())
            val limit = minOf(recipesArray.length(), 14)
            val list = mutableListOf<Recipe>()
            for (i in 0 until limit) {
                val obj = recipesArray.optJSONObject(i) ?: continue
                parseForkifySummary(obj, term)?.let { list.add(it) }
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchCategoryMeals(categoryName: String): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        val mapped = mapCategoryToMealDb(categoryName)
        if (mapped == null) {
            return@withContext searchMeals(categoryName.replace(" Food", "").trim())
        }
        try {
            val encoded = URLEncoder.encode(mapped, "UTF-8")
            val body = httpGet("https://www.themealdb.com/api/json/v1/1/filter.php?c=$encoded")
            val mealsArray = JSONObject(body).optJSONArray("meals")
                ?: return@withContext Result.success(emptyList())
            val ids = (0 until minOf(mealsArray.length(), 10)).mapNotNull { idx ->
                mealsArray.optJSONObject(idx)?.optString("idMeal")?.takeIf { it.isNotBlank() }
            }
            val recipes = coroutineScope {
                ids.map { id ->
                    async { mealCache["$MEALDB_PREFIX$id"] ?: getMealByNumericId(id).getOrNull() }
                }.mapNotNull { it.await() }
            }
            Result.success(recipes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMealById(recipeId: String): Result<Recipe?> {
        if (!isOnlineRecipe(recipeId)) return Result.success(null)
        val cached = mealCache[recipeId]
        if (cached != null && !recipeId.startsWith(FORKIFY_PREFIX)) {
            return Result.success(cached)
        }
        return when {
            recipeId.startsWith(MEALDB_PREFIX) -> getMealByNumericId(recipeId.removePrefix(MEALDB_PREFIX))
            recipeId.startsWith(DUMMY_PREFIX) -> getDummyJsonById(recipeId.removePrefix(DUMMY_PREFIX))
            recipeId.startsWith(FORKIFY_PREFIX) -> {
                if (cached != null && cached.ingredients.isNotEmpty()) {
                    Result.success(cached)
                } else {
                    getForkifyById(recipeId.removePrefix(FORKIFY_PREFIX), cached)
                }
            }
            else -> Result.success(null)
        }
    }

    private suspend fun getMealByNumericId(numericId: String): Result<Recipe?> = withContext(Dispatchers.IO) {
        if (numericId.isBlank() || !numericId.all { it.isDigit() }) return@withContext Result.success(null)
        try {
            val body = httpGet("https://www.themealdb.com/api/json/v1/1/lookup.php?i=$numericId")
            val mealsArray = JSONObject(body).optJSONArray("meals")
                ?: return@withContext Result.success(null)
            if (mealsArray.length() == 0) return@withContext Result.success(null)
            val recipe = parseMealObject(mealsArray.getJSONObject(0))
            if (recipe != null) mealCache[recipe.id] = recipe
            Result.success(recipe)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getDummyJsonById(numericId: String): Result<Recipe?> = withContext(Dispatchers.IO) {
        if (numericId.isBlank() || !numericId.all { it.isDigit() }) return@withContext Result.success(null)
        try {
            val body = httpGet("https://dummyjson.com/recipes/$numericId")
            val recipe = parseDummyJsonRecipe(JSONObject(body))
            if (recipe != null) mealCache[recipe.id] = recipe
            Result.success(recipe)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getForkifyById(forkifyId: String, fallback: Recipe?): Result<Recipe?> = withContext(Dispatchers.IO) {
        if (forkifyId.isBlank()) return@withContext Result.success(fallback)
        try {
            val encoded = URLEncoder.encode(forkifyId, "UTF-8")
            val body = httpGet("https://forkify-api.jonas.io/api/v2/recipes/$encoded")
            val obj = JSONObject(body).optJSONObject("data")?.optJSONObject("recipe")
                ?: return@withContext Result.success(fallback)

            val title = decodeHtml(obj.optString("title").trim()).ifBlank { fallback?.title.orEmpty() }
            val publisher = decodeHtml(obj.optString("publisher").trim()).ifBlank { "World Kitchen" }
            val imageUrl = RecipePhotoResolver.normalizeImageUrl(
                obj.optString("image_url").trim().ifBlank { fallback?.imageUrl.orEmpty() }
            )
            val cookingMinutes = obj.optLong("cooking_time", fallback?.cookMinutes ?: 30L).coerceIn(10L, 180L)
            val servings = obj.optLong("servings", fallback?.servings ?: 4L).coerceIn(1L, 16L)
            val ingredientsArray = obj.optJSONArray("ingredients") ?: JSONArray()

            val ingredients = mutableListOf<Ingredient>()
            for (i in 0 until ingredientsArray.length()) {
                val ingObj = ingredientsArray.optJSONObject(i) ?: continue
                val desc = ingObj.optString("description").trim()
                if (desc.isBlank()) continue
                val qty = if (ingObj.isNull("quantity")) "" else {
                    val v = ingObj.optDouble("quantity", 0.0)
                    if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
                }
                val unit = ingObj.optString("unit").trim()
                ingredients.add(Ingredient(name = desc, amount = qty, unit = unit))
            }

            val topIngPreview = ingredients.take(5).joinToString(", ") { it.name }
            val steps = if (ingredients.isNotEmpty()) {
                listOf(
                    "Gather and measure all ingredients for $title: $topIngPreview${if (ingredients.size > 5) ", and more." else "."}",
                    "Prep and chop fresh ingredients, preheating your pan or oven as needed.",
                    "Cook and combine ingredients following traditional $title preparation over medium heat.",
                    "Simmer or bake for approximately $cookingMinutes minutes until golden, tender, and aromatic.",
                    "Taste, adjust seasoning to preference, and serve warm ($servings servings)."
                )
            } else {
                fallback?.steps ?: listOf("Prepare ingredients and cook $title until tender and flavorful.")
            }

            val updated = (fallback ?: parseForkifySummary(obj, title))?.copy(
                title = title,
                description = "Popular recipe by $publisher with ${ingredients.size} ingredients.",
                imageUrl = imageUrl,
                prepMinutes = 15L,
                cookMinutes = cookingMinutes,
                servings = servings,
                ingredients = ingredients,
                steps = steps
            )
            if (updated != null) mealCache[updated.id] = updated
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.success(fallback)
        }
    }

    /**
     * Translates an online recipe using the public non-AI MyMemory translation API.
     */
    suspend fun translateRecipe(recipe: Recipe, targetLangCode: String): Result<RecipeTranslation> =
        withContext(Dispatchers.IO) {
            if (targetLangCode == "en") {
                return@withContext Result.success(
                    RecipeTranslation(recipe.title, recipe.description, recipe.ingredients, recipe.steps)
                )
            }
            try {
                val translatedTitle = translateText(recipe.title, targetLangCode)
                val translatedDesc = translateText(recipe.description, targetLangCode)

                val ingNames = recipe.ingredients.map { it.name }
                val translatedIngNames = translateLinesBatched(ingNames, targetLangCode)
                val translatedIngredients = recipe.ingredients.mapIndexed { idx, ing ->
                    ing.copy(name = translatedIngNames.getOrElse(idx) { ing.name }.ifBlank { ing.name })
                }

                val translatedSteps = recipe.steps.take(20).map { step ->
                    translateText(step, targetLangCode)
                }

                val translation = RecipeTranslation(
                    title = translatedTitle.ifBlank { recipe.title },
                    description = translatedDesc.ifBlank { recipe.description },
                    ingredients = translatedIngredients,
                    steps = translatedSteps.ifEmpty { recipe.steps }
                )
                Result.success(translation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun translateLinesBatched(lines: List<String>, targetLang: String): List<String> {
        if (lines.isEmpty()) return emptyList()
        val results = mutableListOf<String>()
        var batch = mutableListOf<String>()
        var batchLen = 0

        fun flush() {
            if (batch.isEmpty()) return
            val joined = batch.joinToString("\n")
            val translated = translateText(joined, targetLang)
            val split = translated.lines()
            if (split.size == batch.size) {
                results.addAll(split.map { it.trim() })
            } else {
                batch.forEach { item -> results.add(translateText(item, targetLang)) }
            }
            batch = mutableListOf()
            batchLen = 0
        }

        for (line in lines) {
            if (batchLen + line.length + 1 > 380 && batch.isNotEmpty()) {
                flush()
            }
            batch.add(line)
            batchLen += line.length + 1
        }
        flush()
        return results
    }

    private fun translateText(raw: String, targetLang: String): String {
        val text = raw.trim()
        if (text.isEmpty() || text.length > 480) return text
        val cacheKey = "$targetLang|$text"
        translationCache[cacheKey]?.let { return it }

        return runCatching {
            val encodedText = URLEncoder.encode(text, "UTF-8")
            val encodedPair = URLEncoder.encode("en|$targetLang", "UTF-8")
            val body = httpGet("https://api.mymemory.translated.net/get?q=$encodedText&langpair=$encodedPair")
            val json = JSONObject(body)
            val responseStatus = json.optInt("responseStatus", 200)
            if (responseStatus != 200) return text
            val translated = json.optJSONObject("responseData")?.optString("translatedText").orEmpty().trim()
            if (translated.isNotBlank() && !translated.contains("MYMEMORY WARNING", ignoreCase = true)) {
                translationCache[cacheKey] = translated
                translated
            } else {
                text
            }
        }.getOrDefault(text)
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9000
            readTimeout = 9000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "RecipeBookAndroidApp/1.0")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Network error (HTTP $code)")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun parseMealsArray(array: JSONArray): List<Recipe> {
        val list = mutableListOf<Recipe>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseMealObject(obj)?.let { list.add(it) }
        }
        return list
    }

    private fun parseDummyJsonRecipe(obj: JSONObject): Recipe? {
        val id = obj.optInt("id", -1)
        val title = obj.optString("name").trim()
        if (id <= 0 || title.isBlank()) return null

        val cuisine = obj.optString("cuisine").trim().ifBlank { "International" }
        val difficultyRaw = obj.optString("difficulty", "Medium")
        val difficulty = when {
            difficultyRaw.equals("Easy", ignoreCase = true) -> "Easy"
            difficultyRaw.equals("Hard", ignoreCase = true) -> "Hard"
            else -> "Medium"
        }
        val prepMin = obj.optLong("prepTimeMinutes", 15L).coerceIn(5L, 180L)
        val cookMin = obj.optLong("cookTimeMinutes", 25L).coerceIn(5L, 240L)
        val servings = obj.optLong("servings", 4L).coerceIn(1L, 16L)
        val calories = obj.optLong("caloriesPerServing", 0L).coerceAtLeast(0L)
        val rating = obj.optDouble("rating", 4.6).coerceIn(3.5, 5.0)
        val imageUrl = RecipePhotoResolver.normalizeImageUrl(obj.optString("image").trim())

        val tagsArr = obj.optJSONArray("tags") ?: JSONArray()
        val tags = (0 until tagsArr.length()).map { tagsArr.optString(it) }
        val mealTypeArr = obj.optJSONArray("mealType") ?: JSONArray()
        val mealTypes = (0 until mealTypeArr.length()).map { mealTypeArr.optString(it) }

        val ingredientsArr = obj.optJSONArray("ingredients") ?: JSONArray()
        val ingredients = (0 until ingredientsArr.length()).mapNotNull { idx ->
            val raw = ingredientsArr.optString(idx).trim()
            if (raw.isBlank()) null else Ingredient(name = raw, amount = "", unit = "")
        }

        val instructionsArr = obj.optJSONArray("instructions") ?: JSONArray()
        val steps = (0 until instructionsArr.length()).mapNotNull { idx ->
            instructionsArr.optString(idx).trim().takeIf { it.isNotBlank() }
        }

        val isVeg = tags.any { it.contains("Vegetarian", true) || it.contains("Vegan", true) } ||
            title.contains("Vegetarian", true) || title.contains("Margherita", true)

        val category = inferCategory(title, cuisine, mealTypes + tags)

        return Recipe(
            id = "$DUMMY_PREFIX$id",
            title = title,
            description = "$cuisine recipe • ${ingredients.size} ingredients${if (calories > 0) " • $calories cal/serving" else ""}.",
            category = category,
            cuisine = cuisine,
            difficulty = difficulty,
            prepMinutes = prepMin,
            cookMinutes = cookMin,
            servings = servings,
            vegetarian = isVeg,
            featured = false,
            popular = true,
            dailySpecial = false,
            imageKey = fallbackImageKeyFor(title, category, cuisine),
            imageUrl = imageUrl,
            calories = calories,
            proteinGrams = 0L,
            carbsGrams = 0L,
            fatGrams = 0L,
            ingredients = ingredients,
            steps = steps.ifEmpty { listOf("Follow the ingredients and prepare $title.") },
            translations = emptyMap(),
            baseRating = rating,
            published = true,
            authorId = "dummyjson"
        )
    }

    private fun parseForkifySummary(obj: JSONObject, searchTerm: String): Recipe? {
        val id = obj.optString("id").trim()
        val title = decodeHtml(obj.optString("title").trim())
        if (id.isBlank() || title.isBlank()) return null

        val publisher = decodeHtml(obj.optString("publisher").trim()).ifBlank { "World Kitchen" }
        val imageUrl = RecipePhotoResolver.normalizeImageUrl(obj.optString("image_url").trim())
        val category = inferCategory(title, searchTerm, listOf(searchTerm))

        return Recipe(
            id = "$FORKIFY_PREFIX$id",
            title = title,
            description = "Curated recipe by $publisher — tap to load full ingredients & steps.",
            category = category,
            cuisine = "International",
            difficulty = "Medium",
            prepMinutes = 15L,
            cookMinutes = 25L,
            servings = 4L,
            vegetarian = title.contains("veg", true) || title.contains("margherita", true) || title.contains("salad", true),
            featured = false,
            popular = true,
            dailySpecial = false,
            imageKey = fallbackImageKeyFor(title, category, searchTerm),
            imageUrl = imageUrl,
            calories = 0L,
            proteinGrams = 0L,
            carbsGrams = 0L,
            fatGrams = 0L,
            ingredients = emptyList(),
            steps = listOf("Tap to load the full ingredient list for $title."),
            translations = emptyMap(),
            baseRating = 4.6,
            published = true,
            authorId = "forkify"
        )
    }

    private fun parseMealObject(obj: JSONObject): Recipe? {
        val idMeal = obj.optString("idMeal").trim()
        val title = decodeHtml(obj.optString("strMeal").trim())
        if (idMeal.isBlank() || title.isBlank()) return null

        val rawCategory = obj.optString("strCategory").trim().ifBlank { "World Cuisine" }
        val area = obj.optString("strArea").trim().ifBlank { "International" }
        val thumbUrl = RecipePhotoResolver.normalizeImageUrl(obj.optString("strMealThumb").trim())
        val rawInstructions = obj.optString("strInstructions").trim()
        val tags = obj.optString("strTags").trim()

        val ingredients = mutableListOf<Ingredient>()
        for (idx in 1..20) {
            val name = obj.optString("strIngredient$idx").trim()
            if (name.isBlank() || name.equals("null", ignoreCase = true)) continue
            val measure = obj.optString("strMeasure$idx").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                .orEmpty()
            val (amt, unit) = splitMeasure(measure)
            ingredients.add(Ingredient(name = name, amount = amt, unit = unit))
        }

        val steps = parseInstructionSteps(rawInstructions)
        val estimatedMinutes = (steps.size * 5 + 10).coerceIn(15, 75)
        val difficulty = when {
            steps.size <= 5 && ingredients.size <= 8 -> "Easy"
            steps.size <= 9 -> "Medium"
            else -> "Hard"
        }
        val isVeg = rawCategory.equals("Vegetarian", ignoreCase = true) ||
            rawCategory.equals("Vegan", ignoreCase = true) ||
            rawCategory.equals("Dessert", ignoreCase = true) ||
            tags.contains("Vegetarian", ignoreCase = true)

        val description = buildString {
            append("$area $rawCategory dish")
            if (ingredients.isNotEmpty()) {
                val preview = ingredients.take(4).joinToString(", ") { it.name }
                append(" made with $preview.")
            } else {
                append(".")
            }
        }

        return Recipe(
            id = "$MEALDB_PREFIX$idMeal",
            title = title,
            description = description,
            category = mapMealDbCategoryToApp(rawCategory, area),
            cuisine = area,
            difficulty = difficulty,
            prepMinutes = (estimatedMinutes * 0.35).toLong().coerceAtLeast(5L),
            cookMinutes = (estimatedMinutes * 0.65).toLong().coerceAtLeast(10L),
            servings = 4L,
            vegetarian = isVeg,
            featured = false,
            popular = true,
            dailySpecial = false,
            imageKey = fallbackImageKeyFor(title, rawCategory, area),
            imageUrl = thumbUrl,
            calories = 0L,
            proteinGrams = 0L,
            carbsGrams = 0L,
            fatGrams = 0L,
            ingredients = ingredients,
            steps = steps.ifEmpty { listOf("Follow the ingredients and prepare $title carefully.") },
            translations = emptyMap(),
            baseRating = 4.6,
            published = true,
            authorId = "themealdb"
        )
    }

    private fun inferCategory(title: String, cuisine: String, tags: List<String>): String {
        val hay = "$title $cuisine ${tags.joinToString(" ")}".lowercase()
        return when {
            hay.contains("pizza") -> "Pizza"
            hay.contains("burger") -> "Burgers"
            hay.contains("biryani") || hay.contains("pulao") || hay.contains("karahi") || hay.contains("nihari") -> "Pakistani Food"
            hay.contains("indian") || hay.contains("tikka") || hay.contains("masala") -> "Indian Food"
            hay.contains("pasta") || hay.contains("italian") || hay.contains("lasagna") -> "Italian Food"
            hay.contains("cake") || hay.contains("brownie") -> "Cakes"
            hay.contains("dessert") || hay.contains("cookie") || hay.contains("sweet") -> "Desserts"
            hay.contains("salad") -> "Salads"
            hay.contains("soup") -> "Soups"
            hay.contains("chinese") || hay.contains("noodle") || hay.contains("stir fry") -> "Chinese Food"
            hay.contains("breakfast") || hay.contains("pancake") -> "Breakfast"
            hay.contains("snack") || hay.contains("chaat") || hay.contains("puri") -> "Snacks"
            else -> "Dinner"
        }
    }

    private fun fallbackImageKeyFor(title: String, category: String, cuisine: String): String {
        val hay = "$title $category $cuisine".lowercase()
        return when {
            hay.contains("burger") || hay.contains("sandwich") || hay.contains("shawarma") -> "burger"
            hay.contains("pizza") -> "pizza"
            hay.contains("cake") || hay.contains("dessert") || hay.contains("cookie") || hay.contains("brownie") -> "cake"
            hay.contains("biryani") || hay.contains("pulao") || hay.contains("karahi") || hay.contains("indian") || hay.contains("pakistani") -> "biryani"
            else -> "pasta"
        }
    }

    private fun normalizeTitle(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun decodeHtml(raw: String): String {
        if (!raw.contains("&")) return raw
        return runCatching {
            Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString().trim()
        }.getOrDefault(
            raw.replace("&amp;", "&")
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        )
    }

    private fun parseInstructionSteps(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val lineSplit = raw
            .replace("\r\n", "\n")
            .split("\n")
            .map { line ->
                line.trim()
                    .replace(Regex("^(STEP\\s*\\d+[:.\\-\\s]*|\\d+[.)]\\s+)", RegexOption.IGNORE_CASE), "")
                    .trim()
            }
            .filter { it.length >= 6 }

        if (lineSplit.size >= 3) {
            return lineSplit.take(30)
        }

        return raw
            .replace("\r\n", " ")
            .replace("\n", " ")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 8 }
            .take(30)
    }

    private fun splitMeasure(measure: String): Pair<String, String> {
        val trimmed = measure.trim()
        if (trimmed.isEmpty()) return "" to ""
        val regex = Regex("^([0-9]+(?:\\s+[0-9]+/[0-9]+|/[0-9]+|\\.[0-9]+)?(?:\\s*-\\s*[0-9]+(?:\\.[0-9]+)?)?)\\s*(.*)$")
        val match = regex.matchEntire(trimmed)
        return if (match != null) {
            val amount = match.groupValues[1].trim()
            val unit = match.groupValues[2].trim()
            amount to unit
        } else {
            trimmed to ""
        }
    }

    private fun mapCategoryToMealDb(appCategory: String): String? = when (appCategory.lowercase()) {
        "breakfast" -> "Breakfast"
        "desserts", "cakes" -> "Dessert"
        "vegetarian food" -> "Vegetarian"
        "italian food", "pizza" -> "Pasta"
        "salads", "healthy food" -> "Side"
        "snacks", "soups" -> "Starter"
        else -> null
    }

    private fun mapMealDbCategoryToApp(rawCategory: String, area: String): String = when {
        area.equals("Indian", ignoreCase = true) -> "Indian Food"
        area.equals("Chinese", ignoreCase = true) -> "Chinese Food"
        area.equals("Italian", ignoreCase = true) -> "Italian Food"
        rawCategory.equals("Dessert", ignoreCase = true) -> "Desserts"
        rawCategory.equals("Breakfast", ignoreCase = true) -> "Breakfast"
        rawCategory.equals("Vegetarian", ignoreCase = true) || rawCategory.equals("Vegan", ignoreCase = true) -> "Vegetarian Food"
        rawCategory.equals("Pasta", ignoreCase = true) -> "Italian Food"
        rawCategory.equals("Side", ignoreCase = true) -> "Salads"
        rawCategory.equals("Starter", ignoreCase = true) -> "Snacks"
        else -> rawCategory
    }

    companion object {
        const val MEALDB_PREFIX = "mealdb_"
        const val DUMMY_PREFIX = "dummy_"
        const val FORKIFY_PREFIX = "forkify_"

        fun isOnlineRecipe(recipeId: String): Boolean =
            recipeId.startsWith(MEALDB_PREFIX) ||
                recipeId.startsWith(DUMMY_PREFIX) ||
                recipeId.startsWith(FORKIFY_PREFIX)
    }
}

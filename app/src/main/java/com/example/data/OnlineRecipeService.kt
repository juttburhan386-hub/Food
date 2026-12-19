package com.example.data

import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.RecipeTranslation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

    suspend fun searchMeals(query: String): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return@withContext Result.success(emptyList())

        try {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val body = httpGet("https://www.themealdb.com/api/json/v1/1/search.php?s=$encoded")
            val mealsArray = JSONObject(body).optJSONArray("meals")
                ?: return@withContext Result.success(emptyList())
            val recipes = parseMealsArray(mealsArray)
            recipes.forEach { mealCache[it.id] = it }
            Result.success(recipes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchMealsByFirstLetterOrDiscovery(query: String): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val firstResult = searchMeals(clean)
        val list = firstResult.getOrDefault(emptyList())
        if (list.isNotEmpty() || firstResult.isFailure) return@withContext firstResult

        // Fallback: try ingredient filter if name search returned empty
        try {
            val encoded = URLEncoder.encode(clean.replace(" ", "_"), "UTF-8")
            val body = httpGet("https://www.themealdb.com/api/json/v1/1/filter.php?i=$encoded")
            val mealsArray = JSONObject(body).optJSONArray("meals")
                ?: return@withContext Result.success(emptyList())
            val ids = (0 until minOf(mealsArray.length(), 8)).mapNotNull { idx ->
                mealsArray.optJSONObject(idx)?.optString("idMeal")?.takeIf { it.isNotBlank() }
            }
            val fullRecipes = ids.mapNotNull { id ->
                getMealByNumericId(id).getOrNull()
            }
            Result.success(fullRecipes)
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
            val ids = (0 until minOf(mealsArray.length(), 6)).mapNotNull { idx ->
                mealsArray.optJSONObject(idx)?.optString("idMeal")?.takeIf { it.isNotBlank() }
            }
            val recipes = ids.mapNotNull { id ->
                mealCache["mealdb_$id"] ?: getMealByNumericId(id).getOrNull()
            }
            Result.success(recipes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMealById(recipeId: String): Result<Recipe?> {
        if (!recipeId.startsWith(MEALDB_PREFIX)) return Result.success(null)
        mealCache[recipeId]?.let { return Result.success(it) }
        val numericId = recipeId.removePrefix(MEALDB_PREFIX)
        return getMealByNumericId(numericId)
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

    /**
     * Translates an online recipe using the public non-AI MyMemory translation API.
     * Results are cached in memory and gracefully fall back to English if unavailable.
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

                // Batch ingredients and steps in small chunks separated by newline to minimize API calls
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

    private fun parseMealObject(obj: JSONObject): Recipe? {
        val idMeal = obj.optString("idMeal").trim()
        val title = obj.optString("strMeal").trim()
        if (idMeal.isBlank() || title.isBlank()) return null

        val rawCategory = obj.optString("strCategory").trim().ifBlank { "World Cuisine" }
        val area = obj.optString("strArea").trim().ifBlank { "International" }
        val thumbUrl = obj.optString("strMealThumb").trim()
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

        val fallbackImageKey = when {
            rawCategory.contains("Dessert", ignoreCase = true) -> "cake"
            rawCategory.contains("Pasta", ignoreCase = true) -> "pasta"
            area.contains("Indian", ignoreCase = true) -> "biryani"
            else -> "pizza"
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
            imageKey = fallbackImageKey,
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

        // Single-paragraph instructions: split nicely on sentence endings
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
        fun isOnlineRecipe(recipeId: String): Boolean = recipeId.startsWith(MEALDB_PREFIX)
    }
}

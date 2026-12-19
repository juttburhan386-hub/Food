package com.example.localization

import android.content.Context
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.RecipeTranslation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object SeedDataLoader {
    private val chunkFiles = listOf(
        "recipes_chunk_1.json",
        "recipes_chunk_2.json",
        "recipes_chunk_3.json",
        "recipes_chunk_4.json",
        "recipes_chunk_5.json",
        "recipes_chunk_6.json",
        "recipes_extended.json"
    )

    suspend fun loadSeedRecipes(context: Context): List<Recipe> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Recipe>()
        for (fileName in chunkFiles) {
            try {
                val jsonText = context.assets.open(fileName).bufferedReader().use { it.readText() }
                val array = JSONArray(jsonText)
                for (i in 0 until array.length()) {
                    result.add(parseRecipe(array.getJSONObject(i)))
                }
            } catch (_: Exception) {
                // Skip unreadable asset chunk gracefully
            }
        }
        result
    }

    private fun parseRecipe(obj: JSONObject): Recipe {
        val ingredients = parseIngredients(obj.optJSONArray("ingredients"))
        val steps = parseStringList(obj.optJSONArray("steps"))
        val translationsObj = obj.optJSONObject("translations")
        val translationsMap = mutableMapOf<String, RecipeTranslation>()
        if (translationsObj != null) {
            val keys = translationsObj.keys()
            while (keys.hasNext()) {
                val langCode = keys.next()
                val tObj = translationsObj.optJSONObject(langCode) ?: continue
                translationsMap[langCode] = RecipeTranslation(
                    title = tObj.optString("title"),
                    description = tObj.optString("description"),
                    ingredients = parseIngredients(tObj.optJSONArray("ingredients")),
                    steps = parseStringList(tObj.optJSONArray("steps"))
                )
            }
        }

        return Recipe(
            id = obj.optString("id"),
            title = obj.optString("title"),
            description = obj.optString("description"),
            category = obj.optString("category"),
            cuisine = obj.optString("cuisine"),
            difficulty = obj.optString("difficulty", "Easy"),
            prepMinutes = obj.optLong("prepMinutes", 10L),
            cookMinutes = obj.optLong("cookMinutes", 15L),
            servings = obj.optLong("servings", 2L),
            vegetarian = obj.optBoolean("vegetarian", false),
            featured = obj.optBoolean("featured", false),
            popular = obj.optBoolean("popular", false),
            dailySpecial = obj.optBoolean("dailySpecial", false),
            imageKey = obj.optString("imageKey", "pasta"),
            imageUrl = obj.optString("imageUrl", ""),
            calories = obj.optLong("calories", 350L),
            proteinGrams = obj.optLong("proteinGrams", 14L),
            carbsGrams = obj.optLong("carbsGrams", 40L),
            fatGrams = obj.optLong("fatGrams", 12L),
            ingredients = ingredients,
            steps = steps,
            translations = translationsMap,
            baseRating = obj.optDouble("baseRating", 4.7),
            published = obj.optBoolean("published", true),
            authorId = "system_seed"
        )
    }

    private fun parseIngredients(array: JSONArray?): List<Ingredient> {
        if (array == null) return emptyList()
        return List(array.length()) { idx ->
            val obj = array.getJSONObject(idx)
            Ingredient(
                name = obj.optString("name"),
                amount = obj.optString("amount"),
                unit = obj.optString("unit")
            )
        }
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return List(array.length()) { idx -> array.optString(idx) }.filter { it.isNotBlank() }
    }
}

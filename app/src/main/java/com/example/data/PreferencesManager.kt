package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FavoriteEntry
import com.example.model.ShoppingItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "recipe_book_prefs")

class PreferencesManager(private val context: Context) {

    private val preferredLanguageKey = stringPreferencesKey("preferred_language")
    private val darkModeKey = booleanPreferencesKey("dark_mode")
    private val guestFavoritesKey = stringPreferencesKey("guest_favorites_json")
    private val guestShoppingKey = stringPreferencesKey("guest_shopping_json")
    private val guestRecentKey = stringPreferencesKey("guest_recent_json")

    val preferredLanguage: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[preferredLanguageKey] ?: "en"
    }

    val darkMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[darkModeKey] ?: false
    }

    val guestFavorites: Flow<List<FavoriteEntry>> = context.dataStore.data.map { prefs ->
        parseFavoritesJson(prefs[guestFavoritesKey] ?: "[]")
    }

    val guestShoppingItems: Flow<List<ShoppingItem>> = context.dataStore.data.map { prefs ->
        parseShoppingJson(prefs[guestShoppingKey] ?: "[]")
    }

    val guestRecentlyViewed: Flow<List<String>> = context.dataStore.data.map { prefs ->
        parseRecentJson(prefs[guestRecentKey] ?: "[]")
    }

    suspend fun setPreferredLanguage(langCode: String) {
        context.dataStore.edit { prefs -> prefs[preferredLanguageKey] = langCode }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[darkModeKey] = enabled }
    }

    suspend fun toggleGuestFavorite(entry: FavoriteEntry) {
        context.dataStore.edit { prefs ->
            val current = parseFavoritesJson(prefs[guestFavoritesKey] ?: "[]").toMutableList()
            val existingIdx = current.indexOfFirst { it.recipeId == entry.recipeId }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
            } else {
                current.add(0, entry)
            }
            prefs[guestFavoritesKey] = serializeFavoritesJson(current)
        }
    }

    suspend fun saveGuestShoppingItems(items: List<ShoppingItem>) {
        context.dataStore.edit { prefs ->
            prefs[guestShoppingKey] = serializeShoppingJson(items)
        }
    }

    suspend fun recordGuestRecentlyViewed(recipeId: String) {
        context.dataStore.edit { prefs ->
            val current = parseRecentJson(prefs[guestRecentKey] ?: "[]").toMutableList()
            current.removeAll { it == recipeId }
            current.add(0, recipeId)
            val trimmed = current.take(12)
            val array = JSONArray()
            trimmed.forEach { array.put(it) }
            prefs[guestRecentKey] = array.toString()
        }
    }

    private fun parseFavoritesJson(raw: String): List<FavoriteEntry> {
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                FavoriteEntry(
                    id = obj.optString("recipeId"),
                    recipeId = obj.optString("recipeId"),
                    title = obj.optString("title"),
                    category = obj.optString("category"),
                    imageKey = obj.optString("imageKey", "pasta")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeFavoritesJson(list: List<FavoriteEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("recipeId", item.recipeId)
                    put("title", item.title)
                    put("category", item.category)
                    put("imageKey", item.imageKey)
                }
            )
        }
        return arr.toString()
    }

    private fun parseShoppingJson(raw: String): List<ShoppingItem> {
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                ShoppingItem(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    amount = obj.optString("amount"),
                    unit = obj.optString("unit"),
                    recipeTitle = obj.optString("recipeTitle"),
                    purchased = obj.optBoolean("purchased", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeShoppingJson(list: List<ShoppingItem>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("amount", item.amount)
                    put("unit", item.unit)
                    put("recipeTitle", item.recipeTitle)
                    put("purchased", item.purchased)
                }
            )
        }
        return arr.toString()
    }

    private fun parseRecentJson(raw: String): List<String> {
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

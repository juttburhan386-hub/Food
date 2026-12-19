package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SupportedLanguage(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val flag: String,
    val isRtl: Boolean,
    val ttsLocale: Locale
) {
    EN("en", "English", "English", "🇺🇸", false, Locale.US),
    UR("ur", "Urdu", "اردو", "🇵🇰", true, Locale("ur", "PK")),
    AR("ar", "Arabic", "العربية", "🇸🇦", true, Locale("ar", "SA")),
    HI("hi", "Hindi", "हिन्दी", "🇮🇳", false, Locale("hi", "IN")),
    PA("pa", "Punjabi", "ਪੰਜਾਬੀ", "🇮🇳", false, Locale("pa", "IN")),
    ES("es", "Spanish", "Español", "🇪🇸", false, Locale("es", "ES")),
    FR("fr", "French", "Français", "🇫🇷", false, Locale.FRANCE),
    DE("de", "German", "Deutsch", "🇩🇪", false, Locale.GERMANY),
    ZH("zh", "Chinese", "中文", "🇨🇳", false, Locale.SIMPLIFIED_CHINESE),
    TR("tr", "Turkish", "Türkçe", "🇹🇷", false, Locale("tr", "TR")),
    BN("bn", "Bengali", "বাংলা", "🇧🇩", false, Locale("bn", "BD")),
    PT("pt", "Portuguese", "Português", "🇧🇷", false, Locale("pt", "BR")),
    JA("ja", "Japanese", "日本語", "🇯🇵", false, Locale.JAPAN),
    KO("ko", "Korean", "한국어", "🇰🇷", false, Locale.KOREA),
    RU("ru", "Russian", "Русский", "🇷🇺", false, Locale("ru", "RU"));

    companion object {
        fun fromCode(code: String): SupportedLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

@Keep
@IgnoreExtraProperties
data class Ingredient(
    val name: String = "",
    val amount: String = "",
    val unit: String = ""
) {
    fun scaledAmount(baseServings: Int, targetServings: Int): String {
        if (amount.isBlank() || baseServings <= 0 || targetServings <= 0 || baseServings == targetServings) {
            return amount
        }
        val parsed = parseNumericAmount(amount.trim()) ?: return amount
        val scaled = parsed * (targetServings.toDouble() / baseServings.toDouble())
        val rounded = (scaled * 100.0).roundToInt() / 100.0
        return if (abs(rounded - rounded.toInt()) < 0.01) {
            rounded.toInt().toString()
        } else {
            val oneDecimal = (rounded * 10.0).roundToInt() / 10.0
            if (abs(oneDecimal - oneDecimal.toInt()) < 0.01) {
                oneDecimal.toInt().toString()
            } else {
                oneDecimal.toString()
            }
        }
    }

    private fun parseNumericAmount(raw: String): Double? {
        raw.toDoubleOrNull()?.let { return it }
        if (raw.contains("/")) {
            val parts = raw.split(" ")
            return if (parts.size == 2) {
                val whole = parts[0].toDoubleOrNull() ?: return null
                val frac = parseFraction(parts[1]) ?: return null
                whole + frac
            } else {
                parseFraction(raw)
            }
        }
        return null
    }

    private fun parseFraction(frac: String): Double? {
        val tokens = frac.split("/")
        if (tokens.size != 2) return null
        val num = tokens[0].trim().toDoubleOrNull() ?: return null
        val den = tokens[1].trim().toDoubleOrNull() ?: return null
        if (den == 0.0) return null
        return num / den
    }
}

@Keep
@IgnoreExtraProperties
data class RecipeTranslation(
    val title: String = "",
    val description: String = "",
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class Recipe(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "",
    val cuisine: String = "",
    val difficulty: String = "Easy",
    val prepMinutes: Long = 10L,
    val cookMinutes: Long = 15L,
    val servings: Long = 2L,
    val vegetarian: Boolean = false,
    val featured: Boolean = false,
    val popular: Boolean = false,
    val dailySpecial: Boolean = false,
    val imageKey: String = "pasta",
    val imageUrl: String = "",
    val calories: Long = 350L,
    val proteinGrams: Long = 14L,
    val carbsGrams: Long = 40L,
    val fatGrams: Long = 12L,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val translations: Map<String, RecipeTranslation> = emptyMap(),
    val baseRating: Double = 4.7,
    val published: Boolean = true,
    val authorId: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val totalMinutes: Long get() = prepMinutes + cookMinutes

    fun localized(languageCode: String): RecipeTranslation {
        if (languageCode == "en") {
            return RecipeTranslation(title, description, ingredients, steps)
        }
        val t = translations[languageCode]
        return if (t != null && t.title.isNotBlank()) {
            RecipeTranslation(
                title = t.title.ifBlank { title },
                description = t.description.ifBlank { description },
                ingredients = t.ingredients.ifEmpty { ingredients },
                steps = t.steps.ifEmpty { steps }
            )
        } else {
            RecipeTranslation(title, description, ingredients, steps)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CategoryItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val iconKey: String = "restaurant",
    val sortOrder: Long = 0L,
    val published: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteEntry(
    @DocumentId val id: String = "",
    val recipeId: String = "",
    val title: String = "",
    val category: String = "",
    val imageKey: String = "pasta",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShoppingItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val amount: String = "",
    val unit: String = "",
    val recipeTitle: String = "",
    val purchased: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReviewItem(
    @DocumentId val id: String = "",
    val recipeId: String = "",
    val userId: String = "",
    val authorName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    val published: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val preferredLanguage: String = "en",
    val darkMode: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RecentlyViewedEntry(
    @DocumentId val id: String = "",
    val recipeId: String = "",
    val viewedAt: Timestamp? = null
)

enum class SortOption(val key: String) {
    POPULAR("popular"),
    HIGHEST_RATED("rated"),
    NEWEST("newest"),
    QUICKEST("quickest")
}

data class RecipeFilterState(
    val query: String = "",
    val selectedCategory: String? = null,
    val difficulty: String? = null,
    val maxMinutes: Int? = null,
    val vegetarianFilter: Boolean? = null,
    val sortOption: SortOption = SortOption.POPULAR
)

data class CookingTimerState(
    val id: String,
    val label: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val running: Boolean,
    val finished: Boolean = false
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object DefaultCategories {
    val all: List<CategoryItem> = listOf(
        CategoryItem(id = "cat_breakfast", name = "Breakfast", iconKey = "breakfast", sortOrder = 1),
        CategoryItem(id = "cat_lunch", name = "Lunch", iconKey = "lunch", sortOrder = 2),
        CategoryItem(id = "cat_dinner", name = "Dinner", iconKey = "dinner", sortOrder = 3),
        CategoryItem(id = "cat_fast_food", name = "Fast Food", iconKey = "fast_food", sortOrder = 4),
        CategoryItem(id = "cat_pizza", name = "Pizza", iconKey = "pizza", sortOrder = 5),
        CategoryItem(id = "cat_burgers", name = "Burgers", iconKey = "burgers", sortOrder = 6),
        CategoryItem(id = "cat_desserts", name = "Desserts", iconKey = "desserts", sortOrder = 7),
        CategoryItem(id = "cat_cakes", name = "Cakes", iconKey = "cakes", sortOrder = 8),
        CategoryItem(id = "cat_drinks", name = "Drinks", iconKey = "drinks", sortOrder = 9),
        CategoryItem(id = "cat_salads", name = "Salads", iconKey = "salads", sortOrder = 10),
        CategoryItem(id = "cat_chinese", name = "Chinese Food", iconKey = "chinese", sortOrder = 11),
        CategoryItem(id = "cat_pakistani", name = "Pakistani Food", iconKey = "pakistani", sortOrder = 12),
        CategoryItem(id = "cat_indian", name = "Indian Food", iconKey = "indian", sortOrder = 13),
        CategoryItem(id = "cat_italian", name = "Italian Food", iconKey = "italian", sortOrder = 14),
        CategoryItem(id = "cat_snacks", name = "Snacks", iconKey = "snacks", sortOrder = 15),
        CategoryItem(id = "cat_healthy", name = "Healthy Food", iconKey = "healthy", sortOrder = 16),
        CategoryItem(id = "cat_vegetarian", name = "Vegetarian Food", iconKey = "vegetarian", sortOrder = 17),
        CategoryItem(id = "cat_soups", name = "Soups", iconKey = "soups", sortOrder = 18)
    )
}

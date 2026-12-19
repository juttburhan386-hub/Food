package com.example.data

import com.example.model.CategoryItem
import com.example.model.FavoriteEntry
import com.example.model.Ingredient
import com.example.model.Recipe
import com.example.model.RecipeTranslation
import com.example.model.RecentlyViewedEntry
import com.example.model.ReviewItem
import com.example.model.ShoppingItem
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore?) {

    private val idRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

    private fun cloudUnavailableError(): Exception =
        IllegalStateException("Cloud sync is not configured for this build.")

    private fun isValidDocId(id: String): Boolean = idRegex.matches(id)

    suspend fun checkIsAdmin(user: FirebaseUser): Boolean {
        val email = user.email?.trim()?.lowercase()
        if (user.isEmailVerified && email == "juttburhan386@gmail.com") {
            return true
        }
        val firestore = db ?: return false
        return try {
            val doc = firestore.collection("admins").document(user.uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureUserProfile(
        user: FirebaseUser,
        preferredLanguage: String,
        darkMode: Boolean
    ): Result<Unit> {
        val uid = user.uid
        if (!isValidDocId(uid)) return Result.failure(IllegalArgumentException("Invalid user ID"))
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        val docRef = firestore.collection("users").document(uid)
        val safeName = (user.displayName ?: user.email?.substringBefore("@") ?: "Chef").trim().take(80).ifBlank { "Chef" }
        val safeEmail = (user.email ?: "user@example.com").trim().take(200).ifBlank { "user@example.com" }
        val safeLang = preferredLanguage.trim().take(10).ifBlank { "en" }
        val safePhoto = user.photoUrl?.toString()?.take(600)

        return try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "preferredLanguage" to safeLang,
                    "darkMode" to darkMode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!safePhoto.isNullOrBlank()) {
                    payload["photoUrl"] = safePhoto
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!safePhoto.isNullOrBlank()) {
                    updates["photoUrl"] = safePhoto
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> {
        val firestore = db ?: return flowOf(null)
        return firestore.collection("users").document(uid).snapshots().map { snapshot ->
            if (snapshot.exists()) snapshot.toObject(UserProfile::class.java) else null
        }
    }

    suspend fun updateUserPreferences(
        uid: String,
        preferredLanguage: String? = null,
        darkMode: Boolean? = null
    ): Result<Unit> {
        if (!isValidDocId(uid)) return Result.failure(IllegalArgumentException("Invalid user ID"))
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        preferredLanguage?.let { updates["preferredLanguage"] = it.trim().take(10).ifBlank { "en" } }
        darkMode?.let { updates["darkMode"] = it }

        val firestore = db ?: return Result.failure(cloudUnavailableError())
        return try {
            firestore.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observeRecipes(includeUnpublishedForAdmin: Boolean): Flow<List<Recipe>> {
        val firestore = db ?: return flowOf(emptyList())
        val query = if (includeUnpublishedForAdmin) {
            firestore.collection("recipes")
        } else {
            firestore.collection("recipes").whereEqualTo("published", true)
        }
        return query.snapshots().map { snapshot ->
            snapshot.documents.mapNotNull { it.toObject(Recipe::class.java) }
        }
    }

    suspend fun saveRecipe(recipe: Recipe, actorUid: String, isUpdate: Boolean): Result<String> {
        val recipeId = recipe.id.ifBlank { "recipe_${System.currentTimeMillis()}" }
        if (!isValidDocId(recipeId)) {
            return Result.failure(IllegalArgumentException("Invalid recipe ID format."))
        }
        val title = recipe.title.trim().take(160)
        val desc = recipe.description.trim().take(1000)
        if (title.length < 2 || desc.length < 2) {
            return Result.failure(IllegalArgumentException("Title and description must be at least 2 characters."))
        }
        val difficulty = if (recipe.difficulty in listOf("Easy", "Medium", "Hard")) recipe.difficulty else "Easy"

        val ingredientsList = recipe.ingredients.take(60).map { ing ->
            mapOf(
                "name" to ing.name.trim().take(120),
                "amount" to ing.amount.trim().take(40),
                "unit" to ing.unit.trim().take(40)
            )
        }
        val stepsList = recipe.steps.take(60).map { it.trim().take(500) }.filter { it.isNotEmpty() }
        val translationsMap = recipe.translations.mapValues { (_, t) ->
            mapOf(
                "title" to t.title.trim().take(160),
                "description" to t.description.trim().take(1000),
                "ingredients" to t.ingredients.take(60).map { ing ->
                    mapOf(
                        "name" to ing.name.trim().take(120),
                        "amount" to ing.amount.trim().take(40),
                        "unit" to ing.unit.trim().take(40)
                    )
                },
                "steps" to t.steps.take(60).map { it.trim().take(500) }
            )
        }

        val firestore = db ?: return Result.failure(cloudUnavailableError())
        val docRef = firestore.collection("recipes").document(recipeId)
        return try {
            val docExists = docRef.get().await().exists()
            if (isUpdate && docExists) {
                val updates = mutableMapOf<String, Any>(
                    "title" to title,
                    "description" to desc,
                    "category" to recipe.category.trim().take(80).ifBlank { "Lunch" },
                    "cuisine" to recipe.cuisine.trim().take(80).ifBlank { "International" },
                    "difficulty" to difficulty,
                    "prepMinutes" to recipe.prepMinutes.coerceIn(0L, 1440L),
                    "cookMinutes" to recipe.cookMinutes.coerceIn(0L, 1440L),
                    "servings" to recipe.servings.coerceIn(1L, 100L),
                    "vegetarian" to recipe.vegetarian,
                    "featured" to recipe.featured,
                    "popular" to recipe.popular,
                    "dailySpecial" to recipe.dailySpecial,
                    "imageKey" to recipe.imageKey.trim().take(100).ifBlank { "pasta" },
                    "imageUrl" to recipe.imageUrl.trim().take(600),
                    "calories" to recipe.calories.coerceIn(0L, 10000L),
                    "proteinGrams" to recipe.proteinGrams.coerceIn(0L, 1000L),
                    "carbsGrams" to recipe.carbsGrams.coerceIn(0L, 1000L),
                    "fatGrams" to recipe.fatGrams.coerceIn(0L, 1000L),
                    "ingredients" to ingredientsList,
                    "steps" to stepsList,
                    "translations" to translationsMap,
                    "baseRating" to recipe.baseRating.coerceIn(0.0, 5.0),
                    "published" to recipe.published,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "title" to title,
                    "description" to desc,
                    "category" to recipe.category.trim().take(80).ifBlank { "Lunch" },
                    "cuisine" to recipe.cuisine.trim().take(80).ifBlank { "International" },
                    "difficulty" to difficulty,
                    "prepMinutes" to recipe.prepMinutes.coerceIn(0L, 1440L),
                    "cookMinutes" to recipe.cookMinutes.coerceIn(0L, 1440L),
                    "servings" to recipe.servings.coerceIn(1L, 100L),
                    "vegetarian" to recipe.vegetarian,
                    "featured" to recipe.featured,
                    "popular" to recipe.popular,
                    "dailySpecial" to recipe.dailySpecial,
                    "imageKey" to recipe.imageKey.trim().take(100).ifBlank { "pasta" },
                    "imageUrl" to recipe.imageUrl.trim().take(600),
                    "calories" to recipe.calories.coerceIn(0L, 10000L),
                    "proteinGrams" to recipe.proteinGrams.coerceIn(0L, 1000L),
                    "carbsGrams" to recipe.carbsGrams.coerceIn(0L, 1000L),
                    "fatGrams" to recipe.fatGrams.coerceIn(0L, 1000L),
                    "ingredients" to ingredientsList,
                    "steps" to stepsList,
                    "translations" to translationsMap,
                    "baseRating" to recipe.baseRating.coerceIn(0.0, 5.0),
                    "published" to recipe.published,
                    "authorId" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(recipeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "recipes/$recipeId")
            Result.failure(e)
        }
    }

    suspend fun deleteRecipe(recipeId: String): Result<Unit> {
        if (!isValidDocId(recipeId)) return Result.failure(IllegalArgumentException("Invalid recipe ID"))
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        return try {
            firestore.collection("recipes").document(recipeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "recipes/$recipeId")
            Result.failure(e)
        }
    }

    fun observeCategories(includeUnpublishedForAdmin: Boolean): Flow<List<CategoryItem>> {
        val firestore = db ?: return flowOf(emptyList())
        val query = if (includeUnpublishedForAdmin) {
            firestore.collection("categories")
        } else {
            firestore.collection("categories").whereEqualTo("published", true)
        }
        return query.snapshots().map { snapshot ->
            snapshot.documents.mapNotNull { it.toObject(CategoryItem::class.java) }
                .sortedBy { it.sortOrder }
        }
    }

    suspend fun saveCategory(category: CategoryItem, isUpdate: Boolean): Result<Unit> {
        val catId = category.id.ifBlank {
            "cat_" + category.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(60)
        }
        if (!isValidDocId(catId)) return Result.failure(IllegalArgumentException("Invalid category ID"))
        val safeName = category.name.trim().take(80)
        if (safeName.isEmpty()) return Result.failure(IllegalArgumentException("Category name required"))
        val safeIcon = category.iconKey.trim().take(60).ifBlank { "restaurant" }

        val firestore = db ?: return Result.failure(cloudUnavailableError())
        val docRef = firestore.collection("categories").document(catId)
        return try {
            val docExists = docRef.get().await().exists()
            if (isUpdate && docExists) {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "iconKey" to safeIcon,
                        "sortOrder" to category.sortOrder.coerceIn(0L, 1000L),
                        "published" to category.published,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "name" to safeName,
                        "iconKey" to safeIcon,
                        "sortOrder" to category.sortOrder.coerceIn(0L, 1000L),
                        "published" to category.published,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "categories/$catId")
            Result.failure(e)
        }
    }

    fun observeFavorites(uid: String): Flow<List<FavoriteEntry>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("users").document(uid).collection("favorites")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toObject(FavoriteEntry::class.java) } }
    }

    suspend fun toggleFavorite(uid: String, entry: FavoriteEntry, currentlyFavorite: Boolean): Result<Unit> {
        if (!isValidDocId(uid) || !isValidDocId(entry.recipeId)) {
            return Result.failure(IllegalArgumentException("Invalid ID"))
        }
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        val docRef = firestore.collection("users").document(uid).collection("favorites").document(entry.recipeId)
        return try {
            if (currentlyFavorite) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "recipeId" to entry.recipeId,
                        "title" to entry.title.trim().take(160).ifBlank { "Recipe" },
                        "category" to entry.category.trim().take(80).ifBlank { "General" },
                        "imageKey" to entry.imageKey.trim().take(500).ifBlank { "pasta" },
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/favorites/${entry.recipeId}")
            Result.failure(e)
        }
    }

    fun observeShoppingItems(uid: String): Flow<List<ShoppingItem>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("users").document(uid).collection("shopping_items")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toObject(ShoppingItem::class.java) } }
    }

    suspend fun addOrUpdateShoppingItem(uid: String, item: ShoppingItem, isUpdate: Boolean): Result<Unit> {
        val itemId = item.id.ifBlank { "item_${System.currentTimeMillis()}_${(100..999).random()}" }
        if (!isValidDocId(uid) || !isValidDocId(itemId)) {
            return Result.failure(IllegalArgumentException("Invalid shopping item ID"))
        }
        val safeName = item.name.trim().take(120)
        if (safeName.isEmpty()) return Result.failure(IllegalArgumentException("Ingredient name required"))

        val firestore = db ?: return Result.failure(cloudUnavailableError())
        val docRef = firestore.collection("users").document(uid).collection("shopping_items").document(itemId)
        return try {
            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "amount" to item.amount.trim().take(40),
                        "unit" to item.unit.trim().take(40),
                        "recipeTitle" to item.recipeTitle.trim().take(160),
                        "purchased" to item.purchased,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "name" to safeName,
                        "amount" to item.amount.trim().take(40),
                        "unit" to item.unit.trim().take(40),
                        "recipeTitle" to item.recipeTitle.trim().take(160),
                        "purchased" to item.purchased,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/shopping_items/$itemId")
            Result.failure(e)
        }
    }

    suspend fun deleteShoppingItem(uid: String, itemId: String): Result<Unit> {
        if (!isValidDocId(uid) || !isValidDocId(itemId)) {
            return Result.failure(IllegalArgumentException("Invalid ID"))
        }
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        return try {
            firestore.collection("users").document(uid).collection("shopping_items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/shopping_items/$itemId")
            Result.failure(e)
        }
    }

    suspend fun clearShoppingList(uid: String, itemIds: List<String>): Result<Unit> {
        if (!isValidDocId(uid)) return Result.failure(IllegalArgumentException("Invalid ID"))
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        return try {
            val batch = firestore.batch()
            val col = firestore.collection("users").document(uid).collection("shopping_items")
            itemIds.filter { isValidDocId(it) }.take(400).forEach { id ->
                batch.delete(col.document(id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/shopping_items")
            Result.failure(e)
        }
    }

    fun observeRecentlyViewed(uid: String): Flow<List<RecentlyViewedEntry>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("users").document(uid).collection("recently_viewed")
            .orderBy("viewedAt", Query.Direction.DESCENDING)
            .limit(12)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toObject(RecentlyViewedEntry::class.java) } }
    }

    suspend fun recordRecentlyViewed(uid: String, recipeId: String): Result<Unit> {
        if (!isValidDocId(uid) || !isValidDocId(recipeId)) {
            return Result.failure(IllegalArgumentException("Invalid ID"))
        }
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        return try {
            firestore.collection("users").document(uid).collection("recently_viewed").document(recipeId)
                .set(
                    mapOf(
                        "recipeId" to recipeId,
                        "viewedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/recently_viewed/$recipeId")
            Result.failure(e)
        }
    }

    fun observeReviews(recipeId: String): Flow<List<ReviewItem>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("recipes").document(recipeId).collection("reviews")
            .whereEqualTo("published", true)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(ReviewItem::class.java) }
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
    }

    suspend fun submitReview(
        recipeId: String,
        uid: String,
        authorName: String,
        rating: Int,
        comment: String,
        existingCreatedAtPresent: Boolean
    ): Result<Unit> {
        if (!isValidDocId(recipeId) || !isValidDocId(uid)) {
            return Result.failure(IllegalArgumentException("Invalid review ID"))
        }
        val safeAuthor = authorName.trim().take(80).ifBlank { "Home Chef" }
        val safeRating = rating.coerceIn(1, 5).toLong()
        val safeComment = comment.trim().take(600)
        val firestore = db ?: return Result.failure(cloudUnavailableError())
        val docRef = firestore.collection("recipes").document(recipeId).collection("reviews").document(uid)

        return try {
            if (existingCreatedAtPresent) {
                docRef.update(
                    mapOf(
                        "authorName" to safeAuthor,
                        "rating" to safeRating,
                        "comment" to safeComment,
                        "published" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "recipeId" to recipeId,
                        "userId" to uid,
                        "authorName" to safeAuthor,
                        "rating" to safeRating,
                        "comment" to safeComment,
                        "published" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "recipes/$recipeId/reviews/$uid")
            Result.failure(e)
        }
    }

    fun observeUsersForAdmin(): Flow<List<UserProfile>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("users").snapshots().map { snap ->
            snap.documents.mapNotNull { it.toObject(UserProfile::class.java) }
        }
    }
}

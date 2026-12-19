package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves unique, real food photographs for recipes whose primary imageUrl is empty or fails
 * to load, using the free keyless HTTPS Wikipedia / Wikimedia page-image APIs (no AI, no API key).
 */
object RecipePhotoResolver {

    private val urlCache = ConcurrentHashMap<String, String>()
    private val failedKeys = ConcurrentHashMap.newKeySet<String>()
    private val requestLimiter = Semaphore(4)

    // Curated exact Wikipedia article titles for dishes whose app titles include extra adjectives
    private val exactArticleMap: Map<String, String> = mapOf(
        "recipe_creamy_pasta" to "Fettuccine Alfredo",
        "recipe_chicken_biryani" to "Chicken biryani",
        "recipe_sindhi_biryani" to "Sindhi biryani",
        "recipe_hyderabadi_biryani" to "Hyderabadi biryani",
        "recipe_karachi_beef_biryani" to "Biryani",
        "recipe_mutton_biryani" to "Kacchi biryani",
        "recipe_tikka_biryani" to "Chicken tikka",
        "recipe_veg_biryani" to "Tehri (dish)",
        "recipe_yakhni_pulao" to "Pilaf",
        "recipe_margherita_pizza" to "Pizza Margherita",
        "recipe_pepperoni_pizza" to "Pepperoni",
        "recipe_bbq_chicken_pizza" to "Barbecue chicken",
        "recipe_chicken_fajita_pizza" to "Fajita",
        "recipe_four_cheese_pizza" to "Pizza quattro formaggi",
        "recipe_tandoori_paneer_pizza" to "Tandoori chicken",
        "recipe_veggie_supreme_pizza" to "Vegetarian pizza",
        "recipe_smash_burger" to "Smashburger",
        "recipe_zinger_burger" to "Chicken sandwich",
        "recipe_classic_beef_cheeseburger" to "Cheeseburger",
        "recipe_crispy_fish_burger" to "Fish sandwich",
        "recipe_peri_peri_burger" to "Piri piri chicken",
        "recipe_aloo_tikki_burger" to "Veggie burger",
        "recipe_chicken_shawarma_wrap" to "Shawarma",
        "recipe_pani_puri" to "Panipuri",
        "recipe_dahi_puri" to "Dahi puri",
        "recipe_aloo_chana_chaat" to "Chaat",
        "recipe_samosa_chaat" to "Samosa",
        "recipe_bhel_puri" to "Bhelpuri",
        "recipe_veg_pakora" to "Pakora",
        "recipe_chicken_momos" to "Momo (food)",
        "recipe_peshawari_karahi" to "Chicken karahi",
        "recipe_beef_nihari" to "Nihari",
        "recipe_chicken_haleem" to "Haleem",
        "recipe_seekh_kebab" to "Seekh kebab",
        "recipe_malai_boti" to "Malai tikka",
        "recipe_butter_chicken" to "Butter chicken",
        "recipe_aloo_paratha" to "Aloo paratha",
        "recipe_chocolate_cake" to "Chocolate cake",
        "recipe_pancakes" to "Pancake",
        "recipe_mango_lassi" to "Lassi",
        "recipe_kung_pao" to "Kung Pao chicken",
        "recipe_paneer_masala" to "Paneer tikka masala",
        "recipe_potato_samosa" to "Samosa",
        "recipe_quinoa_bowl" to "Quinoa salad",
        "recipe_veg_lasagna" to "Lasagna",
        "recipe_tomato_soup" to "Tomato soup",
        "recipe_mango_pudding" to "Mango pudding",
        "recipe_med_salad" to "Greek salad",
        "recipe_chicken_bowl" to "Rice bowl",
        "recipe_herb_steak" to "Steak",
        "recipe_crispy_strips" to "Chicken tenders"
    )

    fun normalizeImageUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return trimmed
            .replace("http://forkify-api.herokuapp.com/", "https://forkify-api.jonas.io/")
            .replace("https://forkify-api.herokuapp.com/", "https://forkify-api.jonas.io/")
            .let { if (it.startsWith("http://")) "https://" + it.removePrefix("http://") else it }
    }

    fun getCachedUrl(recipeId: String, title: String): String? {
        val key = cacheKey(recipeId, title)
        return urlCache[key]
    }

    suspend fun resolvePhotoUrl(recipeId: String, title: String): String? = withContext(Dispatchers.IO) {
        val key = cacheKey(recipeId, title)
        urlCache[key]?.let { return@withContext it }
        if (key in failedKeys || title.isBlank()) return@withContext null

        requestLimiter.withPermit {
            urlCache[key]?.let { return@withPermit it }
            try {
                // 1. Try curated exact Wikipedia article for built-in recipes
                val exactArticle = exactArticleMap[recipeId]
                if (!exactArticle.isNullOrBlank()) {
                    fetchWikipediaSummaryImage(exactArticle)?.let { url ->
                        urlCache[key] = url
                        return@withPermit url
                    }
                }

                // 2. Try Wikipedia search API with cleaned food title
                val cleanedTitle = cleanTitleForSearch(title)
                if (cleanedTitle.length >= 2) {
                    searchWikipediaFoodImage(cleanedTitle)?.let { url ->
                        urlCache[key] = url
                        return@withPermit url
                    }
                }

                // 3. Fallback search with shorter core dish phrase (first 2 words)
                val shortPhrase = cleanedTitle.split(" ").take(2).joinToString(" ").trim()
                if (shortPhrase.length >= 3 && shortPhrase != cleanedTitle) {
                    searchWikipediaFoodImage("$shortPhrase food")?.let { url ->
                        urlCache[key] = url
                        return@withPermit url
                    }
                }

                failedKeys.add(key)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failedKeys.add(key)
                null
            }
        }
    }

    private fun fetchWikipediaSummaryImage(articleTitle: String): String? {
        val encoded = URLEncoder.encode(articleTitle.replace(" ", "_"), "UTF-8")
        val body = httpGet("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
        val json = JSONObject(body)
        val thumb = json.optJSONObject("thumbnail")?.optString("source")?.trim().orEmpty()
        return thumb.takeIf { it.startsWith("https://") && isGoodPhotoUrl(it) }
    }

    private fun searchWikipediaFoodImage(query: String): String? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded" +
            "&gsrnamespace=0&gsrlimit=5&prop=pageimages&piprop=thumbnail&pithumbsize=640&format=json"
        val body = httpGet(url)
        val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return null

        val candidates = mutableListOf<Pair<Int, String>>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val page = pages.optJSONObject(k) ?: continue
            val index = page.optInt("index", 99)
            val source = page.optJSONObject("thumbnail")?.optString("source")?.trim().orEmpty()
            if (source.startsWith("https://") && isGoodPhotoUrl(source)) {
                candidates.add(index to source)
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    private fun isGoodPhotoUrl(url: String): Boolean {
        val lower = url.lowercase()
        return !lower.endsWith(".svg") &&
            !lower.endsWith(".svg.png") &&
            !lower.contains("flag_of_") &&
            !lower.contains("map_") &&
            !lower.contains("icon") &&
            !lower.contains("logo") &&
            !lower.contains("symbol")
    }

    private fun cleanTitleForSearch(raw: String): String {
        val cleaned = raw
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("^how to make\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(classic|crispy|spicy|smoky|creamy|garden|loaded|traditional|authentic|homemade|easy|simple|mom'?s|best)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*(with|and|&|in|=).*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[^a-zA-Z0-9\\s\\-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { raw.take(40).trim() }
    }

    private fun cacheKey(recipeId: String, title: String): String =
        if (recipeId.isNotBlank()) recipeId else title.lowercase().trim()

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "RecipeBookAndroidApp/1.0 (https://github.com)")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

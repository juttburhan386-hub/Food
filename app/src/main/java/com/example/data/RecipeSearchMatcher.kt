package com.example.data

import com.example.model.Recipe
import com.example.model.RecipeTranslation
import kotlin.math.abs
import kotlin.math.min

data class ResolvedSearchQuery(
    val original: String,
    val effective: String,
    val didCorrect: Boolean,
    val searchTerms: List<String>
)

object RecipeSearchMatcher {

    // Non-AI culinary spelling & regional synonym dictionary
    private val phraseSynonyms: Map<String, String> = mapOf(
        "golgappa" to "pani puri",
        "golgappe" to "pani puri",
        "gol gappe" to "pani puri",
        "gol gapa" to "pani puri",
        "panipuri" to "pani puri",
        "puchka" to "pani puri",
        "fuchka" to "pani puri",
        "water balls" to "pani puri",
        "french fries" to "fries",
        "aloo tikki" to "tikki",
        "chicken karai" to "chicken karahi",
        "mutton karai" to "karahi",
        "butter chicken" to "butter chicken",
        "murgh makhani" to "butter chicken",
        "fried rice" to "rice",
        "dahi bhalla" to "dahi puri",
        "dahi bhallay" to "dahi puri",
        "chana chaat" to "chaat",
        "aloo chaat" to "chaat",
        "samosa chaat" to "chaat",
        "icecream" to "ice cream",
        "milk shake" to "milkshake",
        "soft drink" to "drink",
        "cold drink" to "drink",
        "gulab jaman" to "gulab jamun"
    )

    private val wordCorrections: Map<String, String> = mapOf(
        "burgur" to "burger",
        "burgar" to "burger",
        "burgr" to "burger",
        "barger" to "burger",
        "birgar" to "burger",
        "brgr" to "burger",
        "burgers" to "burger",
        "burgurs" to "burger",
        "pozza" to "pizza",
        "pizaa" to "pizza",
        "piza" to "pizza",
        "pizz" to "pizza",
        "pitsa" to "pizza",
        "pezza" to "pizza",
        "pizzas" to "pizza",
        "pizzza" to "pizza",
        "biriyani" to "biryani",
        "bryani" to "biryani",
        "briyani" to "biryani",
        "biryni" to "biryani",
        "beryani" to "biryani",
        "biyani" to "biryani",
        "biriani" to "biryani",
        "biryanis" to "biryani",
        "chiken" to "chicken",
        "chickn" to "chicken",
        "chikn" to "chicken",
        "chkn" to "chicken",
        "chickin" to "chicken",
        "karai" to "karahi",
        "krahai" to "karahi",
        "kadai" to "karahi",
        "kadhai" to "karahi",
        "krhai" to "karahi",
        "nahari" to "nihari",
        "nehhari" to "nihari",
        "nehari" to "nihari",
        "halim" to "haleem",
        "halem" to "haleem",
        "samose" to "samosa",
        "samosay" to "samosa",
        "smosa" to "samosa",
        "samosas" to "samosa",
        "kabab" to "kebab",
        "kebob" to "kebab",
        "kabob" to "kebab",
        "kebabs" to "kebab",
        "kababs" to "kebab",
        "plao" to "pulao",
        "pulo" to "pulao",
        "pilau" to "pulao",
        "pilaf" to "pulao",
        "polao" to "pulao",
        "parata" to "paratha",
        "prantha" to "paratha",
        "pratha" to "paratha",
        "parathas" to "paratha",
        "pakoray" to "pakora",
        "pakoday" to "pakora",
        "pakode" to "pakora",
        "pakoras" to "pakora",
        "shwarma" to "shawarma",
        "shawrma" to "shawarma",
        "shavarma" to "shawarma",
        "noodels" to "noodles",
        "nudles" to "noodles",
        "noodle" to "noodles",
        "sandwitch" to "sandwich",
        "sanwich" to "sandwich",
        "sandwch" to "sandwich",
        "choclate" to "chocolate",
        "chocalate" to "chocolate",
        "chocolat" to "chocolate",
        "spagetti" to "spaghetti",
        "spageti" to "spaghetti",
        "lasagne" to "lasagna",
        "lazagna" to "lasagna",
        "omelet" to "omelette",
        "omlet" to "omelette",
        "omlette" to "omelette",
        "chat" to "chaat",
        "momo" to "momos",
        "dumplings" to "momos",
        "tikka" to "tikka",
        "tika" to "tikka",
        "paner" to "paneer",
        "panir" to "paneer",
        "pastas" to "pasta",
        "psta" to "pasta",
        "passta" to "pasta",
        "cak" to "cake",
        "kake" to "cake",
        "cakes" to "cake",
        "sald" to "salad",
        "slad" to "salad",
        "soop" to "soup",
        "sup" to "soup",
        "taco" to "tacos",
        "stek" to "steak",
        "staek" to "steak",
        "curri" to "curry",
        "cury" to "curry",
        "kari" to "curry",
        "gosht" to "mutton",
        "motton" to "mutton",
        "muton" to "mutton",
        "bef" to "beef",
        "beaf" to "beef",
        "puri" to "puri",
        "poori" to "puri",
        "pooris" to "puri",
        "paani" to "pani",
        "pany" to "pani",
        "pancak" to "pancake",
        "pankake" to "pancake",
        "pancakes" to "pancake",
        "zinger" to "zinger",
        "zingar" to "zinger",
        "macroni" to "macaroni",
        "macrony" to "macaroni",
        "qorma" to "korma",
        "krma" to "korma",
        "chapati" to "roti",
        "daal" to "dal",
        "dhal" to "dal",
        "lentil" to "dal",
        "lusi" to "lassi",
        "lasy" to "lassi",
        "chai" to "chai",
        "chay" to "chai",
        "tea" to "chai",
        "bhel" to "bhel puri",
        "fries" to "fries",
        "frys" to "fries"
    )

    private val vocabulary: List<String> = listOf(
        "biryani", "pizza", "burger", "pasta", "pani", "puri", "chaat", "samosa",
        "karahi", "nihari", "haleem", "pulao", "kebab", "paratha", "pakora", "momos",
        "noodles", "ramen", "sushi", "tacos", "shawarma", "lasagna", "cake", "brownie",
        "cookie", "pancake", "waffle", "salad", "soup", "steak", "chicken", "beef",
        "mutton", "lamb", "fish", "prawn", "shrimp", "paneer", "dal", "curry", "korma",
        "tikka", "masala", "fries", "sandwich", "wrap", "rice", "bread", "naan", "roti",
        "chai", "lassi", "juice", "smoothie", "milkshake", "cream", "garlic", "butter",
        "cheese", "chocolate", "mango", "potato", "tomato", "onion", "egg", "zinger",
        "pepperoni", "margherita", "fajita", "tandoori", "malai", "boti", "seekh",
        "sindhi", "hyderabadi", "karachi", "peshawari", "yakhni", "dahi", "bhel",
        "gulab", "jamun", "jalebi", "kheer", "halwa", "pudding", "falafel", "hummus",
        "spaghetti", "macaroni", "noodle", "quinoa", "vegetable", "vegan", "vegetarian",
        "breakfast", "lunch", "dinner", "dessert", "snack", "healthy", "crispy", "spicy"
    )

    fun resolveQuery(rawQuery: String): ResolvedSearchQuery {
        val original = rawQuery.trim()
        val lower = original.lowercase().replace(Regex("\\s+"), " ")
        if (lower.isEmpty()) {
            return ResolvedSearchQuery(original, "", false, emptyList())
        }

        // Exact phrase synonym check first
        phraseSynonyms[lower]?.let { mapped ->
            return ResolvedSearchQuery(
                original = original,
                effective = mapped,
                didCorrect = mapped != lower,
                searchTerms = listOf(mapped, lower).distinct()
            )
        }

        val tokens = lower.split(" ").filter { it.isNotBlank() }
        val correctedTokens = tokens.map { token -> correctToken(token) }
        val effective = correctedTokens.joinToString(" ").replace(Regex("\\s+"), " ").trim()

        // Re-check phrase synonym after token typo correction (e.g. "gol gapa" -> "pani puri")
        val finalEffective = phraseSynonyms[effective] ?: effective
        val didCorrect = !finalEffective.equals(lower, ignoreCase = true)

        val terms = linkedSetOf(finalEffective)
        if (finalEffective != lower) terms.add(lower)
        // Add helpful broad term for multi-word queries (e.g. "chicken biryani" -> also search "biryani")
        val finalTokens = finalEffective.split(" ").filter { it.length >= 3 }
        if (finalTokens.size >= 2) {
            finalTokens.lastOrNull()?.let { terms.add(it) }
        }
        // Related search expansions
        when {
            finalEffective.contains("pani puri") -> terms.add("chaat")
            finalEffective.contains("golgapp") -> {
                terms.add("pani puri")
                terms.add("chaat")
            }
            finalEffective.contains("biryani") -> terms.add("pulao")
            finalEffective.contains("karahi") -> terms.add("curry")
        }

        return ResolvedSearchQuery(
            original = original,
            effective = finalEffective,
            didCorrect = didCorrect,
            searchTerms = terms.toList()
        )
    }

    private fun correctToken(token: String): String {
        if (token.length <= 2) return token
        wordCorrections[token]?.let { return it }
        if (vocabulary.contains(token)) return token

        // Fuzzy edit distance fallback against culinary vocabulary
        val maxDistance = when {
            token.length <= 4 -> 1
            token.length <= 7 -> 2
            else -> 2
        }
        var bestWord = token
        var bestDist = maxDistance + 1
        for (word in vocabulary) {
            if (abs(word.length - token.length) > maxDistance) continue
            // Require same starting character for short words to avoid false corrections (e.g. "pani" != "paneer")
            if (token.length <= 5 && word.first() != token.first()) continue
            val dist = levenshtein(token, word)
            if (dist < bestDist) {
                bestDist = dist
                bestWord = word
            }
        }
        return if (bestDist <= maxDistance && bestWord != token) bestWord else token
    }

    /**
     * Returns a relevance score (> 0 means match, 0 means no match).
     * Prevents false substring matches like "pani" matching "Spanish" or "pan".
     */
    fun scoreRecipe(
        recipe: Recipe,
        localized: RecipeTranslation,
        resolved: ResolvedSearchQuery
    ): Int {
        val eff = resolved.effective.lowercase()
        val orig = resolved.original.lowercase()
        if (eff.isEmpty()) return 1

        val titleLower = localized.title.lowercase()
        val rawTitleLower = recipe.title.lowercase()
        val catLower = recipe.category.lowercase()
        val cuisineLower = recipe.cuisine.lowercase()
        val descLower = localized.description.lowercase()
        val rawDescLower = recipe.description.lowercase()
        val ingText = (localized.ingredients.map { it.name } + recipe.ingredients.map { it.name })
            .joinToString(" ")
            .lowercase()

        var score = 0

        // 1. Exact/phrase matches in title (highest priority)
        if (titleLower == eff || rawTitleLower == eff || titleLower == orig || rawTitleLower == orig) {
            score += 1000
        }
        if (containsWordOrPrefix(titleLower, eff) || containsWordOrPrefix(rawTitleLower, eff)) {
            score += 650
        } else if (orig != eff && (containsWordOrPrefix(titleLower, orig) || containsWordOrPrefix(rawTitleLower, orig))) {
            score += 600
        }

        // 2. Category / cuisine exact or prefix match
        if (containsWordOrPrefix(catLower, eff) || containsWordOrPrefix(cuisineLower, eff)) {
            score += 320
        }

        // 3. Multi-word token matching (all tokens match in title/category/desc/ingredients)
        val tokens = eff.split(" ").filter { it.length >= 2 }
        if (tokens.isNotEmpty()) {
            val allInTitle = tokens.all { t ->
                containsWordOrPrefix(titleLower, t) || containsWordOrPrefix(rawTitleLower, t)
            }
            if (allInTitle) score += 450

            val titleTokenHits = tokens.count { t ->
                containsWordOrPrefix(titleLower, t) || containsWordOrPrefix(rawTitleLower, t)
            }
            val metaTokenHits = tokens.count { t ->
                containsWordOrPrefix("$catLower $cuisineLower $descLower $rawDescLower $ingText", t)
            }

            if (tokens.size == 1) {
                val t = tokens.first()
                if (titleTokenHits == 0 && metaTokenHits > 0) {
                    // Only allow description/ingredient match on whole-word boundary (fixes "pani" matching "Spanish")
                    if (containsWholeWord(catLower, t) || containsWholeWord(cuisineLower, t)) {
                        score += 240
                    } else if (containsWholeWord(descLower, t) || containsWholeWord(rawDescLower, t)) {
                        score += 110
                    } else if (containsWholeWord(ingText, t)) {
                        score += 80
                    }
                }
            } else {
                // Multi-word query: require ALL tokens to appear somewhere as word/prefix, OR at least strong match on key dish word
                val combined = "$titleLower $rawTitleLower $catLower $cuisineLower $descLower $rawDescLower $ingText"
                if (tokens.all { containsWordOrPrefix(combined, it) }) {
                    score += 220 + (titleTokenHits * 80)
                } else if (titleTokenHits >= 1 && tokens.last().length >= 4 &&
                    containsWholeWord("$titleLower $rawTitleLower", tokens.last())
                ) {
                    // E.g. "sindhi biryani" didn't exist but other biryani exists
                    score += 120
                }
            }
        }

        // 4. Minute exact match (e.g. searching "25")
        if (eff.all { it.isDigit() } && recipe.totalMinutes.toString() == eff) {
            score += 90
        }

        // 5. Fuzzy token match on title words when direct match missed
        if (score == 0 && eff.length >= 4) {
            val titleWords = "$titleLower $rawTitleLower"
                .split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 4 }
            val maxDist = if (eff.length <= 5) 1 else 2
            val queryTokens = eff.split(" ").filter { it.length >= 4 }
            if (queryTokens.all { qt ->
                    titleWords.any { tw ->
                        abs(tw.length - qt.length) <= maxDist &&
                            tw.first() == qt.first() &&
                            levenshtein(tw, qt) <= maxDist
                    }
                } && queryTokens.isNotEmpty()
            ) {
                score += 180
            }
        }

        // 6. Special synonym match for pani puri / golgappe
        if (score == 0 && (eff == "pani puri" || orig.contains("golgapp") || orig.contains("gol gap"))) {
            if (titleLower.contains("pani puri") || titleLower.contains("golgapp") || titleLower.contains("dahi puri") || titleLower.contains("bhel puri")) {
                score += 400
            }
        }

        return score
    }

    private fun containsWholeWord(haystack: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        val pattern = Regex("(?<![a-z0-9])${Regex.escape(needle)}(?![a-z0-9])")
        return pattern.containsMatchIn(haystack)
    }

    private fun containsWordOrPrefix(haystack: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        if (needle.contains(" ")) {
            return haystack.contains(needle)
        }
        val pattern = if (needle.length >= 3) {
            Regex("(?<![a-z0-9])${Regex.escape(needle)}")
        } else {
            Regex("(?<![a-z0-9])${Regex.escape(needle)}(?![a-z0-9])")
        }
        return pattern.containsMatchIn(haystack)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            for (j in 0..b.length) prev[j] = curr[j]
        }
        return prev[b.length]
    }
}

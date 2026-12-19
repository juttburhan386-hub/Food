package com.example.utils

import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.model.Recipe
import com.example.model.RecipeTranslation

object RecipeSharePrintHelper {

    fun shareRecipe(
        context: Context,
        recipe: Recipe,
        localized: RecipeTranslation,
        servings: Int
    ) {
        val ingredientsText = localized.ingredients.joinToString("\n") { ing ->
            val amt = ing.scaledAmount(recipe.servings.toInt().coerceAtLeast(1), servings)
            val qty = listOf(amt, ing.unit).filter { it.isNotBlank() }.joinToString(" ")
            if (qty.isNotBlank()) "• $qty ${ing.name}" else "• ${ing.name}"
        }
        val stepsText = localized.steps.mapIndexed { idx, step -> "${idx + 1}. $step" }.joinToString("\n")
        val body = buildString {
            appendLine(localized.title)
            appendLine()
            appendLine(localized.description)
            appendLine()
            appendLine("Prep: ${recipe.prepMinutes} min | Cook: ${recipe.cookMinutes} min | Difficulty: ${recipe.difficulty} | Serves: $servings")
            appendLine()
            appendLine("Ingredients:")
            appendLine(ingredientsText)
            appendLine()
            appendLine("Instructions:")
            appendLine(stepsText)
            appendLine()
            append("Shared via Recipe Book — Discover, Cook & Enjoy!")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, localized.title)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, "Share Recipe"))
    }

    fun printRecipe(
        context: Context,
        recipe: Recipe,
        localized: RecipeTranslation,
        servings: Int,
        isRtl: Boolean
    ) {
        val dirAttr = if (isRtl) "dir=\"rtl\"" else "dir=\"ltr\""
        val ingredientsHtml = localized.ingredients.joinToString("") { ing ->
            val amt = ing.scaledAmount(recipe.servings.toInt().coerceAtLeast(1), servings)
            val qty = listOf(amt, ing.unit).filter { it.isNotBlank() }.joinToString(" ")
            "<li><strong>${escapeHtml(qty)}</strong> ${escapeHtml(ing.name)}</li>"
        }
        val stepsHtml = localized.steps.joinToString("") { step ->
            "<li>${escapeHtml(step)}</li>"
        }
        val html = """
            <!DOCTYPE html>
            <html $dirAttr>
            <head>
              <meta charset="utf-8"/>
              <style>
                body { font-family: sans-serif; color: #252525; padding: 24px; line-height: 1.5; }
                h1 { color: #E86A33; margin-bottom: 6px; }
                .meta { color: #555; font-size: 14px; margin-bottom: 16px; border-bottom: 1px solid #E2D4C8; padding-bottom: 10px; }
                h2 { color: #263238; margin-top: 20px; margin-bottom: 8px; }
                ul, ol { padding-inline-start: 22px; }
                li { margin-bottom: 6px; }
                .nutrition { background: #FFF9F4; border: 1px solid #E2D4C8; border-radius: 8px; padding: 10px 14px; margin-top: 16px; }
              </style>
            </head>
            <body>
              <h1>${escapeHtml(localized.title)}</h1>
              <p>${escapeHtml(localized.description)}</p>
              <div class="meta">
                Category: ${escapeHtml(recipe.category)} &bull;
                Difficulty: ${escapeHtml(recipe.difficulty)} &bull;
                Prep: ${recipe.prepMinutes} min &bull;
                Cook: ${recipe.cookMinutes} min &bull;
                Serves: $servings
              </div>
              <h2>Ingredients</h2>
              <ul>$ingredientsHtml</ul>
              <h2>Instructions</h2>
              <ol>$stepsHtml</ol>
              <div class="nutrition">
                <strong>Nutrition per serving:</strong>
                ${recipe.calories} kcal &bull; Protein: ${recipe.proteinGrams}g &bull; Carbs: ${recipe.carbsGrams}g &bull; Fat: ${recipe.fatGrams}g
              </div>
            </body>
            </html>
        """.trimIndent()

        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false

            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val jobName = "${localized.title} - Recipe Book"
                val adapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}

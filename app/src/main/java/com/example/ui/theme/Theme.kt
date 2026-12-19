package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaLight,
    onPrimaryContainer = TerracottaDark,
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = Color.White,
    tertiary = GoldenAccent,
    onTertiary = CharcoalText,
    tertiaryContainer = GoldenContainer,
    onTertiaryContainer = CharcoalText,
    background = WarmCreamBackground,
    onBackground = CharcoalText,
    surface = WarmSurface,
    onSurface = CharcoalText,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedText,
    outline = WarmOutline,
    error = ErrorRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A2112),
    onPrimaryContainer = Color(0xFFFFD8C7),
    secondary = Color(0xFF90A4AE),
    onSecondary = Color(0xFF10181C),
    secondaryContainer = SlateContainer,
    onSecondaryContainer = Color(0xFFE0ECEF),
    tertiary = GoldenAccent,
    onTertiary = Color(0xFF251A00),
    tertiaryContainer = Color(0xFF4E3905),
    onTertiaryContainer = GoldenContainer,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMutedText,
    outline = DarkOutline,
    error = Color(0xFFEF5350),
    onError = Color.Black
)

val RecipeBookShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RecipeBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = RecipeBookTypography,
        shapes = RecipeBookShapes,
        content = content
    )
}

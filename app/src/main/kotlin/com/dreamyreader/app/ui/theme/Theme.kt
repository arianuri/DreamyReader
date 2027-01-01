package com.dreamyreader.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dreamyreader.app.data.NovelThemeColors

private val DreamyLightColors = lightColorScheme(
    primary = DreamyPrimaryLight,
    onPrimary = DreamyOnPrimaryLight,
    primaryContainer = DreamyPrimaryContainerLight,
    onPrimaryContainer = DreamyOnPrimaryContainerLight,
    secondary = DreamySecondaryLight,
    onSecondary = DreamyOnSecondaryLight,
    secondaryContainer = DreamySecondaryContainerLight,
    onSecondaryContainer = DreamyOnSecondaryContainerLight,
    tertiary = DreamyTertiaryLight,
    onTertiary = DreamyOnTertiaryLight,
    tertiaryContainer = DreamyTertiaryContainerLight,
    onTertiaryContainer = DreamyOnTertiaryContainerLight,
    background = DreamyBackgroundLight,
    onBackground = DreamyOnSurfaceLight,
    surface = DreamySurfaceLight,
    onSurface = DreamyOnSurfaceLight,
    surfaceVariant = DreamySurfaceContainerHighLight,
    onSurfaceVariant = DreamyOnSurfaceVariantLight,
    surfaceContainerLowest = DreamySurfaceContainerLowestLight,
    surfaceContainerLow = DreamySurfaceContainerLowLight,
    surfaceContainer = DreamySurfaceContainerLight,
    surfaceContainerHigh = DreamySurfaceContainerHighLight,
    surfaceContainerHighest = DreamySurfaceContainerHighestLight,
    outline = DreamyOutlineLight,
    outlineVariant = DreamyOutlineVariantLight,
)

private val DreamyDarkColors = darkColorScheme(
    primary = DreamyPrimaryDark,
    onPrimary = DreamyOnPrimaryDark,
    primaryContainer = DreamyPrimaryContainerDark,
    onPrimaryContainer = DreamyOnPrimaryContainerDark,
    secondary = DreamySecondaryDark,
    onSecondary = DreamyOnSecondaryDark,
    secondaryContainer = DreamySecondaryContainerDark,
    onSecondaryContainer = DreamyOnSecondaryContainerDark,
    tertiary = DreamyTertiaryDark,
    onTertiary = DreamyOnTertiaryDark,
    tertiaryContainer = DreamyTertiaryContainerDark,
    onTertiaryContainer = DreamyOnTertiaryContainerDark,
    background = DreamyBackgroundDark,
    onBackground = DreamyOnSurfaceDark,
    surface = DreamySurfaceDark,
    onSurface = DreamyOnSurfaceDark,
    surfaceVariant = DreamySurfaceContainerHighDark,
    onSurfaceVariant = DreamyOnSurfaceVariantDark,
    surfaceContainerLowest = DreamySurfaceContainerLowestDark,
    surfaceContainerLow = DreamySurfaceContainerLowDark,
    surfaceContainer = DreamySurfaceContainerDark,
    surfaceContainerHigh = DreamySurfaceContainerHighDark,
    surfaceContainerHighest = DreamySurfaceContainerHighestDark,
    outline = DreamyOutlineDark,
    outlineVariant = DreamyOutlineVariantDark,
)

val DreamyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Generates a harmonious Material 3 color scheme accent override from a novel's
 * theme colors returned by Dreamy Translations.
 */
fun ColorScheme.withNovelAccent(accent: NovelThemeColors?, darkTheme: Boolean): ColorScheme {
    if (accent == null) return this
    val rawPrimary = Color(
        red = accent.r.coerceIn(0, 255) / 255f,
        green = accent.g.coerceIn(0, 255) / 255f,
        blue = accent.b.coerceIn(0, 255) / 255f,
    )
    val rawSecondary = Color(
        red = accent.sr.coerceIn(0, 255) / 255f,
        green = accent.sg.coerceIn(0, 255) / 255f,
        blue = accent.sb.coerceIn(0, 255) / 255f,
    )
    return if (darkTheme) {
        val p = lerp(rawPrimary, Color.White, 0.42f)
        val pCont = lerp(rawPrimary, Color.Black, 0.50f)
        val s = lerp(rawSecondary, Color.White, 0.40f)
        copy(
            primary = p,
            onPrimary = if (p.luminance() > 0.45f) Color(0xFF1A1024) else Color.White,
            primaryContainer = pCont,
            onPrimaryContainer = lerp(rawPrimary, Color.White, 0.80f),
            secondary = s,
        )
    } else {
        val p = lerp(rawPrimary, Color(0xFF1C1028), 0.30f)
        val pCont = lerp(rawPrimary, Color.White, 0.82f)
        val s = lerp(rawSecondary, Color(0xFF1C1028), 0.28f)
        copy(
            primary = p,
            onPrimary = if (p.luminance() > 0.5f) Color(0xFF1A1024) else Color.White,
            primaryContainer = pCont,
            onPrimaryContainer = lerp(p, Color.Black, 0.45f),
            secondary = s,
        )
    }
}

@Composable
fun DreamyReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    novelAccent: NovelThemeColors? = null,
    content: @Composable () -> Unit,
) {
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DreamyDarkColors
        else -> DreamyLightColors
    }
    val finalScheme = baseScheme.withNovelAccent(novelAccent, darkTheme)

    MaterialExpressiveTheme(
        colorScheme = finalScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = DreamyShapes,
        typography = Typography,
        content = content,
    )
}

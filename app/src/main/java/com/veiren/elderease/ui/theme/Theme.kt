package com.veiren.elderease.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.AppSettings
import com.veiren.elderease.data.UserPreferencesRepository

private val LightColorScheme = lightColorScheme(
    primary = HighContrastPrimary,
    onPrimary = HighContrastOnPrimary,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = HighContrastSecondary,
    onSecondary = HighContrastOnSecondary,
    background = HighContrastBackground,
    onBackground = HighContrastOnBackground,
    surface = HighContrastBackground,
    onSurface = HighContrastOnSurface,
    surfaceVariant = HighContrastSurface,
    onSurfaceVariant = Color(0xFF3A3A3A),
    error = HighContrastError,
    onError = HighContrastOnError,
)

/** Black background, yellow accents, white text: the strongest contrast for low vision. */
private val HighContrastScheme = darkColorScheme(
    primary = Color(0xFFFFEB3B),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = Color(0xFFFFEB3B),
    secondary = Color(0xFF80FF80),
    onSecondary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color.White,
    error = Color(0xFFFF5252),
    onError = Color.Black,
)

/** Language the current screen should show text in. */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

/** Pick the English or Filipino version of a piece of text for the current language. */
@Composable
fun tr(english: String, filipino: String): String =
    if (LocalAppLanguage.current == AppLanguage.FILIPINO) filipino else english

/** True when high-contrast mode is on, for components that hard-code colours. */
val LocalHighContrast = staticCompositionLocalOf { false }

private const val LARGE_TEXT_SCALE = 1.3f

@Composable
fun ElderEaseTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit
) {
    val colorScheme: ColorScheme = if (settings.highContrast) HighContrastScheme else LightColorScheme
    val density = LocalDensity.current
    val scaledDensity = if (settings.largeText) Density(density.density, density.fontScale * LARGE_TEXT_SCALE) else density

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalAppLanguage provides settings.language,
        LocalHighContrast provides settings.highContrast,
    ) {
        MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
    }
}

/** Theme that follows the saved settings; use this as the root of every screen. */
@Composable
fun ElderEaseAppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val repository = remember { UserPreferencesRepository(context.applicationContext) }
    val settings by repository.getSettings().collectAsState(initial = AppSettings())
    ElderEaseTheme(settings = settings, content = content)
}

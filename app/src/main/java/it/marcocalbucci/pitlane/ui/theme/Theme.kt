package it.marcocalbucci.pitlane.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import it.marcocalbucci.pitlane.domain.model.ThemeMode

// Palette of the glass template (Color.kt): warm paper, coral as the main action, night and sage as
// supports. Dynamic color is off on purpose.
private val LightColors = lightColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF7E6E1),
    onPrimaryContainer = Color(0xFF4A1A10),
    secondary = Night,
    onSecondary = Color(0xFFF6F5EE),
    secondaryContainer = CoralSoft,
    onSecondaryContainer = Color(0xFFA83A24),
    tertiary = Sage,
    onTertiary = Color.White,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Paper2,
    onSurfaceVariant = Ink2,
    surfaceTint = Coral,
    surfaceDim = Color(0xFFDAD9D0),
    surfaceBright = Paper,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = Color(0xFFF6F5EF),
    surfaceContainer = Color(0xFFEDECE4),
    surfaceContainerHigh = Paper2,
    surfaceContainerHighest = Color(0xFFDFDDD3),
    inverseSurface = Night,
    inverseOnSurface = Color(0xFFF1F0EA),
    inversePrimary = CoralLight,
    error = OverdueLight,
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF7B837D),
    outlineVariant = Line,
)

private val DarkColors = darkColorScheme(
    primary = CoralLight,
    onPrimary = Color(0xFF3B120A),
    primaryContainer = Color(0xFF7A2B1B),
    onPrimaryContainer = Color(0xFFFFDAD1),
    secondary = Color(0xFFC7D0C8),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF4A2A22),
    onSecondaryContainer = Color(0xFFF6B8A8),
    tertiary = Color(0xFF9CC4A6),
    onTertiary = Color(0xFF12301C),
    background = NightBackground,
    onBackground = Color(0xFFE6E8E1),
    surface = NightBackground,
    onSurface = Color(0xFFE6E8E1),
    surfaceVariant = Color(0xFF2A332E),
    onSurfaceVariant = Color(0xFFB4BDB6),
    surfaceTint = CoralLight,
    surfaceDim = Color(0xFF111512),
    surfaceBright = Color(0xFF353F39),
    surfaceContainerLowest = Color(0xFF0F1311),
    surfaceContainerLow = Color(0xFF1A201C),
    surfaceContainer = Night,
    surfaceContainerHigh = Color(0xFF262F2A),
    surfaceContainerHighest = Color(0xFF2D3731),
    inverseSurface = Color(0xFFE6E8E1),
    inverseOnSurface = Ink,
    inversePrimary = Coral,
    error = OverdueDark,
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF8A938C),
    outlineVariant = Color(0xFF3A443E),
)

@Composable
fun PitlaneTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val reducedMotion = remember(context) { animationsDisabled(context) }
    CompositionLocalProvider(
        LocalStatusColors provides if (dark) DarkStatusColors else LightStatusColors,
        LocalGlassColors provides if (dark) DarkGlassColors else LightGlassColors,
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = PitlaneTypography,
            content = content,
        )
    }
}

/** Access point for PitLane-specific theme values. */
object PitlaneTheme {
    val statusColors: StatusColors
        @Composable
        @ReadOnlyComposable
        get() = LocalStatusColors.current

    /** Colors of the glass surfaces, the hero card and the screen background. */
    val glass: GlassColors
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassColors.current

    /** True when the system animations are off: see [LocalReducedMotion]. */
    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current
}

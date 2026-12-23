package it.marcocalbucci.pitlane.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Colors of the "glass" look of the template: translucent surfaces with a light edge, the dark
 * hero card and the soft colored glows behind the content. Screens read them through
 * [PitlaneTheme.glass]; there are no color codes outside this file and Color.kt.
 */
@Immutable
data class GlassColors(
    val surfaceStart: Color,
    val surfaceEnd: Color,
    val edge: Color,
    val highlight: Color,
    val shadow: Color,
    val divider: Color,
    val night: Color,
    val onNight: Color,
    val onNightMuted: Color,
    val nightLine: Color,
    val nightGlow: Color,
    val backgroundBase: Color,
    val glowPrimary: Color,
    val glowSage: Color,
    val glowSand: Color,
    /** Graphics accent (brand mark, progress fill). Not for text. */
    val accent: Color,
)

internal val LightGlassColors = GlassColors(
    surfaceStart = Color(0xA8FFFFFF),
    surfaceEnd = Color(0x5EFFFFFF),
    edge = Color(0xC2FFFFFF),
    highlight = Color(0xEBFFFFFF),
    shadow = Color(0x132C362D),
    divider = Color(0x24707C71),
    night = Night,
    onNight = Color(0xFFF6F5EE),
    onNightMuted = Color(0xFFAEB8B0),
    nightLine = Color(0x29EEF0E7),
    nightGlow = Color(0x33C4CFC2),
    backgroundBase = Paper,
    glowPrimary = Color(0x1BDF563B),
    glowSage = Color(0x3396AD97),
    glowSand = Color(0x29CFB78E),
    accent = CoralBright,
)

internal val DarkGlassColors = GlassColors(
    surfaceStart = Color(0x14FFFFFF),
    surfaceEnd = Color(0x0AFFFFFF),
    edge = Color(0x24FFFFFF),
    highlight = Color(0x2EFFFFFF),
    shadow = Color(0x59000000),
    divider = Color(0x1AFFFFFF),
    night = Color(0xFF262F2A),
    onNight = Color(0xFFF6F5EE),
    onNightMuted = Color(0xFFAEB8B0),
    nightLine = Color(0x29EEF0E7),
    nightGlow = Color(0x26C4CFC2),
    backgroundBase = NightBackground,
    glowPrimary = Color(0x1ADF563B),
    glowSage = Color(0x1A96AD97),
    glowSand = Color(0x0FCFB78E),
    accent = CoralBright,
)

val LocalGlassColors = staticCompositionLocalOf { LightGlassColors }

/** True when the system animations are off: movements shrink to 30% and durations halve (skill, section 13). */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** System animation scale at zero (developer option or accessibility "remove animations"). */
internal fun animationsDisabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * Background of a glass screen: the base color with three soft glows (coral, sage, sand), as in the
 * template. It stays still behind the scrolling content.
 */
@Composable
fun Modifier.pitlaneBackground(): Modifier {
    val glass = PitlaneTheme.glass
    return this.drawBehind {
        drawRect(glass.backgroundBase)
        val radius = maxOf(size.width, size.height) * 0.55f
        drawRect(
            Brush.radialGradient(
                colors = listOf(glass.glowPrimary, Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.27f),
                radius = radius,
            ),
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(glass.glowSage, Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.49f),
                radius = radius,
            ),
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(glass.glowSand, Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.83f),
                radius = radius * 0.9f,
            ),
        )
    }
}

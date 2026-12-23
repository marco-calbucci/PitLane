package it.marcocalbucci.pitlane.ui.theme

import androidx.compose.ui.graphics.Color

// Raw palette values. Screens never use these directly: they read MaterialTheme.colorScheme roles,
// PitlaneTheme.statusColors or PitlaneTheme.glass.

// Brand (previous palette, kept untouched: no longer used by the color schemes)
internal val PetrolBlue = Color(0xFF1F5F8B)
internal val PetrolBlueLight = Color(0xFF8CC4EE)
internal val Anthracite = Color(0xFF121212)

// Glass UI palette, taken from the Home template (pitlane_home_glass_background_v4.html)
/** Primary action, light theme: the template coral, a little deeper so white text reaches 4.5:1. */
internal val Coral = Color(0xFFC8442B)

/** The template coral as is: only for graphics (brand mark, progress fill), never for text. */
internal val CoralBright = Color(0xFFDF563B)

/** Primary action on the dark theme. */
internal val CoralLight = Color(0xFFF08A72)
internal val CoralSoft = Color(0xFFF8ECE8)
internal val Paper = Color(0xFFEFEEE8)
internal val Paper2 = Color(0xFFE7E5DC)
internal val Ink = Color(0xFF1D2421)
internal val Ink2 = Color(0xFF5E6862)
internal val Line = Color(0xFFD8D7CE)
internal val CardWhite = Color(0xFFFFFEFA)
internal val Night = Color(0xFF202824)
internal val NightBackground = Color(0xFF151A17)
internal val Sage = Color(0xFF517B5D)

// Status, light theme
internal val OverdueLight = Color(0xFFB3261E)
internal val DueSoonLight = Color(0xFF8A5A00)
internal val DueSoonContainerLight = Color(0xFFFFE08A)
internal val OnTimeLight = Color(0xFF2E7D32)
internal val NotComputableLight = Color(0xFF5F6368)

// Status, dark theme
internal val OverdueDark = Color(0xFFF2B8B5)
internal val DueSoonDark = Color(0xFFFFD06B)
internal val OnTimeDark = Color(0xFF81C995)
internal val NotComputableDark = Color(0xFFBDC1C6)

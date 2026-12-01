package it.marcocalbucci.pitlane.ui.theme

import androidx.compose.ui.graphics.Color

// Raw palette values (ui-ux-v1.md, Passo 4). Screens never use these directly:
// they read MaterialTheme.colorScheme roles or PitlaneTheme.statusColors.

// Brand
internal val PetrolBlue = Color(0xFF1F5F8B)
internal val PetrolBlueLight = Color(0xFF8CC4EE)
internal val Anthracite = Color(0xFF121212)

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

package it.marcocalbucci.pitlane.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Tabular figures: digits keep the same width, so counters and GPS data don't jump.
private const val TABULAR_NUMBERS = "tnum"

private val base = Typography()

/** System font. Display styles are for counters and ride telemetry; nothing below 12 sp. */
val PitlaneTypography = base.copy(
    displayLarge = base.displayLarge.copy(
        fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold,
        fontFeatureSettings = TABULAR_NUMBERS,
    ),
    displayMedium = base.displayMedium.copy(
        fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold,
        fontFeatureSettings = TABULAR_NUMBERS,
    ),
    displaySmall = base.displaySmall.copy(
        fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
        fontFeatureSettings = TABULAR_NUMBERS,
    ),
    titleLarge = base.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp),
    bodyLarge = base.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = base.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = base.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = base.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
)

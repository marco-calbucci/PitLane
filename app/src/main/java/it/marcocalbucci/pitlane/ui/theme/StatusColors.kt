package it.marcocalbucci.pitlane.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Foreground and background color of one status. */
@Immutable
data class StatusTone(val content: Color, val container: Color)

/** Single source of the semantic status colors (maintenance, works, GPS). */
@Immutable
data class StatusColors(
    val overdue: StatusTone,
    val dueSoon: StatusTone,
    val onTime: StatusTone,
    val notComputable: StatusTone,
    val workTodo: StatusTone,
    val workInProgress: StatusTone,
    val workDone: StatusTone,
    val gpsRecording: StatusTone,
    val gpsGood: StatusTone,
    val gpsWeak: StatusTone,
    val gpsAbsent: StatusTone,
)

private fun tone(content: Color, alpha: Float) = StatusTone(content, content.copy(alpha = alpha))

internal val LightStatusColors = StatusColors(
    overdue = tone(OverdueLight, 0.12f),
    dueSoon = StatusTone(DueSoonLight, DueSoonContainerLight),
    onTime = tone(OnTimeLight, 0.12f),
    notComputable = tone(NotComputableLight, 0.12f),
    workTodo = tone(NotComputableLight, 0.12f),
    workInProgress = StatusTone(DueSoonLight, DueSoonContainerLight),
    workDone = tone(OnTimeLight, 0.12f),
    gpsRecording = tone(OverdueLight, 0.12f),
    gpsGood = tone(OnTimeLight, 0.12f),
    gpsWeak = StatusTone(DueSoonLight, DueSoonContainerLight),
    gpsAbsent = tone(NotComputableLight, 0.12f),
)

internal val DarkStatusColors = StatusColors(
    overdue = tone(OverdueDark, 0.16f),
    dueSoon = tone(DueSoonDark, 0.16f),
    onTime = tone(OnTimeDark, 0.16f),
    notComputable = tone(NotComputableDark, 0.16f),
    workTodo = tone(NotComputableDark, 0.16f),
    workInProgress = tone(DueSoonDark, 0.16f),
    workDone = tone(OnTimeDark, 0.16f),
    gpsRecording = tone(OverdueDark, 0.16f),
    gpsGood = tone(OnTimeDark, 0.16f),
    gpsWeak = tone(DueSoonDark, 0.16f),
    gpsAbsent = tone(NotComputableDark, 0.16f),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

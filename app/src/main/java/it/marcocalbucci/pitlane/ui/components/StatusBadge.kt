package it.marcocalbucci.pitlane.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.StatusColors
import it.marcocalbucci.pitlane.ui.theme.StatusTone

/** Every status shown in the app. The UI maps domain states onto these. */
enum class BadgeStatus {
    Overdue, DueSoon, OnTime, NotComputable,
    WorkTodo, WorkInProgress, WorkDone,
    GpsRecording, GpsGood, GpsWeak, GpsAbsent,
}

private enum class MarkerShape { Filled, Triangle, Outlined, Half }

private data class BadgeSpec(
    val tone: StatusTone,
    val shape: MarkerShape,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int? = null,
)

private fun BadgeStatus.spec(c: StatusColors): BadgeSpec = when (this) {
    BadgeStatus.Overdue -> BadgeSpec(c.overdue, MarkerShape.Filled, R.string.status_overdue)
    BadgeStatus.DueSoon -> BadgeSpec(c.dueSoon, MarkerShape.Triangle, R.string.status_due_soon)
    BadgeStatus.OnTime -> BadgeSpec(c.onTime, MarkerShape.Filled, R.string.status_on_time)
    BadgeStatus.NotComputable -> BadgeSpec(
        c.notComputable, MarkerShape.Outlined,
        R.string.status_not_computable, R.string.status_not_computable_desc,
    )
    BadgeStatus.WorkTodo -> BadgeSpec(c.workTodo, MarkerShape.Outlined, R.string.work_todo)
    BadgeStatus.WorkInProgress -> BadgeSpec(c.workInProgress, MarkerShape.Half, R.string.work_in_progress)
    BadgeStatus.WorkDone -> BadgeSpec(c.workDone, MarkerShape.Filled, R.string.work_done)
    BadgeStatus.GpsRecording -> BadgeSpec(
        c.gpsRecording, MarkerShape.Filled,
        R.string.gps_recording, R.string.gps_recording_desc,
    )
    BadgeStatus.GpsGood -> BadgeSpec(c.gpsGood, MarkerShape.Filled, R.string.gps_good)
    BadgeStatus.GpsWeak -> BadgeSpec(c.gpsWeak, MarkerShape.Triangle, R.string.gps_weak)
    BadgeStatus.GpsAbsent -> BadgeSpec(c.gpsAbsent, MarkerShape.Outlined, R.string.gps_absent)
}

/** Status shown as color + shape + text: never color alone. */
@Composable
fun StatusBadge(status: BadgeStatus, modifier: Modifier = Modifier) {
    val spec = status.spec(PitlaneTheme.statusColors)
    val label = stringResource(spec.labelRes)
    val description = spec.descriptionRes?.let { stringResource(it) } ?: label
    val markerAlpha = if (status == BadgeStatus.GpsRecording) blinkingAlpha() else 1f

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(spec.tone.container)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatusMarker(
            shape = spec.shape,
            color = spec.tone.content,
            modifier = Modifier.size(10.dp).alpha(markerAlpha),
        )
        Text(
            text = label,
            color = spec.tone.content,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun blinkingAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "recording")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
        label = "recordingAlpha",
    )
    return alpha
}

@Composable
private fun StatusMarker(shape: MarkerShape, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 1.5.dp.toPx()
        val ringRadius = size.minDimension / 2f - stroke / 2f
        when (shape) {
            MarkerShape.Filled -> drawCircle(color)
            MarkerShape.Outlined -> drawCircle(color, radius = ringRadius, style = Stroke(stroke))
            MarkerShape.Half -> {
                drawCircle(color, radius = ringRadius, style = Stroke(stroke))
                drawArc(color, startAngle = 90f, sweepAngle = 180f, useCenter = true)
            }
            MarkerShape.Triangle -> {
                val path = Path().apply {
                    moveTo(size.width / 2f, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color)
            }
        }
    }
}

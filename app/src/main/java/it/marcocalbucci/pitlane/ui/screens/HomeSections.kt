package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.rules.DueState
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.ui.components.BadgeStatus
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import it.marcocalbucci.pitlane.ui.components.animatedPress
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.counters.HomeWork
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.maintenance.HomeDues
import it.marcocalbucci.pitlane.ui.maintenance.dueLine
import it.marcocalbucci.pitlane.ui.maintenance.toBadge
import it.marcocalbucci.pitlane.ui.rides.RideSummaryFormat
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.StatusTone
import java.time.ZoneId
import java.time.format.TextStyle as JavaTextStyle

/** Small uppercase label with wide tracking, used above titles and for panel headers. */
@Composable
internal fun kickerStyle(): TextStyle =
    MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)

/** A glass section of the Home: kicker, title, a text link to the full section, then [content]. */
@Composable
internal fun HomeSection(
    kicker: String,
    title: String,
    linkText: String,
    onLink: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = kicker.uppercase(),
                        style = kickerStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.semantics { heading() },
                    )
                }
                HomeTextLink(text = linkText, onClick = onLink)
            }
            content()
        }
    }
}

/** Uppercase link: on press the underline grows to full width and the text slides 2 dp. */
@Composable
private fun HomeTextLink(text: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val press by animatedPress(source)
    val pressed by source.collectIsPressedAsState()
    val amplitude = PitlaneMotion.amplitude(PitlaneTheme.reducedMotion)
    val color by animateColorAsState(
        targetValue = if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(PitlaneMotion.PRESS_MS),
        label = "linkColor",
    )
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .hapticClickable(source, onClick, role = Role.Button)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            style = kickerStyle(),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .graphicsLayer { translationX = press * 2.dp.toPx() * amplitude }
                .drawBehind {
                    val width = size.width * (0.35f + 0.65f * press)
                    drawLine(
                        color = color,
                        start = Offset(0f, size.height),
                        end = Offset(width, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                .padding(bottom = 4.dp),
        )
    }
}

@Composable
internal fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
    )
}

// ---------------------------------------------------------------- Manutenzioni

@Composable
private fun toneOf(state: DueState): StatusTone {
    val colors = PitlaneTheme.statusColors
    return when (state) {
        DueState.Overdue -> colors.overdue
        DueState.DueSoon -> colors.dueSoon
        DueState.OnTime -> colors.onTime
        DueState.NotComputable -> colors.notComputable
    }
}

/** The open maintenances: the most urgent one in evidence, the others as compact rows, "Tutto in regola" when none is urgent. */
@Composable
internal fun MaintenancePanel(dues: HomeDues, onOpen: (String) -> Unit) {
    val glass = PitlaneTheme.glass
    val urgent = dues.overdue + dues.dueSoon
    val upcoming = dues.upcoming
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_to_manage).uppercase(),
                style = kickerStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (urgent.isNotEmpty()) {
                val resources = LocalContext.current.resources
                Text(
                    text = resources
                        .getQuantityString(R.plurals.home_interventions_count, urgent.size, urgent.size)
                        .uppercase(),
                    style = kickerStyle(),
                    color = toneOf(urgent.first().overview.state).content,
                )
            }
        }
        HorizontalDivider(color = glass.divider)
        if (urgent.isNotEmpty()) {
            UrgentRow(item = urgent.first(), onOpen = onOpen)
            (urgent.drop(1) + upcoming).forEach { item ->
                HorizontalDivider(color = glass.divider)
                CompactDueRow(item = item, onOpen = onOpen)
            }
        } else {
            upcoming.forEach { item ->
                CompactDueRow(item = item, onOpen = onOpen)
                HorizontalDivider(color = glass.divider)
            }
            AllClearFooter()
        }
    }
}

@Composable
private fun UrgentRow(item: MaintenanceListItem, onOpen: (String) -> Unit) {
    val tone = toneOf(item.overview.state)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = { onOpen(item.entry.id) },
                onClickLabel = stringResource(R.string.maintenance_open_detail),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 72.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tone.content),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = item.entry.maintenance.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            StatusBadge(status = item.overview.state.toBadge())
        }
        Text(
            text = dueLine(item.overview.leading),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = tone.content,
            textAlign = TextAlign.End,
            maxLines = 2,
            modifier = Modifier.widthIn(max = 120.dp),
        )
    }
}

@Composable
private fun CompactDueRow(item: MaintenanceListItem, onOpen: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = { onOpen(item.entry.id) },
                onClickLabel = stringResource(R.string.maintenance_open_detail),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.entry.maintenance.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dueLine(item.overview.leading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StatusBadge(status = item.overview.state.toBadge())
    }
}

@Composable
private fun AllClearFooter() {
    val tone = PitlaneTheme.statusColors.onTime
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(tone.container)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = tone.content,
            modifier = Modifier.size(24.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.empty_all_good),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tone.content,
            )
            Text(
                text = stringResource(R.string.home_all_clear_note),
                style = MaterialTheme.typography.bodySmall,
                color = tone.content,
            )
        }
    }
}

// ---------------------------------------------------------------- Lavori

/** One work in progress: index, state badge, title and, when it has a checklist, percent and an animated progress bar. */
@Composable
internal fun WorkCard(index: Int, item: HomeWork, onOpen: (String) -> Unit) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = { onOpen(item.work.id) },
        onClickLabel = stringResource(R.string.works_open_work),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IndexChip(index)
                    Text(
                        text = stringResource(R.string.home_work_active).uppercase(),
                        style = kickerStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(status = BadgeStatus.WorkInProgress)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = item.work.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.totalItems > 0) {
                    Text(
                        text = stringResource(R.string.home_work_percent, item.percent),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (item.totalItems > 0) {
                WorkProgressBar(
                    fraction = item.doneItems.toFloat() / item.totalItems,
                    description = stringResource(R.string.home_work_progress_cd, item.percent),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.home_work_progress_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.home_work_progress_count, item.doneItems, item.totalItems),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
private fun IndexChip(index: Int) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
            .clip(shape)
            .background(primary.copy(alpha = 0.1f))
            .border(1.dp, primary.copy(alpha = 0.2f), shape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "%02d".format(index),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = primary,
        )
    }
}

/** Progress bar that fills from empty to [fraction] when it appears (350 ms). Drawn in the draw phase only. */
@Composable
private fun WorkProgressBar(fraction: Float, description: String) {
    val reduced = PitlaneTheme.reducedMotion
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val progress by animateFloatAsState(
        targetValue = if (started) fraction else 0f,
        animationSpec = tween(
            durationMillis = PitlaneMotion.duration(PitlaneMotion.PROGRESS_MS, reduced),
            easing = FastOutSlowInEasing,
        ),
        label = "workProgress",
    )
    val track = MaterialTheme.colorScheme.outlineVariant
    val accent = PitlaneTheme.glass.accent
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(track)
            .drawBehind {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.8f))),
                    size = Size(size.width * progress, size.height),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            }
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            },
    )
}

// ---------------------------------------------------------------- Giri

/** One saved ride: date block, start time and duration, distance, and an arrow that slides on press. */
@Composable
internal fun RideEntry(ride: SavedRide, onOpen: (String) -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = currentLocale()
    val source = remember { MutableInteractionSource() }
    val press by animatedPress(source)
    val amplitude = PitlaneMotion.amplitude(PitlaneTheme.reducedMotion)
    val start = remember(ride.startedAt) { ride.startedAt.atZone(zone) }
    val month = start.month.getDisplayName(JavaTextStyle.SHORT, locale).uppercase(locale)
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = { onOpen(ride.id) },
        onClickLabel = stringResource(R.string.rides_open_ride),
        interactionSource = source,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DateBlock(day = start.dayOfMonth, month = month)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_ride_title, RideSummaryFormat.time(ride.startedAt, zone)),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.home_ride_duration,
                        RideSummaryFormat.duration(ride.summary.totalS),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = RideSummaryFormat.distanceKm(ride.summary.distanceM, locale),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Text(
                    text = stringResource(R.string.unit_km),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer { translationX = press * 4.dp.toPx() * amplitude },
            )
        }
    }
}

@Composable
private fun DateBlock(day: Int, month: String) {
    val glass = PitlaneTheme.glass
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(glass.surfaceStart)
            .border(1.dp, glass.edge, shape)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = day.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
        Text(
            text = month,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

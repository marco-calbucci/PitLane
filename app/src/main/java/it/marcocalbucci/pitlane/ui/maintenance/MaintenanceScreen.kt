package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.rules.DueState
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.components.pressScale
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

private const val TAB_TODO = 0
private const val TAB_HISTORY = 1

/** Slide of the tab content (skill, section 9: 250 ms). */
private const val TAB_SLIDE_MS = 250

/**
 * "Manutenzioni" section in the glass style: active moto, heading, the pill with "Da fare" and
 * "Storico", then the content of the chosen tab. The whole page scrolls. "Da fare" lists the open
 * maintenances, most urgent first, then the expandable suspended periodic ones. A row opens the
 * detail ([onOpen] gets the maintenance id). [state] is null while loading. The Storico content
 * ([history]) is a plain column: it scrolls with the page.
 */
@Composable
fun MaintenanceScreen(
    motorcycleName: String,
    state: MaintenanceListState?,
    onOpenSelector: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    history: @Composable () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(TAB_TODO) }
    val reduced = PitlaneTheme.reducedMotion
    val todoCount = state?.open?.size ?: 0
    val todoLabel = if (todoCount > 0) {
        stringResource(R.string.maintenance_tab_todo_count, todoCount)
    } else {
        stringResource(R.string.maintenance_tab_todo)
    }
    val labels = listOf(todoLabel, stringResource(R.string.maintenance_tab_history))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pitlaneBackground(),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            // The bottom space keeps the last rows clear of the floating button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    VehicleRow(name = motorcycleName, onClick = onOpenSelector)
                    PageHeading(
                        kicker = stringResource(R.string.maintenance_page_kicker),
                        title = stringResource(R.string.nav_maintenance),
                        subtitle = stringResource(R.string.maintenance_page_subtitle),
                    )
                }
            }
            item(key = "tabs") {
                SegmentedTabs(labels = labels, selectedIndex = tab, onSelect = { tab = it })
            }
            item(key = "content") {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val ms = PitlaneMotion.duration(TAB_SLIDE_MS, reduced)
                        if (reduced) {
                            fadeIn(tween(ms)) togetherWith fadeOut(tween(ms))
                        } else {
                            // The content slides in the direction of the tab order.
                            val forward = targetState > initialState
                            val enter = slideInHorizontally(tween(ms, easing = FastOutSlowInEasing)) { full ->
                                if (forward) full / 4 else -full / 4
                            } + fadeIn(tween(ms))
                            val exit = slideOutHorizontally(tween(ms, easing = FastOutSlowInEasing)) { full ->
                                if (forward) -full / 4 else full / 4
                            } + fadeOut(tween(ms))
                            (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> snap() })
                        }
                    },
                    label = "maintenanceTab",
                ) { target ->
                    if (target == TAB_HISTORY) {
                        history()
                    } else {
                        TodoTab(state = state, onOpen = onOpen)
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = tab == TAB_TODO,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.92f),
            exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f),
        ) {
            AddFab(onClick = onAdd)
        }
    }
}

// ---------------------------------------------------------------- Intestazione

/** "Moto attiva" and the name of the motorcycle: tap to open the selector. */
@Composable
internal fun VehicleRow(name: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.home_active_moto).uppercase(),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Row(
            modifier = Modifier
                .pitlaneClickable(
                    onClick = onClick,
                    shape = RoundedCornerShape(8.dp),
                    onClickLabel = stringResource(R.string.cd_change_moto),
                )
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Floating "+" button: rounded square (radius 16), coral, with micro-scale and vibration. */
@Composable
internal fun AddFab(
    onClick: () -> Unit,
    label: String = stringResource(R.string.maintenance_add),
) {
    val colors = MaterialTheme.colorScheme
    val glass = PitlaneTheme.glass
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(56.dp)
            .pressScale(source)
            .shadow(elevation = 8.dp, shape = shape, ambientColor = glass.shadow, spotColor = glass.shadow)
            .clip(shape)
            .background(colors.primary)
            .border(1.dp, glass.edge, shape)
            .hapticClickable(source, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = label,
            tint = colors.onPrimary,
            modifier = Modifier.size(24.dp),
        )
    }
}

// ---------------------------------------------------------------- Da fare

@Composable
private fun TodoTab(state: MaintenanceListState?, onOpen: (String) -> Unit) {
    if (state == null) return
    var suspendedExpanded by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (state.open.isEmpty()) {
            GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                EmptyState(
                    title = stringResource(R.string.maintenance_empty_title),
                    message = stringResource(R.string.maintenance_empty_message),
                )
            }
        } else {
            OpenSection(items = state.open, onOpen = onOpen)
        }
        if (state.suspended.isNotEmpty()) {
            SuspendedSection(
                entries = state.suspended,
                expanded = suspendedExpanded,
                onToggle = { suspendedExpanded = !suspendedExpanded },
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun OpenSection(items: List<MaintenanceListItem>, onOpen: (String) -> Unit) {
    val glass = PitlaneTheme.glass
    GlassSection(
        kicker = stringResource(R.string.maintenance_section_planned),
        title = stringResource(R.string.maintenance_section_upcoming),
        count = pluralStringResource(R.plurals.home_interventions_count, items.size, items.size),
    ) {
        Column {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = glass.divider)
                MaintenanceRow(item = item, onClick = { onOpen(item.entry.id) })
            }
        }
        AttentionFooter(items = items)
    }
}

/** What needs attention, in words and icon (never color alone). */
@Composable
private fun AttentionFooter(items: List<MaintenanceListItem>) {
    val colors = PitlaneTheme.statusColors
    val overdue = items.count { it.overview.state == DueState.Overdue }
    val soon = items.count { it.overview.state == DueState.DueSoon }
    val tone = when {
        overdue > 0 -> colors.overdue
        soon > 0 -> colors.dueSoon
        else -> colors.onTime
    }
    val icon = when {
        overdue > 0 -> Icons.Filled.Warning
        soon > 0 -> Icons.Filled.Schedule
        else -> Icons.Filled.CheckCircle
    }
    val text = when {
        overdue > 0 -> pluralStringResource(R.plurals.maintenance_foot_overdue, overdue, overdue)
        soon > 0 -> pluralStringResource(R.plurals.maintenance_foot_due_soon, soon, soon)
        else -> stringResource(R.string.maintenance_foot_all_clear)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tone.container)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tone.content,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = tone.content,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SuspendedSection(
    entries: List<MaintenanceWithDues>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val glass = PitlaneTheme.glass
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SuspendedHeader(count = entries.size, expanded = expanded, onToggle = onToggle)
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(160)),
            ) {
                Column {
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) HorizontalDivider(color = glass.divider)
                        SuspendedRow(entry = entry, onClick = { onOpen(entry.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SuspendedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val description = stringResource(if (expanded) R.string.cd_expanded else R.string.cd_collapsed)
    val reduced = PitlaneTheme.reducedMotion
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(PitlaneMotion.duration(200, reduced), easing = FastOutSlowInEasing),
        label = "suspendedChevron",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(onClick = onToggle, shape = RoundedCornerShape(16.dp))
            .semantics { stateDescription = description }
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.maintenance_suspended_header, count),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
    }
}

@Composable
private fun SuspendedRow(entry: MaintenanceWithDues, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
                onClickLabel = stringResource(R.string.maintenance_open_detail),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 56.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.maintenance.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.maintenance_detail_periodic_suspended),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One open maintenance: a bar in the color of its state, title, leading deadline (target and
 * notice), the state badge, and the distance on the right. Radius 16 inside the glass section.
 */
@Composable
internal fun MaintenanceRow(item: MaintenanceListItem, onClick: () -> Unit) {
    val tone = toneFor(item.overview.state)
    val locale = currentLocale()
    val leading = item.overview.leading
    val description = leading?.let { "${targetText(it.due, locale)} · ${warningText(it.due, locale)}" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
                onClickLabel = stringResource(R.string.maintenance_open_detail),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 72.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tone.content),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.entry.maintenance.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusBadge(status = item.overview.state.toBadge())
        }
        Text(
            text = dueLine(leading),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = tone.content,
            textAlign = TextAlign.End,
            maxLines = 2,
            modifier = Modifier.widthIn(max = 112.dp),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

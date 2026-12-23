package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.animatedPress
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.components.pressScale
import it.marcocalbucci.pitlane.ui.components.staggeredEntrance
import it.marcocalbucci.pitlane.ui.counters.HomeState
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.StaleWarnings
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.moto.motorcycleSummary
import it.marcocalbucci.pitlane.ui.rides.RideSummaryFormat
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

/** Font scale above which the two action buttons stack instead of sitting side by side. */
private const val STACK_FONT_SCALE = 1.3f

/**
 * Home in the glass style of the template: brand and Settings on top, the dark card of the active
 * motorcycle (km, hours, last ride, "Cambia"), the two actions, the "old data" warnings and three
 * glass sections: maintenances, works in progress and latest rides, each with a link to its tab.
 * [state] is null until the first value arrives.
 *
 * "Inizia giro" opens the Giri tab: the GPS start (permissions, odometer switch) lives only there.
 * The sections come in with a short staggered entrance, played once and not again when coming back.
 */
@Composable
fun HomeScreen(
    motorcycle: Motorcycle,
    state: HomeState?,
    today: LocalDate,
    onOpenSelector: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateCounters: () -> Unit,
    onOpenMaintenance: (String) -> Unit,
    onOpenWork: (String) -> Unit = {},
    onOpenRide: (String) -> Unit = {},
    onStartRide: () -> Unit = {},
    onOpenMaintenanceList: () -> Unit = {},
    onOpenWorks: () -> Unit = {},
    onOpenRides: () -> Unit = {},
) {
    val summary = motorcycleSummary(motorcycle)
    // Saved with the navigation state: the entrance is not replayed when the user returns to the Home.
    val entered = rememberSaveable { mutableStateOf(false) }
    val loaded = state != null
    LaunchedEffect(loaded) {
        if (loaded) {
            delay(900)
            entered.value = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pitlaneBackground(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            HomeTopBar(onOpenSettings = onOpenSettings)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (state != null) {
                    Column(
                        modifier = Modifier.staggeredEntrance(0, entered.value),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BikeHeroCard(
                            motorcycle = motorcycle,
                            summary = summary,
                            overview = state.overview,
                            lastRide = state.rides.firstOrNull(),
                            onChangeMoto = onOpenSelector,
                        )
                        HomeActions(onStartRide = onStartRide, onUpdateKm = onUpdateCounters)
                        StaleWarnings(
                            overview = state.overview,
                            usesHours = motorcycle.usesHours,
                            today = today,
                            onClick = onUpdateCounters,
                        )
                    }
                    HomeSection(
                        kicker = stringResource(R.string.home_maintenance_kicker),
                        title = stringResource(R.string.nav_maintenance),
                        linkText = stringResource(R.string.home_maintenance_link),
                        onLink = onOpenMaintenanceList,
                        modifier = Modifier.staggeredEntrance(1, entered.value),
                    ) {
                        MaintenancePanel(dues = state.dues, onOpen = onOpenMaintenance)
                    }
                    HomeSection(
                        kicker = stringResource(R.string.home_works_kicker),
                        title = stringResource(R.string.home_works_title),
                        linkText = stringResource(R.string.home_works_link),
                        onLink = onOpenWorks,
                        modifier = Modifier.staggeredEntrance(2, entered.value),
                    ) {
                        if (state.works.isEmpty()) {
                            EmptyLine(stringResource(R.string.home_works_empty))
                        } else {
                            state.works.forEachIndexed { index, item ->
                                WorkCard(index = index + 1, item = item, onOpen = onOpenWork)
                            }
                        }
                    }
                    HomeSection(
                        kicker = stringResource(R.string.home_rides_kicker),
                        title = stringResource(R.string.home_rides_title),
                        linkText = stringResource(R.string.home_rides_link),
                        onLink = onOpenRides,
                        modifier = Modifier.staggeredEntrance(3, entered.value),
                    ) {
                        if (state.rides.isEmpty()) {
                            EmptyLine(stringResource(R.string.rides_empty_title))
                        } else {
                            state.rides.forEach { ride -> RideEntry(ride = ride, onOpen = onOpenRide) }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Barra in alto

@Composable
private fun HomeTopBar(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Brand()
        RoundIconButton(
            icon = Icons.Filled.Settings,
            contentDescription = stringResource(R.string.cd_open_settings),
            pressRotation = 45f,
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun Brand() {
    val name = stringResource(R.string.app_name)
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = name },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BrandMark(modifier = Modifier.size(24.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("PIT") }
                withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append("LANE") }
            },
            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

/** The template's mark: a coral parallelogram cut by a slanted bar in the background color. */
@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    val accent = PitlaneTheme.glass.accent
    val cut = MaterialTheme.colorScheme.background
    Canvas(modifier = modifier) {
        val shape = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width * 0.72f, size.height)
            lineTo(0f, size.height)
            close()
        }
        clipPath(shape) {
            drawRect(accent)
            val barWidth = 4.dp.toPx()
            val barHeight = size.height * 1.3f
            val left = size.width * 0.43f
            val top = -size.height * 0.13f
            rotate(degrees = 28f, pivot = Offset(left + barWidth / 2f, top + barHeight / 2f)) {
                drawRect(cut, topLeft = Offset(left, top), size = Size(barWidth, barHeight))
            }
        }
    }
}

/** Round 48 dp icon button: micro-scale and vibration on press, and the icon turns by [pressRotation] degrees. */
@Composable
private fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    pressRotation: Float,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val press by animatedPress(source)
    val amplitude = PitlaneMotion.amplitude(PitlaneTheme.reducedMotion)
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressScale(source)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .hapticClickable(source, onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.graphicsLayer { rotationZ = press * pressRotation * amplitude },
        )
    }
}

// ---------------------------------------------------------------- Scheda moto

@Composable
private fun BikeHeroCard(
    motorcycle: Motorcycle,
    summary: String?,
    overview: OdometerOverview,
    lastRide: SavedRide?,
    onChangeMoto: () -> Unit,
) {
    val glass = PitlaneTheme.glass
    val shape = RoundedCornerShape(24.dp)
    val locale = currentLocale()
    val zone = remember { ZoneId.systemDefault() }
    val km = overview.current.km
    val hours = if (motorcycle.usesHours) overview.current.hours else null
    val hoursS = hours?.hoursS
    // The ripple takes its color from the content color: light on the dark card.
    CompositionLocalProvider(LocalContentColor provides glass.onNight) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(glass.night)
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(glass.nightGlow, Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.55f),
                            radius = size.width * 0.6f,
                        ),
                    )
                }
                .padding(16.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActivePill()
                    ChangeMotoButton(onClick = onChangeMoto)
                }
                Spacer(modifier = Modifier.height(24.dp))
                if (summary != null) {
                    Text(
                        text = summary.uppercase(),
                        style = kickerStyle(),
                        color = glass.onNightMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = motorcycle.name,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                    ),
                    color = glass.onNight,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = glass.nightLine)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeroStat(
                        label = stringResource(R.string.home_km_label),
                        value = km?.let { OdometerFormat.formatKm(it.kmM, locale) },
                        unit = stringResource(R.string.unit_km),
                        updated = km?.let {
                            stringResource(R.string.counters_updated, OdometerFormat.formatDate(it.readingDate))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (hours != null && hoursS != null) {
                        HeroStat(
                            label = stringResource(R.string.home_hours_label),
                            value = OdometerFormat.formatHours(hoursS, locale),
                            unit = stringResource(R.string.unit_hours),
                            updated = stringResource(
                                R.string.counters_updated,
                                OdometerFormat.formatDate(hours.readingDate),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_last_ride),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.onNightMuted,
                    )
                    Text(
                        text = lastRide?.let { RideSummaryFormat.date(it.startedAt, zone) } ?: "—",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = glass.onNight,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivePill() {
    val glass = PitlaneTheme.glass
    val shape = RoundedCornerShape(8.dp)
    Text(
        text = stringResource(R.string.home_active_moto).uppercase(),
        style = kickerStyle(),
        color = glass.onNightMuted,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, glass.nightLine, shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** "Cambia": opens the motorcycle selector; the small arrow flips while the button is pressed. */
@Composable
private fun ChangeMotoButton(onClick: () -> Unit) {
    val glass = PitlaneTheme.glass
    val source = remember { MutableInteractionSource() }
    val press by animatedPress(source)
    val amplitude = PitlaneMotion.amplitude(PitlaneTheme.reducedMotion)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .pressScale(source)
            .clip(RoundedCornerShape(8.dp))
            .hapticClickable(
                source = source,
                onClick = onClick,
                onClickLabel = stringResource(R.string.cd_change_moto),
            )
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_change_moto).uppercase(),
            style = kickerStyle(),
            color = glass.onNightMuted,
            maxLines = 1,
            softWrap = false,
        )
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = null,
            tint = glass.onNightMuted,
            modifier = Modifier.graphicsLayer { rotationZ = press * 180f * amplitude },
        )
    }
}

@Composable
private fun HeroStat(
    label: String,
    value: String?,
    unit: String,
    updated: String?,
    modifier: Modifier = Modifier,
) {
    val glass = PitlaneTheme.glass
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label.uppercase(),
            style = kickerStyle(),
            color = glass.onNightMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value == null) {
            Text(
                text = stringResource(R.string.counters_no_readings),
                style = MaterialTheme.typography.bodyMedium,
                color = glass.onNightMuted,
            )
        } else {
            Text(
                text = buildAnnotatedString {
                    append(value)
                    withStyle(
                        SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = glass.onNightMuted),
                    ) { append(" $unit") }
                },
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = glass.onNight,
            )
        }
        if (updated != null) {
            Text(
                text = updated,
                style = MaterialTheme.typography.bodySmall,
                color = glass.onNightMuted,
            )
        }
    }
}

// ---------------------------------------------------------------- Azioni

/** How the icon of an action button moves while the button is pressed. */
private enum class IconMotion { Nudge, Turn }

@Composable
private fun HomeActions(onStartRide: () -> Unit, onUpdateKm: () -> Unit) {
    val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
    val start: @Composable (Modifier) -> Unit = { modifier ->
        HomeActionButton(
            text = stringResource(R.string.ride_start),
            icon = Icons.Filled.PlayArrow,
            emphasized = true,
            iconMotion = IconMotion.Nudge,
            onClick = onStartRide,
            modifier = modifier,
        )
    }
    val update: @Composable (Modifier) -> Unit = { modifier ->
        HomeActionButton(
            text = stringResource(R.string.home_update_km),
            icon = Icons.Filled.Speed,
            emphasized = false,
            iconMotion = IconMotion.Turn,
            onClick = onUpdateKm,
            modifier = modifier,
        )
    }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            start(Modifier.fillMaxWidth())
            update(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            start(Modifier.weight(1f))
            update(Modifier.widthIn(min = 112.dp))
        }
    }
}

/**
 * Action button of the Home (at least 56 dp tall). Pressed: it shrinks to 0.96, the ripple shows, the
 * phone vibrates lightly and the icon moves: it slides right ([IconMotion.Nudge]) or turns ([IconMotion.Turn]).
 */
@Composable
private fun HomeActionButton(
    text: String,
    icon: ImageVector,
    emphasized: Boolean,
    iconMotion: IconMotion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val glass = PitlaneTheme.glass
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    val press by animatedPress(source)
    val amplitude = PitlaneMotion.amplitude(PitlaneTheme.reducedMotion)
    val contentColor = if (emphasized) colors.onPrimary else colors.onSurface
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .heightIn(min = 56.dp)
                .pressScale(source)
                .clip(shape)
                .background(if (emphasized) colors.primary else glass.surfaceStart)
                .border(1.dp, if (emphasized) colors.primary else colors.outlineVariant, shape)
                .hapticClickable(source, onClick, role = Role.Button)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        when (iconMotion) {
                            IconMotion.Nudge -> translationX = press * 4.dp.toPx() * amplitude
                            IconMotion.Turn -> rotationZ = -press * 30f * amplitude
                        }
                    },
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

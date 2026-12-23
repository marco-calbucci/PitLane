package it.marcocalbucci.pitlane.ui.rides

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.maintenance.RoundIconButton
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.works.WorkField
import java.time.ZoneId

/** Height of the map at the top; on short screens it takes at most [HERO_MAX_FRACTION] of them. */
private val HERO_HEIGHT = 360.dp
private const val HERO_MAX_FRACTION = 0.55f

/** Bottom part of the map that dissolves into the background, and how much of it the data covers. */
private val HERO_FADE = 128.dp
private val DATA_OVERLAP = 56.dp

/** Room of the floating buttons under the status bar. */
private val TOP_BUTTONS = 64.dp

/** Font scale above which the three main figures stack instead of sitting side by side. */
private const val STACK_FONT_SCALE = 1.3f

/**
 * Detail of a saved ride (secondary screen: back button, no bottom bar). The map of the track (7n)
 * fades into the data: the distance first, then duration, top speed and elevation, then the minor
 * figures. Below, folder, favorite and notes (a tap changes them) and the deletion. A tap on the map
 * opens it on the whole screen.
 */
@Composable
fun RideDetailScreen(
    state: RideDetailUiState,
    map: RideMapUiState,
    onBack: () -> Unit,
    onEditNotes: () -> Unit,
    onChangeFolder: () -> Unit,
    onChangeFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val content = state as? RideDetailUiState.Content
    val track = (map as? RideMapUiState.Ready)?.track

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Flat base color, without the glows: the fade of the map ends exactly on it.
            .background(PitlaneTheme.glass.backgroundBase),
    ) {
        when (state) {
            RideDetailUiState.Loading -> Unit

            RideDetailUiState.NotFound -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = stringResource(R.string.ride_detail_not_found_title),
                    message = stringResource(R.string.ride_detail_not_found_message),
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is RideDetailUiState.Content -> DetailContent(
                state = state,
                map = map,
                onExpand = { expanded = true },
                onEditNotes = onEditNotes,
                onChangeFolder = onChangeFolder,
                onChangeFavorite = onChangeFavorite,
                onDelete = onDelete,
            )
        }

        // Floating buttons: they stay while the page scrolls.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val buttonBackground = Modifier.background(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                CircleShape,
            )
            RoundIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
                modifier = buttonBackground,
            )
            if (content != null && track != null) {
                RoundIconButton(
                    icon = Icons.Filled.Fullscreen,
                    contentDescription = stringResource(R.string.ride_map_expand),
                    onClick = { expanded = true },
                    modifier = buttonBackground,
                )
            }
        }
    }

    if (expanded && content != null && track != null) {
        RideMapFullScreen(track = track, onClose = { expanded = false }) {
            FullScreenSummary(content.ride)
        }
    }
}

@Composable
private fun DetailContent(
    state: RideDetailUiState.Content,
    map: RideMapUiState,
    onExpand: () -> Unit,
    onEditNotes: () -> Unit,
    onChangeFolder: () -> Unit,
    onChangeFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    val ride = state.ride
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val heroHeight = min(HERO_HEIGHT, maxHeight * HERO_MAX_FRACTION)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            RideMap(
                state = map,
                height = heroHeight,
                shape = RectangleShape,
                topInset = statusBar + TOP_BUTTONS,
                fadeHeight = HERO_FADE,
                onExpand = onExpand,
            )
            // Drawn after the map, so the distance sits on the fade.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = heroHeight - DATA_OVERLAP)
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Headline(ride)
                MainFigures(ride)
                MinorFigures(ride)
                GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        EditableRow(
                            label = stringResource(R.string.ride_detail_folder),
                            value = state.folderName,
                            actionLabel = stringResource(R.string.ride_detail_change),
                            onClick = onChangeFolder,
                        )
                        HorizontalDivider(color = PitlaneTheme.glass.divider)
                        EditableRow(
                            label = stringResource(R.string.ride_detail_favorite),
                            value = state.favoriteName ?: stringResource(R.string.ride_detail_favorite_none),
                            actionLabel = stringResource(R.string.ride_detail_change),
                            onClick = onChangeFavorite,
                        )
                        HorizontalDivider(color = PitlaneTheme.glass.divider)
                        EditableRow(
                            label = stringResource(R.string.ride_detail_notes),
                            value = ride.notes ?: stringResource(R.string.ride_detail_notes_none),
                            actionLabel = stringResource(R.string.ride_detail_edit),
                            onClick = onEditNotes,
                        )
                    }
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ride_detail_delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** First level: when, and how far. */
@Composable
private fun Headline(ride: SavedRide) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = currentLocale()
    Column(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        Text(
            text = stringResource(
                R.string.ride_detail_time_range,
                RideSummaryFormat.date(ride.startedAt, zone),
                RideSummaryFormat.time(ride.startedAt, zone),
                RideSummaryFormat.time(ride.endedAt, zone),
            ),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.ride_value_km,
                RideSummaryFormat.distanceKm(ride.summary.distanceM, locale),
            ),
            style = MaterialTheme.typography.displayMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1).sp,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

/** Second level: the three figures of the ride, in one card. */
@Composable
private fun MainFigures(ride: SavedRide) {
    val locale = currentLocale()
    val summary = ride.summary
    // Average over the moving time (stops excluded); zero when the ride has no moving time.
    val averageMps: Double = if (summary.movingS > 0) summary.distanceM.toDouble() / summary.movingS else 0.0
    val figures = listOf(
        stringResource(R.string.ride_stat_duration) to RideSummaryFormat.duration(summary.totalS),
        stringResource(R.string.ride_stat_max_speed) to stringResource(
            R.string.ride_value_kmh,
            RideSummaryFormat.speedKmh(summary.maxSpeedMps, locale),
        ),
        stringResource(R.string.ride_stat_avg_speed) to stringResource(
            R.string.ride_value_kmh,
            RideSummaryFormat.speedKmh(averageMps, locale),
        ),
        stringResource(R.string.ride_stat_elevation) to stringResource(R.string.ride_value_m, summary.elevationGainM),
    )
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        if (LocalDensity.current.fontScale > STACK_FONT_SCALE) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                figures.forEach { (label, value) -> Figure(label, value) }
            }
        } else {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                figures.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (label, value) -> Figure(label, value, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

/** Third level: small print. */
@Composable
private fun MinorFigures(ride: SavedRide) {
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val moving = stringResource(R.string.ride_detail_moving, RideSummaryFormat.duration(ride.summary.movingS))
        val pointCount = ride.summary.pointCount
        val points = pluralStringResource(R.plurals.ride_detail_points, pointCount, pointCount)
        Text(text = "$moving · $points", style = style, color = color)
        if (ride.odometerReadingId != null) {
            Text(text = stringResource(R.string.ride_detail_reading_added), style = style, color = color)
        }
    }
}

/** A label and its value; the whole row opens the change panel. */
@Composable
private fun EditableRow(label: String, value: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
                onClickLabel = actionLabel,
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WorkField(label = label, value = value, modifier = Modifier.weight(1f))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Under the full screen map: distance and duration. */
@Composable
private fun FullScreenSummary(ride: SavedRide) {
    val locale = currentLocale()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Figure(
            label = stringResource(R.string.ride_row_distance),
            value = stringResource(
                R.string.ride_value_km,
                RideSummaryFormat.distanceKm(ride.summary.distanceM, locale),
            ),
            modifier = Modifier.weight(1f),
        )
        Figure(
            label = stringResource(R.string.ride_stat_duration),
            value = RideSummaryFormat.duration(ride.summary.totalS),
            modifier = Modifier.weight(1f),
        )
    }
}

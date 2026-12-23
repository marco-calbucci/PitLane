package it.marcocalbucci.pitlane.ui.rides

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.maintenance.RoundIconButton
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import kotlinx.coroutines.launch
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

// The only file of the app that uses MapLibre Compose (7n): the style and the camera come from the
// pure logic in RideMapLogic.kt.

private val DEFAULT_HEIGHT = 240.dp
private val DEFAULT_SHAPE = RoundedCornerShape(12.dp)

// White casing under the track (in the accent color of the theme): readable on the tiles and on the grid.
private const val CASING_RGB = 0xFFFFFF

/** How many views the grid covers around the full screen map, which can be moved and zoomed out. */
private const val FULL_SCREEN_GRID_REACH = 4.0

private const val EXPAND_MS = 350
private const val COLLAPSE_MS = 160
private const val COLLAPSED_SCALE = 0.92f

/**
 * Configures the map engine for the whole app. Call once, in `Application.onCreate`, before the first
 * map: the settings cannot change afterwards. The tile cache has a fixed ceiling
 * ([RideMapLogic.CACHE_BYTES]). The User-Agent is not set here: on Android the map engine already
 * sends one that names the app package and version. [appVersionName] is kept for the call site.
 */
@Suppress("UNUSED_PARAMETER")
fun configureRideMapRuntime(appVersionName: String) {
    DefaultMapRuntime.configure {
        maximumCacheSizeBytes = RideMapLogic.CACHE_BYTES
    }
}

/**
 * Preview of the track of a ride: it never pans or zooms (it sits in a scrolling screen), no mass
 * download (tiles only up to [RideMapLogic.TILE_MAX_ZOOM], only for the tiles in view). The
 * attribution of OpenStreetMap is always shown. Without a connection the neutral grid and the track stay.
 *
 * With [fadeHeight] the bottom of the map dissolves into the screen background, so the data below can
 * sit on it. [topInset] is what the buttons cover at the top. With [onExpand] a tap on a drawn track
 * calls it.
 */
@Composable
fun RideMap(
    state: RideMapUiState,
    modifier: Modifier = Modifier,
    height: Dp = DEFAULT_HEIGHT,
    shape: Shape = DEFAULT_SHAPE,
    topInset: Dp = 0.dp,
    fadeHeight: Dp = 0.dp,
    onExpand: (() -> Unit)? = null,
) {
    val frame = modifier
        .fillMaxWidth()
        .height(height)
        .clip(shape)
    when (state) {
        RideMapUiState.Loading -> MapPlaceholder(frame) {}

        RideMapUiState.NoTrack -> MapPlaceholder(frame) {
            Text(
                text = stringResource(R.string.ride_map_no_track),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        is RideMapUiState.Ready -> {
            // The attribution stays above the data that overlaps the fade.
            val attributionBottom = fadeHeight * 0.75f
            Box(modifier = frame) {
                TrackMap(
                    track = state.track,
                    topInset = topInset,
                    bottomInset = attributionBottom,
                    gridReach = 1.0,
                )
                // Sits over the map and takes its touches: the preview never moves, a vertical drag
                // still scrolls the screen and a tap opens the full screen map.
                val source = remember { MutableInteractionSource() }
                val label = stringResource(R.string.ride_map_expand)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (onExpand != null) {
                                Modifier.hapticClickable(source, onExpand, onClickLabel = label)
                            } else {
                                Modifier.hapticClickable(source, {}, enabled = false)
                            },
                        ),
                )
                if (fadeHeight > 0.dp) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(fadeHeight)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, PitlaneTheme.glass.backgroundBase),
                                ),
                            ),
                    )
                }
                Attribution(bottom = attributionBottom)
            }
        }
    }
}

/**
 * The track on the whole screen, with pan and pinch zoom; [summary] stays under the map. It grows in
 * from a slightly smaller size and shrinks out; back and the close button call [onClose].
 */
@Composable
fun RideMapFullScreen(
    track: RideMapTrack,
    onClose: () -> Unit,
    summary: @Composable () -> Unit,
) {
    val reduced = PitlaneTheme.reducedMotion
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(PitlaneMotion.duration(EXPAND_MS, reduced), easing = LinearOutSlowInEasing))
    }
    val close: () -> Unit = {
        scope.launch {
            progress.animateTo(0f, tween(PitlaneMotion.duration(COLLAPSE_MS, reduced), easing = FastOutLinearInEasing))
            onClose()
        }
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = 1f - (1f - COLLAPSED_SCALE) * PitlaneMotion.amplitude(reduced) * (1f - progress.value)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress.value
                },
            color = PitlaneTheme.glass.backgroundBase,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    TrackMap(track = track, topInset = 0.dp, bottomInset = 0.dp, gridReach = FULL_SCREEN_GRID_REACH)
                    RoundIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        onClick = close,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(16.dp)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), CircleShape),
                    )
                    Attribution(bottom = 0.dp)
                }
                summary()
            }
        }
    }
}

@Composable
private fun MapPlaceholder(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun BoxScope.Attribution(bottom: Dp) {
    Text(
        text = stringResource(R.string.ride_map_attribution),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(bottom = bottom)
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** The map itself, filling its parent. The camera fits the track in the part left free by the insets. */
@Composable
private fun TrackMap(track: RideMapTrack, topInset: Dp, bottomInset: Dp, gridReach: Double) {
    val scheme = MaterialTheme.colorScheme
    val colors = RideMapColors(
        backgroundRgb = scheme.surfaceVariant.toArgb(),
        gridRgb = scheme.outlineVariant.toArgb(),
        trackRgb = scheme.primary.toArgb(),
        casingRgb = CASING_RGB,
    )
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value.toDouble()
        val heightDp = maxHeight.value.toDouble()
        val camera = remember(track, widthDp, heightDp, topInset, bottomInset) {
            RideMapLogic.fitCamera(
                bounds = track.bounds,
                widthDp = widthDp,
                heightDp = heightDp,
                topInsetDp = topInset.value.toDouble(),
                bottomInsetDp = bottomInset.value.toDouble(),
            )
        }
        val styleJson = remember(track, camera, widthDp, heightDp, colors, gridReach) {
            RideMapLogic.styleJson(track, camera, widthDp, heightDp, colors, gridReach)
        }
        val mapState = rememberMapState(
            baseStyle = BaseStyle.Json(styleJson),
            initialCameraPosition = CameraPosition(
                center = Position(latitude = camera.lat, longitude = camera.lon),
                zoom = camera.zoom,
            ),
        )
        // No controls of the library: the attribution is drawn by the caller.
        MaplibreMap(state = mapState, overlay = {})
    }
}

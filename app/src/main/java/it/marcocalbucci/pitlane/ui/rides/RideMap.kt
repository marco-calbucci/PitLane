package it.marcocalbucci.pitlane.ui.rides

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

// The only file of the app that uses MapLibre Compose (7n): the style and the camera come from the
// pure logic in RideMapLogic.kt.

private val MAP_HEIGHT = 240.dp
private val MAP_SHAPE = RoundedCornerShape(12.dp)

// Track drawn in red over a white casing: readable on the OpenStreetMap tiles and on the plain grid.
private const val TRACK_RGB = 0xD32F2F
private const val CASING_RGB = 0xFFFFFF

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
 * Preview of the track of a ride: not interactive (it sits in a scrolling screen), no mass download
 * (tiles only up to [RideMapLogic.TILE_MAX_ZOOM], only for the tiles in view). The attribution of
 * OpenStreetMap is always shown on the map. Without a connection the neutral grid and the track stay.
 */
@Composable
fun RideMap(state: RideMapUiState, modifier: Modifier = Modifier) {
    when (state) {
        RideMapUiState.Loading -> MapPlaceholder(modifier) {}

        RideMapUiState.NoTrack -> MapPlaceholder(modifier) {
            Text(
                text = stringResource(R.string.ride_map_no_track),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        is RideMapUiState.Ready -> TrackMap(state.track, modifier)
    }
}

@Composable
private fun MapPlaceholder(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MAP_HEIGHT)
            .clip(MAP_SHAPE)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun TrackMap(track: RideMapTrack, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = RideMapColors(
        backgroundRgb = scheme.surfaceVariant.toArgb(),
        gridRgb = scheme.outlineVariant.toArgb(),
        trackRgb = TRACK_RGB,
        casingRgb = CASING_RGB,
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(MAP_HEIGHT)
            .clip(MAP_SHAPE),
    ) {
        val widthDp = maxWidth.value.toDouble()
        val heightDp = maxHeight.value.toDouble()
        val camera = remember(track, widthDp, heightDp) { RideMapLogic.fitCamera(track.bounds, widthDp, heightDp) }
        val styleJson = remember(track, camera, widthDp, heightDp, colors) {
            RideMapLogic.styleJson(track, camera, widthDp, heightDp, colors)
        }
        val mapState = rememberMapState(
            baseStyle = BaseStyle.Json(styleJson),
            initialCameraPosition = CameraPosition(
                center = Position(latitude = camera.lat, longitude = camera.lon),
                zoom = camera.zoom,
            ),
        )
        MaplibreMap(state = mapState)
        // Sits over the map and takes its touches: the preview never pans or zooms, and a vertical
        // drag over it still scrolls the screen.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { } },
        )
        Text(
            text = stringResource(R.string.ride_map_attribution),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .background(scheme.surface.copy(alpha = 0.8f), RoundedCornerShape(topStart = 8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.RidePoint
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

// Pure logic of the ride map (7n): no Android and no MapLibre dependencies. The map shows a style
// document built here (neutral grid, OpenStreetMap tiles on top of it, the track on top of the tiles),
// so the grid is what stays visible when the tiles cannot be loaded (offline fallback).

data class MapCoordinate(val lat: Double, val lon: Double)

data class MapBounds(val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double)

/** Center and zoom of the map camera. */
data class MapCamera(val lat: Double, val lon: Double, val zoom: Double)

/** The track to draw: at most [RideMapLogic.MAX_TRACK_POINTS] coordinates and their bounds. */
class RideMapTrack(val coordinates: List<MapCoordinate>, val bounds: MapBounds)

/** Colors of the style as 0xRRGGBB values (the alpha is ignored). */
data class RideMapColors(val backgroundRgb: Int, val gridRgb: Int, val trackRgb: Int, val casingRgb: Int)

sealed interface RideMapUiState {
    data object Loading : RideMapUiState

    /** Fewer than 2 distinct points: there is no track to draw. */
    data object NoTrack : RideMapUiState

    data class Ready(val track: RideMapTrack) : RideMapUiState
}

object RideMapLogic {
    /** Cap on the points drawn: enough for the shape of any ride, light for the style document. */
    const val MAX_TRACK_POINTS = 500

    /** Camera zoom range: the map is a preview, never a street-level view. */
    const val MIN_ZOOM = 3.0
    const val MAX_ZOOM = 16.0

    /** No tile is requested above this level: no heavy use of the OpenStreetMap servers. */
    const val TILE_MAX_ZOOM = 16

    /** Fixed ceiling of the tile cache on disk (50 MiB). */
    const val CACHE_BYTES: Long = 50L * 1024 * 1024

    const val TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"

    const val DEFAULT_PADDING_DP = 24.0

    /** MapLibre draws the world 512 dp wide at zoom 0. */
    private const val WORLD_DP_AT_ZOOM_0 = 512.0

    private const val MAX_GRID_LINES = 12
    private const val MAX_MERCATOR_LAT = 85.0

    // The copyright sign as a JSON escape: the file stays plain ASCII.
    private const val ATTRIBUTION_JSON = "\\u00A9 OpenStreetMap contributors"

    private val GRID_STEPS = doubleArrayOf(
        0.0001, 0.0002, 0.0005, 0.001, 0.002, 0.005, 0.01, 0.02, 0.05,
        0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0,
    )

    /**
     * User-Agent sent with every tile request, as the OpenStreetMap tile policy asks: it names the
     * app and its version. Only letters, digits and `._+-` of the version are kept.
     */
    fun userAgent(versionName: String): String {
        val version = versionName.filter { it.isLetterOrDigit() || it in "._+-" }
        return if (version.isEmpty()) "PitLane (Android)" else "PitLane/$version (Android)"
    }

    /**
     * The map state for the [points] of a ride (ordered by `seq`): consecutive equal coordinates are
     * dropped, and a longer track is thinned to [MAX_TRACK_POINTS], keeping the first and the last.
     */
    fun uiStateFor(points: List<RidePoint>): RideMapUiState {
        val coordinates = ArrayList<MapCoordinate>(points.size)
        for (point in points) {
            val coordinate = MapCoordinate(point.lat, point.lon)
            if (coordinates.isEmpty() || coordinates.last() != coordinate) coordinates.add(coordinate)
        }
        if (coordinates.size < 2) return RideMapUiState.NoTrack
        val track = thin(coordinates)
        return RideMapUiState.Ready(RideMapTrack(track, boundsOf(track)))
    }

    internal fun thin(coordinates: List<MapCoordinate>): List<MapCoordinate> {
        if (coordinates.size <= MAX_TRACK_POINTS) return coordinates
        val last = coordinates.size - 1
        return List(MAX_TRACK_POINTS) { i -> coordinates[(i.toLong() * last / (MAX_TRACK_POINTS - 1)).toInt()] }
    }

    internal fun boundsOf(coordinates: List<MapCoordinate>): MapBounds = MapBounds(
        minLat = coordinates.minOf { it.lat },
        maxLat = coordinates.maxOf { it.lat },
        minLon = coordinates.minOf { it.lon },
        maxLon = coordinates.maxOf { it.lon },
    )

    /**
     * Camera that shows all of [bounds] in a view of [widthDp] x [heightDp], with [paddingDp] on every side.
     * [topInsetDp] and [bottomInsetDp] are the parts of the view covered by something else (buttons, the
     * fade over the data): the track is fitted and centered in what is left.
     */
    fun fitCamera(
        bounds: MapBounds,
        widthDp: Double,
        heightDp: Double,
        paddingDp: Double = DEFAULT_PADDING_DP,
        topInsetDp: Double = 0.0,
        bottomInsetDp: Double = 0.0,
    ): MapCamera {
        val width = max(widthDp - 2 * paddingDp, 1.0)
        val height = max(heightDp - topInsetDp - bottomInsetDp - 2 * paddingDp, 1.0)
        val spanX = (bounds.maxLon - bounds.minLon) / 360.0
        val northY = mercatorY(bounds.maxLat)
        val southY = mercatorY(bounds.minLat)
        val spanY = abs(southY - northY)
        val zoomX = if (spanX > 0.0) log2(width / (WORLD_DP_AT_ZOOM_0 * spanX)) else MAX_ZOOM
        val zoomY = if (spanY > 0.0) log2(height / (WORLD_DP_AT_ZOOM_0 * spanY)) else MAX_ZOOM
        val zoom = min(zoomX, zoomY).coerceIn(MIN_ZOOM, MAX_ZOOM)
        // Mercator y grows southwards: a covered bottom moves the camera south, so the track goes up.
        val shiftY = (bottomInsetDp - topInsetDp) / 2.0 / (WORLD_DP_AT_ZOOM_0 * 2.0.pow(zoom))
        return MapCamera(
            lat = latitudeOf((northY + southY) / 2.0 + shiftY),
            lon = (bounds.minLon + bounds.maxLon) / 2.0,
            zoom = zoom,
        )
    }

    /** What the view of [widthDp] x [heightDp] shows when the camera is [camera]. */
    fun visibleBounds(camera: MapCamera, widthDp: Double, heightDp: Double): MapBounds {
        val worldDp = WORLD_DP_AT_ZOOM_0 * 2.0.pow(camera.zoom)
        val halfLon = widthDp / worldDp * 360.0 / 2.0
        val halfY = heightDp / worldDp / 2.0
        val centerY = mercatorY(camera.lat)
        return MapBounds(
            minLat = latitudeOf(centerY + halfY),
            maxLat = latitudeOf(centerY - halfY),
            minLon = camera.lon - halfLon,
            maxLon = camera.lon + halfLon,
        )
    }

    /** Spacing in degrees of the neutral grid: the smallest nice step with at most 12 lines per axis. */
    fun gridStep(visible: MapBounds): Double {
        val span = max(visible.maxLat - visible.minLat, visible.maxLon - visible.minLon)
        return GRID_STEPS.firstOrNull { span / it <= MAX_GRID_LINES } ?: GRID_STEPS.last()
    }

    /** Meridians and parallels (multiples of [gridStep]) covering [visible], each as a 2-point line. */
    fun gridLines(visible: MapBounds, step: Double = gridStep(visible)): List<List<MapCoordinate>> {
        val south = (visible.minLat - step).coerceAtLeast(-MAX_MERCATOR_LAT)
        val north = (visible.maxLat + step).coerceAtMost(MAX_MERCATOR_LAT)
        val west = (visible.minLon - step).coerceAtLeast(-180.0)
        val east = (visible.maxLon + step).coerceAtMost(180.0)
        val lines = ArrayList<List<MapCoordinate>>()
        for (k in floor(visible.minLon / step).toLong()..ceil(visible.maxLon / step).toLong()) {
            val lon = (k * step).coerceIn(-180.0, 180.0)
            lines.add(listOf(MapCoordinate(south, lon), MapCoordinate(north, lon)))
        }
        for (k in floor(visible.minLat / step).toLong()..ceil(visible.maxLat / step).toLong()) {
            val lat = (k * step).coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
            lines.add(listOf(MapCoordinate(lat, west), MapCoordinate(lat, east)))
        }
        return lines
    }

    /**
     * The MapLibre style document (JSON text), layers from bottom to top: background, grid, OpenStreetMap
     * tiles (up to [TILE_MAX_ZOOM]), white casing and colored line of the track. Numbers are written
     * with `Locale.ROOT`, so the document is the same in every language.
     *
     * [gridReach] is how many views wide and tall the grid extends around the camera (1 for a still
     * preview, more for a map that can be moved); the spacing is always the one of a single view.
     */
    fun styleJson(
        track: RideMapTrack,
        camera: MapCamera,
        widthDp: Double,
        heightDp: Double,
        colors: RideMapColors,
        gridReach: Double = 1.0,
    ): String {
        val grid = gridLines(
            visible = visibleBounds(camera, widthDp * gridReach, heightDp * gridReach),
            step = gridStep(visibleBounds(camera, widthDp, heightDp)),
        )
        return buildString {
            append("{\"version\":8,\"name\":\"pitlane-ride\",\"sources\":{")
            append("\"osm\":{\"type\":\"raster\",\"tiles\":[\"").append(TILE_URL).append("\"],")
            append("\"tileSize\":256,\"minzoom\":0,\"maxzoom\":").append(TILE_MAX_ZOOM)
            append(",\"attribution\":\"").append(ATTRIBUTION_JSON).append("\"},")
            append("\"grid\":{\"type\":\"geojson\",\"data\":{\"type\":\"Feature\",\"properties\":{},")
            append("\"geometry\":{\"type\":\"MultiLineString\",\"coordinates\":[")
            grid.forEachIndexed { index, line ->
                if (index > 0) append(',')
                appendCoordinates(line)
            }
            append("]}}},")
            append("\"track\":{\"type\":\"geojson\",\"data\":{\"type\":\"Feature\",\"properties\":{},")
            append("\"geometry\":{\"type\":\"LineString\",\"coordinates\":")
            appendCoordinates(track.coordinates)
            append("}}}},")
            append("\"layers\":[")
            append("{\"id\":\"bg\",\"type\":\"background\",\"paint\":{\"background-color\":\"")
            append(hex(colors.backgroundRgb)).append("\"}},")
            append("{\"id\":\"grid\",\"type\":\"line\",\"source\":\"grid\",\"paint\":{\"line-color\":\"")
            append(hex(colors.gridRgb)).append("\",\"line-width\":1}},")
            append("{\"id\":\"osm\",\"type\":\"raster\",\"source\":\"osm\"},")
            appendTrackLayer("track-casing", colors.casingRgb, 7)
            append(',')
            appendTrackLayer("track", colors.trackRgb, 4)
            append("]}")
        }
    }

    private fun StringBuilder.appendTrackLayer(id: String, rgb: Int, width: Int) {
        append("{\"id\":\"").append(id).append("\",\"type\":\"line\",\"source\":\"track\",")
        append("\"layout\":{\"line-cap\":\"round\",\"line-join\":\"round\"},")
        append("\"paint\":{\"line-color\":\"").append(hex(rgb)).append("\",\"line-width\":").append(width).append("}}")
    }

    /** GeoJSON positions are `[longitude,latitude]`. */
    private fun StringBuilder.appendCoordinates(coordinates: List<MapCoordinate>) {
        append('[')
        coordinates.forEachIndexed { index, c ->
            if (index > 0) append(',')
            append('[').append(number(c.lon)).append(',').append(number(c.lat)).append(']')
        }
        append(']')
    }

    private fun number(value: Double): String = String.format(Locale.ROOT, "%.6f", value)

    private fun hex(rgb: Int): String = String.format(Locale.ROOT, "#%06X", rgb and 0xFFFFFF)

    /** Web Mercator y of a latitude, 0 at the top of the world and 1 at the bottom. */
    internal fun mercatorY(lat: Double): Double {
        val s = sin(Math.toRadians(lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)))
        return 0.5 - ln((1 + s) / (1 - s)) / (4 * PI)
    }

    internal fun latitudeOf(mercatorY: Double): Double =
        Math.toDegrees(atan(sinh(PI * (1 - 2 * mercatorY))))
}

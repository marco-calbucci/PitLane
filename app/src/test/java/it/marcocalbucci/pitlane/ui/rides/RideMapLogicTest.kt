package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.RidePoint
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RideMapLogicTest {

    private fun point(seq: Int, lat: Double, lon: Double) = RidePoint(
        seq = seq,
        tMs = seq * 1_000L,
        lat = lat,
        lon = lon,
        altitudeM = null,
        speedMps = null,
        accuracyM = null,
    )

    private fun ready(state: RideMapUiState): RideMapTrack {
        assertTrue("expected Ready but was $state", state is RideMapUiState.Ready)
        return (state as RideMapUiState.Ready).track
    }

    private val colors = RideMapColors(backgroundRgb = 0xECEFF1, gridRgb = 0xCFD8DC, trackRgb = 0xD32F2F, casingRgb = 0xFFFFFF)

    // --- track ---

    @Test
    fun `no points or one point or the same point repeated have no track`() {
        assertEquals(RideMapUiState.NoTrack, RideMapLogic.uiStateFor(emptyList()))
        assertEquals(RideMapUiState.NoTrack, RideMapLogic.uiStateFor(listOf(point(0, 44.0, 12.0))))
        assertEquals(
            RideMapUiState.NoTrack,
            RideMapLogic.uiStateFor(listOf(point(0, 44.0, 12.0), point(1, 44.0, 12.0), point(2, 44.0, 12.0))),
        )
    }

    @Test
    fun `consecutive equal coordinates are dropped and the order is kept`() {
        val track = ready(
            RideMapLogic.uiStateFor(
                listOf(point(0, 44.0, 12.0), point(1, 44.0, 12.0), point(2, 44.1, 12.1), point(3, 44.0, 12.0)),
            ),
        )
        assertEquals(
            listOf(MapCoordinate(44.0, 12.0), MapCoordinate(44.1, 12.1), MapCoordinate(44.0, 12.0)),
            track.coordinates,
        )
    }

    @Test
    fun `a long track is thinned keeping the first and the last point`() {
        val points = List(2_000) { i -> point(i, 44.0 + i * 0.0001, 12.0 + i * 0.0001) }
        val track = ready(RideMapLogic.uiStateFor(points))
        assertEquals(RideMapLogic.MAX_TRACK_POINTS, track.coordinates.size)
        assertEquals(MapCoordinate(44.0, 12.0), track.coordinates.first())
        assertEquals(MapCoordinate(points.last().lat, points.last().lon), track.coordinates.last())
    }

    @Test
    fun `a track within the cap is kept whole`() {
        val points = List(RideMapLogic.MAX_TRACK_POINTS) { i -> point(i, 44.0 + i * 0.0001, 12.0) }
        assertEquals(RideMapLogic.MAX_TRACK_POINTS, ready(RideMapLogic.uiStateFor(points)).coordinates.size)
    }

    @Test
    fun `bounds hold every coordinate`() {
        val track = ready(
            RideMapLogic.uiStateFor(listOf(point(0, 44.0, 12.5), point(1, 44.3, 12.1), point(2, 43.9, 12.9))),
        )
        assertEquals(MapBounds(minLat = 43.9, maxLat = 44.3, minLon = 12.1, maxLon = 12.9), track.bounds)
    }

    // --- camera ---

    @Test
    fun `camera is centered inside the bounds and shows them`() {
        val bounds = MapBounds(minLat = 43.9, maxLat = 44.3, minLon = 12.1, maxLon = 12.9)
        val camera = RideMapLogic.fitCamera(bounds, widthDp = 360.0, heightDp = 240.0)
        assertTrue(camera.lat in bounds.minLat..bounds.maxLat)
        assertEquals(12.5, camera.lon, 1e-9)
        val visible = RideMapLogic.visibleBounds(camera, 360.0, 240.0)
        assertTrue(visible.minLat <= bounds.minLat && visible.maxLat >= bounds.maxLat)
        assertTrue(visible.minLon <= bounds.minLon && visible.maxLon >= bounds.maxLon)
    }

    @Test
    fun `a tiny track is capped at the maximum zoom`() {
        val bounds = MapBounds(minLat = 44.00000, maxLat = 44.00001, minLon = 12.00000, maxLon = 12.00001)
        assertEquals(RideMapLogic.MAX_ZOOM, RideMapLogic.fitCamera(bounds, 360.0, 240.0).zoom, 0.0)
    }

    @Test
    fun `a track as long as Italy gets a low zoom inside the range`() {
        val bounds = MapBounds(minLat = 36.0, maxLat = 47.0, minLon = 6.0, maxLon = 19.0)
        val zoom = RideMapLogic.fitCamera(bounds, 360.0, 240.0).zoom
        assertTrue("zoom $zoom", zoom >= RideMapLogic.MIN_ZOOM && zoom < 4.0)
    }

    @Test
    fun `a world-sized track is capped at the minimum zoom`() {
        val bounds = MapBounds(minLat = -60.0, maxLat = 60.0, minLon = -170.0, maxLon = 170.0)
        assertEquals(RideMapLogic.MIN_ZOOM, RideMapLogic.fitCamera(bounds, 360.0, 240.0).zoom, 0.0)
    }

    @Test
    fun `a covered bottom moves the track up and keeps it in the free area`() {
        val bounds = MapBounds(minLat = 43.9, maxLat = 44.3, minLon = 12.1, maxLon = 12.9)
        val plain = RideMapLogic.fitCamera(bounds, widthDp = 360.0, heightDp = 360.0)
        val covered = RideMapLogic.fitCamera(bounds, widthDp = 360.0, heightDp = 360.0, bottomInsetDp = 96.0)
        assertTrue(covered.lat < plain.lat)
        assertTrue(covered.zoom <= plain.zoom)
        val visible = RideMapLogic.visibleBounds(covered, 360.0, 360.0)
        val freeBottomY = RideMapLogic.mercatorY(visible.minLat) -
            (RideMapLogic.mercatorY(visible.minLat) - RideMapLogic.mercatorY(visible.maxLat)) * 96.0 / 360.0
        assertTrue(RideMapLogic.mercatorY(bounds.minLat) <= freeBottomY)
        assertTrue(visible.maxLat >= bounds.maxLat)
    }

    // --- grid ---

    @Test
    fun `a longer reach adds grid lines with the same spacing`() {
        val track = ready(RideMapLogic.uiStateFor(listOf(point(0, 44.0, 12.0), point(1, 44.05, 12.07))))
        val camera = RideMapLogic.fitCamera(track.bounds, 360.0, 600.0)
        val still = RideMapLogic.styleJson(track, camera, 360.0, 600.0, colors)
        val movable = RideMapLogic.styleJson(track, camera, 360.0, 600.0, colors, gridReach = 4.0)
        assertTrue(movable.length > still.length)
        val visible = RideMapLogic.visibleBounds(camera, 360.0, 600.0)
        val wide = RideMapLogic.visibleBounds(camera, 1_440.0, 2_400.0)
        val step = RideMapLogic.gridStep(visible)
        assertTrue(RideMapLogic.gridLines(wide, step).size > RideMapLogic.gridLines(visible).size)
    }

    @Test
    fun `the grid has few lines at every zoom and they cover the view`() {
        for (zoom in listOf(3.0, 6.0, 10.0, 13.0, 16.0)) {
            val camera = MapCamera(lat = 44.0, lon = 12.0, zoom = zoom)
            val visible = RideMapLogic.visibleBounds(camera, 360.0, 240.0)
            val lines = RideMapLogic.gridLines(visible)
            assertTrue("zoom $zoom: ${lines.size} lines", lines.size in 2..32)
            assertTrue(lines.all { it.size == 2 })
            val meridians = lines.filter { it[0].lon == it[1].lon }
            val parallels = lines.filter { it[0].lat == it[1].lat }
            assertEquals(lines.size, meridians.size + parallels.size)
            assertTrue("zoom $zoom: no meridian inside the view", meridians.any { it[0].lon in visible.minLon..visible.maxLon })
            assertTrue("zoom $zoom: no parallel inside the view", parallels.any { it[0].lat in visible.minLat..visible.maxLat })
        }
    }

    @Test
    fun `the grid step grows with the area shown`() {
        val small = MapBounds(minLat = 44.0, maxLat = 44.01, minLon = 12.0, maxLon = 12.01)
        val large = MapBounds(minLat = 40.0, maxLat = 46.0, minLon = 8.0, maxLon = 16.0)
        assertTrue(RideMapLogic.gridStep(small) < RideMapLogic.gridStep(large))
    }

    // --- style document ---

    private fun sampleStyle(): String {
        val track = ready(RideMapLogic.uiStateFor(listOf(point(0, 44.0, 12.0), point(1, 44.05, 12.07))))
        val camera = RideMapLogic.fitCamera(track.bounds, 360.0, 240.0)
        return RideMapLogic.styleJson(track, camera, 360.0, 240.0, colors)
    }

    @Test
    fun `style has the tile source with the attribution and the zoom limit`() {
        val json = sampleStyle()
        assertTrue(json.contains("\"tiles\":[\"https://tile.openstreetmap.org/{z}/{x}/{y}.png\"]"))
        assertTrue(json.contains("\"maxzoom\":${RideMapLogic.TILE_MAX_ZOOM}"))
        assertTrue(json.contains("\"attribution\":\"\\u00A9 OpenStreetMap contributors\""))
    }

    @Test
    fun `style layers go grid then tiles then track`() {
        val json = sampleStyle()
        val order = listOf("\"id\":\"bg\"", "\"id\":\"grid\"", "\"id\":\"osm\"", "\"id\":\"track-casing\"", "\"id\":\"track\"")
            .map { json.indexOf(it) }
        assertTrue("a layer is missing: $order", order.all { it >= 0 })
        assertEquals(order.sorted(), order)
    }

    @Test
    fun `style writes the colors and the track as longitude then latitude`() {
        val json = sampleStyle()
        assertTrue(json.contains("\"background-color\":\"#ECEFF1\""))
        assertTrue(json.contains("\"line-color\":\"#D32F2F\""))
        assertTrue(json.contains("[[12.000000,44.000000],[12.070000,44.050000]]"))
    }

    @Test
    fun `style is the same in every language and has balanced brackets`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            val english = sampleStyle()
            Locale.setDefault(Locale.ITALY)
            val italian = sampleStyle()
            assertEquals(english, italian)
            assertEquals(english.count { it == '{' }, english.count { it == '}' })
            assertEquals(english.count { it == '[' }, english.count { it == ']' })
            assertTrue(!english.contains("12,0"))
        } finally {
            Locale.setDefault(before)
        }
    }

    // --- tile policy ---

    @Test
    fun `user agent names the app and its version`() {
        assertEquals("PitLane/0.1.0 (Android)", RideMapLogic.userAgent("0.1.0"))
        assertEquals("PitLane/0.1.0-debug (Android)", RideMapLogic.userAgent(" 0.1.0-debug "))
        assertEquals("PitLane (Android)", RideMapLogic.userAgent(""))
        assertNotEquals("PitLane/1 2 (Android)", RideMapLogic.userAgent("1 2"))
    }

    @Test
    fun `cache has a fixed ceiling of 50 MiB and tiles are served over https`() {
        assertEquals(52_428_800L, RideMapLogic.CACHE_BYTES)
        assertTrue(RideMapLogic.TILE_URL.startsWith("https://"))
        assertTrue(RideMapLogic.TILE_MAX_ZOOM <= 16)
    }
}

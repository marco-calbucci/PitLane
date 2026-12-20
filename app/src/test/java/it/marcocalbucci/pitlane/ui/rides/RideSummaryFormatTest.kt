package it.marcocalbucci.pitlane.ui.rides

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class RideSummaryFormatTest {

    private val italy = Locale.ITALY

    @Test
    fun distanceHasOneDecimalRoundedHalfUp() {
        assertEquals("0,0", RideSummaryFormat.distanceKm(0, italy))
        assertEquals("12,3", RideSummaryFormat.distanceKm(12_345, italy))
        assertEquals("1,0", RideSummaryFormat.distanceKm(950, italy))
        assertEquals("12,1", RideSummaryFormat.distanceKm(12_050, italy))
    }

    @Test
    fun distanceUsesTheGroupingOfTheLocale() {
        assertEquals("1.234,5", RideSummaryFormat.distanceKm(1_234_500, italy))
        assertEquals("1,234.5", RideSummaryFormat.distanceKm(1_234_500, Locale.US))
    }

    @Test
    fun speedConvertsMetersPerSecondToKmPerHour() {
        assertEquals("108,0", RideSummaryFormat.speedKmh(30.0, italy))
        assertEquals("0,0", RideSummaryFormat.speedKmh(0.0, italy))
        assertEquals("36,0", RideSummaryFormat.speedKmh(10.0, italy))
    }

    @Test
    fun durationIsHoursMinutesSeconds() {
        assertEquals("0:00:00", RideSummaryFormat.duration(0))
        assertEquals("0:30:00", RideSummaryFormat.duration(1_800))
        assertEquals("1:02:05", RideSummaryFormat.duration(3_725))
        assertEquals("12:00:01", RideSummaryFormat.duration(43_201))
    }

    @Test
    fun timeAndDateFollowTheZone() {
        val instant = Instant.parse("2026-12-20T23:30:00Z")
        val rome = ZoneId.of("Europe/Rome")

        assertEquals("00:30", RideSummaryFormat.time(instant, rome))
        assertEquals("21-12-2026", RideSummaryFormat.date(instant, rome))
        assertEquals("23:30", RideSummaryFormat.time(instant, ZoneId.of("UTC")))
        assertEquals("20-12-2026", RideSummaryFormat.date(instant, ZoneId.of("UTC")))
    }
}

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

    @Test
    fun distanceRoundsHalfUpAtTheTenthOfAKilometer() {
        assertEquals("12,0", RideSummaryFormat.distanceKm(12_049, italy))
        assertEquals("0,0", RideSummaryFormat.distanceKm(49, italy))
        assertEquals("0,1", RideSummaryFormat.distanceKm(50, italy))
    }

    @Test
    fun speedKeepsOneDecimal() {
        assertEquals("3,6", RideSummaryFormat.speedKmh(1.0, italy))
        assertEquals("100,0", RideSummaryFormat.speedKmh(27.7778, italy))
        assertEquals("3.6", RideSummaryFormat.speedKmh(1.0, Locale.US))
    }

    @Test
    fun durationRollsOverAtMinutesAndHoursWithoutLeadingZeroOnHours() {
        assertEquals("0:00:59", RideSummaryFormat.duration(59))
        assertEquals("0:01:00", RideSummaryFormat.duration(60))
        assertEquals("1:00:00", RideSummaryFormat.duration(3_600))
        assertEquals("100:00:00", RideSummaryFormat.duration(360_000))
    }

    @Test
    fun timeAndDateFollowDaylightSavingTime() {
        val summer = Instant.parse("2026-10-12T10:15:00Z")
        val winter = Instant.parse("2026-11-12T10:15:00Z")
        val rome = ZoneId.of("Europe/Rome")

        assertEquals("12:15", RideSummaryFormat.time(summer, rome))
        assertEquals("11:15", RideSummaryFormat.time(winter, rome))
        assertEquals("12-10-2026", RideSummaryFormat.date(summer, rome))
        assertEquals("12-11-2026", RideSummaryFormat.date(winter, rome))
    }
}

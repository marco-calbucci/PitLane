package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StaleDataCheckTest {
    private val today = TEST_TODAY // 01-12-2026

    private fun check(
        current: CurrentReadings,
        usesHours: Boolean = true,
        thresholdDays: Long = StaleDataCheck.DEFAULT_THRESHOLD_DAYS,
    ) = StaleDataCheck.evaluate(current, usesHours, today, thresholdDays)

    @Test
    fun noReadingsIsAnEmptyStateNotAnOldOne() {
        assertEquals(StaleFlags.None, check(CurrentReadings.Empty, usesHours = true))
        assertEquals(StaleFlags.None, check(CurrentReadings.Empty, usesHours = false))
    }

    @Test
    fun missingHoursReadingIsNotOldEvenIfKmAreOld() {
        val current = CurrentReadings.from(listOf(testReading("a", today.minusDays(100), 5_000_000L)))
        val flags = check(current, usesHours = true)
        assertTrue(flags.km)
        assertFalse(flags.hours)
    }

    @Test
    fun exactlyThirtyDaysIsNotOld() {
        val current = CurrentReadings.from(
            listOf(testReading("a", today.minusDays(30), 5_000_000L, hoursS = 36_000L)),
        )
        assertEquals(StaleFlags.None, check(current))
    }

    @Test
    fun thirtyOneDaysIsOld() {
        val current = CurrentReadings.from(
            listOf(testReading("a", today.minusDays(31), 5_000_000L, hoursS = 36_000L)),
        )
        assertEquals(StaleFlags(km = true, hours = true), check(current))
    }

    @Test
    fun kmAndHoursAreJudgedEachByTheirOwnDate() {
        val kmRecentHoursOld = CurrentReadings.from(
            listOf(
                testReading("a", today.minusDays(40), 1_000_000L, hoursS = 36_000L),
                testReading("b", today.minusDays(2), 1_100_000L),
            ),
        )
        assertEquals(StaleFlags(km = false, hours = true), check(kmRecentHoursOld))
    }

    @Test
    fun oneRecentReadingWithBothValuesMakesBothRecent() {
        val current = CurrentReadings.from(
            listOf(testReading("a", today.minusDays(2), 1_000_000L, hoursS = 36_000L)),
        )
        assertEquals(StaleFlags.None, check(current))
    }

    @Test
    fun hoursAreNeverOldForAMotorcycleThatDoesNotUseThem() {
        val current = CurrentReadings.from(
            listOf(testReading("a", today.minusDays(90), 5_000_000L, hoursS = 36_000L)),
        )
        assertEquals(StaleFlags(km = true, hours = false), check(current, usesHours = false))
    }

    @Test
    fun todayAndFutureDatesAreNotOld() {
        assertEquals(
            StaleFlags.None,
            check(CurrentReadings.from(listOf(testReading("a", today, 5_000_000L)))),
        )
        assertEquals(
            StaleFlags.None,
            check(CurrentReadings.from(listOf(testReading("a", today.plusDays(5), 5_000_000L)))),
        )
    }

    @Test
    fun thresholdCanBeChanged() {
        val current = CurrentReadings.from(listOf(testReading("a", today.minusDays(8), 5_000_000L)))
        assertTrue(check(current, thresholdDays = 7).km)
        assertFalse(check(current, thresholdDays = 8).km)
    }

    @Test
    fun anyIsTrueWhenAtLeastOneIsOld() {
        assertTrue(StaleFlags(km = false, hours = true).any)
        assertTrue(StaleFlags(km = true, hours = false).any)
        assertFalse(StaleFlags.None.any)
    }
}

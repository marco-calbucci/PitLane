package it.marcocalbucci.pitlane.domain.model

import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testReading
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tests of [CurrentReadings.from] and of the official order of the readings. */
class CurrentReadingTest {
    private val today = LocalDate.of(2026, 12, 1)

    @Test
    fun noReadingsGivesTheEmptyState() {
        val current = CurrentReadings.from(emptyList())
        assertNull(current.km)
        assertNull(current.hours)
        assertEquals(CurrentReadings.Empty, current)
    }

    @Test
    fun currentKmIsTheReadingWithTheLatestDate() {
        val current = CurrentReadings.from(
            listOf(
                testReading("old", today.minusDays(10), 4_000_000L),
                testReading("new", today.minusDays(1), 5_000_000L),
                testReading("mid", today.minusDays(5), 4_500_000L),
            ),
        )
        assertEquals("new", current.km?.id)
    }

    @Test
    fun backDatedReadingWithFewerKmDoesNotBecomeCurrent() {
        val current = CurrentReadings.from(
            listOf(
                testReading("today", today, 5_000_000L),
                testReading("yesterday", today.minusDays(1), 4_800_000L),
            ),
        )
        assertEquals("today", current.km?.id)
        assertEquals(5_000_000L, current.km?.kmM)
    }

    @Test
    fun currentHoursAreTheLatestReadingThatHasHoursEvenIfOlderThanTheKmOne() {
        val current = CurrentReadings.from(
            listOf(
                testReading("h-old", today.minusDays(20), 4_000_000L, hoursS = 36_000L),
                testReading("h-new", today.minusDays(8), 4_300_000L, hoursS = 43_200L),
                testReading("km-only", today.minusDays(1), 4_600_000L),
            ),
        )
        assertEquals("km-only", current.km?.id)
        assertEquals("h-new", current.hours?.id)
        assertEquals(43_200L, current.hours?.hoursS)
    }

    @Test
    fun noReadingWithHoursGivesNullHours() {
        val current = CurrentReadings.from(listOf(testReading("a", today, 5_000_000L)))
        assertEquals("a", current.km?.id)
        assertNull(current.hours)
    }

    @Test
    fun sameDateIsOrderedByCreationTimeThenById() {
        val early = Instant.parse("2026-12-01T08:00:00Z")
        val late = Instant.parse("2026-12-01T09:00:00Z")

        val byCreation = CurrentReadings.from(
            listOf(
                testReading("a", today, 5_000_000L, createdAt = late),
                testReading("z", today, 5_100_000L, createdAt = early),
            ),
        )
        assertEquals("a", byCreation.km?.id)

        val byId = CurrentReadings.from(
            listOf(
                testReading("a", today, 5_000_000L, createdAt = TEST_NOW),
                testReading("b", today, 5_100_000L, createdAt = TEST_NOW),
            ),
        )
        assertEquals("b", byId.km?.id)
    }

    @Test
    fun resultDoesNotDependOnTheOrderOfTheInput() {
        val readings = listOf(
            testReading("a", today.minusDays(3), 1_000_000L, hoursS = 3_600L),
            testReading("b", today.minusDays(2), 1_100_000L),
            testReading("c", today.minusDays(1), 1_200_000L, hoursS = 7_200L),
            testReading("d", today.minusDays(1), 1_250_000L, createdAt = TEST_NOW.minusSeconds(60)),
        )
        val expected = CurrentReadings.from(readings)
        assertEquals(expected, CurrentReadings.from(readings.reversed()))
        assertEquals(expected, CurrentReadings.from(readings.shuffled(java.util.Random(7))))
    }

    @Test
    fun historyIsSortedByDateThenCreationThenIdDescending() {
        val sorted = listOf(
            testReading("a", today.minusDays(2), 1L),
            testReading("b", today, 2L, createdAt = Instant.parse("2026-12-01T08:00:00Z")),
            testReading("c", today, 3L, createdAt = Instant.parse("2026-12-01T09:00:00Z")),
            testReading("d", today, 4L, createdAt = Instant.parse("2026-12-01T09:00:00Z")),
        ).sortedWith(OdometerReading.OfficialOrder)
        assertEquals(listOf("d", "c", "b", "a"), sorted.map { it.id })
    }

    @Test
    fun modelCarriesAnyNumberOfMetersAndSeconds() {
        // The whole-km / one-decimal rule is only for manual input: GPS readings can be any value.
        val current = CurrentReadings.from(
            listOf(testReading("gps", today, 12_345_678L, hoursS = 1L, source = ReadingSource.Gps)),
        )
        assertEquals(12_345_678L, current.km?.kmM)
        assertEquals(1L, current.hours?.hoursS)
    }
}

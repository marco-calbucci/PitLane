package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingCheckTest {
    private val today = LocalDate.of(2026, 12, 1)

    private fun input(kmM: Long, hoursS: Long? = null, date: LocalDate = today) =
        ReadingInput(readingDate = date, kmM = kmM, hoursS = hoursS)

    @Test
    fun emptyHistoryHasNoWarnings() {
        val w = ReadingCheck.evaluate(input(5_000_000L), emptyList())
        assertFalse(w.hasSameDate)
        assertFalse(w.lowerOnAdd.any)
        assertFalse(w.needsConfirmation)
    }

    @Test
    fun higherOrEqualKmIsNotLower() {
        val history = listOf(testReading("a", today.minusDays(5), 5_000_000L))
        assertFalse(ReadingCheck.evaluate(input(5_100_000L), history).lowerOnAdd.km)
        assertFalse(ReadingCheck.evaluate(input(5_000_000L), history).lowerOnAdd.km)
    }

    @Test
    fun lowerKmThatBecomesCurrentNeedsConfirmation() {
        val history = listOf(testReading("a", today.minusDays(5), 5_000_000L))
        val w = ReadingCheck.evaluate(input(4_000_000L), history)
        assertTrue(w.lowerOnAdd.km)
        assertFalse(w.lowerOnAdd.hours)
        assertFalse(w.hasSameDate)
        assertTrue(w.needsConfirmation)
    }

    @Test
    fun backDatedReadingWithFewerKmIsNormal() {
        val history = listOf(testReading("a", today, 5_000_000L))
        val w = ReadingCheck.evaluate(input(4_000_000L, date = today.minusDays(1)), history)
        assertFalse(w.lowerOnAdd.any)
        assertFalse(w.needsConfirmation)
    }

    @Test
    fun hoursAreComparedWithTheLatestReadingThatHasHours() {
        val history = listOf(
            testReading("a", today.minusDays(5), 1_000_000L, hoursS = 36_000L),
            testReading("b", today.minusDays(1), 1_100_000L, hoursS = null),
        )
        val w = ReadingCheck.evaluate(input(1_200_000L, hoursS = 30_000L), history)
        assertFalse(w.lowerOnAdd.km)
        assertTrue(w.lowerOnAdd.hours)
    }

    @Test
    fun backDatedHoursBeforeTheCurrentHoursReadingAreNotLower() {
        val history = listOf(testReading("a", today.minusDays(5), 1_000_000L, hoursS = 36_000L))
        val w = ReadingCheck.evaluate(input(1_200_000L, hoursS = 30_000L, date = today.minusDays(6)), history)
        assertFalse(w.lowerOnAdd.hours)
    }

    @Test
    fun hoursNotEnteredOrNotPresentInHistoryAreNeverLower() {
        val withHours = listOf(testReading("a", today.minusDays(5), 1_000_000L, hoursS = 36_000L))
        assertFalse(ReadingCheck.evaluate(input(1_200_000L, hoursS = null), withHours).lowerOnAdd.hours)

        val withoutHours = listOf(testReading("a", today.minusDays(5), 1_000_000L))
        assertFalse(ReadingCheck.evaluate(input(1_200_000L, hoursS = 100L), withoutHours).lowerOnAdd.hours)
    }

    @Test
    fun sameDateReadingsAreListedInOfficialOrderAndNeedConfirmation() {
        val history = listOf(
            testReading("a", today, 5_000_000L, createdAt = Instant.parse("2026-12-01T08:00:00Z")),
            testReading("b", today, 5_000_000L, createdAt = Instant.parse("2026-12-01T09:00:00Z")),
            testReading("c", today.minusDays(3), 4_900_000L),
        )
        val w = ReadingCheck.evaluate(input(5_200_000L), history)
        assertTrue(w.hasSameDate)
        assertEquals(listOf("b", "a"), w.sameDate.map { it.id })
        assertFalse(w.lowerOnAdd.any)
        assertTrue(w.needsConfirmation)
    }

    @Test
    fun lowerOnOverwriteIgnoresTheReadingsOfTheSameDate() {
        val history = listOf(
            testReading("a", today, 5_000_000L),
            testReading("b", today.minusDays(10), 3_000_000L),
        )
        val w = ReadingCheck.evaluate(input(4_000_000L), history)
        assertTrue(w.lowerOnAdd.km)
        assertFalse(w.lowerOnOverwrite.km)
    }

    @Test
    fun withoutSameDateReadingsTheTwoFlagsAreEqual() {
        val history = listOf(testReading("a", today.minusDays(5), 5_000_000L, hoursS = 36_000L))
        val w = ReadingCheck.evaluate(input(4_000_000L, hoursS = 30_000L), history)
        assertEquals(w.lowerOnAdd, w.lowerOnOverwrite)
    }

    @Test
    fun readingsOfOtherDatesDoNotCountAsSameDate() {
        val history = listOf(testReading("a", today.minusDays(1), 5_000_000L))
        assertTrue(ReadingCheck.evaluate(input(5_100_000L), history).sameDate.isEmpty())
    }
}

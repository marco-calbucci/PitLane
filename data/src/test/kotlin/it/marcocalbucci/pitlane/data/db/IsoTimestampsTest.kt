package it.marcocalbucci.pitlane.data.db

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IsoTimestampsTest {

    @Test
    fun formatAlwaysHasMillisecondsAndLength24() {
        assertEquals("2026-12-01T10:00:00.000Z", IsoTimestamps.format(Instant.parse("2026-12-01T10:00:00Z")))
        assertEquals("2026-12-01T10:00:00.120Z", IsoTimestamps.format(Instant.parse("2026-12-01T10:00:00.12Z")))
        assertEquals("1970-01-01T00:00:00.000Z", IsoTimestamps.format(Instant.EPOCH))
        assertEquals(IsoTimestamps.TIMESTAMP_LENGTH, IsoTimestamps.format(Instant.parse("2026-12-01T10:00:00Z")).length)
    }

    @Test
    fun formatTruncatesBelowMilliseconds() {
        val instant = Instant.parse("2026-12-01T10:00:00.123456789Z")
        assertEquals("2026-12-01T10:00:00.123Z", IsoTimestamps.format(instant))
    }

    @Test
    fun parseRoundTripsWithMillisecondPrecision() {
        val instant = Instant.parse("2026-12-01T23:59:59.999Z")
        assertEquals(instant, IsoTimestamps.parse(IsoTimestamps.format(instant)))
        val zeroMillis = Instant.parse("2026-12-01T10:00:00Z")
        assertEquals(zeroMillis, IsoTimestamps.parse(IsoTimestamps.format(zeroMillis)))
    }

    @Test
    fun textOrderIsChronologicalOrder() {
        val earlier = IsoTimestamps.format(Instant.parse("2026-12-01T10:00:00Z"))
        val withMillis = IsoTimestamps.format(Instant.parse("2026-12-01T10:00:00.001Z"))
        val later = IsoTimestamps.format(Instant.parse("2026-12-01T10:00:01Z"))
        assertTrue(earlier < withMillis)
        assertTrue(withMillis < later)
    }

    @Test
    fun parseRejectsTextOfTheWrongLength() {
        val failure = runCatching { IsoTimestamps.parse("2026-12-01T10:00:00Z") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun formatRejectsYearsThatWouldBreakTheFixedLength() {
        val failure = runCatching { IsoTimestamps.format(Instant.parse("+10000-01-01T00:00:00Z")) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun datesUseIsoFormatWithLength10() {
        val date = LocalDate.of(2026, 12, 1)
        assertEquals("2026-12-01", IsoTimestamps.formatDate(date))
        assertEquals(IsoTimestamps.DATE_LENGTH, IsoTimestamps.formatDate(date).length)
        assertEquals(date, IsoTimestamps.parseDate("2026-12-01"))
        assertEquals("1999-01-09", IsoTimestamps.formatDate(LocalDate.of(1999, 1, 9)))
    }

    @Test
    fun parseDateRejectsTextOfTheWrongLength() {
        val failure = runCatching { IsoTimestamps.parseDate("2026-12-1") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }
}

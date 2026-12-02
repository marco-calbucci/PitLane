package it.marcocalbucci.pitlane.data.db

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Text formats of the database: timestamps are ISO 8601 UTC with milliseconds and a fixed length
 * (`2026-12-01T10:00:00.000Z`, 24 characters, so they sort chronologically as text and satisfy the
 * `length(...) = 24` CHECKs); calendar dates are `YYYY-MM-DD` (10 characters).
 * `Instant.toString()` is not used because it drops the fraction when it is zero.
 */
object IsoTimestamps {
    const val TIMESTAMP_LENGTH = 24
    const val DATE_LENGTH = 10

    private val timestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    /** Truncates to milliseconds. Years outside 0000..9999 are rejected (the text would not be 24 characters). */
    fun format(instant: Instant): String {
        val text = timestampFormatter.format(instant)
        require(text.length == TIMESTAMP_LENGTH) { "Timestamp out of the supported range: $text" }
        return text
    }

    fun parse(text: String): Instant {
        require(text.length == TIMESTAMP_LENGTH) { "Not a database timestamp: $text" }
        return Instant.parse(text)
    }

    fun formatDate(date: LocalDate): String {
        val text = date.toString()
        require(text.length == DATE_LENGTH) { "Date out of the supported range: $text" }
        return text
    }

    fun parseDate(text: String): LocalDate {
        require(text.length == DATE_LENGTH) { "Not a database date: $text" }
        return LocalDate.parse(text)
    }
}

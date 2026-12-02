package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.ReadingInput
import java.time.LocalDate

enum class ReadingError {
    KmNegative,
    KmTooHigh,
    HoursNotAllowed,
    HoursNegative,
    HoursTooHigh,
    DateInFuture,
}

/** Sanity limits that catch typos (9.999.999 km, 99.999 h). Stored in meters / seconds. */
object ReadingLimits {
    const val MAX_KM_M = 9_999_999_000L
    const val MAX_HOURS_S = 99_999L * 3_600L
}

/** Conversions for the manual input form: whole km and hours with one decimal (tenths). */
object ManualUnits {
    private const val METERS_PER_KM = 1_000L
    private const val SECONDS_PER_HOUR_TENTH = 360L

    /** Saturates on overflow, so that the limits check rejects absurd values. */
    fun kmToMeters(km: Long): Long = saturatingTimes(km, METERS_PER_KM)

    fun hourTenthsToSeconds(tenths: Long): Long = saturatingTimes(tenths, SECONDS_PER_HOUR_TENTH)

    private fun saturatingTimes(value: Long, factor: Long): Long =
        try {
            Math.multiplyExact(value, factor)
        } catch (overflow: ArithmeticException) {
            if (value < 0) Long.MIN_VALUE else Long.MAX_VALUE
        }
}

object ReadingValidator {
    /**
     * Km are mandatory and not negative; hours are optional and allowed only when the
     * motorcycle uses them; the date cannot be after [today]. Notes are trimmed, blank = null.
     */
    fun validate(
        input: ReadingInput,
        usesHours: Boolean,
        today: LocalDate,
    ): Validation<ReadingInput, ReadingError> {
        val normalized = input.copy(notes = input.notes?.trim()?.takeIf { it.isNotEmpty() })
        val errors = buildList {
            if (normalized.kmM < 0) {
                add(ReadingError.KmNegative)
            } else if (normalized.kmM > ReadingLimits.MAX_KM_M) {
                add(ReadingError.KmTooHigh)
            }
            val hours = normalized.hoursS
            if (hours != null) {
                if (!usesHours) {
                    add(ReadingError.HoursNotAllowed)
                } else if (hours < 0) {
                    add(ReadingError.HoursNegative)
                } else if (hours > ReadingLimits.MAX_HOURS_S) {
                    add(ReadingError.HoursTooHigh)
                }
            }
            if (normalized.readingDate.isAfter(today)) {
                add(ReadingError.DateInFuture)
            }
        }
        return if (errors.isEmpty()) Validation.Valid(normalized) else Validation.Invalid(errors)
    }
}

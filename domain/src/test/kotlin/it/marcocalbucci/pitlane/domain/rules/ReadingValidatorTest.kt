package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.ReadingInput
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingValidatorTest {
    private val today = LocalDate.of(2026, 12, 1)

    private fun input(
        kmM: Long = 5_000_000L,
        hoursS: Long? = null,
        date: LocalDate = today,
        notes: String? = null,
    ) = ReadingInput(readingDate = date, kmM = kmM, hoursS = hoursS, notes = notes)

    private fun validate(i: ReadingInput, usesHours: Boolean = true) =
        ReadingValidator.validate(i, usesHours, today)

    @Test
    fun validReadingIsAccepted() {
        val i = input(kmM = 5_000_000L, hoursS = 36_000L)
        assertEquals(Validation.Valid(i), validate(i))
    }

    @Test
    fun notesAreTrimmedAndBlankBecomesNull() {
        assertEquals(Validation.Valid(input(notes = "Tagliando")), validate(input(notes = "  Tagliando ")))
        assertEquals(Validation.Valid(input(notes = null)), validate(input(notes = "   ")))
    }

    @Test
    fun kmCannotBeNegativeButZeroIsAllowed() {
        assertEquals(Validation.Invalid(listOf(ReadingError.KmNegative)), validate(input(kmM = -1_000L)))
        assertEquals(Validation.Valid(input(kmM = 0L)), validate(input(kmM = 0L)))
    }

    @Test
    fun kmUpperLimitIsInclusive() {
        assertEquals(
            Validation.Valid(input(kmM = ReadingLimits.MAX_KM_M)),
            validate(input(kmM = ReadingLimits.MAX_KM_M)),
        )
        assertEquals(
            Validation.Invalid(listOf(ReadingError.KmTooHigh)),
            validate(input(kmM = ReadingLimits.MAX_KM_M + 1)),
        )
    }

    @Test
    fun hoursAreRejectedWhenTheMotorcycleDoesNotUseThem() {
        assertEquals(
            Validation.Invalid(listOf(ReadingError.HoursNotAllowed)),
            validate(input(hoursS = 3_600L), usesHours = false),
        )
        assertEquals(Validation.Valid(input(hoursS = null)), validate(input(hoursS = null), usesHours = false))
    }

    @Test
    fun hoursRulesWhenTheMotorcycleUsesThem() {
        assertEquals(Validation.Invalid(listOf(ReadingError.HoursNegative)), validate(input(hoursS = -360L)))
        assertEquals(Validation.Valid(input(hoursS = 0L)), validate(input(hoursS = 0L)))
        assertEquals(
            Validation.Valid(input(hoursS = ReadingLimits.MAX_HOURS_S)),
            validate(input(hoursS = ReadingLimits.MAX_HOURS_S)),
        )
        assertEquals(
            Validation.Invalid(listOf(ReadingError.HoursTooHigh)),
            validate(input(hoursS = ReadingLimits.MAX_HOURS_S + 1)),
        )
    }

    @Test
    fun futureDateIsRejectedButTodayAndThePastAreAllowed() {
        assertEquals(
            Validation.Invalid(listOf(ReadingError.DateInFuture)),
            validate(input(date = today.plusDays(1))),
        )
        assertEquals(Validation.Valid(input(date = today)), validate(input(date = today)))
        assertEquals(
            Validation.Valid(input(date = today.minusYears(3))),
            validate(input(date = today.minusYears(3))),
        )
    }

    @Test
    fun errorsAreAccumulated() {
        val result = validate(input(kmM = -1L, hoursS = 3_600L, date = today.plusDays(2)), usesHours = false)
        assertEquals(
            Validation.Invalid(
                listOf(ReadingError.KmNegative, ReadingError.HoursNotAllowed, ReadingError.DateInFuture),
            ),
            result,
        )
    }

    @Test
    fun manualUnitsConvertWholeKmAndHourTenths() {
        assertEquals(12_500_000L, ManualUnits.kmToMeters(12_500))
        assertEquals(4_320L, ManualUnits.hourTenthsToSeconds(12)) // 1.2 h
        assertEquals(0L, ManualUnits.kmToMeters(0))
    }

    @Test
    fun manualUnitsSaturateOnOverflowSoTheLimitsRejectTheValue() {
        assertEquals(Long.MAX_VALUE, ManualUnits.kmToMeters(Long.MAX_VALUE))
        assertEquals(Long.MIN_VALUE, ManualUnits.kmToMeters(Long.MIN_VALUE))
        assertEquals(
            Validation.Invalid(listOf(ReadingError.KmTooHigh)),
            validate(input(kmM = ManualUnits.kmToMeters(Long.MAX_VALUE))),
        )
        assertEquals(
            Validation.Invalid(listOf(ReadingError.KmNegative)),
            validate(input(kmM = ManualUnits.kmToMeters(Long.MIN_VALUE))),
        )
    }
}

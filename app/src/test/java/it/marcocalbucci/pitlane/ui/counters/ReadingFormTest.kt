package it.marcocalbucci.pitlane.ui.counters

import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReadingFormTest {

    private val today = LocalDate.of(2026, 12, 2)

    private fun state(km: String = "", hours: String = "", notes: String = "") =
        ReadingFormState(today = today, km = km, hours = hours, notes = notes)

    @Test
    fun kmKeepsOnlyAsciiDigitsUpToSeven() {
        assertEquals("12430", ReadingFormState.sanitizeKm("12430"))
        assertEquals("123", ReadingFormState.sanitizeKm("12a3"))
        assertEquals("1234567", ReadingFormState.sanitizeKm("123456789"))
        assertEquals("", ReadingFormState.sanitizeKm("-,."))
        assertEquals("", ReadingFormState.sanitizeKm("٢٠٠٥")) // non-ASCII digits are not accepted
    }

    @Test
    fun kmAreTruncatedAtTheFirstDecimalSeparator() {
        assertEquals("12430", ReadingFormState.sanitizeKm("12430,5")) // not 124305
        assertEquals("12430", ReadingFormState.sanitizeKm("12430.5"))
        assertEquals("12430", ReadingFormState.sanitizeKm("12430,"))
        assertEquals("12", ReadingFormState.sanitizeKm("12.430")) // pasted with a thousands separator
        assertEquals("", ReadingFormState.sanitizeKm(",5"))
        assertEquals("12430", state().withKm("12430,5").km) // the form field applies the same rule
    }

    @Test
    fun hoursKeepDigitsOneSeparatorAndOneDecimal() {
        assertEquals("214,5", ReadingFormState.sanitizeHours("214,5"))
        assertEquals("1,5", ReadingFormState.sanitizeHours("1.5")) // dot becomes comma
        assertEquals("1,2", ReadingFormState.sanitizeHours("1,25")) // one decimal only
        assertEquals("1,2", ReadingFormState.sanitizeHours("1,2,3")) // one separator only
        assertEquals("1", ReadingFormState.sanitizeHours("a1b"))
        assertEquals("12345", ReadingFormState.sanitizeHours("12345678")) // five integer digits
        assertEquals(",5", ReadingFormState.sanitizeHours(",5"))
    }

    @Test
    fun hourTenthsAreParsedFromCommaOrDot() {
        assertEquals(2140L, ReadingFormState.parseHourTenths("214"))
        assertEquals(125L, ReadingFormState.parseHourTenths("12,5"))
        assertEquals(125L, ReadingFormState.parseHourTenths("12.5"))
        assertEquals(5L, ReadingFormState.parseHourTenths(",5"))
        assertEquals(120L, ReadingFormState.parseHourTenths("12,"))
        assertEquals(0L, ReadingFormState.parseHourTenths("0"))
    }

    @Test
    fun malformedHoursAreNotParsed() {
        assertNull(ReadingFormState.parseHourTenths(""))
        assertNull(ReadingFormState.parseHourTenths("  "))
        assertNull(ReadingFormState.parseHourTenths(","))
        assertNull(ReadingFormState.parseHourTenths("1,25"))
        assertNull(ReadingFormState.parseHourTenths("1,2,3"))
        assertNull(ReadingFormState.parseHourTenths("a"))
        assertNull(ReadingFormState.parseHourTenths("-3"))
    }

    @Test
    fun emptyKmIsAnError() {
        val result = state().toInput(usesHours = true)

        assertEquals(FormInput.Invalid(setOf(ReadingFormError.KmEmpty)), result)
    }

    @Test
    fun kmAndHoursAreConvertedToMetersAndSeconds() {
        val result = state(km = "12430", hours = "214,5", notes = "dopo il tagliando")
            .toInput(usesHours = true)

        assertEquals(
            FormInput.Valid(
                ReadingInput(
                    readingDate = today,
                    kmM = 12_430_000L,
                    hoursS = 772_200L, // 2145 tenths of an hour x 360 s
                    notes = "dopo il tagliando",
                ),
            ),
            result,
        )
    }

    @Test
    fun blankHoursAndBlankNotesBecomeNull() {
        val result = state(km = "100", hours = "  ", notes = "   ").toInput(usesHours = true)

        assertEquals(FormInput.Valid(ReadingInput(readingDate = today, kmM = 100_000L)), result)
    }

    @Test
    fun hoursAreIgnoredWhenTheMotorcycleDoesNotUseThem() {
        val result = state(km = "100", hours = "abc").toInput(usesHours = false)

        assertEquals(FormInput.Valid(ReadingInput(readingDate = today, kmM = 100_000L)), result)
    }

    @Test
    fun malformedHoursAreAnErrorOnlyWhenHoursAreUsed() {
        val result = state(km = "100", hours = ",").toInput(usesHours = true)

        assertEquals(FormInput.Invalid(setOf(ReadingFormError.HoursInvalid)), result)
    }

    @Test
    fun allFormatErrorsAreReportedTogether() {
        val result = state(hours = ",").toInput(usesHours = true)

        assertEquals(
            FormInput.Invalid(setOf(ReadingFormError.KmEmpty, ReadingFormError.HoursInvalid)),
            result,
        )
    }

    @Test
    fun theChosenDateIsPassedToTheDomain() {
        val date = LocalDate.of(2026, 11, 28)
        val result = state(km = "5").withDate(date).toInput(usesHours = false)

        assertEquals(FormInput.Valid(ReadingInput(readingDate = date, kmM = 5_000L)), result)
    }

    @Test
    fun domainErrorsAreMappedToFormErrors() {
        val mapped = listOf(
            ReadingError.KmNegative,
            ReadingError.KmTooHigh,
            ReadingError.HoursNotAllowed,
            ReadingError.HoursNegative,
            ReadingError.HoursTooHigh,
            ReadingError.DateInFuture,
        ).toFormErrors()

        assertEquals(
            setOf(
                ReadingFormError.KmInvalid,
                ReadingFormError.KmTooHigh,
                ReadingFormError.HoursInvalid,
                ReadingFormError.HoursTooHigh,
                ReadingFormError.DateInFuture,
            ),
            mapped,
        )
    }

    @Test
    fun editingAFieldClearsOnlyItsOwnErrors() {
        val withErrors = ReadingFormState(
            today = today,
            errors = setOf(
                ReadingFormError.KmEmpty,
                ReadingFormError.HoursInvalid,
                ReadingFormError.DateInFuture,
            ),
        )

        assertEquals(
            setOf(ReadingFormError.HoursInvalid, ReadingFormError.DateInFuture),
            withErrors.withKm("1").errors,
        )
        assertEquals(
            setOf(ReadingFormError.KmEmpty, ReadingFormError.DateInFuture),
            withErrors.withHours("1").errors,
        )
        assertEquals(
            setOf(ReadingFormError.KmEmpty, ReadingFormError.HoursInvalid),
            withErrors.withDate(today).errors,
        )
    }

    @Test
    fun aNewFormStartsEmptyOnTodayWithNothingPending() {
        val fresh = ReadingFormState(today = today)

        assertEquals(today, fresh.date)
        assertEquals("", fresh.km)
        assertEquals("", fresh.hours)
        assertEquals("", fresh.notes)
        assertTrue(fresh.errors.isEmpty())
        assertNull(fresh.confirmation)
    }
}

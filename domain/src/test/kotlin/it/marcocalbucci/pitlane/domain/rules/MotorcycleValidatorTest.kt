package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import org.junit.Assert.assertEquals
import org.junit.Test

class MotorcycleValidatorTest {
    private val currentYear = 2026

    private fun details(
        name: String = "Aprilia RS 125",
        brand: String? = null,
        model: String? = null,
        plate: String? = null,
        year: Int? = null,
        usesHours: Boolean = false,
    ) = MotorcycleDetails(name, brand, model, plate, year, usesHours)

    private fun validate(d: MotorcycleDetails) = MotorcycleValidator.validate(d, currentYear)

    @Test
    fun validDetailsAreReturnedUnchanged() {
        val d = details(brand = "Aprilia", model = "RS 125", plate = "AB123CD", year = 2005, usesHours = true)
        assertEquals(Validation.Valid(d), validate(d))
    }

    @Test
    fun textIsTrimmedAndBlankOptionalFieldsBecomeNull() {
        val result = validate(details(name = "  Mia moto  ", brand = " Aprilia ", model = "   ", plate = ""))
        assertEquals(
            Validation.Valid(details(name = "Mia moto", brand = "Aprilia", model = null, plate = null)),
            result,
        )
    }

    @Test
    fun emptyOrBlankNameIsRejected() {
        assertEquals(Validation.Invalid(listOf(MotorcycleError.NameEmpty)), validate(details(name = "")))
        assertEquals(Validation.Invalid(listOf(MotorcycleError.NameEmpty)), validate(details(name = "   ")))
    }

    @Test
    fun nameLengthLimitIsInclusive() {
        val atLimit = "a".repeat(MotorcycleValidator.NAME_MAX_LENGTH)
        val overLimit = "a".repeat(MotorcycleValidator.NAME_MAX_LENGTH + 1)
        assertEquals(Validation.Valid(details(name = atLimit)), validate(details(name = atLimit)))
        assertEquals(Validation.Invalid(listOf(MotorcycleError.NameTooLong)), validate(details(name = overLimit)))
    }

    @Test
    fun yearMustBeBetween1900AndNextYear() {
        assertEquals(Validation.Valid(details(year = 1900)), validate(details(year = 1900)))
        assertEquals(Validation.Valid(details(year = 2027)), validate(details(year = 2027)))
        assertEquals(Validation.Invalid(listOf(MotorcycleError.YearOutOfRange)), validate(details(year = 1899)))
        assertEquals(Validation.Invalid(listOf(MotorcycleError.YearOutOfRange)), validate(details(year = 2028)))
    }

    @Test
    fun missingYearIsValid() {
        assertEquals(Validation.Valid(details(year = null)), validate(details(year = null)))
    }

    @Test
    fun errorsAreAccumulated() {
        val result = validate(details(name = " ", year = 1800))
        assertEquals(
            Validation.Invalid(listOf(MotorcycleError.NameEmpty, MotorcycleError.YearOutOfRange)),
            result,
        )
    }
}

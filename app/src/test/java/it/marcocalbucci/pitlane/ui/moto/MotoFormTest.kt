package it.marcocalbucci.pitlane.ui.moto

import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.rules.MotorcycleError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotoFormTest {

    @Test
    fun yearKeepsOnlyAsciiDigitsUpToFour() {
        assertEquals("2005", MotoFormState.sanitizeYear("2005"))
        assertEquals("2005", MotoFormState.sanitizeYear("20a0-5"))
        assertEquals("1999", MotoFormState.sanitizeYear("199912"))
        assertEquals("", MotoFormState.sanitizeYear("abc"))
        assertEquals("", MotoFormState.sanitizeYear("٢٠٠٥")) // non-ASCII digits are not accepted
    }

    @Test
    fun withYearSanitizesAndClearsOnlyTheYearError() {
        val state = MotoFormState(
            errors = setOf(MotoFormError.YearOutOfRange, MotoFormError.NameEmpty),
        ).withYear("20x")

        assertEquals("20", state.year)
        assertEquals(setOf(MotoFormError.NameEmpty), state.errors)
    }

    @Test
    fun withNameClearsOnlyTheNameErrors() {
        val state = MotoFormState(
            errors = setOf(MotoFormError.NameEmpty, MotoFormError.NameTooLong, MotoFormError.YearOutOfRange),
        ).withName("Aprilia")

        assertEquals("Aprilia", state.name)
        assertEquals(setOf(MotoFormError.YearOutOfRange), state.errors)
    }

    @Test
    fun editingAFieldClearsTheSaveFailure() {
        assertEquals(false, MotoFormState(failed = true).withBrand("Aprilia").failed)
        assertEquals(false, MotoFormState(failed = true).withUsesHours(true).failed)
    }

    @Test
    fun toDetailsConvertsTheYearAndKeepsTheRawText() {
        val details = MotoFormState(
            name = " RS 125 ",
            brand = "Aprilia",
            model = "",
            year = "2005",
            plate = "ab123cd",
            usesHours = true,
        ).toDetails()

        assertEquals(
            MotorcycleDetails(
                name = " RS 125 ",
                brand = "Aprilia",
                model = "",
                plate = "ab123cd",
                year = 2005,
                usesHours = true,
            ),
            details,
        )
    }

    @Test
    fun blankYearBecomesNull() {
        assertNull(MotoFormState(name = "x", year = "").toDetails().year)
        assertNull(MotoFormState(name = "x", year = "  ").toDetails().year)
    }

    @Test
    fun domainErrorsAreMappedToFormErrors() {
        assertEquals(
            setOf(MotoFormError.NameEmpty, MotoFormError.YearOutOfRange),
            listOf(MotorcycleError.NameEmpty, MotorcycleError.YearOutOfRange).toFormErrors(),
        )
        assertEquals(setOf(MotoFormError.NameTooLong), listOf(MotorcycleError.NameTooLong).toFormErrors())
        assertEquals(emptySet<MotoFormError>(), emptyList<MotorcycleError>().toFormErrors())
    }

    @Test
    fun aMotorcycleFillsTheFormAndMissingFieldsBecomeBlank() {
        val full = Motorcycle("m1", "Mia", "Aprilia", "RS 125", "AB123CD", 2002, usesHours = true)
        val bare = Motorcycle("m2", "Solo nome", null, null, null, null, usesHours = false)

        assertEquals(
            MotoFormState(
                name = "Mia",
                brand = "Aprilia",
                model = "RS 125",
                year = "2002",
                plate = "AB123CD",
                usesHours = true,
                loadedName = "Mia",
                savedUsesHours = true,
            ),
            full.toFormState(),
        )
        assertEquals(MotoFormState(name = "Solo nome", loadedName = "Solo nome"), bare.toFormState())
    }

    @Test
    fun hoursOffWarningAppearsOnlyWhileSwitchingOffSavedHours() {
        val loaded = MotoFormState(usesHours = true, savedUsesHours = true, openHoursDueCount = 2)

        assertEquals(0, loaded.hoursOffWarningCount)
        assertEquals(2, loaded.withUsesHours(false).hoursOffWarningCount)
        assertEquals(0, loaded.withUsesHours(false).withUsesHours(true).hoursOffWarningCount)
        assertEquals(0, loaded.copy(openHoursDueCount = 0).withUsesHours(false).hoursOffWarningCount)
        // Hours already off when saved: nothing changes by leaving them off.
        assertEquals(0, MotoFormState(openHoursDueCount = 2).hoursOffWarningCount)
    }

    @Test
    fun summaryJoinsThePartsThatArePresent() {
        assertEquals(
            "Aprilia · RS 125 · 2002 · AB123CD",
            motorcycleSummary(Motorcycle("m1", "Mia", "Aprilia", "RS 125", "AB123CD", 2002, true)),
        )
        assertEquals(
            "Aprilia · 2002",
            motorcycleSummary(Motorcycle("m1", "Mia", "Aprilia", "  ", null, 2002, false)),
        )
    }

    @Test
    fun summaryIsNullWhenThereIsNothingToShow() {
        assertNull(motorcycleSummary(Motorcycle("m1", "Mia", null, null, null, null, false)))
    }
}

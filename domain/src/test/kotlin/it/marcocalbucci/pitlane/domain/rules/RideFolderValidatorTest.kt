package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class RideFolderValidatorTest {
    @Test
    fun nameIsTrimmed() {
        assertEquals(Validation.Valid("Giri veloci"), RideFolderValidator.validate("  Giri veloci \n"))
    }

    @Test
    fun emptyOrBlankNameIsRejected() {
        val expected = Validation.Invalid(listOf(RideFolderError.NameEmpty))
        assertEquals(expected, RideFolderValidator.validate(""))
        assertEquals(expected, RideFolderValidator.validate("   "))
        assertEquals(expected, RideFolderValidator.validate(" \t\n "))
    }

    @Test
    fun limitIs80Characters() {
        assertEquals(80, RideFolderValidator.NAME_MAX_LENGTH)
        assertEquals(Validation.Valid("x".repeat(80)), RideFolderValidator.validate("x".repeat(80)))
        assertEquals(
            Validation.Invalid(listOf(RideFolderError.NameTooLong)),
            RideFolderValidator.validate("x".repeat(81)),
        )
    }

    @Test
    fun limitCountsTheTrimmedName() {
        assertEquals(Validation.Valid("x".repeat(80)), RideFolderValidator.validate("  " + "x".repeat(80) + "  "))
        assertEquals(
            Validation.Invalid(listOf(RideFolderError.NameTooLong)),
            RideFolderValidator.validate("  " + "x".repeat(81) + "  "),
        )
    }

    @Test
    fun duplicateNamesAreAllowed() {
        assertEquals(Validation.Valid("Colline"), RideFolderValidator.validate("Colline"))
        assertEquals(Validation.Valid("Colline"), RideFolderValidator.validate("Colline"))
    }
}

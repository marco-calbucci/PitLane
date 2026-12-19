package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteRouteValidatorTest {
    @Test
    fun nameIsTrimmed() {
        assertEquals(Validation.Valid("Passo del Carnaio"), FavoriteRouteValidator.validate("  Passo del Carnaio \n"))
    }

    @Test
    fun emptyOrBlankNameIsRejected() {
        val expected = Validation.Invalid(listOf(FavoriteRouteError.NameEmpty))
        assertEquals(expected, FavoriteRouteValidator.validate(""))
        assertEquals(expected, FavoriteRouteValidator.validate("   "))
        assertEquals(expected, FavoriteRouteValidator.validate(" \t\n "))
    }

    @Test
    fun limitIs80Characters() {
        assertEquals(80, FavoriteRouteValidator.NAME_MAX_LENGTH)
        assertEquals(Validation.Valid("x".repeat(80)), FavoriteRouteValidator.validate("x".repeat(80)))
        assertEquals(
            Validation.Invalid(listOf(FavoriteRouteError.NameTooLong)),
            FavoriteRouteValidator.validate("x".repeat(81)),
        )
    }

    @Test
    fun limitCountsTheTrimmedName() {
        assertEquals(Validation.Valid("x".repeat(80)), FavoriteRouteValidator.validate("  " + "x".repeat(80) + "  "))
        assertEquals(
            Validation.Invalid(listOf(FavoriteRouteError.NameTooLong)),
            FavoriteRouteValidator.validate("  " + "x".repeat(81) + "  "),
        )
    }

    @Test
    fun duplicateNamesAreAllowed() {
        assertEquals(Validation.Valid("Lungomare"), FavoriteRouteValidator.validate("Lungomare"))
        assertEquals(Validation.Valid("Lungomare"), FavoriteRouteValidator.validate("Lungomare"))
    }
}

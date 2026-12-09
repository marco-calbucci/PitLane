package it.marcocalbucci.pitlane.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class ChecklistValidatorTest {
    @Test
    fun theTextIsTrimmed() {
        assertEquals(Validation.Valid("Smonta carena"), ChecklistValidator.validate("  Smonta carena "))
    }

    @Test
    fun theTextIsMandatory() {
        assertEquals(Validation.Invalid(listOf(ChecklistError.TextEmpty)), ChecklistValidator.validate(""))
        assertEquals(Validation.Invalid(listOf(ChecklistError.TextEmpty)), ChecklistValidator.validate("   "))
    }

    @Test
    fun theTextIsLimitedTo200CharactersAfterTrimming() {
        assertEquals(Validation.Valid("x".repeat(200)), ChecklistValidator.validate("x".repeat(200)))
        assertEquals(Validation.Valid("x".repeat(200)), ChecklistValidator.validate("  " + "x".repeat(200) + " "))
        assertEquals(
            Validation.Invalid(listOf(ChecklistError.TextTooLong)),
            ChecklistValidator.validate("x".repeat(201)),
        )
    }
}

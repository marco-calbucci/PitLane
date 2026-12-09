package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.StepInput
import org.junit.Assert.assertEquals
import org.junit.Test

class DisassemblyValidatorTest {
    // --- Sections ---

    @Test
    fun aSectionTitleIsTrimmed() {
        assertEquals(Validation.Valid("Carena"), DisassemblyValidator.validateSectionTitle("  Carena "))
    }

    @Test
    fun aSectionTitleIsMandatoryAndLimitedTo80Characters() {
        assertEquals(
            Validation.Invalid(listOf(DisassemblyError.TitleEmpty)),
            DisassemblyValidator.validateSectionTitle("   "),
        )
        assertEquals(Validation.Valid("x".repeat(80)), DisassemblyValidator.validateSectionTitle("x".repeat(80)))
        assertEquals(
            Validation.Invalid(listOf(DisassemblyError.TitleTooLong)),
            DisassemblyValidator.validateSectionTitle("x".repeat(81)),
        )
    }

    // --- Steps ---

    @Test
    fun aStepIsTrimmedAndBlankNotesBecomeNull() {
        assertEquals(
            Validation.Valid(StepInput("Togli le viti", null)),
            DisassemblyValidator.validateStep(StepInput("  Togli le viti ", "   ")),
        )
        assertEquals(
            Validation.Valid(StepInput("Togli le viti", "4 viti da 8")),
            DisassemblyValidator.validateStep(StepInput("Togli le viti", "  4 viti da 8 ")),
        )
    }

    @Test
    fun stepNotesHaveNoLimit() {
        val result = DisassemblyValidator.validateStep(StepInput("Passo", "x".repeat(5_000)))
        assertEquals(Validation.Valid(StepInput("Passo", "x".repeat(5_000))), result)
    }

    @Test
    fun aStepTitleIsMandatoryAndLimitedTo80Characters() {
        assertEquals(
            Validation.Invalid(listOf(DisassemblyError.TitleEmpty)),
            DisassemblyValidator.validateStep(StepInput("  ", "Nota")),
        )
        assertEquals(
            Validation.Valid(StepInput("x".repeat(80))),
            DisassemblyValidator.validateStep(StepInput("x".repeat(80))),
        )
        assertEquals(
            Validation.Invalid(listOf(DisassemblyError.TitleTooLong)),
            DisassemblyValidator.validateStep(StepInput("x".repeat(81))),
        )
    }
}

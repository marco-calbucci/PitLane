package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.rules.ChecklistValidator
import it.marcocalbucci.pitlane.domain.rules.DisassemblyValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.usecase.ChecklistResult
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkTextTest {

    /** The outcome the panel gets for [text], through the rule of the domain. */
    private fun outcomeFor(text: String): WorkTextOutcome =
        when (val result = ChecklistValidator.validate(text)) {
            is Validation.Invalid -> textOutcomeOf(ChecklistResult.Invalid(result.errors))
            is Validation.Valid -> WorkTextOutcome.Saved
        }

    @Test
    fun theTextIsRequiredAndAtMost200Characters() {
        assertEquals(200, WorkTextKind.NewChecklistItem.maxLength)
        assertEquals(200, WorkTextKind.EditChecklistItem.maxLength)
        assertEquals(WorkTextOutcome.Empty, outcomeFor(""))
        assertEquals(WorkTextOutcome.Empty, outcomeFor("   "))
        assertEquals(WorkTextOutcome.Saved, outcomeFor("x".repeat(200)))
        assertEquals(WorkTextOutcome.Saved, outcomeFor("  " + "x".repeat(200) + "  "))
        assertEquals(WorkTextOutcome.TooLong, outcomeFor("x".repeat(201)))
    }

    @Test
    fun everyResultIsHandled() {
        assertEquals(WorkTextOutcome.Saved, textOutcomeOf(ChecklistResult.Changed))
        assertEquals(WorkTextOutcome.NotFound, textOutcomeOf(ChecklistResult.WorkNotFound))
        assertEquals(WorkTextOutcome.NotFound, textOutcomeOf(ChecklistResult.ItemNotFound))
        assertEquals(WorkTextOutcome.Rejected, textOutcomeOf(ChecklistResult.Rejected))
    }

    private fun titleOutcomeFor(title: String): WorkTextOutcome =
        when (val result = DisassemblyValidator.validateSectionTitle(title)) {
            is Validation.Invalid -> textOutcomeOf(DisassemblyResult.Invalid(result.errors))
            is Validation.Valid -> WorkTextOutcome.Saved
        }

    @Test
    fun aSectionTitleIsRequiredAndAtMost80Characters() {
        assertEquals(80, WorkTextKind.NewSection.maxLength)
        assertEquals(80, WorkTextKind.RenameSection.maxLength)
        assertEquals(WorkTextOutcome.Empty, titleOutcomeFor("   "))
        assertEquals(WorkTextOutcome.Saved, titleOutcomeFor("  " + "x".repeat(80) + "  "))
        assertEquals(WorkTextOutcome.TooLong, titleOutcomeFor("x".repeat(81)))
    }

    @Test
    fun everySectionResultIsHandled() {
        assertEquals(WorkTextOutcome.Saved, textOutcomeOf(DisassemblyResult.Changed))
        assertEquals(WorkTextOutcome.NotFound, textOutcomeOf(DisassemblyResult.WorkNotFound))
        assertEquals(WorkTextOutcome.NotFound, textOutcomeOf(DisassemblyResult.SectionNotFound))
        assertEquals(WorkTextOutcome.Rejected, textOutcomeOf(DisassemblyResult.Rejected))
    }

    @Test
    fun aSavedTextClosesThePanel() {
        val state = WorkTextState("Candela").started().finished(WorkTextOutcome.Saved)

        assertTrue(state.done)
        assertFalse(state.canSave)
        assertNull(state.error)
    }

    @Test
    fun whileSavingItCannotBeSavedAgain() {
        assertFalse(WorkTextState("Candela").started().canSave)
    }

    @Test
    fun aMissingTargetTurnsSaveOffForGood() {
        val state = WorkTextState("Candela").started().finished(WorkTextOutcome.NotFound)

        assertEquals(WorkTextError.NotFound, state.error)
        assertFalse(state.canSave)
        assertFalse(state.withText("Altro").canSave)
    }

    @Test
    fun theOtherErrorsGoAwayWithANewText() {
        listOf(
            WorkTextOutcome.Empty to WorkTextError.Empty,
            WorkTextOutcome.TooLong to WorkTextError.TooLong,
            WorkTextOutcome.Rejected to WorkTextError.Rejected,
            null to WorkTextError.Unexpected,
        ).forEach { (outcome, error) ->
            val state = WorkTextState("Candela").started().finished(outcome)

            assertEquals(error, state.error)
            assertTrue(state.canSave)
            assertNull(state.withText("Altro").error)
        }
    }
}

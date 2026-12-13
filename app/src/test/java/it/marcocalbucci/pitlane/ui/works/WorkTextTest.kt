package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.rules.ChecklistValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.usecase.ChecklistResult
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

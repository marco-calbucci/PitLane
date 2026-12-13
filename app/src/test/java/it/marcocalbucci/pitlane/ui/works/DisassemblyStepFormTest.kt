package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.StepInput
import it.marcocalbucci.pitlane.domain.rules.DisassemblyError
import it.marcocalbucci.pitlane.domain.rules.DisassemblyValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DisassemblyStepFormTest {

    private val saved = DisassemblyStep(id = "s", sectionId = "a", title = "Testa", notes = null, position = 0)

    private fun saving(title: String = "Testa", notes: String = "") =
        DisassemblyStepState(title = title, notes = notes).started()

    /** The state the panel gets for [title] and [notes], through the rule of the domain. */
    private fun stateFor(title: String, notes: String = ""): DisassemblyStepState {
        val result = when (val check = DisassemblyValidator.validateStep(StepInput(title, notes))) {
            is Validation.Invalid -> DisassemblyResult.Invalid(check.errors)
            is Validation.Valid -> DisassemblyResult.StepSaved(saved)
        }
        return saving(title, notes).finished(result)
    }

    @Test
    fun theTitleIsRequiredAndAtMost80Characters() {
        assertEquals(DisassemblyError.TitleEmpty, stateFor("").titleError)
        assertEquals(DisassemblyError.TitleEmpty, stateFor("   ").titleError)
        assertTrue(stateFor("x".repeat(80)).done)
        assertTrue(stateFor("  " + "x".repeat(80) + "  ").done)
        assertEquals(DisassemblyError.TitleTooLong, stateFor("x".repeat(81)).titleError)
    }

    @Test
    fun theNotesAreOptionalAndHaveNoLimit() {
        assertTrue(stateFor("Testa", "").done)
        assertTrue(stateFor("Testa", "x".repeat(5_000)).done)

        val check = DisassemblyValidator.validateStep(StepInput("Testa", "   "))
        assertNull((check as Validation.Valid).value.notes)
    }

    @Test
    fun aSavedStepClosesThePanel() {
        val state = saving().finished(DisassemblyResult.StepSaved(saved))

        assertTrue(state.done)
        assertFalse(state.canSave)
        assertNull(state.error)
        assertNull(state.titleError)
    }

    @Test
    fun whileSavingItCannotBeSavedAgain() {
        assertFalse(saving().canSave)
    }

    @Test
    fun aMissingTargetTurnsSaveOffForGood() {
        listOf(
            DisassemblyResult.WorkNotFound,
            DisassemblyResult.SectionNotFound,
            DisassemblyResult.StepNotFound,
        ).forEach { result ->
            val state = saving().finished(result)

            assertEquals(StepFormError.NotFound, state.error)
            assertFalse(state.canSave)
            assertFalse(state.withTitle("Altro").canSave)
            assertFalse(state.withNotes("Altro").canSave)
        }
    }

    @Test
    fun theOtherFailuresGoAwayWithANewText() {
        listOf(
            DisassemblyResult.Rejected to StepFormError.Rejected,
            null to StepFormError.Unexpected,
        ).forEach { (result, error) ->
            val state = saving().finished(result)

            assertEquals(error, state.error)
            assertTrue(state.canSave)
            assertNull(state.withTitle("Altro").error)
            assertNull(state.withNotes("Altro").error)
        }
    }

    @Test
    fun theTitleErrorStaysUntilTheTitleChanges() {
        val state = stateFor("")

        assertEquals(DisassemblyError.TitleEmpty, state.withNotes("Coppia 20 Nm").titleError)
        assertNull(state.withTitle("Testa").titleError)
    }

    @Test
    fun theValuesAreKeptAfterAFailure() {
        val state = saving("Testa", "Coppia 20 Nm").finished(DisassemblyResult.Rejected)

        assertEquals("Testa", state.title)
        assertEquals("Coppia 20 Nm", state.notes)
    }

    @Test
    fun aRequestWithoutAStepIsANewOne() {
        assertFalse(DisassemblyStepRequest(token = "t", sectionId = "a").isEdit)
        assertTrue(DisassemblyStepRequest(token = "t", sectionId = "a", stepId = "s").isEdit)
    }
}

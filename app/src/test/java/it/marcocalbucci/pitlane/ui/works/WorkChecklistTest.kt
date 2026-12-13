package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.ChecklistResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkChecklistTest {

    private fun item(id: String, position: Int, done: Boolean = false) =
        ChecklistItem(id = id, workId = "work", text = "Voce $id", isDone = done, position = position)

    private val a = item("a", 0)
    private val b = item("b", 1)
    private val c = item("c", 2)

    private fun loaded(vararg items: ChecklistItem) = WorkChecklistState().withItems(items.toList())

    private fun WorkChecklistState.done(id: String) = rows.first { it.id == id }.done

    @Test
    fun loadingIsNeitherEmptyNorFilled() {
        val state = WorkChecklistState()

        assertNull(state.items)
        assertFalse(state.isEmpty)
        assertTrue(state.rows.isEmpty())
        assertFalse(state.canReorder)
    }

    @Test
    fun anEmptyListIsEmpty() {
        assertTrue(loaded().isEmpty)
    }

    @Test
    fun theArrowsAreOffAtTheEdges() {
        val rows = loaded(a, b, c).rows

        assertEquals(listOf(false, true, true), rows.map { it.canMoveUp })
        assertEquals(listOf(true, true, false), rows.map { it.canMoveDown })
    }

    @Test
    fun reorderingNeedsTwoItems() {
        assertFalse(loaded(a).toggleReordering().reordering)

        val reordering = loaded(a, b).toggleReordering()
        assertTrue(reordering.reordering)
        assertFalse(reordering.toggleReordering().reordering)
    }

    @Test
    fun reorderingClosesBelowTwoItems() {
        val state = loaded(a, b).toggleReordering().withItems(listOf(a))

        assertFalse(state.reordering)
        assertFalse(state.canReorder)
    }

    @Test
    fun aCheckIsShownAtOnceAndASecondTapUndoesIt() {
        var state = loaded(a)
        assertEquals(true, state.doneAfterToggle("a"))

        state = state.toggleStarted("a", true)
        assertTrue(state.done("a"))
        assertEquals(false, state.doneAfterToggle("a"))

        state = state.toggleStarted("a", false)
        assertFalse(state.done("a"))
        assertEquals(2, state.pending.getValue("a").writes)
    }

    @Test
    fun theIntermediateValueDoesNotFlicker() {
        var state = loaded(a).toggleStarted("a", true).toggleStarted("a", false)

        state = state.toggleFinished("a", ChecklistResult.Changed)
            .withItems(listOf(item("a", 0, done = true)))

        assertFalse(state.done("a"))
    }

    @Test
    fun aCheckStaysUntilTheDataShowIt() {
        var state = loaded(a).toggleStarted("a", true).toggleFinished("a", ChecklistResult.Changed)
        assertTrue(state.done("a"))

        state = state.withItems(listOf(item("a", 0, done = true)))

        assertTrue(state.pending.isEmpty())
        assertTrue(state.done("a"))
    }

    @Test
    fun aRefusedCheckGoesBackAndShowsTheError() {
        listOf(ChecklistResult.Rejected, null).forEach { result ->
            val state = loaded(a).toggleStarted("a", true).toggleFinished("a", result)

            assertFalse(state.done("a"))
            assertTrue(state.failed)
            assertFalse(state.actionStarted().failed)
        }
    }

    @Test
    fun aMissingItemIsSilent() {
        assertFalse(isChecklistFailure(ChecklistResult.ItemNotFound))
        assertFalse(isChecklistFailure(ChecklistResult.WorkNotFound))
        assertFalse(isChecklistFailure(ChecklistResult.Changed))
        assertFalse(isChecklistFailure(ChecklistResult.Saved(a)))
        assertTrue(isChecklistFailure(ChecklistResult.Rejected))
        assertTrue(isChecklistFailure(null))
    }

    @Test
    fun aFailureSurvivesALaterSuccess() {
        val state = loaded(a, b)
            .actionFinished(ChecklistResult.Rejected)
            .actionFinished(ChecklistResult.Changed)

        assertTrue(state.failed)
    }

    @Test
    fun theDeletionIsAskedForAnItemThatExists() {
        val asked = loaded(a, b).askDelete("b")

        assertEquals(b, asked.deleteTarget)
        assertNull(asked.dismissDelete().deleteTarget)
        assertNull(asked.withItems(listOf(a)).deleteTarget)
    }

    @Test
    fun onlyTheDeletionOfTheWorkTurnsTheChecklistOff() {
        assertTrue(checklistEnabled(WorkDeletion.Idle))
        assertTrue(checklistEnabled(WorkDeletion.Failed))
        assertFalse(checklistEnabled(WorkDeletion.Checking))
        assertFalse(checklistEnabled(WorkDeletion.Confirm("Pistone", emptyList())))
        assertFalse(checklistEnabled(WorkDeletion.Deleting))
    }
}

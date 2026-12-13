package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkDisassemblyTest {

    private fun section(id: String, position: Int, steps: Int = 0) = SectionWithSteps(
        section = DisassemblySection(id = id, workId = "work", title = "Sezione $id", position = position),
        steps = (0 until steps).map {
            DisassemblyStep(id = "$id$it", sectionId = id, title = "Passo $it", notes = null, position = it)
        },
    )

    private val a = section("a", 0, steps = 2)
    private val b = section("b", 1, steps = 3)
    private val c = section("c", 2)

    private fun loaded(vararg sections: SectionWithSteps) =
        WorkDisassemblyState().withSections(sections.toList())

    @Test
    fun loadingIsNeitherEmptyNorFilled() {
        val state = WorkDisassemblyState()

        assertNull(state.sections)
        assertFalse(state.isEmpty)
        assertTrue(state.rows.isEmpty())
        assertFalse(state.canReorder)
    }

    @Test
    fun anEmptyListIsEmpty() {
        assertTrue(loaded().isEmpty)
    }

    @Test
    fun theStepsAreNumberedFromOneInEverySection() {
        val rows = loaded(a, b, c).rows

        assertEquals(listOf("a", "b", "c"), rows.map { it.id })
        assertEquals(listOf(1, 2), rows[0].steps.map { it.number })
        assertEquals(listOf(1, 2, 3), rows[1].steps.map { it.number })
        assertTrue(rows[2].steps.isEmpty())
    }

    @Test
    fun theArrowsAreOffAtTheEdges() {
        val rows = loaded(a, b, c).rows

        assertEquals(listOf(false, true, true), rows.map { it.canMoveUp })
        assertEquals(listOf(true, true, false), rows.map { it.canMoveDown })
    }

    @Test
    fun reorderingNeedsTwoSections() {
        assertFalse(loaded(a).toggleReordering().reordering)

        val reordering = loaded(a, b).toggleReordering()
        assertTrue(reordering.reordering)
        assertFalse(reordering.toggleReordering().reordering)
    }

    @Test
    fun reorderingClosesBelowTwoSections() {
        val state = loaded(a, b).toggleReordering().withSections(listOf(a))

        assertFalse(state.reordering)
        assertFalse(state.canReorder)
    }

    @Test
    fun theConfirmationCountsTheCurrentSteps() {
        val asked = loaded(a, b).askDelete("b")

        assertEquals(3, asked.deleteTarget?.steps?.size)
        assertEquals(1, asked.withSections(listOf(a, section("b", 1, steps = 1))).deleteTarget?.steps?.size)
        assertNull(asked.dismissDelete().deleteTarget)
        assertNull(asked.withSections(listOf(a)).deleteTarget)
    }

    @Test
    fun theStepArrowsAreOffAtTheEdgesOfTheirSection() {
        val rows = loaded(a, b, section("d", 2, steps = 1)).rows

        assertEquals(listOf(false, true), rows[0].steps.map { it.canMoveUp })
        assertEquals(listOf(true, false), rows[0].steps.map { it.canMoveDown })
        assertEquals(listOf(false, true, true), rows[1].steps.map { it.canMoveUp })
        assertEquals(listOf(true, true, false), rows[1].steps.map { it.canMoveDown })
        assertFalse(rows[2].steps.single().canMoveUp)
        assertFalse(rows[2].steps.single().canMoveDown)
    }

    @Test
    fun reorderingTheStepsNeedsTwoSteps() {
        val state = loaded(a, section("d", 1, steps = 1), section("e", 2))

        assertNull(state.toggleStepReordering("d").reorderingSectionId)
        assertNull(state.toggleStepReordering("e").reorderingSectionId)
        val reordering = state.toggleStepReordering("a")
        assertEquals("a", reordering.reorderingSectionId)
        assertNull(reordering.toggleStepReordering("a").reorderingSectionId)
    }

    @Test
    fun onlyOneReorderModeAtATime() {
        val steps = loaded(a, b).toggleReordering().toggleStepReordering("a")
        assertFalse(steps.reordering)
        assertEquals("a", steps.reorderingSectionId)

        assertEquals("b", steps.toggleStepReordering("b").reorderingSectionId)

        val sections = steps.toggleReordering()
        assertTrue(sections.reordering)
        assertNull(sections.reorderingSectionId)
    }

    @Test
    fun reorderingTheStepsClosesBelowTwoSteps() {
        val state = loaded(a, b).toggleStepReordering("a")

        assertNull(state.withSections(listOf(section("a", 0, steps = 1), b)).reorderingSectionId)
        assertNull(state.withSections(listOf(b)).reorderingSectionId)
        assertNull(state.loadFailure().reorderingSectionId)
    }

    @Test
    fun aMovedStepTakesTheNumberAndTheArrowsOfItsNewPlace() {
        val moved = b.copy(steps = listOf(b.steps[1], b.steps[0], b.steps[2]))
        val state = loaded(a, b).toggleStepReordering("b").withSections(listOf(a, moved))

        val steps = state.rows[1].steps
        assertEquals("b", state.reorderingSectionId)
        assertEquals(listOf("b1", "b0", "b2"), steps.map { it.id })
        assertEquals(listOf(1, 2, 3), steps.map { it.number })
        assertFalse(steps.first().canMoveUp)
        assertTrue(steps.first().canMoveDown)
    }

    @Test
    fun theStepConfirmationFollowsItsStep() {
        val asked = loaded(a, b).askDeleteStep("b1")

        assertEquals("b1", asked.deleteStepTarget?.id)
        assertNull(asked.dismissDeleteStep().deleteStepTarget)
        assertNull(asked.withSections(listOf(a)).deleteStepTarget)
        assertNull(asked.withSections(listOf(a, section("b", 1, steps = 1))).deleteStepTarget)
    }

    @Test
    fun onlyOneConfirmationAtATime() {
        val step = loaded(a, b).askDelete("a").askDeleteStep("b0")
        assertNull(step.deleteTarget)
        assertEquals("b0", step.deleteStepTarget?.id)

        val section = step.askDelete("a")
        assertNull(section.deleteStepTarget)
        assertEquals("a", section.deleteTarget?.id)
    }

    @Test
    fun aMissingTargetIsSilent() {
        listOf(
            DisassemblyResult.Changed,
            DisassemblyResult.WorkNotFound,
            DisassemblyResult.SectionNotFound,
            DisassemblyResult.StepNotFound,
            DisassemblyResult.SectionSaved(a.section),
        ).forEach { assertFalse(isDisassemblyFailure(it)) }
        assertTrue(isDisassemblyFailure(DisassemblyResult.Rejected))
        assertTrue(isDisassemblyFailure(null))
    }

    @Test
    fun aFailureStaysUntilTheNextAction() {
        val state = loaded(a, b)
            .actionFinished(DisassemblyResult.Rejected)
            .actionFinished(DisassemblyResult.Changed)

        assertTrue(state.failed)
        assertFalse(state.actionStarted().failed)
    }

    @Test
    fun onlyTheDeletionOfTheWorkTurnsTheDisassemblyOff() {
        assertTrue(disassemblyEnabled(WorkDeletion.Idle))
        assertTrue(disassemblyEnabled(WorkDeletion.Failed))
        assertFalse(disassemblyEnabled(WorkDeletion.Checking))
        assertFalse(disassemblyEnabled(WorkDeletion.Confirm("Pistone", emptyList())))
        assertFalse(disassemblyEnabled(WorkDeletion.Deleting))
    }
}

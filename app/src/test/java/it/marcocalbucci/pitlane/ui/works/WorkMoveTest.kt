package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.usecase.ChangeWorkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WorkMoveTest {

    private fun folder(id: String, parentId: String? = null, isSystem: Boolean = false) = Folder(
        id = id,
        motorcycleId = "moto",
        parentId = parentId,
        name = id,
        isSystem = isSystem,
        createdAt = Instant.parse("2026-12-13T10:00:00.000Z"),
    )

    /** system > pump; a > a1; b. */
    private val folders = listOf(
        folder("system", isSystem = true),
        folder("pump", parentId = "system"),
        folder("a"),
        folder("a1", parentId = "a"),
        folder("b"),
    )
    private val tree = FolderTree(folders)

    private fun treeWithout(vararg ids: String) = FolderTree(folders.filterNot { it.id in ids })

    private fun rows(tree: FolderTree, current: String) =
        workDestinations(tree, current).map { Triple(it.folderId, it.depth, it.kind) }

    private val selectable = DestinationKind.Selectable
    private val current = DestinationKind.Current
    private val header = DestinationKind.System

    /** Loaded state for a work that is in "b". */
    private fun loaded() = WorkMoveState().withTree(tree, "b")

    @Test
    fun thereIsNoRootRowAndTopFoldersHaveNoIndent() {
        assertEquals(
            listOf(
                Triple("system", 0, header),
                Triple("pump", 1, selectable),
                Triple("a", 0, selectable),
                Triple("a1", 1, selectable),
                Triple("b", 0, current),
            ),
            rows(tree, "b"),
        )
    }

    @Test
    fun theSystemFolderIsHiddenWithoutSubfolders() {
        assertFalse(rows(treeWithout("pump"), "b").any { it.first == "system" })
    }

    @Test
    fun theSubfoldersOfTheCurrentFolderStayAvailable() {
        val state = WorkMoveState().withTree(tree, "a")

        assertEquals("a1", state.select("a1").selected)
        assertNull(state.select("a").selected)
    }

    @Test
    fun aWorkWithoutAlternativesHasNowhereToGo() {
        val alone = FolderTree(listOf(folder("system", isSystem = true), folder("b")))
        val state = WorkMoveState().withTree(alone, "b")

        assertTrue(state.hasNoDestination)
        assertFalse(state.canConfirm)
        assertFalse(WorkMoveState().hasNoDestination)
    }

    @Test
    fun onlySelectableRowsCanBeChosen() {
        val state = loaded()

        assertEquals(state, state.select("b"))
        assertEquals(state, state.select("system"))
        assertEquals(state, state.select("other"))
        assertTrue(state.select("a").canConfirm)
    }

    @Test
    fun everyMoveResultHasItsError() {
        fun invalid(reason: DestinationError) = ChangeWorkResult.InvalidDestination(reason)
        val expected = listOf(
            ChangeWorkResult.Changed to null,
            ChangeWorkResult.WorkNotFound to WorkMoveError.WorkGone,
            invalid(DestinationError.NotFound) to WorkMoveError.DestinationGone,
            invalid(DestinationError.OtherMotorcycle) to WorkMoveError.DestinationOtherMotorcycle,
            invalid(DestinationError.SystemFolder) to WorkMoveError.DestinationSystem,
            invalid(DestinationError.Cycle) to WorkMoveError.Unexpected,
            ChangeWorkResult.Rejected to WorkMoveError.Rejected,
            null to WorkMoveError.Unexpected,
        )

        expected.forEach { (result, error) -> assertEquals(error, workMoveErrorOf(result)) }
    }

    @Test
    fun aMoveClosesThePanel() {
        val done = loaded().select("a").started().finished(ChangeWorkResult.Changed)

        assertTrue(done.done)
        assertNull(done.error)
        assertFalse(done.canConfirm)
    }

    @Test
    fun aRefusedDestinationMustBeChosenAgain() {
        DestinationError.entries.forEach { reason ->
            val failed = loaded().select("a").started()
                .finished(ChangeWorkResult.InvalidDestination(reason))

            assertNull(failed.selected)
            assertFalse(failed.canConfirm)
        }
    }

    @Test
    fun aRejectedOrUnexpectedFailureCanBeRetried() {
        val moving = loaded().select("a").started()

        listOf(ChangeWorkResult.Rejected, null).forEach { result ->
            val failed = moving.finished(result)
            assertEquals("a", failed.selected)
            assertTrue(failed.canConfirm)
        }
    }

    @Test
    fun aMissingWorkBlocksThePanel() {
        val failed = loaded().select("a").started().finished(ChangeWorkResult.WorkNotFound)

        assertTrue(failed.isBlocked)
        assertNull(failed.selected)
        assertFalse(failed.canConfirm)
    }

    @Test
    fun aSecondTapDoesNothingWhileMoving() {
        val moving = loaded().select("a").started()

        assertFalse(moving.canConfirm)
        assertEquals(moving, moving.select("a1"))
    }

    @Test
    fun aDestinationGoneUnderThePanelIsDropped() {
        val state = loaded().select("a1").withTree(treeWithout("a1"), "b")

        assertNull(state.selected)
        assertEquals(WorkMoveError.DestinationGone, state.error)
        assertFalse(state.canConfirm)
    }

    @Test
    fun whileMovingTheResultDecides() {
        val moving = loaded().select("a1").started().withTree(treeWithout("a1"), "b")
        assertEquals("a1", moving.selected)
        assertNull(moving.error)

        assertNull(moving.finished(ChangeWorkResult.Rejected).selected)
    }

    @Test
    fun aTreeThatCannotBeReadBlocksThePanel() {
        val state = WorkMoveState().loadFailed()

        assertEquals(WorkMoveError.LoadFailed, state.error)
        assertTrue(state.isBlocked)
        assertFalse(state.canConfirm)
    }
}

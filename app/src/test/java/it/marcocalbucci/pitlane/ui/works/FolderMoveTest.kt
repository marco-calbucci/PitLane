package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.usecase.MoveFolderResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FolderMoveTest {

    private fun folder(id: String, parentId: String? = null, isSystem: Boolean = false) = Folder(
        id = id,
        motorcycleId = "moto",
        parentId = parentId,
        name = id,
        isSystem = isSystem,
        createdAt = Instant.parse("2026-12-13T10:00:00.000Z"),
    )

    private val system = folder("system", isSystem = true)

    /** system > pump; a > a1 > a11; b. */
    private val folders = listOf(
        system,
        folder("pump", parentId = "system"),
        folder("a"),
        folder("a1", parentId = "a"),
        folder("a11", parentId = "a1"),
        folder("b"),
    )
    private val tree = FolderTree(folders)

    private fun treeWithout(vararg ids: String) = FolderTree(folders.filterNot { it.id in ids })

    private fun rows(tree: FolderTree, folderId: String) =
        moveDestinations(tree, folderId)!!.map { Triple(it.folderId, it.depth, it.kind) }

    private val selectable = DestinationKind.Selectable
    private val current = DestinationKind.Current
    private val header = DestinationKind.System

    /** Loaded state for moving "b", which is in the root. */
    private fun loaded() = FolderMoveState().withTree(tree, "b")

    // 1. The tree: root, subfolders, order and depth.
    @Test
    fun theRootComesFirstThenTheTreeInFolderOrder() {
        assertEquals(
            listOf(
                Triple(null, 0, current),
                Triple("system", 1, header),
                Triple("pump", 2, selectable),
                Triple("a", 1, selectable),
                Triple("a1", 2, selectable),
                Triple("a11", 3, selectable),
            ),
            rows(tree, "b"),
        )
    }

    // 2. Neither the moved folder nor anything below it.
    @Test
    fun theMovedFolderAndItsDescendantsAreLeftOut() {
        assertEquals(
            listOf(
                Triple(null, 0, current),
                Triple("system", 1, header),
                Triple("pump", 2, selectable),
                Triple("b", 1, selectable),
            ),
            rows(tree, "a"),
        )
    }

    // 3. The current position is shown but not selectable.
    @Test
    fun theCurrentParentIsMarkedAndTheRootBecomesSelectable() {
        assertEquals(
            listOf(
                Triple(null, 0, selectable),
                Triple("system", 1, header),
                Triple("pump", 2, selectable),
                Triple("a", 1, current),
                Triple("b", 1, selectable),
            ),
            rows(tree, "a1"),
        )
    }

    // 4. "Manutenzioni".
    @Test
    fun theSystemFolderIsHiddenWithoutVisibleSubfolders() {
        val rows = rows(treeWithout("pump"), "b")

        assertFalse(rows.any { it.first == "system" })
    }

    @Test
    fun theSystemFolderIsTheCurrentPositionEvenWithNothingElseInside() {
        assertEquals(
            listOf(
                Triple(null, 0, selectable),
                Triple("system", 1, current),
                Triple("a", 1, selectable),
                Triple("a1", 2, selectable),
                Triple("a11", 3, selectable),
                Triple("b", 1, selectable),
            ),
            rows(tree, "pump"),
        )
    }

    @Test
    fun anUnknownFolderHasNoDestinations() {
        assertNull(moveDestinations(tree, "other"))
    }

    @Test
    fun aFolderAloneInTheRootHasNowhereToGo() {
        val state = FolderMoveState().withTree(FolderTree(listOf(system, folder("b"))), "b")

        assertTrue(state.hasNoDestination)
        assertFalse(state.canConfirm)
        assertFalse(FolderMoveState().hasNoDestination)
    }

    // 5. Selection.
    @Test
    fun onlySelectableRowsCanBeChosen() {
        val state = loaded()
        assertFalse(state.canConfirm)
        assertEquals(state, state.select(null)) // the current position
        assertEquals(state, state.select("system"))
        assertEquals(state, state.select("b"))
        assertEquals(state, state.select("other"))

        assertEquals(MoveTarget("a"), state.select("a").selected)
        assertTrue(state.select("a").canConfirm)
    }

    @Test
    fun theRootIsAChoiceLikeTheOthers() {
        val state = FolderMoveState().withTree(tree, "a1").select(null)

        assertEquals(MoveTarget(null), state.selected)
        assertTrue(state.canConfirm)
    }

    // 6. Every outcome of MoveFolder.
    @Test
    fun everyMoveResultHasItsError() {
        fun invalid(reason: DestinationError) = MoveFolderResult.InvalidDestination(reason)
        val expected = listOf(
            MoveFolderResult.Moved to null,
            MoveFolderResult.FolderNotFound to FolderMoveError.FolderGone,
            MoveFolderResult.NotAllowed to FolderMoveError.SystemFolder,
            invalid(DestinationError.NotFound) to FolderMoveError.DestinationGone,
            invalid(DestinationError.OtherMotorcycle) to FolderMoveError.DestinationOtherMotorcycle,
            invalid(DestinationError.SystemFolder) to FolderMoveError.DestinationSystem,
            invalid(DestinationError.Cycle) to FolderMoveError.DestinationCycle,
            MoveFolderResult.Rejected to FolderMoveError.Rejected,
        )

        expected.forEach { (result, error) -> assertEquals(error, moveErrorOf(result)) }
    }

    @Test
    fun aMoveClosesThePanel() {
        val done = loaded().select("a").started().finished(MoveFolderResult.Moved)

        assertTrue(done.done)
        assertNull(done.error)
        assertFalse(done.canConfirm)
    }

    @Test
    fun aRefusedDestinationMustBeChosenAgain() {
        val failed = loaded().select("a").started()
            .finished(MoveFolderResult.InvalidDestination(DestinationError.Cycle))

        assertNull(failed.selected)
        assertEquals(FolderMoveError.DestinationCycle, failed.error)
        assertFalse(failed.canConfirm)
        assertNull(failed.select("a1").error)
    }

    @Test
    fun aRejectedOrUnexpectedFailureCanBeRetried() {
        val moving = loaded().select("a").started()

        val rejected = moving.finished(MoveFolderResult.Rejected)
        assertEquals(FolderMoveError.Rejected, rejected.error)
        assertTrue(rejected.canConfirm)

        val unexpected = moving.finished(null)
        assertEquals(FolderMoveError.Unexpected, unexpected.error)
        assertTrue(unexpected.canConfirm)
    }

    @Test
    fun aMissingOrSystemFolderBlocksThePanel() {
        val moving = loaded().select("a").started()

        listOf(MoveFolderResult.FolderNotFound, MoveFolderResult.NotAllowed).forEach { result ->
            val failed = moving.finished(result)
            assertTrue(failed.isBlocked)
            assertNull(failed.selected)
            assertFalse(failed.canConfirm)
        }
    }

    // 7. Double tap.
    @Test
    fun aSecondTapDoesNothingWhileMoving() {
        val moving = loaded().select("a").started()

        assertFalse(moving.canConfirm)
        assertEquals(moving, moving.select("a1"))
    }

    // 8. The tree changes under the panel.
    @Test
    fun aDestinationGoneBeforeTheConfirmationIsDropped() {
        val state = loaded().select("a11").withTree(treeWithout("a11"), "b")

        assertNull(state.selected)
        assertEquals(FolderMoveError.DestinationGone, state.error)
        assertFalse(state.canConfirm)
    }

    @Test
    fun aChangeElsewhereKeepsTheChoice() {
        val state = loaded().select("a").withTree(treeWithout("a11"), "b")

        assertEquals(MoveTarget("a"), state.selected)
        assertNull(state.error)
    }

    @Test
    fun whileMovingTheResultDecides() {
        val moving = loaded().select("a11").started().withTree(treeWithout("a11"), "b")
        assertEquals(MoveTarget("a11"), moving.selected)
        assertNull(moving.error)

        val rejected = moving.finished(MoveFolderResult.Rejected)
        assertNull(rejected.selected)
        assertFalse(rejected.canConfirm)
    }

    @Test
    fun theMovedFolderDisappearingBlocksThePanel() {
        val state = loaded().select("a").withTree(treeWithout("b"), "b")

        assertEquals(FolderMoveError.FolderGone, state.error)
        assertTrue(state.isBlocked)
        assertFalse(state.canConfirm)
    }

    @Test
    fun aTreeThatCannotBeReadBlocksThePanel() {
        val state = FolderMoveState().loadFailed()

        assertEquals(FolderMoveError.LoadFailed, state.error)
        assertTrue(state.isBlocked)
    }
}

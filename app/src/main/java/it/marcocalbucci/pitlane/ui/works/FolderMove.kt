package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.usecase.MoveFolderResult
import java.io.Serializable

// Pure logic of "Sposta": no Android dependencies.

/** What the move panel works on, captured at opening like [FolderNameRequest]. */
data class FolderMoveRequest(
    val token: String,
    val motorcycleId: String,
    val folderId: String,
    val name: String,
) : Serializable

enum class DestinationKind {
    Selectable,

    /** Where the folder already is: shown, not selectable. */
    Current,

    /** The system folder: only a header for its subfolders. */
    System,
}

/** One row of the destination tree. The root has a null [folderId] and [name]: the panel names it. */
data class FolderDestination(
    val folderId: String?,
    val name: String?,
    val depth: Int,
    val kind: DestinationKind,
)

/** The chosen destination; a null [folderId] is the root, so it differs from "nothing chosen". */
data class MoveTarget(val folderId: String?)

/**
 * The rows of the panel: the root, then the tree in the order of the folders. The moved folder and
 * everything below it are left out. The system folder appears only if it has visible subfolders or
 * the moved folder is in it. Null if [folderId] does not exist.
 */
fun moveDestinations(tree: FolderTree, folderId: String): List<FolderDestination>? {
    val moved = tree.find(folderId) ?: return null
    val rootKind = if (moved.parentId == null) DestinationKind.Current else DestinationKind.Selectable
    val rows = mutableListOf(FolderDestination(folderId = null, name = null, depth = 0, kind = rootKind))
    // The moved folder counts as visited, so its whole subtree is never walked.
    val visited = hashSetOf(folderId)

    fun walk(parentId: String?, depth: Int) {
        tree.children(parentId).forEach { child ->
            if (!visited.add(child.id)) return@forEach
            val kind = when {
                child.id == moved.parentId -> DestinationKind.Current
                child.isSystem -> DestinationKind.System
                else -> DestinationKind.Selectable
            }
            val index = rows.size
            rows.add(FolderDestination(folderId = child.id, name = child.name, depth = depth, kind = kind))
            walk(child.id, depth + 1)
            // A system header with nothing under it is only noise.
            if (kind == DestinationKind.System && rows.size == index + 1) rows.removeAt(index)
        }
    }
    walk(parentId = null, depth = 1)
    return rows
}

/** A [blocking] error cannot be solved by choosing again: the panel can only be closed. */
enum class FolderMoveError(val blocking: Boolean = false) {
    FolderGone(blocking = true),
    SystemFolder(blocking = true),
    LoadFailed(blocking = true),
    DestinationGone,
    DestinationOtherMotorcycle,
    DestinationSystem,
    DestinationCycle,
    Rejected,
    Unexpected,
}

/** Null when the folder has been moved. */
fun moveErrorOf(result: MoveFolderResult): FolderMoveError? = when (result) {
    MoveFolderResult.Moved -> null
    MoveFolderResult.FolderNotFound -> FolderMoveError.FolderGone
    MoveFolderResult.NotAllowed -> FolderMoveError.SystemFolder
    is MoveFolderResult.InvalidDestination -> when (result.reason) {
        DestinationError.NotFound -> FolderMoveError.DestinationGone
        DestinationError.OtherMotorcycle -> FolderMoveError.DestinationOtherMotorcycle
        DestinationError.SystemFolder -> FolderMoveError.DestinationSystem
        DestinationError.Cycle -> FolderMoveError.DestinationCycle
    }
    MoveFolderResult.Rejected -> FolderMoveError.Rejected
}

data class FolderMoveState(
    /** Null while loading. */
    val destinations: List<FolderDestination>? = null,
    val selected: MoveTarget? = null,
    val error: FolderMoveError? = null,
    val moving: Boolean = false,
    val done: Boolean = false,
) {
    val isBlocked: Boolean get() = error?.blocking == true

    /** Loaded, and there is nowhere else to go. */
    val hasNoDestination: Boolean
        get() = destinations != null && destinations.none { it.kind == DestinationKind.Selectable }

    val canConfirm: Boolean get() = !moving && !done && !isBlocked && selected != null

    /**
     * A new tree. A chosen destination that is no longer selectable is dropped, but not while the
     * move is running: then the result decides.
     */
    fun withTree(tree: FolderTree, folderId: String): FolderMoveState {
        if (done) return this
        val rows = moveDestinations(tree, folderId)
        if (rows == null) {
            return if (moving) {
                this
            } else {
                copy(destinations = emptyList(), selected = null, error = FolderMoveError.FolderGone)
            }
        }
        val updated = copy(destinations = rows)
        val target = selected
        return if (moving || target == null || updated.isSelectable(target)) {
            updated
        } else {
            updated.copy(selected = null, error = FolderMoveError.DestinationGone)
        }
    }

    /** The tree cannot be read. */
    fun loadFailed(): FolderMoveState =
        if (done) {
            this
        } else {
            copy(destinations = destinations.orEmpty(), selected = null, error = FolderMoveError.LoadFailed)
        }

    fun select(folderId: String?): FolderMoveState {
        val target = MoveTarget(folderId)
        if (moving || done || isBlocked || !isSelectable(target)) return this
        return copy(selected = target, error = null)
    }

    fun started(): FolderMoveState = copy(moving = true, error = null)

    /** A null [result] is an unexpected failure. */
    fun finished(result: MoveFolderResult?): FolderMoveState {
        val failure = if (result == null) FolderMoveError.Unexpected else moveErrorOf(result)
            ?: return copy(moving = false, done = true, error = null)
        // A refused destination is not proposed again; after the other failures it can be retried.
        val keepSelection = !failure.blocking && result !is MoveFolderResult.InvalidDestination
        return copy(
            moving = false,
            error = failure,
            selected = selected?.takeIf { keepSelection && isSelectable(it) },
        )
    }

    private fun isSelectable(target: MoveTarget): Boolean =
        destinations.orEmpty().any { it.folderId == target.folderId && it.kind == DestinationKind.Selectable }
}

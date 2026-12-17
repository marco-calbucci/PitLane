package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.usecase.ChangeWorkResult
import java.io.Serializable

// Pure logic of "Sposta" for a work: no Android dependencies.

/** What the move panel works on, captured at opening like [FolderMoveRequest]. */
data class WorkMoveRequest(
    val token: String,
    val motorcycleId: String,
    val workId: String,
    val title: String,
    /** The folder that holds the work when the panel opens. */
    val folderId: String,
) : Serializable

/**
 * The rows of the panel: the tree in the order of the folders, root folders at depth 0. There is no
 * root row, because a work cannot stay there. The system folder is only a header for its subfolders
 * and appears only if it has some. A null [currentFolderId] (work not created yet) marks no row
 * as current.
 */
fun workDestinations(tree: FolderTree, currentFolderId: String?): List<FolderDestination> {
    val rows = mutableListOf<FolderDestination>()
    val visited = hashSetOf<String>()

    fun walk(parentId: String?, depth: Int) {
        tree.children(parentId).forEach { child ->
            if (!visited.add(child.id)) return@forEach
            val kind = when {
                child.isSystem -> DestinationKind.System
                child.id == currentFolderId -> DestinationKind.Current
                else -> DestinationKind.Selectable
            }
            val index = rows.size
            rows.add(FolderDestination(folderId = child.id, name = child.name, depth = depth, kind = kind))
            walk(child.id, depth + 1)
            // A system header with nothing under it is only noise.
            if (kind == DestinationKind.System && rows.size == index + 1) rows.removeAt(index)
        }
    }
    walk(parentId = null, depth = 0)
    return rows
}

/** A [blocking] error cannot be solved by choosing again: the panel can only be closed. */
enum class WorkMoveError(val blocking: Boolean = false) {
    WorkGone(blocking = true),
    LoadFailed(blocking = true),
    DestinationGone,
    DestinationOtherMotorcycle,
    DestinationSystem,
    Rejected,
    Unexpected,
}

/** Null when the work has been moved; a null [result] is an unexpected failure. */
fun workMoveErrorOf(result: ChangeWorkResult?): WorkMoveError? = when (result) {
    ChangeWorkResult.Changed -> null
    ChangeWorkResult.WorkNotFound -> WorkMoveError.WorkGone
    is ChangeWorkResult.InvalidDestination -> when (result.reason) {
        DestinationError.NotFound -> WorkMoveError.DestinationGone
        DestinationError.OtherMotorcycle -> WorkMoveError.DestinationOtherMotorcycle
        DestinationError.SystemFolder -> WorkMoveError.DestinationSystem
        // A work has no descendants: it cannot happen.
        DestinationError.Cycle -> WorkMoveError.Unexpected
    }
    ChangeWorkResult.Rejected -> WorkMoveError.Rejected
    null -> WorkMoveError.Unexpected
}

data class WorkMoveState(
    /** Null while loading. */
    val destinations: List<FolderDestination>? = null,
    /** Id of the chosen folder. */
    val selected: String? = null,
    val error: WorkMoveError? = null,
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
    fun withTree(tree: FolderTree, currentFolderId: String): WorkMoveState {
        if (done) return this
        val updated = copy(destinations = workDestinations(tree, currentFolderId))
        val target = selected
        return if (moving || target == null || updated.isSelectable(target)) {
            updated
        } else {
            updated.copy(selected = null, error = WorkMoveError.DestinationGone)
        }
    }

    /** The tree cannot be read. */
    fun loadFailed(): WorkMoveState =
        if (done) {
            this
        } else {
            copy(destinations = destinations.orEmpty(), selected = null, error = WorkMoveError.LoadFailed)
        }

    fun select(folderId: String): WorkMoveState {
        if (moving || done || isBlocked || !isSelectable(folderId)) return this
        return copy(selected = folderId, error = null)
    }

    fun started(): WorkMoveState = copy(moving = true, error = null)

    /** A null [result] is an unexpected failure. */
    fun finished(result: ChangeWorkResult?): WorkMoveState {
        val failure = workMoveErrorOf(result)
            ?: return copy(moving = false, done = true, error = null)
        // A refused destination is not proposed again; after the other failures it can be retried.
        val keepSelection = !failure.blocking && result !is ChangeWorkResult.InvalidDestination
        return copy(
            moving = false,
            error = failure,
            selected = selected?.takeIf { keepSelection && isSelectable(it) },
        )
    }

    private fun isSelectable(folderId: String): Boolean =
        destinations.orEmpty().any { it.folderId == folderId && it.kind == DestinationKind.Selectable }
}

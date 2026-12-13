package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.ChecklistResult

// Pure logic of the work checklist: no Android dependencies.

/** A check not yet seen in the observed data; [writes] are the ones still running for the item. */
data class PendingDone(val done: Boolean, val writes: Int)

data class ChecklistRow(
    val id: String,
    val text: String,
    val done: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

/** [items] is null until the first emission. */
data class WorkChecklistState(
    val items: List<ChecklistItem>? = null,
    val pending: Map<String, PendingDone> = emptyMap(),
    val reordering: Boolean = false,
    val deleteId: String? = null,
    val failed: Boolean = false,
    val loadFailed: Boolean = false,
) {
    val isEmpty: Boolean get() = items?.isEmpty() == true

    /** "Riordina" / "Fine" exists only from two items on. */
    val canReorder: Boolean get() = (items?.size ?: 0) >= 2

    /** The item waiting for the confirmation of its deletion. */
    val deleteTarget: ChecklistItem? get() = items?.firstOrNull { it.id == deleteId }

    val rows: List<ChecklistRow>
        get() {
            val list = items.orEmpty()
            return list.mapIndexed { index, item ->
                ChecklistRow(
                    id = item.id,
                    text = item.text,
                    done = pending[item.id]?.done ?: item.isDone,
                    canMoveUp = index > 0,
                    canMoveDown = index < list.lastIndex,
                )
            }
        }

    fun withItems(value: List<ChecklistItem>): WorkChecklistState {
        val byId = value.associateBy { it.id }
        return copy(
            items = value,
            loadFailed = false,
            pending = pending.filter { (id, check) ->
                val stored = byId[id]
                stored != null && (check.writes > 0 || stored.isDone != check.done)
            },
            reordering = reordering && value.size >= 2,
            deleteId = deleteId?.takeIf { it in byId },
        )
    }

    fun loadFailure(): WorkChecklistState = copy(loadFailed = true, reordering = false)

    /** The value a tap on the item asks for, from what is shown; null if the item is gone. */
    fun doneAfterToggle(id: String): Boolean? = rows.firstOrNull { it.id == id }?.let { !it.done }

    /** The check is shown at once, so a second tap starts from it and is not lost. */
    fun toggleStarted(id: String, done: Boolean): WorkChecklistState {
        val writes = (pending[id]?.writes ?: 0) + 1
        return copy(pending = pending + (id to PendingDone(done, writes)), failed = false)
    }

    fun toggleFinished(id: String, result: ChecklistResult?): WorkChecklistState {
        val failure = isChecklistFailure(result)
        val check = pending[id]
        val next = when {
            check == null -> pending
            failure -> pending - id
            else -> {
                val left = check.writes - 1
                val stored = items?.firstOrNull { it.id == id }
                if (left == 0 && (stored == null || stored.isDone == check.done)) {
                    pending - id
                } else {
                    pending + (id to check.copy(writes = left))
                }
            }
        }
        return copy(pending = next, failed = failed || failure)
    }

    fun toggleReordering(): WorkChecklistState = copy(reordering = !reordering && canReorder)

    fun askDelete(id: String): WorkChecklistState = copy(deleteId = id, failed = false)

    fun dismissDelete(): WorkChecklistState = copy(deleteId = null)

    /** A new action of the user: the old error goes away. */
    fun actionStarted(): WorkChecklistState = copy(failed = false)

    /** End of a move or of a deletion. */
    fun actionFinished(result: ChecklistResult?): WorkChecklistState =
        copy(failed = failed || isChecklistFailure(result))
}

/**
 * A null [result] is an unexpected failure. A missing item or work is silent: the observed list
 * updates itself.
 */
fun isChecklistFailure(result: ChecklistResult?): Boolean = when (result) {
    is ChecklistResult.Saved,
    ChecklistResult.Changed,
    ChecklistResult.ItemNotFound,
    ChecklistResult.WorkNotFound,
    -> false

    ChecklistResult.Rejected, is ChecklistResult.Invalid, null -> true
}

/** The checklist stops only while the work is being deleted: its status does not matter. */
fun checklistEnabled(deletion: WorkDeletion): Boolean = !deletion.isBusy

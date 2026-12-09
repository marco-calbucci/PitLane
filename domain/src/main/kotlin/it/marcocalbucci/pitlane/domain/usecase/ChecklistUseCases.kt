package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.repository.ChecklistRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.ChecklistError
import it.marcocalbucci.pitlane.domain.rules.ChecklistValidator
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.domain.rules.Reorder
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import kotlinx.coroutines.flow.Flow

/**
 * Results of the checklist use cases. They work on any live work, done or archived ones included,
 * and never touch the status of the work.
 */
sealed interface ChecklistResult {
    data class Saved(val item: ChecklistItem) : ChecklistResult

    data object Changed : ChecklistResult

    data class Invalid(val errors: List<ChecklistError>) : ChecklistResult

    data object WorkNotFound : ChecklistResult

    data object ItemNotFound : ChecklistResult

    /** The repository refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : ChecklistResult
}

class ObserveChecklist(private val checklist: ChecklistRepository) {
    operator fun invoke(workId: String): Flow<List<ChecklistItem>> = checklist.observeByWork(workId)
}

/** Adds an unchecked item at the end of the checklist. */
class AddChecklistItem(
    private val works: WorkRepository,
    private val checklist: ChecklistRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String, text: String): ChecklistResult {
        works.find(workId) ?: return ChecklistResult.WorkNotFound
        val value = when (val result = ChecklistValidator.validate(text)) {
            is Validation.Invalid -> return ChecklistResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val item = ChecklistItem(
            id = ids.newId(),
            workId = workId,
            text = value,
            isDone = false,
            position = checklist.listByWork(workId).size,
        )
        return if (checklist.insert(item, time.now())) ChecklistResult.Saved(item) else ChecklistResult.Rejected
    }
}

/** Changes the text of an item. The same text (after trimming) writes nothing. */
class UpdateChecklistItem(
    private val checklist: ChecklistRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(itemId: String, text: String): ChecklistResult {
        val item = checklist.find(itemId) ?: return ChecklistResult.ItemNotFound
        val value = when (val result = ChecklistValidator.validate(text)) {
            is Validation.Invalid -> return ChecklistResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (value == item.text) return ChecklistResult.Saved(item)
        return if (checklist.updateText(itemId, value, time.now())) {
            ChecklistResult.Saved(item.copy(text = value))
        } else {
            ChecklistResult.Rejected
        }
    }
}

/** Checks or unchecks an item. The same value writes nothing. */
class SetChecklistItemDone(
    private val checklist: ChecklistRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(itemId: String, done: Boolean): ChecklistResult {
        val item = checklist.find(itemId) ?: return ChecklistResult.ItemNotFound
        if (item.isDone == done) return ChecklistResult.Changed
        return if (checklist.setDone(itemId, done, time.now())) ChecklistResult.Changed else ChecklistResult.Rejected
    }
}

class DeleteChecklistItem(
    private val checklist: ChecklistRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(itemId: String): ChecklistResult {
        checklist.find(itemId) ?: return ChecklistResult.ItemNotFound
        return if (checklist.softDelete(itemId, time.now())) ChecklistResult.Changed else ChecklistResult.Rejected
    }
}

/** Moves an item one place up or down; at the edges it writes nothing. */
class MoveChecklistItem(
    private val checklist: ChecklistRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(itemId: String, direction: MoveDirection): ChecklistResult {
        val item = checklist.find(itemId) ?: return ChecklistResult.ItemNotFound
        val items = checklist.listByWork(item.workId)
        val index = items.indexOfFirst { it.id == itemId }
        if (index < 0) return ChecklistResult.ItemNotFound
        val moved = Reorder.move(items, index, direction) ?: return ChecklistResult.Changed
        return if (checklist.reorder(item.workId, moved.map { it.id }, time.now())) {
            ChecklistResult.Changed
        } else {
            ChecklistResult.Rejected
        }
    }
}

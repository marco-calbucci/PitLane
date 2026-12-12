package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the checklist of a work. Only live rows are returned, ordered by
 * `position, id`. No method reads or writes the status of the work.
 *
 * Contract for the implementation (6b-2): every write that returns a Boolean repeats its checks
 * inside the transaction and returns false, writing nothing, if they no longer hold. Positions of
 * the work stay contiguous `0..n`. When `softDelete` or `reorder` renumbers the items, `updated_at`
 * is set to `now` only on the rows that are moved (and, for `softDelete`, on the deleted row): the
 * rows that keep their position keep their `updated_at`.
 */
interface ChecklistRepository {
    fun observeByWork(workId: String): Flow<List<ChecklistItem>>

    suspend fun listByWork(workId: String): List<ChecklistItem>

    suspend fun find(id: String): ChecklistItem?

    /** False if the work is no longer live. */
    suspend fun insert(item: ChecklistItem, now: Instant): Boolean

    /** False if the item no longer exists. */
    suspend fun updateText(id: String, text: String, now: Instant): Boolean

    /** False if the item no longer exists. */
    suspend fun setDone(id: String, isDone: Boolean, now: Instant): Boolean

    /** Logical deletion; the remaining items of the work get positions `0..n` in the same transaction. */
    suspend fun softDelete(id: String, now: Instant): Boolean

    /**
     * Assigns position = index of [orderedIds]. False if [orderedIds] is not exactly the set of the
     * live items of the work.
     */
    suspend fun reorder(workId: String, orderedIds: List<String>, now: Instant): Boolean
}

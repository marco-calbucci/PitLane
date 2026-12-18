package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.repository.ChecklistRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [ChecklistRepository]. Only live rows are returned.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats its checks and
 * returns `false`, writing nothing, if they no longer hold. A write that would change nothing
 * (same text, same done flag, same order) returns `true` without writing, so `updated_at` stays.
 * An SQL exception rolls everything back and is rethrown.
 *
 * `insert` ignores `item.position`: the new item goes at the end, at the number of live items of
 * the work counted inside the transaction. `softDelete` and `reorder` set `updated_at` only on the
 * rows whose position changes (and `softDelete` on the deleted row).
 */
class SqlDelightChecklistRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : ChecklistRepository {
    private val queries = database.workChecklistItemQueries

    override fun observeByWork(workId: String): Flow<List<ChecklistItem>> =
        queries.selectByWork(workId, ::toChecklistItem).asFlow().mapToList(ioContext)

    override suspend fun listByWork(workId: String): List<ChecklistItem> = withContext(ioContext) {
        queries.selectByWork(workId, ::toChecklistItem).executeAsList()
    }

    override suspend fun find(id: String): ChecklistItem? = withContext(ioContext) {
        queries.selectLiveById(id, ::toChecklistItem).executeAsOneOrNull()
    }

    override suspend fun insert(item: ChecklistItem, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (database.workQueries.countLiveById(item.workId).executeAsOne() == 0L) {
                return@transactionWithResult false
            }
            val position = queries.countLiveByWork(item.workId).executeAsOne()
            queries.insert(
                item.id,
                item.workId,
                item.text,
                if (item.isDone) 1L else 0L,
                position,
                timestamp,
                timestamp,
                null,
            )
            true
        }
    }

    override suspend fun updateText(id: String, text: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val item = queries.selectLiveById(id, ::toChecklistItem).executeAsOneOrNull()
                ?: return@transactionWithResult false
            if (item.text != text) queries.updateText(text, timestamp, id)
            true
        }
    }

    override suspend fun setDone(id: String, isDone: Boolean, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val item = queries.selectLiveById(id, ::toChecklistItem).executeAsOneOrNull()
                ?: return@transactionWithResult false
            if (item.isDone != isDone) queries.setDone(if (isDone) 1L else 0L, timestamp, id)
            true
        }
    }

    override suspend fun softDelete(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val item = queries.selectLiveById(id, ::toChecklistItem).executeAsOneOrNull()
                ?: return@transactionWithResult false
            queries.softDelete(timestamp, id)
            compactPositions(livePositions(item.workId)) { movedId, position ->
                queries.updatePosition(position.toLong(), timestamp, movedId)
            }
            true
        }
    }

    override suspend fun reorder(workId: String, orderedIds: List<String>, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                if (database.workQueries.countLiveById(workId).executeAsOne() == 0L) {
                    return@transactionWithResult false
                }
                applyOrder(livePositions(workId), orderedIds) { movedId, position ->
                    queries.updatePosition(position.toLong(), timestamp, movedId)
                }
            }
        }

    private fun livePositions(workId: String): List<PositionedId> =
        queries.selectByWork(workId, ::toChecklistItem).executeAsList().map { PositionedId(it.id, it.position) }
}

@Suppress("LongParameterList", "UNUSED_PARAMETER")
internal fun toChecklistItem(
    id: String,
    workId: String,
    text: String,
    isDone: Long,
    position: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): ChecklistItem = ChecklistItem(id, workId, text, isDone != 0L, position.toInt())

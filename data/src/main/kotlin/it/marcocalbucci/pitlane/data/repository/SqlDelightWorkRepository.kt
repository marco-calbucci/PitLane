package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.WorkDeletionPlan
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [WorkRepository]. Only live rows are returned; archived works are
 * live (they are hidden only by `observeByFolder` and `observePending`).
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats its checks (live
 * work, live motorcycle, valid destination folder through [FolderRules.destinationError]) and
 * returns `false`, writing nothing, if they no longer hold. A write that would change nothing
 * (same status, same folder, same archive state, identical attribute) returns `true` without
 * writing, so their `updated_at` stays. `update` always rewrites the work row and its
 * `updated_at`; only unchanged attributes are skipped. An SQL exception (foreign key, CHECK,
 * primary key) rolls everything back and is rethrown.
 *
 * `update`, `move`, `setStatus` and `setArchived` also work on archived works.
 */
class SqlDelightWorkRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : WorkRepository {
    private val queries = database.workQueries
    private val attributeQueries = database.workAttributeQueries

    override fun observeByFolder(folderId: String): Flow<List<Work>> =
        queries.selectByFolder(folderId, ::toWork).asFlow().mapToList(ioContext)

    override fun observeArchived(motorcycleId: String): Flow<List<Work>> =
        queries.selectArchived(motorcycleId, ::toWork).asFlow().mapToList(ioContext)

    override fun observePending(motorcycleId: String): Flow<List<Work>> =
        queries.selectPending(motorcycleId, ::toWork).asFlow().mapToList(ioContext)

    /** One joined query, so the flow is notified by changes to the work and to its attributes. */
    override fun observeDetail(id: String): Flow<WorkWithAttributes?> =
        queries.selectLiveWithAttributes(id, ::toDetailRow).asFlow().mapToList(ioContext).map { assemble(it) }

    override suspend fun find(id: String): WorkWithAttributes? = withContext(ioContext) {
        assemble(queries.selectLiveWithAttributes(id, ::toDetailRow).executeAsList())
    }

    override suspend fun countLiveInFolder(folderId: String): Int = withContext(ioContext) {
        queries.countByFolder(folderId).executeAsOne().toInt()
    }

    /**
     * The attributes are written with the id of [entry]'s work, whatever their `workId`. A
     * [reading] of another motorcycle is refused too. The reading is always inserted: readings of
     * the same date stay live.
     */
    override suspend fun create(
        entry: WorkWithAttributes,
        reading: OdometerReading?,
        now: Instant,
    ): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        val work = entry.work
        database.transactionWithResult {
            if (!isValidDestination(work.motorcycleId, work.folderId)) return@transactionWithResult false
            if (reading != null && reading.motorcycleId != work.motorcycleId) return@transactionWithResult false
            database.insertWork(work, entry.attributes, timestamp)
            if (reading != null) {
                database.odometerReadingQueries.insert(
                    reading.id,
                    reading.motorcycleId,
                    reading.readingDate.toString(),
                    reading.kmM,
                    reading.hoursS,
                    reading.notes,
                    reading.source.toDb(),
                    IsoTimestamps.format(reading.createdAt),
                    timestamp,
                    null,
                )
            }
            true
        }
    }

    /**
     * Folder, motorcycle, archive state and creation time of [entry] are ignored. Attributes are
     * matched by id among the live ones of the work: an unknown id is inserted (an id already used
     * by a deleted attribute or by another work fails on the primary key and rolls back).
     */
    override suspend fun update(entry: WorkWithAttributes, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        val work = entry.work
        database.transactionWithResult {
            if (queries.selectLiveById(work.id, ::toWork).executeAsOneOrNull() == null) {
                return@transactionWithResult false
            }
            queries.updateFields(
                work.title,
                work.notes,
                work.status.toDb(),
                work.kmM,
                work.hoursS,
                work.workDate?.toString(),
                timestamp,
                work.id,
            )
            val stored = attributeQueries.selectByWork(work.id, ::toAttribute).executeAsList().associateBy { it.id }
            val keptIds = entry.attributes.map { it.id }.toSet()
            stored.keys.filterNot { it in keptIds }.forEach { attributeQueries.softDelete(timestamp, it) }
            entry.attributes.forEach { attribute ->
                val current = stored[attribute.id]
                when {
                    current == null -> database.insertAttribute(work.id, attribute, timestamp)
                    current != attribute.copy(workId = work.id) -> updateAttribute(work.id, attribute, timestamp)
                }
            }
            true
        }
    }

    override suspend fun setStatus(id: String, status: WorkStatus, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val work = queries.selectLiveById(id, ::toWork).executeAsOneOrNull()
                ?: return@transactionWithResult false
            if (work.status != status) queries.setStatus(status.toDb(), timestamp, id)
            true
        }
    }

    /** Moving to the current folder writes nothing and returns `true`, after the checks. */
    override suspend fun move(id: String, folderId: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val work = queries.selectLiveById(id, ::toWork).executeAsOneOrNull()
                ?: return@transactionWithResult false
            if (!isValidDestination(work.motorcycleId, folderId)) return@transactionWithResult false
            if (work.folderId != folderId) queries.moveToFolder(folderId, timestamp, id)
            true
        }
    }

    /**
     * Archiving an archived work keeps its `archived_at`; restoring a work that is not archived
     * writes nothing. The queries `archive` and `restore` repeat the same condition in SQL.
     */
    override suspend fun setArchived(id: String, archivedAt: Instant?, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                val work = queries.selectLiveById(id, ::toWork).executeAsOneOrNull()
                    ?: return@transactionWithResult false
                when {
                    archivedAt != null && !work.archived ->
                        queries.archive(IsoTimestamps.format(archivedAt), timestamp, id)
                    archivedAt == null && work.archived -> queries.restore(timestamp, id)
                }
                true
            }
        }

    /**
     * Write order: attachments (of the steps and of the work), attributes, checklist, steps,
     * sections, work, reopenings. The history rows and the files on disk are not touched.
     */
    override suspend fun softDeleteCascade(plan: WorkDeletionPlan): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(plan.now)
        database.transactionWithResult {
            val work = queries.selectLiveById(plan.workId, ::toWork).executeAsOneOrNull()
                ?: return@transactionWithResult false
            val linked = database.closedMaintenancesLinkedTo(work.id, work.motorcycleId)
            if (plan.reopenings.map { it.maintenanceId }.toSet() != linked.keys) {
                return@transactionWithResult false
            }
            val noLongerSuspended = plan.reopenings.any {
                it.periodicity == Periodicity.Active && linked[it.maintenanceId] != Periodicity.Suspended
            }
            if (noLongerSuspended) return@transactionWithResult false

            database.attachmentQueries.softDeleteByStepsOfWork(timestamp, work.id)
            database.attachmentQueries.softDeleteByWork(timestamp, work.id)
            attributeQueries.softDeleteByWork(timestamp, work.id)
            database.workChecklistItemQueries.softDeleteByWork(timestamp, work.id)
            database.disassemblyStepQueries.softDeleteByWork(timestamp, work.id)
            database.disassemblySectionQueries.softDeleteByWork(timestamp, work.id)
            queries.softDelete(timestamp, work.id)
            plan.reopenings.forEach {
                database.reopenMaintenance(it.maintenanceId, it.periodicity, timestamp)
            }
            true
        }
    }

    /** A live motorcycle and a live, non-system folder of that motorcycle. */
    private fun isValidDestination(motorcycleId: String, folderId: String): Boolean {
        if (database.motorcycleQueries.selectLiveById(motorcycleId).executeAsOneOrNull() == null) return false
        val folder = database.folderQueries.selectLiveById(folderId, ::toFolder).executeAsOneOrNull()
        return FolderRules.destinationError(motorcycleId, folder) == null
    }

    private fun updateAttribute(workId: String, attribute: WorkAttribute, timestamp: String) {
        val value = attribute.value.encode()
        attributeQueries.updateRow(
            attribute.name,
            value.type,
            value.date,
            value.number,
            value.text,
            attribute.unit,
            attribute.position.toLong(),
            timestamp,
            attribute.id,
            workId,
        )
    }
}

/**
 * Inserts a work and its attributes (with the id of [work], whatever their `workId`). To be called
 * inside a transaction, after the checks: shared by `create` and by the closure with a work.
 */
internal fun PitlaneDatabase.insertWork(work: Work, attributes: List<WorkAttribute>, timestamp: String) {
    workQueries.insert(
        work.id,
        work.motorcycleId,
        work.folderId,
        work.title,
        work.notes,
        work.status.toDb(),
        work.kmM,
        work.hoursS,
        work.workDate?.toString(),
        work.archivedAt?.let { IsoTimestamps.format(it) },
        IsoTimestamps.format(work.createdAt),
        timestamp,
        null,
    )
    attributes.forEach { insertAttribute(work.id, it, timestamp) }
}

private fun PitlaneDatabase.insertAttribute(workId: String, attribute: WorkAttribute, timestamp: String) {
    val value = attribute.value.encode()
    workAttributeQueries.insert(
        attribute.id,
        workId,
        attribute.name,
        value.type,
        value.date,
        value.number,
        value.text,
        attribute.unit,
        attribute.position.toLong(),
        timestamp,
        timestamp,
        null,
    )
}

/** One row of `selectLiveWithAttributes`: the work and, if any, one of its attributes. */
private data class DetailRow(val work: Work, val attribute: WorkAttribute?)

/** The rows of one work, already ordered by position; no rows means no live work. */
private fun assemble(rows: List<DetailRow>): WorkWithAttributes? {
    val first = rows.firstOrNull() ?: return null
    return WorkWithAttributes(first.work, rows.mapNotNull { it.attribute })
}

private class EncodedValue(val type: String, val date: String?, val number: Double?, val text: String?)

private fun AttributeValue.encode(): EncodedValue = when (this) {
    is AttributeValue.DateValue -> EncodedValue("date", date.toString(), null, null)
    is AttributeValue.NumberValue -> EncodedValue("number", null, number, null)
    is AttributeValue.TextValue -> EncodedValue("text", null, null, text)
}

private fun decodeValue(type: String, date: String?, number: Double?, text: String?): AttributeValue =
    when (type) {
        "date" -> AttributeValue.DateValue(LocalDate.parse(checkNotNull(date)))
        "number" -> AttributeValue.NumberValue(checkNotNull(number))
        "text" -> AttributeValue.TextValue(checkNotNull(text))
        else -> error("Unknown value_type: $type")
    }

private fun WorkStatus.toDb(): String = when (this) {
    WorkStatus.Todo -> "todo"
    WorkStatus.InProgress -> "in_progress"
    WorkStatus.Done -> "done"
}

private fun workStatusOf(value: String): WorkStatus = when (value) {
    "todo" -> WorkStatus.Todo
    "in_progress" -> WorkStatus.InProgress
    "done" -> WorkStatus.Done
    else -> error("Unknown work status: $value")
}

private fun ReadingSource.toDb(): String = when (this) {
    ReadingSource.Manual -> "manual"
    ReadingSource.Gps -> "gps"
}

@Suppress("LongParameterList")
private fun buildWork(
    id: String,
    motorcycleId: String,
    folderId: String,
    title: String,
    notes: String?,
    status: String,
    kmM: Long,
    hoursS: Long?,
    workDate: String?,
    archivedAt: String?,
    createdAt: String,
): Work = Work(
    id = id,
    motorcycleId = motorcycleId,
    folderId = folderId,
    title = title,
    notes = notes,
    status = workStatusOf(status),
    kmM = kmM,
    hoursS = hoursS,
    workDate = workDate?.let { LocalDate.parse(it) },
    archivedAt = archivedAt?.let { IsoTimestamps.parse(it) },
    createdAt = IsoTimestamps.parse(createdAt),
)

/** Row mapper for `SELECT * FROM work`; the generated row type is never named here. */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
internal fun toWork(
    id: String,
    motorcycleId: String,
    folderId: String,
    title: String,
    notes: String?,
    status: String,
    kmM: Long,
    hoursS: Long?,
    workDate: String?,
    archivedAt: String?,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): Work = buildWork(id, motorcycleId, folderId, title, notes, status, kmM, hoursS, workDate, archivedAt, createdAt)

/** Row mapper for `SELECT * FROM work_attribute`. */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
internal fun toAttribute(
    id: String,
    workId: String,
    name: String,
    valueType: String,
    valueDate: String?,
    valueNumber: Double?,
    valueText: String?,
    unit: String?,
    position: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): WorkAttribute = WorkAttribute(
    id = id,
    workId = workId,
    name = name,
    value = decodeValue(valueType, valueDate, valueNumber, valueText),
    unit = unit,
    position = position.toInt(),
)

/** Row mapper for `selectLiveWithAttributes`: the attribute columns are NULL for a work without attributes. */
@Suppress("LongParameterList")
private fun toDetailRow(
    id: String,
    motorcycleId: String,
    folderId: String,
    title: String,
    notes: String?,
    status: String,
    kmM: Long,
    hoursS: Long?,
    workDate: String?,
    archivedAt: String?,
    createdAt: String,
    attributeId: String?,
    name: String?,
    valueType: String?,
    valueDate: String?,
    valueNumber: Double?,
    valueText: String?,
    unit: String?,
    position: Long?,
): DetailRow = DetailRow(
    work = buildWork(id, motorcycleId, folderId, title, notes, status, kmM, hoursS, workDate, archivedAt, createdAt),
    attribute = attributeId?.let {
        WorkAttribute(
            id = it,
            workId = id,
            name = checkNotNull(name),
            value = decodeValue(checkNotNull(valueType), valueDate, valueNumber, valueText),
            unit = unit,
            position = checkNotNull(position).toInt(),
        )
    },
)

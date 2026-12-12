package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.repository.ClosurePlan
import it.marcocalbucci.pitlane.domain.repository.LinkedWorkPlan
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.ReactivationPlan
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [MaintenanceRepository]. Only live rows are returned.
 *
 * - A maintenance and its live deadlines are read with one `LEFT JOIN` query (one flow, one
 *   consistent snapshot); deadlines are ordered by [DueUnit] declaration order, not alphabetically.
 * - Every write that touches more than one row is one transaction with single queries inside; an
 *   exception (foreign key, CHECK, unique index) rolls everything back and is rethrown.
 * - `maintenance.created_at` is [Maintenance.createdAt] and `updated_at` is the `now` of the call;
 *   deadlines have no timestamps in the domain, so they get `now` for both.
 */
class SqlDelightMaintenanceRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : MaintenanceRepository {
    private val queries = database.maintenanceQueries
    private val dueQueries = database.maintenanceDueQueries
    private val historyQueries = database.maintenanceHistoryQueries
    private val readingQueries = database.odometerReadingQueries

    override fun observeOpen(motorcycleId: String): Flow<List<MaintenanceWithDues>> =
        queries.selectOpenWithDues(motorcycleId, ::toRow).asFlow().mapToList(ioContext)
            .map { group(it) }
            .distinctUntilChanged()

    override fun observeSuspended(motorcycleId: String): Flow<List<MaintenanceWithDues>> =
        queries.selectSuspendedWithDues(motorcycleId, ::toRow).asFlow().mapToList(ioContext)
            .map { group(it) }
            .distinctUntilChanged()

    override fun observeDetail(id: String): Flow<MaintenanceWithDues?> =
        queries.selectLiveWithDues(id, ::toRow).asFlow().mapToList(ioContext)
            .map { group(it).firstOrNull() }
            .distinctUntilChanged()

    override fun observeHistory(motorcycleId: String): Flow<List<HistoryEntry>> =
        historyQueries.selectEntriesByMotorcycle(motorcycleId, ::toHistoryEntry).asFlow().mapToList(ioContext)

    override suspend fun find(id: String): MaintenanceWithDues? = withContext(ioContext) {
        group(queries.selectLiveWithDues(id, ::toRow).executeAsList()).firstOrNull()
    }

    override suspend fun create(entry: MaintenanceWithDues, now: Instant) {
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transaction {
                insertMaintenance(entry.maintenance, timestamp)
                entry.dues.forEach { insertDue(it, timestamp) }
            }
        }
    }

    /**
     * Order inside the transaction: guard on the status, editable fields, logical deletion of the
     * deadlines that are gone (before any insert: the unique index on `(maintenance_id, unit)`
     * covers live rows only), update of the changed ones, insert of the new ones. Unchanged
     * deadlines keep their `updated_at`.
     */
    override suspend fun update(entry: MaintenanceWithDues, now: Instant) {
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            val maintenance = entry.maintenance
            database.transaction {
                val state = queries.selectLiveStatus(maintenance.id, ::LiveState).executeAsOneOrNull()
                if (state == null || state.status != OPEN) return@transaction

                queries.updateEditable(
                    maintenance.title,
                    maintenance.notes,
                    maintenance.periodicity.toDbValue(),
                    maintenance.askKeepPeriodicity.toDbFlag(),
                    timestamp,
                    maintenance.id,
                )

                val existing = dueQueries.selectByMaintenance(maintenance.id, ::toDue).executeAsList()
                    .associateBy { it.id }
                val keptIds = entry.dues.map { it.id }.toSet()
                existing.keys.filterNot { it in keptIds }.forEach { dueQueries.softDelete(timestamp, it) }

                for (due in entry.dues) {
                    val old = existing[due.id]
                    when {
                        old == null -> insertDue(due.copy(maintenanceId = maintenance.id), timestamp)
                        else -> {
                            require(old.unit == due.unit) { "A deadline never changes unit: ${due.id}" }
                            if (old != due.copy(maintenanceId = old.maintenanceId)) {
                                dueQueries.updateRow(
                                    due.targetDate?.let(IsoTimestamps::formatDate),
                                    due.targetAmount,
                                    due.warning,
                                    due.intervalAmount,
                                    due.intervalDateUnit?.toDbValue(),
                                    timestamp,
                                    due.id,
                                    maintenance.id,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override suspend fun softDelete(id: String, now: Instant) {
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transaction {
                historyQueries.softDeleteByMaintenance(timestamp, id)
                dueQueries.softDeleteByMaintenance(timestamp, id)
                queries.softDelete(timestamp, id)
            }
        }
    }

    override suspend fun clearPeriodicity(id: String, now: Instant) {
        withContext(ioContext) {
            queries.setPeriodicity(Periodicity.None.toDbValue(), IsoTimestamps.format(now), id)
        }
    }

    override suspend fun countOpenWithHoursDue(motorcycleId: String): Int = withContext(ioContext) {
        queries.countOpenWithHoursDue(motorcycleId).executeAsOne().toInt()
    }

    /**
     * With [ClosurePlan.work] the checks also cover the motorcycle (live, the same for every part of
     * the plan) and the folder: an existing one must be a valid destination, a new one must go
     * directly inside the live system folder. That exception exists only here
     * ([SqlDelightFolderRepository] keeps refusing it). Write order: state, folder, work,
     * attributes, history (foreign keys), renewal, reading. A plan whose history does not carry the
     * id of its work, or whose work is not in its new folder, is a programming error and throws.
     */
    override suspend fun applyClosure(plan: ClosurePlan): Boolean = withContext(ioContext) {
        val linked = plan.work
        if (linked != null) requireConsistent(plan, linked)
        val timestamp = IsoTimestamps.format(plan.now)
        database.transactionWithResult {
            val state = queries.selectLiveStatus(plan.maintenanceId, ::LiveState).executeAsOneOrNull()
            if (state == null || state.status != OPEN) return@transactionWithResult false
            if (linked != null && !canWriteWork(plan, linked)) return@transactionWithResult false

            queries.updateState(
                MaintenanceStatus.Closed.toDbValue(),
                plan.closedPeriodicity.toDbValue(),
                timestamp,
                plan.maintenanceId,
            )
            if (linked != null) {
                linked.newFolder?.let { insertFolder(it, timestamp) }
                database.insertWork(linked.work.work, linked.work.attributes, timestamp)
            }
            insertHistory(plan.history)
            plan.renewal?.let { renewal ->
                insertMaintenance(renewal.maintenance, timestamp)
                renewal.dues.forEach { insertDue(it, timestamp) }
            }
            plan.reading?.let { reading ->
                val readingTimestamp = IsoTimestamps.format(reading.createdAt)
                readingQueries.insert(
                    reading.id,
                    reading.motorcycleId,
                    IsoTimestamps.formatDate(reading.readingDate),
                    reading.kmM,
                    reading.hoursS,
                    reading.notes,
                    reading.source.toDbValue(),
                    readingTimestamp,
                    readingTimestamp,
                    null,
                )
            }
            true
        }
    }

    override suspend fun applyReactivation(plan: ReactivationPlan): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(plan.now)
        database.transactionWithResult {
            val state = queries.selectLiveStatus(plan.suspendedId, ::LiveState).executeAsOneOrNull()
            if (state == null || state.periodicity != Periodicity.Suspended.toDbValue()) {
                return@transactionWithResult false
            }
            queries.setPeriodicity(Periodicity.None.toDbValue(), timestamp, plan.suspendedId)
            insertMaintenance(plan.reactivated.maintenance, timestamp)
            plan.reactivated.dues.forEach { insertDue(it, timestamp) }
            true
        }
    }

    /** Checks of a closure with a work, to be called inside its transaction. */
    private fun canWriteWork(plan: ClosurePlan, linked: LinkedWorkPlan): Boolean {
        val motorcycleId = queries.selectLiveMotorcycleId(plan.maintenanceId).executeAsOneOrNull() ?: return false
        if (database.motorcycleQueries.selectLiveById(motorcycleId).executeAsOneOrNull() == null) return false
        val newFolder = linked.newFolder
        val owners = listOfNotNull(
            plan.history.motorcycleId,
            linked.work.work.motorcycleId,
            newFolder?.motorcycleId,
            plan.renewal?.maintenance?.motorcycleId,
            plan.reading?.motorcycleId,
        )
        if (owners.any { it != motorcycleId }) return false
        if (newFolder == null) {
            return FolderRules.destinationError(motorcycleId, findFolder(linked.work.work.folderId)) == null
        }
        val parent = newFolder.parentId?.let { findFolder(it) }
        return parent != null && parent.isSystem && parent.motorcycleId == motorcycleId
    }

    private fun findFolder(id: String): Folder? =
        database.folderQueries.selectLiveById(id, ::toFolder).executeAsOneOrNull()

    private fun insertFolder(folder: Folder, updatedAt: String) {
        database.folderQueries.insert(
            folder.id,
            folder.motorcycleId,
            folder.parentId,
            folder.name,
            0L,
            IsoTimestamps.format(folder.createdAt),
            updatedAt,
            null,
        )
    }

    private fun insertMaintenance(maintenance: Maintenance, updatedAt: String) {
        queries.insert(
            maintenance.id,
            maintenance.motorcycleId,
            maintenance.title,
            maintenance.notes,
            maintenance.status.toDbValue(),
            maintenance.periodicity.toDbValue(),
            maintenance.askKeepPeriodicity.toDbFlag(),
            IsoTimestamps.format(maintenance.createdAt),
            updatedAt,
            null,
        )
    }

    private fun insertDue(due: MaintenanceDue, timestamp: String) {
        dueQueries.insert(
            due.id,
            due.maintenanceId,
            due.unit.toDbValue(),
            due.targetDate?.let(IsoTimestamps::formatDate),
            due.targetAmount,
            due.warning,
            due.intervalAmount,
            due.intervalDateUnit?.toDbValue(),
            timestamp,
            timestamp,
            null,
        )
    }

    private fun insertHistory(history: HistoryEntry) {
        val timestamp = IsoTimestamps.format(history.createdAt)
        historyQueries.insert(
            history.id,
            history.motorcycleId,
            history.maintenanceId,
            history.title,
            IsoTimestamps.formatDate(history.closedOn),
            history.kmM,
            history.hoursS,
            history.workId,
            history.hadLinkedWork.toDbFlag(),
            history.periodicityChoice.toDbValue(),
            timestamp,
            timestamp,
            null,
        )
    }
}

/** The closed maintenances linked to a work, with their periodicity. Used by the deletion of a work. */
internal fun PitlaneDatabase.closedMaintenancesLinkedTo(
    workId: String,
    motorcycleId: String,
): Map<String, Periodicity> =
    maintenanceQueries.selectClosedLinkedToWork(workId, motorcycleId) { id, state -> id to state.toPeriodicity() }
        .executeAsList()
        .toMap()

/** Brings a maintenance back to open with [periodicity]. To be called inside a transaction. */
internal fun PitlaneDatabase.reopenMaintenance(id: String, periodicity: Periodicity, timestamp: String) {
    maintenanceQueries.updateState(MaintenanceStatus.Open.toDbValue(), periodicity.toDbValue(), timestamp, id)
}

private fun requireConsistent(plan: ClosurePlan, linked: LinkedWorkPlan) {
    val work = linked.work.work
    require(plan.history.workId == work.id) { "The history row must carry the id of the linked work" }
    linked.newFolder?.let {
        require(!it.isSystem) { "A closure never creates a system folder" }
        require(work.folderId == it.id) { "The work must go in the new folder" }
    }
}

private const val OPEN = "open"

private data class LiveState(val status: String, val periodicity: String)

/** One row of the join: the maintenance and, if it has one, a live deadline. */
private data class JoinRow(val maintenance: Maintenance, val due: MaintenanceDue?)

/** Groups the rows of the join by maintenance (keeping their order); deadlines in [DueUnit] order. */
private fun group(rows: List<JoinRow>): List<MaintenanceWithDues> {
    val grouped = LinkedHashMap<String, Pair<Maintenance, MutableList<MaintenanceDue>>>()
    for (row in rows) {
        val entry = grouped.getOrPut(row.maintenance.id) { row.maintenance to mutableListOf() }
        row.due?.let { entry.second.add(it) }
    }
    return grouped.values.map { (maintenance, dues) -> MaintenanceWithDues(maintenance, dues.sortedBy { it.unit }) }
}

/** Row mapper of the three `select*WithDues` queries (same column list; due columns are nullable). */
@Suppress("LongParameterList")
private fun toRow(
    id: String,
    motorcycleId: String,
    title: String,
    notes: String?,
    status: String,
    periodicityState: String,
    askKeepPeriodicity: Long,
    createdAt: String,
    dueId: String?,
    dueUnit: String?,
    dueTargetDate: String?,
    dueTargetAmount: Long?,
    dueWarning: Long?,
    dueIntervalAmount: Long?,
    dueIntervalDateUnit: String?,
): JoinRow = JoinRow(
    maintenance = Maintenance(
        id = id,
        motorcycleId = motorcycleId,
        title = title,
        notes = notes,
        status = status.toMaintenanceStatus(),
        periodicity = periodicityState.toPeriodicity(),
        askKeepPeriodicity = askKeepPeriodicity != 0L,
        createdAt = IsoTimestamps.parse(createdAt),
    ),
    due = dueId?.let {
        dueOf(
            id = it,
            maintenanceId = id,
            unit = checkNotNull(dueUnit),
            targetDate = dueTargetDate,
            targetAmount = dueTargetAmount,
            warning = checkNotNull(dueWarning),
            intervalAmount = dueIntervalAmount,
            intervalDateUnit = dueIntervalDateUnit,
        )
    },
)

/** Row mapper for `SELECT * FROM maintenance_due`; the generated row type is never named here. */
@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toDue(
    id: String,
    maintenanceId: String,
    unit: String,
    targetDate: String?,
    targetAmount: Long?,
    warning: Long,
    intervalAmount: Long?,
    intervalDateUnit: String?,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): MaintenanceDue = dueOf(id, maintenanceId, unit, targetDate, targetAmount, warning, intervalAmount, intervalDateUnit)

@Suppress("LongParameterList")
private fun dueOf(
    id: String,
    maintenanceId: String,
    unit: String,
    targetDate: String?,
    targetAmount: Long?,
    warning: Long,
    intervalAmount: Long?,
    intervalDateUnit: String?,
): MaintenanceDue = MaintenanceDue(
    id = id,
    maintenanceId = maintenanceId,
    unit = unit.toDueUnit(),
    targetDate = targetDate?.let(IsoTimestamps::parseDate),
    targetAmount = targetAmount,
    warning = warning,
    intervalAmount = intervalAmount,
    intervalDateUnit = intervalDateUnit?.toIntervalDateUnit(),
)

/** Row mapper of `selectEntriesByMotorcycle`. The linked work is alive if the join found it not deleted. */
@Suppress("LongParameterList")
private fun toHistoryEntry(
    id: String,
    motorcycleId: String,
    maintenanceId: String,
    title: String,
    closedOn: String,
    kmM: Long,
    hoursS: Long?,
    workId: String?,
    hadLinkedWork: Long,
    periodicityChoice: String,
    createdAt: String,
    workRowId: String?,
    workDeletedAt: String?,
): HistoryEntry = HistoryEntry(
    id = id,
    motorcycleId = motorcycleId,
    maintenanceId = maintenanceId,
    title = title,
    closedOn = IsoTimestamps.parseDate(closedOn),
    kmM = kmM,
    hoursS = hoursS,
    periodicityChoice = periodicityChoice.toPeriodicityChoice(),
    createdAt = IsoTimestamps.parse(createdAt),
    workId = workId,
    hadLinkedWork = hadLinkedWork != 0L,
    linkedWorkAlive = workRowId != null && workDeletedAt == null,
)

private fun Boolean.toDbFlag(): Long = if (this) 1L else 0L

private fun MaintenanceStatus.toDbValue(): String = when (this) {
    MaintenanceStatus.Open -> OPEN
    MaintenanceStatus.Closed -> "closed"
}

private fun String.toMaintenanceStatus(): MaintenanceStatus = when (this) {
    OPEN -> MaintenanceStatus.Open
    "closed" -> MaintenanceStatus.Closed
    else -> error("Unknown maintenance.status: $this")
}

private fun Periodicity.toDbValue(): String = when (this) {
    Periodicity.None -> "none"
    Periodicity.Active -> "active"
    Periodicity.Suspended -> "suspended"
}

private fun String.toPeriodicity(): Periodicity = when (this) {
    "none" -> Periodicity.None
    "active" -> Periodicity.Active
    "suspended" -> Periodicity.Suspended
    else -> error("Unknown maintenance.periodicity_state: $this")
}

private fun DueUnit.toDbValue(): String = when (this) {
    DueUnit.Date -> "date"
    DueUnit.Km -> "km"
    DueUnit.Hours -> "hours"
}

private fun String.toDueUnit(): DueUnit = when (this) {
    "date" -> DueUnit.Date
    "km" -> DueUnit.Km
    "hours" -> DueUnit.Hours
    else -> error("Unknown maintenance_due.unit: $this")
}

private fun IntervalDateUnit.toDbValue(): String = when (this) {
    IntervalDateUnit.Days -> "days"
    IntervalDateUnit.Months -> "months"
    IntervalDateUnit.Years -> "years"
}

private fun String.toIntervalDateUnit(): IntervalDateUnit = when (this) {
    "days" -> IntervalDateUnit.Days
    "months" -> IntervalDateUnit.Months
    "years" -> IntervalDateUnit.Years
    else -> error("Unknown maintenance_due.interval_date_unit: $this")
}

private fun PeriodicityChoice.toDbValue(): String = when (this) {
    PeriodicityChoice.NotPeriodic -> "not_periodic"
    PeriodicityChoice.Kept -> "kept"
    PeriodicityChoice.Suspended -> "suspended"
}

private fun String.toPeriodicityChoice(): PeriodicityChoice = when (this) {
    "not_periodic" -> PeriodicityChoice.NotPeriodic
    "kept" -> PeriodicityChoice.Kept
    "suspended" -> PeriodicityChoice.Suspended
    else -> error("Unknown maintenance_history.periodicity_choice: $this")
}

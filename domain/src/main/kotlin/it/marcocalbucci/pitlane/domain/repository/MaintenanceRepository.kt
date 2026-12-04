package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** A closure already decided by the domain. Everything is written in one transaction. */
data class ClosurePlan(
    val maintenanceId: String,
    /** Periodicity left on the closed maintenance: [Periodicity.None] or [Periodicity.Suspended]. */
    val closedPeriodicity: Periodicity,
    val history: HistoryEntry,
    val renewal: MaintenanceWithDues?,
    /** Manual reading to add (never overwrites the readings of the same date). */
    val reading: OdometerReading?,
    val now: Instant,
)

/** A reactivation already decided by the domain. */
data class ReactivationPlan(
    val suspendedId: String,
    val reactivated: MaintenanceWithDues,
    val now: Instant,
)

/** Persistence port for maintenances. Only live rows are returned. */
interface MaintenanceRepository {
    fun observeOpen(motorcycleId: String): Flow<List<MaintenanceWithDues>>

    /** Closed maintenances with suspended periodicity. */
    fun observeSuspended(motorcycleId: String): Flow<List<MaintenanceWithDues>>

    fun observeDetail(id: String): Flow<MaintenanceWithDues?>

    /** History of the motorcycle in [HistoryEntry.OfficialOrder]. */
    fun observeHistory(motorcycleId: String): Flow<List<HistoryEntry>>

    suspend fun find(id: String): MaintenanceWithDues?

    suspend fun create(entry: MaintenanceWithDues, now: Instant)

    /**
     * Updates the maintenance and its deadlines in one transaction. Deadlines are matched by id:
     * known id = update, new id = insert, missing id = logical deletion (delete before inserting,
     * because of the unique index on the unit).
     *
     * Contract for the implementation (5b): it writes the editable fields only (title, notes,
     * periodicity, ask-keep flag) and never writes `status`; and it does nothing, writing nothing at
     * all, if the maintenance is no longer open (closed in the meantime). The use case checks the
     * status before calling, but the repository must enforce it again inside the transaction.
     */
    suspend fun update(entry: MaintenanceWithDues, now: Instant)

    /** Logical deletion of the maintenance, its deadlines and its history, in one transaction. */
    suspend fun softDelete(id: String, now: Instant)

    /** Sets the periodicity to none, without touching status, deadlines or history. */
    suspend fun clearPeriodicity(id: String, now: Instant)

    /**
     * Number of open maintenances of the motorcycle with a live deadline in hours: they become not
     * computable if "Uso le ore" is switched off (non blocking warning of the motorcycle detail).
     */
    suspend fun countOpenWithHoursDue(motorcycleId: String): Int

    /**
     * Closes the maintenance and writes history, renewal and reading in one transaction.
     * Returns false, writing nothing, if the maintenance is not open any more.
     */
    suspend fun applyClosure(plan: ClosurePlan): Boolean

    /**
     * Sets the suspended maintenance to periodicity none and inserts the new one, in one
     * transaction. Returns false, writing nothing, if it is not suspended any more.
     */
    suspend fun applyReactivation(plan: ReactivationPlan): Boolean
}

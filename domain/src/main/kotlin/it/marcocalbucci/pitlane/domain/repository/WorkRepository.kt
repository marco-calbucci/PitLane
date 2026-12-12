package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** A maintenance to bring back to open, with the periodicity it takes. */
data class MaintenanceReopening(
    val maintenanceId: String,
    val periodicity: Periodicity,
)

/** A deletion already decided by the domain. Everything is written in one transaction. */
data class WorkDeletionPlan(
    val workId: String,
    val reopenings: List<MaintenanceReopening>,
    val now: Instant,
)

/**
 * Persistence port for works and their attributes. Only live rows are returned.
 *
 * Contract for the implementation (6b-1): every write that returns a Boolean repeats its checks
 * inside the transaction and returns false, writing nothing, if they no longer hold.
 */
interface WorkRepository {
    /** Not archived works of the folder. */
    fun observeByFolder(folderId: String): Flow<List<Work>>

    fun observeArchived(motorcycleId: String): Flow<List<Work>>

    /** Not archived works still to do or in progress. */
    fun observePending(motorcycleId: String): Flow<List<Work>>

    /** Attributes ordered by position. */
    fun observeDetail(id: String): Flow<WorkWithAttributes?>

    suspend fun find(id: String): WorkWithAttributes?

    /** Live works of the folder, archived ones included. */
    suspend fun countLiveInFolder(folderId: String): Int

    /**
     * Inserts the work, its attributes and, if given, the manual [reading] (never overwriting the
     * readings of the same date) in one transaction. False if the motorcycle is no longer live,
     * the folder is no longer a valid destination or the [reading] belongs to another motorcycle.
     */
    suspend fun create(entry: WorkWithAttributes, reading: OdometerReading?, now: Instant): Boolean

    /**
     * Updates title, notes, status, km, hours, date and attributes in one transaction; it never
     * writes folder, motorcycle, archive or creation time. Attributes are matched by id: known id =
     * update, new id = insert, missing id = logical deletion. False if the work no longer exists.
     */
    suspend fun update(entry: WorkWithAttributes, now: Instant): Boolean

    /** False if the work no longer exists. */
    suspend fun setStatus(id: String, status: WorkStatus, now: Instant): Boolean

    /** False if the work no longer exists or the folder is no longer a valid destination. */
    suspend fun move(id: String, folderId: String, now: Instant): Boolean

    /** A null [archivedAt] restores the work. False if the work no longer exists. */
    suspend fun setArchived(id: String, archivedAt: Instant?, now: Instant): Boolean

    /**
     * Logical deletion of the work, its attributes, checklist, sections, steps and attachments (of
     * the work and of the steps), and reopening of the planned maintenances (status open with the
     * planned periodicity), in one transaction (6b-3).
     *
     * The history rows are never written: `deleted_at`, `work_id`, `had_linked_work` and
     * `updated_at` stay as they are, so they show a deleted work at once. Only the purge clears
     * `work_id`, without touching `updated_at`.
     *
     * False if the work is no longer live, if the closed maintenances linked to it are not exactly
     * those of the plan, or if one to be made active is no longer suspended.
     */
    suspend fun softDeleteCascade(plan: WorkDeletionPlan): Boolean
}

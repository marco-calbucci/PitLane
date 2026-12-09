package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for works and their attributes. Only live rows are returned.
 * The deletion of a work is not here yet: it comes with the cascade and the reopening (6a-3).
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
     * readings of the same date) in one transaction. False if the folder is no longer a valid
     * destination.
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
}

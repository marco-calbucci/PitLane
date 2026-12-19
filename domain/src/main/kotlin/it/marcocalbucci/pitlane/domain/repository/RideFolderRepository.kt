package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.RideFolder
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the ride folders. They are flat (one level) and only live rows are returned.
 * Each motorcycle has one system folder, which can be renamed but never deleted.
 *
 * Contract for the implementation: as in [FolderRepository], every write that returns a Boolean
 * must repeat the checks inside its transaction and return false, writing nothing, if they no
 * longer hold.
 */
interface RideFolderRepository {
    /** Every live ride folder of the motorcycle, in any order (see `RideFolder.Order`). */
    fun observeAll(motorcycleId: String): Flow<List<RideFolder>>

    suspend fun listAll(motorcycleId: String): List<RideFolder>

    /** Returns null if the folder does not exist or is logically deleted. */
    suspend fun find(id: String): RideFolder?

    /**
     * Inserts a user folder. False if [folder] has `isSystem = true` (the system folder is never
     * created through this port) or if its motorcycle is no longer live.
     */
    suspend fun create(folder: RideFolder, now: Instant): Boolean

    /** Renames the folder, the system one included. False if the folder no longer exists. */
    suspend fun rename(id: String, name: String, now: Instant): Boolean

    /**
     * Logical deletion. False if the folder is gone, is a system folder, or still contains rides:
     * live saved rides and the ride in `recording` both count.
     */
    suspend fun softDeleteIfEmpty(id: String, now: Instant): Boolean
}

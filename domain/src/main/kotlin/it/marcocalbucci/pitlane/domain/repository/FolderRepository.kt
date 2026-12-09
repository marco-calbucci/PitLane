package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.Folder
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the folders of the works tree. Only live rows are returned.
 *
 * Contract for the implementation (6b-1): the use cases check before calling, but every write that
 * returns a Boolean must repeat the checks inside its transaction and return false, writing
 * nothing, if they no longer hold.
 */
interface FolderRepository {
    /** Every live folder of the motorcycle, in any order. */
    fun observeAll(motorcycleId: String): Flow<List<Folder>>

    suspend fun listAll(motorcycleId: String): List<Folder>

    /** Returns null if the folder does not exist or is logically deleted. */
    suspend fun find(id: String): Folder?

    /** False if the parent is no longer a valid destination. */
    suspend fun create(folder: Folder, now: Instant): Boolean

    /** False if the folder no longer exists or is a system folder. */
    suspend fun rename(id: String, name: String, now: Instant): Boolean

    /**
     * Moves the folder under [parentId] (null = root). False if the folder or the destination are
     * no longer valid, cycles included (see `FolderTree.createsCycle`).
     */
    suspend fun move(id: String, parentId: String?, now: Instant): Boolean

    /**
     * Logical deletion. False if the folder is gone, is a system folder, or has live subfolders or
     * live works (archived ones included).
     */
    suspend fun softDeleteIfEmpty(id: String, now: Instant): Boolean
}

package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the metadata of attachments. Only live rows are returned, ordered by
 * `position, id`. Files are written, moved and deleted outside the domain (6b-2, 6f); a logical
 * deletion leaves the file on disk until the purge.
 *
 * Contract for the implementation (6b-2): every write that returns a Boolean repeats its checks
 * inside the transaction and returns false, writing nothing, if they no longer hold. Positions stay
 * contiguous `0..n` per owner.
 */
interface AttachmentRepository {
    /** Only the attachments of exactly this owner (a work does not include those of its steps). */
    fun observeByOwner(owner: AttachmentOwner): Flow<List<Attachment>>

    suspend fun listByOwner(owner: AttachmentOwner): List<Attachment>

    /**
     * The attachments of the work and of all its disassembly steps: first those of the work, then
     * those of the steps, grouped by step. Within an owner the order is `position, id`.
     */
    fun observeByWork(workId: String): Flow<List<Attachment>>

    suspend fun find(id: String): Attachment?

    /** False if the owner is no longer live. */
    suspend fun insert(attachment: Attachment, now: Instant): Boolean

    /** Logical deletion; the remaining attachments of the owner get positions `0..n` in the same transaction. */
    suspend fun softDelete(id: String, now: Instant): Boolean
}

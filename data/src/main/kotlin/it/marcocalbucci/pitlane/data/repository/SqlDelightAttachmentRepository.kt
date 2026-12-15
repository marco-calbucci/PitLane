package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.repository.AttachmentRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [AttachmentRepository]: metadata only. Files are handled by
 * `AttachmentFileStore`. Only live rows are returned.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats its checks and
 * returns `false`, writing nothing, if they no longer hold. An SQL exception (for example a
 * `file_name` already used, even by a logically deleted attachment) rolls everything back and is
 * rethrown.
 *
 * `insert` needs a live owner (a work, or a step with its section and work) that belongs to
 * `attachment.motorcycleId`, and ignores `attachment.position`: the new row goes at the end, at the
 * number of live attachments of the owner counted inside the transaction. `softDelete` leaves the
 * file on disk and sets `updated_at` only on the deleted row and on the rows whose position changes.
 */
class SqlDelightAttachmentRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : AttachmentRepository {
    private val queries = database.attachmentQueries

    override fun observeByOwner(owner: AttachmentOwner): Flow<List<Attachment>> =
        liveOf(owner).asFlow().mapToList(ioContext)

    override suspend fun listByOwner(owner: AttachmentOwner): List<Attachment> = withContext(ioContext) {
        liveOf(owner).executeAsList()
    }

    override fun observeByWork(workId: String): Flow<List<Attachment>> =
        queries.selectByWorkWithSteps(workId, ::toAttachment).asFlow().mapToList(ioContext)

    override suspend fun find(id: String): Attachment? = withContext(ioContext) {
        queries.selectLiveById(id, ::toAttachment).executeAsOneOrNull()
    }

    override suspend fun insert(attachment: Attachment, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (!isOwnerLive(attachment)) return@transactionWithResult false
            val owner = attachment.owner
            val position = when (owner) {
                is AttachmentOwner.OfWork -> queries.countLiveByWork(owner.workId).executeAsOne()
                is AttachmentOwner.OfStep -> queries.countLiveByStep(owner.stepId).executeAsOne()
            }
            queries.insert(
                attachment.id,
                attachment.motorcycleId,
                (owner as? AttachmentOwner.OfWork)?.workId,
                (owner as? AttachmentOwner.OfStep)?.stepId,
                attachment.kind.toDb(),
                attachment.fileName,
                attachment.mimeType,
                attachment.sizeBytes,
                attachment.width?.toLong(),
                attachment.height?.toLong(),
                attachment.durationS,
                position,
                timestamp,
                timestamp,
                null,
            )
            true
        }
    }

    override suspend fun softDelete(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val attachment = queries.selectLiveById(id, ::toAttachment).executeAsOneOrNull()
                ?: return@transactionWithResult false
            queries.softDelete(timestamp, id)
            val remaining = liveOf(attachment.owner).executeAsList().map { PositionedId(it.id, it.position) }
            compactPositions(remaining) { movedId, position ->
                queries.updatePosition(position.toLong(), timestamp, movedId)
            }
            true
        }
    }

    private fun liveOf(owner: AttachmentOwner): Query<Attachment> = when (owner) {
        is AttachmentOwner.OfWork -> queries.selectByWork(owner.workId, ::toAttachment)
        is AttachmentOwner.OfStep -> queries.selectByStep(owner.stepId, ::toAttachment)
    }

    private fun isOwnerLive(attachment: Attachment): Boolean = when (val owner = attachment.owner) {
        is AttachmentOwner.OfWork ->
            database.workQueries.countLiveOfMotorcycle(owner.workId, attachment.motorcycleId).executeAsOne() > 0L
        is AttachmentOwner.OfStep ->
            database.disassemblyStepQueries.countLiveInMotorcycle(owner.stepId, attachment.motorcycleId)
                .executeAsOne() > 0L
    }
}

private fun AttachmentKind.toDb(): String = when (this) {
    AttachmentKind.Photo -> "photo"
    AttachmentKind.Video -> "video"
}

private fun attachmentKindOf(value: String): AttachmentKind = when (value) {
    "photo" -> AttachmentKind.Photo
    "video" -> AttachmentKind.Video
    else -> error("Unknown attachment kind: $value")
}

@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toAttachment(
    id: String,
    motorcycleId: String,
    workId: String?,
    stepId: String?,
    kind: String,
    fileName: String,
    mimeType: String,
    sizeBytes: Long,
    width: Long?,
    height: Long?,
    durationS: Long?,
    position: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): Attachment = Attachment(
    id = id,
    motorcycleId = motorcycleId,
    owner = if (workId != null) AttachmentOwner.OfWork(workId) else AttachmentOwner.OfStep(checkNotNull(stepId)),
    kind = attachmentKindOf(kind),
    fileName = fileName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    width = width?.toInt(),
    height = height?.toInt(),
    durationS = durationS,
    position = position.toInt(),
    createdAt = IsoTimestamps.parse(createdAt),
)

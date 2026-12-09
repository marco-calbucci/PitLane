package it.marcocalbucci.pitlane.domain.model

import java.time.Instant

enum class AttachmentKind { Photo, Video }

/** The single owner of an attachment: a work or a disassembly step, never both (`work_id` XOR `step_id`). */
sealed interface AttachmentOwner {
    data class OfWork(val workId: String) : AttachmentOwner

    data class OfStep(val stepId: String) : AttachmentOwner
}

/**
 * Metadata of a live attachment. The file itself is handled outside the domain. [position] is
 * sequential from 0 within the owner. The `require`s mirror the CHECKs of the schema.
 */
data class Attachment(
    val id: String,
    val motorcycleId: String,
    val owner: AttachmentOwner,
    val kind: AttachmentKind,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int?,
    val height: Int?,
    val durationS: Long?,
    val position: Int,
    val createdAt: Instant,
) {
    init {
        require(fileName.isNotBlank()) { "file name is blank" }
        require(mimeType.isNotBlank()) { "mime type is blank" }
        require(sizeBytes >= 0)
        require(width == null || width > 0)
        require(height == null || height > 0)
        require(durationS == null || (kind == AttachmentKind.Video && durationS >= 0)) { "duration only for videos" }
        require(position >= 0)
    }
}

/** Metadata of a file already stored by the app. Not validated. */
data class AttachmentInput(
    val kind: AttachmentKind,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
    val durationS: Long? = null,
)

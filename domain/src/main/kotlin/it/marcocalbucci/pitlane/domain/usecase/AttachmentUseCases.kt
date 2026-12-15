package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentInput
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.repository.AttachmentRepository
import it.marcocalbucci.pitlane.domain.repository.DisassemblyRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.AttachmentError
import it.marcocalbucci.pitlane.domain.rules.AttachmentValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import kotlinx.coroutines.flow.Flow

/** Results of the attachment use cases. They never touch the status of the work. */
sealed interface AttachmentResult {
    data class Saved(val attachment: Attachment) : AttachmentResult

    data object Deleted : AttachmentResult

    data class Invalid(val errors: List<AttachmentError>) : AttachmentResult

    /** The work, or the step with its section and work, is not live. */
    data object OwnerNotFound : AttachmentResult

    data object AttachmentNotFound : AttachmentResult

    /** The repository refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : AttachmentResult
}

class ObserveAttachments(private val attachments: AttachmentRepository) {
    operator fun invoke(owner: AttachmentOwner): Flow<List<Attachment>> = attachments.observeByOwner(owner)
}

/** The attachments of a work together with those of its disassembly steps, in one flow. */
class ObserveWorkAttachments(private val attachments: AttachmentRepository) {
    operator fun invoke(workId: String): Flow<List<Attachment>> = attachments.observeByWork(workId)
}

/**
 * Records the metadata of a file already stored by the app, at the end of the owner's attachments.
 * The motorcycle is taken from the owner: the work, or step -> section -> work.
 */
class AddAttachment(
    private val works: WorkRepository,
    private val disassembly: DisassemblyRepository,
    private val attachments: AttachmentRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(owner: AttachmentOwner, input: AttachmentInput): AttachmentResult {
        val motorcycleId = motorcycleOf(owner) ?: return AttachmentResult.OwnerNotFound
        val values = when (val result = AttachmentValidator.validate(input)) {
            is Validation.Invalid -> return AttachmentResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val now = time.now()
        val attachment = Attachment(
            id = ids.newId(),
            motorcycleId = motorcycleId,
            owner = owner,
            kind = values.kind,
            fileName = values.fileName,
            mimeType = values.mimeType,
            sizeBytes = values.sizeBytes,
            width = values.width,
            height = values.height,
            durationS = values.durationS,
            position = attachments.listByOwner(owner).size,
            createdAt = now,
        )
        return if (attachments.insert(attachment, now)) AttachmentResult.Saved(attachment) else AttachmentResult.Rejected
    }

    private suspend fun motorcycleOf(owner: AttachmentOwner): String? = when (owner) {
        is AttachmentOwner.OfWork -> works.find(owner.workId)?.work?.motorcycleId
        is AttachmentOwner.OfStep -> {
            val step = disassembly.findStep(owner.stepId)
            val section = step?.let { disassembly.findSection(it.sectionId) }
            section?.let { works.find(it.workId) }?.work?.motorcycleId
        }
    }
}

/** Logical deletion: the file stays on disk until the purge. */
class DeleteAttachment(
    private val attachments: AttachmentRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(attachmentId: String): AttachmentResult {
        attachments.find(attachmentId) ?: return AttachmentResult.AttachmentNotFound
        return if (attachments.softDelete(attachmentId, time.now())) {
            AttachmentResult.Deleted
        } else {
            AttachmentResult.Rejected
        }
    }
}

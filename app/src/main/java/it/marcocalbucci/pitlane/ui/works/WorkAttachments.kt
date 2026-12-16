package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.attachments.ImportFailure
import it.marcocalbucci.pitlane.attachments.ImportJob
import it.marcocalbucci.pitlane.attachments.ImportStatus
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner

// Pure logic of the attachments of a work and of its disassembly steps: no Android dependencies.

/**
 * One attachment in a grid; [number] counts from 1 among those of the same owner. A null [stepId] is
 * an attachment of the work.
 */
data class AttachmentTile(
    val id: String,
    val fileName: String,
    val kind: AttachmentKind,
    val number: Int,
    val durationS: Long?,
    val mimeType: String,
    val stepId: String? = null,
)

/** One import; a null [failure] means still running, a null [kind] not yet read. */
data class ImportRow(
    val jobId: String,
    val kind: AttachmentKind?,
    val failure: ImportFailure?,
    /** The owner is a step: it changes the text of a missing owner. */
    val ofStep: Boolean = false,
)

/** What is shown under one disassembly step. */
data class StepAttachments(
    val tiles: List<AttachmentTile> = emptyList(),
    val imports: List<ImportRow> = emptyList(),
    val error: AttachmentsError? = null,
)

/** The steps of the work: [live] now, [seen] at any time while the detail has been open. */
data class StepIds(val live: Set<String>, val seen: Set<String>)

/** A video over the size limit, waiting for "Aggiungi comunque". A null [stepId] is the work. */
data class LargeVideo(val uri: String, val sizeBytes: Long, val stepId: String? = null)

/** Failures that are not tied to an import job. */
enum class AttachmentsError {
    CameraUnavailable,
    PrepareFailed,
    DeleteFailed,
    GalleryUnavailable,
    VideoMissing,
    NoVideoPlayer,
    VideoOpenFailed,
}

/** The destination of a shot or of a choice, as saved while the other app is in front. */
fun savedTargetOf(stepId: String?): String = stepId.orEmpty()

/** Null if nothing was saved: the result must be ignored, never given to the work by mistake. */
fun targetOwnerOf(workId: String, saved: String?): AttachmentOwner? = when {
    saved == null -> null
    saved.isEmpty() -> AttachmentOwner.OfWork(workId)
    else -> AttachmentOwner.OfStep(saved)
}

/** What the screen itself is doing, apart from the data it observes. */
data class AttachmentsLocal(
    /** A shot or a choice is in progress: the actions that start another one are off. */
    val preparing: Boolean = false,
    /** Uri the camera must be opened with, until it has been. */
    val cameraRequest: String? = null,
    val largeVideo: LargeVideo? = null,
    val deleteTargetId: String? = null,
    val openedPhotoId: String? = null,
    /** A video is being handed to another app: a second tap is ignored. */
    val openingVideo: Boolean = false,
    val error: AttachmentsError? = null,
    /** The step [error] belongs to; null for the work. */
    val errorStepId: String? = null,
) {
    fun preparationStarted() = copy(preparing = true, error = null, errorStepId = null)

    fun preparationFinished() = copy(preparing = false, cameraRequest = null)

    fun preparationFailed(error: AttachmentsError, stepId: String? = null) =
        preparationFinished().copy(error = error, errorStepId = stepId)

    fun cameraReady(uri: String) = copy(cameraRequest = uri)

    fun cameraLaunched() = copy(cameraRequest = null)

    fun largeVideoFound(uri: String, sizeBytes: Long, stepId: String? = null) =
        preparationFinished().copy(largeVideo = LargeVideo(uri, sizeBytes, stepId))

    fun dismissLargeVideo() = copy(largeVideo = null)

    fun askDelete(id: String) = copy(deleteTargetId = id, error = null, errorStepId = null)

    fun dismissDelete() = copy(deleteTargetId = null)

    fun deleteFailed(stepId: String? = null) =
        copy(error = AttachmentsError.DeleteFailed, errorStepId = stepId)

    fun openPhoto(id: String) = copy(openedPhotoId = id, error = null, errorStepId = null)

    fun closePhoto() = copy(openedPhotoId = null)

    fun videoOpeningStarted() = copy(openingVideo = true, error = null, errorStepId = null)

    /** A null [error] is a video that was opened. */
    fun videoOpeningFinished(error: AttachmentsError? = null, stepId: String? = null) =
        copy(openingVideo = false, error = error, errorStepId = stepId)

    fun galleryUnavailable(stepId: String? = null) =
        preparationFailed(AttachmentsError.GalleryUnavailable, stepId)

    fun errorCleared() = copy(error = null, errorStepId = null)
}

/** [tiles], [imports] and [error] are those of the "Allegati" block of the work. */
data class WorkAttachmentsState(
    val tiles: List<AttachmentTile> = emptyList(),
    val imports: List<ImportRow> = emptyList(),
    /** Only the steps that have something to show. */
    val steps: Map<String, StepAttachments> = emptyMap(),
    /** False until the first read, so "no attachments" is never announced too early. */
    val loaded: Boolean = false,
    val loadFailed: Boolean = false,
    val preparing: Boolean = false,
    val cameraRequest: String? = null,
    val largeVideo: LargeVideo? = null,
    val deleteTarget: AttachmentTile? = null,
    /** The photo on the full screen viewer; null while it is closed or before the first read. */
    val openedPhoto: AttachmentTile? = null,
    val openingVideo: Boolean = false,
    val error: AttachmentsError? = null,
) {
    val isEmpty: Boolean get() = loaded && !loadFailed && tiles.isEmpty() && imports.isEmpty()

    /** The attachments of these steps; null if they are not known. No steps have none for sure. */
    fun attachmentCountOf(stepIds: List<String>): Int? = when {
        stepIds.isEmpty() -> 0
        !loaded || loadFailed -> null
        else -> stepIds.sumOf { steps[it]?.tiles?.size ?: 0 }
    }
}

/** The text of a deletion confirmation, with the line about the attachments if there is one. */
fun withAttachmentsLine(message: String, attachmentsLine: String?): String =
    listOfNotNull(message, attachmentsLine).joinToString("\n")

/**
 * A null [attachments] is a failed read; they are those of the work and of its steps. A null
 * [stepIds] means the steps are not known. The failed imports of a step that is gone are shown with
 * those of the work.
 */
fun workAttachmentsStateOf(
    attachments: List<Attachment>?,
    jobs: List<ImportJob>,
    owner: AttachmentOwner.OfWork,
    local: AttachmentsLocal,
    stepIds: StepIds? = null,
): WorkAttachmentsState {
    val all = attachments.orEmpty()
    val tiles = tilesOf(all, owner)
    val live = stepIds?.live.orEmpty()
    val gone = stepIds?.seen.orEmpty() - live
    val errorStepId = local.errorStepId?.takeIf { it in live }

    val steps = (live + all.mapNotNull { (it.owner as? AttachmentOwner.OfStep)?.stepId })
        .associateWith { stepId ->
            val stepOwner = AttachmentOwner.OfStep(stepId)
            StepAttachments(
                tiles = tilesOf(all, stepOwner),
                imports = jobs.filter { it.owner == stepOwner }.map(::importRowOf),
                error = local.error.takeIf { errorStepId == stepId },
            )
        }
        .filterValues { it != StepAttachments() }

    val workJobs = jobs.filter { job ->
        val jobOwner = job.owner
        jobOwner == owner ||
            (jobOwner is AttachmentOwner.OfStep && jobOwner.stepId in gone && job.status is ImportStatus.Failed)
    }
    val everyTile = tiles + steps.values.flatMap { it.tiles }

    return WorkAttachmentsState(
        tiles = tiles,
        imports = workJobs.map(::importRowOf),
        steps = steps,
        loaded = true,
        loadFailed = attachments == null,
        preparing = local.preparing,
        cameraRequest = local.cameraRequest,
        largeVideo = local.largeVideo,
        // Gone meanwhile: the confirmation closes by itself.
        deleteTarget = everyTile.firstOrNull { it.id == local.deleteTargetId },
        // Gone meanwhile: the viewer closes by itself.
        openedPhoto = everyTile.firstOrNull { it.id == local.openedPhotoId && it.kind == AttachmentKind.Photo },
        openingVideo = local.openingVideo,
        error = local.error.takeIf { errorStepId == null },
    )
}

private fun tilesOf(attachments: List<Attachment>, owner: AttachmentOwner): List<AttachmentTile> {
    val stepId = (owner as? AttachmentOwner.OfStep)?.stepId
    return attachments
        .filter { it.owner == owner }
        .sortedBy { it.position }
        .mapIndexed { index, it ->
            AttachmentTile(it.id, it.fileName, it.kind, index + 1, it.durationS, it.mimeType, stepId)
        }
}

private fun importRowOf(job: ImportJob): ImportRow = ImportRow(
    jobId = job.id,
    kind = job.kind,
    failure = (job.status as? ImportStatus.Failed)?.failure,
    ofStep = job.owner is AttachmentOwner.OfStep,
)

package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.attachments.ImportFailure
import it.marcocalbucci.pitlane.attachments.ImportJob
import it.marcocalbucci.pitlane.attachments.ImportStatus
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner

// Pure logic of the attachments of a work: no Android dependencies.

/** One attachment in the grid; [number] counts from 1 among those of the work. */
data class AttachmentTile(
    val id: String,
    val fileName: String,
    val kind: AttachmentKind,
    val number: Int,
    val durationS: Long?,
    val mimeType: String,
)

/** One import of this work; a null [failure] means still running, a null [kind] not yet read. */
data class ImportRow(val jobId: String, val kind: AttachmentKind?, val failure: ImportFailure?)

/** A video over the size limit, waiting for "Aggiungi comunque". */
data class LargeVideo(val uri: String, val sizeBytes: Long)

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

/** What the screen itself is doing, apart from the data it observes. */
data class AttachmentsLocal(
    /** A shot or a choice is in progress: the two buttons are off. */
    val preparing: Boolean = false,
    /** Uri the camera must be opened with, until it has been. */
    val cameraRequest: String? = null,
    val largeVideo: LargeVideo? = null,
    val deleteTargetId: String? = null,
    val openedPhotoId: String? = null,
    /** A video is being handed to another app: a second tap is ignored. */
    val openingVideo: Boolean = false,
    val error: AttachmentsError? = null,
) {
    fun preparationStarted() = copy(preparing = true, error = null)

    fun preparationFinished() = copy(preparing = false, cameraRequest = null)

    fun preparationFailed(error: AttachmentsError) = preparationFinished().copy(error = error)

    fun cameraReady(uri: String) = copy(cameraRequest = uri)

    fun cameraLaunched() = copy(cameraRequest = null)

    fun largeVideoFound(uri: String, sizeBytes: Long) =
        preparationFinished().copy(largeVideo = LargeVideo(uri, sizeBytes))

    fun dismissLargeVideo() = copy(largeVideo = null)

    fun askDelete(id: String) = copy(deleteTargetId = id, error = null)

    fun dismissDelete() = copy(deleteTargetId = null)

    fun deleteFailed() = copy(error = AttachmentsError.DeleteFailed)

    fun openPhoto(id: String) = copy(openedPhotoId = id, error = null)

    fun closePhoto() = copy(openedPhotoId = null)

    fun videoOpeningStarted() = copy(openingVideo = true, error = null)

    /** A null [error] is a video that was opened. */
    fun videoOpeningFinished(error: AttachmentsError? = null) = copy(openingVideo = false, error = error)

    fun galleryUnavailable() = preparationFailed(AttachmentsError.GalleryUnavailable)

    fun errorCleared() = copy(error = null)
}

data class WorkAttachmentsState(
    val tiles: List<AttachmentTile> = emptyList(),
    val imports: List<ImportRow> = emptyList(),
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
}

/** A null [attachments] is a failed read. Only the attachments and the jobs of [owner] are kept. */
fun workAttachmentsStateOf(
    attachments: List<Attachment>?,
    jobs: List<ImportJob>,
    owner: AttachmentOwner,
    local: AttachmentsLocal,
): WorkAttachmentsState {
    val tiles = attachments.orEmpty()
        .filter { it.owner == owner }
        .sortedBy { it.position }
        .mapIndexed { index, it ->
            AttachmentTile(it.id, it.fileName, it.kind, index + 1, it.durationS, it.mimeType)
        }
    return WorkAttachmentsState(
        tiles = tiles,
        imports = jobs
            .filter { it.owner == owner }
            .map { ImportRow(it.id, it.kind, (it.status as? ImportStatus.Failed)?.failure) },
        loaded = true,
        loadFailed = attachments == null,
        preparing = local.preparing,
        cameraRequest = local.cameraRequest,
        largeVideo = local.largeVideo,
        // Gone meanwhile: the confirmation closes by itself.
        deleteTarget = tiles.firstOrNull { it.id == local.deleteTargetId },
        // Gone meanwhile: the viewer closes by itself.
        openedPhoto = tiles.firstOrNull { it.id == local.openedPhotoId && it.kind == AttachmentKind.Photo },
        openingVideo = local.openingVideo,
        error = local.error,
    )
}

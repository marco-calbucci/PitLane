package it.marcocalbucci.pitlane.ui.works

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.attachments.AttachmentImporter
import it.marcocalbucci.pitlane.attachments.CameraCapture
import it.marcocalbucci.pitlane.attachments.VideoOpenResult
import it.marcocalbucci.pitlane.attachments.VideoOpener
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.usecase.AttachmentResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteAttachment
import it.marcocalbucci.pitlane.domain.usecase.ObserveDisassembly
import it.marcocalbucci.pitlane.domain.usecase.ObserveWorkAttachments
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The attachments of one work and of its disassembly steps. Scope: the back stack entry of the
 * detail route. A null `stepId` in the actions means the work itself.
 */
class WorkAttachmentsViewModel(
    observeWorkAttachments: ObserveWorkAttachments,
    observeDisassembly: ObserveDisassembly,
    private val importer: AttachmentImporter,
    private val cameraCapture: CameraCapture,
    private val deleteAttachment: DeleteAttachment,
    private val videoOpener: VideoOpener,
    private val savedState: SavedStateHandle,
    private val workId: String,
) : ViewModel() {

    private val owner = AttachmentOwner.OfWork(workId)
    // The open photo survives rotation and process restore.
    private val local = MutableStateFlow(AttachmentsLocal(openedPhotoId = savedState[KEY_OPENED_PHOTO]))

    private val attachments: Flow<List<Attachment>?> = observeWorkAttachments(workId)
        .map<List<Attachment>, List<Attachment>?> { it }
        .catch { emit(null) }

    /** Remembered to show the failed imports of a step deleted while they were running. */
    private val seenStepIds = mutableSetOf<String>()

    private val stepIds: Flow<StepIds?> = observeDisassembly(workId)
        .map { sections ->
            val live = sections.flatMap { section -> section.steps.map { it.id } }.toSet()
            seenStepIds += live
            StepIds(live, seenStepIds.toSet()) as StepIds?
        }
        .catch { emit(null) }

    val state: StateFlow<WorkAttachmentsState> =
        combine(attachments, stepIds, importer.jobs, local) { attachments, stepIds, jobs, local ->
            workAttachmentsStateOf(attachments, jobs, owner, local, stepIds)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WorkAttachmentsState())

    /** "Scatta foto": creates the temporary file, then asks the screen to open the camera. */
    fun takePhoto(stepId: String? = null) {
        if (local.value.preparing) return
        local.update { it.preparationStarted() }
        // Saved before the camera opens: the app process can be closed while it is in front.
        savedState[KEY_TARGET] = savedTargetOf(stepId)
        viewModelScope.launch {
            try {
                val capture = cameraCapture.prepare()
                savedState[KEY_CAPTURE_PATH] = capture.file.path
                local.update { it.cameraReady(capture.uri.toString()) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                savedState.remove<String>(KEY_TARGET)
                local.update { it.preparationFailed(AttachmentsError.PrepareFailed, stepId) }
            }
        }
    }

    fun onCameraLaunched() {
        local.update { it.cameraLaunched() }
    }

    /** No app can take the photo. */
    fun onCameraUnavailable() {
        takeCaptureFile()?.delete()
        val stepId = stepIdOf(takeTarget())
        local.update { it.preparationFailed(AttachmentsError.CameraUnavailable, stepId) }
    }

    fun onCaptureResult(saved: Boolean) {
        val file = takeCaptureFile()
        val target = takeTarget()
        if (file != null) {
            if (saved && target != null) importer.importCaptured(target, file) else file.delete()
        }
        local.update { it.preparationFinished() }
    }

    /** "Scegli dalla galleria": true if the picker can be opened now. */
    fun startPicking(stepId: String? = null): Boolean {
        if (local.value.preparing) return false
        local.update { it.preparationStarted() }
        // Saved before the picker opens, as for the camera.
        savedState[KEY_TARGET] = savedTargetOf(stepId)
        return true
    }

    /** A null [uri] is a picker closed without a choice. */
    fun onPicked(uri: Uri?) {
        val target = takeTarget()
        if (uri == null || target == null) {
            local.update { it.preparationFinished() }
            return
        }
        val stepId = stepIdOf(target)
        local.update { it.preparationStarted() }
        viewModelScope.launch {
            try {
                val picked = importer.inspect(uri)
                val size = picked.sizeBytes
                if (picked.isLargeVideo && size != null) {
                    local.update { it.largeVideoFound(uri.toString(), size, stepId) }
                } else {
                    importer.importPicked(target, uri)
                    local.update { it.preparationFinished() }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                local.update { it.preparationFailed(AttachmentsError.PrepareFailed, stepId) }
            }
        }
    }

    fun confirmLargeVideo() {
        val video = local.value.largeVideo ?: return
        // Closed at once: a second tap finds nothing to add.
        local.update { it.dismissLargeVideo() }
        val target = video.stepId?.let { AttachmentOwner.OfStep(it) } ?: owner
        importer.importPicked(target, Uri.parse(video.uri))
    }

    fun dismissLargeVideo() {
        local.update { it.dismissLargeVideo() }
    }

    /** A photo goes on the full screen viewer, a video to an app of the system. */
    fun openAttachment(tile: AttachmentTile) {
        when (tile.kind) {
            AttachmentKind.Photo -> {
                savedState[KEY_OPENED_PHOTO] = tile.id
                local.update { it.openPhoto(tile.id) }
            }

            AttachmentKind.Video -> openVideo(tile)
        }
    }

    fun closePhoto() {
        savedState.remove<String>(KEY_OPENED_PHOTO)
        local.update { it.closePhoto() }
    }

    /** No app can show the gallery picker. */
    fun onGalleryUnavailable() {
        val stepId = stepIdOf(takeTarget())
        local.update { it.galleryUnavailable(stepId) }
    }

    private fun openVideo(tile: AttachmentTile) {
        if (local.value.openingVideo) return
        local.update { it.videoOpeningStarted() }
        viewModelScope.launch {
            val error = when (videoOpener.open(tile.fileName, tile.mimeType)) {
                VideoOpenResult.Opened -> null
                VideoOpenResult.Missing -> AttachmentsError.VideoMissing
                VideoOpenResult.NoApp -> AttachmentsError.NoVideoPlayer
                VideoOpenResult.Failed -> AttachmentsError.VideoOpenFailed
            }
            local.update { it.videoOpeningFinished(error, tile.stepId) }
        }
    }

    fun askDelete(id: String) {
        local.update { it.askDelete(id) }
    }

    fun dismissDelete() {
        local.update { it.dismissDelete() }
    }

    /** Logical deletion: the file stays on disk until the purge. */
    fun confirmDelete() {
        val id = local.value.deleteTargetId ?: return
        val stepId = state.value.deleteTarget?.stepId
        local.update { it.dismissDelete() }
        viewModelScope.launch {
            val result = try {
                deleteAttachment(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                null
            }
            if (result != AttachmentResult.Deleted && result != AttachmentResult.AttachmentNotFound) {
                local.update { it.deleteFailed(stepId) }
            }
        }
    }

    fun dismissImport(jobId: String) {
        importer.dismiss(jobId)
    }

    /** Before opening another panel: an old failure is not left on screen. */
    fun clearError() {
        local.update { it.errorCleared() }
    }

    private fun takeCaptureFile(): File? = savedState.remove<String>(KEY_CAPTURE_PATH)?.let(::File)

    private fun takeTarget(): AttachmentOwner? = targetOwnerOf(workId, savedState.remove<String>(KEY_TARGET))

    private fun stepIdOf(target: AttachmentOwner?): String? = (target as? AttachmentOwner.OfStep)?.stepId

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val KEY_CAPTURE_PATH = "capturePath"
        private const val KEY_TARGET = "attachmentTarget"
        private const val KEY_OPENED_PHOTO = "openedPhotoId"

        fun factory(container: AppContainer, workId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkAttachmentsViewModel(
                        observeWorkAttachments = container.observeWorkAttachments,
                        observeDisassembly = container.observeDisassembly,
                        importer = container.attachmentImporter,
                        cameraCapture = container.cameraCapture,
                        deleteAttachment = container.deleteAttachment,
                        videoOpener = container.videoOpener,
                        savedState = createSavedStateHandle(),
                        workId = workId,
                    )
                }
            }
    }
}

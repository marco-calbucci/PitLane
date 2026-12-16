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
import it.marcocalbucci.pitlane.domain.usecase.ObserveAttachments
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

/** The attachments of one work. Scope: the back stack entry of the detail route. */
class WorkAttachmentsViewModel(
    observeAttachments: ObserveAttachments,
    private val importer: AttachmentImporter,
    private val cameraCapture: CameraCapture,
    private val deleteAttachment: DeleteAttachment,
    private val videoOpener: VideoOpener,
    private val savedState: SavedStateHandle,
    workId: String,
) : ViewModel() {

    private val owner = AttachmentOwner.OfWork(workId)
    // The open photo survives rotation and process restore.
    private val local = MutableStateFlow(AttachmentsLocal(openedPhotoId = savedState[KEY_OPENED_PHOTO]))

    private val attachments: Flow<List<Attachment>?> = observeAttachments(owner)
        .map<List<Attachment>, List<Attachment>?> { it }
        .catch { emit(null) }

    val state: StateFlow<WorkAttachmentsState> =
        combine(attachments, importer.jobs, local) { attachments, jobs, local ->
            workAttachmentsStateOf(attachments, jobs, owner, local)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WorkAttachmentsState())

    /** "Scatta foto": creates the temporary file, then asks the screen to open the camera. */
    fun takePhoto() {
        if (local.value.preparing) return
        local.update { it.preparationStarted() }
        viewModelScope.launch {
            try {
                val capture = cameraCapture.prepare()
                // Saved before the camera opens: the app process can be closed while it is in front.
                savedState[KEY_CAPTURE_PATH] = capture.file.path
                local.update { it.cameraReady(capture.uri.toString()) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                local.update { it.preparationFailed(AttachmentsError.PrepareFailed) }
            }
        }
    }

    fun onCameraLaunched() {
        local.update { it.cameraLaunched() }
    }

    /** No app can take the photo. */
    fun onCameraUnavailable() {
        takeCaptureFile()?.delete()
        local.update { it.preparationFailed(AttachmentsError.CameraUnavailable) }
    }

    fun onCaptureResult(saved: Boolean) {
        val file = takeCaptureFile()
        if (file != null) {
            if (saved) importer.importCaptured(owner, file) else file.delete()
        }
        local.update { it.preparationFinished() }
    }

    /** "Scegli dalla galleria": true if the picker can be opened now. */
    fun startPicking(): Boolean {
        if (local.value.preparing) return false
        local.update { it.preparationStarted() }
        return true
    }

    /** A null [uri] is a picker closed without a choice. */
    fun onPicked(uri: Uri?) {
        if (uri == null) {
            local.update { it.preparationFinished() }
            return
        }
        local.update { it.preparationStarted() }
        viewModelScope.launch {
            try {
                val picked = importer.inspect(uri)
                val size = picked.sizeBytes
                if (picked.isLargeVideo && size != null) {
                    local.update { it.largeVideoFound(uri.toString(), size) }
                } else {
                    importer.importPicked(owner, uri)
                    local.update { it.preparationFinished() }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                local.update { it.preparationFailed(AttachmentsError.PrepareFailed) }
            }
        }
    }

    fun confirmLargeVideo() {
        val video = local.value.largeVideo ?: return
        // Closed at once: a second tap finds nothing to add.
        local.update { it.dismissLargeVideo() }
        importer.importPicked(owner, Uri.parse(video.uri))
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
        local.update { it.galleryUnavailable() }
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
            local.update { it.videoOpeningFinished(error) }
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
                local.update { it.deleteFailed() }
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

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val KEY_CAPTURE_PATH = "capturePath"
        private const val KEY_OPENED_PHOTO = "openedPhotoId"

        fun factory(container: AppContainer, workId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    WorkAttachmentsViewModel(
                        observeAttachments = container.observeAttachments,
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

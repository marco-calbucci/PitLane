package it.marcocalbucci.pitlane.attachments

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.data.media.PhotoProcessor
import it.marcocalbucci.pitlane.data.media.PhotoResult
import it.marcocalbucci.pitlane.data.media.VideoMetadataReader
import it.marcocalbucci.pitlane.domain.model.AttachmentInput
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.usecase.AddAttachment
import it.marcocalbucci.pitlane.domain.usecase.AttachmentResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the picker tells about a source before the import. */
data class PickedFile(val type: MediaType?, val sizeBytes: Long?) {
    val isLargeVideo: Boolean get() = AttachmentImportRules.isLargeVideo(type?.kind, sizeBytes)
}

/**
 * Stores photos and videos as attachments. The imports run in [scope] (the application scope), so
 * they go on when the screen that started them is left, one at a time. [jobs] holds the running and
 * the failed ones.
 */
class AttachmentImporter(
    context: Context,
    private val scope: CoroutineScope,
    private val files: AttachmentFileStore,
    private val photos: PhotoProcessor,
    private val videos: VideoMetadataReader,
    private val addAttachment: AddAttachment,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val mutex = Mutex()
    private val state = MutableStateFlow<List<ImportJob>>(emptyList())

    val jobs: StateFlow<List<ImportJob>> = state.asStateFlow()

    suspend fun inspect(uri: Uri): PickedFile = withContext(ioContext) {
        var name: String? = null
        var size: Long? = null
        // Providers belong to other apps: any of these calls can fail, and the missing value stays null.
        val mimeType = try {
            resolver.getType(uri)
        } catch (_: RuntimeException) {
            null
        }
        try {
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            resolver.query(uri, columns, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameColumn >= 0 && !cursor.isNull(nameColumn)) name = cursor.getString(nameColumn)
                    val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                        size = cursor.getLong(sizeColumn).takeIf { it >= 0 }
                    }
                }
            }
        } catch (_: RuntimeException) {
            // Name and size stay unknown.
        }
        PickedFile(AttachmentImportRules.typeOf(mimeType, name), size)
    }

    /** A photo or a video chosen with a picker. */
    fun importPicked(owner: AttachmentOwner, uri: Uri) {
        start(owner, kind = null) { jobId ->
            val type = inspect(uri).type ?: return@start ImportFailure.UnknownFormat
            state.update { ImportJobs.identified(it, jobId, type.kind) }
            when (type.kind) {
                AttachmentKind.Photo -> savePhoto(owner) { resolver.openInputStream(uri) }
                AttachmentKind.Video -> saveVideo(owner, uri, type)
            }
        }
    }

    /** A photo taken with [CameraCapture]; [file] is deleted when the import ends, however it ends. */
    fun importCaptured(owner: AttachmentOwner, file: File) {
        start(owner, AttachmentKind.Photo) {
            try {
                savePhoto(owner) { file.inputStream() }
            } finally {
                withContext(ioContext) { file.delete() }
            }
        }
    }

    /** Closes the error of a failed import. */
    fun dismiss(jobId: String) {
        state.update { ImportJobs.dismissed(it, jobId) }
    }

    private fun start(
        owner: AttachmentOwner,
        kind: AttachmentKind?,
        block: suspend (jobId: String) -> ImportFailure?,
    ) {
        val id = UUID.randomUUID().toString()
        state.update { ImportJobs.started(it, ImportJob(id, owner, kind)) }
        scope.launch {
            val failure = try {
                mutex.withLock { block(id) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // I/O, permission on the source, database: the job shows the failure instead of crashing.
                ImportFailure.StorageError
            }
            state.update {
                if (failure == null) ImportJobs.succeeded(it, id) else ImportJobs.failed(it, id, failure)
            }
        }
    }

    private suspend fun savePhoto(owner: AttachmentOwner, open: () -> InputStream?): ImportFailure? {
        val photo = when (val result = photos.process(open)) {
            is PhotoResult.Ready -> result
            PhotoResult.Unreadable -> return ImportFailure.Unreadable
        }
        val fileName = AttachmentImportRules.fileName(AttachmentImportRules.PHOTO_EXTENSION)
        return save(owner, fileName, photo.bytes.inputStream()) {
            AttachmentInput(
                kind = AttachmentKind.Photo,
                fileName = fileName,
                mimeType = AttachmentImportRules.PHOTO_MIME_TYPE,
                sizeBytes = photo.bytes.size.toLong(),
                width = photo.width,
                height = photo.height,
            )
        }
    }

    /** The original stream is copied as it is; the metadata are read from the stored copy. */
    private suspend fun saveVideo(owner: AttachmentOwner, uri: Uri, type: MediaType): ImportFailure? {
        val source = withContext(ioContext) {
            try {
                resolver.openInputStream(uri)
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        } ?: return ImportFailure.Unreadable
        val fileName = AttachmentImportRules.fileName(type.extension)
        return save(owner, fileName, source) {
            val stored = checkNotNull(files.fileOf(fileName))
            val info = videos.read(stored)
            AttachmentInput(
                kind = AttachmentKind.Video,
                fileName = fileName,
                mimeType = type.mimeType,
                sizeBytes = stored.length(),
                width = info.width,
                height = info.height,
                durationS = info.durationS,
            )
        }
    }

    /** File first, then the row: the store removes the file if the row is not recorded. */
    private suspend fun save(
        owner: AttachmentOwner,
        fileName: String,
        source: InputStream,
        input: suspend () -> AttachmentInput,
    ): ImportFailure? {
        var result: AttachmentResult? = null
        val stored = files.store(fileName, source) {
            val added = addAttachment(owner, input())
            result = added
            added is AttachmentResult.Saved
        }
        if (stored) return null
        return result?.let(AttachmentImportRules::failureOf) ?: ImportFailure.StorageError
    }
}

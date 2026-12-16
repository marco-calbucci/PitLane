package it.marcocalbucci.pitlane.attachments

import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.rules.AttachmentRules
import it.marcocalbucci.pitlane.domain.usecase.AttachmentResult
import java.time.Duration
import java.util.Locale
import java.util.UUID

/** Why an import did not end with a saved attachment. The texts belong to the UI. */
enum class ImportFailure {
    /** Neither a photo nor a video, or a video without a usable mime type or extension. */
    UnknownFormat,

    /** The source cannot be opened or decoded. */
    Unreadable,

    /** The work or the step is not live any more. */
    OwnerNotFound,

    /** The metadata did not pass the domain validation. */
    InvalidData,

    /** The repository refused the write. */
    Rejected,

    /** The file could not be written, or an unexpected error stopped the import. */
    StorageError,
}

/** What gets stored: for a photo it is always the JPEG produced by the app, whatever the source was. */
data class MediaType(val kind: AttachmentKind, val mimeType: String, val extension: String)

/** Pure rules of the import pipeline (no Android, runs on the PC). */
object AttachmentImportRules {
    const val PHOTO_MIME_TYPE: String = "image/jpeg"
    const val PHOTO_EXTENSION: String = "jpg"

    /** Temporary files of the camera older than this are removed before a new shot. */
    val CAPTURE_MAX_AGE: Duration = Duration.ofHours(24)

    private val PhotoType = MediaType(AttachmentKind.Photo, PHOTO_MIME_TYPE, PHOTO_EXTENSION)

    private val photoExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")

    private val videoExtensionsByMime = mapOf(
        "video/mp4" to "mp4",
        "video/quicktime" to "mov",
        "video/webm" to "webm",
        "video/3gpp" to "3gp",
        "video/3gpp2" to "3g2",
        "video/x-matroska" to "mkv",
        "video/x-msvideo" to "avi",
        "video/avi" to "avi",
        "video/mpeg" to "mpg",
        "video/mp2t" to "ts",
        "video/x-m4v" to "m4v",
    )

    /** For a source without mime type: the first mime type of the table wins for an extension. */
    private val videoMimeByExtension: Map<String, String> =
        videoExtensionsByMime.entries.reversed().associate { (mime, extension) -> extension to mime }

    private val extensionPattern = Regex("[a-z0-9]{1,5}")

    /**
     * The mime type decides; the extension of [displayName] is the fallback when the mime type is
     * missing or generic, or when it is a video type without a known extension. Null if the source
     * cannot be stored.
     */
    fun typeOf(mimeType: String?, displayName: String?): MediaType? {
        val mime = mimeType?.trim()?.lowercase(Locale.ROOT)
            ?.takeUnless { it.isEmpty() || it.endsWith("/*") || it == "application/octet-stream" }
        val extension = extensionOf(displayName)
        return when {
            mime == null -> when {
                extension == null -> null
                extension in photoExtensions -> PhotoType
                else -> videoMimeByExtension[extension]?.let { MediaType(AttachmentKind.Video, it, extension) }
            }

            mime.startsWith("image/") -> PhotoType

            mime.startsWith("video/") && mime.length > "video/".length ->
                (videoExtensionsByMime[mime] ?: extension)?.let { MediaType(AttachmentKind.Video, mime, it) }

            else -> null
        }
    }

    fun fileName(extension: String, uuid: String = UUID.randomUUID().toString()): String = "$uuid.$extension"

    /** A video of unknown size is imported without warning. */
    fun isLargeVideo(kind: AttachmentKind?, sizeBytes: Long?): Boolean =
        kind != null && sizeBytes != null && AttachmentRules.isLargeVideo(kind, sizeBytes)

    /** Null for a saved attachment. */
    fun failureOf(result: AttachmentResult): ImportFailure? = when (result) {
        is AttachmentResult.Saved -> null
        AttachmentResult.OwnerNotFound -> ImportFailure.OwnerNotFound
        is AttachmentResult.Invalid -> ImportFailure.InvalidData
        AttachmentResult.Rejected -> ImportFailure.Rejected
        // Results of the deletion: adding an attachment never returns them.
        AttachmentResult.Deleted, AttachmentResult.AttachmentNotFound -> ImportFailure.Rejected
    }

    /** [lastModifiedMillis] is 0 when it cannot be read: such a file is kept. */
    fun isStaleCapture(lastModifiedMillis: Long, nowMillis: Long): Boolean =
        lastModifiedMillis > 0L && nowMillis - lastModifiedMillis > CAPTURE_MAX_AGE.toMillis()

    private fun extensionOf(displayName: String?): String? =
        displayName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { extensionPattern.matches(it) }
}

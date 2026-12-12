package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.AttachmentInput
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import java.util.Locale

enum class AttachmentError {
    FileNameInvalid,
    MimeMismatch,
    SizeNegative,
    DimensionInvalid,
    DurationNotAllowed,
    DurationNegative,
}

object AttachmentRules {
    /** Above this size (200 MiB) the UI warns about a video; it is never a refusal. */
    const val LARGE_VIDEO_BYTES: Long = 200L * 1024 * 1024

    fun isLargeVideo(kind: AttachmentKind, sizeBytes: Long): Boolean =
        kind == AttachmentKind.Video && sizeBytes > LARGE_VIDEO_BYTES
}

object AttachmentValidator {
    /**
     * Normalizes the mime type (trimmed, lower case) and checks the metadata. The file name is
     * checked as it is: it must be `<name>.<ext>` with both parts not blank, without leading or
     * trailing spaces and with no path separator.
     * Photos need an `image/` mime type, videos a `video/` one; only videos have a duration.
     */
    fun validate(input: AttachmentInput): Validation<AttachmentInput, AttachmentError> {
        val normalized = input.copy(mimeType = input.mimeType.trim().lowercase(Locale.ROOT))
        val errors = buildList {
            if (!isValidFileName(normalized.fileName)) add(AttachmentError.FileNameInvalid)
            if (!mimeMatches(normalized.kind, normalized.mimeType)) add(AttachmentError.MimeMismatch)
            if (normalized.sizeBytes < 0) add(AttachmentError.SizeNegative)
            if ((normalized.width ?: 1) <= 0 || (normalized.height ?: 1) <= 0) add(AttachmentError.DimensionInvalid)
            val duration = normalized.durationS
            if (duration != null) {
                if (normalized.kind != AttachmentKind.Video) {
                    add(AttachmentError.DurationNotAllowed)
                } else if (duration < 0) {
                    add(AttachmentError.DurationNegative)
                }
            }
        }
        return if (errors.isEmpty()) Validation.Valid(normalized) else Validation.Invalid(errors)
    }

    /**
     * Rejects for example "", ".jpg", "file.", "..", "..jpg", "dir/a.jpg", "dir\a.jpg" and names with a
     * leading or trailing space in the name or in the extension (" a.jpg", "a .jpg", "a. jpg", "a.jpg ").
     * Spaces inside a part ("my photo.jpg") are allowed.
     */
    fun isValidFileName(name: String): Boolean {
        if ('/' in name || '\\' in name) return false
        val dot = name.lastIndexOf('.')
        if (dot < 0) return false
        val base = name.substring(0, dot)
        val extension = name.substring(dot + 1)
        if (base.trim('.').isBlank() || extension.isBlank()) return false
        return base == base.trim() && extension == extension.trim()
    }

    private fun mimeMatches(kind: AttachmentKind, mimeType: String): Boolean {
        val prefix = when (kind) {
            AttachmentKind.Photo -> "image/"
            AttachmentKind.Video -> "video/"
        }
        return mimeType.startsWith(prefix) && mimeType.length > prefix.length
    }
}

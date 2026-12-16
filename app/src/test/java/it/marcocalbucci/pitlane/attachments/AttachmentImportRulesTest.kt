package it.marcocalbucci.pitlane.attachments

import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.rules.AttachmentError
import it.marcocalbucci.pitlane.domain.rules.AttachmentRules
import it.marcocalbucci.pitlane.domain.rules.AttachmentValidator
import it.marcocalbucci.pitlane.domain.usecase.AttachmentResult
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentImportRulesTest {

    private val photo = MediaType(AttachmentKind.Photo, "image/jpeg", "jpg")

    private fun video(mimeType: String, extension: String) = MediaType(AttachmentKind.Video, mimeType, extension)

    @Test
    fun anyImageBecomesAJpeg() {
        assertEquals(photo, AttachmentImportRules.typeOf("image/png", "a.png"))
        assertEquals(photo, AttachmentImportRules.typeOf("image/heic", null))
    }

    @Test
    fun videoExtensionComesFromTheMimeTypeFirst() {
        assertEquals(video("video/mp4", "mp4"), AttachmentImportRules.typeOf(" Video/MP4 ", "clip.mov"))
        assertEquals(video("video/quicktime", "mov"), AttachmentImportRules.typeOf("video/quicktime", null))
    }

    @Test
    fun unknownVideoMimeTypeFallsBackToTheDisplayName() {
        assertEquals(video("video/x-strange", "xyz"), AttachmentImportRules.typeOf("video/x-strange", "clip.XYZ"))
    }

    @Test
    fun missingOrGenericMimeTypeFallsBackToTheDisplayName() {
        assertEquals(video("video/mp4", "mp4"), AttachmentImportRules.typeOf(null, "clip.mp4"))
        assertEquals(video("video/avi", "avi").extension, AttachmentImportRules.typeOf("video/*", "a.avi")?.extension)
        assertEquals(photo, AttachmentImportRules.typeOf("application/octet-stream", "IMG.JPEG"))
    }

    @Test
    fun sourceWithoutUsableTypeIsRefused() {
        assertNull(AttachmentImportRules.typeOf(null, null))
        assertNull(AttachmentImportRules.typeOf(null, "clip"))
        assertNull(AttachmentImportRules.typeOf(null, "notes.txt"))
        assertNull(AttachmentImportRules.typeOf("video/x-strange", "clip"))
        assertNull(AttachmentImportRules.typeOf("video/x-strange", "clip.a b"))
        assertNull(AttachmentImportRules.typeOf("video/x-strange", "clip./x"))
        assertNull(AttachmentImportRules.typeOf("application/pdf", "a.jpg"))
    }

    @Test
    fun fileNameIsUuidAndExtensionAndIsAccepted() {
        assertEquals("abc.mp4", AttachmentImportRules.fileName("mp4", uuid = "abc"))
        assertTrue(AttachmentValidator.isValidFileName(AttachmentImportRules.fileName("jpg")))
    }

    @Test
    fun onlyAVideoOfKnownSizeAboveTheLimitIsLarge() {
        val above = AttachmentRules.LARGE_VIDEO_BYTES + 1
        assertTrue(AttachmentImportRules.isLargeVideo(AttachmentKind.Video, above))
        assertFalse(AttachmentImportRules.isLargeVideo(AttachmentKind.Video, AttachmentRules.LARGE_VIDEO_BYTES))
        assertFalse(AttachmentImportRules.isLargeVideo(AttachmentKind.Video, null))
        assertFalse(AttachmentImportRules.isLargeVideo(AttachmentKind.Photo, above))
        assertFalse(AttachmentImportRules.isLargeVideo(null, above))
    }

    @Test
    fun resultsMapToFailures() {
        val saved = Attachment(
            id = "a",
            motorcycleId = "m",
            owner = AttachmentOwner.OfWork("w"),
            kind = AttachmentKind.Photo,
            fileName = "a.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 1,
            width = null,
            height = null,
            durationS = null,
            position = 0,
            createdAt = Instant.EPOCH,
        )
        assertNull(AttachmentImportRules.failureOf(AttachmentResult.Saved(saved)))
        assertEquals(
            ImportFailure.OwnerNotFound,
            AttachmentImportRules.failureOf(AttachmentResult.OwnerNotFound),
        )
        assertEquals(
            ImportFailure.InvalidData,
            AttachmentImportRules.failureOf(AttachmentResult.Invalid(listOf(AttachmentError.MimeMismatch))),
        )
        assertEquals(ImportFailure.Rejected, AttachmentImportRules.failureOf(AttachmentResult.Rejected))
    }

    @Test
    fun captureIsStaleOnlyAfter24Hours() {
        val now = 1_000_000_000L
        val maxAge = AttachmentImportRules.CAPTURE_MAX_AGE.toMillis()
        assertTrue(AttachmentImportRules.isStaleCapture(now - maxAge - 1, now))
        assertFalse(AttachmentImportRules.isStaleCapture(now - maxAge, now))
        assertFalse(AttachmentImportRules.isStaleCapture(0L, now))
    }
}

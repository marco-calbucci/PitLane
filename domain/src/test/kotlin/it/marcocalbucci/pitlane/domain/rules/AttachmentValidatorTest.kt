package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentInput
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AttachmentValidatorTest {
    private fun photo(
        fileName: String = "a1b2.jpg",
        mimeType: String = "image/jpeg",
        sizeBytes: Long = 1_000L,
        width: Int? = 2560,
        height: Int? = 1920,
        durationS: Long? = null,
    ) = AttachmentInput(AttachmentKind.Photo, fileName, mimeType, sizeBytes, width, height, durationS)

    private fun video(
        mimeType: String = "video/mp4",
        durationS: Long? = 30L,
    ) = AttachmentInput(AttachmentKind.Video, "c3d4.mp4", mimeType, 5_000_000L, 1920, 1080, durationS)

    private fun codesOf(input: AttachmentInput): List<AttachmentError> {
        val result = AttachmentValidator.validate(input)
        assertTrue("expected invalid but was $result", result is Validation.Invalid)
        return (result as Validation.Invalid).errors
    }

    @Test
    fun validInputsPassAndTheMimeTypeIsNormalized() {
        assertEquals(Validation.Valid(photo()), AttachmentValidator.validate(photo(mimeType = " IMAGE/JPEG ")))
        assertEquals(Validation.Valid(video()), AttachmentValidator.validate(video()))
        assertTrue(AttachmentValidator.validate(photo(width = null, height = null, sizeBytes = 0L)) is Validation.Valid)
    }

    @Test
    fun fileNamesNeedANameAndAnExtensionWithoutSeparators() {
        for (bad in listOf("", "foto", ".jpg", "file.", "..", "..jpg", " .jpg", "a. ", "dir/a.jpg", "dir\\a.jpg")) {
            assertEquals("name=$bad", listOf(AttachmentError.FileNameInvalid), codesOf(photo(fileName = bad)))
        }
        for (good in listOf("a.jpg", "3f2a9c1e-0000-4000-8000-000000000000.jpg", "a.b.mp4", "my photo.jpg")) {
            assertTrue("name=$good", AttachmentValidator.isValidFileName(good))
        }
    }

    @Test
    fun leadingAndTrailingSpacesInTheNameOrTheExtensionAreRefused() {
        for (bad in listOf(" a.jpg", "a .jpg", "a. jpg", "a.jpg ", " a.jpg ", "a\t.jpg", "a.jpg\n")) {
            assertFalse("name=$bad", AttachmentValidator.isValidFileName(bad))
            assertEquals("name=$bad", listOf(AttachmentError.FileNameInvalid), codesOf(photo(fileName = bad)))
        }
    }

    @Test
    fun theMimeTypeMustMatchTheKind() {
        assertEquals(listOf(AttachmentError.MimeMismatch), codesOf(photo(mimeType = "video/mp4")))
        assertEquals(listOf(AttachmentError.MimeMismatch), codesOf(photo(mimeType = "image/")))
        assertEquals(listOf(AttachmentError.MimeMismatch), codesOf(photo(mimeType = "application/pdf")))
        assertEquals(listOf(AttachmentError.MimeMismatch), codesOf(video(mimeType = "image/jpeg")))
    }

    @Test
    fun theSizeIsNotNegative() {
        assertEquals(listOf(AttachmentError.SizeNegative), codesOf(photo(sizeBytes = -1L)))
    }

    @Test
    fun dimensionsArePositiveAndReportedOnce() {
        assertEquals(listOf(AttachmentError.DimensionInvalid), codesOf(photo(width = 0)))
        assertEquals(listOf(AttachmentError.DimensionInvalid), codesOf(photo(height = -5)))
        assertEquals(listOf(AttachmentError.DimensionInvalid), codesOf(photo(width = 0, height = 0)))
    }

    @Test
    fun onlyVideosHaveANotNegativeDuration() {
        assertEquals(listOf(AttachmentError.DurationNotAllowed), codesOf(photo(durationS = 10L)))
        assertEquals(listOf(AttachmentError.DurationNegative), codesOf(video(durationS = -1L)))
        assertTrue(AttachmentValidator.validate(video(durationS = 0L)) is Validation.Valid)
        assertTrue(AttachmentValidator.validate(video(durationS = null)) is Validation.Valid)
    }

    @Test
    fun allErrorsAreReportedInOrder() {
        assertEquals(
            listOf(
                AttachmentError.FileNameInvalid,
                AttachmentError.MimeMismatch,
                AttachmentError.SizeNegative,
                AttachmentError.DimensionInvalid,
                AttachmentError.DurationNotAllowed,
            ),
            codesOf(photo(fileName = ".jpg", mimeType = "video/mp4", sizeBytes = -1L, width = 0, durationS = 5L)),
        )
    }

    @Test
    fun aLargeVideoIsOnlyAWarningAbove200MiB() {
        val limit = AttachmentRules.LARGE_VIDEO_BYTES
        assertEquals(200L * 1024 * 1024, limit)
        assertFalse(AttachmentRules.isLargeVideo(AttachmentKind.Video, limit))
        assertTrue(AttachmentRules.isLargeVideo(AttachmentKind.Video, limit + 1))
        assertFalse(AttachmentRules.isLargeVideo(AttachmentKind.Photo, limit + 1))
        val big = video().copy(sizeBytes = limit + 1)
        assertTrue(AttachmentValidator.validate(big) is Validation.Valid)
    }

    @Test
    fun theModelRefusesADurationOnAPhoto() {
        try {
            Attachment(
                id = "a",
                motorcycleId = "moto-1",
                owner = AttachmentOwner.OfWork("w1"),
                kind = AttachmentKind.Photo,
                fileName = "a.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 1L,
                width = null,
                height = null,
                durationS = 3L,
                position = 0,
                createdAt = Instant.EPOCH,
            )
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertTrue(true)
        }
    }
}

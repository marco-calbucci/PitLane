package it.marcocalbucci.pitlane.attachments

import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentFormatTest {

    @Test
    fun underOneMinute() {
        assertEquals("00:00", AttachmentFormat.duration(0))
        assertEquals("00:35", AttachmentFormat.duration(35))
        assertEquals("00:00", AttachmentFormat.duration(-5))
    }

    @Test
    fun fromOneMinute() {
        assertEquals("01:00", AttachmentFormat.duration(60))
        assertEquals("12:04", AttachmentFormat.duration(724))
        assertEquals("59:59", AttachmentFormat.duration(3599))
    }

    @Test
    fun fromOneHour() {
        assertEquals("1:00:00", AttachmentFormat.duration(3600))
        assertEquals("1:02:09", AttachmentFormat.duration(3729))
    }

    @Test
    fun sizeIsRoundedUp() {
        val mib = 1024L * 1024L

        assertEquals(0L, AttachmentFormat.sizeMiB(0))
        assertEquals(1L, AttachmentFormat.sizeMiB(1))
        assertEquals(200L, AttachmentFormat.sizeMiB(200 * mib))
        assertEquals(201L, AttachmentFormat.sizeMiB(200 * mib + 1))
    }

    @Test
    fun sampleSizeKeepsTheShortSideBigEnough() {
        assertEquals(1, AttachmentFormat.sampleSize(300, 300, 256))
        assertEquals(2, AttachmentFormat.sampleSize(1024, 512, 256))
        assertEquals(4, AttachmentFormat.sampleSize(2048, 1536, 256))
        assertEquals(4, AttachmentFormat.sampleSize(1536, 2048, 256))
    }

    @Test
    fun sampleSizeOfUnknownSizesIsOne() {
        assertEquals(1, AttachmentFormat.sampleSize(-1, -1, 256))
        assertEquals(1, AttachmentFormat.sampleSize(1000, 1000, 0))
    }
}

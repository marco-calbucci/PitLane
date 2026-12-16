package it.marcocalbucci.pitlane.attachments

import java.util.Locale

/** Pure formatting and sizing rules of the attachments (no Android, runs on the PC). */
object AttachmentFormat {
    private const val BYTES_PER_MIB = 1024L * 1024L
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L

    /** `00:35`, `12:04`, `1:02:09`. A negative value counts as zero. */
    fun duration(seconds: Long): String {
        val total = seconds.coerceAtLeast(0L)
        val hours = total / SECONDS_PER_HOUR
        val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
        val rest = total % SECONDS_PER_MINUTE
        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, rest)
        }
    }

    /** Size in MiB, rounded up. */
    fun sizeMiB(bytes: Long): Long = bytes / BYTES_PER_MIB + if (bytes % BYTES_PER_MIB > 0L) 1L else 0L

    /**
     * Biggest power of 2 for `BitmapFactory.Options.inSampleSize` that keeps the short side at least
     * [targetPx] (the thumbnail is a cropped square). 1 for sizes that are unknown or already small.
     */
    fun sampleSize(width: Int, height: Int, targetPx: Int): Int {
        if (width <= 0 || height <= 0 || targetPx <= 0) return 1
        val shortSide = minOf(width, height)
        var sample = 1
        while (shortSide / (sample * 2) >= targetPx) sample *= 2
        return sample
    }
}

package it.marcocalbucci.pitlane.data.media

import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.rules.AttachmentRules

/** What the app records about a video. A value that could not be read is null; none blocks the save. */
data class VideoInfo(
    val width: Int?,
    val height: Int?,
    val durationS: Long?,
) {
    companion object {
        val Empty = VideoInfo(width = null, height = null, durationS = null)
    }
}

/** Pure rules on the raw values read from a video (no Android, runs on the PC). */
object VideoMetadata {
    /**
     * Builds the metadata from the raw values of the file. A rotation of 90 or 270 degrees exchanges
     * width and height, so they describe the video as it is shown. A width or height of zero or less
     * becomes null. The duration goes from milliseconds to seconds, rounded to the nearest second
     * (half up); zero or less becomes null, while a video shorter than half a second is 0 s.
     */
    fun of(rawWidth: Int?, rawHeight: Int?, rotationDegrees: Int?, durationMs: Long?): VideoInfo {
        val width = rawWidth?.takeIf { it > 0 }
        val height = rawHeight?.takeIf { it > 0 }
        val turn = rotationDegrees?.let { Math.floorMod(it, 360) }
        val quarterTurn = turn == 90 || turn == 270
        return VideoInfo(
            width = if (quarterTurn) height else width,
            height = if (quarterTurn) width else height,
            durationS = durationMs?.takeIf { it > 0L }?.let { it / 1000L + if (it % 1000L >= 500L) 1L else 0L },
        )
    }

    /** True above 200 MiB: the UI warns, it never refuses the video. */
    fun isLarge(sizeBytes: Long): Boolean = AttachmentRules.isLargeVideo(AttachmentKind.Video, sizeBytes)
}

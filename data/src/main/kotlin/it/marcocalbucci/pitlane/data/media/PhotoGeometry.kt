package it.marcocalbucci.pitlane.data.media

/**
 * Pure geometry of the photo pipeline (no Android, runs on the PC): given the size stored in the
 * file and its EXIF orientation, tells how to turn it upright, how big it ends up and how much the
 * decoder can shrink it while reading. `PhotoProcessor` applies the plan with `Matrix` and `BitmapFactory`.
 */
object PhotoGeometry {
    /** Longest side of the stored photo, after the orientation. Smaller photos are never enlarged. */
    const val MAX_LONG_SIDE: Int = 2560

    /** The shortest side never goes under one pixel, even for an extreme panorama. */
    const val MIN_SIDE: Int = 1

    /**
     * How to get from the stored pixels to the final photo.
     *
     * The transformation is: rotate [rotationDegrees] clockwise, then, if [mirrorHorizontal], flip
     * left and right. [targetWidth] and [targetHeight] are the final size, after the orientation.
     * [inSampleSize] is the power of two for `BitmapFactory.Options`.
     */
    data class Plan(
        val rotationDegrees: Int,
        val mirrorHorizontal: Boolean,
        val targetWidth: Int,
        val targetHeight: Int,
        val inSampleSize: Int,
    ) {
        /** True when the orientation exchanges width and height (rotation of 90 or 270 degrees). */
        val swapsAxes: Boolean get() = rotationDegrees == 90 || rotationDegrees == 270
    }

    /**
     * [width] and [height] are the stored ones, before the orientation; [exifOrientation] is the EXIF
     * value 1..8 (anything else counts as 1). Returns null if a size is zero or negative.
     *
     * Where the stored top-left pixel ends up: 1 top-left, 2 top-right, 3 bottom-right, 4 bottom-left,
     * 5 top-left, 6 top-right, 7 bottom-right, 8 bottom-left.
     */
    fun plan(width: Int, height: Int, exifOrientation: Int): Plan? {
        if (width <= 0 || height <= 0) return null
        val orientation = if (exifOrientation in 1..8) exifOrientation else 1
        val (rotation, mirror) = when (orientation) {
            2 -> 0 to true
            3 -> 180 to false
            4 -> 180 to true
            5 -> 90 to true
            6 -> 90 to false
            7 -> 270 to true
            8 -> 270 to false
            else -> 0 to false
        }
        val swaps = rotation == 90 || rotation == 270
        val orientedWidth = if (swaps) height else width
        val orientedHeight = if (swaps) width else height
        val (targetWidth, targetHeight) = fit(orientedWidth, orientedHeight)
        return Plan(
            rotationDegrees = rotation,
            mirrorHorizontal = mirror,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            inSampleSize = sampleSize(maxOf(width, height), maxOf(targetWidth, targetHeight)),
        )
    }

    private fun fit(width: Int, height: Int): Pair<Int, Int> {
        if (maxOf(width, height) <= MAX_LONG_SIDE) return width to height
        return if (width >= height) {
            MAX_LONG_SIDE to shortSide(height, width)
        } else {
            shortSide(width, height) to MAX_LONG_SIDE
        }
    }

    /** The short side scaled by the same factor as the long one, rounded, never under [MIN_SIDE]. */
    private fun shortSide(short: Int, long: Int): Int =
        maxOf(MIN_SIDE, Math.round(short.toDouble() * MAX_LONG_SIDE / long).toInt())

    /** The biggest power of two that keeps the decoded long side at or above [targetLongSide]. */
    private fun sampleSize(sourceLongSide: Int, targetLongSide: Int): Int {
        var sample = 1L
        while (sourceLongSide / (sample * 2) >= targetLongSide) sample *= 2
        return sample.toInt()
    }
}

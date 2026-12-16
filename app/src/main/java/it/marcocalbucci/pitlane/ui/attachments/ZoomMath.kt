package it.marcocalbucci.pitlane.ui.attachments

// Pure geometry of the photo viewer: no Android dependencies, in pixels.

/** How much the photo is enlarged and how far its center is from the center of the screen area. */
data class ZoomState(val scale: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f)

/** Width and height of the screen area, or of the picture. */
data class ZoomSize(val width: Float, val height: Float)

/** Points are measured from the top left corner of the screen area. */
object ZoomMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 5f
    const val DOUBLE_TAP_SCALE = 2.5f

    /** The size of [image] fitted whole in [container], keeping its ratio. */
    fun fittedSize(container: ZoomSize, image: ZoomSize): ZoomSize {
        if (container.width <= 0f || container.height <= 0f || image.width <= 0f || image.height <= 0f) {
            return ZoomSize(0f, 0f)
        }
        val ratio = minOf(container.width / image.width, container.height / image.height)
        return ZoomSize(image.width * ratio, image.height * ratio)
    }

    /**
     * Keeps the scale in its limits and the enlarged picture against the edges: it cannot be dragged
     * away, and on a side where it is smaller than the area it stays centered.
     */
    fun clamp(state: ZoomState, container: ZoomSize, image: ZoomSize): ZoomState {
        val scale = state.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        if (scale == MIN_SCALE) return ZoomState()
        val fitted = fittedSize(container, image)
        val maxX = ((fitted.width * scale - container.width) / 2f).coerceAtLeast(0f)
        val maxY = ((fitted.height * scale - container.height) / 2f).coerceAtLeast(0f)
        return ZoomState(scale, state.offsetX.coerceIn(-maxX, maxX), state.offsetY.coerceIn(-maxY, maxY))
    }

    /**
     * One step of a gesture: [zoom] multiplies the scale and [panX], [panY] move the picture. The
     * point that was under the fingers stays under them ([centroidX], [centroidY] is where they are now).
     */
    fun transform(
        state: ZoomState,
        centroidX: Float,
        centroidY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        container: ZoomSize,
        image: ZoomSize,
    ): ZoomState {
        val scale = (state.scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val factor = scale / state.scale
        val x = centroidX - container.width / 2f
        val y = centroidY - container.height / 2f
        return clamp(
            ZoomState(
                scale = scale,
                offsetX = x - (x - panX - state.offsetX) * factor,
                offsetY = y - (y - panY - state.offsetY) * factor,
            ),
            container,
            image,
        )
    }

    /** Enlarges around the tapped point, or goes back to the whole picture. */
    fun doubleTap(
        state: ZoomState,
        tapX: Float,
        tapY: Float,
        container: ZoomSize,
        image: ZoomSize,
    ): ZoomState =
        if (state.scale > MIN_SCALE) {
            ZoomState()
        } else {
            transform(state, tapX, tapY, 0f, 0f, DOUBLE_TAP_SCALE, container, image)
        }
}

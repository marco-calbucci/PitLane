package it.marcocalbucci.pitlane.ui.attachments

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomMathTest {

    private val screen = ZoomSize(1000f, 2000f)
    private val horizontal = ZoomSize(2000f, 1000f)
    private val vertical = ZoomSize(1000f, 4000f)

    private fun assertZoom(scale: Float, x: Float, y: Float, actual: ZoomState) {
        assertEquals(scale, actual.scale, DELTA)
        assertEquals(x, actual.offsetX, DELTA)
        assertEquals(y, actual.offsetY, DELTA)
    }

    @Test
    fun thePictureIsFittedWhole() {
        assertEquals(ZoomSize(1000f, 500f), ZoomMath.fittedSize(screen, horizontal))
        assertEquals(ZoomSize(500f, 2000f), ZoomMath.fittedSize(screen, vertical))
        assertEquals(ZoomSize(0f, 0f), ZoomMath.fittedSize(ZoomSize(0f, 0f), vertical))
    }

    @Test
    fun theScaleStaysBetweenOneAndFive() {
        val bigger = ZoomMath.transform(ZoomState(), 500f, 1000f, 0f, 0f, 100f, screen, horizontal)
        val smaller = ZoomMath.transform(bigger, 500f, 1000f, 0f, 0f, 0.001f, screen, horizontal)

        assertZoom(ZoomMath.MAX_SCALE, 0f, 0f, bigger)
        assertZoom(ZoomMath.MIN_SCALE, 0f, 0f, smaller)
    }

    @Test
    fun theWholePictureCannotBeDragged() {
        assertZoom(1f, 0f, 0f, ZoomMath.transform(ZoomState(), 500f, 1000f, 300f, 300f, 1f, screen, horizontal))
    }

    @Test
    fun thePointUnderTheFingersStaysThere() {
        val square = ZoomSize(1000f, 1000f)

        val zoomed = ZoomMath.transform(ZoomState(), 750f, 500f, 0f, 0f, 2f, square, square)

        assertZoom(2f, -250f, 0f, zoomed)
    }

    @Test
    fun aDoubleTapEnlargesAroundThePointAndTheNextOneGoesBack() {
        val zoomed = ZoomMath.doubleTap(ZoomState(), 750f, 1000f, screen, horizontal)

        assertZoom(ZoomMath.DOUBLE_TAP_SCALE, -375f, 0f, zoomed)
        assertZoom(1f, 0f, 0f, ZoomMath.doubleTap(zoomed, 100f, 100f, screen, horizontal))
    }

    @Test
    fun aHorizontalPictureStopsAtItsSideEdges() {
        val dragged = ZoomState(2.5f, 5000f, 5000f)

        // 2500 x 1250 on a 1000 x 2000 screen: room only sideways.
        assertZoom(2.5f, 750f, 0f, ZoomMath.clamp(dragged, screen, horizontal))
    }

    @Test
    fun aVerticalPictureStopsAtTopAndBottom() {
        val dragged = ZoomState(1.5f, -5000f, -5000f)

        // 750 x 3000 on a 1000 x 2000 screen: room only up and down.
        assertZoom(1.5f, 0f, -500f, ZoomMath.clamp(dragged, screen, vertical))
    }

    private companion object {
        const val DELTA = 0.001f
    }
}

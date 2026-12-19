package it.marcocalbucci.pitlane.gps

import it.marcocalbucci.pitlane.domain.model.RidePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RidePointBufferTest {

    private fun point(seq: Int) = RidePoint(
        seq = seq,
        tMs = seq * 3_000L,
        lat = 44.0,
        lon = 12.0,
        altitudeM = null,
        speedMps = null,
        accuracyM = null,
    )

    @Test
    fun emptyBufferIsNeverDue() {
        val buffer = RidePointBuffer()

        assertTrue(buffer.isEmpty())
        assertFalse(buffer.isDue(nowMs = 1_000_000L))
    }

    @Test
    fun itIsDueAtTenPoints() {
        val buffer = RidePointBuffer()
        repeat(9) { buffer.add(point(it), nowMs = 1_000L) }
        assertFalse(buffer.isDue(nowMs = 1_000L))

        buffer.add(point(9), nowMs = 1_000L)

        assertTrue(buffer.isDue(nowMs = 1_000L))
    }

    @Test
    fun itIsDueWhenTheOldestPointHasWaitedThirtySeconds() {
        val buffer = RidePointBuffer()
        buffer.add(point(0), nowMs = 10_000L)

        assertFalse(buffer.isDue(nowMs = 39_999L))
        assertTrue(buffer.isDue(nowMs = 40_000L))
    }

    @Test
    fun theAgeCountsFromTheOldestPointNotFromTheLastOne() {
        val buffer = RidePointBuffer()
        buffer.add(point(0), nowMs = 10_000L)
        buffer.add(point(1), nowMs = 38_000L)

        assertTrue(buffer.isDue(nowMs = 40_000L))
    }

    @Test
    fun drainReturnsThePointsInOrderAndEmptiesTheBuffer() {
        val buffer = RidePointBuffer()
        buffer.add(point(0), nowMs = 0L)
        buffer.add(point(1), nowMs = 0L)
        buffer.add(point(2), nowMs = 0L)

        val batch = buffer.drain()

        assertEquals(listOf(0, 1, 2), batch.map { it.seq })
        assertTrue(buffer.isEmpty())
        assertFalse(buffer.isDue(nowMs = 1_000_000L))
        assertTrue(buffer.drain().isEmpty())
    }

    @Test
    fun theAgeRestartsWithTheFirstPointAfterADrain() {
        val buffer = RidePointBuffer()
        buffer.add(point(0), nowMs = 0L)
        buffer.drain()

        buffer.add(point(1), nowMs = 100_000L)

        assertFalse(buffer.isDue(nowMs = 100_001L))
        assertTrue(buffer.isDue(nowMs = 130_000L))
    }

    @Test
    fun requeueKeepsTheBatchBeforeTheNewPointsAndKeepsItDue() {
        val buffer = RidePointBuffer()
        buffer.add(point(0), nowMs = 0L)
        buffer.add(point(1), nowMs = 0L)
        val batch = buffer.drain()

        buffer.requeue(batch)
        buffer.add(point(2), nowMs = 31_000L)

        assertTrue(buffer.isDue(nowMs = 31_000L))
        assertEquals(listOf(0, 1, 2), buffer.drain().map { it.seq })
    }

    @Test
    fun customLimitsAreUsed() {
        val buffer = RidePointBuffer(maxPoints = 2, maxAgeMs = 1_000L)
        buffer.add(point(0), nowMs = 0L)
        assertFalse(buffer.isDue(nowMs = 999L))
        assertTrue(buffer.isDue(nowMs = 1_000L))

        buffer.add(point(1), nowMs = 0L)
        assertTrue(buffer.isDue(nowMs = 0L))
    }
}

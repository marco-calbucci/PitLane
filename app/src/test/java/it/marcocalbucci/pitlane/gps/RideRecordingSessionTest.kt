package it.marcocalbucci.pitlane.gps

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideRecordingSessionTest {

    private val startedAt = Instant.parse("2026-12-19T10:00:00Z")
    private val startMs = startedAt.toEpochMilli()

    private val ride = RecordingRide(
        id = "ride-1",
        motorcycleId = "moto-1",
        rideFolderId = "folder-1",
        favoriteRouteId = null,
        startedAt = startedAt,
        rideDate = LocalDate.of(2026, 12, 19),
        updateOdometer = false,
        createdAt = startedAt,
    )

    private fun sample(
        offsetMs: Long,
        lat: Double = 44.0,
        lon: Double = 12.0,
        altitudeM: Double? = 10.0,
        speedMps: Double? = 5.0,
        accuracyM: Double? = 4.0,
    ) = GpsSample(startMs + offsetMs, lat, lon, altitudeM, speedMps, accuracyM)

    @Test
    fun seqStartsAtZeroAndIncreasesByOne() {
        val session = RideRecordingSession(ride)

        session.accept(sample(3_000), nowMs = 0L)
        session.accept(sample(6_000), nowMs = 0L)
        session.accept(sample(9_000), nowMs = 0L)

        assertEquals(listOf(0, 1, 2), session.takeBatch().map { it.seq })
    }

    @Test
    fun tMsIsRelativeToTheStartOfTheRide() {
        val session = RideRecordingSession(ride)

        session.accept(sample(3_000), nowMs = 0L)
        session.accept(sample(7_500), nowMs = 0L)

        assertEquals(listOf(3_000L, 7_500L), session.takeBatch().map { it.tMs })
    }

    @Test
    fun firstSeqContinuesARideThatAlreadyHasPoints() {
        val session = RideRecordingSession(ride, firstSeq = 42)

        session.accept(sample(3_000), nowMs = 0L)

        assertEquals(42, session.takeBatch().single().seq)
    }

    @Test
    fun aFixBeforeTheStartIsClampedToZero() {
        val session = RideRecordingSession(ride)

        assertTrue(session.accept(sample(-250), nowMs = 0L))

        assertEquals(0L, session.takeBatch().single().tMs)
    }

    @Test
    fun tMsNeverDecreases() {
        val session = RideRecordingSession(ride)

        session.accept(sample(9_000), nowMs = 0L)
        session.accept(sample(8_000), nowMs = 0L)
        session.accept(sample(12_000), nowMs = 0L)

        assertEquals(listOf(9_000L, 9_000L, 12_000L), session.takeBatch().map { it.tMs })
    }

    @Test
    fun anImpossiblePositionIsDroppedAndDoesNotUseASeq() {
        val session = RideRecordingSession(ride)

        assertTrue(session.accept(sample(3_000), nowMs = 0L))
        assertFalse(session.accept(sample(6_000, lat = Double.NaN), nowMs = 0L))
        assertFalse(session.accept(sample(6_000, lat = 91.0), nowMs = 0L))
        assertFalse(session.accept(sample(6_000, lon = -181.0), nowMs = 0L))
        assertFalse(session.accept(sample(6_000, lon = Double.POSITIVE_INFINITY), nowMs = 0L))
        assertTrue(session.accept(sample(9_000), nowMs = 0L))

        assertEquals(listOf(0, 1), session.takeBatch().map { it.seq })
    }

    @Test
    fun invalidOptionalValuesBecomeNull() {
        val session = RideRecordingSession(ride)

        session.accept(
            sample(3_000, altitudeM = Double.NaN, speedMps = -1.0, accuracyM = Double.POSITIVE_INFINITY),
            nowMs = 0L,
        )

        val point = session.takeBatch().single()
        assertNull(point.altitudeM)
        assertNull(point.speedMps)
        assertNull(point.accuracyM)
    }

    @Test
    fun validOptionalValuesAreKept() {
        val session = RideRecordingSession(ride)

        session.accept(sample(3_000, altitudeM = 12.5, speedMps = 8.0, accuracyM = 3.0), nowMs = 0L)

        val point = session.takeBatch().single()
        assertEquals(12.5, point.altitudeM!!, 0.0)
        assertEquals(8.0, point.speedMps!!, 0.0)
        assertEquals(3.0, point.accuracyM!!, 0.0)
    }

    @Test
    fun pendingCountAndFlushFollowTheBuffer() {
        val session = RideRecordingSession(ride)
        repeat(10) { session.accept(sample(3_000L * (it + 1)), nowMs = 1_000L) }

        assertEquals(10, session.pendingCount)
        assertTrue(session.isFlushDue(nowMs = 1_000L))

        val batch = session.takeBatch()
        assertEquals(10, batch.size)
        assertEquals(0, session.pendingCount)
        assertFalse(session.isFlushDue(nowMs = 1_000_000L))
    }

    @Test
    fun requeueGivesBackTheBatchWithoutChangingSeq() {
        val session = RideRecordingSession(ride)
        session.accept(sample(3_000), nowMs = 0L)
        val batch = session.takeBatch()

        session.requeue(batch)
        session.accept(sample(6_000), nowMs = 0L)

        assertEquals(listOf(0, 1), session.takeBatch().map { it.seq })
    }
}

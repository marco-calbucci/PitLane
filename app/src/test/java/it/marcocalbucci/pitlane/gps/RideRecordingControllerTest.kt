package it.marcocalbucci.pitlane.gps

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.usecase.AppendRidePointsResult
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RideRecordingControllerTest {

    private val events = mutableListOf<String>()
    private var nowMs = 0L

    private val startedAt = Instant.parse("2026-12-19T10:00:00Z")
    private val startMs = startedAt.toEpochMilli()

    private fun ride(id: String = "ride-1", motorcycleId: String = "moto-1") = RecordingRide(
        id = id,
        motorcycleId = motorcycleId,
        rideFolderId = "folder-1",
        favoriteRouteId = null,
        startedAt = startedAt,
        rideDate = LocalDate.of(2026, 12, 19),
        updateOdometer = false,
        createdAt = startedAt,
    )

    private fun sample(n: Int) = GpsSample(
        timeMs = startMs + n * 3_000L,
        lat = 44.0 + n * 0.0001,
        lon = 12.0,
        altitudeM = null,
        speedMps = 5.0,
        accuracyM = 4.0,
    )

    private inner class FakeLauncher : GpsServiceLauncher {
        var canStart = true
        var failure: Exception? = null
        var starts = 0
        var stops = 0

        override fun start(): Boolean {
            events += "start"
            starts++
            failure?.let { throw it }
            return canStart
        }

        override fun stop() {
            events += "stop"
            stops++
        }
    }

    private inner class FakeWriter : RidePointWriter {
        var failure: Exception? = null
        var result: AppendRidePointsResult? = null
        val batches = mutableListOf<Pair<String, List<RidePoint>>>()

        override suspend fun append(rideId: String, points: List<RidePoint>): AppendRidePointsResult {
            events += "write:${points.size}"
            failure?.let { throw it }
            batches += rideId to points
            return result ?: AppendRidePointsResult.Appended(points.size)
        }
    }

    private val launcher = FakeLauncher()
    private val writer = FakeWriter()
    private val controller = RideRecordingController(writer, launcher) { nowMs }

    private suspend fun feed(from: Int, count: Int) {
        for (n in from until from + count) controller.onLocation(sample(n))
    }

    // begin

    @Test
    fun beginStartsTheServiceOnce() = runBlocking<Unit> {
        assertEquals(BeginResult.Started, controller.begin(ride()))
        assertTrue(controller.isRecording)

        assertEquals(BeginResult.AlreadyRecording, controller.begin(ride(id = "ride-2")))

        assertEquals(1, launcher.starts)
        assertTrue(controller.isRecording)
    }

    @Test
    fun beginWhenTheServiceCannotStartLeavesNothingRecording() = runBlocking<Unit> {
        launcher.canStart = false

        assertEquals(BeginResult.CannotStart, controller.begin(ride()))

        assertFalse(controller.isRecording)
        launcher.canStart = true
        assertEquals(BeginResult.Started, controller.begin(ride()))
    }

    @Test
    fun beginClearsTheStateIfTheLauncherThrows() = runBlocking<Unit> {
        launcher.failure = IllegalStateException("not allowed")

        assertThrows(IllegalStateException::class.java) { runBlocking { controller.begin(ride()) } }

        assertFalse(controller.isRecording)
        launcher.failure = null
        assertEquals(BeginResult.Started, controller.begin(ride()))
    }

    // points and flush

    @Test
    fun aLocationWithoutARecordingIsIgnored() = runBlocking<Unit> {
        feed(0, 12)
        controller.flushIfDue()

        assertTrue(writer.batches.isEmpty())
    }

    @Test
    fun pointsAreWrittenInBatchesOfTen() = runBlocking<Unit> {
        controller.begin(ride())

        feed(0, 9)
        assertTrue(writer.batches.isEmpty())

        feed(9, 1)
        assertEquals(1, writer.batches.size)
        assertEquals("ride-1", writer.batches[0].first)
        assertEquals((0..9).toList(), writer.batches[0].second.map { it.seq })

        feed(10, 10)
        assertEquals(2, writer.batches.size)
        assertEquals((10..19).toList(), writer.batches[1].second.map { it.seq })
    }

    @Test
    fun waitingPointsAreWrittenAfterThirtySeconds() = runBlocking<Unit> {
        controller.begin(ride())
        nowMs = 1_000L
        feed(0, 2)

        nowMs = 30_999L
        controller.flushIfDue()
        assertTrue(writer.batches.isEmpty())

        nowMs = 31_000L
        controller.flushIfDue()
        assertEquals(listOf(0, 1), writer.batches.single().second.map { it.seq })

        controller.flushIfDue()
        assertEquals(1, writer.batches.size)
    }

    @Test
    fun aNewSampleAlsoWritesPointsThatWaitedThirtySeconds() = runBlocking<Unit> {
        controller.begin(ride())
        nowMs = 0L
        feed(0, 1)

        nowMs = 30_000L
        feed(1, 1)

        assertEquals(listOf(0, 1), writer.batches.single().second.map { it.seq })
    }

    @Test
    fun aFailedWriteKeepsThePointsForTheNextFlush() = runBlocking<Unit> {
        controller.begin(ride())
        writer.failure = IllegalStateException("db busy")
        feed(0, 10)
        assertTrue(writer.batches.isEmpty())
        assertTrue(controller.isRecording)

        writer.failure = null
        feed(10, 1)

        assertEquals((0..10).toList(), writer.batches.single().second.map { it.seq })
    }

    @Test
    fun ifTheRideIsGoneDuringTheRecordingTheServiceStops() = runBlocking<Unit> {
        controller.begin(ride())
        writer.result = AppendRidePointsResult.NotRecording

        feed(0, 10)

        assertFalse(controller.isRecording)
        assertEquals(1, launcher.stops)
        assertEquals(StopRecordingResult.NotRecording, controller.stopAndFlush())
    }

    @Test
    fun aBatchThatCanNeverBeWrittenIsDroppedAndTheRecordingGoesOn() = runBlocking<Unit> {
        controller.begin(ride())
        writer.result = AppendRidePointsResult.InvalidSequence
        feed(0, 10)
        assertTrue(controller.isRecording)

        writer.result = null
        feed(10, 10)

        assertEquals((10..19).toList(), writer.batches.last().second.map { it.seq })
        assertEquals(0, launcher.stops)
    }

    // stopAndFlush

    @Test
    fun stopAndFlushStopsTheServiceBeforeTheFinalWrite() = runBlocking<Unit> {
        controller.begin(ride())
        feed(0, 3)
        events.clear()

        val result = controller.stopAndFlush()

        assertEquals(StopRecordingResult.Stopped(3), result)
        assertEquals(listOf("stop", "write:3"), events)
        assertEquals(listOf(0, 1, 2), writer.batches.single().second.map { it.seq })
        assertFalse(controller.isRecording)
    }

    @Test
    fun stopAndFlushWritesOnlyWhatWasNotWrittenYet() = runBlocking<Unit> {
        controller.begin(ride())
        feed(0, 12)

        val result = controller.stopAndFlush()

        assertEquals(StopRecordingResult.Stopped(2), result)
        assertEquals(2, writer.batches.size)
        assertEquals(listOf(10, 11), writer.batches[1].second.map { it.seq })
    }

    @Test
    fun stopAndFlushWithNothingWaitingOnlyStopsTheService() = runBlocking<Unit> {
        controller.begin(ride())

        assertEquals(StopRecordingResult.Stopped(0), controller.stopAndFlush())

        assertTrue(writer.batches.isEmpty())
        assertEquals(1, launcher.stops)
    }

    @Test
    fun stopAndFlushIsIdempotent() = runBlocking<Unit> {
        controller.begin(ride())
        feed(0, 3)
        assertEquals(StopRecordingResult.Stopped(3), controller.stopAndFlush())

        assertEquals(StopRecordingResult.NotRecording, controller.stopAndFlush())
        assertEquals(StopRecordingResult.NotRecording, controller.stopAndFlush())

        assertEquals(1, writer.batches.size)
        assertEquals(1, launcher.stops)
    }

    @Test
    fun stopAndFlushWithoutARecordingDoesNothing() = runBlocking<Unit> {
        assertEquals(StopRecordingResult.NotRecording, controller.stopAndFlush())

        assertEquals(0, launcher.stops)
        assertTrue(writer.batches.isEmpty())
    }

    @Test
    fun samplesAfterStopAndFlushAreIgnored() = runBlocking<Unit> {
        controller.begin(ride())
        feed(0, 2)
        controller.stopAndFlush()

        feed(2, 20)

        assertEquals(1, writer.batches.size)
    }

    @Test
    fun stopAndFlushReportsAFailedWriteAndClosesTheRecording() = runBlocking<Unit> {
        controller.begin(ride())
        feed(0, 4)
        writer.failure = IllegalStateException("db busy")

        assertEquals(StopRecordingResult.FlushFailed(4), controller.stopAndFlush())

        assertFalse(controller.isRecording)
        assertEquals(StopRecordingResult.NotRecording, controller.stopAndFlush())
    }

    @Test
    fun stopAndFlushReportsARideThatIsNoLongerRecording() = runBlocking<Unit> {
        controller.begin(ride())
        feed(0, 4)
        writer.result = AppendRidePointsResult.NotRecording

        assertEquals(StopRecordingResult.FlushFailed(4), controller.stopAndFlush())

        assertFalse(controller.isRecording)
    }

    @Test
    fun aNewRideCanStartAfterStopAndFlush() = runBlocking<Unit> {
        controller.begin(ride())
        controller.stopAndFlush()

        assertEquals(BeginResult.Started, controller.begin(ride(id = "ride-2")))
        feed(0, 10)

        assertEquals("ride-2", writer.batches.single().first)
        assertEquals((0..9).toList(), writer.batches.single().second.map { it.seq })
    }

    // stopIfRecordingFor

    @Test
    fun stopIfRecordingForAnotherMotorcycleDoesNothing() = runBlocking<Unit> {
        controller.begin(ride(motorcycleId = "moto-1"))
        feed(0, 3)

        assertFalse(controller.stopIfRecordingFor("moto-2"))

        assertTrue(controller.isRecording)
        assertEquals(0, launcher.stops)
        assertEquals(StopRecordingResult.Stopped(3), controller.stopAndFlush())
    }

    @Test
    fun stopIfRecordingForTheSameMotorcycleStopsWithoutWriting() = runBlocking<Unit> {
        controller.begin(ride(motorcycleId = "moto-1"))
        feed(0, 3)
        events.clear()

        assertTrue(controller.stopIfRecordingFor("moto-1"))

        assertEquals(listOf("stop"), events)
        assertTrue(writer.batches.isEmpty())
        assertFalse(controller.isRecording)
        assertEquals(StopRecordingResult.NotRecording, controller.stopAndFlush())
        assertEquals(1, launcher.stops)
    }

    @Test
    fun stopIfRecordingForIsIdempotent() = runBlocking<Unit> {
        controller.begin(ride(motorcycleId = "moto-1"))

        assertTrue(controller.stopIfRecordingFor("moto-1"))
        assertFalse(controller.stopIfRecordingFor("moto-1"))

        assertEquals(1, launcher.stops)
    }

    @Test
    fun stopIfRecordingForWithoutARecordingDoesNothing() = runBlocking<Unit> {
        assertFalse(controller.stopIfRecordingFor("moto-1"))

        assertEquals(0, launcher.stops)
    }
}

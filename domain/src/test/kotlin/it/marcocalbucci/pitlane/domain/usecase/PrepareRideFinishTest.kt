package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.fakes.testRecordingRide
import it.marcocalbucci.pitlane.domain.fakes.testRidePoints
import it.marcocalbucci.pitlane.domain.fakes.testSavedRide
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.rules.RideSummaryCalculator
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests of [PrepareRideFinish]: same checks as the finish, plus the proposal, and no writes at all. */
class PrepareRideFinishTest {
    private val time = FixedTimeProvider(instant = Instant.parse("2026-12-01T10:30:00Z"))
    private val motorcycles = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1")))
    private val odometer = FakeOdometerRepository(listOf(testReading("last", TEST_TODAY.minusDays(3), 5_000_000L)))
    private val points = testRidePoints(5)

    private fun rides(updateOdometer: Boolean = true, rideDate: LocalDate = TEST_TODAY) = FakeRideRepository(
        listOf(testRecordingRide("ride-1", rideDate = rideDate, updateOdometer = updateOdometer)),
        mapOf("ride-1" to points),
        odometer,
    )

    private fun prepare(rides: FakeRideRepository, readings: FakeOdometerRepository = odometer) =
        PrepareRideFinish(motorcycles, rides, readings, SequentialIdGenerator("reading"), time)

    private fun ready(result: PrepareRideFinishResult) = result as PrepareRideFinishResult.Ready

    @Test
    fun givesTheSummaryTheEndAndTheProposedGpsReading() = runBlocking {
        val rides = rides()

        val ready = ready(prepare(rides)("ride-1", RideEnd.Now))

        val summary = RideSummaryCalculator.calculate(points)
        assertTrue(summary.distanceM > 0)
        assertEquals(summary, ready.summary)
        assertEquals(time.instant, ready.endedAt)
        assertEquals(rides.find("ride-1"), ready.ride)
        val proposed = ready.proposal as RideReadingProposal.Proposed
        assertEquals("reading-1", proposed.reading.id)
        assertEquals("moto-1", proposed.reading.motorcycleId)
        assertEquals(5_000_000L + summary.distanceM, proposed.reading.kmM)
        assertEquals(TEST_TODAY, proposed.reading.readingDate)
        assertEquals(ReadingSource.Gps, proposed.reading.source)
        assertNull(proposed.reading.hoursS)
        assertEquals(time.instant, proposed.reading.createdAt)
    }

    @Test
    fun writesNothing() = runBlocking {
        val rides = rides()

        prepare(rides)("ride-1", RideEnd.Now)

        assertEquals(emptyList<String>(), rides.writes)
        assertTrue(rides.find("ride-1") is RecordingRide)
        assertEquals(1, odometer.all.size)
        assertEquals(emptyList<String>(), odometer.replacedIds)
    }

    @Test
    fun atLastPointEndsAtStartPlusTheLastTMs() = runBlocking {
        val ready = ready(prepare(rides())("ride-1", RideEnd.AtLastPoint))

        // last point: seq 4, tMs 12_000
        assertEquals(TEST_NOW.plusMillis(12_000), ready.endedAt)
        assertTrue(ready.proposal is RideReadingProposal.Proposed)
    }

    @Test
    fun switchOffIsAnExplicitOffWithoutReadingTheHistory() = runBlocking {
        val ready = ready(prepare(rides(updateOdometer = false))("ride-1", RideEnd.Now))

        assertEquals(RideReadingProposal.NotProposed(RideReadingSkip.Disabled), ready.proposal)
        assertEquals(RideOdometerOutcome.Off, ready.proposal.toOutcome())
    }

    @Test
    fun emptyHistoryGivesNoProposal() = runBlocking {
        val ready = ready(prepare(rides(), FakeOdometerRepository())("ride-1", RideEnd.Now))

        assertEquals(RideReadingProposal.NotProposed(RideReadingSkip.EmptyHistory), ready.proposal)
    }

    @Test
    fun rideWithoutDistanceGivesNoProposal() = runBlocking {
        val rides = FakeRideRepository(
            listOf(testRecordingRide("ride-1", updateOdometer = true)),
            mapOf("ride-1" to testRidePoints(1)),
            odometer,
        )

        val ready = ready(prepare(rides)("ride-1", RideEnd.AtLastPoint))

        assertEquals(RideReadingProposal.NotProposed(RideReadingSkip.NoDistance), ready.proposal)
    }

    @Test
    fun rideDateBeforeTheLastReadingGivesNoProposal() = runBlocking {
        val ready = ready(prepare(rides(rideDate = TEST_TODAY.minusDays(5)))("ride-1", RideEnd.Now))

        assertEquals(RideReadingProposal.NotProposed(RideReadingSkip.DateBeforeLast), ready.proposal)
    }

    @Test
    fun sameDateAsTheLastReadingIsProposed() = runBlocking {
        val ready = ready(prepare(rides(rideDate = TEST_TODAY.minusDays(3)))("ride-1", RideEnd.Now))

        val proposed = ready.proposal as RideReadingProposal.Proposed
        assertEquals(TEST_TODAY.minusDays(3), proposed.reading.readingDate)
    }

    @Test
    fun unknownOrSavedRideIsNotRecording() = runBlocking {
        assertEquals(PrepareRideFinishResult.NotRecording, prepare(FakeRideRepository())("ride-1", RideEnd.Now))

        val saved = FakeRideRepository(listOf(testSavedRide("ride-1")))
        assertEquals(PrepareRideFinishResult.NotRecording, prepare(saved)("ride-1", RideEnd.Now))
    }

    @Test
    fun motorcycleMustBeLive() = runBlocking {
        val rides = FakeRideRepository(
            listOf(testRecordingRide("ride-1", motorcycleId = "moto-gone", updateOdometer = true)),
            mapOf("ride-1" to points),
        )

        assertEquals(PrepareRideFinishResult.MotorcycleNotFound, prepare(rides)("ride-1", RideEnd.Now))
    }

    @Test
    fun atLeastOnePointIsRequired() = runBlocking {
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1", updateOdometer = true)))

        assertEquals(PrepareRideFinishResult.NoPoints, prepare(rides)("ride-1", RideEnd.Now))
        assertEquals(PrepareRideFinishResult.NoPoints, prepare(rides)("ride-1", RideEnd.AtLastPoint))
    }

    @Test
    fun endCannotBeBeforeStart() = runBlocking {
        time.instant = TEST_NOW.minusSeconds(1)

        assertEquals(PrepareRideFinishResult.EndedBeforeStart, prepare(rides())("ride-1", RideEnd.Now))
    }
}

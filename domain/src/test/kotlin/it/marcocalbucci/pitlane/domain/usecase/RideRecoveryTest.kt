package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideRepository
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testRecordingRide
import it.marcocalbucci.pitlane.domain.fakes.testRidePoints
import it.marcocalbucci.pitlane.domain.fakes.testSavedRide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RideRecoveryTest {
    private val motorcycles = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1")))
    private val ride = testRecordingRide("ride-1")

    @Test
    fun nothingToRecoverWithoutARecordingRide() = runBlocking {
        val rides = FakeRideRepository(listOf(testSavedRide("ride-0")))

        assertEquals(RideRecovery.NothingToRecover, CheckRideRecovery(motorcycles, rides)())
    }

    @Test
    fun motorcycleNotLiveOffersOnlyDeleteEvenWithPoints() = runBlocking {
        val gone = testRecordingRide("ride-1", motorcycleId = "moto-gone")
        val rides = FakeRideRepository(listOf(gone), mapOf("ride-1" to testRidePoints(4)))

        assertEquals(
            RideRecovery.DiscardOnly(gone, DiscardOnlyReason.MotorcycleNotAlive),
            CheckRideRecovery(motorcycles, rides)(),
        )
    }

    @Test
    fun motorcycleNotLiveTakesPrecedenceOverNoPoints() = runBlocking {
        val gone = testRecordingRide("ride-1", motorcycleId = "moto-gone")
        val rides = FakeRideRepository(listOf(gone))

        assertEquals(
            RideRecovery.DiscardOnly(gone, DiscardOnlyReason.MotorcycleNotAlive),
            CheckRideRecovery(motorcycles, rides)(),
        )
    }

    @Test
    fun liveMotorcycleWithoutPointsOffersOnlyDelete() = runBlocking {
        val rides = FakeRideRepository(listOf(ride))

        assertEquals(
            RideRecovery.DiscardOnly(ride, DiscardOnlyReason.NoPoints),
            CheckRideRecovery(motorcycles, rides)(),
        )
    }

    @Test
    fun liveMotorcycleWithPointsOffersSaveOrDeleteEndingAtTheLastPoint() = runBlocking {
        val rides = FakeRideRepository(listOf(ride), mapOf("ride-1" to testRidePoints(5)))

        // last point: seq 4, tMs 12_000
        assertEquals(
            RideRecovery.SaveOrDiscard(ride, pointCount = 5, endedAt = TEST_NOW.plusMillis(12_000)),
            CheckRideRecovery(motorcycles, rides)(),
        )
    }

    @Test
    fun endedAtFollowsTheHighestSeqAndNeverWrites() = runBlocking {
        val rides = FakeRideRepository(listOf(ride), mapOf("ride-1" to testRidePoints(1)))

        val result = CheckRideRecovery(motorcycles, rides)() as RideRecovery.SaveOrDiscard

        assertEquals(1, result.pointCount)
        assertEquals(TEST_NOW, result.endedAt)
        assertEquals(emptyList<String>(), rides.writes)
    }
}

package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.testFavorite
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.fakes.testRecordingRide
import it.marcocalbucci.pitlane.domain.fakes.testRideFolder
import it.marcocalbucci.pitlane.domain.fakes.testRidePoint
import it.marcocalbucci.pitlane.domain.fakes.testRidePoints
import it.marcocalbucci.pitlane.domain.fakes.testSavedRide
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.rules.RideSummaryCalculator
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartRideRecordingTest {
    private val time = FixedTimeProvider()
    private val motorcycles = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1"), testMotorcycle("moto-2")))
    private val folders = FakeRideFolderRepository(
        listOf(
            testRideFolder("rf-sys", isSystem = true),
            testRideFolder("rf-1"),
            testRideFolder("rf-other", motorcycleId = "moto-2"),
        ),
    )
    private val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1")))
    private val rides = FakeRideRepository()

    private fun start() = StartRideRecording(motorcycles, folders, favorites, rides, SequentialIdGenerator("ride"), time)

    @Test
    fun startsWithFolderAndFavorite() = runBlocking {
        val result = start()("moto-1", rideFolderId = "rf-1", favoriteRouteId = "fav-1", updateOdometer = true)

        val expected = RecordingRide(
            id = "ride-1",
            motorcycleId = "moto-1",
            rideFolderId = "rf-1",
            favoriteRouteId = "fav-1",
            startedAt = TEST_NOW,
            rideDate = TEST_TODAY,
            updateOdometer = true,
            createdAt = TEST_NOW,
        )
        assertEquals(StartRideResult.Started(expected), result)
        assertEquals(expected, rides.findRecording())
        assertEquals(listOf("start:ride-1"), rides.writes)
    }

    @Test
    fun withoutFolderUsesTheSystemFolderOfTheMotorcycle() = runBlocking {
        val result = start()("moto-2", updateOdometer = false)

        // moto-2 has no system folder in this setup
        assertEquals(StartRideResult.RideFolderNotFound, result)

        val other = FakeRideFolderRepository(listOf(testRideFolder("rf-sys-2", motorcycleId = "moto-2", isSystem = true)))
        val ok = StartRideRecording(motorcycles, other, favorites, rides, SequentialIdGenerator("ride"), time)
        val started = ok("moto-2", updateOdometer = false) as StartRideResult.Started
        assertEquals("rf-sys-2", started.ride.rideFolderId)
        assertNull(started.ride.favoriteRouteId)
    }

    @Test
    fun rideDateIsTodayAndStartedAtIsNow() = runBlocking {
        time.instant = Instant.parse("2026-12-01T23:30:00Z")
        time.date = LocalDate.of(2026, 12, 2)

        val started = start()("moto-1", rideFolderId = "rf-1", updateOdometer = false) as StartRideResult.Started

        assertEquals(Instant.parse("2026-12-01T23:30:00Z"), started.ride.startedAt)
        assertEquals(LocalDate.of(2026, 12, 2), started.ride.rideDate)
        assertEquals(started.ride.startedAt, started.ride.createdAt)
    }

    @Test
    fun alreadyRecordingComesFirstAndWritesNothing() = runBlocking {
        val existing = testRecordingRide("ride-old")
        val busy = FakeRideRepository(listOf(existing))
        val useCase = StartRideRecording(FakeMotorcycleRepository(), folders, favorites, busy, SequentialIdGenerator("ride"), time)

        val result = useCase("unknown", rideFolderId = "missing", updateOdometer = false)

        assertEquals(StartRideResult.AlreadyRecording(existing), result)
        assertEquals(emptyList<String>(), busy.writes)
    }

    @Test
    fun unknownMotorcycle() = runBlocking {
        assertEquals(StartRideResult.MotorcycleNotFound, start()("moto-x", rideFolderId = "rf-1", updateOdometer = false))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun folderMustBeLive() = runBlocking {
        assertEquals(StartRideResult.RideFolderNotFound, start()("moto-1", rideFolderId = "missing", updateOdometer = false))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun folderMustBelongToTheSameMotorcycle() = runBlocking {
        assertEquals(StartRideResult.RideFolderNotFound, start()("moto-1", rideFolderId = "rf-other", updateOdometer = false))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun favoriteMustBeLive() = runBlocking {
        val result = start()("moto-1", rideFolderId = "rf-1", favoriteRouteId = "fav-x", updateOdometer = false)

        assertEquals(StartRideResult.FavoriteRouteNotFound, result)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        rides.rejectWrites = true

        val result = start()("moto-1", rideFolderId = "rf-1", updateOdometer = false)

        assertEquals(StartRideResult.Rejected, result)
        assertNull(rides.findRecording())
    }
}

class AppendRidePointsTest {
    private fun repo(vararg initial: Pair<String, Int>) = FakeRideRepository(
        listOf(testRecordingRide("ride-1")),
        initial.associate { (id, count) -> id to testRidePoints(count) },
    )

    @Test
    fun emptyBatchIsNothingToAppendEvenForAnUnknownRide() = runBlocking {
        val rides = FakeRideRepository()

        assertEquals(AppendRidePointsResult.NothingToAppend, AppendRidePoints(rides)("unknown", emptyList()))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun unknownRideIsNotRecording() = runBlocking {
        assertEquals(
            AppendRidePointsResult.NotRecording,
            AppendRidePoints(FakeRideRepository())("ride-1", testRidePoints(2)),
        )
    }

    @Test
    fun savedRideIsNotRecording() = runBlocking {
        val rides = FakeRideRepository(listOf(testSavedRide("ride-1")))

        assertEquals(AppendRidePointsResult.NotRecording, AppendRidePoints(rides)("ride-1", testRidePoints(2)))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun appendsTheFirstBatchStartingAtZero() = runBlocking {
        val rides = repo()
        val batch = testRidePoints(3)

        assertEquals(AppendRidePointsResult.Appended(3), AppendRidePoints(rides)("ride-1", batch))
        assertEquals(batch, rides.pointsOf("ride-1"))
    }

    @Test
    fun appendsAfterTheLastStoredPointWithGaps() = runBlocking {
        val rides = repo("ride-1" to 3)
        val batch = listOf(testRidePoint(5), testRidePoint(9))

        assertEquals(AppendRidePointsResult.Appended(2), AppendRidePoints(rides)("ride-1", batch))
        assertEquals(listOf(0, 1, 2, 5, 9), rides.pointsOf("ride-1").map { it.seq })
    }

    @Test
    fun seqMustBeStrictlyIncreasingInsideTheBatch() = runBlocking {
        val rides = repo()
        val useCase = AppendRidePoints(rides)

        assertEquals(
            AppendRidePointsResult.InvalidSequence,
            useCase("ride-1", listOf(testRidePoint(0), testRidePoint(0))),
        )
        assertEquals(
            AppendRidePointsResult.InvalidSequence,
            useCase("ride-1", listOf(testRidePoint(2), testRidePoint(1))),
        )
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun seqMustFollowTheLastStoredPoint() = runBlocking {
        val rides = repo("ride-1" to 3)
        val useCase = AppendRidePoints(rides)

        assertEquals(AppendRidePointsResult.InvalidSequence, useCase("ride-1", listOf(testRidePoint(2))))
        assertEquals(AppendRidePointsResult.InvalidSequence, useCase("ride-1", listOf(testRidePoint(1), testRidePoint(4))))
        assertEquals(emptyList<String>(), rides.writes)
        assertEquals(3, rides.countPoints("ride-1"))
    }

    @Test
    fun rejectedWriteIsNotRecording() = runBlocking {
        val rides = repo()
        rides.rejectWrites = true

        assertEquals(AppendRidePointsResult.NotRecording, AppendRidePoints(rides)("ride-1", testRidePoints(2)))
        assertEquals(0, rides.countPoints("ride-1"))
    }
}

class DiscardRideRecordingTest {
    @Test
    fun discardsTheRideAndItsPoints() = runBlocking {
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1")), mapOf("ride-1" to testRidePoints(3)))

        assertEquals(DiscardRideResult.Discarded, DiscardRideRecording(rides)("ride-1"))

        assertNull(rides.find("ride-1"))
        assertEquals(0, rides.countPoints("ride-1"))
        assertEquals(listOf("discard:ride-1"), rides.writes)
    }

    @Test
    fun isAllowedEvenWhenTheMotorcycleIsNotLive() = runBlocking {
        // The use case does not even know about motorcycles: a ride of a deleted motorcycle is discarded.
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1", motorcycleId = "moto-gone")))

        assertEquals(DiscardRideResult.Discarded, DiscardRideRecording(rides)("ride-1"))
        assertNull(rides.findRecording())
    }

    @Test
    fun unknownRideIsNotRecording() = runBlocking {
        assertEquals(DiscardRideResult.NotRecording, DiscardRideRecording(FakeRideRepository())("ride-1"))
    }

    @Test
    fun savedRideIsNotDiscarded() = runBlocking {
        val rides = FakeRideRepository(listOf(testSavedRide("ride-1")))

        assertEquals(DiscardRideResult.NotRecording, DiscardRideRecording(rides)("ride-1"))
        assertTrue(rides.find("ride-1") is SavedRide)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun rejectedWriteIsNotRecording() = runBlocking {
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1")))
        rides.rejectWrites = true

        assertEquals(DiscardRideResult.NotRecording, DiscardRideRecording(rides)("ride-1"))
        assertTrue(rides.find("ride-1") is RecordingRide)
    }
}

class FinishRideRecordingTest {
    private val time = FixedTimeProvider(instant = Instant.parse("2026-12-01T10:30:00Z"))
    private val motorcycles = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1")))
    private val odometer = FakeOdometerRepository()
    private val points = testRidePoints(5)

    private fun rides(updateOdometer: Boolean = false) = FakeRideRepository(
        listOf(testRecordingRide("ride-1", updateOdometer = updateOdometer)),
        mapOf("ride-1" to points),
        odometer,
    )

    private fun finish(rides: FakeRideRepository) = FinishRideRecording(motorcycles, rides, odometer, time)

    private suspend fun givenCurrentReadingOn(date: LocalDate) {
        odometer.insert(testReading("last", date, 5_000_000L))
    }

    /** The reading the end-of-ride screen would offer right now. */
    private suspend fun proposedReading(rides: FakeRideRepository): OdometerReading {
        val prepared = PrepareRideFinish(motorcycles, rides, odometer, SequentialIdGenerator("reading"), time)(
            "ride-1",
            RideEnd.Now,
        ) as PrepareRideFinishResult.Ready
        return (prepared.proposal as RideReadingProposal.Proposed).reading
    }

    @Test
    fun savesAtNowWithTheCalculatedSummaryAndNoReading() = runBlocking {
        val rides = rides()

        val result = finish(rides)("ride-1", RideEnd.Now) as FinishRideResult.Saved

        val summary = RideSummaryCalculator.calculate(points)
        assertEquals(summary, result.ride.summary)
        assertEquals(5, result.ride.summary.pointCount)
        assertEquals(Instant.parse("2026-12-01T10:30:00Z"), result.ride.endedAt)
        assertNull(result.ride.odometerReadingId)
        assertNull(result.ride.notes)
        assertEquals(result.ride, rides.find("ride-1"))
        assertEquals(listOf<RideOdometerOutcome>(RideOdometerOutcome.Off), rides.outcomes)
        assertEquals(listOf("finish:ride-1"), rides.writes)
    }

    @Test
    fun savedRideKeepsTheDataOfTheRecordingOne() = runBlocking {
        val rides = FakeRideRepository(
            listOf(testRecordingRide("ride-1", rideFolderId = "rf-9", favoriteRouteId = "fav-1", updateOdometer = true)),
            mapOf("ride-1" to points),
        )

        val saved = (finish(rides)("ride-1", RideEnd.Now) as FinishRideResult.Saved).ride

        assertEquals("rf-9", saved.rideFolderId)
        assertEquals("fav-1", saved.favoriteRouteId)
        assertEquals(TEST_NOW, saved.startedAt)
        assertEquals(TEST_TODAY, saved.rideDate)
        assertTrue(saved.updateOdometer)
    }

    @Test
    fun updateOdometerStillGivesOffAndNoReading() = runBlocking {
        val rides = rides(updateOdometer = true)

        val saved = (finish(rides)("ride-1", RideEnd.Now) as FinishRideResult.Saved).ride

        assertNull(saved.odometerReadingId)
        assertEquals(listOf<RideOdometerOutcome>(RideOdometerOutcome.Off), rides.outcomes)
    }

    @Test
    fun atLastPointEndsAtStartPlusTheLastTMs() = runBlocking {
        val rides = rides()

        val saved = (finish(rides)("ride-1", RideEnd.AtLastPoint) as FinishRideResult.Saved).ride

        // last point: seq 4, tMs 12_000
        assertEquals(TEST_NOW.plusMillis(12_000), saved.endedAt)
        assertEquals(RideSummaryCalculator.calculate(points), saved.summary)
    }

    @Test
    fun unknownOrSavedRideIsNotRecording() = runBlocking {
        assertEquals(FinishRideResult.NotRecording, finish(FakeRideRepository())("ride-1", RideEnd.Now))

        val saved = FakeRideRepository(listOf(testSavedRide("ride-1")))
        assertEquals(FinishRideResult.NotRecording, finish(saved)("ride-1", RideEnd.Now))
        assertEquals(emptyList<String>(), saved.writes)
    }

    @Test
    fun motorcycleMustBeLive() = runBlocking {
        val rides = FakeRideRepository(
            listOf(testRecordingRide("ride-1", motorcycleId = "moto-gone")),
            mapOf("ride-1" to points),
        )

        assertEquals(FinishRideResult.MotorcycleNotFound, finish(rides)("ride-1", RideEnd.Now))
        assertTrue(rides.find("ride-1") is RecordingRide)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun atLeastOnePointIsRequired() = runBlocking {
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1")))

        assertEquals(FinishRideResult.NoPoints, finish(rides)("ride-1", RideEnd.Now))
        assertEquals(FinishRideResult.NoPoints, finish(rides)("ride-1", RideEnd.AtLastPoint))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun onePointIsEnough() = runBlocking {
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1")), mapOf("ride-1" to testRidePoints(1)))

        val saved = (finish(rides)("ride-1", RideEnd.AtLastPoint) as FinishRideResult.Saved).ride

        assertEquals(TEST_NOW, saved.endedAt)
        assertEquals(1, saved.summary.pointCount)
        assertEquals(0L, saved.summary.totalS)
    }

    @Test
    fun endCannotBeBeforeStart() = runBlocking {
        time.instant = TEST_NOW.minusSeconds(1)
        val rides = rides()

        assertEquals(FinishRideResult.EndedBeforeStart, finish(rides)("ride-1", RideEnd.Now))
        assertTrue(rides.find("ride-1") is RecordingRide)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun endEqualToStartIsAllowed() = runBlocking {
        time.instant = TEST_NOW

        val saved = (finish(rides())("ride-1", RideEnd.Now) as FinishRideResult.Saved).ride

        assertEquals(TEST_NOW, saved.endedAt)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        val rides = rides()
        rides.rejectWrites = true

        assertEquals(FinishRideResult.Rejected, finish(rides)("ride-1", RideEnd.Now))
        assertTrue(rides.find("ride-1") is RecordingRide)
    }

    @Test
    fun savesTheAcceptedReadingTogetherWithTheRide() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)

        val saved = (finish(rides)("ride-1", RideEnd.Now, reading) as FinishRideResult.Saved).ride

        assertEquals(reading.id, saved.odometerReadingId)
        assertEquals(reading, (rides.outcomes.single() as RideOdometerOutcome.Reading).reading)
        assertEquals(listOf("finish:ride-1"), rides.writes)
        assertEquals(2, odometer.all.size)
        val stored = odometer.all.first { it.id == reading.id }
        assertEquals(5_000_000L + RideSummaryCalculator.calculate(points).distanceM, stored.kmM)
        assertEquals(ReadingSource.Gps, stored.source)
        assertEquals(time.instant, stored.createdAt)
        assertNull(stored.hoursS)
    }

    @Test
    fun withoutAnAcceptedReadingTheOutcomeIsAnExplicitOff() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)

        val saved = (finish(rides)("ride-1", RideEnd.Now) as FinishRideResult.Saved).ride

        assertNull(saved.odometerReadingId)
        assertEquals(listOf<RideOdometerOutcome>(RideOdometerOutcome.Off), rides.outcomes)
        assertEquals(1, odometer.all.size)
    }

    @Test
    fun anAcceptedReadingWithTheSwitchOffIsReadingChanged() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = false)
        val reading = testReading("reading-1", TEST_TODAY, 5_000_100L, source = ReadingSource.Gps)

        val result = finish(rides)("ride-1", RideEnd.Now, reading)

        assertEquals(
            FinishRideResult.ReadingChanged(RideReadingProposal.NotProposed(RideReadingSkip.Disabled)),
            result,
        )
        assertTrue(rides.find("ride-1") is RecordingRide)
        assertEquals(emptyList<String>(), rides.writes)
        assertEquals(1, odometer.all.size)
    }

    @Test
    fun aReadingAddedMeanwhileChangesTheProposalAndNothingIsWritten() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)
        odometer.insert(testReading("manual", TEST_TODAY, 6_000_000L))

        val result = finish(rides)("ride-1", RideEnd.Now, reading) as FinishRideResult.ReadingChanged

        val renewed = result.proposal as RideReadingProposal.Proposed
        assertEquals(6_000_000L + RideSummaryCalculator.calculate(points).distanceM, renewed.reading.kmM)
        assertTrue(rides.find("ride-1") is RecordingRide)
        assertEquals(emptyList<String>(), rides.writes)
        assertEquals(2, odometer.all.size)
    }

    @Test
    fun aReadingDatedAfterTheRideRemovesTheProposal() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)
        odometer.insert(testReading("later", TEST_TODAY.plusDays(1), 5_500_000L))

        val result = finish(rides)("ride-1", RideEnd.Now, reading)

        assertEquals(
            FinishRideResult.ReadingChanged(RideReadingProposal.NotProposed(RideReadingSkip.DateBeforeLast)),
            result,
        )
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun anAcceptedReadingWithAnotherKmOrDateIsReadingChanged() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)
        val useCase = finish(rides)

        assertTrue(
            useCase("ride-1", RideEnd.Now, reading.copy(kmM = reading.kmM + 1)) is FinishRideResult.ReadingChanged,
        )
        assertTrue(
            useCase(
                "ride-1",
                RideEnd.Now,
                reading.copy(readingDate = reading.readingDate.minusDays(1)),
            ) is FinishRideResult.ReadingChanged,
        )
        assertEquals(emptyList<String>(), rides.writes)
        assertEquals(1, odometer.all.size)
    }

    @Test
    fun sameDateAsTheCurrentReadingIsAddedAndNeverOverwritten() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY)
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)

        val saved = (finish(rides)("ride-1", RideEnd.Now, reading) as FinishRideResult.Saved).ride

        assertEquals(reading.id, saved.odometerReadingId)
        assertEquals(2, odometer.all.size)
        assertEquals(emptyList<String>(), odometer.replacedIds)
        assertEquals(reading.id, odometer.history("moto-1").first().id)
    }

    @Test
    fun pointsChangedAfterTheSummaryAreRejectedWithoutWriting() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)
        rides.afterListPoints = { id -> rides.appendPoints(id, listOf(testRidePoint(5))) }

        val result = finish(rides)("ride-1", RideEnd.Now, reading)

        assertEquals(FinishRideResult.Rejected, result)
        assertTrue(rides.find("ride-1") is RecordingRide)
        assertEquals(listOf("append:ride-1:1"), rides.writes)
        assertEquals(emptyList<RideOdometerOutcome>(), rides.outcomes)
        assertEquals(1, odometer.all.size)
    }

    @Test
    fun rejectedWriteWithAnAcceptedReadingInsertsNothing() = runBlocking {
        givenCurrentReadingOn(TEST_TODAY.minusDays(3))
        val rides = rides(updateOdometer = true)
        val reading = proposedReading(rides)
        rides.rejectWrites = true

        assertEquals(FinishRideResult.Rejected, finish(rides)("ride-1", RideEnd.Now, reading))
        assertEquals(1, odometer.all.size)
    }
}

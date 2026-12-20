package it.marcocalbucci.pitlane.recovery

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.NewMotorcycle
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.Ride
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import it.marcocalbucci.pitlane.domain.usecase.CheckRideRecovery
import it.marcocalbucci.pitlane.domain.usecase.DiscardOnlyReason
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideRecording
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import it.marcocalbucci.pitlane.domain.usecase.FinishRideRecording
import it.marcocalbucci.pitlane.domain.usecase.FinishRideResult
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinish
import it.marcocalbucci.pitlane.domain.usecase.RideReadingProposal
import it.marcocalbucci.pitlane.domain.usecase.RideReadingSkip
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoverRecordingRideTest {

    private val startedAt = Instant.parse("2026-12-19T10:00:00Z")
    private val lastPointAt = startedAt.plusMillis(60_000)

    private fun ride(id: String = "ride-1", updateOdometer: Boolean = false) = RecordingRide(
        id = id,
        motorcycleId = "moto-1",
        rideFolderId = "folder-1",
        favoriteRouteId = null,
        startedAt = startedAt,
        rideDate = LocalDate.of(2026, 12, 19),
        updateOdometer = updateOdometer,
        createdAt = startedAt,
    )

    private fun point(seq: Int, tMs: Long, lat: Double) = RidePoint(
        seq = seq,
        tMs = tMs,
        lat = lat,
        lon = 12.0,
        altitudeM = null,
        speedMps = 5.0,
        accuracyM = 5.0,
    )

    private val twoPoints = listOf(point(0, 0, 44.000), point(1, 60_000, 44.005))

    private fun baseReading() = OdometerReading(
        id = "reading-base",
        motorcycleId = "moto-1",
        readingDate = LocalDate.of(2026, 12, 10),
        kmM = 5_000_000L,
        hoursS = null,
        notes = null,
        source = ReadingSource.Manual,
        createdAt = Instant.parse("2026-12-10T08:00:00Z"),
    )

    private fun harness(
        recording: RecordingRide? = ride(),
        points: List<RidePoint> = twoPoints,
        motorcycleLive: Boolean = true,
        history: List<OdometerReading> = emptyList(),
        sessionActive: Boolean = false,
    ) = Harness(recording, points, motorcycleLive, history, sessionActive)

    // inspect

    @Test
    fun noRideInProgressMeansNothingToRecover() = runBlocking<Unit> {
        val h = harness(recording = null, points = emptyList())

        val state = h.recover.inspect()

        assertEquals(RideRecoveryState.NothingToRecover, state)
        assertTrue(state.actions.isEmpty())
    }

    @Test
    fun aLiveGpsSessionMeansNothingToRecover() = runBlocking<Unit> {
        val h = harness(sessionActive = true)

        assertEquals(RideRecoveryState.NothingToRecover, h.recover.inspect())
    }

    @Test
    fun liveMotorcycleWithPointsOffersSaveAndDiscard() = runBlocking<Unit> {
        val h = harness()

        val state = h.recover.inspect()

        assertEquals(RideRecoveryState.SaveOrDiscard(ride(), 2, lastPointAt), state)
        assertEquals(setOf(RideRecoveryAction.Save, RideRecoveryAction.Discard), state.actions)
    }

    @Test
    fun noPointsOffersDiscardOnly() = runBlocking<Unit> {
        val h = harness(points = emptyList())

        val state = h.recover.inspect()

        assertEquals(RideRecoveryState.DiscardOnly(ride(), DiscardOnlyReason.NoPoints), state)
        assertEquals(setOf(RideRecoveryAction.Discard), state.actions)
    }

    @Test
    fun motorcycleNotLiveOffersDiscardOnly() = runBlocking<Unit> {
        val h = harness(motorcycleLive = false)

        val state = h.recover.inspect()

        assertEquals(RideRecoveryState.DiscardOnly(ride(), DiscardOnlyReason.MotorcycleNotAlive), state)
        assertEquals(setOf(RideRecoveryAction.Discard), state.actions)
    }

    @Test
    fun motorcycleNotLiveTakesPrecedenceOverNoPoints() = runBlocking<Unit> {
        val h = harness(points = emptyList(), motorcycleLive = false)

        assertEquals(
            RideRecoveryState.DiscardOnly(ride(), DiscardOnlyReason.MotorcycleNotAlive),
            h.recover.inspect(),
        )
    }

    @Test
    fun thereIsNoResumeAction() {
        assertEquals(setOf(RideRecoveryAction.Save, RideRecoveryAction.Discard), RideRecoveryAction.values().toSet())
    }

    // prepareSave

    @Test
    fun prepareSaveEndsAtTheLastPointAndWritesNothing() = runBlocking<Unit> {
        val h = harness()

        val ready = (h.recover.prepareSave("ride-1") as PrepareRecoverySaveResult.Ready).prepared

        assertEquals(lastPointAt, ready.endedAt)
        assertEquals(2, ready.summary.pointCount)
        assertEquals(RideReadingProposal.NotProposed(RideReadingSkip.Disabled), ready.proposal)
        assertTrue(h.rides.finished.isEmpty())
        assertTrue(h.rides.discarded.isEmpty())
    }

    @Test
    fun prepareSaveOffersTheReadingWhenTheOdometerSwitchIsOn() = runBlocking<Unit> {
        val h = harness(recording = ride(updateOdometer = true), history = listOf(baseReading()))

        val ready = (h.recover.prepareSave("ride-1") as PrepareRecoverySaveResult.Ready).prepared

        assertTrue(ready.proposal is RideReadingProposal.Proposed)
    }

    @Test
    fun prepareSaveIsNotAllowedWhenSaveIsNotOffered() = runBlocking<Unit> {
        assertEquals(
            PrepareRecoverySaveResult.SaveNotAllowed,
            harness(points = emptyList()).recover.prepareSave("ride-1"),
        )
        assertEquals(
            PrepareRecoverySaveResult.SaveNotAllowed,
            harness(motorcycleLive = false).recover.prepareSave("ride-1"),
        )
        assertEquals(
            PrepareRecoverySaveResult.SaveNotAllowed,
            harness(sessionActive = true).recover.prepareSave("ride-1"),
        )
        assertEquals(
            PrepareRecoverySaveResult.SaveNotAllowed,
            harness(recording = null, points = emptyList()).recover.prepareSave("ride-1"),
        )
        assertEquals(PrepareRecoverySaveResult.SaveNotAllowed, harness().recover.prepareSave("other-ride"))
    }

    // confirmSave

    @Test
    fun confirmSaveWithoutReadingSavesAtTheLastPoint() = runBlocking<Unit> {
        val h = harness()

        val result = (h.recover.confirmSave("ride-1") as ConfirmRecoverySaveResult.Finished).result

        val saved = (result as FinishRideResult.Saved).ride
        assertEquals(lastPointAt, saved.endedAt)
        assertEquals(null, saved.odometerReadingId)
        val finish = h.rides.finished.single()
        assertEquals("ride-1", finish.rideId)
        assertEquals(lastPointAt, finish.endedAt)
        assertEquals(RideOdometerOutcome.Off, finish.outcome)
    }

    @Test
    fun confirmSaveWithTheProposedReadingCreatesIt() = runBlocking<Unit> {
        val h = harness(recording = ride(updateOdometer = true), history = listOf(baseReading()))
        val ready = (h.recover.prepareSave("ride-1") as PrepareRecoverySaveResult.Ready).prepared
        val proposed = ready.proposal as RideReadingProposal.Proposed

        val result = (h.recover.confirmSave("ride-1", proposed.reading) as ConfirmRecoverySaveResult.Finished).result

        val saved = (result as FinishRideResult.Saved).ride
        assertEquals(proposed.reading.id, saved.odometerReadingId)
        assertEquals(RideOdometerOutcome.Reading(proposed.reading), h.rides.finished.single().outcome)
    }

    @Test
    fun confirmSavePropagatesReadingChangedAndWritesNothing() = runBlocking<Unit> {
        val h = harness()
        val stale = baseReading().copy(id = "reading-x", source = ReadingSource.Gps)

        val result = (h.recover.confirmSave("ride-1", stale) as ConfirmRecoverySaveResult.Finished).result

        assertEquals(
            FinishRideResult.ReadingChanged(RideReadingProposal.NotProposed(RideReadingSkip.Disabled)),
            result,
        )
        assertTrue(h.rides.finished.isEmpty())
    }

    @Test
    fun confirmSaveIsNotAllowedWhenSaveIsNotOffered() = runBlocking<Unit> {
        val noPoints = harness(points = emptyList())
        val notLive = harness(motorcycleLive = false)
        val session = harness(sessionActive = true)
        val other = harness()

        assertEquals(ConfirmRecoverySaveResult.SaveNotAllowed, noPoints.recover.confirmSave("ride-1"))
        assertEquals(ConfirmRecoverySaveResult.SaveNotAllowed, notLive.recover.confirmSave("ride-1"))
        assertEquals(ConfirmRecoverySaveResult.SaveNotAllowed, session.recover.confirmSave("ride-1"))
        assertEquals(ConfirmRecoverySaveResult.SaveNotAllowed, other.recover.confirmSave("other-ride"))
        listOf(noPoints, notLive, session, other).forEach { assertTrue(it.rides.finished.isEmpty()) }
    }

    // discard

    @Test
    fun discardIsAllowedInEveryOfferedCase() = runBlocking<Unit> {
        listOf(
            harness(),
            harness(points = emptyList()),
            harness(motorcycleLive = false),
        ).forEach { h ->
            assertEquals(DiscardRideResult.Discarded, h.recover.discard("ride-1"))
            assertEquals(listOf("ride-1"), h.rides.discarded)
            assertTrue(h.rides.finished.isEmpty())
        }
    }

    @Test
    fun discardDoesNothingWithALiveSessionOrAnotherRide() = runBlocking<Unit> {
        val session = harness(sessionActive = true)
        val other = harness()
        val none = harness(recording = null, points = emptyList())

        assertEquals(DiscardRideResult.NotRecording, session.recover.discard("ride-1"))
        assertEquals(DiscardRideResult.NotRecording, other.recover.discard("other-ride"))
        assertEquals(DiscardRideResult.NotRecording, none.recover.discard("ride-1"))
        listOf(session, other, none).forEach { assertTrue(it.rides.discarded.isEmpty()) }
    }

    // fakes

    private class Harness(
        recording: RecordingRide?,
        points: List<RidePoint>,
        motorcycleLive: Boolean,
        history: List<OdometerReading>,
        var sessionActive: Boolean,
    ) {
        val rides = FakeRides(recording, points.toMutableList())
        private val motorcycles = FakeMotorcycles(if (motorcycleLive) setOf("moto-1") else emptySet())
        private val odometer = FakeOdometer(history)
        private val ids = object : IdGenerator {
            private var n = 0
            override fun newId(): String = "reading-${++n}"
        }
        private val time = object : TimeProvider {
            override fun now(): Instant = Instant.parse("2026-12-19T12:00:00Z")
            override fun today(): LocalDate = LocalDate.of(2026, 12, 19)
        }

        val recover = RecoverRecordingRide(
            checkRecovery = CheckRideRecovery(motorcycles, rides),
            prepareFinish = PrepareRideFinish(motorcycles, rides, odometer, ids, time),
            finishRecording = FinishRideRecording(motorcycles, rides, odometer, time),
            discardRecording = DiscardRideRecording(rides),
            isRecordingHere = { sessionActive },
        )
    }

    private class FakeMotorcycles(private val live: Set<String>) : MotorcycleRepository {
        override fun observeAll(): Flow<List<Motorcycle>> = emptyFlow()

        override suspend fun listAll(): List<Motorcycle> = emptyList()

        override suspend fun find(id: String): Motorcycle? =
            if (id in live) {
                Motorcycle(id = id, name = "Moto", brand = null, model = null, plate = null, year = null, usesHours = false)
            } else {
                null
            }

        override suspend fun createWithSystemFolders(newMotorcycle: NewMotorcycle) {
            error("not used")
        }

        override suspend fun update(id: String, details: MotorcycleDetails, now: Instant) {
            error("not used")
        }

        override suspend fun softDeleteCascade(id: String, now: Instant) {
            error("not used")
        }
    }

    private class FakeOdometer(private val history: List<OdometerReading>) : OdometerRepository {
        override fun observeHistory(motorcycleId: String): Flow<List<OdometerReading>> = emptyFlow()

        override fun observeCurrent(motorcycleId: String): Flow<CurrentReadings> = emptyFlow()

        override suspend fun history(motorcycleId: String): List<OdometerReading> = history

        override suspend fun insert(reading: OdometerReading) {
            error("not used")
        }

        override suspend fun overwriteDate(reading: OdometerReading) {
            error("not used")
        }
    }

    private class FinishCall(
        val rideId: String,
        val endedAt: Instant,
        val summary: RideSummary,
        val outcome: RideOdometerOutcome,
    )

    private class FakeRides(
        var recording: RecordingRide?,
        private val points: MutableList<RidePoint>,
    ) : RideRepository {
        val discarded = mutableListOf<String>()
        val finished = mutableListOf<FinishCall>()

        override fun observeSaved(motorcycleId: String): Flow<List<SavedRide>> = emptyFlow()

        override fun observeSavedByFolder(rideFolderId: String): Flow<List<SavedRide>> = emptyFlow()

        override fun observeSavedByFavorite(favoriteRouteId: String): Flow<List<SavedRide>> = emptyFlow()

        override suspend fun find(id: String): Ride? = recording?.takeIf { it.id == id }

        override suspend fun findRecording(): RecordingRide? = recording

        override suspend fun findReferenceRide(favoriteRouteId: String): SavedRide? = null

        override suspend fun listPoints(rideId: String): List<RidePoint> = points.sortedBy { it.seq }

        override suspend fun countPoints(rideId: String): Int = points.size

        override suspend fun lastPoint(rideId: String): RidePoint? = points.maxByOrNull { it.seq }

        override suspend fun startRecording(ride: RecordingRide, now: Instant): Boolean = error("not used")

        override suspend fun appendPoints(rideId: String, points: List<RidePoint>): Boolean = error("not used")

        override suspend fun discardRecording(rideId: String): Boolean {
            discarded += rideId
            recording = null
            points.clear()
            return true
        }

        override suspend fun finishRecording(
            rideId: String,
            endedAt: Instant,
            summary: RideSummary,
            outcome: RideOdometerOutcome,
            now: Instant,
        ): Boolean {
            finished += FinishCall(rideId, endedAt, summary, outcome)
            recording = null
            return true
        }

        override suspend fun updateNotes(id: String, notes: String?, now: Instant): Boolean = error("not used")

        override suspend fun moveToFolder(id: String, rideFolderId: String, now: Instant): Boolean = error("not used")

        override suspend fun setFavorite(id: String, favoriteRouteId: String?, now: Instant): Boolean =
            error("not used")

        override suspend fun softDelete(id: String, now: Instant): Boolean = error("not used")
    }
}

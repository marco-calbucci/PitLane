package it.marcocalbucci.pitlane.ride

import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import it.marcocalbucci.pitlane.domain.usecase.FinishRideResult
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinishResult
import it.marcocalbucci.pitlane.domain.usecase.RideReadingProposal
import it.marcocalbucci.pitlane.domain.usecase.RideReadingSkip
import it.marcocalbucci.pitlane.gps.StopRecordingResult
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RideFinishFlowTest {

    private val startedAt = Instant.parse("2026-12-20T09:00:00Z")
    private val endedAt = Instant.parse("2026-12-20T09:30:00Z")
    private val rideDate = LocalDate.of(2026, 12, 20)

    private val ride = RecordingRide(
        id = "ride-1",
        motorcycleId = "moto-1",
        rideFolderId = "folder-1",
        favoriteRouteId = null,
        startedAt = startedAt,
        rideDate = rideDate,
        updateOdometer = true,
        createdAt = startedAt,
    )

    private val summary = RideSummary(
        distanceM = 12_000,
        totalS = 1_800,
        movingS = 1_500,
        elevationGainM = 120,
        pointCount = 40,
        maxSpeedMps = 30.0,
    )

    private fun reading(id: String, kmM: Long) = OdometerReading(
        id = id,
        motorcycleId = "moto-1",
        readingDate = rideDate,
        kmM = kmM,
        hoursS = null,
        notes = null,
        source = ReadingSource.Gps,
        createdAt = endedAt,
    )

    private val firstReading = reading("reading-1", 15_012_000)
    private val secondReading = reading("reading-2", 15_013_000)

    private fun proposed(reading: OdometerReading) =
        RideReadingProposal.Proposed(reading, LowerFlags(km = false, hours = false))

    private val notProposed = RideReadingProposal.NotProposed(RideReadingSkip.Disabled)

    private fun ready(proposal: RideReadingProposal = notProposed) =
        PrepareRideFinishResult.Ready(ride, endedAt, summary, proposal)

    private val savedRide = SavedRide(
        id = "ride-1",
        motorcycleId = "moto-1",
        rideFolderId = "folder-1",
        favoriteRouteId = null,
        startedAt = startedAt,
        rideDate = rideDate,
        updateOdometer = false,
        createdAt = startedAt,
        endedAt = endedAt,
        summary = summary,
        odometerReadingId = null,
        notes = null,
    )

    /** Scriptable stand-ins for the use cases; [events] records every call, in order. */
    private class Script(private val live: Boolean = true) {
        val events = mutableListOf<String>()
        var stop: suspend () -> StopRecordingResult = { StopRecordingResult.Stopped(0) }
        val prepares = ArrayDeque<() -> PrepareRideFinishResult>()
        val finishes = ArrayDeque<() -> FinishRideResult>()
        var discard: () -> DiscardRideResult = { DiscardRideResult.Discarded }

        fun flow(): RideFinishFlow {
            val stopLambda: suspend () -> StopRecordingResult = {
                events += "stop"
                stop()
            }
            return RideFinishFlow(
                stopAndFlush = if (live) stopLambda else null,
                prepare = { rideId ->
                    events += "prepare:$rideId"
                    prepares.removeFirst()()
                },
                finish = { rideId, accepted ->
                    events += "finish:$rideId:${accepted?.id}"
                    finishes.removeFirst()()
                },
                discardRide = { rideId ->
                    events += "discard:$rideId"
                    discard()
                },
            )
        }
    }

    // --- live: stop -> prepare -> finish -------------------------------------------------------

    @Test
    fun liveStopsTheGpsBeforePreparing() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        val flow = script.flow()

        flow.begin("ride-1")

        assertEquals(listOf("stop", "prepare:ride-1"), script.events)
        assertEquals(RideFinishState.Review("ride-1", ready(), 0, null), flow.state.value)
    }

    @Test
    fun liveSaveRunsAfterTheStopAndSavesTheRide() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.finishes += { FinishRideResult.Saved(savedRide) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)

        assertEquals(listOf("stop", "prepare:ride-1", "finish:ride-1:null"), script.events)
        assertEquals(RideFinishState.Saved(savedRide), flow.state.value)
    }

    @Test
    fun savingWithTheReadingHandsTheProposalToTheUseCase() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.Saved(savedRide) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = true)

        assertTrue("finish:ride-1:reading-1" in script.events)
    }

    @Test
    fun savingWithoutTheReadingNeverSendsTheProposal() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.Saved(savedRide) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)

        assertTrue("finish:ride-1:null" in script.events)
    }

    @Test
    fun addingAReadingWhenThereIsNoProposalSavesWithoutIt() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready(notProposed) }
        script.finishes += { FinishRideResult.Saved(savedRide) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = true)

        assertTrue("finish:ride-1:null" in script.events)
    }

    // --- flush failed ---------------------------------------------------------------------------

    @Test
    fun aFailedFlushGoesOnWithTheStoredPointsAndKeepsTheWarning() = runBlocking<Unit> {
        val script = Script()
        script.stop = { StopRecordingResult.FlushFailed(7) }
        script.prepares += { ready() }
        val flow = script.flow()

        flow.begin("ride-1")

        assertEquals(RideFinishState.Review("ride-1", ready(), 7, null), flow.state.value)
    }

    @Test
    fun theLostPointsSurviveAReadingChange() = runBlocking<Unit> {
        val script = Script()
        script.stop = { StopRecordingResult.FlushFailed(4) }
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.ReadingChanged(proposed(secondReading)) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = true)

        val review = flow.state.value as RideFinishState.Review
        assertEquals(4, review.lostPoints)
    }

    // --- no points: only Discard ----------------------------------------------------------------

    @Test
    fun withNoPointsOnlyDiscardIsOffered() = runBlocking<Unit> {
        val script = Script()
        script.stop = { StopRecordingResult.FlushFailed(2) }
        script.prepares += { PrepareRideFinishResult.NoPoints }
        val flow = script.flow()

        flow.begin("ride-1")
        assertEquals(
            RideFinishState.DiscardOnly("ride-1", FinishDiscardOnly.NoPoints, 2),
            flow.state.value,
        )

        // Save is ignored: nothing is written.
        flow.save(addReading = false)
        assertTrue(script.events.none { it.startsWith("finish") })

        flow.discard()
        assertEquals(RideFinishState.Discarded, flow.state.value)
        assertEquals("discard:ride-1", script.events.last())
    }

    @Test
    fun aMotorcycleNotLiveOrAnEndBeforeTheStartOnlyOfferDiscard() = runBlocking<Unit> {
        val cases = mapOf(
            PrepareRideFinishResult.MotorcycleNotFound to FinishDiscardOnly.MotorcycleNotAlive,
            PrepareRideFinishResult.EndedBeforeStart to FinishDiscardOnly.EndedBeforeStart,
        )
        cases.forEach { (result, cause) ->
            val script = Script()
            script.prepares += { result }
            val flow = script.flow()

            flow.begin("ride-1")

            assertEquals(RideFinishState.DiscardOnly("ride-1", cause, 0), flow.state.value)
        }
    }

    @Test
    fun aSaveThatFindsNoPointsAnymoreFallsBackToDiscardOnly() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.finishes += { FinishRideResult.NoPoints }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)

        assertEquals(
            RideFinishState.DiscardOnly("ride-1", FinishDiscardOnly.NoPoints, 0),
            flow.state.value,
        )
    }

    // --- reading changed: never accepted on its own ---------------------------------------------

    @Test
    fun aChangedReadingGoesBackToTheReviewAndWaitsForANewChoice() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.ReadingChanged(proposed(secondReading)) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = true)

        assertEquals(
            RideFinishState.Review("ride-1", ready(proposed(secondReading)), 0, FinishNotice.ReadingChanged),
            flow.state.value,
        )
        // Exactly one finish so far: the new proposal was not accepted automatically.
        assertEquals(1, script.events.count { it.startsWith("finish") })
    }

    @Test
    fun afterAChangeTheUserConfirmsTheNewReadingExplicitly() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.ReadingChanged(proposed(secondReading)) }
        script.finishes += { FinishRideResult.Saved(savedRide) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = true)
        flow.save(addReading = true)

        assertEquals(
            listOf("stop", "prepare:ride-1", "finish:ride-1:reading-1", "finish:ride-1:reading-2"),
            script.events,
        )
        assertEquals(RideFinishState.Saved(savedRide), flow.state.value)
    }

    @Test
    fun aReadingThatDisappearedLeavesOnlyTheSaveWithoutIt() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.ReadingChanged(notProposed) }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = true)

        val review = flow.state.value as RideFinishState.Review
        assertEquals(notProposed, review.ready.proposal)
        assertEquals(FinishNotice.ReadingChanged, review.notice)
    }

    // --- rejected: prepare again, confirm again -------------------------------------------------

    @Test
    fun rejectedPreparesAgainWithoutStoppingTheGpsAndAsksToConfirmAgain() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.prepares += { ready(proposed(secondReading)) }
        script.finishes += { FinishRideResult.Rejected }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)

        assertEquals(
            listOf("stop", "prepare:ride-1", "finish:ride-1:null", "prepare:ride-1"),
            script.events,
        )
        assertEquals(
            RideFinishState.Review("ride-1", ready(proposed(secondReading)), 0, FinishNotice.SituationChanged),
            flow.state.value,
        )
    }

    @Test
    fun rejectedThenNoPointsLeavesOnlyDiscard() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.prepares += { PrepareRideFinishResult.NoPoints }
        script.finishes += { FinishRideResult.Rejected }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)

        assertEquals(
            RideFinishState.DiscardOnly("ride-1", FinishDiscardOnly.NoPoints, 0),
            flow.state.value,
        )
    }

    // --- double tap on Stop ---------------------------------------------------------------------

    @Test
    fun aSecondStopWhileWorkingOrReviewingIsIgnored() = runBlocking<Unit> {
        val script = Script()
        lateinit var flow: RideFinishFlow
        var stateSeenByTheSecondTap: RideFinishState? = null
        script.stop = {
            // The second tap and a "leave" arrive while the first stop is running.
            flow.begin("ride-1")
            flow.leave()
            stateSeenByTheSecondTap = flow.state.value
            StopRecordingResult.Stopped(3)
        }
        script.prepares += { ready() }
        flow = script.flow()

        flow.begin("ride-1")
        assertEquals(RideFinishState.Working("ride-1", FinishPhase.Stopping), stateSeenByTheSecondTap)
        // A tap on Stop when the review is already showing is ignored as well.
        flow.begin("ride-1")

        assertEquals(1, script.events.count { it == "stop" })
        assertEquals(1, script.events.count { it.startsWith("prepare") })
        assertEquals(RideFinishState.Review("ride-1", ready(), 0, null), flow.state.value)
    }

    // --- leaving without a decision -------------------------------------------------------------

    @Test
    fun leavingTheReviewWritesNothingAndLeavesTheRideForTheRecovery() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        val flow = script.flow()
        flow.begin("ride-1")
        val eventsBeforeLeaving = script.events.toList()

        flow.leave()

        assertEquals(RideFinishState.Idle, flow.state.value)
        assertEquals(eventsBeforeLeaving, script.events)
        assertTrue(script.events.none { it.startsWith("finish") || it.startsWith("discard") })
    }

    @Test
    fun leavingADeleteOnlyOfferAlsoWritesNothing() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { PrepareRideFinishResult.NoPoints }
        val flow = script.flow()
        flow.begin("ride-1")

        flow.leave()

        assertEquals(RideFinishState.Idle, flow.state.value)
        assertTrue(script.events.none { it.startsWith("finish") || it.startsWith("discard") })
    }

    @Test
    fun aFinalResultIsClosedByLeaving() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.discard = { DiscardRideResult.Discarded }
        val flow = script.flow()
        flow.begin("ride-1")
        flow.discard()

        flow.leave()

        assertEquals(RideFinishState.Idle, flow.state.value)
    }

    // --- recovery: no GPS to stop ---------------------------------------------------------------

    @Test
    fun recoveryPreparesAndSavesWithoutStoppingAnything() = runBlocking<Unit> {
        val script = Script(live = false)
        script.prepares += { ready(proposed(firstReading)) }
        script.finishes += { FinishRideResult.Saved(savedRide) }
        val flow = script.flow()

        flow.begin("ride-1")
        assertEquals(RideFinishState.Review("ride-1", ready(proposed(firstReading)), 0, null), flow.state.value)
        flow.save(addReading = true)

        assertEquals(listOf("prepare:ride-1", "finish:ride-1:reading-1"), script.events)
        assertEquals(RideFinishState.Saved(savedRide), flow.state.value)
    }

    @Test
    fun recoveryRejectedPreparesAgainToo() = runBlocking<Unit> {
        val script = Script(live = false)
        script.prepares += { ready() }
        script.prepares += { ready() }
        script.finishes += { FinishRideResult.Rejected }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)

        assertEquals(listOf("prepare:ride-1", "finish:ride-1:null", "prepare:ride-1"), script.events)
        assertEquals(FinishNotice.SituationChanged, (flow.state.value as RideFinishState.Review).notice)
    }

    // --- the ride is gone -----------------------------------------------------------------------

    @Test
    fun aRideNoLongerRecordingLeavesNothingToDo() = runBlocking<Unit> {
        val fromPrepare = Script()
        fromPrepare.prepares += { PrepareRideFinishResult.NotRecording }
        val prepareFlow = fromPrepare.flow()
        prepareFlow.begin("ride-1")
        assertEquals(RideFinishState.NothingLeft, prepareFlow.state.value)

        val fromFinish = Script()
        fromFinish.prepares += { ready() }
        fromFinish.finishes += { FinishRideResult.NotRecording }
        val finishFlow = fromFinish.flow()
        finishFlow.begin("ride-1")
        finishFlow.save(addReading = false)
        assertEquals(RideFinishState.NothingLeft, finishFlow.state.value)

        val fromDiscard = Script()
        fromDiscard.prepares += { ready() }
        fromDiscard.discard = { DiscardRideResult.NotRecording }
        val discardFlow = fromDiscard.flow()
        discardFlow.begin("ride-1")
        discardFlow.discard()
        assertEquals(RideFinishState.NothingLeft, discardFlow.state.value)
    }

    @Test
    fun aStopThatFindsNothingBeingRecordedGoesOnToPrepare() = runBlocking<Unit> {
        val script = Script()
        script.stop = { StopRecordingResult.NotRecording }
        script.prepares += { ready() }
        val flow = script.flow()

        flow.begin("ride-1")

        assertEquals(RideFinishState.Review("ride-1", ready(), 0, null), flow.state.value)
    }

    // --- failures and cancellation --------------------------------------------------------------

    @Test
    fun aFailedStopCanBeRetriedAndStopsAgain() = runBlocking<Unit> {
        val script = Script()
        var attempts = 0
        script.stop = {
            attempts++
            if (attempts == 1) throw IllegalStateException("service")
            StopRecordingResult.Stopped(0)
        }
        script.prepares += { ready() }
        val flow = script.flow()

        flow.begin("ride-1")
        assertEquals(RideFinishState.Failed("ride-1", FinishPhase.Stopping, 0), flow.state.value)

        flow.retry()

        assertEquals(2, script.events.count { it == "stop" })
        assertEquals(RideFinishState.Review("ride-1", ready(), 0, null), flow.state.value)
    }

    @Test
    fun aFailedPrepareIsRetriedWithoutStoppingTheGpsAgainAndKeepsTheWarning() = runBlocking<Unit> {
        val script = Script()
        script.stop = { StopRecordingResult.FlushFailed(5) }
        script.prepares += { throw IllegalStateException("db") }
        script.prepares += { ready() }
        val flow = script.flow()

        flow.begin("ride-1")
        assertEquals(RideFinishState.Failed("ride-1", FinishPhase.Preparing, 5), flow.state.value)

        flow.retry()

        assertEquals(1, script.events.count { it == "stop" })
        assertEquals(RideFinishState.Review("ride-1", ready(), 5, null), flow.state.value)
    }

    @Test
    fun aFailedSaveIsRetriedByPreparingAgainNeverByConfirmingBlindly() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.prepares += { ready() }
        script.finishes += { throw IllegalStateException("db") }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)
        assertEquals(RideFinishState.Failed("ride-1", FinishPhase.Saving, 0), flow.state.value)

        flow.retry()

        assertEquals(1, script.events.count { it.startsWith("finish") })
        assertEquals(2, script.events.count { it.startsWith("prepare") })
        assertEquals(RideFinishState.Review("ride-1", ready(), 0, null), flow.state.value)
    }

    @Test
    fun aFailedSaveThatActuallyWentThroughEndsAsNothingLeft() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.prepares += { PrepareRideFinishResult.NotRecording }
        script.finishes += { throw IllegalStateException("db") }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.save(addReading = false)
        flow.retry()

        assertEquals(RideFinishState.NothingLeft, flow.state.value)
    }

    @Test
    fun aFailedDiscardCanBeRetried() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        var attempts = 0
        script.discard = {
            attempts++
            if (attempts == 1) throw IllegalStateException("db")
            DiscardRideResult.Discarded
        }
        val flow = script.flow()

        flow.begin("ride-1")
        flow.discard()
        assertEquals(RideFinishState.Failed("ride-1", FinishPhase.Discarding, 0), flow.state.value)

        flow.retry()

        assertEquals(RideFinishState.Discarded, flow.state.value)
    }

    @Test
    fun cancellationIsRethrownAndTheFlowGoesBackToIdle() = runBlocking<Unit> {
        val script = Script()
        script.stop = { throw CancellationException("cancelled") }
        val flow = script.flow()

        try {
            flow.begin("ride-1")
            fail("CancellationException expected")
        } catch (expected: CancellationException) {
            assertEquals(RideFinishState.Idle, flow.state.value)
        }
    }

    @Test
    fun cancellationWhileSavingIsRethrownToo() = runBlocking<Unit> {
        val script = Script()
        script.prepares += { ready() }
        script.finishes += { throw CancellationException("cancelled") }
        val flow = script.flow()
        flow.begin("ride-1")

        try {
            flow.save(addReading = false)
            fail("CancellationException expected")
        } catch (expected: CancellationException) {
            assertEquals(RideFinishState.Idle, flow.state.value)
        }
    }

    @Test
    fun requestsOutOfSequenceAreIgnored() = runBlocking<Unit> {
        val script = Script()
        val flow = script.flow()

        flow.save(addReading = true)
        flow.discard()
        flow.retry()
        flow.leave()

        assertEquals(RideFinishState.Idle, flow.state.value)
        assertEquals(emptyList<String>(), script.events)
    }
}

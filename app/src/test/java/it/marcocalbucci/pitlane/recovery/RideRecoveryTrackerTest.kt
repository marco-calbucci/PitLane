package it.marcocalbucci.pitlane.recovery

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.usecase.DiscardOnlyReason
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class RideRecoveryTrackerTest {

    private val startedAt = Instant.parse("2026-12-19T10:00:00Z")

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

    private val saveOrDiscard = RideRecoveryState.SaveOrDiscard(ride, 2, startedAt.plusMillis(60_000))
    private val discardOnly = RideRecoveryState.DiscardOnly(ride, DiscardOnlyReason.NoPoints)

    /** Scriptable stand-in for `RecoverRecordingRide`: what `inspect` answers, and what was asked. */
    private class Script(var current: RideRecoveryState) {
        var inspectCalls = 0
        var failure: Exception? = null
        val discarded = mutableListOf<String>()
        var discardResult: DiscardRideResult = DiscardRideResult.Discarded
        var discardClears = true

        val tracker = RideRecoveryTracker(
            inspect = {
                inspectCalls++
                failure?.let { throw it }
                current
            },
            discardRide = { rideId ->
                discarded += rideId
                if (discardClears) current = RideRecoveryState.NothingToRecover
                discardResult
            },
        )
    }

    @Test
    fun stateIsNullBeforeTheFirstCheck() {
        val script = Script(saveOrDiscard)

        assertNull(script.tracker.state.value)
        assertEquals(0, script.inspectCalls)
    }

    @Test
    fun refreshPublishesEachCase() = runBlocking<Unit> {
        val script = Script(saveOrDiscard)

        listOf(saveOrDiscard, discardOnly, RideRecoveryState.NothingToRecover).forEach { expected ->
            script.current = expected
            script.tracker.refresh()
            assertEquals(expected, script.tracker.state.value)
        }
    }

    @Test
    fun aFailingCheckKeepsTheStateAndTheNextRefreshRetries() = runBlocking<Unit> {
        val script = Script(saveOrDiscard)

        script.failure = IllegalStateException("db")
        script.tracker.refresh()
        assertNull(script.tracker.state.value)

        script.failure = null
        script.tracker.refresh()
        assertEquals(saveOrDiscard, script.tracker.state.value)

        script.failure = IllegalStateException("db")
        script.current = RideRecoveryState.NothingToRecover
        script.tracker.refresh()
        assertEquals(saveOrDiscard, script.tracker.state.value)
    }

    @Test
    fun cancellationIsRethrownAndKeepsTheState() = runBlocking<Unit> {
        val script = Script(saveOrDiscard)
        script.tracker.refresh()
        script.failure = CancellationException("cancelled")

        try {
            script.tracker.refresh()
            fail("CancellationException expected")
        } catch (expected: CancellationException) {
            assertEquals(saveOrDiscard, script.tracker.state.value)
        }
    }

    @Test
    fun discardDiscardsTheRideAndReadsAgain() = runBlocking<Unit> {
        val script = Script(saveOrDiscard)
        script.tracker.refresh()

        val result = script.tracker.discard("ride-1")

        assertEquals(DiscardRideResult.Discarded, result)
        assertEquals(listOf("ride-1"), script.discarded)
        assertEquals(2, script.inspectCalls)
        assertEquals(RideRecoveryState.NothingToRecover, script.tracker.state.value)
    }

    @Test
    fun discardReadsAgainAlsoWhenThereWasNothingToDiscard() = runBlocking<Unit> {
        val script = Script(discardOnly)
        script.discardResult = DiscardRideResult.NotRecording
        script.discardClears = false
        script.tracker.refresh()

        val result = script.tracker.discard("other-ride")

        assertEquals(DiscardRideResult.NotRecording, result)
        assertEquals(listOf("other-ride"), script.discarded)
        assertEquals(2, script.inspectCalls)
        assertEquals(discardOnly, script.tracker.state.value)
    }
}

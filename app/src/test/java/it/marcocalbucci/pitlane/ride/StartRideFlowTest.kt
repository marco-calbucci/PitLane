package it.marcocalbucci.pitlane.ride

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.usecase.DiscardOnlyReason
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import it.marcocalbucci.pitlane.domain.usecase.StartRideResult
import it.marcocalbucci.pitlane.gps.BeginResult
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class StartRideFlowTest {

    private val startedAt = Instant.parse("2026-12-20T09:00:00Z")

    private val ride = RecordingRide(
        id = "ride-1",
        motorcycleId = "moto-1",
        rideFolderId = "folder-1",
        favoriteRouteId = null,
        startedAt = startedAt,
        rideDate = LocalDate.of(2026, 12, 20),
        updateOdometer = false,
        createdAt = startedAt,
    )

    /** Scriptable stand-ins for the use cases; [events] records every call, in order. */
    private class Script(var recovery: RideRecoveryState? = RideRecoveryState.NothingToRecover) {
        val events = mutableListOf<String>()
        var startResult: StartRideResult? = null
        var startFailure: Exception? = null
        var beginResult: BeginResult = BeginResult.Started
        var beginFailure: Exception? = null
        var discardFailure: Exception? = null

        fun flow() = StartRideFlow(
            recoveryState = {
                events += "recovery"
                recovery
            },
            startRecording = { motorcycleId, updateOdometer ->
                events += "start:$motorcycleId:$updateOdometer"
                startFailure?.let { throw it }
                checkNotNull(startResult)
            },
            begin = { started ->
                events += "begin:${started.id}"
                beginFailure?.let { throw it }
                beginResult
            },
            discardRide = { rideId ->
                events += "discard:$rideId"
                discardFailure?.let { throw it }
                DiscardRideResult.Discarded
            },
        )
    }

    private fun script(setup: Script.() -> Unit = {}) = Script().apply {
        startResult = StartRideResult.Started(ride)
        setup()
    }

    @Test
    fun startsTheRideThenTheGpsSessionAndNothingElseInBetween() = runBlocking<Unit> {
        val script = script()

        val outcome = script.flow()("moto-1", false)

        assertEquals(StartRideOutcome.Started(ride), outcome)
        // One check of the recovery before writing; nothing between the insert and the session.
        assertEquals(listOf("recovery", "start:moto-1:false", "begin:ride-1"), script.events)
    }

    @Test
    fun theOdometerSwitchIsPassedAsGiven() = runBlocking<Unit> {
        val script = script()

        script.flow()("moto-1", true)

        assertTrue("start:moto-1:true" in script.events)
    }

    @Test
    fun isBlockedUntilTheRecoveryIsNothingToRecover() = runBlocking<Unit> {
        val pending = RideRecoveryState.SaveOrDiscard(ride, 3, startedAt.plusSeconds(60))
        val discardOnly = RideRecoveryState.DiscardOnly(ride, DiscardOnlyReason.NoPoints)

        listOf(null, pending, discardOnly).forEach { state ->
            val script = script { recovery = state }

            assertEquals(StartRideOutcome.BlockedByRecovery, script.flow()("moto-1", false))
            assertEquals(listOf("recovery"), script.events)
        }
    }

    @Test
    fun cannotStartDiscardsTheRideJustInserted() = runBlocking<Unit> {
        val script = script { beginResult = BeginResult.CannotStart }

        val outcome = script.flow()("moto-1", false)

        assertEquals(StartRideOutcome.CannotStart, outcome)
        assertEquals(listOf("recovery", "start:moto-1:false", "begin:ride-1", "discard:ride-1"), script.events)
    }

    @Test
    fun anExceptionInBeginDiscardsTheRideAndFails() = runBlocking<Unit> {
        val script = script { beginFailure = IllegalStateException("service") }

        val outcome = script.flow()("moto-1", false)

        assertEquals(StartRideOutcome.Failed, outcome)
        assertEquals(listOf("recovery", "start:moto-1:false", "begin:ride-1", "discard:ride-1"), script.events)
    }

    @Test
    fun cancellationInBeginDiscardsTheRideAndIsRethrown() = runBlocking<Unit> {
        val script = script { beginFailure = CancellationException("cancelled") }

        try {
            script.flow()("moto-1", false)
            fail("CancellationException expected")
        } catch (expected: CancellationException) {
            assertEquals(listOf("recovery", "start:moto-1:false", "begin:ride-1", "discard:ride-1"), script.events)
        }
    }

    @Test
    fun aFailedDiscardAfterCannotStartDoesNotChangeTheOutcome() = runBlocking<Unit> {
        val script = script {
            beginResult = BeginResult.CannotStart
            discardFailure = IllegalStateException("db")
        }

        assertEquals(StartRideOutcome.CannotStart, script.flow()("moto-1", false))
    }

    @Test
    fun theControllerAlreadyFollowingAnotherRideDiscardsTheNewOne() = runBlocking<Unit> {
        val script = script { beginResult = BeginResult.AlreadyRecording }

        val outcome = script.flow()("moto-1", false)

        assertEquals(StartRideOutcome.AlreadyRecording, outcome)
        assertEquals(listOf("recovery", "start:moto-1:false", "begin:ride-1", "discard:ride-1"), script.events)
    }

    @Test
    fun aRideAlreadyInTheDatabaseStartsNothing() = runBlocking<Unit> {
        val script = script { startResult = StartRideResult.AlreadyRecording(ride) }

        val outcome = script.flow()("moto-1", false)

        assertEquals(StartRideOutcome.AlreadyRecording, outcome)
        assertEquals(listOf("recovery", "start:moto-1:false"), script.events)
    }

    @Test
    fun motorcycleNotFoundStartsNothing() = runBlocking<Unit> {
        val script = script { startResult = StartRideResult.MotorcycleNotFound }

        assertEquals(StartRideOutcome.MotorcycleNotFound, script.flow()("moto-1", false))
        assertEquals(listOf("recovery", "start:moto-1:false"), script.events)
    }

    @Test
    fun refusedWritesFailWithoutStartingTheSession() = runBlocking<Unit> {
        listOf(
            StartRideResult.RideFolderNotFound,
            StartRideResult.FavoriteRouteNotFound,
            StartRideResult.Rejected,
        ).forEach { result ->
            val script = script { startResult = result }

            assertEquals(StartRideOutcome.Failed, script.flow()("moto-1", false))
            assertEquals(listOf("recovery", "start:moto-1:false"), script.events)
        }
    }

    @Test
    fun anExceptionWhileInsertingFailsAndStartsNothing() = runBlocking<Unit> {
        val script = script { startFailure = IllegalStateException("db") }

        assertEquals(StartRideOutcome.Failed, script.flow()("moto-1", false))
        assertEquals(listOf("recovery", "start:moto-1:false"), script.events)
    }

    @Test
    fun cancellationWhileInsertingIsRethrown() = runBlocking<Unit> {
        val script = script { startFailure = CancellationException("cancelled") }

        try {
            script.flow()("moto-1", false)
            fail("CancellationException expected")
        } catch (expected: CancellationException) {
            assertEquals(listOf("recovery", "start:moto-1:false"), script.events)
        }
    }
}

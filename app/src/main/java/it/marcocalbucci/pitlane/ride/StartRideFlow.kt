package it.marcocalbucci.pitlane.ride

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import it.marcocalbucci.pitlane.domain.usecase.StartRideResult
import it.marcocalbucci.pitlane.gps.BeginResult
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** What happened when the user asked to start a ride (7l). */
sealed interface StartRideOutcome {
    /** The ride exists and the GPS session follows it. */
    data class Started(val ride: RecordingRide) : StartRideOutcome

    /** The recovery has not said "nothing to recover" yet (not checked, or a ride is waiting): nothing was written. */
    data object BlockedByRecovery : StartRideOutcome

    /** A ride is already in progress (in the database, or followed by the controller): nothing new was started. */
    data object AlreadyRecording : StartRideOutcome

    data object MotorcycleNotFound : StartRideOutcome

    /** The GPS service could not be started: the ride just inserted was discarded. */
    data object CannotStart : StartRideOutcome

    /** The write was refused or something failed: no ride is left being recorded here. */
    data object Failed : StartRideOutcome
}

/**
 * Starts a ride: insert it as `recording`, then start the GPS session. Pure Kotlin; in the app the
 * lambdas are `StartRideRecording`, `RideRecordingController.begin` and `DiscardRideRecording`.
 *
 * - [recoveryState] is the current recovery state (null = not checked yet). Starting is blocked
 *   while it is not `NothingToRecover`.
 * - The odometer switch is the caller's [updateOdometer]; the UI starts it off.
 * - There is no refresh of the recovery between [startRecording] and [begin]: the ride exists but
 *   `isRecording` is still false, so a check in between would offer it as a ride to recover. This
 *   class has no way to trigger one.
 * - If [begin] answers `CannotStart` or throws, the ride just inserted is discarded, so no ride is
 *   left in `recording` without a session. If that discard fails too, the ride stays and the
 *   recovery at the next start offers it.
 */
class StartRideFlow(
    private val recoveryState: () -> RideRecoveryState?,
    private val startRecording: suspend (motorcycleId: String, updateOdometer: Boolean) -> StartRideResult,
    private val begin: suspend (ride: RecordingRide) -> BeginResult,
    private val discardRide: suspend (rideId: String) -> DiscardRideResult,
) {
    suspend operator fun invoke(motorcycleId: String, updateOdometer: Boolean): StartRideOutcome {
        if (recoveryState() != RideRecoveryState.NothingToRecover) return StartRideOutcome.BlockedByRecovery

        val started = try {
            startRecording(motorcycleId, updateOdometer)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return StartRideOutcome.Failed
        }
        val ride = when (started) {
            is StartRideResult.Started -> started.ride
            is StartRideResult.AlreadyRecording -> return StartRideOutcome.AlreadyRecording
            StartRideResult.MotorcycleNotFound -> return StartRideOutcome.MotorcycleNotFound
            StartRideResult.RideFolderNotFound,
            StartRideResult.FavoriteRouteNotFound,
            StartRideResult.Rejected,
            -> return StartRideOutcome.Failed
        }

        val result = try {
            begin(ride)
        } catch (cancelled: CancellationException) {
            discardQuietly(ride.id)
            throw cancelled
        } catch (error: Exception) {
            discardQuietly(ride.id)
            return StartRideOutcome.Failed
        }
        return when (result) {
            BeginResult.Started -> StartRideOutcome.Started(ride)
            BeginResult.CannotStart -> {
                discardQuietly(ride.id)
                StartRideOutcome.CannotStart
            }
            // The controller already follows another ride: the one just inserted has no session.
            BeginResult.AlreadyRecording -> {
                discardQuietly(ride.id)
                StartRideOutcome.AlreadyRecording
            }
        }
    }

    /** Best effort, also while the caller is being cancelled: a failure is left to the next recovery. */
    private suspend fun discardQuietly(rideId: String) {
        try {
            withContext(NonCancellable) { discardRide(rideId) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // The ride stays in `recording`; the recovery offers it at the next start.
        }
    }
}

package it.marcocalbucci.pitlane.recovery

import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Holds what the app offers for a ride left in `recording` (7k). [state] is null until the first
 * successful [refresh], so nothing is offered before the check has run.
 *
 * Call [refresh] at app start and after every recovery action, never between the start of a ride and
 * the start of its GPS session. A failing check is not an answer: it leaves [state] as it was and the
 * next [refresh] tries again. Pure Kotlin: the use cases come in as lambdas (in the app,
 * `RecoverRecordingRide.inspect` and `RecoverRecordingRide.discard`).
 */
class RideRecoveryTracker(
    private val inspect: suspend () -> RideRecoveryState,
    private val discardRide: suspend (rideId: String) -> DiscardRideResult,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<RideRecoveryState?>(null)
    val state: StateFlow<RideRecoveryState?> = _state.asStateFlow()

    /** Reads the situation again. Cancellation is rethrown; any other failure keeps the old state. */
    suspend fun refresh() {
        mutex.withLock {
            try {
                _state.value = inspect()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Keep the previous state: the next refresh retries.
            }
        }
    }

    /** Discards the ride [rideId] and reads the situation again, whatever the result. */
    suspend fun discard(rideId: String): DiscardRideResult {
        val result = discardRide(rideId)
        refresh()
        return result
    }
}

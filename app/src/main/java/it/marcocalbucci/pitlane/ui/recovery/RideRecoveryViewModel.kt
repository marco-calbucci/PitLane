package it.marcocalbucci.pitlane.ui.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import it.marcocalbucci.pitlane.recovery.RideRecoveryTracker
import it.marcocalbucci.pitlane.ride.RideFinishFlow
import it.marcocalbucci.pitlane.ride.RideFinishState
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * What to offer at start for a ride left in `recording` (7k, 7l): Save/Discard, Discard only, or
 * nothing (also while the GPS service is recording right now). One instance for the app, owned by the
 * activity; the check runs when it is created.
 *
 * Saving goes through [RideFinishFlow] in recovery mode (no GPS to stop): [finish] is its state, shown
 * by the dialog. The recovery is read again only at start and after a recovery action ends (saved,
 * discarded, or found already gone), never in between. A failure of a discard is shown as [failed]
 * and never crashes; cancellation is always rethrown.
 */
class RideRecoveryViewModel(
    private val tracker: RideRecoveryTracker,
    private val finishFlow: RideFinishFlow,
) : ViewModel() {

    /** Null until the first check has completed. */
    val state: StateFlow<RideRecoveryState?> = tracker.state

    /** The save in progress: idle until the user chooses Save. */
    val finish: StateFlow<RideFinishState> = finishFlow.state

    private val mutableFailed = MutableStateFlow(false)

    /** True after a discard that threw: the dialog tells the user to try again. */
    val failed: StateFlow<Boolean> = mutableFailed.asStateFlow()

    init {
        refresh()
    }

    /** At start and after every recovery action; never between the start of a ride and the start of its GPS session. */
    fun refresh() {
        viewModelScope.launch { guarded { tracker.refresh() } }
    }

    /** Discards the ride offered by the dialog, then reads the situation again. */
    fun discard(rideId: String) {
        viewModelScope.launch {
            mutableFailed.value = false
            guarded { tracker.discard(rideId) }
        }
    }

    /** Save: prepares the summary and the reading proposal; the dialog then shows the review. */
    fun startSave(rideId: String) {
        viewModelScope.launch {
            mutableFailed.value = false
            finishFlow.begin(rideId)
            refreshIfFinished()
        }
    }

    fun save(addReading: Boolean) {
        viewModelScope.launch {
            finishFlow.save(addReading)
            refreshIfFinished()
        }
    }

    /** Discard from the review or from the delete-only offer of the flow. */
    fun discardFromReview() {
        viewModelScope.launch {
            finishFlow.discard()
            refreshIfFinished()
        }
    }

    fun retry() {
        viewModelScope.launch {
            finishFlow.retry()
            refreshIfFinished()
        }
    }

    /** Back to the offer (or closes a final result). Writes nothing. */
    fun leaveReview() {
        finishFlow.leave()
    }

    private suspend fun refreshIfFinished() {
        when (finishFlow.state.value) {
            is RideFinishState.Saved, RideFinishState.Discarded, RideFinishState.NothingLeft ->
                guarded { tracker.refresh() }
            else -> Unit
        }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutableFailed.value = true
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val recover = container.recoverRecordingRide
                RideRecoveryViewModel(
                    tracker = RideRecoveryTracker(
                        inspect = { recover.inspect() },
                        discardRide = { rideId -> recover.discard(rideId) },
                    ),
                    finishFlow = RideFinishFlow.recovery(recover),
                )
            }
        }
    }
}

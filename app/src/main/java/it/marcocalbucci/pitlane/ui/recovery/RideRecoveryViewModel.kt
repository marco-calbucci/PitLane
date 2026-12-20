package it.marcocalbucci.pitlane.ui.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import it.marcocalbucci.pitlane.recovery.RideRecoveryTracker
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * What to offer at start for a ride left in `recording` (7k): Save/Discard, Discard only, or nothing
 * (also while the GPS service is recording right now). One instance for the app, owned by the
 * activity; the check runs when it is created. The screens that show it come in 7l.
 */
class RideRecoveryViewModel(private val tracker: RideRecoveryTracker) : ViewModel() {

    /** Null until the first check has completed. */
    val state: StateFlow<RideRecoveryState?> = tracker.state

    init {
        refresh()
    }

    /** After every recovery action; never between the start of a ride and the start of its GPS session. */
    fun refresh() {
        viewModelScope.launch { tracker.refresh() }
    }

    fun discard(rideId: String) {
        viewModelScope.launch { tracker.discard(rideId) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val recover = container.recoverRecordingRide
                RideRecoveryViewModel(
                    RideRecoveryTracker(
                        inspect = { recover.inspect() },
                        discardRide = { rideId -> recover.discard(rideId) },
                    ),
                )
            }
        }
    }
}

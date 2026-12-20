package it.marcocalbucci.pitlane.ui.rides

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import it.marcocalbucci.pitlane.ride.RideFinishFlow
import it.marcocalbucci.pitlane.ride.RideFinishState
import it.marcocalbucci.pitlane.ride.StartRideFlow
import it.marcocalbucci.pitlane.ride.StartRideOutcome
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the last attempt to start a ride did not start one. */
enum class RideStartMessage {
    PermissionDenied,
    BlockedByRecovery,
    AlreadyRecording,
    MotorcycleNotFound,
    CannotStart,
    Failed,
}

/**
 * What the Giri tab shows besides the end-of-ride flow. [activeRide] is the ride the GPS service is
 * following here; [updateOdometer] is the odometer switch for the NEXT ride and is off by default.
 */
data class RideSessionUiState(
    val activeRide: RecordingRide? = null,
    val updateOdometer: Boolean = false,
    val starting: Boolean = false,
    val message: RideStartMessage? = null,
)

/**
 * Starting and ending a GPS ride from the Giri tab (7l). One instance for the app, owned by the
 * activity, so a ride keeps being followed while the user moves around the app.
 *
 * The controller only knows whether it is recording, not which ride: [activeRide] is set when a ride
 * starts here, and found again with [findRecordingRide] when this ViewModel was created after the
 * ride started (the activity was closed while the foreground service kept recording).
 *
 * Leaving the review without a decision leaves the ride in `recording` with no session: the
 * recovery offers it at the next start, or right away if a new ride is attempted (`AlreadyRecording`).
 */
class RideSessionViewModel(
    private val startFlow: StartRideFlow,
    private val finishFlow: RideFinishFlow,
    private val isRecording: () -> Boolean,
    private val findRecordingRide: suspend () -> RecordingRide?,
    private val refreshRecovery: () -> Unit,
) : ViewModel() {

    private val mutableState = MutableStateFlow(RideSessionUiState())
    val state: StateFlow<RideSessionUiState> = mutableState.asStateFlow()

    /** The end of the ride in progress: idle until the user stops the ride. */
    val finish: StateFlow<RideFinishState> = finishFlow.state

    init {
        sync()
    }

    /** Aligns [state] with the GPS controller. At creation and when the tab comes back to the foreground. */
    fun sync() {
        viewModelScope.launch {
            try {
                if (!isRecording()) {
                    clearActiveRideIfStopped()
                } else if (mutableState.value.activeRide == null) {
                    val ride = findRecordingRide()
                    // The recording may have ended while the ride was being looked up.
                    if (isRecording()) mutableState.update { it.copy(activeRide = ride) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Nothing to show: the next sync tries again.
            }
        }
    }

    fun setUpdateOdometer(enabled: Boolean) {
        mutableState.update { it.copy(updateOdometer = enabled) }
    }

    fun onLocationDenied() {
        mutableState.update { it.copy(message = RideStartMessage.PermissionDenied) }
    }

    fun dismissMessage() {
        mutableState.update { it.copy(message = null) }
    }

    /** Starts a ride for [motorcycleId]. Ignored while another start runs, a ride is in progress, or its end is open. */
    fun start(motorcycleId: String) {
        val before = mutableState.value
        if (before.starting || before.activeRide != null || finishFlow.state.value !is RideFinishState.Idle) return
        if (!mutableState.compareAndSet(before, before.copy(starting = true, message = null))) return
        viewModelScope.launch {
            val outcome = try {
                startFlow(motorcycleId, before.updateOdometer)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                StartRideOutcome.Failed
            }
            when (outcome) {
                is StartRideOutcome.Started ->
                    mutableState.update { it.copy(activeRide = outcome.ride, starting = false) }
                StartRideOutcome.BlockedByRecovery -> finishStart(RideStartMessage.BlockedByRecovery)
                StartRideOutcome.AlreadyRecording -> {
                    finishStart(RideStartMessage.AlreadyRecording)
                    // The start is over: a ride left in `recording` without a session is offered by the recovery;
                    // a ride followed here that this ViewModel did not know is found again.
                    if (isRecording()) sync() else refreshRecovery()
                }
                StartRideOutcome.MotorcycleNotFound -> finishStart(RideStartMessage.MotorcycleNotFound)
                StartRideOutcome.CannotStart -> finishStart(RideStartMessage.CannotStart)
                StartRideOutcome.Failed -> finishStart(RideStartMessage.Failed)
            }
        }
    }

    /** Stops the GPS and prepares the review of the ride in progress. A second tap is ignored by the flow. */
    fun stop() {
        val ride = mutableState.value.activeRide ?: return
        viewModelScope.launch {
            finishFlow.begin(ride.id)
            clearActiveRideIfStopped()
        }
    }

    fun save(addReading: Boolean) {
        viewModelScope.launch { finishFlow.save(addReading) }
    }

    fun discard() {
        viewModelScope.launch { finishFlow.discard() }
    }

    fun retry() {
        viewModelScope.launch {
            finishFlow.retry()
            clearActiveRideIfStopped()
        }
    }

    /** Leaves the review or closes a final result. Writes nothing. */
    fun leave() {
        finishFlow.leave()
    }

    private fun finishStart(message: RideStartMessage) {
        mutableState.update { it.copy(starting = false, message = message) }
    }

    /** Once the GPS session is closed the ride is followed by the review, not by the recording card. */
    private fun clearActiveRideIfStopped() {
        if (!isRecording()) mutableState.update { it.copy(activeRide = null) }
    }

    companion object {
        /**
         * [recoveryState] reads the current recovery state and [refreshRecovery] asks for a new check
         * (both come from the `RideRecoveryViewModel`, owned by the same activity).
         */
        fun factory(
            container: AppContainer,
            recoveryState: () -> RideRecoveryState?,
            refreshRecovery: () -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val controller = container.rideRecordingController
                RideSessionViewModel(
                    startFlow = StartRideFlow(
                        recoveryState = recoveryState,
                        startRecording = { motorcycleId, updateOdometer ->
                            container.startRideRecording(
                                motorcycleId = motorcycleId,
                                updateOdometer = updateOdometer,
                            )
                        },
                        begin = { ride -> controller.begin(ride) },
                        discardRide = { rideId -> container.discardRideRecording(rideId) },
                    ),
                    finishFlow = RideFinishFlow.live(
                        stopAndFlush = { controller.stopAndFlush() },
                        prepareFinish = container.prepareRideFinish,
                        finishRecording = container.finishRideRecording,
                        discardRecording = container.discardRideRecording,
                    ),
                    isRecording = { controller.isRecording },
                    findRecordingRide = { container.findRecordingRide() },
                    refreshRecovery = refreshRecovery,
                )
            }
        }
    }
}

package it.marcocalbucci.pitlane.recovery

import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.usecase.CheckRideRecovery
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideRecording
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import it.marcocalbucci.pitlane.domain.usecase.FinishRideRecording
import it.marcocalbucci.pitlane.domain.usecase.FinishRideResult
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinish
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinishResult
import it.marcocalbucci.pitlane.domain.usecase.RideEnd
import it.marcocalbucci.pitlane.domain.usecase.RideRecovery

sealed interface PrepareRecoverySaveResult {
    /** Everything the end-of-ride screen needs; [prepared] carries the reading proposal (Add / Cancel). */
    data class Ready(val prepared: PrepareRideFinishResult.Ready) : PrepareRecoverySaveResult

    /**
     * Saving is not offered for [rideId] now: nothing to recover, another ride, no points, motorcycle
     * not live, or the GPS service is recording right now. Nothing was read for the proposal.
     */
    data object SaveNotAllowed : PrepareRecoverySaveResult

    /** The situation changed after the check: [reason] is never [PrepareRideFinishResult.Ready]. */
    data class Unavailable(val reason: PrepareRideFinishResult) : PrepareRecoverySaveResult
}

sealed interface ConfirmRecoverySaveResult {
    /** [result] is the outcome of `FinishRideRecording` as it is, `ReadingChanged` included. */
    data class Finished(val result: FinishRideResult) : ConfirmRecoverySaveResult

    /** Same meaning as [PrepareRecoverySaveResult.SaveNotAllowed]; nothing was written. */
    data object SaveNotAllowed : ConfirmRecoverySaveResult
}

/**
 * Recovery of a ride left in `recording` at app start (7j). It wraps the rules of `:domain`
 * ([CheckRideRecovery], [PrepareRideFinish], [FinishRideRecording], [DiscardRideRecording]) and adds
 * the guard of the live GPS session: if [isRecordingHere] is true the ride found is the one being
 * recorded, not a crash, so there is nothing to recover and nothing may be saved or discarded.
 *
 * Offers: moto live and at least 1 point -> Save or Discard; no points, or motorcycle not live ->
 * Discard only. There is no "Resume". Saving always ends the ride at its last point
 * ([RideEnd.AtLastPoint]). No GPS flush is needed: no session is active when saving is allowed.
 *
 * Every action re-runs [inspect] and checks that `rideId` is the ride found, so a stale screen can
 * never act on another ride. Wiring in `AppContainer` and the screens come in 7k–7l.
 */
class RecoverRecordingRide(
    private val checkRecovery: CheckRideRecovery,
    private val prepareFinish: PrepareRideFinish,
    private val finishRecording: FinishRideRecording,
    private val discardRecording: DiscardRideRecording,
    private val isRecordingHere: () -> Boolean,
) {
    /** What to offer now. Writes nothing. */
    suspend fun inspect(): RideRecoveryState {
        if (isRecordingHere()) return RideRecoveryState.NothingToRecover
        return when (val recovery = checkRecovery()) {
            RideRecovery.NothingToRecover -> RideRecoveryState.NothingToRecover
            is RideRecovery.DiscardOnly -> RideRecoveryState.DiscardOnly(recovery.ride, recovery.reason)
            is RideRecovery.SaveOrDiscard ->
                RideRecoveryState.SaveOrDiscard(recovery.ride, recovery.pointCount, recovery.endedAt)
        }
    }

    /** The end-of-ride data and the reading proposal for saving at the last point. Writes nothing. */
    suspend fun prepareSave(rideId: String): PrepareRecoverySaveResult {
        if (!offers(rideId, RideRecoveryAction.Save)) return PrepareRecoverySaveResult.SaveNotAllowed
        return when (val prepared = prepareFinish(rideId, RideEnd.AtLastPoint)) {
            is PrepareRideFinishResult.Ready -> PrepareRecoverySaveResult.Ready(prepared)
            else -> PrepareRecoverySaveResult.Unavailable(prepared)
        }
    }

    /** Saves the ride at its last point; [acceptedReading] is the proposal if the user chose Add, else null. */
    suspend fun confirmSave(rideId: String, acceptedReading: OdometerReading? = null): ConfirmRecoverySaveResult {
        if (!offers(rideId, RideRecoveryAction.Save)) return ConfirmRecoverySaveResult.SaveNotAllowed
        return ConfirmRecoverySaveResult.Finished(
            finishRecording(rideId, RideEnd.AtLastPoint, acceptedReading),
        )
    }

    /** Discards the ride found. [DiscardRideResult.NotRecording] also covers "not the ride to recover". */
    suspend fun discard(rideId: String): DiscardRideResult {
        if (!offers(rideId, RideRecoveryAction.Discard)) return DiscardRideResult.NotRecording
        return discardRecording(rideId)
    }

    private suspend fun offers(rideId: String, action: RideRecoveryAction): Boolean {
        val state = inspect()
        return state.rideId == rideId && action in state.actions
    }
}

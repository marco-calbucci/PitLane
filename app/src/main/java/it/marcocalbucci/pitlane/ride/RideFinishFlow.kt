package it.marcocalbucci.pitlane.ride

import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideRecording
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideResult
import it.marcocalbucci.pitlane.domain.usecase.FinishRideRecording
import it.marcocalbucci.pitlane.domain.usecase.FinishRideResult
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinish
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinishResult
import it.marcocalbucci.pitlane.domain.usecase.RideEnd
import it.marcocalbucci.pitlane.domain.usecase.RideReadingProposal
import it.marcocalbucci.pitlane.gps.StopRecordingResult
import it.marcocalbucci.pitlane.recovery.ConfirmRecoverySaveResult
import it.marcocalbucci.pitlane.recovery.PrepareRecoverySaveResult
import it.marcocalbucci.pitlane.recovery.RecoverRecordingRide
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The step the flow is working on, or was working on when it failed. */
enum class FinishPhase { Stopping, Preparing, Saving, Discarding }

/** Why the screen shows the review again after the user already confirmed once. */
enum class FinishNotice {
    /** The proposed odometer reading changed before the write: look at the new one and confirm again. */
    ReadingChanged,

    /** The database refused the write because the situation changed: everything was prepared again. */
    SituationChanged,
}

/** Why the ride can only be deleted. */
enum class FinishDiscardOnly { NoPoints, MotorcycleNotAlive, EndedBeforeStart }

sealed interface RideFinishState {
    /** Nothing is ending. */
    data object Idle : RideFinishState

    /** The flow is busy: further requests are ignored until it leaves this state. */
    data class Working(val rideId: String, val phase: FinishPhase) : RideFinishState

    /**
     * Summary and reading proposal to confirm. [lostPoints] is the number of waiting points that
     * could not be written when the GPS stopped (0 if none): the ride is saved with the stored ones.
     */
    data class Review(
        val rideId: String,
        val ready: PrepareRideFinishResult.Ready,
        val lostPoints: Int,
        val notice: FinishNotice?,
    ) : RideFinishState

    /** The ride cannot be saved: the only choice is to delete it. */
    data class DiscardOnly(val rideId: String, val cause: FinishDiscardOnly, val lostPoints: Int) : RideFinishState

    /** An operation threw: [retry] runs it again (saving retries by preparing again, never by confirming blindly). */
    data class Failed(val rideId: String, val phase: FinishPhase, val lostPoints: Int) : RideFinishState

    data class Saved(val ride: SavedRide) : RideFinishState

    data object Discarded : RideFinishState

    /** The ride is no longer in `recording` (deleted or saved elsewhere): there is nothing left to do. */
    data object NothingLeft : RideFinishState
}

/**
 * The end of a ride, shared by the two ways of ending it (7l). Pure Kotlin: the use cases come in as
 * lambdas, built by [live] and [recovery].
 *
 * - Live: `stopAndFlush` -> prepare -> finish. [stopAndFlush] is non-null.
 * - Recovery of a ride left in `recording`: prepare -> confirm at the last point. [stopAndFlush] is
 *   null: no GPS session is active, so there is nothing to stop or write.
 *
 * Rules:
 * - A second [begin] while the flow is not idle is ignored (double tap on Stop).
 * - A failed flush ([StopRecordingResult.FlushFailed]) goes on with the stored points; the number
 *   of lost points stays in the state so the screen can warn.
 * - With no points, a motorcycle that is not live, or an end before the start, only [discard] is offered.
 * - The reading proposal is never accepted on its own: [save] says whether to add it, and a
 *   `ReadingChanged` goes back to the review with the new proposal and a notice.
 * - `Rejected` prepares again and goes back to the review with a notice; the user confirms again.
 * - [leave] writes nothing: a ride not decided stays in `recording` with no session, and the
 *   recovery offers it at the next start.
 *
 * [CancellationException] is always rethrown (the state goes back to idle); any other exception ends
 * in [RideFinishState.Failed].
 */
class RideFinishFlow(
    private val stopAndFlush: (suspend () -> StopRecordingResult)?,
    private val prepare: suspend (rideId: String) -> PrepareRideFinishResult,
    private val finish: suspend (rideId: String, acceptedReading: OdometerReading?) -> FinishRideResult,
    private val discardRide: suspend (rideId: String) -> DiscardRideResult,
) {
    private val mutableState = MutableStateFlow<RideFinishState>(RideFinishState.Idle)
    val state: StateFlow<RideFinishState> = mutableState.asStateFlow()

    /** Starts ending [rideId]: stops the GPS first when live, then prepares the review. Ignored unless idle. */
    suspend fun begin(rideId: String) {
        val first = if (stopAndFlush != null) FinishPhase.Stopping else FinishPhase.Preparing
        if (!mutableState.compareAndSet(RideFinishState.Idle, RideFinishState.Working(rideId, first))) return
        runBegin(rideId, lostPoints = 0, stopFirst = stopAndFlush != null)
    }

    /**
     * Saves the ride. [addReading] true adds the proposed odometer reading (only if the review has
     * one); false saves without it. Ignored unless a review is showing.
     */
    suspend fun save(addReading: Boolean) {
        val review = mutableState.value as? RideFinishState.Review ?: return
        if (!mutableState.compareAndSet(review, RideFinishState.Working(review.rideId, FinishPhase.Saving))) return
        val accepted = if (addReading) {
            (review.ready.proposal as? RideReadingProposal.Proposed)?.reading
        } else {
            null
        }
        try {
            when (val result = finish(review.rideId, accepted)) {
                is FinishRideResult.Saved -> mutableState.value = RideFinishState.Saved(result.ride)
                FinishRideResult.NotRecording -> mutableState.value = RideFinishState.NothingLeft
                FinishRideResult.MotorcycleNotFound -> mutableState.value =
                    RideFinishState.DiscardOnly(review.rideId, FinishDiscardOnly.MotorcycleNotAlive, review.lostPoints)
                FinishRideResult.NoPoints -> mutableState.value =
                    RideFinishState.DiscardOnly(review.rideId, FinishDiscardOnly.NoPoints, review.lostPoints)
                FinishRideResult.EndedBeforeStart -> mutableState.value =
                    RideFinishState.DiscardOnly(review.rideId, FinishDiscardOnly.EndedBeforeStart, review.lostPoints)
                // Nothing was written: show the new proposal and wait for a new, explicit choice.
                is FinishRideResult.ReadingChanged -> mutableState.value = RideFinishState.Review(
                    rideId = review.rideId,
                    ready = review.ready.copy(proposal = result.proposal),
                    lostPoints = review.lostPoints,
                    notice = FinishNotice.ReadingChanged,
                )
                FinishRideResult.Rejected -> applyPrepared(
                    review.rideId,
                    prepare(review.rideId),
                    review.lostPoints,
                    FinishNotice.SituationChanged,
                )
            }
        } catch (cancelled: CancellationException) {
            mutableState.value = RideFinishState.Idle
            throw cancelled
        } catch (error: Exception) {
            mutableState.value = RideFinishState.Failed(review.rideId, FinishPhase.Saving, review.lostPoints)
        }
    }

    /** Deletes the ride. Allowed from the review and from the delete-only state; ignored otherwise. */
    suspend fun discard() {
        val current = mutableState.value
        val (rideId, lostPoints) = when (current) {
            is RideFinishState.Review -> current.rideId to current.lostPoints
            is RideFinishState.DiscardOnly -> current.rideId to current.lostPoints
            else -> return
        }
        if (!mutableState.compareAndSet(current, RideFinishState.Working(rideId, FinishPhase.Discarding))) return
        runDiscard(rideId, lostPoints)
    }

    /** Runs again the step that threw. Ignored unless the state is [RideFinishState.Failed]. */
    suspend fun retry() {
        val failed = mutableState.value as? RideFinishState.Failed ?: return
        if (!mutableState.compareAndSet(failed, RideFinishState.Working(failed.rideId, failed.phase))) return
        when (failed.phase) {
            FinishPhase.Stopping -> runBegin(failed.rideId, failed.lostPoints, stopFirst = true)
            // After a failed save the ride may or may not have been written: prepare tells which.
            FinishPhase.Preparing, FinishPhase.Saving -> runBegin(failed.rideId, failed.lostPoints, stopFirst = false)
            FinishPhase.Discarding -> runDiscard(failed.rideId, failed.lostPoints)
        }
    }

    /**
     * Leaves the screen: from a review, a delete-only offer, a failure or a final result back to idle.
     * Writes nothing. Ignored while the flow is working.
     */
    fun leave() {
        when (mutableState.value) {
            RideFinishState.Idle, is RideFinishState.Working -> Unit
            else -> mutableState.value = RideFinishState.Idle
        }
    }

    private suspend fun runBegin(rideId: String, lostPoints: Int, stopFirst: Boolean) {
        var lost = lostPoints
        var phase = if (stopFirst) FinishPhase.Stopping else FinishPhase.Preparing
        try {
            if (stopFirst) {
                val stop = checkNotNull(stopAndFlush) { "no GPS session to stop in recovery mode" }
                when (val stopped = stop()) {
                    is StopRecordingResult.FlushFailed -> lost = stopped.lostPoints
                    // Already stopped (a retry, or the session ended by itself): go on with the stored points.
                    is StopRecordingResult.Stopped, StopRecordingResult.NotRecording -> Unit
                }
                phase = FinishPhase.Preparing
                mutableState.value = RideFinishState.Working(rideId, phase)
            }
            applyPrepared(rideId, prepare(rideId), lost, notice = null)
        } catch (cancelled: CancellationException) {
            mutableState.value = RideFinishState.Idle
            throw cancelled
        } catch (error: Exception) {
            mutableState.value = RideFinishState.Failed(rideId, phase, lost)
        }
    }

    private suspend fun runDiscard(rideId: String, lostPoints: Int) {
        try {
            mutableState.value = when (discardRide(rideId)) {
                DiscardRideResult.Discarded -> RideFinishState.Discarded
                DiscardRideResult.NotRecording -> RideFinishState.NothingLeft
            }
        } catch (cancelled: CancellationException) {
            mutableState.value = RideFinishState.Idle
            throw cancelled
        } catch (error: Exception) {
            mutableState.value = RideFinishState.Failed(rideId, FinishPhase.Discarding, lostPoints)
        }
    }

    private fun applyPrepared(
        rideId: String,
        prepared: PrepareRideFinishResult,
        lostPoints: Int,
        notice: FinishNotice?,
    ) {
        mutableState.value = when (prepared) {
            is PrepareRideFinishResult.Ready -> RideFinishState.Review(rideId, prepared, lostPoints, notice)
            PrepareRideFinishResult.NotRecording -> RideFinishState.NothingLeft
            PrepareRideFinishResult.MotorcycleNotFound ->
                RideFinishState.DiscardOnly(rideId, FinishDiscardOnly.MotorcycleNotAlive, lostPoints)
            PrepareRideFinishResult.NoPoints ->
                RideFinishState.DiscardOnly(rideId, FinishDiscardOnly.NoPoints, lostPoints)
            PrepareRideFinishResult.EndedBeforeStart ->
                RideFinishState.DiscardOnly(rideId, FinishDiscardOnly.EndedBeforeStart, lostPoints)
        }
    }

    companion object {
        /**
         * Live end of a ride: [stopAndFlush] is `RideRecordingController.stopAndFlush`. The end is
         * the moment of the confirmation ([RideEnd.Now]).
         */
        fun live(
            stopAndFlush: suspend () -> StopRecordingResult,
            prepareFinish: PrepareRideFinish,
            finishRecording: FinishRideRecording,
            discardRecording: DiscardRideRecording,
        ): RideFinishFlow = RideFinishFlow(
            stopAndFlush = stopAndFlush,
            prepare = { rideId -> prepareFinish(rideId, RideEnd.Now) },
            finish = { rideId, accepted -> finishRecording(rideId, RideEnd.Now, accepted) },
            discardRide = { rideId -> discardRecording(rideId) },
        )

        /** Recovery of a ride left in `recording`: ends it at its last point, with no GPS to stop. */
        fun recovery(recover: RecoverRecordingRide): RideFinishFlow = RideFinishFlow(
            stopAndFlush = null,
            prepare = { rideId ->
                when (val prepared = recover.prepareSave(rideId)) {
                    is PrepareRecoverySaveResult.Ready -> prepared.prepared
                    // Saving is not offered now (nothing to recover, another ride, GPS recording here).
                    PrepareRecoverySaveResult.SaveNotAllowed -> PrepareRideFinishResult.NotRecording
                    is PrepareRecoverySaveResult.Unavailable -> prepared.reason
                }
            },
            finish = { rideId, accepted ->
                when (val confirmed = recover.confirmSave(rideId, accepted)) {
                    is ConfirmRecoverySaveResult.Finished -> confirmed.result
                    ConfirmRecoverySaveResult.SaveNotAllowed -> FinishRideResult.NotRecording
                }
            },
            discardRide = { rideId -> recover.discard(rideId) },
        )
    }
}

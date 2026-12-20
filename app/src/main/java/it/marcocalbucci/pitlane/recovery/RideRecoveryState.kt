package it.marcocalbucci.pitlane.recovery

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.usecase.DiscardOnlyReason
import java.time.Instant

/** What the user can choose for a ride left in `recording`. There is deliberately no "Resume". */
enum class RideRecoveryAction { Save, Discard }

/**
 * What the app offers at start for a ride left in `recording` (crash, dead battery, process killed).
 * [actions] is derived from the case, so it can never disagree with it: saving is offered only when
 * the motorcycle is live and the ride has at least one point.
 */
sealed interface RideRecoveryState {
    val actions: Set<RideRecoveryAction>

    /** The id of the ride found, or null if there is nothing to recover. */
    val rideId: String?

    /** No ride left behind, or the ride found is the one being recorded right now by the GPS service. */
    data object NothingToRecover : RideRecoveryState {
        override val actions: Set<RideRecoveryAction> = emptySet()
        override val rideId: String? = null
    }

    /** The only offer is "Delete": the motorcycle is not live, or the ride has no points. */
    data class DiscardOnly(val ride: RecordingRide, val reason: DiscardOnlyReason) : RideRecoveryState {
        override val actions: Set<RideRecoveryAction> get() = setOf(RideRecoveryAction.Discard)
        override val rideId: String get() = ride.id
    }

    /** "Save" or "Delete". [endedAt] is the proposed end: `startedAt` plus the `tMs` of the last point. */
    data class SaveOrDiscard(val ride: RecordingRide, val pointCount: Int, val endedAt: Instant) : RideRecoveryState {
        override val actions: Set<RideRecoveryAction>
            get() = setOf(RideRecoveryAction.Save, RideRecoveryAction.Discard)
        override val rideId: String get() = ride.id
    }
}

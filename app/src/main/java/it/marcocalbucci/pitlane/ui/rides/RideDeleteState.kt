package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.usecase.DeleteFavoriteRouteResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteRideFolderResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteRideResult
import java.io.Serializable

// Pure logic of the delete panel of a ride folder, a favorite and a saved ride (7m): no Android dependencies.

enum class RideDeleteKind { Folder, Favorite, Ride }

/**
 * What the delete panel works on, captured at opening and kept across rotation. [name] is the name
 * of the folder or favorite (unused for a ride). [readingKept] tells that the ride had created an
 * odometer reading, which deleting the ride does not undo (confirmed decision D5).
 */
data class RideDeleteRequest(
    val token: String,
    val kind: RideDeleteKind,
    val targetId: String,
    val name: String = "",
    val readingKept: Boolean = false,
) : Serializable

enum class RideDeleteError(val canRetry: Boolean) {
    Gone(canRetry = false),
    SystemFolder(canRetry = false),

    /** The favorite is used by the ride being recorded (decision D2). */
    InUseByRecording(canRetry = false),
    Rejected(canRetry = true),
    Unexpected(canRetry = true),
}

sealed interface RideDeleteState {
    data object Confirm : RideDeleteState

    data object Deleting : RideDeleteState

    data object Done : RideDeleteState

    /** A folder with live saved rides, or with the ride in progress: it can only be closed. */
    data class NotEmpty(val savedRides: Int, val recording: Boolean) : RideDeleteState

    data class Failed(val error: RideDeleteError) : RideDeleteState

    /** False when the panel can only be closed. */
    val canConfirm: Boolean
        get() = this == Confirm || (this is Failed && error.canRetry)

    /** Nothing left to confirm: only "Chiudi". */
    val closeOnly: Boolean
        get() = this is NotEmpty || (this is Failed && !error.canRetry)
}

/** A null [result] is an unexpected failure. */
fun folderDeleteStateOf(result: DeleteRideFolderResult?): RideDeleteState = when (result) {
    null -> RideDeleteState.Failed(RideDeleteError.Unexpected)
    DeleteRideFolderResult.Deleted -> RideDeleteState.Done
    DeleteRideFolderResult.RideFolderNotFound -> RideDeleteState.Failed(RideDeleteError.Gone)
    DeleteRideFolderResult.NotAllowed -> RideDeleteState.Failed(RideDeleteError.SystemFolder)
    is DeleteRideFolderResult.NotEmpty -> RideDeleteState.NotEmpty(result.savedRides, result.recording)
    DeleteRideFolderResult.Rejected -> RideDeleteState.Failed(RideDeleteError.Rejected)
}

/** A null [result] is an unexpected failure. */
fun favoriteDeleteStateOf(result: DeleteFavoriteRouteResult?): RideDeleteState = when (result) {
    null -> RideDeleteState.Failed(RideDeleteError.Unexpected)
    DeleteFavoriteRouteResult.Deleted -> RideDeleteState.Done
    DeleteFavoriteRouteResult.FavoriteRouteNotFound -> RideDeleteState.Failed(RideDeleteError.Gone)
    DeleteFavoriteRouteResult.InUseByRecording -> RideDeleteState.Failed(RideDeleteError.InUseByRecording)
    DeleteFavoriteRouteResult.Rejected -> RideDeleteState.Failed(RideDeleteError.Rejected)
}

/** A null [result] is an unexpected failure. */
fun rideDeleteStateOf(result: DeleteRideResult?): RideDeleteState = when (result) {
    null -> RideDeleteState.Failed(RideDeleteError.Unexpected)
    is DeleteRideResult.Deleted -> RideDeleteState.Done
    DeleteRideResult.RideNotFound -> RideDeleteState.Failed(RideDeleteError.Gone)
    DeleteRideResult.Rejected -> RideDeleteState.Failed(RideDeleteError.Rejected)
}

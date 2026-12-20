package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.rules.RideNotes
import it.marcocalbucci.pitlane.domain.usecase.ChangeSavedRideResult
import java.io.Serializable
import java.util.Locale

// Pure logic of the changes to a saved ride (notes, folder, favorite) made from the detail (7m):
// no Android dependencies.

/** Why a change to a saved ride was not written. A [blocking] error leaves nothing to retry. */
enum class RideChangeError(val blocking: Boolean) {
    /** The ride no longer exists (deleted meanwhile). */
    RideGone(blocking = true),

    /** The chosen folder or favorite is no longer available: choose another one. */
    TargetGone(blocking = false),
    Rejected(blocking = false),
    Unexpected(blocking = false),
}

/** Null when the change has been written (an unchanged value answers `Saved` too). */
fun changeErrorOf(result: ChangeSavedRideResult): RideChangeError? = when (result) {
    is ChangeSavedRideResult.Saved -> null
    ChangeSavedRideResult.RideNotFound -> RideChangeError.RideGone
    ChangeSavedRideResult.RideFolderNotFound -> RideChangeError.TargetGone
    ChangeSavedRideResult.FavoriteRouteNotFound -> RideChangeError.TargetGone
    ChangeSavedRideResult.Rejected -> RideChangeError.Rejected
}

// --- Notes ---

/** The notes panel: [initial] is what the ride has now. There is no length limit on the notes. */
data class RideNotesState(
    val initial: String,
    val text: String = initial,
    val saving: Boolean = false,
    val done: Boolean = false,
    val error: RideChangeError? = null,
) {
    /** Only when the normalized text differs from the normalized current notes. */
    val canSave: Boolean
        get() = !saving && !done && error?.blocking != true &&
            RideNotes.normalize(text) != RideNotes.normalize(initial)

    fun withText(value: String): RideNotesState = copy(text = value, error = error?.takeIf { it.blocking })

    fun started(): RideNotesState = copy(saving = true, error = null)

    /** A null [failure] means the notes have been written. */
    fun finished(failure: RideChangeError?): RideNotesState =
        copy(saving = false, done = failure == null, error = failure)
}

// --- Folder and favorite choice ---

enum class RideChoiceKind { Folder, Favorite }

/** What the choice panel works on, captured at opening and kept across rotation. */
data class RideChoiceRequest(
    val token: String,
    val kind: RideChoiceKind,
    val rideId: String,
) : Serializable

/** One row of the choice panel. [id] null is "Nessun preferito". */
data class RideChoiceOption(val id: String?, val label: String, val selected: Boolean)

/** Folders of the motorcycle (system one first, then by name), the current one marked. */
fun rideFolderOptions(folders: List<RideFolder>, currentFolderId: String): List<RideChoiceOption> =
    folders.sortedWith(RideFolder.Order).map { RideChoiceOption(it.id, it.name, it.id == currentFolderId) }

/** "Nessun preferito" first, then the favorites by name ignoring case, the current one marked. */
fun rideFavoriteOptions(
    favorites: List<FavoriteRoute>,
    currentFavoriteId: String?,
    noneLabel: String,
): List<RideChoiceOption> =
    listOf(RideChoiceOption(id = null, label = noneLabel, selected = currentFavoriteId == null)) +
        favorites
            .sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id }))
            .map { RideChoiceOption(it.id, it.name, it.id == currentFavoriteId) }

data class RideChoiceState(
    val saving: Boolean = false,
    val done: Boolean = false,
    val error: RideChangeError? = null,
) {
    val canChoose: Boolean get() = !saving && !done && error?.blocking != true

    fun started(): RideChoiceState = copy(saving = true, error = null)

    /** A null [failure] means the choice has been written. */
    fun finished(failure: RideChangeError?): RideChoiceState =
        copy(saving = false, done = failure == null, error = failure)
}

package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteError
import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteValidator
import it.marcocalbucci.pitlane.domain.rules.RideFolderError
import it.marcocalbucci.pitlane.domain.rules.RideFolderValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.usecase.CreateFavoriteFromRideResult
import it.marcocalbucci.pitlane.domain.usecase.RenameFavoriteRouteResult
import it.marcocalbucci.pitlane.domain.usecase.SaveRideFolderResult
import java.io.Serializable

// Pure logic of the name panel of ride folders and favorites (7m): no Android dependencies.

enum class RideNameKind { NewFolder, RenameFolder, NewFavorite, RenameFavorite }

/**
 * What the name panel works on, captured at opening and kept across rotation. [targetId] is the
 * motorcycle id for [RideNameKind.NewFolder], the folder id for [RideNameKind.RenameFolder], the
 * ride id for [RideNameKind.NewFavorite] and the favorite id for [RideNameKind.RenameFavorite].
 * [token] is new at every opening.
 */
data class RideNameRequest(
    val token: String,
    val kind: RideNameKind,
    val targetId: String,
    val initialName: String,
) : Serializable

/** Maximum length of the trimmed name, taken from the domain validators. */
fun RideNameKind.maxLength(): Int = when (this) {
    RideNameKind.NewFolder, RideNameKind.RenameFolder -> RideFolderValidator.NAME_MAX_LENGTH
    RideNameKind.NewFavorite, RideNameKind.RenameFavorite -> FavoriteRouteValidator.NAME_MAX_LENGTH
}

/** A [blocking] error cannot be solved by changing the name: "Salva" stays off. */
enum class RideNameError(val blocking: Boolean = false) {
    Empty,
    TooLong,
    MotorcycleGone(blocking = true),
    TargetGone(blocking = true),
    Rejected,
    Unexpected,
}

/** Checks the name before writing (trim first, then the limit), with the validators of `:domain`. */
fun validateRideName(kind: RideNameKind, name: String): RideNameError? = when (kind) {
    RideNameKind.NewFolder, RideNameKind.RenameFolder ->
        when (val result = RideFolderValidator.validate(name)) {
            is Validation.Invalid ->
                if (RideFolderError.NameTooLong in result.errors) RideNameError.TooLong else RideNameError.Empty
            is Validation.Valid -> null
        }
    RideNameKind.NewFavorite, RideNameKind.RenameFavorite ->
        when (val result = FavoriteRouteValidator.validate(name)) {
            is Validation.Invalid ->
                if (FavoriteRouteError.NameTooLong in result.errors) RideNameError.TooLong else RideNameError.Empty
            is Validation.Valid -> null
        }
}

/** Null when the folder has been saved. */
fun folderSaveError(result: SaveRideFolderResult): RideNameError? = when (result) {
    is SaveRideFolderResult.Saved -> null
    is SaveRideFolderResult.Invalid ->
        if (RideFolderError.NameTooLong in result.errors) RideNameError.TooLong else RideNameError.Empty
    SaveRideFolderResult.MotorcycleNotFound -> RideNameError.MotorcycleGone
    SaveRideFolderResult.RideFolderNotFound -> RideNameError.TargetGone
    SaveRideFolderResult.Rejected -> RideNameError.Rejected
}

/** Null when the favorite has been renamed. */
fun renameFavoriteError(result: RenameFavoriteRouteResult): RideNameError? = when (result) {
    is RenameFavoriteRouteResult.Renamed -> null
    is RenameFavoriteRouteResult.Invalid ->
        if (FavoriteRouteError.NameTooLong in result.errors) RideNameError.TooLong else RideNameError.Empty
    RenameFavoriteRouteResult.FavoriteRouteNotFound -> RideNameError.TargetGone
    RenameFavoriteRouteResult.Rejected -> RideNameError.Rejected
}

/** Null when the favorite has been created from the ride. */
fun createFavoriteError(result: CreateFavoriteFromRideResult): RideNameError? = when (result) {
    is CreateFavoriteFromRideResult.Created -> null
    is CreateFavoriteFromRideResult.Invalid ->
        if (FavoriteRouteError.NameTooLong in result.errors) RideNameError.TooLong else RideNameError.Empty
    CreateFavoriteFromRideResult.RideNotFound -> RideNameError.TargetGone
    CreateFavoriteFromRideResult.Rejected -> RideNameError.Rejected
}

data class RideNameState(
    val name: String,
    val error: RideNameError? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    val canSave: Boolean get() = !saving && !done && error?.blocking != true

    /** Typing clears the error unless it cannot be solved by a new name. */
    fun withName(value: String): RideNameState = copy(name = value, error = error?.takeIf { it.blocking })

    fun started(): RideNameState = copy(saving = true, error = null)

    /** A null [failure] means the name has been saved. */
    fun finished(failure: RideNameError?): RideNameState =
        copy(saving = false, done = failure == null, error = failure)
}

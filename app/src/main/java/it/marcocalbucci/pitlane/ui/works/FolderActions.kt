package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.rules.FolderError
import it.marcocalbucci.pitlane.domain.usecase.DeleteFolderResult
import it.marcocalbucci.pitlane.domain.usecase.SaveFolderResult
import java.io.Serializable

// Pure logic of "Nuova cartella", "Rinomina" and "Elimina": no Android dependencies.

/** A folder can be created in the root (null) and in every folder but the system one. */
fun canCreateIn(current: Folder?): Boolean = current?.isSystem != true

/** What "+" offers in the shown folder. */
enum class AddAction {
    /** The root takes folders only: "+" creates one at once. */
    NewFolder,

    /** A valid folder: "Nuovo lavoro" or "Nuova cartella". */
    WorkOrFolder,

    /** The system root: nothing, no "+". */
    None,
}

/** [current] is null in the root. */
fun addActionOf(current: Folder?): AddAction = when {
    !canCreateIn(current) -> AddAction.None
    current == null -> AddAction.NewFolder
    else -> AddAction.WorkOrFolder
}

/** Rename, move and delete exist for every folder but the system one. */
fun canModify(folder: Folder): Boolean = !folder.isSystem

/**
 * What the name panel works on, captured at opening and kept across rotation. A null [folderId]
 * creates a folder inside [parentId]. [token] is new at every opening.
 */
data class FolderNameRequest(
    val token: String,
    val motorcycleId: String,
    val parentId: String?,
    val folderId: String?,
    val initialName: String,
) : Serializable {
    val isRename: Boolean get() = folderId != null
}

/** What the delete panel works on, captured like [FolderNameRequest]. */
data class FolderDeletion(
    val token: String,
    val motorcycleId: String,
    val folderId: String,
    val parentId: String?,
    val name: String,
) : Serializable

/** A [blocking] error cannot be solved by changing the name: "Salva" stays off. */
enum class FolderNameError(val blocking: Boolean = false) {
    Empty,
    TooLong,
    InvalidParent(blocking = true),
    MotorcycleGone(blocking = true),
    FolderGone(blocking = true),
    SystemFolder(blocking = true),
    Rejected,
    Unexpected,
}

/** Null when the folder has been saved. */
fun saveErrorOf(result: SaveFolderResult): FolderNameError? = when (result) {
    is SaveFolderResult.Saved -> null
    is SaveFolderResult.Invalid ->
        if (FolderError.NameTooLong in result.errors) FolderNameError.TooLong else FolderNameError.Empty
    is SaveFolderResult.InvalidParent -> FolderNameError.InvalidParent
    SaveFolderResult.MotorcycleNotFound -> FolderNameError.MotorcycleGone
    SaveFolderResult.FolderNotFound -> FolderNameError.FolderGone
    SaveFolderResult.NotAllowed -> FolderNameError.SystemFolder
    SaveFolderResult.Rejected -> FolderNameError.Rejected
}

data class FolderNameState(
    val name: String,
    val error: FolderNameError? = null,
    val saving: Boolean = false,
    val done: Boolean = false,
) {
    val canSave: Boolean get() = !saving && !done && error?.blocking != true

    fun withName(value: String): FolderNameState =
        copy(name = value, error = error?.takeIf { it.blocking })

    fun started(): FolderNameState = copy(saving = true, error = null)

    /** A null [result] is an unexpected failure. */
    fun finished(result: SaveFolderResult?): FolderNameState {
        val failure = if (result == null) FolderNameError.Unexpected else saveErrorOf(result)
        return copy(saving = false, done = failure == null, error = failure)
    }
}

enum class FolderDeleteError(val canRetry: Boolean) {
    FolderGone(canRetry = false),
    SystemFolder(canRetry = false),
    Rejected(canRetry = true),
    Unexpected(canRetry = true),
}

sealed interface FolderDeleteState {
    data object Confirm : FolderDeleteState

    data object Deleting : FolderDeleteState

    data object Done : FolderDeleteState

    /** Archived works are counted too. */
    data class NotEmpty(val subfolders: Int, val works: Int) : FolderDeleteState

    data class Failed(val error: FolderDeleteError) : FolderDeleteState

    /** False when the panel can only be closed. */
    val canConfirm: Boolean
        get() = this == Confirm || (this is Failed && error.canRetry)
}

/** A null [result] is an unexpected failure. */
fun deleteStateOf(result: DeleteFolderResult?): FolderDeleteState = when (result) {
    null -> FolderDeleteState.Failed(FolderDeleteError.Unexpected)
    DeleteFolderResult.Deleted -> FolderDeleteState.Done
    is DeleteFolderResult.NotEmpty -> FolderDeleteState.NotEmpty(result.subfolders, result.works)
    DeleteFolderResult.FolderNotFound -> FolderDeleteState.Failed(FolderDeleteError.FolderGone)
    DeleteFolderResult.NotAllowed -> FolderDeleteState.Failed(FolderDeleteError.SystemFolder)
    DeleteFolderResult.Rejected -> FolderDeleteState.Failed(FolderDeleteError.Rejected)
}

/**
 * The folder to show after [deletion]: the parent only if the explorer is still on the deleted
 * folder of the same motorcycle, otherwise it stays where it is.
 */
fun folderAfterDelete(
    shownMotorcycleId: String?,
    shownFolderId: String?,
    deletion: FolderDeletion,
): String? =
    if (shownMotorcycleId == deletion.motorcycleId && shownFolderId == deletion.folderId) {
        deletion.parentId
    } else {
        shownFolderId
    }

/**
 * The folder to show when [goneFolderId] disappears: its parent if it was being deleted from here,
 * otherwise the root.
 */
fun fallbackFolderId(goneFolderId: String?, expected: FolderDeletion?): String? =
    expected?.takeIf { it.folderId == goneFolderId }?.parentId

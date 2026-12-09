package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderRules
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface MoveFolderResult {
    data object Moved : MoveFolderResult

    data object FolderNotFound : MoveFolderResult

    /** The system folder cannot be moved. */
    data object NotAllowed : MoveFolderResult

    data class InvalidDestination(val reason: DestinationError) : MoveFolderResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : MoveFolderResult
}

/** Moves a folder under another one (never the system one) or to the root (null [parentId]). */
class MoveFolder(
    private val folders: FolderRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(folderId: String, parentId: String?): MoveFolderResult {
        val folder = folders.find(folderId) ?: return MoveFolderResult.FolderNotFound
        if (folder.isSystem) return MoveFolderResult.NotAllowed
        if (parentId == folder.parentId) return MoveFolderResult.Moved
        if (parentId != null) {
            FolderRules.destinationError(folder.motorcycleId, folders.find(parentId))?.let {
                return MoveFolderResult.InvalidDestination(it)
            }
            if (FolderTree(folders.listAll(folder.motorcycleId)).createsCycle(folderId, parentId)) {
                return MoveFolderResult.InvalidDestination(DestinationError.Cycle)
            }
        }
        return if (folders.move(folderId, parentId, time.now())) MoveFolderResult.Moved else MoveFolderResult.Rejected
    }
}

sealed interface DeleteFolderResult {
    data object Deleted : DeleteFolderResult

    data object FolderNotFound : DeleteFolderResult

    /** The system folder cannot be deleted. */
    data object NotAllowed : DeleteFolderResult

    /** Live subfolders and live works (archived ones included) found inside. */
    data class NotEmpty(val subfolders: Int, val works: Int) : DeleteFolderResult

    /** The database refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : DeleteFolderResult
}

/** Logically deletes an empty folder. A single folder at a time. */
class DeleteFolder(
    private val folders: FolderRepository,
    private val works: WorkRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(folderId: String): DeleteFolderResult {
        val folder = folders.find(folderId) ?: return DeleteFolderResult.FolderNotFound
        if (folder.isSystem) return DeleteFolderResult.NotAllowed
        val subfolders = folders.listAll(folder.motorcycleId).count { it.parentId == folderId }
        val workCount = works.countLiveInFolder(folderId)
        if (subfolders > 0 || workCount > 0) return DeleteFolderResult.NotEmpty(subfolders, workCount)
        return if (folders.softDeleteIfEmpty(folderId, time.now())) {
            DeleteFolderResult.Deleted
        } else {
            DeleteFolderResult.Rejected
        }
    }
}

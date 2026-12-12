package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * What the explorer shows for one folder. [folder] is null for the root, which has no works.
 * [path] goes from the root to [folder] (empty for the root). Folders come in [Folder.Order],
 * works from the newest, archived ones excluded.
 */
data class FolderContent(
    val folder: Folder?,
    val path: List<Folder>,
    val subfolders: List<Folder>,
    val works: List<Work>,
)

class ObserveFolderContent(
    private val folders: FolderRepository,
    private val works: WorkRepository,
) {
    /** Emits null when the folder does not exist (or is deleted, or belongs to another motorcycle). */
    operator fun invoke(motorcycleId: String, folderId: String?): Flow<FolderContent?> {
        val worksFlow = if (folderId == null) flowOf(emptyList<Work>()) else works.observeByFolder(folderId)
        return combine(folders.observeAll(motorcycleId), worksFlow) { all, inFolder ->
            val tree = FolderTree(all)
            val folder = folderId?.let { tree.find(it) }
            if (folderId != null && folder == null) {
                null
            } else {
                FolderContent(
                    folder = folder,
                    path = folderId?.let { tree.path(it) }.orEmpty(),
                    subfolders = tree.children(folderId),
                    works = inFolder.sortedWith(Work.NewestFirst),
                )
            }
        }
    }
}

/**
 * The whole folder tree of one motorcycle, system folder included: the caller decides which
 * folders are valid destinations. An unknown motorcycle gives an empty tree.
 */
class ObserveFolderTree(private val folders: FolderRepository) {
    operator fun invoke(motorcycleId: String): Flow<FolderTree> =
        folders.observeAll(motorcycleId).map { FolderTree(it) }
}

/** [path] goes from the root to the folder that holds the work. */
data class WorkDetail(
    val entry: WorkWithAttributes,
    val path: List<Folder>,
)

class ObserveWorkDetail(
    private val folders: FolderRepository,
    private val works: WorkRepository,
) {
    /** Emits null when the work does not exist (or is deleted, or belongs to another motorcycle). */
    operator fun invoke(motorcycleId: String, workId: String): Flow<WorkDetail?> =
        combine(works.observeDetail(workId), folders.observeAll(motorcycleId)) { entry, all ->
            if (entry == null || entry.work.motorcycleId != motorcycleId) {
                null
            } else {
                WorkDetail(entry, FolderTree(all).path(entry.work.folderId))
            }
        }
}

/** Archived works, the last archived first. */
class ObserveArchivedWorks(private val works: WorkRepository) {
    operator fun invoke(motorcycleId: String): Flow<List<Work>> =
        works.observeArchived(motorcycleId).map { it.sortedWith(Work.LastArchivedFirst) }
}

/** Works still to do or in progress, not archived, the newest first (the "in sospeso" of the home). */
class ObservePendingWorks(private val works: WorkRepository) {
    operator fun invoke(motorcycleId: String): Flow<List<Work>> =
        works.observePending(motorcycleId).map { it.sortedWith(Work.NewestFirst) }
}

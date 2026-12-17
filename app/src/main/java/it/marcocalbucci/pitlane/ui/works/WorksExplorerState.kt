package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.usecase.FolderContent
import it.marcocalbucci.pitlane.ui.components.BadgeStatus

/** One level of the breadcrumb. The root has a null [folderId] and [name]: the screen names it. */
data class Crumb(val folderId: String?, val name: String?)

/** What the explorer shows: one folder of the motorcycle [motorcycleId]. */
data class WorksExplorerState(
    val motorcycleId: String,
    /** From the root to the current folder, both included: never empty. */
    val crumbs: List<Crumb>,
    val folders: List<Folder>,
    val works: List<Work>,
    /** Null in the root. */
    val currentFolder: Folder?,
) {
    val folderId: String? get() = crumbs.last().folderId
    val canCreateHere: Boolean get() = canCreateIn(currentFolder)
    val addAction: AddAction get() = addActionOf(currentFolder)
    val canModifyCurrent: Boolean get() = currentFolder?.let(::canModify) == true
    val canGoUp: Boolean get() = crumbs.size > 1

    /** The folder one level up; null is the root (also when already there). */
    val parentId: String? get() = crumbs.getOrNull(crumbs.lastIndex - 1)?.folderId

    val isEmpty: Boolean get() = folders.isEmpty() && works.isEmpty()
}

/** The order of folders and works is the one of the use case. */
fun explorerStateOf(motorcycleId: String, content: FolderContent): WorksExplorerState =
    WorksExplorerState(
        motorcycleId = motorcycleId,
        crumbs = breadcrumbOf(content.path),
        folders = content.subfolders,
        works = content.works,
        currentFolder = content.folder,
    )

/** [path] goes from the root to the current folder, the root itself excluded. */
fun breadcrumbOf(path: List<Folder>): List<Crumb> =
    listOf(Crumb(folderId = null, name = null)) + path.map { Crumb(folderId = it.id, name = it.name) }

/** The saved folder is kept only for the same motorcycle: after a change, back to the root. */
fun keptFolderId(
    savedMotorcycleId: String?,
    savedFolderId: String?,
    activeMotorcycleId: String?,
): String? = savedFolderId.takeIf { savedMotorcycleId == activeMotorcycleId }

/** The entries of the menu ⋮ of the top bar of "Lavori". */
enum class WorksMenuItem { Archive, Rename, Move, Delete }

/**
 * "Archivio" is always there; the folder actions only for a folder that can be modified, so not in
 * the root nor in the system folder. [currentFolder] is null in the root.
 */
fun worksMenuItemsOf(currentFolder: Folder?): List<WorksMenuItem> =
    if (currentFolder != null && canModify(currentFolder)) {
        listOf(WorksMenuItem.Archive, WorksMenuItem.Rename, WorksMenuItem.Move, WorksMenuItem.Delete)
    } else {
        listOf(WorksMenuItem.Archive)
    }

fun WorkStatus.toBadge(): BadgeStatus = when (this) {
    WorkStatus.Todo -> BadgeStatus.WorkTodo
    WorkStatus.InProgress -> BadgeStatus.WorkInProgress
    WorkStatus.Done -> BadgeStatus.WorkDone
}

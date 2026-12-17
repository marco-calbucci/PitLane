package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.FolderTree

// Pure logic of the archive screen: no Android dependencies.

/** Separator of the folder names in a path, the same as in the work detail. */
const val PATH_SEPARATOR = " › "

/** One row of the archive. [path] goes from the first folder to the one that holds the work (root excluded). */
data class ArchivedWorkItem(
    val id: String,
    val title: String,
    val status: WorkStatus,
    val path: List<String>,
) {
    /** Null when the folder is unknown: the row then shows no path. */
    val pathLabel: String? get() = path.takeIf { it.isNotEmpty() }?.joinToString(PATH_SEPARATOR)
}

sealed interface ArchiveState {
    /** Initial value, before the first emission. */
    data object Loading : ArchiveState

    data object Empty : ArchiveState

    data class Content(val items: List<ArchivedWorkItem>) : ArchiveState
}

/** The order of [works] is the one of the use case (last archived first) and is kept. */
fun archiveStateOf(works: List<Work>, tree: FolderTree): ArchiveState =
    if (works.isEmpty()) {
        ArchiveState.Empty
    } else {
        ArchiveState.Content(
            works.map { work ->
                ArchivedWorkItem(
                    id = work.id,
                    title = work.title,
                    status = work.status,
                    path = tree.path(work.folderId).map { it.name },
                )
            },
        )
    }

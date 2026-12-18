package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkSearchFilter
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.rules.WorkSearchRules

// Pure logic of the works search screen: no Android dependencies. Matching and normalization of
// the text are in `:domain` (WorkSearchRules); here only the form and what the screen shows.

/**
 * What the person typed and chose. A null [folderId] is every folder, an empty [statuses] is every
 * status; the conditions are combined in AND by the domain.
 */
data class SearchForm(
    val query: String = "",
    val folderId: String? = null,
    val statuses: Set<WorkStatus> = emptySet(),
) {
    fun toFilter(): WorkSearchFilter = WorkSearchFilter(query = query, folderId = folderId, statuses = statuses)

    /** False when there is no text, no folder and no status: nothing is searched and nothing is read. */
    val isActive: Boolean get() = !WorkSearchRules.isEmpty(toFilter())

    fun toggleStatus(status: WorkStatus): SearchForm =
        copy(statuses = if (status in statuses) statuses - status else statuses + status)

    /** A chosen folder that is no longer in [tree] is dropped; the text and the statuses stay. */
    fun withTree(tree: FolderTree): SearchForm =
        if (folderId != null && tree.find(folderId) == null) copy(folderId = null) else this
}

/** One row of the results. [path] goes from the first folder to the one that holds the work (root excluded). */
data class SearchResultItem(
    val id: String,
    val title: String,
    val status: WorkStatus,
    val archived: Boolean,
    val path: List<String>,
) {
    /** Null when the folder is unknown: the row then shows no path. */
    val pathLabel: String? get() = path.takeIf { it.isNotEmpty() }?.joinToString(PATH_SEPARATOR)
}

sealed interface SearchState {
    /** No condition is set: only the "Cerca" invitation is shown. */
    data object Idle : SearchState

    data object NoResults : SearchState

    data class Results(val items: List<SearchResultItem>) : SearchState

    /** The data could not be read. */
    data object Failed : SearchState
}

/** The order of [works] is the one of the use case (newest first) and is kept. */
fun searchResultsOf(works: List<Work>, tree: FolderTree): SearchState =
    if (works.isEmpty()) {
        SearchState.NoResults
    } else {
        SearchState.Results(
            works.map { work ->
                SearchResultItem(
                    id = work.id,
                    title = work.title,
                    status = work.status,
                    archived = work.archived,
                    path = tree.path(work.folderId).map { it.name },
                )
            },
        )
    }

/**
 * The rows of the folder filter: "every folder" (null id and name, the panel names it), then the
 * whole tree in the order of the folders. The system folder is a normal choice here: filtering by
 * it includes its subfolders.
 */
fun searchFolderOptions(tree: FolderTree): List<FolderDestination> {
    val rows = mutableListOf(
        FolderDestination(folderId = null, name = null, depth = 0, kind = DestinationKind.Selectable),
    )
    val visited = hashSetOf<String>()

    fun walk(parentId: String?, depth: Int) {
        tree.children(parentId).forEach { child ->
            if (!visited.add(child.id)) return@forEach
            rows.add(
                FolderDestination(
                    folderId = child.id,
                    name = child.name,
                    depth = depth,
                    kind = DestinationKind.Selectable,
                ),
            )
            walk(child.id, depth + 1)
        }
    }
    walk(parentId = null, depth = 1)
    return rows
}

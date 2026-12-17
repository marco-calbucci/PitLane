package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkSearchFilter
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.WorkSearchRepository
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.rules.WorkSearchRules

/**
 * Searches the works of one motorcycle, archived ones included, the newest first. A filter with no
 * text, no folder and no status gives an empty list and reads nothing. The caller computes the
 * folder path of each result from the folder tree.
 */
class SearchWorks(
    private val search: WorkSearchRepository,
    private val folders: FolderRepository,
) {
    suspend operator fun invoke(motorcycleId: String, filter: WorkSearchFilter): List<Work> {
        if (WorkSearchRules.isEmpty(filter)) return emptyList()
        val tree = FolderTree(folders.listAll(motorcycleId))
        return WorkSearchRules.search(search.listSearchable(motorcycleId), filter, tree)
    }
}

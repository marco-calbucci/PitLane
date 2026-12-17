package it.marcocalbucci.pitlane.domain.fakes

import it.marcocalbucci.pitlane.domain.model.SearchableWork
import it.marcocalbucci.pitlane.domain.repository.WorkSearchRepository

/** In-memory search data. [reads] counts the calls of [listSearchable]. */
class FakeWorkSearchRepository(
    private val initial: List<SearchableWork> = emptyList(),
) : WorkSearchRepository {
    var reads = 0
        private set

    override suspend fun listSearchable(motorcycleId: String): List<SearchableWork> {
        reads += 1
        return initial.filter { it.work.motorcycleId == motorcycleId }
    }
}

package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.SearchableWork

/**
 * Read port for the works search. The text is matched in Kotlin by the domain, so the
 * implementation only loads data (6h-5): no SQL `LIKE`.
 */
interface WorkSearchRepository {
    /**
     * Every live work of the motorcycle, archived ones included, each with its live attributes,
     * checklist items, disassembly sections and steps. Children are ordered by `position, id`.
     * Works of other motorcycles are never returned.
     */
    suspend fun listSearchable(motorcycleId: String): List<SearchableWork>
}

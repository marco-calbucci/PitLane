package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.SearchableWork
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.repository.WorkSearchRepository
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [WorkSearchRepository]. Read only: it writes nothing and no text
 * is matched in SQL (no `LIKE`), the domain filters what is returned here.
 *
 * Four queries by motorcycle (works, attributes, checklist items, sections with their steps) run
 * inside one transaction, so the result is a consistent snapshot, and are grouped by work in
 * Kotlin: no query per work. Only live rows are read. Archived works are included, deleted works
 * are not, and neither are their children. The children come ordered by `position, id`, as the
 * queries return them, and the works newest first (`created_at DESC, id DESC`).
 */
class SqlDelightWorkSearchRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : WorkSearchRepository {

    override suspend fun listSearchable(motorcycleId: String): List<SearchableWork> = withContext(ioContext) {
        database.transactionWithResult {
            val works = database.workQueries
                .selectSearchableByMotorcycle(motorcycleId, ::toWork)
                .executeAsList()
            val attributes = database.workAttributeQueries
                .selectLiveByMotorcycle(motorcycleId, ::toAttribute)
                .executeAsList()
                .groupBy { it.workId }
            val checklist = database.workChecklistItemQueries
                .selectLiveByMotorcycle(motorcycleId, ::toChecklistItem)
                .executeAsList()
                .groupBy { it.workId }
            val sectionRows = database.disassemblySectionQueries
                .selectLiveWithStepsByMotorcycle(motorcycleId, ::toSectionRow)
                .executeAsList()
                .groupBy { it.section.workId }

            works.map { work ->
                SearchableWork(
                    work = work,
                    attributes = attributes[work.id].orEmpty(),
                    checklist = checklist[work.id].orEmpty(),
                    sections = toSectionsWithSteps(sectionRows[work.id].orEmpty()),
                )
            }
        }
    }
}

/** The rows of one work come ordered by section and step, so grouping keeps both orders. */
private fun toSectionsWithSteps(rows: List<SectionRow>): List<SectionWithSteps> =
    rows.groupBy({ it.section }, { it.step })
        .map { (section, steps) -> SectionWithSteps(section, steps.filterNotNull()) }

package it.marcocalbucci.pitlane.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.repository.DisassemblyRepository
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight implementation of [DisassemblyRepository]. Only live rows are returned.
 *
 * Every write that returns a Boolean is one `transactionWithResult` that repeats its checks and
 * returns `false`, writing nothing, if they no longer hold. A write that would change nothing
 * (same title and notes, same order) returns `true` without writing, so `updated_at` stays. An
 * SQL exception rolls everything back and is rethrown.
 *
 * `insertSection` and `insertStep` ignore the `position` of their argument: the new row goes at
 * the end, at the number of live siblings counted inside the transaction. Deleting a section or a
 * step sets `deleted_at` and `updated_at` on it and on everything below it (steps, attachments of
 * the steps), then compacts the remaining siblings: `updated_at` changes only on the rows whose
 * position changes. Files of deleted attachments stay on disk until the purge.
 */
class SqlDelightDisassemblyRepository(
    private val database: PitlaneDatabase,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : DisassemblyRepository {
    private val sections = database.disassemblySectionQueries
    private val steps = database.disassemblyStepQueries
    private val attachments = database.attachmentQueries

    /** One joined query, so the flow is notified by changes to sections and to steps. */
    override fun observeByWork(workId: String): Flow<List<SectionWithSteps>> =
        sections.selectLiveWithSteps(workId, ::toSectionRow).asFlow().mapToList(ioContext).map { assemble(it) }

    override suspend fun findSection(id: String): DisassemblySection? = withContext(ioContext) {
        sections.selectLiveById(id, ::toSection).executeAsOneOrNull()
    }

    override suspend fun findStep(id: String): DisassemblyStep? = withContext(ioContext) {
        steps.selectLiveById(id, ::toStep).executeAsOneOrNull()
    }

    override suspend fun listSections(workId: String): List<DisassemblySection> = withContext(ioContext) {
        sections.selectByWork(workId, ::toSection).executeAsList()
    }

    override suspend fun listSteps(sectionId: String): List<DisassemblyStep> = withContext(ioContext) {
        steps.selectBySection(sectionId, ::toStep).executeAsList()
    }

    override suspend fun insertSection(section: DisassemblySection, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (database.workQueries.countLiveById(section.workId).executeAsOne() == 0L) {
                return@transactionWithResult false
            }
            val position = sections.countLiveByWork(section.workId).executeAsOne()
            sections.insert(section.id, section.workId, section.title, position, timestamp, timestamp, null)
            true
        }
    }

    override suspend fun renameSection(id: String, title: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val section = sections.selectLiveById(id, ::toSection).executeAsOneOrNull()
                ?: return@transactionWithResult false
            if (section.title != title) sections.rename(title, timestamp, id)
            true
        }
    }

    override suspend fun softDeleteSection(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val section = sections.selectLiveById(id, ::toSection).executeAsOneOrNull()
                ?: return@transactionWithResult false
            attachments.softDeleteByStepsOfSection(timestamp, id)
            steps.softDeleteBySection(timestamp, id)
            sections.softDelete(timestamp, id)
            compactPositions(sectionPositions(section.workId)) { movedId, position ->
                sections.updatePosition(position.toLong(), timestamp, movedId)
            }
            true
        }
    }

    override suspend fun reorderSections(workId: String, orderedIds: List<String>, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                if (database.workQueries.countLiveById(workId).executeAsOne() == 0L) {
                    return@transactionWithResult false
                }
                applyOrder(sectionPositions(workId), orderedIds) { movedId, position ->
                    sections.updatePosition(position.toLong(), timestamp, movedId)
                }
            }
        }

    override suspend fun insertStep(step: DisassemblyStep, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            if (sections.countLiveWithLiveWork(step.sectionId).executeAsOne() == 0L) {
                return@transactionWithResult false
            }
            val position = steps.countLiveBySection(step.sectionId).executeAsOne()
            steps.insert(step.id, step.sectionId, step.title, step.notes, position, timestamp, timestamp, null)
            true
        }
    }

    override suspend fun updateStep(id: String, title: String, notes: String?, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                val step = steps.selectLiveById(id, ::toStep).executeAsOneOrNull()
                    ?: return@transactionWithResult false
                if (step.title != title || step.notes != notes) steps.updateFields(title, notes, timestamp, id)
                true
            }
        }

    override suspend fun softDeleteStep(id: String, now: Instant): Boolean = withContext(ioContext) {
        val timestamp = IsoTimestamps.format(now)
        database.transactionWithResult {
            val step = steps.selectLiveById(id, ::toStep).executeAsOneOrNull()
                ?: return@transactionWithResult false
            attachments.softDeleteByStep(timestamp, id)
            steps.softDelete(timestamp, id)
            compactPositions(stepPositions(step.sectionId)) { movedId, position ->
                steps.updatePosition(position.toLong(), timestamp, movedId)
            }
            true
        }
    }

    override suspend fun reorderSteps(sectionId: String, orderedIds: List<String>, now: Instant): Boolean =
        withContext(ioContext) {
            val timestamp = IsoTimestamps.format(now)
            database.transactionWithResult {
                // La sezione e il suo lavoro devono essere vivi, come in insertStep.
                if (sections.countLiveWithLiveWork(sectionId).executeAsOne() == 0L) {
                    return@transactionWithResult false
                }
                applyOrder(stepPositions(sectionId), orderedIds) { movedId, position ->
                    steps.updatePosition(position.toLong(), timestamp, movedId)
                }
            }
        }

    private fun sectionPositions(workId: String): List<PositionedId> =
        sections.selectByWork(workId, ::toSection).executeAsList().map { PositionedId(it.id, it.position) }

    private fun stepPositions(sectionId: String): List<PositionedId> =
        steps.selectBySection(sectionId, ::toStep).executeAsList().map { PositionedId(it.id, it.position) }
}

/** A section with one of its steps, or alone if it has none. */
internal data class SectionRow(val section: DisassemblySection, val step: DisassemblyStep?)

/** The rows come ordered by section and step, so grouping keeps both orders. */
private fun assemble(rows: List<SectionRow>): List<SectionWithSteps> =
    rows.groupBy({ it.section }, { it.step })
        .map { (section, steps) -> SectionWithSteps(section, steps.filterNotNull()) }

@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toSection(
    id: String,
    workId: String,
    title: String,
    position: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): DisassemblySection = DisassemblySection(id, workId, title, position.toInt())

@Suppress("LongParameterList", "UNUSED_PARAMETER")
private fun toStep(
    id: String,
    sectionId: String,
    title: String,
    notes: String?,
    position: Long,
    createdAt: String,
    updatedAt: String,
    deletedAt: String?,
): DisassemblyStep = DisassemblyStep(id, sectionId, title, notes, position.toInt())

@Suppress("LongParameterList")
internal fun toSectionRow(
    id: String,
    workId: String,
    title: String,
    sectionPosition: Long,
    stepId: String?,
    stepTitle: String?,
    stepNotes: String?,
    stepPosition: Long?,
): SectionRow {
    val step = if (stepId != null && stepTitle != null && stepPosition != null) {
        DisassemblyStep(stepId, id, stepTitle, stepNotes, stepPosition.toInt())
    } else {
        null
    }
    return SectionRow(DisassemblySection(id, workId, title, sectionPosition.toInt()), step)
}

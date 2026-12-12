package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for disassembly sections and steps. Only live rows are returned, ordered by
 * `position, id`. No method reads or writes the status of the work.
 *
 * Contract for the implementation (6b-2): every write that returns a Boolean repeats its checks
 * inside the transaction and returns false, writing nothing, if they no longer hold. Positions stay
 * contiguous `0..n` (sections per work, steps per section). When a deletion or a reorder renumbers
 * siblings, `updated_at` is set to `now` only on the rows that are moved (and on the deleted rows):
 * the rows that keep their position keep their `updated_at`.
 */
interface DisassemblyRepository {
    fun observeByWork(workId: String): Flow<List<SectionWithSteps>>

    suspend fun findSection(id: String): DisassemblySection?

    suspend fun findStep(id: String): DisassemblyStep?

    suspend fun listSections(workId: String): List<DisassemblySection>

    suspend fun listSteps(sectionId: String): List<DisassemblyStep>

    /** False if the work is no longer live. */
    suspend fun insertSection(section: DisassemblySection, now: Instant): Boolean

    /** False if the section no longer exists. */
    suspend fun renameSection(id: String, title: String, now: Instant): Boolean

    /**
     * Logical deletion of the section, its steps and the attachments of those steps, in one
     * transaction; the remaining sections of the work get positions `0..n`.
     */
    suspend fun softDeleteSection(id: String, now: Instant): Boolean

    /** Same rules as [ChecklistRepository.reorder], for the sections of a work. */
    suspend fun reorderSections(workId: String, orderedIds: List<String>, now: Instant): Boolean

    /** False if the section is no longer live. */
    suspend fun insertStep(step: DisassemblyStep, now: Instant): Boolean

    /** False if the step no longer exists. */
    suspend fun updateStep(id: String, title: String, notes: String?, now: Instant): Boolean

    /**
     * Logical deletion of the step and its attachments, in one transaction; the remaining steps of
     * the section get positions `0..n`.
     */
    suspend fun softDeleteStep(id: String, now: Instant): Boolean

    /** Same rules as [ChecklistRepository.reorder], for the steps of a section. */
    suspend fun reorderSteps(sectionId: String, orderedIds: List<String>, now: Instant): Boolean
}

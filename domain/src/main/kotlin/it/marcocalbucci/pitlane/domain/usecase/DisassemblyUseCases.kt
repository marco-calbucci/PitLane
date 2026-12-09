package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.model.StepInput
import it.marcocalbucci.pitlane.domain.repository.DisassemblyRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.rules.DisassemblyError
import it.marcocalbucci.pitlane.domain.rules.DisassemblyValidator
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import it.marcocalbucci.pitlane.domain.rules.Reorder
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import kotlinx.coroutines.flow.Flow

/**
 * Results of the disassembly use cases. They work on any live work, done or archived ones
 * included, and never touch the status of the work.
 */
sealed interface DisassemblyResult {
    data class SectionSaved(val section: DisassemblySection) : DisassemblyResult

    data class StepSaved(val step: DisassemblyStep) : DisassemblyResult

    data object Changed : DisassemblyResult

    data class Invalid(val errors: List<DisassemblyError>) : DisassemblyResult

    data object WorkNotFound : DisassemblyResult

    data object SectionNotFound : DisassemblyResult

    data object StepNotFound : DisassemblyResult

    /** The repository refused the write because the situation changed meanwhile; nothing was written. */
    data object Rejected : DisassemblyResult
}

class ObserveDisassembly(private val disassembly: DisassemblyRepository) {
    operator fun invoke(workId: String): Flow<List<SectionWithSteps>> = disassembly.observeByWork(workId)
}

/** Adds a section at the end of the disassembly of a work. */
class AddSection(
    private val works: WorkRepository,
    private val disassembly: DisassemblyRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(workId: String, title: String): DisassemblyResult {
        works.find(workId) ?: return DisassemblyResult.WorkNotFound
        val value = when (val result = DisassemblyValidator.validateSectionTitle(title)) {
            is Validation.Invalid -> return DisassemblyResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val section = DisassemblySection(
            id = ids.newId(),
            workId = workId,
            title = value,
            position = disassembly.listSections(workId).size,
        )
        return if (disassembly.insertSection(section, time.now())) {
            DisassemblyResult.SectionSaved(section)
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Renames a section. The same title (after trimming) writes nothing. */
class RenameSection(
    private val disassembly: DisassemblyRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(sectionId: String, title: String): DisassemblyResult {
        val section = disassembly.findSection(sectionId) ?: return DisassemblyResult.SectionNotFound
        val value = when (val result = DisassemblyValidator.validateSectionTitle(title)) {
            is Validation.Invalid -> return DisassemblyResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (value == section.title) return DisassemblyResult.SectionSaved(section)
        return if (disassembly.renameSection(sectionId, value, time.now())) {
            DisassemblyResult.SectionSaved(section.copy(title = value))
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Deletes a section with its steps and their attachments. */
class DeleteSection(
    private val disassembly: DisassemblyRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(sectionId: String): DisassemblyResult {
        disassembly.findSection(sectionId) ?: return DisassemblyResult.SectionNotFound
        return if (disassembly.softDeleteSection(sectionId, time.now())) {
            DisassemblyResult.Changed
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Moves a section one place up or down within its work; at the edges it writes nothing. */
class MoveSection(
    private val disassembly: DisassemblyRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(sectionId: String, direction: MoveDirection): DisassemblyResult {
        val section = disassembly.findSection(sectionId) ?: return DisassemblyResult.SectionNotFound
        val sections = disassembly.listSections(section.workId)
        val index = sections.indexOfFirst { it.id == sectionId }
        if (index < 0) return DisassemblyResult.SectionNotFound
        val moved = Reorder.move(sections, index, direction) ?: return DisassemblyResult.Changed
        return if (disassembly.reorderSections(section.workId, moved.map { it.id }, time.now())) {
            DisassemblyResult.Changed
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Adds a step at the end of a section. */
class AddStep(
    private val disassembly: DisassemblyRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(sectionId: String, input: StepInput): DisassemblyResult {
        disassembly.findSection(sectionId) ?: return DisassemblyResult.SectionNotFound
        val values = when (val result = DisassemblyValidator.validateStep(input)) {
            is Validation.Invalid -> return DisassemblyResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val step = DisassemblyStep(
            id = ids.newId(),
            sectionId = sectionId,
            title = values.title,
            notes = values.notes,
            position = disassembly.listSteps(sectionId).size,
        )
        return if (disassembly.insertStep(step, time.now())) {
            DisassemblyResult.StepSaved(step)
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Changes title and notes of a step. The same values (after trimming) write nothing. */
class UpdateStep(
    private val disassembly: DisassemblyRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(stepId: String, input: StepInput): DisassemblyResult {
        val step = disassembly.findStep(stepId) ?: return DisassemblyResult.StepNotFound
        val values = when (val result = DisassemblyValidator.validateStep(input)) {
            is Validation.Invalid -> return DisassemblyResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        if (values.title == step.title && values.notes == step.notes) return DisassemblyResult.StepSaved(step)
        return if (disassembly.updateStep(stepId, values.title, values.notes, time.now())) {
            DisassemblyResult.StepSaved(step.copy(title = values.title, notes = values.notes))
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Deletes a step with its attachments. */
class DeleteStep(
    private val disassembly: DisassemblyRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(stepId: String): DisassemblyResult {
        disassembly.findStep(stepId) ?: return DisassemblyResult.StepNotFound
        return if (disassembly.softDeleteStep(stepId, time.now())) {
            DisassemblyResult.Changed
        } else {
            DisassemblyResult.Rejected
        }
    }
}

/** Moves a step one place up or down within its section; at the edges it writes nothing. */
class MoveStep(
    private val disassembly: DisassemblyRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(stepId: String, direction: MoveDirection): DisassemblyResult {
        val step = disassembly.findStep(stepId) ?: return DisassemblyResult.StepNotFound
        val steps = disassembly.listSteps(step.sectionId)
        val index = steps.indexOfFirst { it.id == stepId }
        if (index < 0) return DisassemblyResult.StepNotFound
        val moved = Reorder.move(steps, index, direction) ?: return DisassemblyResult.Changed
        return if (disassembly.reorderSteps(step.sectionId, moved.map { it.id }, time.now())) {
            DisassemblyResult.Changed
        } else {
            DisassemblyResult.Rejected
        }
    }
}

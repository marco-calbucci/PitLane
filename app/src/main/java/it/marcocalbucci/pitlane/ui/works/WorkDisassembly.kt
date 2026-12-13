package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult

// Pure logic of the work disassembly: no Android dependencies.

/** [number] and the arrows are relative to the section of the step. */
data class StepRow(
    val id: String,
    val number: Int,
    val title: String,
    val notes: String?,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

data class SectionRow(
    val id: String,
    val title: String,
    val steps: List<StepRow>,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
) {
    /** "Riordina passi" / "Fine" exists only from two steps on. */
    val canReorderSteps: Boolean get() = steps.size >= 2
}

/**
 * [sections] is null until the first emission. Sections and steps keep the order of the domain.
 * Only one reorder mode at a time: the sections ([reordering]) or the steps of one section
 * ([reorderingSectionId]).
 */
data class WorkDisassemblyState(
    val sections: List<SectionWithSteps>? = null,
    val reordering: Boolean = false,
    val reorderingSectionId: String? = null,
    val deleteId: String? = null,
    val deleteStepId: String? = null,
    val failed: Boolean = false,
    val loadFailed: Boolean = false,
) {
    val isEmpty: Boolean get() = sections?.isEmpty() == true

    /** "Riordina" / "Fine" exists only from two sections on. */
    val canReorder: Boolean get() = (sections?.size ?: 0) >= 2

    val rows: List<SectionRow>
        get() {
            val list = sections.orEmpty()
            return list.mapIndexed { index, item ->
                SectionRow(
                    id = item.section.id,
                    title = item.section.title,
                    steps = item.steps.mapIndexed { stepIndex, step ->
                        StepRow(
                            id = step.id,
                            number = stepIndex + 1,
                            title = step.title,
                            notes = step.notes,
                            canMoveUp = stepIndex > 0,
                            canMoveDown = stepIndex < item.steps.lastIndex,
                        )
                    },
                    canMoveUp = index > 0,
                    canMoveDown = index < list.lastIndex,
                )
            }
        }

    /** The section waiting for the confirmation of its deletion, with its current steps. */
    val deleteTarget: SectionRow? get() = rows.firstOrNull { it.id == deleteId }

    /** The step waiting for the confirmation of its deletion. */
    val deleteStepTarget: StepRow?
        get() = rows.asSequence().flatMap { it.steps.asSequence() }.firstOrNull { it.id == deleteStepId }

    fun withSections(value: List<SectionWithSteps>): WorkDisassemblyState = copy(
        sections = value,
        loadFailed = false,
        reordering = reordering && value.size >= 2,
        reorderingSectionId = reorderingSectionId?.takeIf { id ->
            value.any { it.section.id == id && it.steps.size >= 2 }
        },
        deleteId = deleteId?.takeIf { id -> value.any { it.section.id == id } },
        deleteStepId = deleteStepId?.takeIf { id ->
            value.any { item -> item.steps.any { it.id == id } }
        },
    )

    fun loadFailure(): WorkDisassemblyState =
        copy(loadFailed = true, reordering = false, reorderingSectionId = null)

    fun toggleReordering(): WorkDisassemblyState {
        val next = !reordering && canReorder
        return copy(reordering = next, reorderingSectionId = if (next) null else reorderingSectionId)
    }

    fun toggleStepReordering(sectionId: String): WorkDisassemblyState = when {
        reorderingSectionId == sectionId -> copy(reorderingSectionId = null)
        rows.any { it.id == sectionId && it.canReorderSteps } ->
            copy(reorderingSectionId = sectionId, reordering = false)
        else -> this
    }

    fun askDelete(id: String): WorkDisassemblyState =
        copy(deleteId = id, deleteStepId = null, failed = false)

    fun dismissDelete(): WorkDisassemblyState = copy(deleteId = null)

    fun askDeleteStep(id: String): WorkDisassemblyState =
        copy(deleteStepId = id, deleteId = null, failed = false)

    fun dismissDeleteStep(): WorkDisassemblyState = copy(deleteStepId = null)

    /** A new action of the user: the old error goes away. */
    fun actionStarted(): WorkDisassemblyState = copy(failed = false)

    /** End of a move or of a deletion. */
    fun actionFinished(result: DisassemblyResult?): WorkDisassemblyState =
        copy(failed = failed || isDisassemblyFailure(result))
}

/**
 * A null [result] is an unexpected failure. A missing section, step or work is silent: the observed
 * list updates itself.
 */
fun isDisassemblyFailure(result: DisassemblyResult?): Boolean = when (result) {
    is DisassemblyResult.SectionSaved,
    is DisassemblyResult.StepSaved,
    DisassemblyResult.Changed,
    DisassemblyResult.WorkNotFound,
    DisassemblyResult.SectionNotFound,
    DisassemblyResult.StepNotFound,
    -> false

    DisassemblyResult.Rejected, is DisassemblyResult.Invalid, null -> true
}

/** The disassembly stops only while the work is being deleted: its status does not matter. */
fun disassemblyEnabled(deletion: WorkDeletion): Boolean = !deletion.isBusy

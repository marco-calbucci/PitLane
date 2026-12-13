package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.usecase.DisassemblyResult

// Pure logic of the work disassembly: no Android dependencies.

/** [number] restarts from 1 in every section. */
data class StepRow(
    val id: String,
    val number: Int,
    val title: String,
    val notes: String?,
)

data class SectionRow(
    val id: String,
    val title: String,
    val steps: List<StepRow>,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

/** [sections] is null until the first emission. Sections and steps keep the order of the domain. */
data class WorkDisassemblyState(
    val sections: List<SectionWithSteps>? = null,
    val reordering: Boolean = false,
    val deleteId: String? = null,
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
                        StepRow(step.id, stepIndex + 1, step.title, step.notes)
                    },
                    canMoveUp = index > 0,
                    canMoveDown = index < list.lastIndex,
                )
            }
        }

    /** The section waiting for the confirmation of its deletion, with its current steps. */
    val deleteTarget: SectionRow? get() = rows.firstOrNull { it.id == deleteId }

    fun withSections(value: List<SectionWithSteps>): WorkDisassemblyState = copy(
        sections = value,
        loadFailed = false,
        reordering = reordering && value.size >= 2,
        deleteId = deleteId?.takeIf { id -> value.any { it.section.id == id } },
    )

    fun loadFailure(): WorkDisassemblyState = copy(loadFailed = true, reordering = false)

    fun toggleReordering(): WorkDisassemblyState = copy(reordering = !reordering && canReorder)

    fun askDelete(id: String): WorkDisassemblyState = copy(deleteId = id, failed = false)

    fun dismissDelete(): WorkDisassemblyState = copy(deleteId = null)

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

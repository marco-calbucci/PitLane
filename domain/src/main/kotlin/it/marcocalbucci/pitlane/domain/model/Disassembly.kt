package it.marcocalbucci.pitlane.domain.model

/** A live disassembly section of a work. [position] is sequential from 0 within the work. */
data class DisassemblySection(
    val id: String,
    val workId: String,
    val title: String,
    val position: Int,
) {
    init {
        require(title.isNotBlank()) { "title is blank" }
        require(position >= 0)
    }
}

/**
 * A live disassembly step. It has no "done" flag (schema `1.db`). Work and motorcycle are reached
 * through the section. [position] is sequential from 0 within the section.
 */
data class DisassemblyStep(
    val id: String,
    val sectionId: String,
    val title: String,
    val notes: String?,
    val position: Int,
) {
    init {
        require(title.isNotBlank()) { "title is blank" }
        require(position >= 0)
    }
}

/** A section with its live steps ordered by position. */
data class SectionWithSteps(
    val section: DisassemblySection,
    val steps: List<DisassemblyStep>,
)

/** Data of the step form. Not validated. */
data class StepInput(
    val title: String,
    val notes: String? = null,
)

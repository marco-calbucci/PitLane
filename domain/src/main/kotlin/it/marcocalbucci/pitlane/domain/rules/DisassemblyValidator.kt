package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.StepInput

enum class DisassemblyError { TitleEmpty, TitleTooLong }

object DisassemblyValidator {
    const val TITLE_MAX_LENGTH = 80

    /** Trims the title of a section and checks it. */
    fun validateSectionTitle(title: String): Validation<String, DisassemblyError> {
        val trimmed = title.trim()
        val error = titleError(trimmed)
        return if (error == null) Validation.Valid(trimmed) else Validation.Invalid(listOf(error))
    }

    /** Trims title and notes (blank notes = null) and checks the title. Notes have no limit. */
    fun validateStep(input: StepInput): Validation<StepInput, DisassemblyError> {
        val normalized = StepInput(
            title = input.title.trim(),
            notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
        )
        val error = titleError(normalized.title)
        return if (error == null) Validation.Valid(normalized) else Validation.Invalid(listOf(error))
    }

    private fun titleError(title: String): DisassemblyError? = when {
        title.isEmpty() -> DisassemblyError.TitleEmpty
        title.length > TITLE_MAX_LENGTH -> DisassemblyError.TitleTooLong
        else -> null
    }
}

package it.marcocalbucci.pitlane.domain.rules

enum class ChecklistError { TextEmpty, TextTooLong }

object ChecklistValidator {
    const val TEXT_MAX_LENGTH = 200

    /** Trims the text and checks it. */
    fun validate(text: String): Validation<String, ChecklistError> {
        val trimmed = text.trim()
        return when {
            trimmed.isEmpty() -> Validation.Invalid(listOf(ChecklistError.TextEmpty))
            trimmed.length > TEXT_MAX_LENGTH -> Validation.Invalid(listOf(ChecklistError.TextTooLong))
            else -> Validation.Valid(trimmed)
        }
    }
}

package it.marcocalbucci.pitlane.domain.rules

enum class FolderError { NameEmpty, NameTooLong }

object FolderValidator {
    const val NAME_MAX_LENGTH = 80

    /** Returns the trimmed name. Duplicate names are allowed. */
    fun validate(name: String): Validation<String, FolderError> {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> Validation.Invalid(listOf(FolderError.NameEmpty))
            trimmed.length > NAME_MAX_LENGTH -> Validation.Invalid(listOf(FolderError.NameTooLong))
            else -> Validation.Valid(trimmed)
        }
    }
}

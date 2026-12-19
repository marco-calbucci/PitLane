package it.marcocalbucci.pitlane.domain.rules

enum class RideFolderError { NameEmpty, NameTooLong }

object RideFolderValidator {
    const val NAME_MAX_LENGTH = 80

    /** Returns the trimmed name (the limit counts the trimmed text). Duplicate names are allowed. */
    fun validate(name: String): Validation<String, RideFolderError> {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> Validation.Invalid(listOf(RideFolderError.NameEmpty))
            trimmed.length > NAME_MAX_LENGTH -> Validation.Invalid(listOf(RideFolderError.NameTooLong))
            else -> Validation.Valid(trimmed)
        }
    }
}

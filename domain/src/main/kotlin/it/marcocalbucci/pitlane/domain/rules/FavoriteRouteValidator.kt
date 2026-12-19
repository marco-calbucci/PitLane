package it.marcocalbucci.pitlane.domain.rules

enum class FavoriteRouteError { NameEmpty, NameTooLong }

object FavoriteRouteValidator {
    const val NAME_MAX_LENGTH = 80

    /** Returns the trimmed name (the limit counts the trimmed text). Duplicate names are allowed. */
    fun validate(name: String): Validation<String, FavoriteRouteError> {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> Validation.Invalid(listOf(FavoriteRouteError.NameEmpty))
            trimmed.length > NAME_MAX_LENGTH -> Validation.Invalid(listOf(FavoriteRouteError.NameTooLong))
            else -> Validation.Valid(trimmed)
        }
    }
}

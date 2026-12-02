package it.marcocalbucci.pitlane.domain.rules

/** Result of a validation: the normalized value, or the list of errors found. */
sealed interface Validation<out T, out E> {
    data class Valid<out T>(val value: T) : Validation<T, Nothing>
    data class Invalid<out E>(val errors: List<E>) : Validation<Nothing, E>
}

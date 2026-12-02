package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails

enum class MotorcycleError { NameEmpty, NameTooLong, YearOutOfRange }

object MotorcycleValidator {
    const val NAME_MAX_LENGTH = 60
    const val MIN_YEAR = 1900

    /**
     * Normalizes the details (trimmed text, blank optional fields become null) and checks them.
     * [currentYear] is passed in so the rule stays deterministic: valid years are
     * [MIN_YEAR] .. [currentYear] + 1.
     */
    fun validate(
        details: MotorcycleDetails,
        currentYear: Int,
    ): Validation<MotorcycleDetails, MotorcycleError> {
        val normalized = details.copy(
            name = details.name.trim(),
            brand = details.brand.cleaned(),
            model = details.model.cleaned(),
            plate = details.plate.cleaned(),
        )
        val errors = buildList {
            if (normalized.name.isEmpty()) {
                add(MotorcycleError.NameEmpty)
            } else if (normalized.name.length > NAME_MAX_LENGTH) {
                add(MotorcycleError.NameTooLong)
            }
            val year = normalized.year
            if (year != null && year !in MIN_YEAR..(currentYear + 1)) {
                add(MotorcycleError.YearOutOfRange)
            }
        }
        return if (errors.isEmpty()) Validation.Valid(normalized) else Validation.Invalid(errors)
    }

    private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}

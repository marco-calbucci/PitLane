package it.marcocalbucci.pitlane.ui.moto

import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.rules.MotorcycleError

/** Errors shown under the fields of the motorcycle form. */
enum class MotoFormError { NameEmpty, NameTooLong, YearOutOfRange }

fun List<MotorcycleError>.toFormErrors(): Set<MotoFormError> = map {
    when (it) {
        MotorcycleError.NameEmpty -> MotoFormError.NameEmpty
        MotorcycleError.NameTooLong -> MotoFormError.NameTooLong
        MotorcycleError.YearOutOfRange -> MotoFormError.YearOutOfRange
    }
}.toSet()

/**
 * State of the motorcycle form (Welcome, new motorcycle, motorcycle detail). All fields are text as
 * typed; the domain validates and normalizes them. The year field only accepts digits, so it can be
 * blank (no year) or a number.
 */
data class MotoFormState(
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val year: String = "",
    val plate: String = "",
    val usesHours: Boolean = false,
    val errors: Set<MotoFormError> = emptySet(),
    /** Edit mode: the motorcycle is being read. */
    val loading: Boolean = false,
    val saving: Boolean = false,
    /** The last save failed for a reason other than validation. */
    val failed: Boolean = false,
    /** One-shot: the save succeeded and the screen can close. */
    val saved: Boolean = false,
    /** Edit mode: the motorcycle no longer exists. */
    val notFound: Boolean = false,
    /** Name of the motorcycle as saved, for the delete confirmation. */
    val loadedName: String = "",
    /** Edit mode: "uses hours" as saved. */
    val savedUsesHours: Boolean = false,
    /** Edit mode: open maintenances with a deadline in hours, read when the form is loaded. */
    val openHoursDueCount: Int = 0,
) {
    /**
     * Maintenances to warn about (non blocking): more than 0 only while the hours, saved as used,
     * are being switched off.
     */
    val hoursOffWarningCount: Int
        get() = if (savedUsesHours && !usesHours) openHoursDueCount else 0

    fun withName(value: String) = copy(
        name = value,
        errors = errors - setOf(MotoFormError.NameEmpty, MotoFormError.NameTooLong),
        failed = false,
    )

    fun withBrand(value: String) = copy(brand = value, failed = false)

    fun withModel(value: String) = copy(model = value, failed = false)

    fun withYear(value: String) = copy(
        year = sanitizeYear(value),
        errors = errors - MotoFormError.YearOutOfRange,
        failed = false,
    )

    fun withPlate(value: String) = copy(plate = value, failed = false)

    fun withUsesHours(value: Boolean) = copy(usesHours = value, failed = false)

    fun toDetails() = MotorcycleDetails(
        name = name,
        brand = brand,
        model = model,
        plate = plate,
        year = year.trim().toIntOrNull(),
        usesHours = usesHours,
    )

    companion object {
        const val YEAR_MAX_DIGITS = 4

        /** Keeps only the ASCII digits, at most [YEAR_MAX_DIGITS]. */
        fun sanitizeYear(text: String): String =
            text.filter { it in '0'..'9' }.take(YEAR_MAX_DIGITS)
    }
}

fun Motorcycle.toFormState() = MotoFormState(
    name = name,
    brand = brand.orEmpty(),
    model = model.orEmpty(),
    year = year?.toString().orEmpty(),
    plate = plate.orEmpty(),
    usesHours = usesHours,
    loadedName = name,
    savedUsesHours = usesHours,
)

/** Second line of a motorcycle in lists: brand, model, year and plate that are present; null if none. */
fun motorcycleSummary(motorcycle: Motorcycle): String? =
    listOfNotNull(
        motorcycle.brand,
        motorcycle.model,
        motorcycle.year?.toString(),
        motorcycle.plate,
    ).filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifEmpty { null }

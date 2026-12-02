package it.marcocalbucci.pitlane.ui.counters

import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.rules.ManualUnits
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.rules.ReadingWarnings
import java.time.LocalDate

/** Errors shown under the fields of the new-reading form. */
enum class ReadingFormError { KmEmpty, KmInvalid, KmTooHigh, HoursInvalid, HoursTooHigh, DateInFuture }

fun List<ReadingError>.toFormErrors(): Set<ReadingFormError> = map { error ->
    when (error) {
        ReadingError.KmNegative -> ReadingFormError.KmInvalid
        ReadingError.KmTooHigh -> ReadingFormError.KmTooHigh
        ReadingError.HoursNotAllowed, ReadingError.HoursNegative -> ReadingFormError.HoursInvalid
        ReadingError.HoursTooHigh -> ReadingFormError.HoursTooHigh
        ReadingError.DateInFuture -> ReadingFormError.DateInFuture
    }
}.toSet()

/** A reading that needs the user's confirmation: lower value and/or readings already on that date. */
data class ReadingConfirmation(
    val input: ReadingInput,
    val warnings: ReadingWarnings,
)

/** Result of reading the form fields: a domain input, or the errors to show. */
sealed interface FormInput {
    data class Valid(val input: ReadingInput) : FormInput

    data class Invalid(val errors: Set<ReadingFormError>) : FormInput
}

/**
 * State of the new-reading panel. Texts are kept as typed (km: digits only; hours: digits with an
 * optional comma and one decimal) and converted by [toInput]. Limits and date rules are the
 * domain's: here only the format of what was typed is checked.
 */
data class ReadingFormState(
    val today: LocalDate,
    val date: LocalDate = today,
    val km: String = "",
    val hours: String = "",
    val notes: String = "",
    val errors: Set<ReadingFormError> = emptySet(),
    val busy: Boolean = false,
    val failed: Boolean = false,
    val saved: Boolean = false,
    val confirmation: ReadingConfirmation? = null,
) {
    fun withKm(value: String): ReadingFormState = copy(
        km = sanitizeKm(value),
        errors = errors - setOf(ReadingFormError.KmEmpty, ReadingFormError.KmInvalid, ReadingFormError.KmTooHigh),
        failed = false,
    )

    fun withHours(value: String): ReadingFormState = copy(
        hours = sanitizeHours(value),
        errors = errors - setOf(ReadingFormError.HoursInvalid, ReadingFormError.HoursTooHigh),
        failed = false,
    )

    fun withNotes(value: String): ReadingFormState = copy(notes = value, failed = false)

    fun withDate(value: LocalDate): ReadingFormState = copy(
        date = value,
        errors = errors - ReadingFormError.DateInFuture,
        failed = false,
    )

    /** Hours are read only for a motorcycle that uses them; otherwise the field does not exist. */
    fun toInput(usesHours: Boolean): FormInput {
        val errors = mutableSetOf<ReadingFormError>()

        val kmText = km.trim()
        var kmM = 0L
        if (kmText.isEmpty()) {
            errors += ReadingFormError.KmEmpty
        } else {
            val kmValue = kmText.toLongOrNull()
            if (kmValue == null) errors += ReadingFormError.KmInvalid else kmM = ManualUnits.kmToMeters(kmValue)
        }

        var hoursS: Long? = null
        if (usesHours && hours.isNotBlank()) {
            val tenths = parseHourTenths(hours)
            if (tenths == null) errors += ReadingFormError.HoursInvalid else hoursS = ManualUnits.hourTenthsToSeconds(tenths)
        }

        if (errors.isNotEmpty()) return FormInput.Invalid(errors)
        return FormInput.Valid(
            ReadingInput(
                readingDate = date,
                kmM = kmM,
                hoursS = hoursS,
                notes = notes.takeIf { it.isNotBlank() },
            ),
        )
    }

    companion object {
        const val KM_MAX_DIGITS = 7
        const val HOURS_MAX_INTEGER_DIGITS = 5
        private const val HOURS_PARSE_MAX_INTEGER_DIGITS = 15

        /** Whole kilometers only: stops at the first decimal separator, keeps ASCII digits, at most [KM_MAX_DIGITS]. */
        fun sanitizeKm(text: String): String =
            text.takeWhile { it != ',' && it != '.' }.filter { it in '0'..'9' }.take(KM_MAX_DIGITS)

        /**
         * Keeps digits and a single separator (comma or dot, normalized to comma), with at most
         * [HOURS_MAX_INTEGER_DIGITS] integer digits and one decimal digit.
         */
        fun sanitizeHours(text: String): String {
            val result = StringBuilder()
            var hasSeparator = false
            var integerDigits = 0
            var decimalDigits = 0
            for (char in text) {
                when {
                    char in '0'..'9' -> if (!hasSeparator) {
                        if (integerDigits < HOURS_MAX_INTEGER_DIGITS) {
                            result.append(char)
                            integerDigits++
                        }
                    } else if (decimalDigits < 1) {
                        result.append(char)
                        decimalDigits++
                    }
                    (char == ',' || char == '.') && !hasSeparator -> {
                        result.append(',')
                        hasSeparator = true
                    }
                }
            }
            return result.toString()
        }

        /** "214", "12,5", "12.5", ",5" -> tenths of an hour; blank or malformed text -> null. */
        fun parseHourTenths(text: String): Long? {
            val normalized = text.trim().replace('.', ',')
            if (normalized.isEmpty()) return null
            val parts = normalized.split(',')
            if (parts.size > 2) return null
            val integerPart = parts[0]
            val decimalPart = parts.getOrElse(1) { "" }
            if (integerPart.isEmpty() && decimalPart.isEmpty()) return null
            if (!integerPart.all { it in '0'..'9' } || !decimalPart.all { it in '0'..'9' }) return null
            if (integerPart.length > HOURS_PARSE_MAX_INTEGER_DIGITS || decimalPart.length > 1) return null
            val whole = if (integerPart.isEmpty()) 0L else integerPart.toLong()
            val tenth = if (decimalPart.isEmpty()) 0L else (decimalPart[0] - '0').toLong()
            return whole * 10 + tenth
        }
    }
}

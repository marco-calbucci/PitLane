package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceInput
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/**
 * Turns the form state into the domain input. Pure: no validation here, only parsing and unit
 * conversion (km to meters, hours to seconds). Conventions:
 * - blank text → null (missing value, the domain says "missing");
 * - invalid text → a negative or out-of-range value, which the domain rejects with its own error.
 */
object MaintenanceFormMapper {

    /** Negative on purpose: the domain rejects it (warning negative, target or interval out of range). */
    private const val INVALID = -1L

    /** Strict GG-MM-AAAA: 31-02-2027 is invalid. */
    private val dateFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT)

    /** Up to 5 integer digits and up to 4 decimals, comma or point. */
    private val hoursPattern = Regex("""\d{1,5}([.,]\d{1,4})?""")

    fun toInput(state: MaintenanceFormState, usesHours: Boolean): MaintenanceInput {
        val dues = buildList {
            if (state.date.enabled) {
                add(
                    DueInput(
                        unit = DueUnit.Date,
                        targetDate = parseDate(state.date.target),
                        warning = parseOptionalInteger(state.date.warning, scale = 1) ?: INVALID,
                        intervalAmount = if (state.periodic) parseOptionalInteger(state.date.interval, 1) else null,
                        intervalDateUnit = if (state.periodic && state.date.interval.isNotBlank()) {
                            state.dateIntervalUnit
                        } else {
                            null
                        },
                    ),
                )
            }
            if (state.km.enabled) {
                add(
                    DueInput(
                        unit = DueUnit.Km,
                        targetAmount = parseOptionalInteger(state.km.target, scale = METERS_PER_KM),
                        warning = parseOptionalInteger(state.km.warning, scale = METERS_PER_KM) ?: INVALID,
                        intervalAmount = if (state.periodic) {
                            parseOptionalInteger(state.km.interval, scale = METERS_PER_KM)
                        } else {
                            null
                        },
                    ),
                )
            }
            if (usesHours && state.hours.enabled) {
                add(
                    DueInput(
                        unit = DueUnit.Hours,
                        targetAmount = parseOptionalHours(state.hours.target),
                        warning = parseOptionalHours(state.hours.warning) ?: INVALID,
                        intervalAmount = if (state.periodic) parseOptionalHours(state.hours.interval) else null,
                    ),
                )
            }
        }
        return MaintenanceInput(
            title = state.title,
            notes = state.notes,
            periodic = state.periodic,
            askKeepPeriodicity = state.askKeepPeriodicity,
            dues = dues,
        )
    }

    /** Blank → null; bad date → [LocalDate.MIN], which the domain rejects as out of range. */
    internal fun parseDate(text: String): LocalDate? {
        if (text.isBlank()) return null
        return try {
            LocalDate.parse(text.trim(), dateFormat)
        } catch (invalid: DateTimeParseException) {
            LocalDate.MIN
        }
    }

    /** Whole number ≥ 0 multiplied by [scale]; blank → null, invalid or negative → [INVALID]. */
    internal fun parseOptionalInteger(text: String, scale: Long): Long? {
        if (text.isBlank()) return null
        val value = text.trim().toLongOrNull() ?: return INVALID
        if (value < 0 || value > Long.MAX_VALUE / scale) return INVALID
        return value * scale
    }

    /** Hours with a comma or a point, converted to seconds rounded half up. */
    internal fun parseOptionalHours(text: String): Long? {
        if (text.isBlank()) return null
        val trimmed = text.trim()
        // Plain digits only: "1e3" or a pasted "1e999999999" must not reach BigDecimal.
        if (!hoursPattern.matches(trimmed)) return INVALID
        val hours = trimmed.replace(',', '.').toBigDecimalOrNull() ?: return INVALID
        if (hours.signum() < 0) return INVALID
        return try {
            hours.multiply(BigDecimal(SECONDS_PER_HOUR)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (overflow: ArithmeticException) {
            INVALID
        }
    }

    private const val METERS_PER_KM = 1_000L
    private const val SECONDS_PER_HOUR = 3_600L
}

package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput

/** Which quantities of the new reading are lower than the current ones. */
data class LowerFlags(val km: Boolean, val hours: Boolean) {
    val any: Boolean get() = km || hours
}

/**
 * Warnings for a new reading.
 * [sameDate]: live readings already on that date (all sources).
 * [lowerOnAdd]: comparison with the current readings, as if the new one were added.
 * [lowerOnOverwrite]: comparison with the readings of the other dates, as if the same-date ones were replaced.
 * Without same-date readings the two flags are equal.
 */
data class ReadingWarnings(
    val sameDate: List<OdometerReading>,
    val lowerOnAdd: LowerFlags,
    val lowerOnOverwrite: LowerFlags,
) {
    val hasSameDate: Boolean get() = sameDate.isNotEmpty()

    /** True when the user must confirm before saving ("Annulla" / "Salva comunque", or the 3-way choice). */
    val needsConfirmation: Boolean get() = hasSameDate || lowerOnAdd.any
}

object ReadingCheck {
    /**
     * A reading is "lower" only if it would become the current one (its date is not before the
     * date of the current reading) and has a lower value: a back-dated reading with fewer km is normal.
     */
    fun evaluate(input: ReadingInput, history: List<OdometerReading>): ReadingWarnings {
        val sameDate = history
            .filter { it.readingDate == input.readingDate }
            .sortedWith(OdometerReading.OfficialOrder)
        val otherDates = history.filter { it.readingDate != input.readingDate }
        return ReadingWarnings(
            sameDate = sameDate,
            lowerOnAdd = lowerFlags(input, history),
            lowerOnOverwrite = lowerFlags(input, otherDates),
        )
    }

    private fun lowerFlags(input: ReadingInput, base: List<OdometerReading>): LowerFlags {
        val current = CurrentReadings.from(base)

        val currentKm = current.km
        val lowerKm = currentKm != null &&
            input.readingDate >= currentKm.readingDate &&
            input.kmM < currentKm.kmM

        val currentHours = current.hours
        val currentHoursValue = currentHours?.hoursS
        val inputHours = input.hoursS
        val lowerHours = currentHours != null &&
            currentHoursValue != null &&
            inputHours != null &&
            input.readingDate >= currentHours.readingDate &&
            inputHours < currentHoursValue

        return LowerFlags(km = lowerKm, hours = lowerHours)
    }
}

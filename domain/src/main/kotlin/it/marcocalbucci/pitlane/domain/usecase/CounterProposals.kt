package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.rules.ReadingCheck

/** The one rule that decides whether to offer a new reading, shared by closures and new works. */
internal object CounterProposals {
    /**
     * Proposed with no readings at all, or when km or hours are greater than the current ones and
     * the date of [values] is not before the date of that reading, or when [values] give the first
     * hours of the motorcycle (no hours reading yet) and their date is not before the date of the
     * current km reading. A lower km is still flagged in [CounterProposal.lower].
     */
    fun of(values: ReadingInput, history: List<OdometerReading>): CounterProposal? {
        val current = CurrentReadings.from(history)
        val km = current.km
        val higherKm = km != null && values.readingDate >= km.readingDate && values.kmM > km.kmM
        val hours = current.hours
        val currentHoursS = hours?.hoursS
        val newHoursS = values.hoursS
        val higherHours = hours != null && currentHoursS != null && newHoursS != null &&
            values.readingDate >= hours.readingDate && newHoursS > currentHoursS
        val firstHours = newHoursS != null && currentHoursS == null &&
            (km == null || values.readingDate >= km.readingDate)
        if (current != CurrentReadings.Empty && !higherKm && !higherHours && !firstHours) return null
        return CounterProposal(values, ReadingCheck.evaluate(values, history).lowerOnAdd)
    }
}

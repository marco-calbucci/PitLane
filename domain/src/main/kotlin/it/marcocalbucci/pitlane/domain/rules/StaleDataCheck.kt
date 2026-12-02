package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Which current values are older than the threshold. */
data class StaleFlags(val km: Boolean, val hours: Boolean) {
    val any: Boolean get() = km || hours

    companion object {
        val None = StaleFlags(km = false, hours = false)
    }
}

object StaleDataCheck {
    const val DEFAULT_THRESHOLD_DAYS = 30L

    /**
     * A value is "old" when its reading is more than [thresholdDays] days before [today]
     * (exactly [thresholdDays] days is NOT old). Km and hours are judged each by the date of its
     * own reading. With no reading at all the state is "empty", not "old". Hours are never
     * old for a motorcycle that does not use them.
     */
    fun evaluate(
        current: CurrentReadings,
        usesHours: Boolean,
        today: LocalDate,
        thresholdDays: Long = DEFAULT_THRESHOLD_DAYS,
    ): StaleFlags = StaleFlags(
        km = isStale(current.km, today, thresholdDays),
        hours = usesHours && isStale(current.hours, today, thresholdDays),
    )

    private fun isStale(reading: OdometerReading?, today: LocalDate, thresholdDays: Long): Boolean =
        reading != null && ChronoUnit.DAYS.between(reading.readingDate, today) > thresholdDays
}

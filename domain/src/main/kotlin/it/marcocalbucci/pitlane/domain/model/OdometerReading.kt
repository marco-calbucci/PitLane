package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.time.LocalDate

enum class ReadingSource { Manual, Gps }

/**
 * One odometer reading. Distances are in meters and durations in seconds (database units).
 * The model has no limits beyond the type: the whole-km / one-decimal-hour rule applies only
 * to manual input, so future GPS readings can carry any number of meters.
 */
data class OdometerReading(
    val id: String,
    val motorcycleId: String,
    val readingDate: LocalDate,
    val kmM: Long,
    val hoursS: Long?,
    val notes: String?,
    val source: ReadingSource,
    val createdAt: Instant,
) {
    companion object {
        /** Official order: `reading_date DESC, created_at DESC, id DESC` (never `updated_at`). */
        val OfficialOrder: Comparator<OdometerReading> =
            compareByDescending<OdometerReading> { it.readingDate }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
    }
}

/**
 * Current values of a motorcycle: [km] is the first reading in the official order,
 * [hours] is the first reading that has hours (it may be an older reading than [km]).
 */
data class CurrentReadings(
    val km: OdometerReading?,
    val hours: OdometerReading?,
) {
    companion object {
        val Empty = CurrentReadings(km = null, hours = null)

        fun from(readings: List<OdometerReading>): CurrentReadings {
            val sorted = readings.sortedWith(OdometerReading.OfficialOrder)
            return CurrentReadings(
                km = sorted.firstOrNull(),
                hours = sorted.firstOrNull { it.hoursS != null },
            )
        }
    }
}

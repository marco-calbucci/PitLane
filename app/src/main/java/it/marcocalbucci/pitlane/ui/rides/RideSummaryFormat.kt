package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure formatting of the values of a ride summary (no Android, no resources: unit labels are added
 * by the UI). The database keeps meters, seconds and meters per second. The locale and the time zone
 * are always passed in, so tests are deterministic.
 */
object RideSummaryFormat {
    private const val METERS_PER_KM = 1_000L
    private const val KMH_PER_MPS = 3.6
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /** Kilometers with one decimal, rounded half up (no unit). */
    fun distanceKm(distanceM: Long, locale: Locale): String =
        oneDecimal(BigDecimal(distanceM).divide(BigDecimal(METERS_PER_KM)), locale)

    /** Speed in km/h with one decimal, rounded half up (no unit). */
    fun speedKmh(speedMps: Double, locale: Locale): String =
        oneDecimal(BigDecimal.valueOf(speedMps * KMH_PER_MPS), locale)

    /** H:MM:SS, hours without leading zero. */
    fun duration(seconds: Long): String {
        val hours = seconds / SECONDS_PER_HOUR
        val minutes = (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
        val rest = seconds % SECONDS_PER_MINUTE
        return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
    }

    /** HH:mm in [zone]. */
    fun time(instant: Instant, zone: ZoneId): String = timeFormatter.format(instant.atZone(zone))

    /** GG-MM-AAAA in [zone], the date format of the interface. */
    fun date(instant: Instant, zone: ZoneId): String = OdometerFormat.formatDate(instant.atZone(zone).toLocalDate())

    private fun oneDecimal(value: BigDecimal, locale: Locale): String {
        val format = NumberFormat.getNumberInstance(locale)
        format.minimumFractionDigits = 1
        format.maximumFractionDigits = 1
        format.roundingMode = RoundingMode.HALF_UP
        return format.format(value)
    }
}

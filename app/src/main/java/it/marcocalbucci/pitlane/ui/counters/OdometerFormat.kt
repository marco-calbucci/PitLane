package it.marcocalbucci.pitlane.ui.counters

import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Pure formatting of odometer values (no Android, no resources: unit labels are added by the UI).
 * The database keeps meters and seconds; here they become whole kilometers, hours with at most one
 * decimal, and GG-MM-AAAA dates. The locale is always passed in, so tests are deterministic.
 */
object OdometerFormat {
    private const val METERS_PER_KM = 1_000L
    private const val SECONDS_PER_TENTH_OF_HOUR = 360L

    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")

    /** Kilometers shown for [kmM] meters: rounded to the nearest whole km (half up). */
    fun wholeKm(kmM: Long): Long = Math.floorDiv(kmM + METERS_PER_KM / 2, METERS_PER_KM)

    /** Whole kilometers with the locale's grouping separator (no unit). */
    fun formatKm(kmM: Long, locale: Locale): String =
        NumberFormat.getIntegerInstance(locale).format(wholeKm(kmM))

    /** Tenths of an hour shown for [hoursS] seconds: rounded to the nearest tenth (half up). */
    fun hourTenths(hoursS: Long): Long =
        Math.floorDiv(hoursS + SECONDS_PER_TENTH_OF_HOUR / 2, SECONDS_PER_TENTH_OF_HOUR)

    /** Hours with the locale's separators; the decimal is shown only when it is not zero (no unit). */
    fun formatHours(hoursS: Long, locale: Locale): String {
        val tenths = hourTenths(hoursS)
        val whole = NumberFormat.getIntegerInstance(locale).format(tenths / 10)
        val fraction = tenths % 10
        if (fraction == 0L) return whole
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        return "$whole$separator$fraction"
    }

    /** GG-MM-AAAA, the date format of the interface. */
    fun formatDate(date: LocalDate): String = dateFormatter.format(date)

    /** Whole days from [from] to [to] (negative if [from] is after [to]). */
    fun daysBetween(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)

    /** Material 3 date pickers work in UTC milliseconds at the start of the day. */
    fun dateToPickerMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun pickerMillisToDate(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
}

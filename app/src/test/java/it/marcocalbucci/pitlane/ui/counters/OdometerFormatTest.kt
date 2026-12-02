package it.marcocalbucci.pitlane.ui.counters

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class OdometerFormatTest {

    private val italian = Locale.ITALY
    private val english = Locale.US

    @Test
    fun kmAreRoundedToWholeKilometersHalfUp() {
        assertEquals(0L, OdometerFormat.wholeKm(0L))
        assertEquals(12_430L, OdometerFormat.wholeKm(12_430_000L))
        assertEquals(12_430L, OdometerFormat.wholeKm(12_430_499L))
        assertEquals(12_431L, OdometerFormat.wholeKm(12_430_500L))
        assertEquals(1L, OdometerFormat.wholeKm(999L)) // a GPS reading with fractional km
    }

    @Test
    fun kmUseTheLocaleGroupingSeparator() {
        assertEquals("12.430", OdometerFormat.formatKm(12_430_000L, italian))
        assertEquals("12,430", OdometerFormat.formatKm(12_430_000L, english))
        assertEquals("12.431", OdometerFormat.formatKm(12_430_500L, italian))
        assertEquals("0", OdometerFormat.formatKm(0L, italian))
    }

    @Test
    fun hoursAreRoundedToTheNearestTenthHalfUp() {
        assertEquals(0L, OdometerFormat.hourTenths(0L))
        assertEquals(2145L, OdometerFormat.hourTenths(772_200L)) // 214,5 h exactly
        assertEquals(2145L, OdometerFormat.hourTenths(772_379L))
        assertEquals(2146L, OdometerFormat.hourTenths(772_380L)) // half a tenth (180 s) rounds up
    }

    @Test
    fun hoursShowTheDecimalOnlyWhenItIsNotZero() {
        assertEquals("214", OdometerFormat.formatHours(214L * 3_600L, italian))
        assertEquals("214,5", OdometerFormat.formatHours(772_200L, italian))
        assertEquals("214.5", OdometerFormat.formatHours(772_200L, english))
        assertEquals("214,6", OdometerFormat.formatHours(772_380L, italian))
        assertEquals("0", OdometerFormat.formatHours(0L, italian))
        assertEquals("0,1", OdometerFormat.formatHours(360L, italian))
    }

    @Test
    fun datesAreShownDayMonthYear() {
        assertEquals("28-11-2026", OdometerFormat.formatDate(LocalDate.of(2026, 11, 28)))
        assertEquals("05-01-2026", OdometerFormat.formatDate(LocalDate.of(2026, 1, 5)))
    }

    @Test
    fun daysBetweenCountsWholeDays() {
        val today = LocalDate.of(2026, 12, 2)

        assertEquals(45L, OdometerFormat.daysBetween(LocalDate.of(2026, 10, 18), today))
        assertEquals(0L, OdometerFormat.daysBetween(today, today))
        assertEquals(-1L, OdometerFormat.daysBetween(LocalDate.of(2026, 12, 3), today))
    }

    @Test
    fun pickerMillisRoundTripWithoutTimeZoneDrift() {
        val date = LocalDate.of(2026, 12, 2)

        assertEquals(date, OdometerFormat.pickerMillisToDate(OdometerFormat.dateToPickerMillis(date)))
        assertEquals(LocalDate.of(1970, 1, 1), OdometerFormat.pickerMillisToDate(0L))
        assertEquals(0L, OdometerFormat.dateToPickerMillis(LocalDate.of(1970, 1, 1)))
    }
}

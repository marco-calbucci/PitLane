package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class MaintenanceDateFieldTest {

    private val years = 1900..2100

    @Test
    fun aValidDateIsTheInitialSelection() {
        assertEquals(
            OdometerFormat.dateToPickerMillis(LocalDate.of(2027, 6, 1)),
            pickerInitialMillis("01-06-2027", years),
        )
    }

    @Test
    fun blankInvalidOrOutOfRangeTextSelectsNothing() {
        listOf("", "  ", "31-02-2027", "abc", "01-06-1899", "01-06-2101").forEach { text ->
            assertNull(text, pickerInitialMillis(text, years))
        }
    }
}

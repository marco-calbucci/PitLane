package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class MaintenanceFormPrefillTest {

    private val today = LocalDate.of(2026, 12, 5)

    private fun reading(kmM: Long, hoursS: Long?) = OdometerReading(
        id = "r",
        motorcycleId = "m",
        readingDate = today,
        kmM = kmM,
        hoursS = hoursS,
        notes = null,
        source = ReadingSource.Manual,
        createdAt = Instant.parse("2026-12-05T10:00:00.000Z"),
    )

    private val withReadings = CurrentReadings.from(listOf(reading(12_430_000L, 772_200L)))

    private fun apply(
        state: MaintenanceFormState,
        usesHours: Boolean = true,
        current: CurrentReadings = withReadings,
    ) = MaintenanceFormPrefill.apply(state, usesHours, today, current)

    @Test
    fun kmTargetIsCurrentPlusInterval() {
        val state = MaintenanceFormState(
            periodic = true,
            km = DueFieldState(enabled = true, warning = "500", interval = "1000"),
        )
        assertEquals("13430", apply(state).km.target)
    }

    @Test
    fun dateTargetIsTodayPlusInterval() {
        val state = MaintenanceFormState(
            periodic = true,
            date = DueFieldState(enabled = true, warning = "30", interval = "6"),
            dateIntervalUnit = IntervalDateUnit.Months,
        )
        assertEquals("05-06-2027", apply(state).date.target)
        assertEquals("12-12-2026", apply(state.copy(dateIntervalUnit = IntervalDateUnit.Days, date = state.date.copy(interval = "7"))).date.target)
    }

    @Test
    fun dateDoesNotNeedAReading() {
        val state = MaintenanceFormState(
            periodic = true,
            date = DueFieldState(enabled = true, warning = "30", interval = "1"),
            dateIntervalUnit = IntervalDateUnit.Years,
        )
        assertEquals("05-12-2027", apply(state, current = CurrentReadings.Empty).date.target)
    }

    @Test
    fun hoursTargetHasOneDecimalOnlyWhenNeeded() {
        val state = MaintenanceFormState(
            periodic = true,
            km = DueFieldState(enabled = false),
            hours = DueFieldState(enabled = true, warning = "5", interval = "50"),
        )
        assertEquals("264,5", apply(state).hours.target) // 214,5 h + 50 h
        val round = CurrentReadings.from(listOf(reading(12_430_000L, 720_000L)))
        assertEquals("250", apply(state, current = round).hours.target)
    }

    @Test
    fun noReadingMeansNoSuggestionForKmAndHours() {
        val state = MaintenanceFormState(
            periodic = true,
            km = DueFieldState(enabled = true, warning = "500", interval = "1000"),
            hours = DueFieldState(enabled = true, warning = "5", interval = "50"),
        )
        val result = apply(state, current = CurrentReadings.Empty)
        assertEquals("", result.km.target)
        assertEquals("", result.hours.target)
    }

    @Test
    fun aTypedTargetIsNeverReplaced() {
        val state = MaintenanceFormState(
            periodic = true,
            km = DueFieldState(enabled = true, target = "20000", warning = "500", interval = "1000", targetTouched = true),
        )
        assertEquals("20000", apply(state).km.target)
    }

    @Test
    fun theSuggestionFollowsTheIntervalAndDisappearsWhenItIsInvalidOrNotPeriodic() {
        val state = MaintenanceFormState(
            periodic = true,
            km = DueFieldState(enabled = true, warning = "500", interval = "1000"),
        )
        val first = apply(state)
        assertEquals("13430", first.km.target)
        assertEquals("14430", apply(first.copy(km = first.km.copy(interval = "2000"))).km.target)
        assertEquals("", apply(first.copy(km = first.km.copy(interval = "abc"))).km.target)
        assertEquals("", apply(first.copy(km = first.km.copy(interval = "0"))).km.target)
        assertEquals("", apply(first.copy(periodic = false)).km.target)
    }

    @Test
    fun disabledBlocksAndHoursOfAMotorcycleWithoutHoursAreLeftAlone() {
        val state = MaintenanceFormState(
            periodic = true,
            km = DueFieldState(enabled = false, interval = "1000"),
            hours = DueFieldState(enabled = true, warning = "5", interval = "50"),
        )
        val result = apply(state, usesHours = false)
        assertEquals("", result.km.target)
        assertEquals("", result.hours.target)
    }
}

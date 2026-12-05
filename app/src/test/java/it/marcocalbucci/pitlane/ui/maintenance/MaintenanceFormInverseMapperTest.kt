package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.toInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class MaintenanceFormInverseMapperTest {

    private fun entry(
        vararg dues: MaintenanceDue,
        periodicity: Periodicity = Periodicity.None,
        askKeep: Boolean = true,
        notes: String? = null,
    ) = MaintenanceWithDues(
        Maintenance(
            id = "m",
            motorcycleId = "moto",
            title = "Olio",
            notes = notes,
            status = MaintenanceStatus.Open,
            periodicity = periodicity,
            askKeepPeriodicity = askKeep,
            createdAt = Instant.parse("2026-12-05T10:00:00.000Z"),
        ),
        dues.toList(),
    )

    private fun date(interval: Long? = null) = MaintenanceDue(
        "d", "m", DueUnit.Date, LocalDate.of(2027, 6, 1), null, 15, interval,
        if (interval != null) IntervalDateUnit.Years else null,
    )

    private fun km(interval: Long? = null) =
        MaintenanceDue("k", "m", DueUnit.Km, null, 12_430_000L, 300_000L, interval, null)

    private fun hours(target: Long = 772_200L, interval: Long? = null) =
        MaintenanceDue("h", "m", DueUnit.Hours, null, target, 18_000L, interval, null)

    private fun roundTrip(entry: MaintenanceWithDues) =
        MaintenanceFormMapper.toInput(MaintenanceFormInverseMapper.toState(entry), usesHours = true)

    @Test
    fun aPeriodicMaintenanceSurvivesTheRoundTrip() {
        val entry = entry(
            date(interval = 1),
            km(interval = 4_000_000L),
            hours(interval = 90_000L),
            periodicity = Periodicity.Active,
            askKeep = false,
            notes = "10W-40",
        )
        val input = roundTrip(entry)

        assertEquals("Olio", input.title)
        assertEquals("10W-40", input.notes)
        assertTrue(input.periodic)
        assertFalse(input.askKeepPeriodicity)
        assertEquals(entry.dues.map { it.toInput() }, input.dues)
    }

    @Test
    fun textsAreWrittenAsTheFormExpectsThem() {
        val state = MaintenanceFormInverseMapper.toState(entry(date(), km(), hours()))

        assertEquals("01-06-2027", state.date.target)
        assertEquals("15", state.date.warning)
        assertEquals("12430", state.km.target)
        assertEquals("300", state.km.warning)
        assertEquals("214,5", state.hours.target)
        assertEquals("5", state.hours.warning)
        assertEquals("", state.km.interval)
        assertFalse(state.periodic)
    }

    @Test
    fun absentUnitsAreOffWithTheDefaultWarnings() {
        val state = MaintenanceFormInverseMapper.toState(entry(date()))
        val blank = MaintenanceFormState()

        assertTrue(state.date.enabled)
        assertFalse(state.km.enabled)
        assertFalse(state.hours.enabled)
        assertEquals(blank.km.warning, state.km.warning)
        assertEquals(blank.hours.warning, state.hours.warning)
    }

    @Test
    fun loadedTargetsAreMarkedAsTyped() {
        val state = MaintenanceFormInverseMapper.toState(entry(date(), km(), hours()))

        assertTrue(state.date.targetTouched)
        assertTrue(state.km.targetTouched)
        assertTrue(state.hours.targetTouched)
    }

    @Test
    fun anyAmountOfSecondsGivesBackTheSameSeconds() {
        listOf(0L, 1L, 359L, 361L, 3_599L, 5_401L, 772_201L).forEach { seconds ->
            val input = roundTrip(entry(hours(target = seconds)))
            assertEquals(seconds.toString(), seconds, input.dues.single().targetAmount)
        }
    }
}

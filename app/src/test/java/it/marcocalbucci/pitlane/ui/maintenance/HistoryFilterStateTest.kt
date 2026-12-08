package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.usecase.HistoryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class HistoryFilterStateTest {

    private val now = Instant.parse("2026-12-08T10:00:00.000Z")
    private val day = LocalDate.of(2026, 11, 10)

    private fun row(id: String, title: String, closedOn: LocalDate = day) = HistoryEntry(
        id = id,
        motorcycleId = "moto",
        maintenanceId = "m-$id",
        title = title,
        closedOn = closedOn,
        kmM = 1_000_000L,
        hoursS = null,
        periodicityChoice = PeriodicityChoice.NotPeriodic,
        createdAt = now,
    )

    @Test
    fun titlesAreDistinctAfterNormalizationAndSorted() {
        val rows = listOf(row("1", "Olio"), row("2", " olio "), row("3", "Candela"))
        assertEquals(2, HistoryFilterState.titlesOf(rows).size)
        assertEquals("Candela", HistoryFilterState.titlesOf(rows).first())
    }

    @Test
    fun aTitleIsWrittenAsInTheMostRecentClosure() {
        val rows = listOf(row("1", "olio", day), row("2", "Olio Motore", day), row("3", "OLIO", day.plusDays(1)))
        assertEquals(listOf("OLIO", "Olio Motore"), HistoryFilterState.titlesOf(rows))
    }

    @Test
    fun withoutFiltersNothingIsFiltered() {
        val state = HistoryFilterState()
        assertFalse(state.isActive)
        assertFalse(state.invalidPeriod)
        assertEquals(HistoryFilter(), state.toFilter())
    }

    @Test
    fun titleAndPeriodReachTheDomainFilter() {
        val state = HistoryFilterState(title = "Olio", from = day, to = day.plusDays(5))
        assertTrue(state.isActive)
        assertEquals(HistoryFilter("Olio", day, day.plusDays(5)), state.toFilter())
    }

    @Test
    fun aSingleBoundOrTheSameDayIsValid() {
        assertFalse(HistoryFilterState(from = day).invalidPeriod)
        assertFalse(HistoryFilterState(to = day).invalidPeriod)
        assertFalse(HistoryFilterState(from = day, to = day).invalidPeriod)
    }

    @Test
    fun fromAfterToIsInvalid() {
        assertTrue(HistoryFilterState(from = day.plusDays(1), to = day).invalidPeriod)
    }
}

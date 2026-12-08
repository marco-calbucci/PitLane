package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.usecase.MaintenanceDetail
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class MaintenanceDeleteMessageTest {

    private val now = Instant.parse("2026-12-05T10:00:00.000Z")

    private fun detail(
        periodicity: Periodicity = Periodicity.None,
        history: List<HistoryEntry> = emptyList(),
    ) = MaintenanceDetail(
        entry = MaintenanceWithDues(
            Maintenance(
                "m",
                "moto",
                "Olio",
                null,
                if (periodicity == Periodicity.Suspended) MaintenanceStatus.Closed else MaintenanceStatus.Open,
                periodicity,
                true,
                now,
            ),
            emptyList(),
        ),
        overview = null,
        history = history,
    )

    private fun row(maintenanceId: String) = HistoryEntry(
        id = "row-$maintenanceId",
        motorcycleId = "moto",
        maintenanceId = maintenanceId,
        title = "Olio",
        closedOn = LocalDate.of(2026, 11, 1),
        kmM = 1_000_000L,
        hoursS = null,
        periodicityChoice = PeriodicityChoice.NotPeriodic,
        createdAt = now,
    )

    @Test
    fun aPlainMaintenanceHasNoExtraSentence() {
        assertEquals(MaintenanceDeleteMessage(periodic = false, ownHistory = false), MaintenanceDeleteMessage.of(detail()))
    }

    @Test
    fun anActivePeriodicityIsAnnounced() {
        assertEquals(
            MaintenanceDeleteMessage(periodic = true, ownHistory = false),
            MaintenanceDeleteMessage.of(detail(periodicity = Periodicity.Active)),
        )
    }

    @Test
    fun ownHistoryRowsAreAnnounced() {
        assertEquals(
            MaintenanceDeleteMessage(periodic = false, ownHistory = true),
            MaintenanceDeleteMessage.of(detail(history = listOf(row("previous"), row("m")))),
        )
    }

    @Test
    fun removingASuspendedPeriodicityKeepsTheHistory() {
        assertEquals(
            MaintenanceDeleteMessage(periodic = false, ownHistory = false, onlyPeriodicity = true),
            MaintenanceDeleteMessage.of(detail(Periodicity.Suspended, listOf(row("m")))),
        )
    }

    @Test
    fun rowsOfPreviousCyclesWithTheSameTitleDoNotCount() {
        assertEquals(
            MaintenanceDeleteMessage(periodic = true, ownHistory = false),
            MaintenanceDeleteMessage.of(detail(Periodicity.Active, listOf(row("previous")))),
        )
    }
}

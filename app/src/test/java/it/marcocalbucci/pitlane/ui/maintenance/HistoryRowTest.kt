package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.LinkedWork
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class HistoryRowTest {

    private fun row(
        hoursS: Long? = null,
        workId: String? = null,
        hadLinkedWork: Boolean = false,
        linkedWorkAlive: Boolean = false,
    ) = HistoryEntry(
        id = "row",
        motorcycleId = "moto",
        maintenanceId = "m",
        title = "Olio",
        closedOn = LocalDate.of(2026, 11, 10),
        kmM = 1_000_000L,
        hoursS = hoursS,
        periodicityChoice = PeriodicityChoice.Kept,
        createdAt = Instant.parse("2026-12-08T10:00:00.000Z"),
        workId = workId,
        hadLinkedWork = hadLinkedWork,
        linkedWorkAlive = linkedWorkAlive,
    )

    @Test
    fun aRowWithoutWorkShowsNothing() {
        assertEquals(LinkedWork.None, row().linkedWork)
    }

    @Test
    fun aLiveWorkGivesTheIdTheLinkOpens() {
        assertEquals(
            LinkedWork.Alive("w"),
            row(workId = "w", hadLinkedWork = true, linkedWorkAlive = true).linkedWork,
        )
    }

    @Test
    fun aDeletedOrPurgedWorkHasNoLink() {
        assertEquals(LinkedWork.Deleted, row(workId = "w", hadLinkedWork = true).linkedWork)
        assertEquals(LinkedWork.Deleted, row(hadLinkedWork = true).linkedWork)
    }

    @Test
    fun hoursAreShownOnlyIfTheMotorcycleUsesThem() {
        assertEquals(3_600L, historyHoursOf(row(hoursS = 3_600L), usesHours = true))
        assertNull(historyHoursOf(row(hoursS = 3_600L), usesHours = false))
        assertNull(historyHoursOf(row(), usesHours = true))
    }
}

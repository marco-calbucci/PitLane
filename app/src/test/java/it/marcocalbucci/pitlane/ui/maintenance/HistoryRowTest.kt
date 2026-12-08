package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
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
    fun aRowWithoutWorkSaysNothing() {
        assertEquals(HistoryWork.None, historyWorkOf(row()))
    }

    @Test
    fun aLiveWorkIsLinked() {
        assertEquals(
            HistoryWork.Linked,
            historyWorkOf(row(workId = "w", hadLinkedWork = true, linkedWorkAlive = true)),
        )
    }

    @Test
    fun aDeletedOrPurgedWorkIsReportedAsDeleted() {
        assertEquals(HistoryWork.Deleted, historyWorkOf(row(workId = "w", hadLinkedWork = true)))
        assertEquals(HistoryWork.Deleted, historyWorkOf(row(hadLinkedWork = true)))
    }

    @Test
    fun hoursAreShownOnlyIfTheMotorcycleUsesThem() {
        assertEquals(3_600L, historyHoursOf(row(hoursS = 3_600L), usesHours = true))
        assertNull(historyHoursOf(row(hoursS = 3_600L), usesHours = false))
        assertNull(historyHoursOf(row(), usesHours = true))
    }
}

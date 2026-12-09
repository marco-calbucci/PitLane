package it.marcocalbucci.pitlane.domain.model

import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryEntryTest {
    private fun entry(
        workId: String? = null,
        hadLinkedWork: Boolean = false,
        linkedWorkAlive: Boolean = false,
    ) = HistoryEntry(
        id = "h-1",
        motorcycleId = "moto-1",
        maintenanceId = "m-1",
        title = "Candela",
        closedOn = TEST_TODAY,
        kmM = 1_000_000,
        hoursS = null,
        periodicityChoice = PeriodicityChoice.NotPeriodic,
        createdAt = TEST_NOW,
        workId = workId,
        hadLinkedWork = hadLinkedWork,
        linkedWorkAlive = linkedWorkAlive,
    )

    @Test
    fun aClosureWithoutWorkNeverShowsDeletedWork() {
        assertEquals(false, entry().workDeleted)
        // Defensive: the join flag alone changes nothing when the row never had a work.
        assertEquals(false, entry(linkedWorkAlive = true).workDeleted)
    }

    @Test
    fun aLiveLinkedWorkIsNotDeleted() {
        assertEquals(false, entry(workId = "w-1", hadLinkedWork = true, linkedWorkAlive = true).workDeleted)
    }

    @Test
    fun aDeletedLinkedWorkIsShownAsDeleted() {
        assertEquals(true, entry(workId = "w-1", hadLinkedWork = true, linkedWorkAlive = false).workDeleted)
    }

    @Test
    fun linkedWorkTellsNoneAliveAndDeletedApart() {
        assertEquals(LinkedWork.None, entry().linkedWork)
        assertEquals(
            LinkedWork.Alive("w-1"),
            entry(workId = "w-1", hadLinkedWork = true, linkedWorkAlive = true).linkedWork,
        )
        assertEquals(LinkedWork.Deleted, entry(workId = "w-1", hadLinkedWork = true).linkedWork)
        assertEquals(LinkedWork.Deleted, entry(workId = null, hadLinkedWork = true).linkedWork)
    }

    @Test
    fun aPurgedWorkIsShownAsDeletedForever() {
        // After the physical purge the domain clears work_id, but had_linked_work stays 1.
        assertEquals(true, entry(workId = null, hadLinkedWork = true).workDeleted)
        assertEquals(true, entry(workId = null, hadLinkedWork = true, linkedWorkAlive = true).workDeleted)
    }
}

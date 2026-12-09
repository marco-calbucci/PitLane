package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeMaintenanceRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.testMaintenance
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.LinkedWork
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CheckWorkDeletion and DeleteWork: logical deletion and reopening of the linked maintenances. */
class DeleteWorkTest {
    private val time = FixedTimeProvider()

    private class Setup(
        entries: List<MaintenanceWithDues>,
        rows: List<HistoryEntry>,
        work: Work,
        time: FixedTimeProvider,
    ) {
        val maintenances = FakeMaintenanceRepository(FakeOdometerRepository(), entries)
        val works = FakeWorkRepository(
            listOf(WorkWithAttributes(work, emptyList())),
            maintenances = maintenances,
        )
        val check = CheckWorkDeletion(works, maintenances)
        val delete = DeleteWork(check, works, time)

        init {
            rows.forEach { maintenances.addHistory(it) }
        }
    }

    private fun setup(
        entries: List<MaintenanceWithDues> = emptyList(),
        rows: List<HistoryEntry> = emptyList(),
        work: Work = testWork("w1", "f1"),
    ) = Setup(entries, rows, work, time)

    private fun closed(id: String = "m-1", periodicity: Periodicity = Periodicity.None) =
        testMaintenance(id = id, status = MaintenanceStatus.Closed, periodicity = periodicity)

    private fun row(
        maintenanceId: String = "m-1",
        choice: PeriodicityChoice = PeriodicityChoice.NotPeriodic,
        workId: String? = "w1",
    ) = HistoryEntry(
        id = "h-$maintenanceId",
        motorcycleId = "moto-1",
        maintenanceId = maintenanceId,
        title = "Candela",
        closedOn = TEST_TODAY,
        kmM = 1_000_000L,
        hoursS = null,
        periodicityChoice = choice,
        createdAt = TEST_NOW,
        workId = workId,
        hadLinkedWork = true,
        linkedWorkAlive = workId != null,
    )

    private fun Setup.state(id: String) =
        maintenances.byId(id)?.maintenance?.let { it.status to it.periodicity }

    @Test
    fun aWorkWithoutLinksIsJustDeleted() = runBlocking {
        val s = setup()

        assertEquals(DeleteWorkResult.Deleted(emptyList()), s.delete("w1"))
        assertTrue(s.works.all.isEmpty())
    }

    @Test
    fun aNotPeriodicMaintenanceReopensAndItsRowShowsADeletedWork() = runBlocking {
        val s = setup(listOf(closed()), listOf(row()))

        assertEquals(DeleteWorkResult.Deleted(listOf("m-1")), s.delete("w1"))

        assertEquals(MaintenanceStatus.Open to Periodicity.None, s.state("m-1"))
        val history = s.maintenances.history.single()
        assertEquals("w1", history.workId)
        assertEquals(true, history.hadLinkedWork)
        assertEquals(LinkedWork.Deleted, history.linkedWork)
    }

    @Test
    fun aKeptClosureReopensWithoutTouchingTheRenewal() = runBlocking {
        val renewal = testMaintenance(id = "m-2", periodicity = Periodicity.Active)
        val s = setup(listOf(closed(), renewal), listOf(row(choice = PeriodicityChoice.Kept)))

        s.delete("w1")

        assertEquals(MaintenanceStatus.Open to Periodicity.None, s.state("m-1"))
        assertEquals(renewal, s.maintenances.byId("m-2"))
    }

    @Test
    fun aSuspendedMaintenanceBecomesActiveAgain() = runBlocking {
        val s = setup(
            listOf(closed(periodicity = Periodicity.Suspended)),
            listOf(row(choice = PeriodicityChoice.Suspended)),
        )

        s.delete("w1")

        assertEquals(MaintenanceStatus.Open to Periodicity.Active, s.state("m-1"))
    }

    @Test
    fun aSuspensionAlreadyRemovedReopensWithoutPeriodicity() = runBlocking {
        val s = setup(listOf(closed()), listOf(row(choice = PeriodicityChoice.Suspended)))

        s.delete("w1")

        assertEquals(MaintenanceStatus.Open to Periodicity.None, s.state("m-1"))
    }

    @Test
    fun everyMaintenanceLinkedToTheSameWorkReopens() = runBlocking {
        val s = setup(
            listOf(closed("m-1"), closed("m-2")),
            listOf(row("m-1"), row("m-2")),
        )

        val result = s.delete("w1") as DeleteWorkResult.Deleted

        assertEquals(setOf("m-1", "m-2"), result.reopenedIds.toSet())
        assertEquals(MaintenanceStatus.Open to Periodicity.None, s.state("m-1"))
        assertEquals(MaintenanceStatus.Open to Periodicity.None, s.state("m-2"))
    }

    @Test
    fun otherWorksPurgedWorksAndOpenMaintenancesReopenNothing() = runBlocking {
        val s = setup(
            listOf(closed("m-1"), closed("m-2"), testMaintenance(id = "m-3")),
            listOf(row("m-1", workId = "w2"), row("m-2", workId = null), row("m-3")),
        )

        assertEquals(DeleteWorkResult.Deleted(emptyList()), s.delete("w1"))
        assertEquals(MaintenanceStatus.Closed to Periodicity.None, s.state("m-1"))
        assertEquals(MaintenanceStatus.Closed to Periodicity.None, s.state("m-2"))
    }

    @Test
    fun anArchivedWorkCanBeDeleted() = runBlocking {
        val s = setup(listOf(closed()), listOf(row()), testWork("w1", "f1", archivedAt = TEST_NOW))

        assertEquals(DeleteWorkResult.Deleted(listOf("m-1")), s.delete("w1"))
    }

    @Test
    fun theCheckSummarisesTheReopeningsAndWritesNothing() = runBlocking {
        val s = setup(listOf(closed()), listOf(row()))

        val ready = s.check("w1") as CheckWorkDeletionResult.Ready

        assertEquals("w1", ready.work.id)
        assertEquals(listOf("m-1"), ready.reopened.map { it.entry.id })
        assertTrue(s.works.writes.isEmpty())
        assertEquals(MaintenanceStatus.Closed to Periodicity.None, s.state("m-1"))
    }

    @Test
    fun aMissingWorkIsReported() = runBlocking {
        val s = setup()

        assertEquals(CheckWorkDeletionResult.WorkNotFound, s.check("missing"))
        assertEquals(DeleteWorkResult.WorkNotFound, s.delete("missing"))
    }

    @Test
    fun aRefusedWriteIsRejectedAndChangesNothing() = runBlocking {
        val s = setup(listOf(closed()), listOf(row()))
        s.works.rejectWrites = true

        assertEquals(DeleteWorkResult.Rejected, s.delete("w1"))
        assertEquals(1, s.works.all.size)
        assertEquals(MaintenanceStatus.Closed to Periodicity.None, s.state("m-1"))
        assertEquals(LinkedWork.Alive("w1"), s.maintenances.history.single().linkedWork)
    }
}

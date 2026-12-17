package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.usecase.ChangeWorkResult
import it.marcocalbucci.pitlane.domain.usecase.CheckWorkDeletionResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteWorkResult
import it.marcocalbucci.pitlane.domain.usecase.ReopenedMaintenance
import it.marcocalbucci.pitlane.domain.usecase.WorkDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WorkDetailTest {

    private val detail = WorkDetail(
        entry = WorkWithAttributes(
            work = Work(
                id = "work",
                motorcycleId = "moto",
                folderId = "folder",
                title = "Pistone",
                notes = null,
                status = WorkStatus.Todo,
                kmM = 12_500_000L,
                hoursS = null,
                workDate = null,
                archivedAt = null,
                createdAt = Instant.parse("2026-12-13T10:00:00.000Z"),
            ),
            attributes = emptyList(),
        ),
        path = emptyList(),
    )

    private fun loaded(change: StatusChange = StatusChange.Idle) =
        workDetailStateOf(detail, change) as WorkDetailState.Loaded

    @Test
    fun aMissingWorkIsNotFound() {
        StatusChange.entries.forEach {
            assertEquals(WorkDetailState.NotFound, workDetailStateOf(null, it))
        }
    }

    @Test
    fun anotherStatusCanBeChosenAndTheCurrentOneCannot() {
        val state = loaded()

        assertFalse(state.canChangeTo(WorkStatus.Todo))
        assertTrue(state.canChangeTo(WorkStatus.InProgress))
        assertTrue(state.canChangeTo(WorkStatus.Done))
        assertTrue(state.canAct)
    }

    @Test
    fun whileChangingNothingElseCanBeDone() {
        val state = loaded(StatusChange.Running)

        assertTrue(state.changingStatus)
        assertFalse(state.canChangeTo(WorkStatus.Done))
        assertFalse(state.canAct)
    }

    @Test
    fun aFailedChangeIsShownAndCanBeRetried() {
        val state = loaded(StatusChange.Failed)

        assertTrue(state.statusFailed)
        assertTrue(state.canChangeTo(WorkStatus.Done))
    }

    @Test
    fun everyStatusOutcomeIsHandled() {
        assertEquals(StatusChange.Idle, statusChangeAfter(ChangeWorkResult.Changed))
        assertEquals(StatusChange.Idle, statusChangeAfter(ChangeWorkResult.WorkNotFound))
        assertEquals(StatusChange.Failed, statusChangeAfter(ChangeWorkResult.Rejected))
        assertEquals(
            StatusChange.Failed,
            statusChangeAfter(ChangeWorkResult.InvalidDestination(DestinationError.SystemFolder)),
        )
        assertEquals(StatusChange.Failed, statusChangeAfter(null))
    }

    private fun loadedWith(deletion: WorkDeletion) =
        workDetailStateOf(detail, StatusChange.Idle, deletion) as WorkDetailState.Loaded

    @Test
    fun nothingElseStartsWhileDeleting() {
        listOf(
            WorkDeletion.Checking,
            WorkDeletion.Confirm("Pistone", emptyList()),
            WorkDeletion.Deleting,
        ).forEach {
            val state = loadedWith(it)

            assertTrue(it.isBusy)
            assertFalse(state.canAct)
            assertFalse(state.canChangeTo(WorkStatus.Done))
        }
    }

    @Test
    fun aFailedDeletionCanBeRetried() {
        assertTrue(loadedWith(WorkDeletion.Failed).canAct)
    }

    @Test
    fun aDeletedWorkIsNeverShownAsNotFound() {
        assertEquals(
            WorkDetailState.Loading,
            workDetailStateOf(null, StatusChange.Idle, WorkDeletion.Deleting),
        )
        listOf(null, detail).forEach {
            assertEquals(
                WorkDetailState.Deleted,
                workDetailStateOf(it, StatusChange.Idle, WorkDeletion.Deleted),
            )
        }
    }

    private val archivedDetail = detail.copy(
        entry = detail.entry.copy(
            work = detail.entry.work.copy(archivedAt = Instant.parse("2026-12-14T08:00:00.000Z")),
        ),
    )

    private fun loadedArchive(
        archive: ArchiveChange,
        from: WorkDetail = detail,
        deletion: WorkDeletion = WorkDeletion.Idle,
    ) = workDetailStateOf(from, StatusChange.Idle, deletion, archive) as WorkDetailState.Loaded

    @Test
    fun theMenuOffersTheOppositeOfTheCurrentArchiveState() {
        assertEquals(ArchiveAction.Archive, archiveActionFor(archived = false))
        assertEquals(ArchiveAction.Restore, archiveActionFor(archived = true))
        assertEquals(ArchiveAction.Archive, loadedArchive(ArchiveChange.Idle).archiveAction)
        assertEquals(ArchiveAction.Restore, loadedArchive(ArchiveChange.Idle, archivedDetail).archiveAction)
    }

    @Test
    fun theArchivedFlagFollowsTheWork() {
        assertFalse(loadedArchive(ArchiveChange.Idle).archived)
        assertTrue(loadedArchive(ArchiveChange.Idle, archivedDetail).archived)
    }

    @Test
    fun whileArchivingNothingElseCanBeDone() {
        listOf(detail, archivedDetail).forEach {
            val state = loadedArchive(ArchiveChange.Running, it)

            assertTrue(state.changingArchive)
            assertFalse(state.canAct)
            assertFalse(state.canChangeTo(WorkStatus.Done))
        }
    }

    @Test
    fun aFailedArchiveChangeIsShownAndCanBeRetried() {
        val state = loadedArchive(ArchiveChange.Failed)

        assertTrue(state.archiveFailed)
        assertTrue(state.canAct)
        assertTrue(state.canChangeTo(WorkStatus.Done))
    }

    @Test
    fun anArchivedWorkCanStillChangeStatusAndBeDeleted() {
        val state = loadedArchive(ArchiveChange.Idle, archivedDetail)

        assertTrue(state.canAct)
        assertTrue(state.canChangeTo(WorkStatus.Done))
        assertFalse(loadedArchive(ArchiveChange.Idle, archivedDetail, WorkDeletion.Deleting).canAct)
    }

    @Test
    fun aDeletedArchivedWorkClosesTheDetail() {
        assertEquals(
            WorkDetailState.Deleted,
            workDetailStateOf(archivedDetail, StatusChange.Idle, WorkDeletion.Deleted, ArchiveChange.Idle),
        )
    }

    @Test
    fun everyArchiveOutcomeIsHandled() {
        assertEquals(ArchiveChange.Idle, archiveChangeAfter(ChangeWorkResult.Changed))
        assertEquals(ArchiveChange.Idle, archiveChangeAfter(ChangeWorkResult.WorkNotFound))
        assertEquals(ArchiveChange.Failed, archiveChangeAfter(ChangeWorkResult.Rejected))
        assertEquals(
            ArchiveChange.Failed,
            archiveChangeAfter(ChangeWorkResult.InvalidDestination(DestinationError.SystemFolder)),
        )
        assertEquals(ArchiveChange.Failed, archiveChangeAfter(null))
    }

    private fun reopened(title: String, periodicity: Periodicity) = ReopenedMaintenance(
        entry = MaintenanceWithDues(
            maintenance = Maintenance(
                id = title,
                motorcycleId = "moto",
                title = title,
                notes = null,
                status = MaintenanceStatus.Closed,
                periodicity = Periodicity.None,
                askKeepPeriodicity = true,
                createdAt = Instant.parse("2026-12-13T10:00:00.000Z"),
            ),
            dues = emptyList(),
        ),
        periodicity = periodicity,
    )

    @Test
    fun everyCheckOutcomeIsHandled() {
        val ready = CheckWorkDeletionResult.Ready(
            work = detail.entry.work,
            reopened = listOf(
                reopened("Olio", Periodicity.Active),
                reopened("Candela", Periodicity.None),
            ),
        )

        assertEquals(
            WorkDeletion.Confirm(
                "Pistone",
                listOf(ReopenedTitle("Olio", true), ReopenedTitle("Candela", false)),
            ),
            workDeletionAfterCheck(ready),
        )
        assertEquals(WorkDeletion.Idle, workDeletionAfterCheck(CheckWorkDeletionResult.WorkNotFound))
        assertEquals(WorkDeletion.Failed, workDeletionAfterCheck(null))
    }

    @Test
    fun everyDeleteOutcomeIsHandled() {
        assertEquals(WorkDeletion.Deleted, workDeletionAfterDelete(DeleteWorkResult.Deleted(emptyList())))
        assertEquals(WorkDeletion.Deleted, workDeletionAfterDelete(DeleteWorkResult.WorkNotFound))
        assertEquals(WorkDeletion.Failed, workDeletionAfterDelete(DeleteWorkResult.Rejected))
        assertEquals(WorkDeletion.Failed, workDeletionAfterDelete(null))
    }

    private fun text(reopened: List<ReopenedTitle>, attachmentsLine: String? = null) = workDeleteText(
        message = "Messaggio",
        header = "Riaperte:",
        periodicMark = "(periodica)",
        others = "e altre 2",
        reopened = reopened,
        attachmentsLine = attachmentsLine,
    )

    @Test
    fun theAttachmentCountReachesTheConfirmation() {
        val ready = CheckWorkDeletionResult.Ready(work = detail.entry.work, reopened = emptyList())

        listOf(0, 1, 4).forEach {
            assertEquals(WorkDeletion.Confirm("Pistone", emptyList(), it), workDeletionAfterCheck(ready, it))
        }
    }

    @Test
    fun oneAttachmentHasItsLineAfterTheMessage() {
        assertEquals("Messaggio\nUn allegato", text(emptyList(), "Un allegato"))
    }

    @Test
    fun theLineOfSeveralAttachmentsComesBeforeTheReopened() {
        assertEquals(
            "Messaggio\n3 allegati\n\nRiaperte:\n• Olio",
            text(listOf(ReopenedTitle("Olio", false)), "3 allegati"),
        )
    }

    @Test
    fun withNothingToReopenThereIsOnlyTheMessage() {
        assertEquals("Messaggio", text(emptyList()))
    }

    @Test
    fun oneReopenedMaintenanceIsListedWithItsPeriodicity() {
        assertEquals(
            "Messaggio\n\nRiaperte:\n• Olio (periodica)",
            text(listOf(ReopenedTitle("Olio", true))),
        )
    }

    @Test
    fun beyondFiveTitlesTheOthersAreCounted() {
        val seven = (1..7).map { ReopenedTitle("M$it", false) }

        assertEquals(
            "Messaggio\n\nRiaperte:\n• M1\n• M2\n• M3\n• M4\n• M5\ne altre 2",
            text(seven),
        )
    }
}

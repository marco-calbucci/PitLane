package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.usecase.ChangeWorkResult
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
        assertTrue(state.canEdit)
    }

    @Test
    fun whileChangingNothingElseCanBeDone() {
        val state = loaded(StatusChange.Running)

        assertTrue(state.changingStatus)
        assertFalse(state.canChangeTo(WorkStatus.Done))
        assertFalse(state.canEdit)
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
}

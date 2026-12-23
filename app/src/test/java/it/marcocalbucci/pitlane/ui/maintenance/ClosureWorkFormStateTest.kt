package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderError
import it.marcocalbucci.pitlane.domain.rules.FolderTree
import it.marcocalbucci.pitlane.domain.rules.NextDues
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkErrorCode
import it.marcocalbucci.pitlane.domain.usecase.CloseWithWorkResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureCheckResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureInput
import it.marcocalbucci.pitlane.domain.usecase.ClosurePreview
import it.marcocalbucci.pitlane.domain.usecase.WorkDestination
import it.marcocalbucci.pitlane.ui.counters.ReadingFormError
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import it.marcocalbucci.pitlane.ui.works.DestinationKind
import it.marcocalbucci.pitlane.ui.works.WorkFormError
import it.marcocalbucci.pitlane.ui.works.workDestinations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ClosureWorkFormStateTest {

    private val now = Instant.parse("2026-12-17T10:00:00.000Z")
    private val today = LocalDate.of(2026, 12, 17)
    private val closedOn = today.minusDays(2)

    // 12.430 km and 214,5 h.
    private val kmM = 12_430_000L
    private val hoursS = 772_200L

    private val kmDue = DueInput(DueUnit.Km, targetAmount = 15_000_000L, warning = 500_000L, intervalAmount = 3_000_000L)

    private val preview = ClosurePreview(
        entry = MaintenanceWithDues(
            Maintenance(
                id = "m",
                motorcycleId = "moto",
                title = "Olio",
                notes = "Filtro",
                status = MaintenanceStatus.Open,
                periodicity = Periodicity.Active,
                askKeepPeriodicity = true,
                createdAt = now,
            ),
            emptyList(),
        ),
        values = ReadingInput(closedOn, kmM, hoursS),
        next = NextDues(listOf(kmDue), emptySet()),
        counterProposal = null,
        usesHours = true,
    )

    private fun onSummary() = ClosureFormState(ReadingFormState(today = today), loading = false)
        .withCheck(ClosureCheckResult.Ready(preview))
        .withCreateWork(true)

    private fun onWork(keep: Boolean? = true) = onSummary().openWorkStep(keep, usesHours = true)

    private fun ClosureFormState.send() = workSubmission(usesHours = true) as ClosureWorkSubmission.Send

    private fun folder(id: String, parentId: String? = null, isSystem: Boolean = false) = Folder(
        id = id,
        motorcycleId = "moto",
        parentId = parentId,
        name = id,
        isSystem = isSystem,
        createdAt = now,
    )

    /** system > pump; a; b. */
    private val folders = listOf(
        folder("system", isSystem = true),
        folder("pump", parentId = "system"),
        folder("a"),
        folder("b"),
    )
    private val tree = FolderTree(folders)
    private val treeWithoutA = FolderTree(folders.filterNot { it.id == "a" })

    private val newFolder = WorkDestination.NewMaintenanceFolder
    private val inA = WorkDestination.Existing("a")

    /** Step 3 with the folders read and "a" chosen. */
    private fun onWorkInA() = onWork().withTree(tree).selectDestination(inA)

    private fun closedResult(): CloseWithWorkResult.Closed = CloseWithWorkResult.Closed(
        history = HistoryEntry(
            id = "h",
            motorcycleId = "moto",
            maintenanceId = "m",
            title = "Olio",
            closedOn = closedOn,
            kmM = kmM,
            hoursS = hoursS,
            periodicityChoice = PeriodicityChoice.Kept,
            createdAt = now,
        ),
        renewal = null,
        skippedUnits = emptySet(),
        reading = null,
        work = WorkWithAttributes(
            Work(
                id = "w",
                motorcycleId = "moto",
                folderId = "f",
                title = "Olio",
                notes = null,
                status = WorkStatus.Done,
                kmM = kmM,
                hoursS = hoursS,
                workDate = closedOn,
                archivedAt = null,
                createdAt = now,
            ),
            emptyList(),
        ),
        createdFolder = null,
    )

    @Test
    fun theSwitchIsOffAtTheOpening() {
        assertFalse(ClosureFormState(ReadingFormState(today = today)).createWork)
    }

    @Test
    fun theWorkIsPrefilledFromTheClosure() {
        val state = onWork()
        assertEquals(ClosureStep.Work, state.step)
        val draft = checkNotNull(state.workForm)
        assertEquals("Olio", draft.title)
        assertEquals("Filtro", draft.notes)
        assertEquals(WorkStatus.Done, draft.status)
        assertEquals(closedOn, draft.date)
        assertEquals("12430", draft.km)
        assertEquals("214,5", draft.hours)
        assertFalse(draft.loading)
    }

    @Test
    fun withoutHoursTheWorkHasNone() {
        val state = onSummary().openWorkStep(true, usesHours = false)
        assertEquals("", state.workForm?.hours)
    }

    @Test
    fun theSubmissionCarriesClosureWorkChoiceAndCounterSwitch() {
        val state = onSummary().withUpdateCounter(true).openWorkStep(false, usesHours = true)
        assertEquals(
            ClosureWorkSubmission.Send(
                closure = ClosureInput(closedOn, kmM, hoursS),
                work = WorkInput(
                    title = "Olio",
                    notes = "Filtro",
                    status = WorkStatus.Done,
                    kmM = kmM,
                    hoursS = hoursS,
                    workDate = closedOn,
                ),
                keepPeriodicity = false,
                updateCounter = true,
                destination = newFolder,
            ),
            state.send(),
        )
    }

    @Test
    fun theStatusCanBeChanged() {
        val state = onWork().withWork { it.withStatus(WorkStatus.Todo) }
        assertEquals(WorkStatus.Todo, state.send().work.status)
    }

    @Test
    fun goingBackToTheSummaryKeepsTheDraft() {
        val back = onWork().withWork { it.withTitle("Olio motore") }.backToSummary()
        assertEquals(ClosureStep.Confirm, back.step)
        val again = back.openWorkStep(false, usesHours = true)
        assertEquals("Olio motore", again.workForm?.title)
        assertEquals(false, again.send().keepPeriodicity)
    }

    @Test
    fun goingBackToTheDataDropsTheDraftButNotTheSwitch() {
        val onData = onWork().withWork { it.withTitle("Olio motore") }.backToSummary().backToForm()
        assertEquals(ClosureStep.Data, onData.step)
        assertNull(onData.workForm)
        assertNull(onData.keepPeriodicity)
        assertTrue(onData.createWork)
        val again = onData.withCheck(ClosureCheckResult.Ready(preview)).openWorkStep(true, usesHours = true)
        assertEquals("Olio", again.workForm?.title)
    }

    @Test
    fun aSecondTapSendsNothing() {
        val sending = onWork().started()
        assertNull(sending.workSubmission(usesHours = true))
        assertEquals(sending, sending.openWorkStep(false, usesHours = true))
        assertEquals(sending, sending.backToSummary())
        assertEquals(sending, sending.withWork { it.withTitle("x") })
        assertNull(sending.withWorkResult(closedResult()).workSubmission(usesHours = true))
    }

    @Test
    fun nothingIsSentFromTheSummary() {
        assertNull(onSummary().workSubmission(usesHours = true))
        assertNull(onWork().backToSummary().workSubmission(usesHours = true))
    }

    @Test
    fun aWrittenClosureClosesThePanel() {
        val state = onWork().started().withWorkResult(closedResult())
        assertTrue(state.closed)
        assertFalse(state.busy)
        assertEquals(ClosureStep.Work, state.step)
    }

    @Test
    fun aFailedCheckLeavesTheWorkStep() {
        val notOpen = onWork().started()
            .withWorkResult(CloseWithWorkResult.CheckFailed(ClosureCheckResult.NotOpen))
        assertEquals(ClosureBlock.NotOpen, notOpen.blocked)

        val invalid = onWork().started().withWorkResult(
            CloseWithWorkResult.CheckFailed(ClosureCheckResult.Invalid(listOf(ReadingError.DateInFuture))),
        )
        assertEquals(ClosureStep.Data, invalid.step)
        assertEquals(setOf(ReadingFormError.DateInFuture), invalid.form.errors)
        assertNull(invalid.workForm)
    }

    @Test
    fun aChoiceNoLongerValidGoesBackToTheSummary() {
        listOf(CloseWithWorkResult.ChoiceRequired, CloseWithWorkResult.NoNextDue(setOf(DueUnit.Hours)))
            .forEach { result ->
                val state = onWork().started().withWorkResult(result)
                assertEquals(ClosureStep.Confirm, state.step)
                assertTrue(state.failed)
                assertFalse(state.busy)
            }
    }

    @Test
    fun workErrorsAreShownOnTheFields() {
        val state = onWork().started().withWorkResult(
            CloseWithWorkResult.InvalidWork(listOf(WorkError(WorkErrorCode.TitleEmpty))),
        )
        assertEquals(ClosureStep.Work, state.step)
        assertEquals(setOf(WorkFormError.TitleEmpty), state.workForm?.errors)
        assertFalse(state.busy)
    }

    @Test
    fun workErrorsWithoutAFieldAreAFailure() {
        val state = onWork().started().withWorkResult(
            CloseWithWorkResult.InvalidWork(listOf(WorkError(WorkErrorCode.AttributeNameEmpty, 0))),
        )
        assertTrue(state.failed)
        assertFalse(state.busy)
    }

    @Test
    fun folderProblemsStayOnTheWorkStep() {
        val name = onWork().started().withWorkResult(
            CloseWithWorkResult.InvalidFolderName(listOf(FolderError.NameTooLong)),
        )
        assertEquals(ClosureStep.Work, name.step)
        assertEquals(ClosureWorkFailure.InvalidFolderName, name.workFailure)

        val system = onWork().started().withWorkResult(CloseWithWorkResult.SystemFolderMissing)
        assertEquals(ClosureStep.Work, system.step)
        assertEquals(ClosureWorkFailure.SystemFolderMissing, system.workFailure)
        assertFalse(system.busy)
    }

    @Test
    fun aRefusedWriteCanBeRetried() {
        val state = onWorkInA().started().withWorkResult(CloseWithWorkResult.Rejected)

        assertEquals(ClosureStep.Work, state.step)
        assertTrue(state.failed)
        assertEquals("Olio", state.send().work.title)
        assertEquals(inA, state.send().destination)
    }

    @Test
    fun aRefusedFolderGivesWayToTheNewOne() {
        val state = onWorkInA().started()
            .withWorkResult(CloseWithWorkResult.InvalidFolder(DestinationError.NotFound))

        assertEquals(ClosureStep.Work, state.step)
        assertEquals(ClosureWorkFailure.FolderGone, state.workFailure)
        assertFalse(state.failed)
        assertFalse(state.busy)
        assertEquals(newFolder, state.send().destination)
        // Typing does not dismiss the notice.
        assertEquals(ClosureWorkFailure.FolderGone, state.withWork { it.withTitle("x") }.workFailure)
    }

    @Test
    fun anExistingFolderCanBeChosenAndThenDropped() {
        val open = onWork().withTree(tree).toggleFolderPicker()
        assertTrue(open.pickingFolder)

        val chosen = open.selectDestination(inA)
        assertFalse(chosen.pickingFolder)
        assertEquals(inA, chosen.send().destination)
        assertEquals("a", chosen.selectedFolder?.name)

        assertEquals(newFolder, chosen.selectDestination(newFolder).send().destination)
    }

    @Test
    fun systemAndUnknownFoldersAreRefused() {
        val open = onWork().withTree(tree).toggleFolderPicker()

        assertEquals(open, open.selectDestination(WorkDestination.Existing("system")))
        assertEquals(open, open.selectDestination(WorkDestination.Existing("other")))
    }

    @Test
    fun nothingAboutTheFolderChangesWhileWriting() {
        val sending = onWork().withTree(tree).started()

        assertEquals(sending, sending.toggleFolderPicker())
        assertEquals(sending, sending.selectDestination(inA))
    }

    @Test
    fun theSummaryKeepsTheFolderAndTheDataDropIt() {
        val summary = onWorkInA().toggleFolderPicker().backToSummary()
        assertFalse(summary.pickingFolder)
        assertEquals(inA, summary.openWorkStep(true, usesHours = true).send().destination)

        val data = summary.backToForm()
        assertEquals(newFolder, data.destination)
        // The folders stay: the collector would not send the same tree again.
        assertEquals(summary.folders, data.folders)
    }

    @Test
    fun aFolderThatDisappearsGivesWayToTheNewOne() {
        val state = onWorkInA().withTree(treeWithoutA)

        assertEquals(newFolder, state.destination)
        assertEquals(ClosureWorkFailure.FolderGone, state.workFailure)
    }

    @Test
    fun whileWritingTheResultDecidesOnTheFolder() {
        val sending = onWorkInA().started().withTree(treeWithoutA)
        assertEquals(inA, sending.destination)
        assertNull(sending.workFailure)

        val refused = sending.withWorkResult(CloseWithWorkResult.Rejected)
        assertEquals(newFolder, refused.destination)
        assertEquals(ClosureWorkFailure.FolderGone, refused.workFailure)
    }

    @Test
    fun unreadableFoldersDoNotBlockTheSave() {
        val state = onWork().foldersLoading().foldersLoadFailed()

        assertTrue(state.foldersFailed)
        assertEquals(newFolder, state.send().destination)
        assertFalse(state.foldersLoading().foldersFailed)
    }

    @Test
    fun choosingAFolderClearsTheErrors() {
        val missing = onWork().withTree(tree).started()
            .withWorkResult(CloseWithWorkResult.SystemFolderMissing)
        assertNull(missing.selectDestination(inA).workFailure)

        val refused = onWork().withTree(tree).started().withWorkResult(CloseWithWorkResult.Rejected)
        assertFalse(refused.selectDestination(inA).failed)
    }

    @Test
    fun withoutACurrentFolderNoRowIsMarked() {
        val rows = workDestinations(tree, currentFolderId = null)

        assertFalse(rows.any { it.kind == DestinationKind.Current })
        assertEquals(
            listOf("pump", "a", "b"),
            rows.filter { it.kind == DestinationKind.Selectable }.map { it.folderId },
        )
    }
}

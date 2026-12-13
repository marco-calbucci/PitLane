package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.AttributeInput
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.LowerFlags
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkErrorCode
import it.marcocalbucci.pitlane.domain.usecase.CheckNewWorkResult
import it.marcocalbucci.pitlane.domain.usecase.CounterProposal
import it.marcocalbucci.pitlane.domain.usecase.NewWorkPreview
import it.marcocalbucci.pitlane.domain.usecase.SaveWorkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WorkFormTest {

    private val today = LocalDate.of(2026, 12, 13)
    private val now = Instant.parse("2026-12-13T10:00:00.000Z")

    private fun folder(id: String, parentId: String? = null, isSystem: Boolean = false) = Folder(
        id = id,
        motorcycleId = "moto",
        parentId = parentId,
        name = id,
        isSystem = isSystem,
        createdAt = now,
    )

    private fun reading(kmM: Long, hoursS: Long?) = OdometerReading(
        id = "reading",
        motorcycleId = "moto",
        readingDate = today,
        kmM = kmM,
        hoursS = hoursS,
        notes = null,
        source = ReadingSource.Manual,
        createdAt = now,
    )

    /** A form ready to be sent. */
    private fun form() = WorkFormState(today = today, title = "Pistone", km = "12500", loading = false)

    private val values = WorkInput(title = "Pistone", status = WorkStatus.Done, kmM = 12_500_000L)

    private val proposal = CounterProposal(
        input = ReadingInput(today, 12_500_000L),
        lower = LowerFlags(km = false, hours = false),
    )

    private fun ready(counterProposal: CounterProposal?) =
        CheckNewWorkResult.Ready(NewWorkPreview(values, counterProposal))

    private fun confirming() = form().started().withCheck(ready(proposal), dateTaken = false)

    private fun saved(): SaveWorkResult.Saved = SaveWorkResult.Saved(
        WorkWithAttributes(
            work = Work(
                id = "work",
                motorcycleId = "moto",
                folderId = "folder",
                title = "Pistone",
                notes = null,
                status = WorkStatus.Done,
                kmM = 12_500_000L,
                hoursS = null,
                workDate = null,
                archivedAt = null,
                createdAt = now,
            ),
            attributes = emptyList(),
        ),
    )

    // What "+" offers.
    @Test
    fun theAddButtonDependsOnTheFolder() {
        assertEquals(AddAction.NewFolder, addActionOf(null))
        assertEquals(AddAction.WorkOrFolder, addActionOf(folder("a")))
        assertEquals(AddAction.WorkOrFolder, addActionOf(folder("sub", parentId = "system")))
        assertEquals(AddAction.None, addActionOf(folder("system", isSystem = true)))
    }

    // Defaults and prefill.
    @Test
    fun aNewWorkStartsStillToDoAndWithoutADate() {
        val state = WorkFormState(today = today)

        assertEquals(WorkStatus.Todo, state.status)
        assertNull(state.date)
        assertFalse(state.addReading)
        assertFalse(state.canProceed)
    }

    @Test
    fun kmAndHoursArePrefilledFromTheCurrentReadings() {
        val current = reading(kmM = 12_430_000L, hoursS = 772_200L)
        val state = WorkFormState(today = today).prefilled(CurrentReadings(current, current), usesHours = true)

        assertEquals("12430", state.km)
        assertEquals("214,5", state.hours)
        assertTrue(state.canProceed)
    }

    @Test
    fun hoursAreNotPrefilledWhenTheMotorcycleDoesNotUseThem() {
        val current = reading(kmM = 12_430_000L, hoursS = 772_200L)
        val state = WorkFormState(today = today).prefilled(CurrentReadings(current, current), usesHours = false)

        assertEquals("", state.hours)
    }

    @Test
    fun withoutReadingsTheFieldsStayEmpty() {
        val state = WorkFormState(today = today).prefilled(CurrentReadings.Empty, usesHours = true)

        assertEquals("", state.km)
        assertEquals("", state.hours)
        assertFalse(state.loading)
    }

    // Parsing and validation.
    @Test
    fun theFieldsBecomeADomainInput() {
        val state = form()
            .withStatus(WorkStatus.InProgress)
            .withDate(today.plusDays(3))
            .withHours("12,5")
            .withNotes("nota")

        assertEquals(
            WorkParse.Valid(
                WorkInput(
                    title = "Pistone",
                    notes = "nota",
                    status = WorkStatus.InProgress,
                    kmM = 12_500_000L,
                    hoursS = 45_000L,
                    workDate = today.plusDays(3),
                ),
            ),
            state.parse(usesHours = true),
        )
    }

    @Test
    fun emptyKmGoToTheDomainAsMissing() {
        val parsed = form().withKm("").parse(usesHours = false) as WorkParse.Valid

        assertNull(parsed.input.kmM)
    }

    @Test
    fun hoursAreIgnoredWhenTheMotorcycleDoesNotUseThem() {
        val parsed = form().copy(hours = "12").parse(usesHours = false) as WorkParse.Valid

        assertNull(parsed.input.hoursS)
    }

    @Test
    fun wrongHoursAreShownTogetherWithTheOtherErrors() {
        val state = form().withTitle(" ").withKm("").withHours(",")

        assertEquals(
            WorkParse.Invalid(
                setOf(WorkFormError.TitleEmpty, WorkFormError.KmEmpty, WorkFormError.HoursInvalid),
            ),
            state.parse(usesHours = true),
        )
    }

    @Test
    fun theDateCanBeRemoved() {
        assertNull(form().withDate(today).withDate(null).date)
    }

    @Test
    fun theDomainErrorsAreShownOnTheirFields() {
        val result = CheckNewWorkResult.Invalid(
            listOf(WorkError(WorkErrorCode.TitleTooLong), WorkError(WorkErrorCode.KmMissing)),
        )
        val state = form().started().withCheck(result, dateTaken = false)

        assertEquals(setOf(WorkFormError.TitleTooLong, WorkFormError.KmEmpty), state.errors)
        assertTrue(state.canProceed)
        assertEquals(setOf(WorkFormError.KmEmpty), state.withTitle("Altro").errors)
    }

    // Step 2.
    @Test
    fun withAProposalThePanelAsksForConfirmationWithTheSwitchOff() {
        val state = confirming()

        assertEquals(WorkConfirmation(values, proposal, dateTaken = false), state.confirmation)
        assertFalse(state.addReading)
        assertFalse(state.busy)
        assertFalse(state.canProceed)
        assertTrue(state.canConfirm)
    }

    @Test
    fun aDateAlreadyTakenIsReportedWithTheProposal() {
        val state = form().started().withCheck(ready(proposal), dateTaken = true)

        assertEquals(true, state.confirmation?.dateTaken)
    }

    @Test
    fun withoutAProposalThereIsNoSecondStepAndThePanelStaysBusy() {
        val state = form().started().withCheck(ready(null), dateTaken = false)

        assertNull(state.confirmation)
        assertTrue(state.busy)
        assertFalse(state.canProceed)
    }

    @Test
    fun goingBackKeepsTheValuesAndResetsTheSwitch() {
        val state = confirming().withAddReading(true).back()

        assertNull(state.confirmation)
        assertFalse(state.addReading)
        assertEquals("Pistone", state.title)
        assertEquals("12500", state.km)
        assertFalse(state.started().withCheck(ready(proposal), dateTaken = false).addReading)
    }

    // Double tap.
    @Test
    fun nothingCanBeSentOrChangedWhileBusy() {
        val step1 = form().started()
        assertFalse(step1.canProceed)
        assertEquals(step1, step1.withTitle("Altro"))

        val step2 = confirming().withAddReading(true).started()
        assertFalse(step2.canConfirm)
        assertEquals(step2, step2.back())
        assertEquals(step2, step2.withAddReading(false))
    }

    // Outcomes.
    @Test
    fun aSavedWorkClosesThePanelAndCannotBeSentAgain() {
        val state = confirming().started().finished(saved())

        assertTrue(state.saved)
        assertFalse(state.canConfirm)
        assertFalse(state.canProceed)
    }

    @Test
    fun everyCheckFailureHasItsMessage() {
        val expected = listOf(
            CheckNewWorkResult.MotorcycleNotFound to WorkFormFailure.MotorcycleGone,
            CheckNewWorkResult.InvalidFolder(DestinationError.SystemFolder) to WorkFormFailure.FolderGone,
        )

        expected.forEach { (result, failure) ->
            val state = form().started().withCheck(result, dateTaken = false)
            assertEquals(failure, state.failure)
            assertFalse(state.canProceed)
            // Editing does not clear a blocking failure.
            assertEquals(failure, state.withTitle("Altro").failure)
        }
    }

    @Test
    fun everySaveFailureHasItsMessage() {
        val expected = listOf(
            SaveWorkResult.MotorcycleNotFound to WorkFormFailure.MotorcycleGone,
            SaveWorkResult.InvalidFolder(DestinationError.SystemFolder) to WorkFormFailure.FolderGone,
            SaveWorkResult.Rejected to WorkFormFailure.Rejected,
            SaveWorkResult.WorkNotFound to WorkFormFailure.Unexpected,
            null to WorkFormFailure.Unexpected,
        )

        expected.forEach { (result, failure) ->
            val state = confirming().started().finished(result)
            assertEquals(failure, state.failure)
            assertFalse(state.saved)
            assertEquals(!failure.blocking, state.canConfirm)
        }
    }

    @Test
    fun invalidValuesAtSaveTimeGoBackToTheFields() {
        val result = SaveWorkResult.Invalid(listOf(WorkError(WorkErrorCode.TitleEmpty)))
        val state = confirming().withAddReading(true).started().finished(result)

        assertNull(state.confirmation)
        assertFalse(state.addReading)
        assertEquals(setOf(WorkFormError.TitleEmpty), state.errors)
    }

    @Test
    fun anErrorWithoutAFieldIsAnUnexpectedFailure() {
        val result = SaveWorkResult.Invalid(listOf(WorkError(WorkErrorCode.AttributeNameEmpty, 0)))
        val state = form().started().finished(result)

        assertEquals(WorkFormFailure.Unexpected, state.failure)
        assertTrue(state.canProceed)
    }

    // Edit.
    private fun existing() = WorkWithAttributes(
        work = Work(
            id = "work",
            motorcycleId = "moto",
            folderId = "folder",
            title = "Pistone",
            notes = "nota",
            status = WorkStatus.InProgress,
            kmM = 12_430_499L,
            hoursS = 772_323L,
            workDate = today,
            archivedAt = null,
            createdAt = now,
        ),
        attributes = listOf(
            WorkAttribute("b", "work", "Gioco", AttributeValue.NumberValue(0.05), "mm", position = 1),
            WorkAttribute("a", "work", "Marca", AttributeValue.TextValue("X"), null, position = 0),
        ),
    )

    private fun editing(usesHours: Boolean = true) = WorkFormState(today = today).loaded(existing(), usesHours)

    private fun WorkFormState.input(usesHours: Boolean = true) = (parse(usesHours) as WorkParse.Valid).input

    @Test
    fun anEditOpensWithTheStoredValues() {
        val state = editing()

        assertEquals("Pistone", state.title)
        assertEquals("nota", state.notes)
        assertEquals(WorkStatus.InProgress, state.status)
        assertEquals(today, state.date)
        assertEquals("12430", state.km)
        assertEquals("214,5", state.hours)
        assertTrue(state.canProceed)
    }

    @Test
    fun untouchedKmAndHoursKeepTheExactStoredValues() {
        val input = editing().withTitle("Altro").input()

        assertEquals(12_430_499L, input.kmM)
        assertEquals(772_323L, input.hoursS)
    }

    @Test
    fun changedKmAndHoursAreTheTypedOnes() {
        val input = editing().withKm("12431").withHours("215").input()

        assertEquals(12_431_000L, input.kmM)
        assertEquals(774_000L, input.hoursS)
    }

    @Test
    fun removedHoursAreSentAsMissing() {
        assertNull(editing().withHours("").input().hoursS)
    }

    @Test
    fun withoutHoursOnTheMotorcycleNoneAreSent() {
        val state = editing(usesHours = false)

        assertEquals("", state.hours)
        assertNull(state.input(usesHours = false).hoursS)
    }

    @Test
    fun theAttributesAreSentBackWithTheirIdsInOrder() {
        assertEquals(
            listOf(
                AttributeInput("a", "Marca", AttributeValue.TextValue("X"), null),
                AttributeInput("b", "Gioco", AttributeValue.NumberValue(0.05), "mm"),
            ),
            editing().input().attributes,
        )
    }

    @Test
    fun aMissingWorkBlocksTheEdit() {
        val state = WorkFormState(today = today).loaded(null, usesHours = true)

        assertEquals(WorkFormFailure.WorkGone, state.failure)
        assertNull(state.original)
        assertFalse(state.loading)
        assertFalse(state.canProceed)
    }

    @Test
    fun aFailedLoadBlocksTheEdit() {
        val state = WorkFormState(today = today).loadFailed(WorkFormFailure.LoadFailed)

        assertFalse(state.canProceed)
    }

    @Test
    fun everyUpdateOutcomeIsShown() {
        val sending = editing().started()

        assertTrue(sending.finished(SaveWorkResult.Saved(existing())).saved)
        assertEquals(WorkFormFailure.WorkGone, sending.finished(SaveWorkResult.WorkNotFound).failure)
        assertEquals(WorkFormFailure.MotorcycleGone, sending.finished(SaveWorkResult.MotorcycleNotFound).failure)
        assertEquals(WorkFormFailure.Rejected, sending.finished(SaveWorkResult.Rejected).failure)
        assertEquals(WorkFormFailure.Unexpected, sending.finished(null).failure)
        assertEquals(
            setOf(WorkFormError.TitleEmpty),
            sending.finished(SaveWorkResult.Invalid(listOf(WorkError(WorkErrorCode.TitleEmpty)))).errors,
        )
    }
}

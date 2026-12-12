package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.testFolder
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.AttributeInput
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkErrorCode
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** CheckNewWork, CreateWork, UpdateWork, the quick changes and the observers, with in-memory repositories. */
class WorkUseCasesTest {
    private val today = TEST_TODAY // 01-12-2026
    private val time = FixedTimeProvider()

    // moto-1 uses hours, moto-2 does not.
    private val motorcycles = FakeMotorcycleRepository(
        listOf(
            testMotorcycle("moto-1", usesHours = true),
            testMotorcycle("moto-2", usesHours = false),
        ),
    )

    // moto-1: sys (system) > sub | f1 | f2        moto-2: other
    private val sys = testFolder("sys", name = "Manutenzioni", isSystem = true)
    private val sub = testFolder("sub", parentId = "sys", name = "Tagliandi")
    private val f1 = testFolder("f1", name = "Motore")
    private val f2 = testFolder("f2", name = "Telaio")
    private val other = testFolder("other", motorcycleId = "moto-2", name = "Altra moto")
    private val folders = FakeFolderRepository(listOf(sys, sub, f1, f2, other))

    private val archivedAt = Instant.parse("2026-11-20T08:00:00Z")

    private fun input(
        title: String = "Cambio olio",
        status: WorkStatus = WorkStatus.Todo,
        kmM: Long? = 5_000_000L,
        hoursS: Long? = null,
        workDate: LocalDate? = null,
        notes: String? = null,
        attributes: List<AttributeInput> = emptyList(),
    ) = WorkInput(title, notes, status, kmM, hoursS, workDate, attributes)

    private fun textInput(name: String, text: String, id: String? = null) =
        AttributeInput(id = id, name = name, value = AttributeValue.TextValue(text))

    private fun textAttribute(id: String, workId: String, name: String, text: String, position: Int) =
        WorkAttribute(id, workId, name, AttributeValue.TextValue(text), null, position)

    private fun stored(work: Work, vararg attributes: WorkAttribute) = WorkWithAttributes(work, attributes.toList())

    private fun checkNewWork(odometer: FakeOdometerRepository = FakeOdometerRepository()) =
        CheckNewWork(motorcycles, folders, odometer, time)

    private fun createWork(works: FakeWorkRepository, odometer: FakeOdometerRepository = FakeOdometerRepository()) =
        CreateWork(checkNewWork(odometer), works, SequentialIdGenerator(), time)

    private fun updateWork(works: FakeWorkRepository) =
        UpdateWork(motorcycles, works, SequentialIdGenerator(), time)

    // --- CheckNewWork ---

    @Test
    fun checkReturnsTheNormalizedValuesAndWritesNothing() = runBlocking {
        val odometer = FakeOdometerRepository()

        val result = checkNewWork(odometer)("moto-1", "f1", input(title = "  Cambio olio ", notes = "  "))

        val ready = result as CheckNewWorkResult.Ready
        assertEquals("Cambio olio", ready.preview.values.title)
        assertNull(ready.preview.values.notes)
        assertTrue(odometer.all.isEmpty())
    }

    @Test
    fun checkRejectsInvalidInput() = runBlocking {
        val result = checkNewWork()("moto-1", "f1", input(title = " ", kmM = null))

        assertEquals(
            CheckNewWorkResult.Invalid(
                listOf(WorkError(WorkErrorCode.TitleEmpty), WorkError(WorkErrorCode.KmMissing)),
            ),
            result,
        )
    }

    @Test
    fun checkRejectsHoursForAMotorcycleThatDoesNotUseThem() = runBlocking {
        val result = checkNewWork()("moto-2", "other", input(hoursS = 3_600L))

        assertEquals(
            CheckNewWorkResult.Invalid(listOf(WorkError(WorkErrorCode.HoursNotAllowed))),
            result,
        )
    }

    @Test
    fun checkOnAMissingMotorcycleReportsIt() = runBlocking {
        assertEquals(CheckNewWorkResult.MotorcycleNotFound, checkNewWork()("missing", "f1", input()))
    }

    @Test
    fun aWorkNeedsARealNotSystemFolderOfTheSameMotorcycle() = runBlocking {
        assertEquals(
            CheckNewWorkResult.InvalidFolder(DestinationError.NotFound),
            checkNewWork()("moto-1", "missing", input()),
        )
        assertEquals(
            CheckNewWorkResult.InvalidFolder(DestinationError.SystemFolder),
            checkNewWork()("moto-1", "sys", input()),
        )
        assertEquals(
            CheckNewWorkResult.InvalidFolder(DestinationError.OtherMotorcycle),
            checkNewWork()("moto-1", "other", input()),
        )
        assertTrue(checkNewWork()("moto-1", "sub", input()) is CheckNewWorkResult.Ready)
    }

    @Test
    fun withNoReadingsAWorkInProgressOffersAProposalWithTodayAsDate() = runBlocking {
        val result = checkNewWork()("moto-1", "f1", input(status = WorkStatus.InProgress, kmM = 5_000_000L))

        val proposal = (result as CheckNewWorkResult.Ready).preview.counterProposal
        assertNotNull(proposal)
        assertEquals(today, proposal!!.input.readingDate)
        assertEquals(5_000_000L, proposal.input.kmM)
    }

    @Test
    fun theProposalUsesTheDateOfTheWorkAndItsHours() = runBlocking {
        val odometer = FakeOdometerRepository(
            listOf(testReading("a", today.minusDays(10), 5_000_000L, hoursS = 36_000L)),
        )

        val result = checkNewWork(odometer)(
            "moto-1",
            "f1",
            input(status = WorkStatus.Done, kmM = 5_100_000L, hoursS = 40_000L, workDate = today.minusDays(3)),
        )

        val proposal = (result as CheckNewWorkResult.Ready).preview.counterProposal
        assertNotNull(proposal)
        assertEquals(today.minusDays(3), proposal!!.input.readingDate)
        assertEquals(5_100_000L, proposal.input.kmM)
        assertEquals(40_000L, proposal.input.hoursS)
    }

    @Test
    fun withoutAWorkDateTheProposalUsesToday() = runBlocking {
        val odometer = FakeOdometerRepository(listOf(testReading("a", today.minusDays(10), 5_000_000L)))

        val result = checkNewWork(odometer)("moto-1", "f1", input(status = WorkStatus.Done, kmM = 5_200_000L))

        val proposal = (result as CheckNewWorkResult.Ready).preview.counterProposal
        assertEquals(today, proposal?.input?.readingDate)
    }

    @Test
    fun aWorkStillToDoNeverGetsAProposal() = runBlocking {
        val noReadings = checkNewWork()("moto-1", "f1", input(status = WorkStatus.Todo))
        assertNull((noReadings as CheckNewWorkResult.Ready).preview.counterProposal)

        val odometer = FakeOdometerRepository(listOf(testReading("a", today.minusDays(10), 5_000_000L)))
        val higherKm = checkNewWork(odometer)("moto-1", "f1", input(status = WorkStatus.Todo, kmM = 6_000_000L))
        assertNull((higherKm as CheckNewWorkResult.Ready).preview.counterProposal)
    }

    @Test
    fun aFutureDateGetsNoProposal() = runBlocking {
        val result = checkNewWork()(
            "moto-1",
            "f1",
            input(status = WorkStatus.Done, workDate = today.plusDays(1)),
        )

        assertNull((result as CheckNewWorkResult.Ready).preview.counterProposal)
    }

    @Test
    fun noProposalWhenTheWorkDoesNotAdvanceTheCounter() = runBlocking {
        val odometer = FakeOdometerRepository(listOf(testReading("a", today, 5_000_000L)))

        // Older date and fewer km than the current reading: a normal past work.
        val result = checkNewWork(odometer)(
            "moto-1",
            "f1",
            input(status = WorkStatus.Done, kmM = 4_000_000L, workDate = today.minusDays(5)),
        )

        assertNull((result as CheckNewWorkResult.Ready).preview.counterProposal)
    }

    // --- CreateWork ---

    @Test
    fun createBuildsTheWorkWithAttributesInOrder() = runBlocking {
        val works = FakeWorkRepository()

        val result = createWork(works)(
            "moto-1",
            "f1",
            input(
                title = " Cambio olio ",
                status = WorkStatus.InProgress,
                notes = " Olio sintetico ",
                attributes = listOf(textInput("Olio", "Castrol"), textInput("Filtro", "Hiflo")),
            ),
        )

        val saved = result as SaveWorkResult.Saved
        val work = saved.entry.work
        assertEquals("id-1", work.id)
        assertEquals("moto-1", work.motorcycleId)
        assertEquals("f1", work.folderId)
        assertEquals("Cambio olio", work.title)
        assertEquals("Olio sintetico", work.notes)
        assertEquals(WorkStatus.InProgress, work.status)
        assertEquals(5_000_000L, work.kmM)
        assertNull(work.archivedAt)
        assertEquals(TEST_NOW, work.createdAt)
        assertEquals(listOf("Olio", "Filtro"), saved.entry.attributes.map { it.name })
        assertEquals(listOf(0, 1), saved.entry.attributes.map { it.position })
        assertTrue(saved.entry.attributes.all { it.workId == work.id })
        assertNull(saved.reading)
        assertEquals(listOf("create:id-1"), works.writes)
        assertEquals(listOf(work.id), works.all.map { it.id })
    }

    @Test
    fun createWithTheProposedReadingWritesAManualReadingInTheSameCall() = runBlocking {
        val odometer = FakeOdometerRepository()
        val works = FakeWorkRepository(odometer = odometer)

        val result = createWork(works, odometer)(
            "moto-1",
            "f1",
            input(status = WorkStatus.Done, kmM = 5_000_000L, workDate = today.minusDays(1)),
            addProposedReading = true,
        )

        val reading = (result as SaveWorkResult.Saved).reading
        assertNotNull(reading)
        assertEquals(ReadingSource.Manual, reading!!.source)
        assertEquals(today.minusDays(1), reading.readingDate)
        assertEquals(5_000_000L, reading.kmM)
        assertEquals(TEST_NOW, reading.createdAt)
        assertEquals(listOf(reading), works.createdReadings)
        assertEquals(listOf(reading), odometer.all)
    }

    @Test
    fun createWithoutTheSwitchNeverWritesAReading() = runBlocking {
        val odometer = FakeOdometerRepository()
        val works = FakeWorkRepository(odometer = odometer)

        val result = createWork(works, odometer)("moto-1", "f1", input(status = WorkStatus.Done))

        assertNull((result as SaveWorkResult.Saved).reading)
        assertTrue(works.createdReadings.isEmpty())
        assertTrue(odometer.all.isEmpty())
    }

    @Test
    fun createWithTheSwitchOnAWorkToDoWritesNoReading() = runBlocking {
        val odometer = FakeOdometerRepository()
        val works = FakeWorkRepository(odometer = odometer)

        val result = createWork(works, odometer)("moto-1", "f1", input(status = WorkStatus.Todo), addProposedReading = true)

        assertNull((result as SaveWorkResult.Saved).reading)
        assertTrue(odometer.all.isEmpty())
    }

    @Test
    fun createRefusesInvalidInputAndBadFoldersWithoutWriting() = runBlocking {
        val works = FakeWorkRepository()

        assertEquals(
            SaveWorkResult.Invalid(listOf(WorkError(WorkErrorCode.TitleEmpty))),
            createWork(works)("moto-1", "f1", input(title = "  ")),
        )
        assertEquals(
            SaveWorkResult.InvalidFolder(DestinationError.SystemFolder),
            createWork(works)("moto-1", "sys", input()),
        )
        assertEquals(SaveWorkResult.MotorcycleNotFound, createWork(works)("missing", "f1", input()))
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun createReportsARejectedWrite() = runBlocking {
        val works = FakeWorkRepository()
        works.rejectWrites = true

        assertEquals(SaveWorkResult.Rejected, createWork(works)("moto-1", "f1", input()))
        assertTrue(works.all.isEmpty())
    }

    @Test
    fun newAttributesMustHaveNoId() = runBlocking {
        val works = FakeWorkRepository()

        try {
            createWork(works)("moto-1", "f1", input(attributes = listOf(textInput("Olio", "Castrol", id = "x"))))
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertTrue(works.writes.isEmpty())
        }
    }

    // --- UpdateWork ---

    @Test
    fun updateChangesTheFieldsButNotFolderArchiveOrCreationTime() = runBlocking {
        val old = testWork("w1", "f1", archivedAt = archivedAt, createdAt = TEST_NOW.minusSeconds(86_400))
        val works = FakeWorkRepository(listOf(stored(old)))

        val result = updateWork(works)(
            "w1",
            input(title = " Cambio olio e filtro ", status = WorkStatus.Done, kmM = 5_100_000L, notes = "Fatto"),
        )

        val work = (result as SaveWorkResult.Saved).entry.work
        assertEquals("Cambio olio e filtro", work.title)
        assertEquals(WorkStatus.Done, work.status)
        assertEquals(5_100_000L, work.kmM)
        assertEquals("Fatto", work.notes)
        val persisted = works.find("w1")!!.work
        assertEquals("f1", persisted.folderId)
        assertEquals(archivedAt, persisted.archivedAt)
        assertEquals(old.createdAt, persisted.createdAt)
        assertEquals(listOf("update:w1"), works.writes)
    }

    @Test
    fun updateMatchesAttributesById() = runBlocking {
        val old = testWork("w1", "f1")
        val works = FakeWorkRepository(
            listOf(
                stored(
                    old,
                    textAttribute("a-1", "w1", "Olio", "Castrol", 0),
                    textAttribute("a-2", "w1", "Filtro", "Hiflo", 1),
                ),
            ),
        )

        // Keeps a-1 (new text), drops a-2, adds a new one.
        val result = updateWork(works)(
            "w1",
            input(attributes = listOf(textInput("Olio", "Motul", id = "a-1"), textInput("Candela", "NGK"))),
        )

        val attributes = (result as SaveWorkResult.Saved).entry.attributes
        assertEquals(listOf("a-1", "id-1"), attributes.map { it.id })
        assertEquals(listOf("Olio", "Candela"), attributes.map { it.name })
        assertEquals(listOf(0, 1), attributes.map { it.position })
        assertEquals(AttributeValue.TextValue("Motul"), attributes.first().value)
        assertEquals(attributes, works.find("w1")!!.attributes)
    }

    @Test
    fun updateKeepsTheStoredHoursWhenTheMotorcycleDoesNotUseThem() = runBlocking {
        val old = testWork("w1", "other", hoursS = 36_000L, motorcycleId = "moto-2")
        val works = FakeWorkRepository(listOf(stored(old)))

        val result = updateWork(works)("w1", input(hoursS = null))

        assertEquals(36_000L, (result as SaveWorkResult.Saved).entry.work.hoursS)
        assertEquals(
            SaveWorkResult.Invalid(listOf(WorkError(WorkErrorCode.HoursNotAllowed))),
            updateWork(works)("w1", input(hoursS = 7_200L)),
        )
    }

    @Test
    fun updateAnUnknownWorkInvalidInputOrARejectedWrite() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))

        assertEquals(SaveWorkResult.WorkNotFound, updateWork(works)("missing", input()))
        assertEquals(
            SaveWorkResult.Invalid(listOf(WorkError(WorkErrorCode.KmMissing))),
            updateWork(works)("w1", input(kmM = null)),
        )
        assertTrue(works.writes.isEmpty())

        works.rejectWrites = true
        assertEquals(SaveWorkResult.Rejected, updateWork(works)("w1", input()))
    }

    @Test
    fun updateWithAnAttributeIdOfAnotherWorkIsAProgrammingError() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))

        try {
            updateWork(works)("w1", input(attributes = listOf(textInput("Olio", "Castrol", id = "foreign"))))
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertTrue(works.writes.isEmpty())
        }
    }

    // --- SetWorkStatus ---

    @Test
    fun theStatusChangesFreelyInAnyDirection() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1", status = WorkStatus.Done))))
        val setStatus = SetWorkStatus(works, time)

        assertEquals(ChangeWorkResult.Changed, setStatus("w1", WorkStatus.Todo))
        assertEquals(WorkStatus.Todo, works.find("w1")?.work?.status)
        assertEquals(ChangeWorkResult.Changed, setStatus("w1", WorkStatus.InProgress))
        assertEquals(WorkStatus.InProgress, works.find("w1")?.work?.status)
        assertEquals(listOf("status:w1", "status:w1"), works.writes)
    }

    @Test
    fun theSameStatusWritesNothing() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1", status = WorkStatus.Done))))

        assertEquals(ChangeWorkResult.Changed, SetWorkStatus(works, time)("w1", WorkStatus.Done))
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun theStatusReportsAMissingWorkAndARejectedWrite() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))
        val setStatus = SetWorkStatus(works, time)

        assertEquals(ChangeWorkResult.WorkNotFound, setStatus("missing", WorkStatus.Done))

        works.rejectWrites = true
        assertEquals(ChangeWorkResult.Rejected, setStatus("w1", WorkStatus.Done))
        assertEquals(WorkStatus.Todo, works.find("w1")?.work?.status)
    }

    // --- MoveWork ---

    @Test
    fun aWorkMovesToAnotherFolderEvenWhenArchived() = runBlocking {
        val works = FakeWorkRepository(
            listOf(stored(testWork("w1", "f1"), ), stored(testWork("w2", "f1", archivedAt = archivedAt))),
        )
        val moveWork = MoveWork(works, folders, time)

        assertEquals(ChangeWorkResult.Changed, moveWork("w1", "f2"))
        assertEquals(ChangeWorkResult.Changed, moveWork("w2", "sub"))
        assertEquals("f2", works.find("w1")?.work?.folderId)
        assertEquals("sub", works.find("w2")?.work?.folderId)
        assertEquals(archivedAt, works.find("w2")?.work?.archivedAt)
    }

    @Test
    fun moveToTheCurrentFolderWritesNothing() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))

        assertEquals(ChangeWorkResult.Changed, MoveWork(works, folders, time)("w1", "f1"))
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun aWorkCannotGoInTheSystemFolderOrOutsideItsMotorcycle() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))
        val moveWork = MoveWork(works, folders, time)

        assertEquals(ChangeWorkResult.InvalidDestination(DestinationError.SystemFolder), moveWork("w1", "sys"))
        assertEquals(ChangeWorkResult.InvalidDestination(DestinationError.OtherMotorcycle), moveWork("w1", "other"))
        assertEquals(ChangeWorkResult.InvalidDestination(DestinationError.NotFound), moveWork("w1", "missing"))
        assertEquals("f1", works.find("w1")?.work?.folderId)
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun moveReportsAMissingWorkAndARejectedWrite() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))
        val moveWork = MoveWork(works, folders, time)

        assertEquals(ChangeWorkResult.WorkNotFound, moveWork("missing", "f2"))

        works.rejectWrites = true
        assertEquals(ChangeWorkResult.Rejected, moveWork("w1", "f2"))
        assertEquals("f1", works.find("w1")?.work?.folderId)
    }

    // --- ArchiveWork and RestoreWork ---

    @Test
    fun archiveStoresTheCurrentTimeAndKeepsTheFolder() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))

        assertEquals(ChangeWorkResult.Changed, ArchiveWork(works, time)("w1"))

        val work = works.find("w1")!!.work
        assertEquals(TEST_NOW, work.archivedAt)
        assertEquals("f1", work.folderId)
        assertEquals(listOf("archive:w1"), works.writes)
    }

    @Test
    fun archivingTwiceKeepsTheFirstArchiveTimeAndWritesOnce() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))
        val archive = ArchiveWork(works, time)

        archive("w1")
        time.instant = TEST_NOW.plusSeconds(3_600)
        assertEquals(ChangeWorkResult.Changed, archive("w1"))

        assertEquals(TEST_NOW, works.find("w1")?.work?.archivedAt)
        assertEquals(listOf("archive:w1"), works.writes)
    }

    @Test
    fun restoreClearsTheArchiveAndLeavesTheWorkInItsFolder() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f2", archivedAt = archivedAt))))

        assertEquals(ChangeWorkResult.Changed, RestoreWork(works, time)("w1"))

        val work = works.find("w1")!!.work
        assertNull(work.archivedAt)
        assertEquals("f2", work.folderId)
        assertEquals(listOf("archive:w1"), works.writes)
    }

    @Test
    fun restoringAWorkThatIsNotArchivedWritesNothing() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))

        assertEquals(ChangeWorkResult.Changed, RestoreWork(works, time)("w1"))
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun archiveAndRestoreReportAMissingWork() = runBlocking {
        val works = FakeWorkRepository()

        assertEquals(ChangeWorkResult.WorkNotFound, ArchiveWork(works, time)("missing"))
        assertEquals(ChangeWorkResult.WorkNotFound, RestoreWork(works, time)("missing"))
    }

    @Test
    fun archiveAndRestoreReportARejectedWrite() = runBlocking {
        val works = FakeWorkRepository(
            listOf(stored(testWork("w1", "f1")), stored(testWork("w2", "f1", archivedAt = archivedAt))),
        )
        works.rejectWrites = true

        assertEquals(ChangeWorkResult.Rejected, ArchiveWork(works, time)("w1"))
        assertEquals(ChangeWorkResult.Rejected, RestoreWork(works, time)("w2"))
        assertNull(works.find("w1")?.work?.archivedAt)
        assertEquals(archivedAt, works.find("w2")?.work?.archivedAt)
        assertTrue(works.writes.isEmpty())
    }

    // --- Observers ---

    @Test
    fun folderContentListsSubfoldersAndTheNewestWorksWithoutTheArchivedOnes() = runBlocking {
        val works = FakeWorkRepository(
            listOf(
                stored(testWork("old", "f1", createdAt = TEST_NOW.minusSeconds(3_600))),
                stored(testWork("new", "f1", createdAt = TEST_NOW)),
                stored(testWork("archived", "f1", archivedAt = archivedAt)),
                stored(testWork("elsewhere", "f2")),
            ),
        )

        val content = ObserveFolderContent(folders, works)("moto-1", "f1").first()

        assertEquals("f1", content?.folder?.id)
        assertEquals(listOf("f1"), content?.path?.map { it.id })
        assertEquals(listOf("new", "old"), content?.works?.map { it.id })
        assertTrue(content?.subfolders?.isEmpty() == true)
    }

    @Test
    fun theRootShowsTheSystemFolderFirstAndNeverHasWorks() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))

        val content = ObserveFolderContent(folders, works)("moto-1", null).first()

        assertNull(content?.folder)
        assertTrue(content?.path?.isEmpty() == true)
        assertTrue(content?.works?.isEmpty() == true)
        assertEquals(listOf("sys", "f1", "f2"), content?.subfolders?.map { it.id })
    }

    @Test
    fun folderContentOfAMissingFolderOrAnotherMotorcycleIsNull() = runBlocking {
        val works = FakeWorkRepository()
        val observe = ObserveFolderContent(folders, works)

        assertNull(observe("moto-1", "missing").first())
        assertNull(observe("moto-1", "other").first())
    }

    @Test
    fun workDetailCarriesThePathFromTheRoot() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "sub"))))

        val detail = ObserveWorkDetail(folders, works)("moto-1", "w1").first()

        assertEquals("w1", detail?.entry?.id)
        assertEquals(listOf("sys", "sub"), detail?.path?.map { it.id })
    }

    @Test
    fun workDetailIsNullForAMissingWorkOrAnotherMotorcycle() = runBlocking {
        val works = FakeWorkRepository(listOf(stored(testWork("w1", "f1"))))
        val observe = ObserveWorkDetail(folders, works)

        assertNull(observe("moto-1", "missing").first())
        assertNull(observe("moto-2", "w1").first())
    }

    @Test
    fun archivedWorksComeLastArchivedFirst() = runBlocking {
        val works = FakeWorkRepository(
            listOf(
                stored(testWork("older", "f1", archivedAt = archivedAt)),
                stored(testWork("newer", "f2", archivedAt = archivedAt.plusSeconds(60))),
                stored(testWork("live", "f1")),
            ),
        )

        val archived = ObserveArchivedWorks(works)("moto-1").first()

        assertEquals(listOf("newer", "older"), archived.map { it.id })
    }

    @Test
    fun pendingWorksAreTheUnfinishedNotArchivedOnesNewestFirst() = runBlocking {
        val works = FakeWorkRepository(
            listOf(
                stored(testWork("todo-old", "f1", status = WorkStatus.Todo, createdAt = TEST_NOW.minusSeconds(60))),
                stored(testWork("progress-new", "f1", status = WorkStatus.InProgress, createdAt = TEST_NOW)),
                stored(testWork("done", "f1", status = WorkStatus.Done)),
                stored(testWork("archived", "f1", status = WorkStatus.Todo, archivedAt = archivedAt)),
            ),
        )

        val pending = ObservePendingWorks(works)("moto-1").first()

        assertEquals(listOf("progress-new", "todo-old"), pending.map { it.id })
    }
}

package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeMaintenanceRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.hoursDue
import it.marcocalbucci.pitlane.domain.fakes.kmDue
import it.marcocalbucci.pitlane.domain.fakes.testFolder
import it.marcocalbucci.pitlane.domain.fakes.testMaintenance
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.LinkedWork
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.WorkInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderError
import it.marcocalbucci.pitlane.domain.rules.WorkError
import it.marcocalbucci.pitlane.domain.rules.WorkErrorCode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloseMaintenanceWithWorkTest {
    private val time = FixedTimeProvider()
    private val motorcycles = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1", usesHours = true)))

    private val sys = testFolder("sys", name = "Manutenzioni", isSystem = true)
    private val sub = testFolder("sub", parentId = "sys", name = "Tagliandi")
    private val f1 = testFolder("f1", name = "Motore")
    private val other = testFolder("other", motorcycleId = "moto-2", name = "Altra moto")

    private val closure = ClosureInput(TEST_TODAY, 10_000_000L)

    private class Setup(
        entry: MaintenanceWithDues,
        folderList: List<Folder>,
        motorcycles: FakeMotorcycleRepository,
        time: FixedTimeProvider,
    ) {
        val odometer = FakeOdometerRepository()
        val maintenances = FakeMaintenanceRepository(odometer, listOf(entry))
        val folders = FakeFolderRepository(folderList)
        val works = FakeWorkRepository(maintenances = maintenances)
        val check = CheckClosure(motorcycles, maintenances, odometer, time)
        val close = CloseMaintenanceWithWork(
            check,
            motorcycles,
            maintenances,
            folders,
            SequentialIdGenerator(),
            time,
        )

        init {
            maintenances.onLinkedWork = { plan ->
                plan.newFolder?.let { folders.insert(it) }
                works.insert(plan.work)
            }
        }
    }

    private fun setup(
        entry: MaintenanceWithDues = testMaintenance(kmDue(10_000), title = "Candela", notes = "NGK"),
        folderList: List<Folder> = listOf(sys, sub, f1, other),
    ) = Setup(entry, folderList, motorcycles, time)

    private fun periodic() = testMaintenance(
        kmDue(10_000, intervalKm = 5_000),
        periodicity = Periodicity.Active,
    )

    private fun work(
        title: String = "Candela",
        status: WorkStatus = WorkStatus.Done,
        kmM: Long? = 10_000_000L,
    ) = WorkInput(title = title, status = status, kmM = kmM, workDate = TEST_TODAY)

    private fun assertNothingWritten(s: Setup) {
        assertTrue(s.works.all.isEmpty())
        assertTrue(s.maintenances.history.isEmpty())
        assertTrue(s.odometer.all.isEmpty())
        assertEquals(MaintenanceStatus.Open, s.maintenances.byId("m-1")?.maintenance?.status)
    }

    @Test
    fun theWorkFormIsPrefilledWithTheClosureAndTheNotes() = runBlocking {
        val s = setup()

        val preview = (s.check("m-1", closure) as ClosureCheckResult.Ready).preview

        assertEquals(
            WorkInput(
                title = "Candela",
                notes = "NGK",
                status = WorkStatus.Done,
                kmM = 10_000_000L,
                hoursS = null,
                workDate = TEST_TODAY,
            ),
            ClosureWorkDefaults.from(preview),
        )
    }

    @Test
    fun theDefaultDestinationIsANewSubfolderOfTheSystemFolder() = runBlocking {
        val s = setup()

        val result = s.close("m-1", closure, work()) as CloseWithWorkResult.Closed

        val folder = result.createdFolder!!
        assertEquals("sys", folder.parentId)
        assertEquals("Candela", folder.name)
        assertEquals(false, folder.isSystem)
        assertEquals(folder.id, result.work.work.folderId)
        assertEquals(result.work.id, result.history.workId)
        assertEquals(LinkedWork.Alive(result.work.id), result.history.linkedWork)
        assertEquals(listOf(result.history), s.maintenances.history)
        assertEquals(listOf(result.work), s.works.all)
        assertEquals(folder, s.folders.find(folder.id))
        assertEquals(MaintenanceStatus.Closed, s.maintenances.byId("m-1")?.maintenance?.status)
    }

    @Test
    fun anExistingFolderIsUsedWithoutCreatingOne() = runBlocking {
        for (folderId in listOf("f1", "sub")) {
            val s = setup()

            val result = s.close("m-1", closure, work(), WorkDestination.Existing(folderId))
                as CloseWithWorkResult.Closed

            assertNull(result.createdFolder)
            assertEquals(folderId, result.work.work.folderId)
            assertEquals(4, s.folders.all.size)
        }
    }

    @Test
    fun theSystemFolderAndForeignOrMissingFoldersAreRefused() = runBlocking {
        val cases = mapOf(
            "sys" to DestinationError.SystemFolder,
            "other" to DestinationError.OtherMotorcycle,
            "missing" to DestinationError.NotFound,
        )
        for ((folderId, error) in cases) {
            val s = setup()

            val result = s.close("m-1", closure, work(), WorkDestination.Existing(folderId))

            assertEquals(CloseWithWorkResult.InvalidFolder(error), result)
            assertNothingWritten(s)
        }
    }

    @Test
    fun withoutTheSystemFolderOnlyAnExistingFolderWorks() = runBlocking {
        val s = setup(folderList = listOf(f1))

        assertEquals(CloseWithWorkResult.SystemFolderMissing, s.close("m-1", closure, work()))
        assertNothingWritten(s)
        assertTrue(s.close("m-1", closure, work(), WorkDestination.Existing("f1")) is CloseWithWorkResult.Closed)
    }

    @Test
    fun aMaintenanceTitleTooLongForAFolderIsRefused() = runBlocking {
        val s = setup(testMaintenance(kmDue(10_000), title = "x".repeat(81)))

        val result = s.close("m-1", closure, work())

        assertEquals(CloseWithWorkResult.InvalidFolderName(listOf(FolderError.NameTooLong)), result)
        assertNothingWritten(s)
    }

    @Test
    fun theStatusOfTheWorkCanBeChanged() = runBlocking {
        for (status in WorkStatus.entries) {
            val s = setup()

            val result = s.close("m-1", closure, work(status = status)) as CloseWithWorkResult.Closed

            assertEquals(status, result.work.work.status)
        }
    }

    @Test
    fun anInvalidWorkWritesNothing() = runBlocking {
        val s = setup()

        val result = s.close("m-1", closure, work(title = " ", kmM = null))

        assertEquals(
            CloseWithWorkResult.InvalidWork(
                listOf(WorkError(WorkErrorCode.TitleEmpty), WorkError(WorkErrorCode.KmMissing)),
            ),
            result,
        )
        assertNothingWritten(s)
    }

    @Test
    fun aPeriodicMaintenanceStillNeedsTheChoice() = runBlocking {
        val s = setup(periodic())

        assertEquals(CloseWithWorkResult.ChoiceRequired, s.close("m-1", closure, work()))
        assertNothingWritten(s)
    }

    @Test
    fun keepingThePeriodicityAlsoCreatesTheRenewal() = runBlocking {
        val s = setup(periodic())

        val result = s.close("m-1", closure, work(), keepPeriodicity = true) as CloseWithWorkResult.Closed

        assertEquals(PeriodicityChoice.Kept, result.history.periodicityChoice)
        assertEquals(15_000_000L, result.renewal?.dues?.single()?.targetAmount)
        assertEquals(1, s.works.all.size)
    }

    @Test
    fun suspendingThePeriodicityCreatesNoRenewal() = runBlocking {
        val s = setup(periodic())

        val result = s.close("m-1", closure, work(), keepPeriodicity = false) as CloseWithWorkResult.Closed

        assertEquals(PeriodicityChoice.Suspended, result.history.periodicityChoice)
        assertNull(result.renewal)
        assertEquals(Periodicity.Suspended, s.maintenances.byId("m-1")?.maintenance?.periodicity)
    }

    @Test
    fun keepingWithoutANextDeadlineIsRefused() = runBlocking {
        val s = setup(testMaintenance(hoursDue(100, interval = 10), periodicity = Periodicity.Active))

        val result = s.close("m-1", closure, work(), keepPeriodicity = true)

        assertEquals(CloseWithWorkResult.NoNextDue(setOf(DueUnit.Hours)), result)
        assertNothingWritten(s)
    }

    @Test
    fun theOnlyReadingIsTheOneProposedByTheClosure() = runBlocking {
        val s = setup()

        val result = s.close("m-1", closure, work(kmM = 12_000_000L), updateCounter = true)
            as CloseWithWorkResult.Closed

        assertEquals(10_000_000L, result.reading?.kmM)
        assertEquals(listOf(result.reading), s.odometer.all)
        assertTrue(s.works.createdReadings.isEmpty())
    }

    @Test
    fun withoutTheSwitchNoReadingIsWritten() = runBlocking {
        val s = setup()

        val result = s.close("m-1", closure, work()) as CloseWithWorkResult.Closed

        assertNull(result.reading)
        assertTrue(s.odometer.all.isEmpty())
    }

    @Test
    fun aFailedCheckIsReported() = runBlocking {
        val s = setup()

        assertEquals(
            CloseWithWorkResult.CheckFailed(ClosureCheckResult.MaintenanceNotFound),
            s.close("missing", closure, work()),
        )
        assertEquals(
            CloseWithWorkResult.CheckFailed(ClosureCheckResult.KmMissing),
            s.close("m-1", ClosureInput(TEST_TODAY, null), work()),
        )
        assertNothingWritten(s)
    }

    @Test
    fun aRefusedWriteIsRejected() = runBlocking {
        val s = setup()
        s.maintenances.rejectPlans = true

        assertEquals(CloseWithWorkResult.Rejected, s.close("m-1", closure, work()))
        assertNothingWritten(s)
        assertEquals(4, s.folders.all.size)
    }
}

package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeMaintenanceRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeOdometerRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.dateDue
import it.marcocalbucci.pitlane.domain.fakes.hoursDue
import it.marcocalbucci.pitlane.domain.fakes.kmDue
import it.marcocalbucci.pitlane.domain.fakes.testMaintenance
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceInput
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.rules.ReactivationMode
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceUseCasesTest {
    private val today = TEST_TODAY
    private val time = FixedTimeProvider()

    // moto-1 uses hours, moto-2 does not.
    private val motorcycles = FakeMotorcycleRepository(
        listOf(testMotorcycle("moto-1", usesHours = true), testMotorcycle("moto-2", usesHours = false)),
    )

    private inner class World(
        entries: List<MaintenanceWithDues> = emptyList(),
        readings: List<OdometerReading> = emptyList(),
    ) {
        val odometer = FakeOdometerRepository(readings)
        val repository = FakeMaintenanceRepository(odometer, entries)
        private val ids = SequentialIdGenerator("new")
        val create = CreateMaintenance(motorcycles, repository, ids, time)
        val update = UpdateMaintenance(motorcycles, repository, ids, time)
        val delete = DeleteMaintenance(repository, time)
        val check = CheckClosure(motorcycles, repository, odometer, time)
        val close = CloseMaintenance(check, repository, ids, time)
        val reactivate = ReactivateMaintenance(motorcycles, repository, odometer, ids, time)
    }

    private val reading = testReading("r", today.minusDays(1), 1_000_000, hoursS = 36_000)
    private val closure = ClosureInput(today, kmM = 1_200_000)

    private fun periodic(askKeep: Boolean = true) =
        testMaintenance(kmDue(1_100, intervalKm = 500), periodicity = Periodicity.Active, askKeep = askKeep)

    private fun suspended(vararg dues: it.marcocalbucci.pitlane.domain.model.MaintenanceDue) = testMaintenance(
        *dues, status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended,
    )

    // --- create, update, delete ---

    @Test
    fun createWritesAnOpenPeriodicMaintenance() = runBlocking {
        val world = World()
        val input = MaintenanceInput(
            title = " Olio ",
            periodic = true,
            dues = listOf(DueInput(DueUnit.Km, targetAmount = 5, warning = 0, intervalAmount = 10)),
        )

        val saved = (world.create("moto-1", input) as SaveMaintenanceResult.Saved).entry

        assertEquals("Olio", saved.maintenance.title)
        assertEquals(Periodicity.Active, saved.maintenance.periodicity)
        assertEquals(saved.id, saved.dues.single().maintenanceId)
        assertEquals(listOf(saved), world.repository.all)
    }

    @Test
    fun invalidInputWritesNothing() = runBlocking {
        val world = World()
        val result = world.create("moto-1", MaintenanceInput(title = "", periodic = false, dues = emptyList()))
        assertTrue(result is SaveMaintenanceResult.Invalid)
        assertTrue(world.repository.all.isEmpty())
    }

    @Test
    fun updateKeepsDueIdsAndHiddenHoursRows() = runBlocking {
        val old = testMaintenance(kmDue(10), hoursDue(10), motorcycleId = "moto-2")
        val world = World(listOf(old))
        val input = MaintenanceInput(
            title = "Nuovo",
            periodic = false,
            dues = listOf(DueInput(DueUnit.Km, targetAmount = 7, warning = 1)),
        )

        val saved = (world.update("m-1", input) as SaveMaintenanceResult.Saved).entry

        assertEquals(listOf("due-km", "due-hours"), saved.dues.map { it.id })
        assertEquals(7L, saved.dues.first().targetAmount)
    }

    @Test
    fun deletingASuspendedPeriodicOnlyRemovesThePeriodicity() = runBlocking {
        val world = World(listOf(suspended(kmDue(1, intervalKm = 1))))

        assertEquals(DeleteMaintenanceResult.PeriodicityRemoved, world.delete("m-1"))

        assertEquals(Periodicity.None, world.repository.byId("m-1")?.maintenance?.periodicity)
        assertEquals(DeleteMaintenanceResult.NotAllowed, world.delete("m-1"))
    }

    @Test
    fun deletingAnOpenMaintenanceRemovesIt() = runBlocking {
        val world = World(listOf(testMaintenance(kmDue(1))))
        assertEquals(DeleteMaintenanceResult.Deleted, world.delete("m-1"))
        assertTrue(world.repository.all.isEmpty())
    }

    @Test
    fun updateAddsAndRemovesUnitsKeepingTheIdsOfTheOthers() = runBlocking {
        val world = World(listOf(testMaintenance(dateDue(today), kmDue(10))))
        val input = MaintenanceInput(
            title = "Candela",
            periodic = false,
            dues = listOf(
                DueInput(DueUnit.Km, targetAmount = 7_000, warning = 1),
                DueInput(DueUnit.Hours, targetAmount = 3_600, warning = 0),
            ),
        )

        val saved = (world.update("m-1", input) as SaveMaintenanceResult.Saved).entry

        assertEquals(listOf(DueUnit.Km, DueUnit.Hours), saved.dues.map { it.unit })
        assertEquals("due-km", saved.dues.first().id)
        assertTrue(saved.dues.last().id !in setOf("due-date", "due-km"))
        assertEquals(listOf(saved), world.repository.all)
    }

    @Test
    fun onlyOpenMaintenancesOfTheMotorcycleWithAnHoursDueAreCounted() = runBlocking {
        val world = World(
            listOf(
                testMaintenance(hoursDue(10), id = "hours"),
                testMaintenance(kmDue(1), hoursDue(10), id = "both"),
                testMaintenance(kmDue(1), id = "km"),
                testMaintenance(hoursDue(10), id = "closed", status = MaintenanceStatus.Closed),
                testMaintenance(hoursDue(10), id = "other", motorcycleId = "moto-2"),
            ),
        )

        assertEquals(2, CountOpenHoursDue(world.repository)("moto-1"))
    }

    // --- closure ---

    @Test
    fun closingAndKeepingCreatesTheNextCycle() = runBlocking {
        val world = World(listOf(periodic()), listOf(reading))

        val result = world.close("m-1", closure, keepPeriodicity = true) as CloseMaintenanceResult.Closed

        val old = world.repository.byId("m-1")!!.maintenance
        assertEquals(MaintenanceStatus.Closed, old.status)
        assertEquals(Periodicity.None, old.periodicity)
        assertEquals(PeriodicityChoice.Kept, result.history.periodicityChoice)
        assertEquals(1_700_000L, result.renewal?.dues?.single()?.targetAmount)
        assertEquals("Candela", result.renewal?.maintenance?.title)
        assertNull(result.history.workId)
        assertEquals(false, result.history.hadLinkedWork)
        assertEquals(listOf("r"), world.odometer.all.map { it.id })
    }

    @Test
    fun closingWithoutKeepingSuspends() = runBlocking {
        val world = World(listOf(periodic()))
        val result = world.close("m-1", closure, keepPeriodicity = false) as CloseMaintenanceResult.Closed
        assertNull(result.renewal)
        assertEquals(Periodicity.Suspended, world.repository.byId("m-1")?.maintenance?.periodicity)
    }

    @Test
    fun theChoiceIsRequiredOnlyIfTheMaintenanceAsks() = runBlocking {
        val asking = World(listOf(periodic()))
        assertEquals(CloseMaintenanceResult.ChoiceRequired, asking.close("m-1", closure))
        assertTrue(asking.repository.history.isEmpty())

        val automatic = World(listOf(periodic(askKeep = false)))
        val result = automatic.close("m-1", closure) as CloseMaintenanceResult.Closed
        assertNotNull(result.renewal)
    }

    @Test
    fun hoursOnlyPeriodicClosedWithoutHoursCannotBeKeptButCanBeSuspended() = runBlocking {
        val entry = testMaintenance(hoursDue(1, interval = 10), periodicity = Periodicity.Active)
        val world = World(listOf(entry))

        assertEquals(
            CloseMaintenanceResult.NoNextDue(setOf(DueUnit.Hours)),
            world.close("m-1", closure, keepPeriodicity = true),
        )
        assertTrue(world.repository.history.isEmpty())
        assertTrue(world.close("m-1", closure, keepPeriodicity = false) is CloseMaintenanceResult.Closed)
    }

    @Test
    fun kmIsMandatoryAndClosedCannotBeClosedAgain() = runBlocking {
        val world = World(listOf(testMaintenance(kmDue(1))))
        assertEquals(ClosureCheckResult.KmMissing, world.check("m-1", ClosureInput(today, kmM = null)))

        world.close("m-1", closure)

        assertEquals(CloseMaintenanceResult.Rejected(ClosureCheckResult.NotOpen), world.close("m-1", closure))
        assertEquals(1, world.repository.history.size)
    }

    @Test
    fun counterIsProposedWithNoReadingsAndAddedOnlyIfAccepted() = runBlocking {
        val world = World(listOf(testMaintenance(kmDue(1))))
        val preview = (world.check("m-1", closure) as ClosureCheckResult.Ready).preview
        assertNotNull(preview.counterProposal)

        val result = world.close("m-1", closure, updateCounter = true) as CloseMaintenanceResult.Closed

        assertEquals(listOf(result.reading), world.odometer.all)
    }

    @Test
    fun counterIsAddedWithoutReplacingTheSameDate() = runBlocking {
        val sameDay = testReading("same", today, 1_000_000)
        val world = World(listOf(testMaintenance(kmDue(1))), listOf(sameDay))

        world.close("m-1", closure, updateCounter = true)

        assertEquals(2, world.odometer.all.size)
        assertTrue(world.odometer.replacedIds.isEmpty())
    }

    @Test
    fun counterIsNotProposedForEqualValuesOrAnOlderDate() = runBlocking {
        val world = World(listOf(testMaintenance(kmDue(1))), listOf(reading))
        suspend fun proposal(input: ClosureInput) =
            (world.check("m-1", input) as ClosureCheckResult.Ready).preview.counterProposal

        assertNull(proposal(ClosureInput(today, 1_000_000, 36_000)))
        assertNull(proposal(ClosureInput(today.minusDays(5), 2_000_000)))
        // Higher hours with lower km: proposed, with the lower value flagged.
        assertEquals(true, proposal(ClosureInput(today, 900_000, 40_000))?.lower?.km)
    }

    // --- reactivation ---

    @Test
    fun reactivationCreatesANewOneAndClearsTheOld() = runBlocking {
        val world = World(listOf(suspended(kmDue(1, intervalKm = 100))), listOf(reading))

        val result = world.reactivate("m-1", ReactivationMode.Now) as ReactivationResult.Reactivated

        assertEquals(1_000_000L, result.entry.dues.single().targetAmount)
        assertEquals(Periodicity.Active, result.entry.maintenance.periodicity)
        assertEquals(Periodicity.None, world.repository.byId("m-1")?.maintenance?.periodicity)
        assertEquals(MaintenanceStatus.Closed, world.repository.byId("m-1")?.maintenance?.status)
    }

    @Test
    fun reactivationWithoutReadingsIsAnErrorAndWritesNothing() = runBlocking {
        val world = World(listOf(suspended(kmDue(1, intervalKm = 100))))

        val result = world.reactivate("m-1", ReactivationMode.AfterInterval)

        assertEquals(
            ReactivationResult.Rejected(ReactivationCheckResult.NoComputableDue(setOf(DueUnit.Km))),
            result,
        )
        assertEquals(1, world.repository.all.size)
        assertEquals(Periodicity.Suspended, world.repository.byId("m-1")?.maintenance?.periodicity)
    }

    @Test
    fun reactivationReportsTheSkippedUnits() = runBlocking {
        val world = World(
            listOf(suspended(kmDue(1, intervalKm = 1), hoursDue(1, interval = 1))),
            listOf(testReading("k", today, 1_000_000)),
        )
        val ready = world.reactivate.check("m-1", ReactivationMode.Now) as ReactivationCheckResult.Ready
        assertEquals(setOf(DueUnit.Hours), ready.next.skippedUnits)
    }

    // --- observation ---

    @Test
    fun openListIsSortedAndHistoryIsFiltered() = runBlocking {
        val world = World(
            listOf(testMaintenance(kmDue(5_000), id = "later"), testMaintenance(kmDue(1), id = "late")),
            listOf(reading),
        )
        val list = ObserveMaintenances(world.repository, world.odometer, time).open(testMotorcycle()).first()
        assertEquals(listOf("late", "later"), list.map { it.entry.id })

        world.close("late", closure)
        val history = ObserveMaintenanceHistory(world.repository)
        assertEquals(1, history("moto-1", HistoryFilter("Candela", today, today)).first().size)
        assertTrue(history("moto-1", HistoryFilter(from = today.plusDays(1))).first().isEmpty())
        val detail = ObserveMaintenanceDetail(world.repository, world.odometer, time)(testMotorcycle(), "late").first()
        assertNull(detail?.overview)
        assertEquals(1, detail?.history?.size)
    }

    // --- Reviewer Gate 5a: closure choice ---

    @Test
    fun aNonAskingPeriodicWithNoNextDueIsSuspendedOnExplicitRequest() = runBlocking {
        val entry = testMaintenance(hoursDue(1, interval = 10), periodicity = Periodicity.Active, askKeep = false)
        val world = World(listOf(entry))

        // No answer or "keep": dead end, nothing written.
        assertEquals(CloseMaintenanceResult.NoNextDue(setOf(DueUnit.Hours)), world.close("m-1", closure))
        assertEquals(
            CloseMaintenanceResult.NoNextDue(setOf(DueUnit.Hours)),
            world.close("m-1", closure, keepPeriodicity = true),
        )
        assertTrue(world.repository.history.isEmpty())

        // "Chiudi e sospendi": the closure goes through and the periodicity is suspended.
        val result = world.close("m-1", closure, keepPeriodicity = false) as CloseMaintenanceResult.Closed
        assertEquals(PeriodicityChoice.Suspended, result.history.periodicityChoice)
        assertNull(result.renewal)
        assertEquals(Periodicity.Suspended, world.repository.byId("m-1")?.maintenance?.periodicity)
    }

    @Test
    fun aNonAskingPeriodicAlwaysKeepsWhenItCan() = runBlocking {
        for (answer in listOf(null, true, false)) {
            val world = World(listOf(periodic(askKeep = false)))
            val result = world.close("m-1", closure, keepPeriodicity = answer) as CloseMaintenanceResult.Closed
            assertEquals(PeriodicityChoice.Kept, result.history.periodicityChoice)
            assertNotNull(result.renewal)
        }
    }

    // --- Reviewer Gate 5a: first hours (choice 4) ---

    @Test
    fun firstHoursAreProposedForACounterWithoutHours() = runBlocking {
        val kmOnly = testReading("km-only", today.minusDays(1), 1_000_000)
        val world = World(listOf(testMaintenance(kmDue(1))), listOf(kmOnly))
        suspend fun proposal(input: ClosureInput) =
            (world.check("m-1", input) as ClosureCheckResult.Ready).preview.counterProposal

        // Same km, first hours ever: proposed.
        assertNotNull(proposal(ClosureInput(today, 1_000_000, 36_000)))
        // Closure date before the km reading, or no hours at all: not proposed.
        assertNull(proposal(ClosureInput(today.minusDays(5), 1_000_000, 36_000)))
        assertNull(proposal(ClosureInput(today, 1_000_000)))

        val result = world.close("m-1", ClosureInput(today, 1_000_000, 36_000), updateCounter = true)
        assertEquals(36_000L, (result as CloseMaintenanceResult.Closed).reading?.hoursS)
    }

    @Test
    fun firstHoursWithLowerKmAreProposedAndTheLowerKmIsFlagged() = runBlocking {
        val kmOnly = testReading("km-only", today.minusDays(1), 1_000_000)
        val world = World(listOf(testMaintenance(kmDue(1))), listOf(kmOnly))

        val proposal = (world.check("m-1", ClosureInput(today, 900_000, 36_000)) as ClosureCheckResult.Ready)
            .preview.counterProposal

        assertNotNull(proposal)
        assertEquals(true, proposal?.lower?.km)
    }

    // --- Reviewer Gate 5a: errors of the check ---

    @Test
    fun checkClosureReportsInvalidInputAndMissingRecords() = runBlocking {
        val world = World(
            listOf(
                testMaintenance(kmDue(1)),
                testMaintenance(kmDue(1), id = "m-2", motorcycleId = "moto-2"),
                testMaintenance(kmDue(1), id = "m-3", motorcycleId = "ghost"),
            ),
        )

        assertEquals(
            ClosureCheckResult.Invalid(listOf(ReadingError.DateInFuture)),
            world.check("m-1", ClosureInput(today.plusDays(1), 1_200_000)),
        )
        // moto-2 does not use hours.
        val withHours = ClosureInput(today, 1_200_000, 36_000)
        assertEquals(ClosureCheckResult.Invalid(listOf(ReadingError.HoursNotAllowed)), world.check("m-2", withHours))
        assertEquals(ClosureCheckResult.MaintenanceNotFound, world.check("ghost", closure))
        assertEquals(ClosureCheckResult.MotorcycleNotFound, world.check("m-3", closure))

        // The closure returns the same error and writes nothing.
        assertEquals(
            CloseMaintenanceResult.Rejected(ClosureCheckResult.Invalid(listOf(ReadingError.HoursNotAllowed))),
            world.close("m-2", withHours),
        )
        assertTrue(world.repository.history.isEmpty())
        assertEquals(MaintenanceStatus.Open, world.repository.byId("m-2")?.maintenance?.status)
    }

    // --- Reviewer Gate 5a: renewal and skipped units ---

    @Test
    fun theRenewalCopiesNotesAskFlagWarningAndIntervalAndReportsTheSkippedUnit() = runBlocking {
        for (askKeep in listOf(true, false)) {
            val entry = testMaintenance(
                kmDue(1_100, warningKm = 250, intervalKm = 500),
                hoursDue(10, interval = 10),
                periodicity = Periodicity.Active,
                askKeep = askKeep,
                notes = "Usare candela NGK",
            )
            val world = World(listOf(entry), listOf(reading))

            // Closed without hours: the hours interval is lost, the km one is renewed.
            val result = world.close("m-1", closure, keepPeriodicity = true) as CloseMaintenanceResult.Closed

            assertEquals(setOf(DueUnit.Hours), result.skippedUnits)
            val renewal = result.renewal!!
            assertTrue(renewal.id != "m-1")
            assertEquals("Candela", renewal.maintenance.title)
            assertEquals("Usare candela NGK", renewal.maintenance.notes)
            assertEquals(askKeep, renewal.maintenance.askKeepPeriodicity)
            assertEquals(MaintenanceStatus.Open, renewal.maintenance.status)
            assertEquals(Periodicity.Active, renewal.maintenance.periodicity)
            assertEquals(TEST_NOW, renewal.maintenance.createdAt)
            val due = renewal.dues.single()
            assertEquals(DueUnit.Km, due.unit)
            assertEquals(1_700_000L, due.targetAmount)
            assertEquals(250_000L, due.warning)
            assertEquals(500_000L, due.intervalAmount)
            assertEquals(renewal.id, due.maintenanceId)
            assertEquals(renewal, world.repository.byId(renewal.id))
        }
    }

    // --- Reviewer Gate 5a: refused plans ---

    @Test
    fun aClosurePlanRefusedByTheRepositoryIsRejectedWithoutEffects() = runBlocking {
        val world = World(listOf(periodic(askKeep = false)), listOf(reading))
        world.repository.rejectPlans = true

        val result = world.close("m-1", closure, updateCounter = true)

        assertEquals(CloseMaintenanceResult.Rejected(ClosureCheckResult.NotOpen), result)
        assertEquals(listOf(periodic(askKeep = false)), world.repository.all)
        assertTrue(world.repository.history.isEmpty())
        assertEquals(listOf("r"), world.odometer.all.map { it.id })
    }

    @Test
    fun aReactivationPlanRefusedByTheRepositoryIsRejectedWithoutEffects() = runBlocking {
        val world = World(listOf(suspended(kmDue(1, intervalKm = 100))), listOf(reading))
        world.repository.rejectPlans = true

        val result = world.reactivate("m-1", ReactivationMode.Now)

        assertEquals(ReactivationResult.Rejected(ReactivationCheckResult.NotSuspended), result)
        assertEquals(1, world.repository.all.size)
        assertEquals(Periodicity.Suspended, world.repository.byId("m-1")?.maintenance?.periodicity)
    }

    // --- Reviewer Gate 5a: reactivation ---

    @Test
    fun reactivationOfAnHoursOnlyPeriodicWithoutHoursIsRefused() = runBlocking {
        val entry = testMaintenance(
            hoursDue(10, interval = 10),
            status = MaintenanceStatus.Closed,
            periodicity = Periodicity.Suspended,
            motorcycleId = "moto-2",
        )
        val world = World(listOf(entry), listOf(testReading("k", today, 1_000_000, motorcycleId = "moto-2")))

        for (mode in ReactivationMode.entries) {
            assertEquals(
                ReactivationResult.Rejected(ReactivationCheckResult.NoComputableDue(setOf(DueUnit.Hours))),
                world.reactivate("m-1", mode),
            )
        }
        assertEquals(listOf(entry), world.repository.all)
    }

    @Test
    fun reactivationWithoutHoursUsageSkipsTheHoursRowOnly() = runBlocking {
        val entry = testMaintenance(
            kmDue(1, intervalKm = 100),
            hoursDue(10, interval = 10),
            status = MaintenanceStatus.Closed,
            periodicity = Periodicity.Suspended,
            motorcycleId = "moto-2",
        )
        val world = World(listOf(entry), listOf(testReading("k", today, 1_000_000, motorcycleId = "moto-2")))

        val result = world.reactivate("m-1", ReactivationMode.Now) as ReactivationResult.Reactivated

        assertEquals(setOf(DueUnit.Hours), result.skippedUnits)
        assertEquals(listOf(DueUnit.Km), result.entry.dues.map { it.unit })
    }

    @Test
    fun aSecondReactivationOfTheSameMaintenanceIsRefused() = runBlocking {
        val world = World(listOf(suspended(kmDue(1, intervalKm = 100))), listOf(reading))

        assertTrue(world.reactivate("m-1", ReactivationMode.Now) is ReactivationResult.Reactivated)
        assertEquals(
            ReactivationResult.Rejected(ReactivationCheckResult.NotSuspended),
            world.reactivate("m-1", ReactivationMode.Now),
        )
        assertEquals(2, world.repository.all.size)
    }

    // --- Reviewer Gate 5a: update of a closed maintenance ---

    @Test
    fun aClosedOrSuspendedMaintenanceCannotBeUpdated() = runBlocking {
        val input = MaintenanceInput(
            title = "Nuovo",
            periodic = false,
            dues = listOf(DueInput(DueUnit.Km, targetAmount = 7, warning = 1)),
        )
        val world = World(
            listOf(
                testMaintenance(kmDue(1), id = "closed", status = MaintenanceStatus.Closed),
                testMaintenance(
                    kmDue(1, intervalKm = 1),
                    id = "suspended",
                    status = MaintenanceStatus.Closed,
                    periodicity = Periodicity.Suspended,
                ),
            ),
        )

        assertEquals(SaveMaintenanceResult.NotEditable, world.update("closed", input))
        assertEquals(SaveMaintenanceResult.NotEditable, world.update("suspended", input))
        assertEquals(SaveMaintenanceResult.MaintenanceNotFound, world.update("ghost", input))
        assertEquals(listOf("Candela", "Candela"), world.repository.all.map { it.maintenance.title })
    }

    // --- Reviewer Gate 5a: history grouped by normalized title ---

    private fun historyRow(id: String, maintenanceId: String, title: String) = HistoryEntry(
        id = id,
        motorcycleId = "moto-1",
        maintenanceId = maintenanceId,
        title = title,
        closedOn = today,
        kmM = 1_000_000,
        hoursS = null,
        periodicityChoice = PeriodicityChoice.NotPeriodic,
        createdAt = TEST_NOW,
    )

    @Test
    fun historyOfARenewedMaintenanceIsGroupedByTitleAcrossCycles() = runBlocking {
        val world = World(listOf(periodic(askKeep = false)), listOf(reading))
        val first = world.close("m-1", closure) as CloseMaintenanceResult.Closed
        val second = world.close(first.renewal!!.id, ClosureInput(today, 1_300_000)) as CloseMaintenanceResult.Closed
        val currentId = second.renewal!!.id

        // The filter is by title: spaces and case do not matter, other titles do not match.
        val history = ObserveMaintenanceHistory(world.repository)
        assertEquals(2, history("moto-1", HistoryFilter(maintenanceTitle = " CANDELA ")).first().size)
        assertTrue(history("moto-1", HistoryFilter(maintenanceTitle = "Catena")).first().isEmpty())
        assertEquals(2, history("moto-1").first().size)

        // The detail of the current cycle (a new id) shows the previous cycles too.
        val detail = ObserveMaintenanceDetail(world.repository, world.odometer, time)(testMotorcycle(), currentId).first()
        assertEquals(setOf(first.history.id, second.history.id), detail?.history?.map { it.id }?.toSet())
    }

    @Test
    fun detailKeepsItsOwnRowAfterARenameAndSharesRowsWithHomonyms() = runBlocking {
        val world = World(listOf(testMaintenance(kmDue(1), title = "Candela")), listOf(reading))
        world.repository.addHistory(historyRow("own", "m-1", "Vecchio nome"))
        world.repository.addHistory(historyRow("homonym", "other-1", " candela "))
        world.repository.addHistory(historyRow("unrelated", "other-2", "Catena"))

        val detail = ObserveMaintenanceDetail(world.repository, world.odometer, time)(testMotorcycle(), "m-1").first()

        assertEquals(setOf("own", "homonym"), detail?.history?.map { it.id }?.toSet())
    }
}

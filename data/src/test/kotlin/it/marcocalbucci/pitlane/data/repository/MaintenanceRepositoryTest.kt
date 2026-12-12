package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.LinkedWork
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.ClosurePlan
import it.marcocalbucci.pitlane.domain.repository.LinkedWorkPlan
import it.marcocalbucci.pitlane.domain.repository.ReactivationPlan
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** JDBC in-memory tests of [SqlDelightMaintenanceRepository] against the real schema (foreign keys ON). */
@Suppress("LargeClass", "TooManyFunctions", "LongMethod", "LongParameterList")
class MaintenanceRepositoryTest {
    private lateinit var t: TestDatabase
    private lateinit var repo: SqlDelightMaintenanceRepository

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.execAll(Fx.motorcycle(), Fx.motorcycle(id = "'m2'"))
        repo = SqlDelightMaintenanceRepository(t.db, EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        t.close()
    }

    // ---------------------------------------------------------------- helpers

    private companion object {
        val T0: Instant = Instant.parse("2026-12-01T10:00:00.000Z")
        const val T0_TS = "2026-12-01T10:00:00.000Z"
        val NOW: Instant = Instant.parse("2026-12-03T09:00:00.000Z")
        const val NOW_TS = "2026-12-03T09:00:00.000Z"
        val LATER: Instant = Instant.parse("2026-12-04T09:00:00.000Z")
        const val DELETED_TS = "2026-12-02T08:00:00.000Z"
    }

    private fun maintenance(
        id: String = "mt1",
        motorcycleId: String = "m1",
        title: String = "Cambio olio",
        notes: String? = null,
        status: MaintenanceStatus = MaintenanceStatus.Open,
        periodicity: Periodicity = Periodicity.None,
        askKeep: Boolean = true,
        createdAt: Instant = T0,
    ) = Maintenance(
        id = id,
        motorcycleId = motorcycleId,
        title = title,
        notes = notes,
        status = status,
        periodicity = periodicity,
        askKeepPeriodicity = askKeep,
        createdAt = createdAt,
    )

    private fun kmDue(
        id: String,
        maintenanceId: String = "mt1",
        target: Long = 5_000_000L,
        warning: Long = 500_000L,
        interval: Long? = null,
    ) = MaintenanceDue(
        id = id,
        maintenanceId = maintenanceId,
        unit = DueUnit.Km,
        targetDate = null,
        targetAmount = target,
        warning = warning,
        intervalAmount = interval,
        intervalDateUnit = null,
    )

    private fun hoursDue(
        id: String,
        maintenanceId: String = "mt1",
        target: Long = 360_000L,
        warning: Long = 18_000L,
        interval: Long? = null,
    ) = MaintenanceDue(
        id = id,
        maintenanceId = maintenanceId,
        unit = DueUnit.Hours,
        targetDate = null,
        targetAmount = target,
        warning = warning,
        intervalAmount = interval,
        intervalDateUnit = null,
    )

    private fun dateDue(
        id: String,
        maintenanceId: String = "mt1",
        date: String = "2026-12-31",
        warning: Long = 30L,
        interval: Long? = null,
        intervalUnit: IntervalDateUnit? = if (interval != null) IntervalDateUnit.Months else null,
    ) = MaintenanceDue(
        id = id,
        maintenanceId = maintenanceId,
        unit = DueUnit.Date,
        targetDate = LocalDate.parse(date),
        targetAmount = null,
        warning = warning,
        intervalAmount = interval,
        intervalDateUnit = intervalUnit,
    )

    private fun entry(m: Maintenance, vararg dues: MaintenanceDue) = MaintenanceWithDues(m, dues.toList())

    private fun MaintenanceWithDues.inEnumOrder() = copy(dues = dues.sortedBy { it.unit })

    private suspend fun seed(e: MaintenanceWithDues, now: Instant = T0): MaintenanceWithDues {
        repo.create(e, now)
        return e
    }

    /** An open maintenance "mt1" with one km deadline, with the given periodicity. */
    private suspend fun seedOpen(periodicity: Periodicity): MaintenanceWithDues =
        seed(entry(maintenance(periodicity = periodicity), kmDue("d1", interval = 5_000_000L)))

    /** A closed maintenance "mt1" with suspended periodicity and one km deadline. */
    private suspend fun seedSuspended(): MaintenanceWithDues = seed(
        entry(
            maintenance(status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended),
            kmDue("d1", interval = 5_000_000L),
        ),
    )

    private fun historyEntry(
        id: String = "h1",
        motorcycleId: String = "m1",
        maintenanceId: String = "mt1",
        title: String = "Cambio olio",
        closedOn: String = "2026-12-03",
        kmM: Long = 5_000_000L,
        hoursS: Long? = null,
        choice: PeriodicityChoice = PeriodicityChoice.NotPeriodic,
        createdAt: Instant = NOW,
        workId: String? = null,
        hadLinkedWork: Boolean = workId != null,
    ) = HistoryEntry(
        id = id,
        motorcycleId = motorcycleId,
        maintenanceId = maintenanceId,
        title = title,
        closedOn = LocalDate.parse(closedOn),
        kmM = kmM,
        hoursS = hoursS,
        periodicityChoice = choice,
        createdAt = createdAt,
        workId = workId,
        hadLinkedWork = hadLinkedWork,
    )

    private fun reading(
        id: String = "r1",
        motorcycleId: String = "m1",
        date: String = "2026-12-03",
        kmM: Long = 5_000_000L,
        hoursS: Long? = null,
        createdAt: Instant = NOW,
    ) = OdometerReading(
        id = id,
        motorcycleId = motorcycleId,
        readingDate = LocalDate.parse(date),
        kmM = kmM,
        hoursS = hoursS,
        notes = null,
        source = ReadingSource.Manual,
        createdAt = createdAt,
    )

    private fun closure(
        maintenanceId: String = "mt1",
        closedPeriodicity: Periodicity = Periodicity.None,
        history: HistoryEntry = historyEntry(maintenanceId = maintenanceId),
        renewal: MaintenanceWithDues? = null,
        reading: OdometerReading? = null,
        now: Instant = NOW,
    ) = ClosurePlan(
        maintenanceId = maintenanceId,
        closedPeriodicity = closedPeriodicity,
        history = history,
        renewal = renewal,
        reading = reading,
        now = now,
    )

    /** A renewed maintenance (open, periodic) with one km deadline. */
    private fun renewed(id: String = "mt2") = entry(
        maintenance(id = id, periodicity = Periodicity.Active, createdAt = NOW),
        kmDue("d-$id", id, target = 10_000_000L, interval = 5_000_000L),
    )

    private fun lit(value: String?): String = value?.let { "'$it'" } ?: "NULL"

    /** Raw history row, for tests that need many rows or a particular `created_at`. */
    private fun insertHistoryRow(
        id: String,
        motorcycleId: String = "m1",
        maintenanceId: String = "mt1",
        title: String = "Cambio olio",
        closedOn: String = "2026-12-01",
        kmM: Long = 1_000L,
        hoursS: Long? = null,
        workId: String? = null,
        choice: String = "not_periodic",
        createdAt: String = T0_TS,
        deletedAt: String? = null,
    ) {
        val hadLinkedWork = if (workId != null) 1 else 0
        t.exec(
            "INSERT INTO maintenance_history(id, motorcycle_id, maintenance_id, title, closed_on, km_m, hours_s, " +
                "work_id, had_linked_work, periodicity_choice, created_at, updated_at, deleted_at) " +
                "VALUES (${lit(id)}, ${lit(motorcycleId)}, ${lit(maintenanceId)}, ${lit(title)}, ${lit(closedOn)}, " +
                "$kmM, ${hoursS ?: "NULL"}, ${lit(workId)}, $hadLinkedWork, ${lit(choice)}, " +
                "${lit(createdAt)}, ${lit(createdAt)}, ${lit(deletedAt)})",
        )
    }

    private fun count(table: String, where: String = "1 = 1"): Long =
        t.scalar("SELECT count(*) FROM $table WHERE $where")!!

    private fun text(sql: String): String? = t.scalarText(sql)

    private fun deletedAt(table: String, id: String): String? =
        text("SELECT deleted_at FROM $table WHERE id = '$id'")

    private fun updatedAt(table: String, id: String): String? =
        text("SELECT updated_at FROM $table WHERE id = '$id'")

    // ---------------------------------------------------------------- base: create / find

    @Test
    fun createAndFindRoundTripValuesEnumsTimestampsAndDueOrder() = runBlocking<Unit> {
        val created = Instant.parse("2026-12-01T10:00:00.123Z")
        val m = maintenance(
            notes = "Usare 10W40",
            periodicity = Periodicity.Active,
            askKeep = false,
            createdAt = created,
        )
        // Inserted as hours, date, km: the read order is the enum order Date, Km, Hours.
        val e = entry(
            m,
            hoursDue("d-h", interval = 360_000L),
            dateDue("d-d", date = "2026-12-31", warning = 30L, interval = 6L),
            kmDue("d-k", interval = 5_000_000L),
        )

        repo.create(e, NOW)

        val found = repo.find("mt1")!!
        assertEquals(e.inEnumOrder(), found)
        assertEquals(listOf(DueUnit.Date, DueUnit.Km, DueUnit.Hours), found.dues.map { it.unit })
        assertEquals("2026-12-01T10:00:00.123Z", text("SELECT created_at FROM maintenance WHERE id = 'mt1'"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertNull(deletedAt("maintenance", "mt1"))
        assertEquals("open", text("SELECT status FROM maintenance WHERE id = 'mt1'"))
        assertEquals("active", text("SELECT periodicity_state FROM maintenance WHERE id = 'mt1'"))
        assertEquals(0L, t.scalar("SELECT ask_keep_periodicity FROM maintenance WHERE id = 'mt1'"))
        assertEquals("date", text("SELECT unit FROM maintenance_due WHERE id = 'd-d'"))
        assertEquals("2026-12-31", text("SELECT target_date FROM maintenance_due WHERE id = 'd-d'"))
        assertEquals("months", text("SELECT interval_date_unit FROM maintenance_due WHERE id = 'd-d'"))
        assertEquals(NOW_TS, text("SELECT created_at FROM maintenance_due WHERE id = 'd-d'"))
        assertEquals(NOW_TS, updatedAt("maintenance_due", "d-k"))
        assertNull(deletedAt("maintenance_due", "d-k"))
    }

    @Test
    fun createForAMissingMotorcycleIsRejectedByTheForeignKeyWithoutLeftovers() = runBlocking<Unit> {
        val failed = runCatching {
            repo.create(entry(maintenance(motorcycleId = "missing"), kmDue("d1")), T0)
        }.isFailure

        assertTrue(failed)
        assertEquals(0L, count("maintenance"))
        assertEquals(0L, count("maintenance_due"))
    }

    @Test
    fun createWithTwoDeadlinesOnTheSameUnitIsRejectedByTheUniqueIndexAndRollsBack() = runBlocking<Unit> {
        val failed = runCatching {
            repo.create(entry(maintenance(), kmDue("d1"), kmDue("d2", target = 6_000_000L)), T0)
        }.isFailure

        assertTrue(failed)
        assertEquals(0L, count("maintenance"))
        assertEquals(0L, count("maintenance_due"))
    }

    @Test
    fun findIgnoresDeletedMaintenancesAndDeadlinesAndReturnsClosedAndSuspended() = runBlocking<Unit> {
        val closed = seed(entry(maintenance(id = "c1", status = MaintenanceStatus.Closed), kmDue("c1-km", "c1")))
        val suspended = seed(
            entry(
                maintenance(id = "s1", status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended),
                kmDue("s1-km", "s1", interval = 5_000_000L),
            ),
        )
        seed(entry(maintenance(id = "g1"), kmDue("g1-km", "g1"), hoursDue("g1-h", "g1")))
        seed(entry(maintenance(id = "g2"), kmDue("g2-km", "g2")))
        t.exec("UPDATE maintenance_due SET deleted_at = '$DELETED_TS' WHERE id = 'g1-km'")
        repo.softDelete("g2", NOW)

        assertEquals(closed, repo.find("c1"))
        assertEquals(suspended, repo.find("s1"))
        assertEquals(listOf(DueUnit.Hours), repo.find("g1")!!.dues.map { it.unit })
        assertNull(repo.find("g2"))
        assertNull(repo.find("ghost"))
    }

    // ---------------------------------------------------------------- flows

    @Test
    fun observeOpenFiltersByMotorcycleStatusAndDeletedAndKeepsMaintenancesWithoutDeadlines() = runBlocking<Unit> {
        seed(entry(maintenance(id = "a-old", createdAt = T0), kmDue("a-km", "a-old"), hoursDue("a-h", "a-old")))
        seed(entry(maintenance(id = "b-nodue", createdAt = T0.plusSeconds(3_600))))
        seed(entry(maintenance(id = "c-m2", motorcycleId = "m2"), kmDue("c-km", "c-m2")))
        seed(entry(maintenance(id = "d-closed", status = MaintenanceStatus.Closed), kmDue("d-km", "d-closed")))
        seed(
            entry(
                maintenance(id = "e-susp", status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended),
                kmDue("e-km", "e-susp"),
            ),
        )
        seed(entry(maintenance(id = "f-del"), kmDue("f-km", "f-del")))
        repo.softDelete("f-del", NOW)

        val open = repo.observeOpen("m1").first()

        // created_at DESC: the one without deadlines is not lost by the LEFT JOIN.
        assertEquals(listOf("b-nodue", "a-old"), open.map { it.id })
        assertTrue(open.first().dues.isEmpty())
        assertEquals(listOf(DueUnit.Km, DueUnit.Hours), open.last().dues.map { it.unit })
        assertEquals(listOf("c-m2"), repo.observeOpen("m2").first().map { it.id })
    }

    @Test
    fun aMaintenanceWhoseDeadlinesAreAllDeletedStillAppearsWithoutDeadlines() = runBlocking<Unit> {
        seed(entry(maintenance(), kmDue("d1")))
        t.exec("UPDATE maintenance_due SET deleted_at = '$DELETED_TS' WHERE id = 'd1'")

        val open = repo.observeOpen("m1").first()

        assertEquals(listOf("mt1"), open.map { it.id })
        assertTrue(open.single().dues.isEmpty())
        assertTrue(repo.observeDetail("mt1").first()!!.dues.isEmpty())
    }

    @Test
    fun observeSuspendedListsOnlyLiveSuspendedOfThatMotorcycle() = runBlocking<Unit> {
        seed(
            entry(
                maintenance(id = "s1", status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended),
                kmDue("s1-km", "s1", interval = 5_000_000L),
                hoursDue("s1-h", "s1"),
            ),
        )
        seed(
            entry(
                maintenance(
                    id = "s2",
                    motorcycleId = "m2",
                    status = MaintenanceStatus.Closed,
                    periodicity = Periodicity.Suspended,
                ),
                kmDue("s2-km", "s2"),
            ),
        )
        seed(entry(maintenance(id = "s3", status = MaintenanceStatus.Closed), kmDue("s3-km", "s3")))
        seed(entry(maintenance(id = "s4"), kmDue("s4-km", "s4")))
        seed(
            entry(
                maintenance(id = "s5", status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended),
                kmDue("s5-km", "s5"),
            ),
        )
        repo.softDelete("s5", NOW)

        val suspended = repo.observeSuspended("m1").first()

        assertEquals(listOf("s1"), suspended.map { it.id })
        assertEquals(listOf(DueUnit.Km, DueUnit.Hours), suspended.single().dues.map { it.unit })
        assertEquals(listOf("s2"), repo.observeSuspended("m2").first().map { it.id })
    }

    @Test
    fun observeDetailReturnsTheEntryAndNullWhenDeletedOrMissing() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d1"), hoursDue("d2")))
        val closed = seed(entry(maintenance(id = "c1", status = MaintenanceStatus.Closed), kmDue("c-km", "c1")))

        assertEquals(e, repo.observeDetail("mt1").first())
        assertEquals(closed, repo.observeDetail("c1").first())
        assertNull(repo.observeDetail("ghost").first())

        repo.softDelete("mt1", NOW)

        assertNull(repo.observeDetail("mt1").first())
    }

    @Test
    fun observeOpenEmitsAgainAfterAWrite() = runBlocking<Unit> {
        val emissions = async(Dispatchers.Unconfined) { repo.observeOpen("m1").take(2).toList() }

        repo.create(entry(maintenance(), kmDue("d1")), T0)

        val list = withTimeout(5_000) { emissions.await() }
        assertTrue(list[0].isEmpty())
        assertEquals(listOf("mt1"), list[1].map { it.id })
        assertEquals(1, list[1].single().dues.size)
    }

    @Test
    fun observeDetailEmitsAgainAfterAnUpdateAndAfterADelete() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d1")))
        val emissions = async(Dispatchers.Unconfined) { repo.observeDetail("mt1").take(3).toList() }

        repo.update(e.copy(maintenance = e.maintenance.copy(title = "Nuovo titolo")), NOW)
        repo.softDelete("mt1", LATER)

        val list = withTimeout(5_000) { emissions.await() }
        assertEquals("Cambio olio", list[0]!!.maintenance.title)
        assertEquals("Nuovo titolo", list[1]!!.maintenance.title)
        assertNull(list[2])
    }

    @Test
    fun observeOpenNeverEmitsAnIncoherentSnapshotDuringApplyClosure() = runBlocking<Unit> {
        seedOpen(Periodicity.Active)
        val seen = mutableListOf<List<MaintenanceWithDues>>()
        val job = launch(Dispatchers.Unconfined) { repo.observeOpen("m1").collect { seen.add(it) } }

        val applied = repo.applyClosure(
            closure(
                history = historyEntry(choice = PeriodicityChoice.Kept),
                renewal = renewed("mt2"),
                reading = reading(),
            ),
        )
        job.cancel()

        assertTrue(applied)
        // Close of the old one and insert of the renewal are one snapshot: never an empty-deadline entry.
        assertTrue(seen.all { snapshot -> snapshot.all { it.dues.isNotEmpty() } })
        assertEquals(listOf(listOf("mt1"), listOf("mt2")), seen.map { snapshot -> snapshot.map { it.id } })
    }

    // ---------------------------------------------------------------- update

    private suspend fun seedForUpdate(): MaintenanceWithDues = seed(
        entry(
            maintenance(notes = "n"),
            dateDue("d-date", interval = 6L),
            kmDue("d-km", interval = 5_000_000L),
            hoursDue("d-h"),
        ),
    )

    @Test
    fun updateChangesTitleNotesPeriodicityAndAskKeep() = runBlocking<Unit> {
        val e = seedForUpdate()
        val changed = e.copy(
            maintenance = e.maintenance.copy(
                title = "Cambio olio e filtro",
                notes = "Nuove note",
                periodicity = Periodicity.Active,
                askKeepPeriodicity = false,
            ),
        )

        repo.update(changed, NOW)

        assertEquals(changed, repo.find("mt1"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(T0_TS, text("SELECT created_at FROM maintenance WHERE id = 'mt1'"))

        repo.update(changed.copy(maintenance = changed.maintenance.copy(notes = null)), LATER)
        assertNull(repo.find("mt1")!!.maintenance.notes)
    }

    @Test
    fun updateLeavesAnUnchangedDeadlineUntouchedIncludingUpdatedAt() = runBlocking<Unit> {
        val e = seedForUpdate()

        repo.update(e.copy(maintenance = e.maintenance.copy(title = "Nuovo titolo")), NOW)

        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        listOf("d-date", "d-km", "d-h").forEach { id ->
            assertEquals(id, T0_TS, updatedAt("maintenance_due", id))
        }
        assertEquals(e.dues, repo.find("mt1")!!.dues)
    }

    @Test
    fun updateRewritesAChangedDeadlineInPlaceWithTheSameId() = runBlocking<Unit> {
        val e = seedForUpdate()
        val newDate = dateDue("d-date", date = "2027-01-15", warning = 10L, interval = 1L, intervalUnit = IntervalDateUnit.Years)
        val newKm = kmDue("d-km", target = 6_000_000L, warning = 250_000L, interval = 3_000_000L)

        repo.update(e.copy(dues = listOf(newDate, newKm, e.dues[2])), NOW)

        assertEquals(listOf(newDate, newKm, e.dues[2]), repo.find("mt1")!!.dues)
        assertEquals(3L, count("maintenance_due"))
        assertEquals(NOW_TS, updatedAt("maintenance_due", "d-date"))
        assertEquals(NOW_TS, updatedAt("maintenance_due", "d-km"))
        assertEquals(T0_TS, updatedAt("maintenance_due", "d-h"))
        assertEquals(T0_TS, text("SELECT created_at FROM maintenance_due WHERE id = 'd-km'"))
    }

    @Test
    fun updateSoftDeletesARemovedDeadline() = runBlocking<Unit> {
        val e = seedForUpdate()

        repo.update(e.copy(dues = listOf(e.dues[0], e.dues[1])), NOW)

        assertEquals(listOf(DueUnit.Date, DueUnit.Km), repo.find("mt1")!!.dues.map { it.unit })
        assertEquals(NOW_TS, deletedAt("maintenance_due", "d-h"))
        assertEquals(NOW_TS, updatedAt("maintenance_due", "d-h"))
        assertNull(deletedAt("maintenance_due", "d-km"))
        assertEquals(3L, count("maintenance_due")) // logical deletion, never physical
    }

    @Test
    fun updateInsertsADeadlineOfANewUnit() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d-km")))

        repo.update(e.copy(dues = listOf(kmDue("d-km"), hoursDue("d-new"))), NOW)

        assertEquals(listOf(DueUnit.Km, DueUnit.Hours), repo.find("mt1")!!.dues.map { it.unit })
        assertEquals(NOW_TS, text("SELECT created_at FROM maintenance_due WHERE id = 'd-new'"))
        assertEquals(T0_TS, updatedAt("maintenance_due", "d-km"))
    }

    @Test
    fun updateCanReplaceADeadlineOnTheSameUnitWithANewIdWithoutBreakingTheUniqueIndex() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d-old")))

        repo.update(e.copy(dues = listOf(kmDue("d-new", target = 7_000_000L))), NOW)

        assertEquals(listOf("d-new"), repo.find("mt1")!!.dues.map { it.id })
        assertEquals(7_000_000L, repo.find("mt1")!!.dues.single().targetAmount)
        assertEquals(NOW_TS, deletedAt("maintenance_due", "d-old"))
        assertNull(deletedAt("maintenance_due", "d-new"))
        assertEquals(2L, count("maintenance_due"))
    }

    @Test
    fun updateNeverOverwritesTheStatusEvenWhenAnotherOneIsPassed() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d1")))
        val withClosedStatus = e.copy(
            maintenance = e.maintenance.copy(status = MaintenanceStatus.Closed, title = "Cambio olio 2"),
        )

        repo.update(withClosedStatus, NOW)

        assertEquals("open", text("SELECT status FROM maintenance WHERE id = 'mt1'"))
        assertEquals("Cambio olio 2", text("SELECT title FROM maintenance WHERE id = 'mt1'"))
        assertEquals(MaintenanceStatus.Open, repo.find("mt1")!!.maintenance.status)
    }

    @Test
    fun updateOfAClosedMaintenanceWritesNothingDeadlinesIncluded() = runBlocking<Unit> {
        val closed = seed(entry(maintenance(status = MaintenanceStatus.Closed), kmDue("d1")))

        repo.update(
            closed.copy(
                maintenance = closed.maintenance.copy(title = "Cambiato"),
                dues = listOf(kmDue("d1", target = 9_000_000L), hoursDue("d2")),
            ),
            NOW,
        )

        assertEquals(closed, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(T0_TS, updatedAt("maintenance_due", "d1"))
        assertEquals(1L, count("maintenance_due"))
    }

    @Test
    fun updateOfADeletedMaintenanceWritesNothing() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d1")))
        repo.softDelete("mt1", NOW)

        repo.update(
            e.copy(
                maintenance = e.maintenance.copy(title = "Cambiato"),
                dues = listOf(kmDue("d1", target = 9_000_000L), hoursDue("d2")),
            ),
            LATER,
        )

        assertEquals("Cambio olio", text("SELECT title FROM maintenance WHERE id = 'mt1'"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(NOW_TS, deletedAt("maintenance", "mt1"))
        assertEquals(NOW_TS, deletedAt("maintenance_due", "d1"))
        assertEquals(1L, count("maintenance_due"))
    }

    @Test
    fun updateOfAMissingMaintenanceWritesNothingAndDoesNotFail() = runBlocking<Unit> {
        repo.update(entry(maintenance(id = "ghost"), kmDue("g1", "ghost")), NOW)

        assertEquals(0L, count("maintenance"))
        assertEquals(0L, count("maintenance_due"))
    }

    @Test
    fun updateRollsBackEverythingWhenTheInsertOfADeadlineFails() = runBlocking<Unit> {
        val e = seed(entry(maintenance(), kmDue("d-km"), hoursDue("d-h")))
        // The second km row is new (new id) while "d-km" stays live: the unique index rejects it, after
        // the title, the update of "d-km" and the logical deletion of "d-h" were already executed.
        val bad = e.copy(
            maintenance = e.maintenance.copy(title = "Titolo nuovo"),
            dues = listOf(kmDue("d-km", target = 9_000_000L), kmDue("d-dup", target = 8_000_000L)),
        )

        val failed = runCatching { repo.update(bad, NOW) }.isFailure

        assertTrue(failed)
        assertEquals(e, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertNull(deletedAt("maintenance_due", "d-h"))
        assertEquals(2L, count("maintenance_due"))
    }

    // ---------------------------------------------------------------- softDelete / clearPeriodicity

    @Test
    fun softDeleteDeletesMaintenanceDeadlinesAndHistoryWithTheSameTimestampAndIsIdempotent() = runBlocking<Unit> {
        seed(entry(maintenance(id = "mt1"), kmDue("d1", "mt1"), hoursDue("d2", "mt1")))
        seed(entry(maintenance(id = "mt2"), kmDue("d3", "mt2")))
        insertHistoryRow("h1", maintenanceId = "mt1")
        insertHistoryRow("h1b", maintenanceId = "mt1")
        insertHistoryRow("h2", maintenanceId = "mt2")

        repo.softDelete("mt1", NOW)

        listOf(
            "maintenance" to "mt1",
            "maintenance_due" to "d1",
            "maintenance_due" to "d2",
            "maintenance_history" to "h1",
            "maintenance_history" to "h1b",
        ).forEach { (table, id) ->
            assertEquals("$table $id", NOW_TS, deletedAt(table, id))
            assertEquals("$table $id", NOW_TS, updatedAt(table, id))
        }
        listOf(
            "maintenance" to "mt2",
            "maintenance_due" to "d3",
            "maintenance_history" to "h2",
        ).forEach { (table, id) ->
            assertNull("$table $id", deletedAt(table, id))
            assertEquals("$table $id", T0_TS, updatedAt(table, id))
        }
        assertNull(repo.find("mt1"))
        assertEquals(listOf("mt2"), repo.observeOpen("m1").first().map { it.id })
        assertEquals(listOf("h2"), repo.observeHistory("m1").first().map { it.id })

        // Idempotent: a second call neither fails nor moves the timestamps.
        repo.softDelete("mt1", LATER)
        repo.softDelete("ghost", LATER)
        assertEquals(NOW_TS, deletedAt("maintenance", "mt1"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(NOW_TS, deletedAt("maintenance_due", "d1"))
        assertEquals(NOW_TS, deletedAt("maintenance_history", "h1"))
    }

    @Test
    fun clearPeriodicityOnAnOpenMaintenanceKeepsStatusAndDeadlines() = runBlocking<Unit> {
        val e = seedOpen(Periodicity.Active)

        repo.clearPeriodicity("mt1", NOW)

        val found = repo.find("mt1")!!
        assertEquals(Periodicity.None, found.maintenance.periodicity)
        assertEquals(MaintenanceStatus.Open, found.maintenance.status)
        assertEquals(e.dues, found.dues)
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(T0_TS, updatedAt("maintenance_due", "d1"))
    }

    @Test
    fun clearPeriodicityOnASuspendedMaintenanceKeepsStatusDeadlinesAndHistory() = runBlocking<Unit> {
        val e = seedSuspended()
        insertHistoryRow("h1", choice = "suspended")

        repo.clearPeriodicity("mt1", NOW)

        val found = repo.find("mt1")!!
        assertEquals(MaintenanceStatus.Closed, found.maintenance.status)
        assertEquals(Periodicity.None, found.maintenance.periodicity)
        assertEquals(e.dues, found.dues)
        assertEquals(1L, count("maintenance_history", "deleted_at IS NULL"))
        assertEquals(T0_TS, updatedAt("maintenance_history", "h1"))
        assertEquals(T0_TS, updatedAt("maintenance_due", "d1"))
        assertTrue(repo.observeSuspended("m1").first().isEmpty())
    }

    // ---------------------------------------------------------------- applyClosure

    @Test
    fun closureWithPeriodicityNoneWritesHistoryAndManualReadingWithoutRenewal() = runBlocking<Unit> {
        val e = seedOpen(Periodicity.None)
        val plan = closure(
            history = historyEntry(hoursS = 36_000L),
            reading = reading(hoursS = 36_000L),
        )

        assertTrue(repo.applyClosure(plan))

        val found = repo.find("mt1")!!
        assertEquals(MaintenanceStatus.Closed, found.maintenance.status)
        assertEquals(Periodicity.None, found.maintenance.periodicity)
        assertEquals(e.dues, found.dues)
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(listOf(plan.history), repo.observeHistory("m1").first())
        assertEquals("not_periodic", text("SELECT periodicity_choice FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(NOW_TS, text("SELECT created_at FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(1L, count("maintenance"))
        assertEquals(1L, count("odometer_reading"))
        assertEquals("manual", text("SELECT source FROM odometer_reading WHERE id = 'r1'"))
        assertEquals(5_000_000L, t.scalar("SELECT km_m FROM odometer_reading WHERE id = 'r1'"))
        assertEquals(36_000L, t.scalar("SELECT hours_s FROM odometer_reading WHERE id = 'r1'"))
        assertEquals("2026-12-03", text("SELECT reading_date FROM odometer_reading WHERE id = 'r1'"))
    }

    @Test
    fun closureWithSuspendedPeriodicityLeavesTheMaintenanceSuspended() = runBlocking<Unit> {
        seedOpen(Periodicity.Active)
        val plan = closure(
            closedPeriodicity = Periodicity.Suspended,
            history = historyEntry(choice = PeriodicityChoice.Suspended),
        )

        assertTrue(repo.applyClosure(plan))

        val found = repo.find("mt1")!!
        assertEquals(MaintenanceStatus.Closed, found.maintenance.status)
        assertEquals(Periodicity.Suspended, found.maintenance.periodicity)
        assertEquals("suspended", text("SELECT periodicity_choice FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(listOf("mt1"), repo.observeSuspended("m1").first().map { it.id })
        assertTrue(repo.observeOpen("m1").first().isEmpty())
        assertEquals(0L, count("odometer_reading"))
        assertEquals(1L, count("maintenance"))
    }

    @Test
    fun closureWithRenewalInsertsTheRenewedMaintenanceAndItsDeadlines() = runBlocking<Unit> {
        val old = seedOpen(Periodicity.Active)
        val renewal = renewed("mt2")
        val plan = closure(
            history = historyEntry(choice = PeriodicityChoice.Kept),
            renewal = renewal,
            reading = reading(),
        )

        assertTrue(repo.applyClosure(plan))

        val closed = repo.find("mt1")!!
        assertEquals(MaintenanceStatus.Closed, closed.maintenance.status)
        assertEquals(Periodicity.None, closed.maintenance.periodicity)
        assertEquals(old.dues, closed.dues)
        assertEquals(renewal, repo.find("mt2"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt2"))
        assertEquals(NOW_TS, text("SELECT created_at FROM maintenance WHERE id = 'mt2'"))
        assertEquals(listOf("mt2"), repo.observeOpen("m1").first().map { it.id })
        assertEquals("kept", text("SELECT periodicity_choice FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(2L, count("maintenance"))
        assertEquals(2L, count("maintenance_due"))
        assertEquals(1L, count("odometer_reading"))
    }

    @Test
    fun closureReadingNeverOverwritesTheReadingsOfTheSameDate() = runBlocking<Unit> {
        t.exec(Fx.odometer(id = "'o1'", readingDate = "'2026-12-03'", kmM = "4000000"))
        seedOpen(Periodicity.None)

        assertTrue(repo.applyClosure(closure(reading = reading(id = "r1", date = "2026-12-03", kmM = 5_000_000L))))

        assertEquals(2L, count("odometer_reading", "deleted_at IS NULL"))
        assertEquals(4_000_000L, t.scalar("SELECT km_m FROM odometer_reading WHERE id = 'o1'"))
        assertNull(deletedAt("odometer_reading", "o1"))
        assertNull(deletedAt("odometer_reading", "r1"))
    }

    @Test
    fun closureOnAClosedMaintenanceReturnsFalseWithoutWriting() = runBlocking<Unit> {
        val closed = seed(entry(maintenance(status = MaintenanceStatus.Closed), kmDue("d1")))

        val applied = repo.applyClosure(closure(renewal = renewed("mt2"), reading = reading()))

        assertFalse(applied)
        assertEquals(closed, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(1L, count("maintenance"))
        assertEquals(0L, count("maintenance_history"))
        assertEquals(0L, count("odometer_reading"))
    }

    @Test
    fun closureOnADeletedMaintenanceReturnsFalseWithoutWriting() = runBlocking<Unit> {
        seedOpen(Periodicity.None)
        repo.softDelete("mt1", NOW)

        val applied = repo.applyClosure(closure(renewal = renewed("mt2"), reading = reading(), now = LATER))

        assertFalse(applied)
        assertEquals(NOW_TS, deletedAt("maintenance", "mt1"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(1L, count("maintenance"))
        assertEquals(0L, count("maintenance_history", "deleted_at IS NULL"))
        assertEquals(0L, count("odometer_reading"))
    }

    @Test
    fun closureOnAMissingMaintenanceReturnsFalseWithoutWriting() = runBlocking<Unit> {
        val applied = repo.applyClosure(
            closure(maintenanceId = "ghost", renewal = renewed("mt2"), reading = reading()),
        )

        assertFalse(applied)
        assertEquals(0L, count("maintenance"))
        assertEquals(0L, count("maintenance_history"))
        assertEquals(0L, count("odometer_reading"))
    }

    @Test
    fun closureRollsBackWhenTheHistoryViolatesAForeignKey() = runBlocking<Unit> {
        val e = seedOpen(Periodicity.Active)

        val failed = runCatching {
            repo.applyClosure(closure(history = historyEntry(motorcycleId = "missing"), reading = reading()))
        }.isFailure

        assertTrue(failed)
        assertEquals(e, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(0L, count("maintenance_history"))
        assertEquals(0L, count("odometer_reading"))
        assertEquals(listOf("mt1"), repo.observeOpen("m1").first().map { it.id })
    }

    @Test
    fun closureRollsBackWhenTheReadingViolatesAForeignKey() = runBlocking<Unit> {
        val e = seedOpen(Periodicity.Active)

        val failed = runCatching {
            repo.applyClosure(
                closure(
                    history = historyEntry(choice = PeriodicityChoice.Kept),
                    renewal = renewed("mt2"),
                    reading = reading(motorcycleId = "missing"),
                ),
            )
        }.isFailure

        // History and renewal were already inserted when the reading failed: all must be gone.
        assertTrue(failed)
        assertEquals(e, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(1L, count("maintenance"))
        assertEquals(1L, count("maintenance_due"))
        assertEquals(0L, count("maintenance_history"))
        assertEquals(0L, count("odometer_reading"))
    }

    @Test
    fun closureRollsBackWhenTheRenewalHasTwoDeadlinesOnTheSameUnit() = runBlocking<Unit> {
        val e = seedOpen(Periodicity.Active)
        val badRenewal = entry(
            maintenance(id = "mt2", periodicity = Periodicity.Active, createdAt = NOW),
            kmDue("d2", "mt2", target = 10_000_000L, interval = 5_000_000L),
            kmDue("d3", "mt2", target = 11_000_000L, interval = 5_000_000L),
        )

        val failed = runCatching {
            repo.applyClosure(
                closure(
                    history = historyEntry(choice = PeriodicityChoice.Kept),
                    renewal = badRenewal,
                    reading = reading(),
                ),
            )
        }.isFailure

        assertTrue(failed)
        assertEquals(e, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(1L, count("maintenance"))
        assertEquals(1L, count("maintenance_due"))
        assertEquals(0L, count("maintenance_history"))
        assertEquals(0L, count("odometer_reading"))
    }

    // ---------------------------------------------------------------- applyClosure with a work

    /** "sys" and "f1" of m1, "sys2" and "foreign" of m2, "gone" deleted (m1). */
    private fun seedFolders() {
        t.execAll(
            Fx.folder(id = "'sys'", name = "'Manutenzioni'", isSystem = "1"),
            Fx.folder(),
            Fx.folder(id = "'sys2'", motorcycleId = "'m2'", name = "'Manutenzioni'", isSystem = "1"),
            Fx.folder(id = "'foreign'", motorcycleId = "'m2'"),
            Fx.folder(id = "'gone'"),
            "UPDATE folder SET deleted_at = ${Fx.TS} WHERE id = 'gone'",
        )
    }

    private fun newFolder(parentId: String? = "sys") =
        Folder("nf", "m1", parentId, "Cambio olio", false, NOW)

    private fun workAttribute(id: String = "a-new", position: Int = 0) =
        WorkAttribute(id, "w-new", "Olio", AttributeValue.TextValue("10W40"), null, position)

    private fun linkedClosure(
        folderId: String = "f1",
        folder: Folder? = null,
        motorcycleId: String = "m1",
        attributes: List<WorkAttribute> = listOf(workAttribute()),
        renewal: MaintenanceWithDues? = null,
        reading: OdometerReading? = null,
    ): ClosurePlan {
        val work = Work(
            "w-new", motorcycleId, folder?.id ?: folderId, "Cambio olio", null, WorkStatus.Done,
            5_000_000L, null, LocalDate.parse("2026-12-03"), null, NOW,
        )
        return closure(
            history = historyEntry(workId = "w-new"),
            renewal = renewal,
            reading = reading,
        ).copy(work = LinkedWorkPlan(WorkWithAttributes(work, attributes), folder))
    }

    private fun assertNothingLinkedWasWritten(label: String) {
        assertEquals(label, "open", text("SELECT status FROM maintenance WHERE id = 'mt1'"))
        assertEquals(label, T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(label, 0L, count("folder", "id = 'nf'"))
        assertEquals(label, 0L, count("work"))
        assertEquals(label, 0L, count("work_attribute"))
        assertEquals(label, 0L, count("maintenance_history"))
        assertEquals(label, 1L, count("maintenance"))
        assertEquals(label, 0L, count("odometer_reading"))
    }

    @Test
    fun closureWithAWorkInAnExistingFolderWritesTheWorkAndLinksTheHistory() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.None)

        assertTrue(repo.applyClosure(linkedClosure()))

        assertEquals("closed", text("SELECT status FROM maintenance WHERE id = 'mt1'"))
        assertEquals("f1", text("SELECT folder_id FROM work WHERE id = 'w-new'"))
        assertEquals(NOW_TS, updatedAt("work", "w-new"))
        assertEquals("w-new", text("SELECT work_id FROM work_attribute WHERE id = 'a-new'"))
        assertEquals("w-new", text("SELECT work_id FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(1L, t.scalar("SELECT had_linked_work FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(LinkedWork.Alive("w-new"), repo.observeHistory("m1").first().single().linkedWork)
    }

    @Test
    fun closureWithANewFolderCreatesItInsideTheSystemFolderWithRenewalAndReading() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.Active)

        val plan = linkedClosure(folder = newFolder(), renewal = renewed("mt2"), reading = reading())
        assertTrue(repo.applyClosure(plan))

        assertEquals("sys", text("SELECT parent_id FROM folder WHERE id = 'nf'"))
        assertEquals(0L, t.scalar("SELECT is_system FROM folder WHERE id = 'nf'"))
        assertEquals(NOW_TS, updatedAt("folder", "nf"))
        assertEquals("nf", text("SELECT folder_id FROM work WHERE id = 'w-new'"))
        assertEquals("w-new", text("SELECT work_id FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(listOf("mt2"), repo.observeOpen("m1").first().map { it.id })
        assertEquals(1L, count("odometer_reading"))
    }

    @Test
    fun closureWithADeletedSystemOrForeignFolderReturnsFalseWithoutWriting() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.None)

        for (folder in listOf("missing", "gone", "sys", "foreign")) {
            assertFalse(folder, repo.applyClosure(linkedClosure(folderId = folder, reading = reading())))
            assertNothingLinkedWasWritten(folder)
        }
    }

    @Test
    fun closureWithANewFolderUnderAnInvalidParentReturnsFalseWithoutWriting() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.None)

        for (parent in listOf(null, "missing", "gone", "f1", "sys2")) {
            assertFalse("$parent", repo.applyClosure(linkedClosure(folder = newFolder(parent))))
            assertNothingLinkedWasWritten("$parent")
        }

        t.exec("UPDATE folder SET deleted_at = ${Fx.TS} WHERE id = 'sys'")
        assertFalse(repo.applyClosure(linkedClosure(folder = newFolder())))
        assertNothingLinkedWasWritten("deleted system folder")
    }

    @Test
    fun closureWithAWorkOfAnotherOrDeletedMotorcycleReturnsFalseWithoutWriting() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.None)

        assertFalse(repo.applyClosure(linkedClosure(folderId = "foreign", motorcycleId = "m2")))
        assertNothingLinkedWasWritten("other motorcycle")

        t.exec("UPDATE motorcycle SET deleted_at = ${Fx.TS} WHERE id = 'm1'")
        assertFalse(repo.applyClosure(linkedClosure()))
        assertNothingLinkedWasWritten("deleted motorcycle")
    }

    @Test
    fun closureWithAWorkRollsBackWhenAnAttributeFails() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.None)
        // State, folder and work are already written when the duplicate id fails.
        val duplicated = listOf(workAttribute(), workAttribute(position = 1))

        val failed = runCatching {
            repo.applyClosure(linkedClosure(folder = newFolder(), attributes = duplicated, reading = reading()))
        }.isFailure

        assertTrue(failed)
        assertNothingLinkedWasWritten("attribute")
    }

    @Test
    fun closureWithAWorkRollsBackWhenTheRenewalFails() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.Active)
        val badRenewal = entry(
            maintenance(id = "mt2", periodicity = Periodicity.Active, createdAt = NOW),
            kmDue("d2", "mt2"),
            kmDue("d3", "mt2"),
        )

        val failed = runCatching {
            repo.applyClosure(linkedClosure(folder = newFolder(), renewal = badRenewal))
        }.isFailure

        assertTrue(failed)
        assertNothingLinkedWasWritten("renewal")
    }

    @Test
    fun closureWhoseHistoryDoesNotCarryTheWorkIdThrowsWithoutWriting() = runBlocking<Unit> {
        seedFolders()
        seedOpen(Periodicity.None)
        val plan = linkedClosure().copy(history = historyEntry())

        val error = runCatching { repo.applyClosure(plan) }.exceptionOrNull()

        assertTrue("got $error", error is IllegalArgumentException)
        assertNothingLinkedWasWritten("history without work id")
    }

    @Test
    fun anArchivedLinkedWorkIsAliveAndADeletedOneIsNot() = runBlocking<Unit> {
        seed(entry(maintenance(), kmDue("d1")))
        t.execAll(
            Fx.folder(),
            Fx.work(id = "'w-arch'", archivedAt = Fx.TS),
            Fx.work(id = "'w-del'", archivedAt = Fx.TS),
            "UPDATE work SET deleted_at = ${Fx.TS} WHERE id = 'w-del'",
        )
        insertHistoryRow("h-arch", workId = "w-arch")
        insertHistoryRow("h-del", workId = "w-del")

        val byId = repo.observeHistory("m1").first().associateBy { it.id }

        assertEquals(LinkedWork.Alive("w-arch"), byId.getValue("h-arch").linkedWork)
        assertEquals(LinkedWork.Deleted, byId.getValue("h-del").linkedWork)
    }

    // ---------------------------------------------------------------- applyReactivation

    @Test
    fun reactivationSetsTheOldOneToNoneAndInsertsTheNewActiveOne() = runBlocking<Unit> {
        val old = seedSuspended()
        val fresh = renewed("mt2")

        assertTrue(repo.applyReactivation(ReactivationPlan(suspendedId = "mt1", reactivated = fresh, now = NOW)))

        val oldFound = repo.find("mt1")!!
        assertEquals(MaintenanceStatus.Closed, oldFound.maintenance.status)
        assertEquals(Periodicity.None, oldFound.maintenance.periodicity)
        assertEquals(old.dues, oldFound.dues)
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
        assertEquals(fresh, repo.find("mt2"))
        assertEquals(listOf("mt2"), repo.observeOpen("m1").first().map { it.id })
        assertTrue(repo.observeSuspended("m1").first().isEmpty())
    }

    @Test
    fun aSecondReactivationOfTheSameMaintenanceReturnsFalseWithoutWriting() = runBlocking<Unit> {
        seedSuspended()
        assertTrue(repo.applyReactivation(ReactivationPlan("mt1", renewed("mt2"), NOW)))

        val second = repo.applyReactivation(ReactivationPlan("mt1", renewed("mt3"), LATER))

        assertFalse(second)
        assertNull(repo.find("mt3"))
        assertEquals(2L, count("maintenance"))
        assertEquals(NOW_TS, updatedAt("maintenance", "mt1"))
    }

    @Test
    fun reactivationReturnsFalseWhenTheMaintenanceIsNotSuspended() = runBlocking<Unit> {
        seed(entry(maintenance(id = "closed", status = MaintenanceStatus.Closed), kmDue("c-km", "closed")))
        seed(entry(maintenance(id = "active", periodicity = Periodicity.Active), kmDue("a-km", "active")))

        assertFalse(repo.applyReactivation(ReactivationPlan("closed", renewed("mt2"), NOW)))
        assertFalse(repo.applyReactivation(ReactivationPlan("active", renewed("mt3"), NOW)))
        assertFalse(repo.applyReactivation(ReactivationPlan("ghost", renewed("mt4"), NOW)))

        assertEquals(2L, count("maintenance"))
        assertEquals(2L, count("maintenance_due"))
        assertEquals(T0_TS, updatedAt("maintenance", "closed"))
        assertEquals(T0_TS, updatedAt("maintenance", "active"))
    }

    @Test
    fun reactivationRollsBackAndLeavesTheOldOneSuspendedWhenTheInsertFails() = runBlocking<Unit> {
        val old = seedSuspended()

        // The "new" maintenance reuses the id "mt1": the insert fails after the old one was set to none.
        val failed = runCatching {
            repo.applyReactivation(ReactivationPlan("mt1", renewed("mt1"), NOW))
        }.isFailure

        assertTrue(failed)
        assertEquals(old, repo.find("mt1"))
        assertEquals(T0_TS, updatedAt("maintenance", "mt1"))
        assertEquals(1L, count("maintenance"))
        assertEquals(1L, count("maintenance_due"))
        assertEquals(listOf("mt1"), repo.observeSuspended("m1").first().map { it.id })
    }

    // ---------------------------------------------------------------- history

    @Test
    fun observeHistoryRoundTripsAWrittenClosure() = runBlocking<Unit> {
        seedOpen(Periodicity.None)
        val h = historyEntry(
            closedOn = "2026-12-02",
            kmM = 5_123_456L,
            hoursS = 36_000L,
            choice = PeriodicityChoice.Kept,
            createdAt = Instant.parse("2026-12-03T09:00:00.456Z"),
        )

        assertTrue(repo.applyClosure(closure(history = h)))

        assertEquals(listOf(h), repo.observeHistory("m1").first())
        assertEquals("2026-12-03T09:00:00.456Z", text("SELECT created_at FROM maintenance_history WHERE id = 'h1'"))
        assertEquals("2026-12-02", text("SELECT closed_on FROM maintenance_history WHERE id = 'h1'"))
    }

    @Test
    fun observeHistoryIsInTheOfficialOrder() = runBlocking<Unit> {
        seed(entry(maintenance(), kmDue("d1")))
        insertHistoryRow("a", closedOn = "2026-11-20")
        insertHistoryRow("b", closedOn = "2026-12-01", createdAt = "2026-12-01T08:00:00.000Z")
        insertHistoryRow("c", closedOn = "2026-12-01", createdAt = "2026-12-01T09:00:00.000Z")
        insertHistoryRow("d", closedOn = "2026-12-01", createdAt = "2026-12-01T09:00:00.000Z")

        val list = repo.observeHistory("m1").first()

        // closed_on DESC, created_at DESC, id DESC
        assertEquals(listOf("d", "c", "b", "a"), list.map { it.id })
        assertEquals(list.sortedWith(HistoryEntry.OfficialOrder), list)
    }

    @Test
    fun observeHistoryFiltersByMotorcycleAndExcludesDeletedRows() = runBlocking<Unit> {
        seed(entry(maintenance(), kmDue("d1")))
        seed(entry(maintenance(id = "mt-m2", motorcycleId = "m2"), kmDue("d2", "mt-m2")))
        insertHistoryRow("live")
        insertHistoryRow("gone", deletedAt = DELETED_TS)
        insertHistoryRow("other", motorcycleId = "m2", maintenanceId = "mt-m2")

        assertEquals(listOf("live"), repo.observeHistory("m1").first().map { it.id })
        assertEquals(listOf("other"), repo.observeHistory("m2").first().map { it.id })
    }

    @Test
    fun workDeletedCoversNoWorkLiveWorkDeletedWorkAndPurgedWork() = runBlocking<Unit> {
        seed(entry(maintenance(), kmDue("d1")))
        t.execAll(Fx.folder(), Fx.work(), Fx.work(id = "'w-del'"), Fx.work(id = "'w-purged'"))
        insertHistoryRow("h-none", createdAt = "2026-12-01T10:00:01.000Z")
        insertHistoryRow("h-live", workId = "w1", createdAt = "2026-12-01T10:00:02.000Z")
        insertHistoryRow("h-deleted", workId = "w-del", createdAt = "2026-12-01T10:00:03.000Z")
        insertHistoryRow("h-purged", workId = "w-purged", createdAt = "2026-12-01T10:00:04.000Z")
        t.exec("UPDATE work SET deleted_at = '$DELETED_TS' WHERE id = 'w-del'")
        // Physical purge of a work: the domain clears work_id first, then deletes the row.
        t.exec("UPDATE maintenance_history SET work_id = NULL WHERE work_id = 'w-purged'")
        t.exec("DELETE FROM work WHERE id = 'w-purged'")

        val byId = repo.observeHistory("m1").first().associateBy { it.id }

        val none = byId.getValue("h-none")
        assertFalse(none.hadLinkedWork)
        assertFalse(none.workDeleted)

        val live = byId.getValue("h-live")
        assertEquals("w1", live.workId)
        assertTrue(live.hadLinkedWork)
        assertTrue(live.linkedWorkAlive)
        assertFalse(live.workDeleted)

        val deleted = byId.getValue("h-deleted")
        assertEquals("w-del", deleted.workId)
        assertFalse(deleted.linkedWorkAlive)
        assertTrue(deleted.workDeleted)

        val purged = byId.getValue("h-purged")
        assertNull(purged.workId)
        assertTrue(purged.hadLinkedWork)
        assertTrue(purged.workDeleted)
    }

    @Test
    fun observeHistoryEmitsAgainWhenTheLinkedWorkIsDeleted() = runBlocking<Unit> {
        seed(entry(maintenance(), kmDue("d1")))
        t.execAll(Fx.folder(), Fx.work())
        insertHistoryRow("h1", workId = "w1")
        val emissions = async(Dispatchers.Unconfined) { repo.observeHistory("m1").take(2).toList() }

        t.exec("UPDATE work SET deleted_at = '$DELETED_TS' WHERE id = 'w1'")
        // The work repository (Step 6) notifies through its generated queries; a raw statement does not,
        // so the change of the `work` table is notified by hand.
        t.driver.notifyListeners("work")

        val list = withTimeout(5_000) { emissions.await() }
        assertFalse(list[0].single().workDeleted)
        assertTrue(list[1].single().workDeleted)
    }

    @Test
    fun aClosureWithAWorkIdOfAMissingWorkIsRejectedByTheForeignKeyAndRollsBack() = runBlocking<Unit> {
        val e = seedOpen(Periodicity.None)

        val failed = runCatching {
            repo.applyClosure(closure(history = historyEntry(workId = "ghost")))
        }.isFailure

        assertTrue(failed)
        assertEquals(e, repo.find("mt1"))
        assertEquals(0L, count("maintenance_history"))
    }

    // ---------------------------------------------------------------- countOpenWithHoursDue

    @Test
    fun countOpenWithHoursDueCountsOnlyOpenMaintenancesWithALiveHoursDeadline() = runBlocking<Unit> {
        seed(entry(maintenance(id = "a"), hoursDue("a-h", "a"))) // counted
        seed(entry(maintenance(id = "b"), kmDue("b-km", "b"))) // km only
        seed(entry(maintenance(id = "c"), kmDue("c-km", "c"), hoursDue("c-h", "c"))) // counted once
        seed(entry(maintenance(id = "closed", status = MaintenanceStatus.Closed), hoursDue("closed-h", "closed")))
        seed(
            entry(
                maintenance(id = "susp", status = MaintenanceStatus.Closed, periodicity = Periodicity.Suspended),
                hoursDue("susp-h", "susp"),
            ),
        )
        seed(entry(maintenance(id = "del"), hoursDue("del-h", "del")))
        repo.softDelete("del", NOW)
        seed(entry(maintenance(id = "due-del"), hoursDue("due-del-h", "due-del")))
        t.exec("UPDATE maintenance_due SET deleted_at = '$DELETED_TS' WHERE id = 'due-del-h'")
        seed(entry(maintenance(id = "other", motorcycleId = "m2"), hoursDue("other-h", "other")))

        assertEquals(2, repo.countOpenWithHoursDue("m1"))
        assertEquals(1, repo.countOpenWithHoursDue("m2"))
        assertEquals(0, repo.countOpenWithHoursDue("ghost"))
    }
}

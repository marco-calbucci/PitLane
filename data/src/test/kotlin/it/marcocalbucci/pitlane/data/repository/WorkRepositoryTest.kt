package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.repository.MaintenanceReopening
import it.marcocalbucci.pitlane.domain.repository.WorkDeletionPlan
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [SqlDelightWorkRepository] on the real schema (JDBC, foreign keys ON). m1 and m2 are live, m3 is
 * deleted. Folders: "sys" (system folder of m1), "f1" and "f2" (m1), "sub" (inside "sys"),
 * "foreign" (m2), "gone" (deleted, m1), "f3" (live, of the deleted m3). Raw fixtures have
 * created_at and updated_at [Fx.TS].
 */
class WorkRepositoryTest {
    private val now = Instant.parse("2026-12-10T08:00:00.000Z")
    private val nowText = "2026-12-10T08:00:00.000Z"
    private val later = Instant.parse("2026-12-10T09:00:00.000Z")
    private val laterText = "2026-12-10T09:00:00.000Z"
    private val tsText = "2026-11-30T10:00:00.000Z"
    private val stored = Instant.parse(tsText)
    private val created = Instant.parse("2026-12-01T10:00:00.000Z")
    private val day = LocalDate.parse("2026-12-05")

    private lateinit var db: TestDatabase
    private lateinit var repo: SqlDelightWorkRepository

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repo = SqlDelightWorkRepository(db.db, EmptyCoroutineContext)
        db.execAll(
            Fx.motorcycle(),
            Fx.motorcycle(id = "'m2'"),
            Fx.motorcycle(id = "'m3'", deletedAt = Fx.TS),
            Fx.folder(id = "'sys'", name = "'Manutenzioni'", isSystem = "1"),
            Fx.folder(),
            Fx.folder(id = "'f2'", name = "'Motore'"),
            Fx.folder(id = "'sub'", parentId = "'sys'", name = "'Tagliando'"),
            Fx.folder(id = "'foreign'", motorcycleId = "'m2'"),
            Fx.folder(id = "'gone'"),
            Fx.folder(id = "'f3'", motorcycleId = "'m3'"),
            "UPDATE folder SET deleted_at = ${Fx.TS} WHERE id = 'gone'",
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Suppress("LongParameterList")
    private fun work(
        id: String = "w1",
        folderId: String = "f1",
        motorcycleId: String = "m1",
        title: String = "Catena",
        notes: String? = null,
        status: WorkStatus = WorkStatus.Todo,
        kmM: Long = 1000,
        hoursS: Long? = null,
        workDate: LocalDate? = null,
        archivedAt: Instant? = null,
        createdAt: Instant = created,
    ) = Work(id, motorcycleId, folderId, title, notes, status, kmM, hoursS, workDate, archivedAt, createdAt)

    private fun attribute(
        id: String,
        value: AttributeValue,
        position: Int,
        name: String = "Attributo $id",
        unit: String? = null,
    ) = WorkAttribute(id, "w1", name, value, unit, position)

    /** The attribute written by [Fx.attribute] with default values. */
    private val storedA1 = attribute("a1", AttributeValue.NumberValue(42.5), 0, name = "Coppia", unit = "Nm")

    private fun reading(motorcycleId: String = "m1") = OdometerReading(
        id = "o2",
        motorcycleId = motorcycleId,
        readingDate = LocalDate.parse("2026-11-30"),
        kmM = 2000,
        hoursS = null,
        notes = null,
        source = ReadingSource.Manual,
        createdAt = created,
    )

    private fun count(table: String): Long? = db.scalar("SELECT count(*) FROM $table")

    private fun workField(id: String, column: String): String? =
        db.scalarText("SELECT $column FROM work WHERE id = '$id'")

    private fun attributeField(id: String, column: String): String? =
        db.scalarText("SELECT $column FROM work_attribute WHERE id = '$id'")

    private fun markDeleted(workId: String) {
        db.exec("UPDATE work SET deleted_at = ${Fx.TS} WHERE id = '$workId'")
    }

    // --- create and read ---

    @Test
    fun createWritesTheWorkAndItsAttributesAndFindReturnsThemByPosition() {
        runBlocking {
            val number = attribute("a1", AttributeValue.NumberValue(42.5), 1, unit = "Nm")
            val text = attribute("a2", AttributeValue.TextValue("Usata"), 0)
            val date = attribute("a3", AttributeValue.DateValue(day), 2)
            val entry = WorkWithAttributes(
                work(notes = "Note", status = WorkStatus.InProgress, hoursS = 3600, workDate = day),
                listOf(number, text, date),
            )

            assertEquals(true, repo.create(entry, null, now))

            assertEquals(WorkWithAttributes(entry.work, listOf(text, number, date)), repo.find("w1"))
            assertEquals("2026-12-01T10:00:00.000Z", workField("w1", "created_at"))
            assertEquals(nowText, workField("w1", "updated_at"))
            assertEquals("in_progress", workField("w1", "status"))
            assertEquals(nowText, attributeField("a1", "created_at"))
            assertEquals(nowText, attributeField("a1", "updated_at"))
            assertEquals(0L, count("odometer_reading"))
        }
    }

    @Test
    fun aWorkWithoutAttributesIsFoundWithAnEmptyList() {
        runBlocking {
            assertEquals(true, repo.create(WorkWithAttributes(work(), emptyList()), null, now))

            assertEquals(WorkWithAttributes(work(), emptyList()), repo.find("w1"))
        }
    }

    @Test
    fun createWritesTheReadingWithoutOverwritingTheSameDate() {
        runBlocking {
            db.exec(Fx.odometer())

            assertEquals(true, repo.create(WorkWithAttributes(work(), emptyList()), reading(), now))

            assertEquals(
                2L,
                db.scalar("SELECT count(*) FROM odometer_reading WHERE reading_date = '2026-11-30' AND deleted_at IS NULL"),
            )
            assertEquals("manual", db.scalarText("SELECT source FROM odometer_reading WHERE id = 'o2'"))
            assertEquals(nowText, db.scalarText("SELECT updated_at FROM odometer_reading WHERE id = 'o2'"))
        }
    }

    @Test
    fun createIsRefusedForAnInvalidFolderAndWritesNothing() {
        runBlocking {
            val attributes = listOf(attribute("a1", AttributeValue.TextValue("x"), 0))

            for (folder in listOf("missing", "gone", "sys", "foreign")) {
                val entry = WorkWithAttributes(work(folderId = folder), attributes)
                assertEquals("folder $folder", false, repo.create(entry, reading(), now))
            }

            assertEquals(0L, count("work"))
            assertEquals(0L, count("work_attribute"))
            assertEquals(0L, count("odometer_reading"))
        }
    }

    @Test
    fun createIsRefusedForADeletedMotorcycleOrAReadingOfAnotherMotorcycle() {
        runBlocking {
            val ofDeleted = WorkWithAttributes(work(folderId = "f3", motorcycleId = "m3"), emptyList())
            assertEquals(false, repo.create(ofDeleted, null, now))

            assertEquals(false, repo.create(WorkWithAttributes(work(), emptyList()), reading("m2"), now))

            assertEquals(0L, count("work"))
            assertEquals(0L, count("odometer_reading"))
        }
    }

    @Test
    fun aWorkCanBeCreatedInASubfolderOfTheSystemFolder() {
        runBlocking {
            assertEquals(true, repo.create(WorkWithAttributes(work(folderId = "sub"), emptyList()), null, now))
        }
    }

    @Test
    fun aFailingAttributeRollsBackTheWholeCreation() {
        runBlocking {
            val duplicate = attribute("a1", AttributeValue.TextValue("x"), 0)
            val entry = WorkWithAttributes(work(), listOf(duplicate, duplicate.copy(position = 1)))

            val error = runCatching { repo.create(entry, reading(), now) }.exceptionOrNull()

            assertTrue("expected an SQL error", error != null)
            assertEquals(0L, count("work"))
            assertEquals(0L, count("work_attribute"))
            assertEquals(0L, count("odometer_reading"))
        }
    }

    @Test
    fun findReturnsNullForAMissingOrDeletedWorkAndSkipsDeletedAttributes() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.attribute(id = "'a2'", name = "'Vecchio'", position = "1"),
                "UPDATE work_attribute SET deleted_at = ${Fx.TS} WHERE id = 'a2'",
                Fx.work(id = "'w2'"),
            )
            markDeleted("w2")

            assertEquals(listOf(storedA1), repo.find("w1")?.attributes)
            assertNull(repo.find("w2"))
            assertNull(repo.find("missing"))
            assertNull(repo.observeDetail("w2").first())
        }
    }

    @Test
    fun listsHideArchivedAndDeletedWorksAndCountIncludesArchived() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.work(id = "'w2'", status = "'in_progress'"),
                Fx.work(id = "'w3'", archivedAt = Fx.TS),
                Fx.work(id = "'w4'"),
                Fx.work(id = "'w5'", folderId = "'f2'", status = "'done'"),
                Fx.work(id = "'w6'", motorcycleId = "'m2'", folderId = "'foreign'"),
            )
            markDeleted("w4")

            // Same created_at: the tie is broken by id DESC.
            assertEquals(listOf("w2", "w1"), repo.observeByFolder("f1").first().map { it.id })
            assertEquals(listOf("w3"), repo.observeArchived("m1").first().map { it.id })
            assertEquals(listOf("w2", "w1"), repo.observePending("m1").first().map { it.id })
            assertEquals(3, repo.countLiveInFolder("f1"))
            assertEquals(0, repo.countLiveInFolder("gone"))
        }
    }

    @Test
    fun observeDetailEmitsAgainAfterAnAttributeIsAdded() {
        runBlocking {
            db.exec(Fx.work())
            val firstReceived = CompletableDeferred<Unit>()
            val emissions = async {
                repo.observeDetail("w1")
                    .onEach { firstReceived.complete(Unit) }
                    .take(2)
                    .toList()
            }
            withTimeout(5_000) { firstReceived.await() }

            val added = attribute("a1", AttributeValue.TextValue("Nuovo"), 0)
            repo.update(WorkWithAttributes(work(createdAt = stored), listOf(added)), now)

            val details = withTimeout(5_000) { emissions.await() }
            assertEquals(emptyList<WorkAttribute>(), details[0]?.attributes)
            assertEquals(listOf(added), details[1]?.attributes)
        }
    }

    // --- update ---

    @Test
    fun updateChangesTheFieldsAndReconcilesTheAttributesById() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.attribute(id = "'a2'", name = "'Nota'", valueType = "'text'", valueNumber = "NULL", valueText = "'ok'", position = "1"),
            )
            val changed = attribute("a1", AttributeValue.TextValue("Serrata"), 1, name = "Coppia")
            val added = attribute("a3", AttributeValue.DateValue(day), 0, name = "Controllo")
            // Folder, motorcycle, archive state and creation time of the entry must be ignored.
            val entry = WorkWithAttributes(
                work(
                    folderId = "f2",
                    motorcycleId = "m2",
                    title = "Catena nuova",
                    notes = "Tesa",
                    status = WorkStatus.Done,
                    kmM = 2000,
                    hoursS = 3600,
                    workDate = day,
                    archivedAt = now,
                ),
                listOf(changed, added),
            )

            assertEquals(true, repo.update(entry, now))

            val expectedWork = work(
                title = "Catena nuova",
                notes = "Tesa",
                status = WorkStatus.Done,
                kmM = 2000,
                hoursS = 3600,
                workDate = day,
                createdAt = stored,
            )
            assertEquals(WorkWithAttributes(expectedWork, listOf(added, changed)), repo.find("w1"))
            assertEquals(nowText, workField("w1", "updated_at"))
            assertNull(workField("w1", "archived_at"))
            assertEquals(nowText, attributeField("a1", "updated_at"))
            assertNull(attributeField("a1", "value_number"))
            assertEquals(nowText, attributeField("a2", "deleted_at"))
            assertEquals(nowText, attributeField("a3", "created_at"))
            assertEquals("w1", attributeField("a3", "work_id"))
        }
    }

    @Test
    fun anUnchangedAttributeIsNotWritten() {
        runBlocking {
            db.execAll(Fx.work(), Fx.attribute())

            assertEquals(true, repo.update(WorkWithAttributes(work(createdAt = stored), listOf(storedA1)), now))

            assertEquals(tsText, attributeField("a1", "updated_at"))
        }
    }

    @Test
    fun anArchivedWorkCanBeUpdatedAndStaysArchived() {
        runBlocking {
            db.exec(Fx.work(archivedAt = Fx.TS))

            val entry = WorkWithAttributes(work(title = "Pignone", archivedAt = null, createdAt = stored), emptyList())
            assertEquals(true, repo.update(entry, now))

            assertEquals("Pignone", workField("w1", "title"))
            assertEquals(tsText, workField("w1", "archived_at"))
        }
    }

    @Test
    fun updateIsRefusedForAMissingOrDeletedWork() {
        runBlocking {
            db.exec(Fx.work())
            markDeleted("w1")
            val attributes = listOf(attribute("a1", AttributeValue.TextValue("x"), 0))

            assertEquals(false, repo.update(WorkWithAttributes(work(title = "Altro"), attributes), now))
            assertEquals(false, repo.update(WorkWithAttributes(work(id = "missing"), attributes), now))

            assertEquals("Catena", workField("w1", "title"))
            assertEquals(tsText, workField("w1", "updated_at"))
            assertEquals(0L, count("work_attribute"))
        }
    }

    @Test
    fun aFailingAttributeRollsBackTheWholeUpdate() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.attribute(id = "'a2'", name = "'Nota'", position = "1"),
                Fx.work(id = "'w2'"),
                Fx.attribute(id = "'b1'", workId = "'w2'"),
            )
            // a2 is removed, a1 changes, b1 belongs to w2: its insert fails on the primary key.
            val entry = WorkWithAttributes(
                work(title = "Altro", createdAt = stored),
                listOf(
                    attribute("a1", AttributeValue.TextValue("x"), 0, name = "Coppia"),
                    attribute("b1", AttributeValue.TextValue("y"), 1),
                ),
            )

            val error = runCatching { repo.update(entry, now) }.exceptionOrNull()

            assertTrue("expected an SQL error", error != null)
            assertEquals("Catena", workField("w1", "title"))
            assertEquals(tsText, workField("w1", "updated_at"))
            assertEquals("number", attributeField("a1", "value_type"))
            assertEquals(tsText, attributeField("a1", "updated_at"))
            assertNull(attributeField("a2", "deleted_at"))
            assertEquals("w2", attributeField("b1", "work_id"))
        }
    }

    // --- status ---

    @Test
    fun setStatusChangesTheStatusAlsoOnAnArchivedWorkAndSkipsTheSameStatus() {
        runBlocking {
            db.execAll(Fx.work(), Fx.work(id = "'w2'", archivedAt = Fx.TS))

            assertEquals(true, repo.setStatus("w1", WorkStatus.InProgress, now))
            assertEquals("in_progress", workField("w1", "status"))
            assertEquals(nowText, workField("w1", "updated_at"))

            assertEquals(true, repo.setStatus("w1", WorkStatus.InProgress, later))
            assertEquals(nowText, workField("w1", "updated_at"))

            assertEquals(true, repo.setStatus("w2", WorkStatus.Done, now))
            assertEquals("done", workField("w2", "status"))
        }
    }

    @Test
    fun setStatusIsRefusedForAMissingOrDeletedWork() {
        runBlocking {
            db.exec(Fx.work())
            markDeleted("w1")

            assertEquals(false, repo.setStatus("w1", WorkStatus.Done, now))
            assertEquals(false, repo.setStatus("missing", WorkStatus.Done, now))

            assertEquals("todo", workField("w1", "status"))
        }
    }

    // --- move ---

    @Test
    fun moveChangesTheFolderAlsoForAnArchivedWork() {
        runBlocking {
            db.exec(Fx.work(archivedAt = Fx.TS))

            assertEquals(true, repo.move("w1", "f2", now))
            assertEquals("f2", workField("w1", "folder_id"))
            assertEquals(nowText, workField("w1", "updated_at"))
            assertEquals(tsText, workField("w1", "archived_at"))

            assertEquals(true, repo.move("w1", "sub", later))
            assertEquals("sub", workField("w1", "folder_id"))
        }
    }

    @Test
    fun moveToTheCurrentFolderWritesNothing() {
        runBlocking {
            db.exec(Fx.work())

            assertEquals(true, repo.move("w1", "f1", now))

            assertEquals(tsText, workField("w1", "updated_at"))
        }
    }

    @Test
    fun moveIsRefusedForAnInvalidFolder() {
        runBlocking {
            db.exec(Fx.work())

            for (folder in listOf("missing", "gone", "sys", "foreign")) {
                assertEquals("folder $folder", false, repo.move("w1", folder, now))
            }

            assertEquals("f1", workField("w1", "folder_id"))
            assertEquals(tsText, workField("w1", "updated_at"))
        }
    }

    @Test
    fun moveIsRefusedForAMissingOrDeletedWork() {
        runBlocking {
            db.exec(Fx.work())
            markDeleted("w1")

            assertEquals(false, repo.move("w1", "f2", now))
            assertEquals(false, repo.move("missing", "f2", now))

            assertEquals("f1", workField("w1", "folder_id"))
        }
    }

    // --- archive ---

    @Test
    fun archiveAndRestoreAreIdempotent() {
        runBlocking {
            db.exec(Fx.work())

            assertEquals(true, repo.setArchived("w1", now, now))
            assertEquals(nowText, workField("w1", "archived_at"))
            assertEquals(nowText, workField("w1", "updated_at"))

            // Archiving again keeps the first archive time and writes nothing.
            assertEquals(true, repo.setArchived("w1", later, later))
            assertEquals(nowText, workField("w1", "archived_at"))
            assertEquals(nowText, workField("w1", "updated_at"))

            assertEquals(true, repo.setArchived("w1", null, later))
            assertNull(workField("w1", "archived_at"))
            assertEquals(laterText, workField("w1", "updated_at"))

            // Restoring a work that is not archived writes nothing.
            assertEquals(true, repo.setArchived("w1", null, Instant.parse("2026-12-10T10:00:00.000Z")))
            assertEquals(laterText, workField("w1", "updated_at"))
        }
    }

    @Test
    fun setArchivedIsRefusedForAMissingOrDeletedWork() {
        runBlocking {
            db.exec(Fx.work())
            markDeleted("w1")

            assertEquals(false, repo.setArchived("w1", now, now))
            assertEquals(false, repo.setArchived("missing", now, now))
            assertEquals(false, repo.setArchived("missing", null, now))

            assertNull(workField("w1", "archived_at"))
        }
    }

    // --- deletion ---

    private fun field(table: String, id: String, column: String): String? =
        db.scalarText("SELECT $column FROM $table WHERE id = '$id'")

    private fun plan(vararg reopenings: Pair<String, Periodicity>, workId: String = "w1") =
        WorkDeletionPlan(workId, reopenings.map { MaintenanceReopening(it.first, it.second) }, now)

    /** A closed maintenance with one history row linked to [workId]. */
    private fun seedLinked(
        choice: String,
        periodicity: String = "none",
        maintenanceId: String = "mt1",
        historyId: String = "h1",
        workId: String = "w1",
    ) {
        db.execAll(
            Fx.maintenance(id = "'$maintenanceId'", status = "'closed'", periodicityState = "'$periodicity'"),
            Fx.history(
                id = "'$historyId'",
                maintenanceId = "'$maintenanceId'",
                workId = "'$workId'",
                hadLinkedWork = "1",
                periodicityChoice = "'$choice'",
            ),
        )
    }

    private fun assertHistoryUntouched(id: String = "h1") {
        assertEquals("w1", field("maintenance_history", id, "work_id"))
        assertEquals(1L, db.scalar("SELECT had_linked_work FROM maintenance_history WHERE id = '$id'"))
        assertEquals(tsText, field("maintenance_history", id, "updated_at"))
        assertNull(field("maintenance_history", id, "deleted_at"))
    }

    private fun assertReopened(id: String, periodicity: String) {
        assertEquals("open", field("maintenance", id, "status"))
        assertEquals(periodicity, field("maintenance", id, "periodicity_state"))
        assertEquals(nowText, field("maintenance", id, "updated_at"))
    }

    @Test
    fun softDeleteCascadeDeletesTheWorkAndItsChildrenOnly() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.attribute(id = "'a-old'", name = "'Vecchio'", position = "1"),
                "UPDATE work_attribute SET deleted_at = ${Fx.TS} WHERE id = 'a-old'",
                Fx.checklistItem(),
                Fx.section(),
                Fx.step(),
                Fx.attachment(),
                Fx.attachment(id = "'at2'", workId = "NULL", stepId = "'st1'", fileName = "'a2.jpg'"),
                Fx.work(id = "'w2'"),
                Fx.section(id = "'s2'", workId = "'w2'"),
                Fx.step(id = "'st2'", sectionId = "'s2'"),
                Fx.attachment(id = "'at3'", workId = "NULL", stepId = "'st2'", fileName = "'a3.jpg'"),
            )

            assertEquals(true, repo.softDeleteCascade(plan()))

            listOf(
                "work" to "w1",
                "work_attribute" to "a1",
                "work_checklist_item" to "c1",
                "disassembly_section" to "s1",
                "disassembly_step" to "st1",
                "attachment" to "at1",
                "attachment" to "at2",
            ).forEach { (table, id) ->
                assertEquals("$table $id", nowText, field(table, id, "deleted_at"))
                assertEquals("$table $id", nowText, field(table, id, "updated_at"))
            }
            listOf(
                "work" to "w2",
                "disassembly_section" to "s2",
                "disassembly_step" to "st2",
                "attachment" to "at3",
            ).forEach { (table, id) -> assertNull("$table $id", field(table, id, "deleted_at")) }
            assertEquals(tsText, attributeField("a-old", "deleted_at"))
            assertNull(repo.find("w1"))
        }
    }

    @Test
    fun deletingTheWorkOfAKeptClosureReopensItWithoutPeriodicityAndLeavesTheRenewal() {
        runBlocking {
            db.exec(Fx.work())
            seedLinked("kept")
            db.exec(Fx.maintenance(id = "'mt2'", periodicityState = "'active'"))

            assertEquals(true, repo.softDeleteCascade(plan("mt1" to Periodicity.None)))

            assertReopened("mt1", "none")
            assertEquals("active", field("maintenance", "mt2", "periodicity_state"))
            assertEquals(tsText, field("maintenance", "mt2", "updated_at"))
            assertHistoryUntouched()
        }
    }

    @Test
    fun deletingTheWorkOfASuspendedClosureReopensItActive() {
        runBlocking {
            db.exec(Fx.work(archivedAt = Fx.TS))
            seedLinked("suspended", periodicity = "suspended")

            assertEquals(true, repo.softDeleteCascade(plan("mt1" to Periodicity.Active)))

            assertReopened("mt1", "active")
            assertHistoryUntouched()
        }
    }

    @Test
    fun deletingTheWorkOfANotPeriodicClosureReopensIt() {
        runBlocking {
            db.exec(Fx.work())
            seedLinked("not_periodic")

            assertEquals(true, repo.softDeleteCascade(plan("mt1" to Periodicity.None)))

            assertReopened("mt1", "none")
            assertHistoryUntouched()
        }
    }

    @Test
    fun openMaintenancesAndDeletedHistoryRowsAreNotReopened() {
        runBlocking {
            db.exec(Fx.work())
            seedLinked("not_periodic")
            db.exec("UPDATE maintenance_history SET deleted_at = ${Fx.TS} WHERE id = 'h1'")
            db.execAll(
                Fx.maintenance(id = "'mt2'"),
                Fx.history(id = "'h2'", maintenanceId = "'mt2'", workId = "'w1'", hadLinkedWork = "1"),
            )

            assertEquals(true, repo.softDeleteCascade(plan()))

            assertEquals("closed", field("maintenance", "mt1", "status"))
            assertEquals(tsText, field("maintenance", "mt2", "updated_at"))
        }
    }

    @Test
    fun aStalePlanWritesNothing() {
        runBlocking {
            db.execAll(Fx.work(), Fx.attribute())
            seedLinked("suspended")
            db.exec(Fx.maintenance(id = "'mt2'"))

            val stale = listOf(
                "missing maintenance" to plan(),
                "extra maintenance" to plan("mt1" to Periodicity.None, "mt2" to Periodicity.None),
                "no longer suspended" to plan("mt1" to Periodicity.Active),
                "missing work" to plan(workId = "missing"),
            )
            for ((label, stalePlan) in stale) {
                assertEquals(label, false, repo.softDeleteCascade(stalePlan))
            }

            assertNull(workField("w1", "deleted_at"))
            assertNull(attributeField("a1", "deleted_at"))
            assertEquals("closed", field("maintenance", "mt1", "status"))
            assertEquals(tsText, field("maintenance", "mt1", "updated_at"))

            markDeleted("w1")
            assertEquals(false, repo.softDeleteCascade(plan("mt1" to Periodicity.None)))
            assertNull(attributeField("a1", "deleted_at"))
            assertEquals("closed", field("maintenance", "mt1", "status"))
        }
    }

    @Test
    fun aFailingReopeningRollsBackTheWholeDeletion() {
        runBlocking {
            db.execAll(Fx.work(), Fx.attribute())
            seedLinked("suspended", periodicity = "suspended")

            // An open maintenance cannot be suspended: the CHECK fails after every deletion.
            val error = runCatching {
                repo.softDeleteCascade(plan("mt1" to Periodicity.Suspended))
            }.exceptionOrNull()

            assertTrue("expected an SQL error", error != null)
            assertNull(workField("w1", "deleted_at"))
            assertNull(attributeField("a1", "deleted_at"))
            assertEquals("closed", field("maintenance", "mt1", "status"))
        }
    }
}

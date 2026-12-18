package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.AttributeValue
import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.model.WorkAttribute
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * [SqlDelightWorkSearchRepository] on the real schema (JDBC, foreign keys ON). m1 and m2 are live
 * motorcycles; folders: "f1" and "f2" (m1), "fm2" (m2). Raw fixtures have created_at and
 * updated_at [Fx.TS].
 */
class WorkSearchRepositoryTest {
    private val stored = Instant.parse("2026-11-30T10:00:00.000Z")

    private lateinit var db: TestDatabase
    private lateinit var repo: SqlDelightWorkSearchRepository

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repo = SqlDelightWorkSearchRepository(db.db, EmptyCoroutineContext)
        db.execAll(
            Fx.motorcycle(),
            Fx.motorcycle(id = "'m2'"),
            Fx.folder(),
            Fx.folder(id = "'f2'", name = "'Motore'"),
            Fx.folder(id = "'fm2'", motorcycleId = "'m2'"),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun markDeleted(table: String, id: String) {
        db.exec("UPDATE $table SET deleted_at = ${Fx.TS} WHERE id = '$id'")
    }

    private fun section(id: String, workId: String, title: String, position: Int) =
        DisassemblySection(id, workId, title, position)

    private fun step(id: String, sectionId: String, title: String, position: Int, notes: String? = null) =
        DisassemblyStep(id, sectionId, title, notes, position)

    // --- scope ---

    @Test
    fun aMotorcycleWithoutWorksOrUnknownGivesAnEmptyList() {
        runBlocking {
            db.exec(Fx.work(motorcycleId = "'m2'", folderId = "'fm2'"))

            assertEquals(emptyList<Any>(), repo.listSearchable("m1"))
            assertEquals(emptyList<Any>(), repo.listSearchable("missing"))
        }
    }

    @Test
    fun worksAndChildrenOfOtherMotorcyclesAreNeverReturned() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.checklistItem(),
                Fx.section(),
                Fx.step(),
                Fx.work(id = "'w2'", motorcycleId = "'m2'", folderId = "'fm2'"),
                Fx.attribute(id = "'a2'", workId = "'w2'", name = "'Di m2'"),
                Fx.checklistItem(id = "'c2'", workId = "'w2'", text = "'Di m2'"),
                Fx.section(id = "'s2'", workId = "'w2'", title = "'Di m2'"),
                Fx.step(id = "'st2'", sectionId = "'s2'", title = "'Di m2'"),
            )

            val ofM1 = repo.listSearchable("m1")
            val ofM2 = repo.listSearchable("m2")

            assertEquals(listOf("w1"), ofM1.map { it.work.id })
            assertEquals(listOf("a1"), ofM1.single().attributes.map { it.id })
            assertEquals(listOf("c1"), ofM1.single().checklist.map { it.id })
            assertEquals(
                listOf(SectionWithSteps(section("s1", "w1", "Serbatoio", 0), listOf(step("st1", "s1", "Togliere sella", 0)))),
                ofM1.single().sections,
            )
            assertEquals(listOf("w2"), ofM2.map { it.work.id })
            assertEquals(listOf("a2"), ofM2.single().attributes.map { it.id })
            assertEquals(listOf("c2"), ofM2.single().checklist.map { it.id })
            assertEquals(
                listOf(SectionWithSteps(section("s2", "w2", "Di m2", 0), listOf(step("st2", "s2", "Di m2", 0)))),
                ofM2.single().sections,
            )
        }
    }

    // --- deleted and archived ---

    @Test
    fun deletedWorksAreExcludedEvenIfTheirChildrenAreStillLive() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.work(id = "'w2'"),
                Fx.attribute(id = "'a2'", workId = "'w2'", name = "'Di w2'"),
                Fx.checklistItem(id = "'c2'", workId = "'w2'"),
                Fx.section(id = "'s2'", workId = "'w2'"),
                Fx.step(id = "'st2'", sectionId = "'s2'"),
            )
            markDeleted("work", "w2")

            val result = repo.listSearchable("m1")

            assertEquals(listOf("w1"), result.map { it.work.id })
            assertEquals(listOf("a1"), result.single().attributes.map { it.id })
            assertEquals(emptyList<ChecklistItem>(), result.single().checklist)
            assertEquals(emptyList<SectionWithSteps>(), result.single().sections)
        }
    }

    @Test
    fun deletedChildrenAreExcluded() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.attribute(id = "'a2'", name = "'Vecchio'", position = "1"),
                Fx.checklistItem(),
                Fx.checklistItem(id = "'c2'", text = "'Vecchia'", position = "1"),
                Fx.section(),
                Fx.step(),
                Fx.step(id = "'st2'", title = "'Tolto'", position = "1"),
                // A deleted section with a live step: the step must not come back.
                Fx.section(id = "'s2'", title = "'Cancellata'", position = "1"),
                Fx.step(id = "'st3'", sectionId = "'s2'", title = "'Orfano'"),
            )
            markDeleted("work_attribute", "a2")
            markDeleted("work_checklist_item", "c2")
            markDeleted("disassembly_step", "st2")
            markDeleted("disassembly_section", "s2")

            val work = repo.listSearchable("m1").single()

            assertEquals(listOf("a1"), work.attributes.map { it.id })
            assertEquals(listOf("c1"), work.checklist.map { it.id })
            assertEquals(
                listOf(SectionWithSteps(section("s1", "w1", "Serbatoio", 0), listOf(step("st1", "s1", "Togliere sella", 0)))),
                work.sections,
            )
        }
    }

    @Test
    fun archivedWorksAreIncluded() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.work(id = "'w2'", archivedAt = Fx.TS),
                Fx.attribute(id = "'a2'", workId = "'w2'", name = "'Di w2'"),
            )

            val result = repo.listSearchable("m1").associateBy { it.work.id }

            assertEquals(setOf("w1", "w2"), result.keys)
            assertNull(result.getValue("w1").work.archivedAt)
            assertEquals(stored, result.getValue("w2").work.archivedAt)
            assertEquals(listOf("a2"), result.getValue("w2").attributes.map { it.id })
        }
    }

    // --- order and mapping ---

    @Test
    fun childrenAreOrderedByPositionThenId() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(id = "'a3'", name = "'Terzo'", position = "1"),
                Fx.attribute(id = "'a2'", name = "'Secondo'", position = "0"),
                Fx.attribute(id = "'a1'", name = "'Primo'", position = "0"),
                Fx.checklistItem(id = "'c3'", text = "'Terza'", position = "1"),
                Fx.checklistItem(id = "'c2'", text = "'Seconda'", position = "0"),
                Fx.checklistItem(id = "'c1'", text = "'Prima'", position = "0"),
                Fx.section(id = "'s3'", title = "'Terza sez'", position = "1"),
                Fx.section(id = "'s2'", title = "'Seconda sez'", position = "0"),
                Fx.section(id = "'s1'", title = "'Prima sez'", position = "0"),
                Fx.step(id = "'st3'", sectionId = "'s1'", title = "'Terzo passo'", position = "1"),
                Fx.step(id = "'st2'", sectionId = "'s1'", title = "'Secondo passo'", position = "0"),
                Fx.step(id = "'st1'", sectionId = "'s1'", title = "'Primo passo'", position = "0"),
            )

            val work = repo.listSearchable("m1").single()

            assertEquals(listOf("a1", "a2", "a3"), work.attributes.map { it.id })
            assertEquals(listOf("c1", "c2", "c3"), work.checklist.map { it.id })
            assertEquals(
                listOf(
                    SectionWithSteps(
                        section("s1", "w1", "Prima sez", 0),
                        listOf(
                            step("st1", "s1", "Primo passo", 0),
                            step("st2", "s1", "Secondo passo", 0),
                            step("st3", "s1", "Terzo passo", 1),
                        ),
                    ),
                    SectionWithSteps(section("s2", "w1", "Seconda sez", 0), emptyList()),
                    SectionWithSteps(section("s3", "w1", "Terza sez", 1), emptyList()),
                ),
                work.sections,
            )
        }
    }

    @Test
    fun valuesDoneFlagAndStepNotesAreMapped() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.attribute(),
                Fx.attribute(
                    id = "'a2'",
                    name = "'Stato'",
                    valueType = "'text'",
                    valueNumber = "NULL",
                    valueText = "'Usata'",
                    position = "1",
                ),
                Fx.attribute(
                    id = "'a3'",
                    name = "'Controllo'",
                    valueType = "'date'",
                    valueDate = "'2026-12-05'",
                    valueNumber = "NULL",
                    position = "2",
                ),
                Fx.checklistItem(isDone = "1"),
                Fx.checklistItem(id = "'c2'", text = "'Serrare'", position = "1"),
                Fx.section(),
                Fx.step(),
                "UPDATE disassembly_step SET notes = 'Con cautela' WHERE id = 'st1'",
            )

            val work = repo.listSearchable("m1").single()

            assertEquals(
                listOf(
                    WorkAttribute("a1", "w1", "Coppia", AttributeValue.NumberValue(42.5), "Nm", 0),
                    WorkAttribute("a2", "w1", "Stato", AttributeValue.TextValue("Usata"), "Nm", 1),
                    WorkAttribute("a3", "w1", "Controllo", AttributeValue.DateValue(LocalDate.parse("2026-12-05")), "Nm", 2),
                ),
                work.attributes,
            )
            assertEquals(
                listOf(ChecklistItem("c1", "w1", "Svitare", true, 0), ChecklistItem("c2", "w1", "Serrare", false, 1)),
                work.checklist,
            )
            assertEquals(
                listOf(SectionWithSteps(section("s1", "w1", "Serbatoio", 0), listOf(step("st1", "s1", "Togliere sella", 0, "Con cautela")))),
                work.sections,
            )
        }
    }

    @Test
    fun aWorkWithoutChildrenHasEmptyLists() {
        runBlocking {
            db.exec(Fx.work())

            val result = repo.listSearchable("m1").single()

            assertEquals(
                Work("w1", "m1", "f1", "Catena", null, WorkStatus.Todo, 1000, null, null, null, stored),
                result.work,
            )
            assertEquals(emptyList<WorkAttribute>(), result.attributes)
            assertEquals(emptyList<ChecklistItem>(), result.checklist)
            assertEquals(emptyList<SectionWithSteps>(), result.sections)
        }
    }

    @Test
    fun aSectionWithoutStepsIsKeptAndChildrenStayWithTheirOwnWork() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.work(id = "'w2'", folderId = "'f2'"),
                Fx.section(id = "'s2'", workId = "'w2'", title = "'Vuota'"),
                Fx.section(id = "'s1'", workId = "'w1'"),
                Fx.step(id = "'st1'", sectionId = "'s1'"),
                Fx.checklistItem(id = "'c2'", workId = "'w2'", text = "'Di w2'"),
            )

            val result = repo.listSearchable("m1").associateBy { it.work.id }

            assertEquals(
                listOf(SectionWithSteps(section("s2", "w2", "Vuota", 0), emptyList())),
                result.getValue("w2").sections,
            )
            assertEquals(listOf("c2"), result.getValue("w2").checklist.map { it.id })
            assertEquals(
                listOf(SectionWithSteps(section("s1", "w1", "Serbatoio", 0), listOf(step("st1", "s1", "Togliere sella", 0)))),
                result.getValue("w1").sections,
            )
            assertEquals(emptyList<ChecklistItem>(), result.getValue("w1").checklist)
        }
    }

    @Test
    fun worksComeNewestFirstThenByIdDescending() {
        runBlocking {
            db.execAll(
                Fx.work(),
                Fx.work(id = "'w2'"),
                Fx.work(id = "'w3'"),
                "UPDATE work SET created_at = '2026-12-01T10:00:00.000Z' WHERE id = 'w1'",
                "UPDATE work SET created_at = '2026-12-03T10:00:00.000Z' WHERE id IN ('w2', 'w3')",
            )

            assertEquals(listOf("w3", "w2", "w1"), repo.listSearchable("m1").map { it.work.id })
        }
    }

    @Test
    fun readingWritesNothing() {
        runBlocking {
            db.execAll(Fx.work(), Fx.attribute(), Fx.checklistItem(), Fx.section(), Fx.step())

            repo.listSearchable("m1")

            assertEquals("2026-11-30T10:00:00.000Z", db.scalarText("SELECT updated_at FROM work WHERE id = 'w1'"))
            assertEquals("2026-11-30T10:00:00.000Z", db.scalarText("SELECT updated_at FROM work_attribute WHERE id = 'a1'"))
        }
    }
}

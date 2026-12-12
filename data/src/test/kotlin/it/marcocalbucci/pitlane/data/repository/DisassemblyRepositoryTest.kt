package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import java.time.Instant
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [SqlDelightDisassemblyRepository] on the real schema (JDBC, foreign keys ON). m1 has the live
 * works w1 and w2 and the deleted work wgone. Raw fixtures have created_at and updated_at [Fx.TS];
 * the title of a fixture section or step is its id.
 */
class DisassemblyRepositoryTest {
    private val now = Instant.parse("2026-12-10T08:00:00.000Z")
    private val nowText = "2026-12-10T08:00:00.000Z"
    private val tsText = "2026-11-30T10:00:00.000Z"

    private lateinit var db: TestDatabase
    private lateinit var repo: SqlDelightDisassemblyRepository

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repo = SqlDelightDisassemblyRepository(db.db, EmptyCoroutineContext)
        db.execAll(
            Fx.motorcycle(),
            Fx.folder(),
            Fx.work(),
            Fx.work(id = "'w2'", title = "'Forcella'"),
            Fx.work(id = "'wgone'", title = "'Freni'"),
            "UPDATE work SET deleted_at = ${Fx.TS} WHERE id = 'wgone'",
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun section(id: String, workId: String = "w1", title: String = id, position: Int = 0) =
        DisassemblySection(id, workId, title, position)

    private fun step(
        id: String,
        sectionId: String = "s1",
        title: String = id,
        notes: String? = null,
        position: Int = 0,
    ) = DisassemblyStep(id, sectionId, title, notes, position)

    private fun seedSections(workId: String, vararg ids: String) {
        ids.forEachIndexed { index, id ->
            db.exec(Fx.section(id = "'$id'", workId = "'$workId'", title = "'$id'", position = "$index"))
        }
    }

    private fun seedSteps(sectionId: String, vararg ids: String) {
        ids.forEachIndexed { index, id ->
            db.exec(Fx.step(id = "'$id'", sectionId = "'$sectionId'", title = "'$id'", position = "$index"))
        }
    }

    private fun seedStepAttachment(id: String, stepId: String) {
        db.exec(
            Fx.attachment(id = "'$id'", workId = "NULL", stepId = "'$stepId'", fileName = "'$id.jpg'"),
        )
    }

    private suspend fun sectionOrder(workId: String = "w1") =
        repo.listSections(workId).map { it.id to it.position }

    private suspend fun stepOrder(sectionId: String = "s1") = repo.listSteps(sectionId).map { it.id to it.position }

    private fun updatedAt(table: String, id: String) =
        db.scalarText("SELECT updated_at FROM $table WHERE id = '$id'")

    private fun deletedAt(table: String, id: String) =
        db.scalarText("SELECT deleted_at FROM $table WHERE id = '$id'")

    private fun count(table: String) = db.scalar("SELECT count(*) FROM $table")

    @Test
    fun insertSectionGoesAtTheEndWhateverPositionIsGiven() {
        runBlocking {
            assertTrue(repo.insertSection(section("s1", position = 9), now))
            assertTrue(repo.insertSection(section("s2", position = 0), now))
            assertTrue(repo.insertSection(section("s3", workId = "w2", position = 4), now))

            assertEquals(listOf("s1" to 0, "s2" to 1), sectionOrder("w1"))
            assertEquals(listOf("s3" to 0), sectionOrder("w2"))
            assertEquals(nowText, updatedAt("disassembly_section", "s1"))
            assertEquals(section("s1"), repo.findSection("s1")?.copy(position = 0))
        }
    }

    @Test
    fun insertSectionIsRefusedForAMissingOrDeletedWorkAndWritesNothing() {
        runBlocking {
            assertFalse(repo.insertSection(section("s1", workId = "w9"), now))
            assertFalse(repo.insertSection(section("s2", workId = "wgone"), now))
            assertEquals(0L, count("disassembly_section"))
        }
    }

    @Test
    fun aFailingInsertWritesNothing() {
        runBlocking {
            assertTrue(repo.insertSection(section("s1"), now))
            val error = runCatching { repo.insertSection(section("s1", title = "Doppione"), now) }.exceptionOrNull()

            assertTrue("expected an SQL exception", error != null)
            assertEquals(listOf("s1" to 0), sectionOrder())
        }
    }

    @Test
    fun renameSectionChangesTheTitleAndUpdatedAtOnlyIfDifferent() {
        runBlocking {
            seedSections("w1", "s1", "s2")

            assertTrue(repo.renameSection("s1", "s1", now))
            assertEquals(tsText, updatedAt("disassembly_section", "s1"))

            assertTrue(repo.renameSection("s1", "Serbatoio", now))
            assertEquals("Serbatoio", repo.findSection("s1")?.title)
            assertEquals(nowText, updatedAt("disassembly_section", "s1"))
            assertEquals(tsText, updatedAt("disassembly_section", "s2"))
        }
    }

    @Test
    fun renameAndUpdateAreRefusedForMissingOrDeletedRows() {
        runBlocking {
            seedSections("w1", "s1")
            seedSteps("s1", "t1")
            assertTrue(repo.softDeleteStep("t1", now))
            assertTrue(repo.softDeleteSection("s1", now))

            assertFalse(repo.renameSection("s1", "x", now))
            assertFalse(repo.renameSection("missing", "x", now))
            assertFalse(repo.updateStep("t1", "x", null, now))
            assertFalse(repo.updateStep("missing", "x", null, now))
            assertNull(repo.findSection("s1"))
            assertNull(repo.findStep("t1"))
        }
    }

    @Test
    fun softDeleteSectionDeletesItsStepsAndTheirAttachmentsAndNothingElse() {
        runBlocking {
            seedSections("w1", "s1", "s2", "s3")
            seedSteps("s1", "t3")
            seedSteps("s2", "t1", "t2")
            seedStepAttachment("at1", "t1")
            seedStepAttachment("at2", "t2")
            seedStepAttachment("at3", "t3")
            db.exec(Fx.attachment(id = "'at4'", fileName = "'at4.jpg'"))

            assertTrue(repo.softDeleteSection("s2", now))

            for ((table, id) in listOf(
                "disassembly_section" to "s2",
                "disassembly_step" to "t1",
                "disassembly_step" to "t2",
                "attachment" to "at1",
                "attachment" to "at2",
            )) {
                assertEquals("$table $id", nowText, deletedAt(table, id))
                assertEquals("$table $id", nowText, updatedAt(table, id))
            }
            for ((table, id) in listOf(
                "disassembly_section" to "s1",
                "disassembly_step" to "t3",
                "attachment" to "at3",
                "attachment" to "at4",
            )) {
                assertNull("$table $id", deletedAt(table, id))
                assertEquals("$table $id", tsText, updatedAt(table, id))
            }
            assertEquals(listOf("s1" to 0, "s3" to 1), sectionOrder())
            assertEquals(nowText, updatedAt("disassembly_section", "s3"))
            assertEquals(emptyList<Pair<String, Int>>(), stepOrder("s2"))
        }
    }

    @Test
    fun softDeleteSectionTouchesOnlyTheMovedSiblings() {
        runBlocking {
            seedSections("w1", "s1", "s2", "s3")
            seedSections("w2", "x1", "x2")

            assertTrue(repo.softDeleteSection("s3", now))

            assertEquals(listOf("s1" to 0, "s2" to 1), sectionOrder())
            assertEquals(tsText, updatedAt("disassembly_section", "s1"))
            assertEquals(tsText, updatedAt("disassembly_section", "s2"))
            assertEquals(listOf("x1" to 0, "x2" to 1), sectionOrder("w2"))
            assertEquals(tsText, updatedAt("disassembly_section", "x1"))
        }
    }

    @Test
    fun softDeleteSectionIsRefusedForAMissingOrAlreadyDeletedSection() {
        runBlocking {
            seedSections("w1", "s1", "s2")

            assertFalse(repo.softDeleteSection("missing", now))
            assertTrue(repo.softDeleteSection("s1", now))
            assertFalse(repo.softDeleteSection("s1", now))
            assertEquals(listOf("s2" to 0), sectionOrder())
        }
    }

    @Test
    fun reorderSectionsMovesOnlyTheRowsThatChange() {
        runBlocking {
            seedSections("w1", "s1", "s2", "s3")

            assertTrue(repo.reorderSections("w1", listOf("s1", "s3", "s2"), now))

            assertEquals(listOf("s1" to 0, "s3" to 1, "s2" to 2), sectionOrder())
            assertEquals(tsText, updatedAt("disassembly_section", "s1"))
            assertEquals(nowText, updatedAt("disassembly_section", "s3"))
            assertEquals(nowText, updatedAt("disassembly_section", "s2"))

            assertTrue(repo.reorderSections("w1", listOf("s1", "s3", "s2"), later()))
            assertEquals(nowText, updatedAt("disassembly_section", "s3"))
        }
    }

    @Test
    fun reorderSectionsIsRefusedUnlessTheIdsAreExactlyTheLiveSectionsOfTheWork() {
        runBlocking {
            seedSections("w1", "s1", "s2", "s3")
            seedSections("w2", "x1")
            assertTrue(repo.softDeleteSection("s3", now))

            assertFalse(repo.reorderSections("w1", listOf("s2"), now))
            assertFalse(repo.reorderSections("w1", listOf("s2", "s1", "s3"), now))
            assertFalse(repo.reorderSections("w1", listOf("s2", "x1"), now))
            assertFalse(repo.reorderSections("w1", listOf("s2", "s2"), now))

            assertEquals(listOf("s1" to 0, "s2" to 1), sectionOrder())
            assertEquals(tsText, updatedAt("disassembly_section", "s1"))
        }
    }

    @Test
    fun reorderOnADeletedOrMissingParentIsRefusedEvenWithAnEmptyList() {
        runBlocking {
            seedSections("w1", "s1")
            seedSections("wgone", "sorphan")
            seedSteps("s1", "t1")
            assertTrue(repo.softDeleteSection("s1", now))

            assertFalse(repo.reorderSections("wgone", emptyList(), now))
            assertFalse(repo.reorderSections("w9", emptyList(), now))
            assertFalse(repo.reorderSteps("s1", emptyList(), now))
            assertFalse(repo.reorderSteps("missing", emptyList(), now))
        }
    }

    @Test
    fun insertStepGoesAtTheEndOfItsSectionWhateverPositionIsGiven() {
        runBlocking {
            seedSections("w1", "s1", "s2")

            assertTrue(repo.insertStep(step("t1", position = 6, notes = "Due viti"), now))
            assertTrue(repo.insertStep(step("t2"), now))
            assertTrue(repo.insertStep(step("t3", sectionId = "s2", position = 3), now))

            assertEquals(listOf("t1" to 0, "t2" to 1), stepOrder("s1"))
            assertEquals(listOf("t3" to 0), stepOrder("s2"))
            assertEquals("Due viti", repo.findStep("t1")?.notes)
            assertEquals(nowText, updatedAt("disassembly_step", "t1"))
        }
    }

    @Test
    fun insertStepIsRefusedForAMissingDeletedOrOrphanedSection() {
        runBlocking {
            seedSections("w1", "s1", "sdel")
            seedSections("wgone", "sorphan")
            assertTrue(repo.softDeleteSection("sdel", now))

            assertFalse(repo.insertStep(step("t1", sectionId = "missing"), now))
            assertFalse(repo.insertStep(step("t2", sectionId = "sdel"), now))
            assertFalse(repo.insertStep(step("t3", sectionId = "sorphan"), now))
            assertEquals(0L, count("disassembly_step"))
        }
    }

    @Test
    fun updateStepChangesTitleAndNotesAndUpdatedAtOnlyIfDifferent() {
        runBlocking {
            seedSections("w1", "s1")
            seedSteps("s1", "t1", "t2")

            assertTrue(repo.updateStep("t1", "t1", null, now))
            assertEquals(tsText, updatedAt("disassembly_step", "t1"))

            assertTrue(repo.updateStep("t1", "Togliere sella", "Attenzione al cavo", now))
            assertEquals(step("t1", title = "Togliere sella", notes = "Attenzione al cavo"), repo.findStep("t1"))
            assertEquals(nowText, updatedAt("disassembly_step", "t1"))

            assertTrue(repo.updateStep("t1", "Togliere sella", null, now))
            assertNull(repo.findStep("t1")?.notes)
            assertEquals(tsText, updatedAt("disassembly_step", "t2"))
        }
    }

    @Test
    fun softDeleteStepDeletesItsAttachmentsAndCompactsOnlyItsSection() {
        runBlocking {
            seedSections("w1", "s1", "s2")
            seedSteps("s1", "t1", "t2", "t3")
            seedSteps("s2", "u1", "u2")
            seedStepAttachment("at1", "t1")
            seedStepAttachment("at2", "t2")

            assertTrue(repo.softDeleteStep("t1", now))

            assertEquals(listOf("t2" to 0, "t3" to 1), stepOrder("s1"))
            assertEquals(nowText, deletedAt("disassembly_step", "t1"))
            assertEquals(nowText, deletedAt("attachment", "at1"))
            assertNull(deletedAt("attachment", "at2"))
            assertEquals(nowText, updatedAt("disassembly_step", "t2"))
            assertEquals(nowText, updatedAt("disassembly_step", "t3"))
            assertEquals(listOf("u1" to 0, "u2" to 1), stepOrder("s2"))
            assertEquals(tsText, updatedAt("disassembly_step", "u1"))
            assertNull(deletedAt("disassembly_section", "s1"))
            assertEquals(tsText, updatedAt("disassembly_section", "s1"))
        }
    }

    @Test
    fun deletingTheLastStepMovesNothingAndARepeatedDeletionIsRefused() {
        runBlocking {
            seedSections("w1", "s1")
            seedSteps("s1", "t1", "t2")

            assertTrue(repo.softDeleteStep("t2", now))
            assertFalse(repo.softDeleteStep("t2", now))
            assertFalse(repo.softDeleteStep("missing", now))

            assertEquals(listOf("t1" to 0), stepOrder())
            assertEquals(tsText, updatedAt("disassembly_step", "t1"))
        }
    }

    @Test
    fun reorderStepsMovesOnlyTheRowsThatChangeAndRefusesWrongSets() {
        runBlocking {
            seedSections("w1", "s1", "s2")
            seedSteps("s1", "t1", "t2", "t3")
            seedSteps("s2", "u1")

            assertFalse(repo.reorderSteps("s1", listOf("t1", "t2"), now))
            assertFalse(repo.reorderSteps("s1", listOf("t1", "t2", "u1"), now))
            assertEquals(listOf("t1" to 0, "t2" to 1, "t3" to 2), stepOrder())

            assertTrue(repo.reorderSteps("s1", listOf("t1", "t3", "t2"), now))

            assertEquals(listOf("t1" to 0, "t3" to 1, "t2" to 2), stepOrder())
            assertEquals(tsText, updatedAt("disassembly_step", "t1"))
            assertEquals(nowText, updatedAt("disassembly_step", "t3"))
            assertEquals(tsText, updatedAt("disassembly_step", "u1"))
        }
    }

    @Test
    fun observeByWorkReturnsLiveSectionsWithTheirLiveStepsInOrder() {
        runBlocking {
            seedSections("w1", "s1", "s2", "s3")
            seedSteps("s1", "t1", "t2", "t3")
            seedSections("w2", "x1")
            assertTrue(repo.softDeleteStep("t2", now))
            assertTrue(repo.softDeleteSection("s3", now))

            val result = repo.observeByWork("w1").first()

            assertEquals(
                listOf(
                    SectionWithSteps(section("s1"), listOf(step("t1"), step("t3", position = 1))),
                    SectionWithSteps(section("s2", position = 1), emptyList()),
                ),
                result,
            )
            assertEquals(emptyList<SectionWithSteps>(), repo.observeByWork("wgone").first())
        }
    }

    @Test
    fun observeByWorkEmitsAgainWhenAStepIsAdded() {
        runBlocking {
            seedSections("w1", "s1")
            val started = CompletableDeferred<Unit>()
            val collected = async {
                repo.observeByWork("w1").onEach { started.complete(Unit) }.take(2).toList()
            }
            withTimeout(5_000) { started.await() }

            repo.insertStep(step("t1"), now)

            val lists = withTimeout(5_000) { collected.await() }
            assertEquals(listOf(0, 1), lists.map { it.single().steps.size })
        }
    }

    private fun later(): Instant = Instant.parse("2026-12-10T09:00:00.000Z")
}

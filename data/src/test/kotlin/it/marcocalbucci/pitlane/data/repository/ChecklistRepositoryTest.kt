package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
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
 * [SqlDelightChecklistRepository] on the real schema (JDBC, foreign keys ON). m1 has the live works
 * w1 and w2 and the deleted work wgone. Raw fixtures have created_at and updated_at [Fx.TS].
 */
class ChecklistRepositoryTest {
    private val now = Instant.parse("2026-12-10T08:00:00.000Z")
    private val nowText = "2026-12-10T08:00:00.000Z"
    private val tsText = "2026-11-30T10:00:00.000Z"

    private lateinit var db: TestDatabase
    private lateinit var repo: SqlDelightChecklistRepository

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repo = SqlDelightChecklistRepository(db.db, EmptyCoroutineContext)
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

    private fun item(id: String, workId: String = "w1", text: String = "Svitare", position: Int = 0) =
        ChecklistItem(id = id, workId = workId, text = text, isDone = false, position = position)

    private fun seed(workId: String, vararg ids: String) {
        ids.forEachIndexed { index, id ->
            db.exec(Fx.checklistItem(id = "'$id'", workId = "'$workId'", text = "'$id'", position = "$index"))
        }
    }

    private suspend fun order(workId: String = "w1") = repo.listByWork(workId).map { it.id to it.position }

    private fun updatedAt(id: String) = db.scalarText("SELECT updated_at FROM work_checklist_item WHERE id = '$id'")

    private fun deletedAt(id: String) = db.scalarText("SELECT deleted_at FROM work_checklist_item WHERE id = '$id'")

    private fun rows() = db.scalar("SELECT count(*) FROM work_checklist_item")

    @Test
    fun insertGoesAtTheEndWhateverPositionIsGiven() {
        runBlocking {
            assertTrue(repo.insert(item("c1", position = 7), now))
            assertTrue(repo.insert(item("c2", position = 0), now))
            assertTrue(repo.insert(item("c3", workId = "w2", position = 5), now))

            assertEquals(listOf("c1" to 0, "c2" to 1), order("w1"))
            assertEquals(listOf("c3" to 0), order("w2"))
            assertEquals(nowText, db.scalarText("SELECT created_at FROM work_checklist_item WHERE id = 'c1'"))
            assertEquals(nowText, updatedAt("c1"))
            assertNull(deletedAt("c1"))
        }
    }

    @Test
    fun insertStoresTheDoneFlagAndFindReturnsOnlyLiveItems() {
        runBlocking {
            assertTrue(repo.insert(item("c1").copy(isDone = true), now))
            assertEquals(item("c1").copy(isDone = true), repo.find("c1"))

            assertTrue(repo.softDelete("c1", now))
            assertNull(repo.find("c1"))
            assertNull(repo.find("missing"))
        }
    }

    @Test
    fun insertIsRefusedForAMissingOrDeletedWorkAndWritesNothing() {
        runBlocking {
            assertFalse(repo.insert(item("c1", workId = "w9"), now))
            assertFalse(repo.insert(item("c2", workId = "wgone"), now))
            assertEquals(0L, rows())
        }
    }

    @Test
    fun aFailingInsertWritesNothing() {
        runBlocking {
            assertTrue(repo.insert(item("c1"), now))
            val error = runCatching { repo.insert(item("c1", text = "Doppione"), now) }.exceptionOrNull()

            assertTrue("expected an SQL exception", error != null)
            assertEquals(listOf("c1" to 0), order())
            assertEquals("Svitare", repo.find("c1")?.text)
        }
    }

    @Test
    fun updateTextChangesTheTextAndUpdatedAtOnlyIfDifferent() {
        runBlocking {
            seed("w1", "c1", "c2")

            assertTrue(repo.updateText("c1", "c1", now))
            assertEquals(tsText, updatedAt("c1"))

            assertTrue(repo.updateText("c1", "Nuovo testo", now))
            assertEquals("Nuovo testo", repo.find("c1")?.text)
            assertEquals(nowText, updatedAt("c1"))
            assertEquals(tsText, updatedAt("c2"))
        }
    }

    @Test
    fun updateTextAndSetDoneAreRefusedForAMissingOrDeletedItem() {
        runBlocking {
            seed("w1", "c1")
            assertTrue(repo.softDelete("c1", now))

            assertFalse(repo.updateText("c1", "x", now))
            assertFalse(repo.setDone("c1", true, now))
            assertFalse(repo.updateText("missing", "x", now))
            assertFalse(repo.setDone("missing", true, now))
        }
    }

    @Test
    fun setDoneTogglesTheFlagWithoutTouchingTheWorkStatus() {
        runBlocking {
            seed("w1", "c1", "c2")

            assertTrue(repo.setDone("c1", true, now))
            assertTrue(repo.find("c1")!!.isDone)
            assertEquals(nowText, updatedAt("c1"))

            assertTrue(repo.setDone("c1", true, now))
            assertEquals(nowText, updatedAt("c1"))

            assertTrue(repo.setDone("c1", false, now))
            assertFalse(repo.find("c1")!!.isDone)
            assertFalse(repo.find("c2")!!.isDone)
            assertEquals(tsText, updatedAt("c2"))
            assertEquals("todo", db.scalarText("SELECT status FROM work WHERE id = 'w1'"))
        }
    }

    @Test
    fun softDeleteCompactsPositionsAndTouchesOnlyTheMovedRows() {
        runBlocking {
            seed("w1", "c1", "c2", "c3", "c4")
            seed("w2", "d1", "d2")

            assertTrue(repo.softDelete("c2", now))

            assertEquals(listOf("c1" to 0, "c3" to 1, "c4" to 2), order("w1"))
            assertEquals(nowText, deletedAt("c2"))
            assertEquals(nowText, updatedAt("c2"))
            assertEquals(tsText, updatedAt("c1"))
            assertEquals(nowText, updatedAt("c3"))
            assertEquals(nowText, updatedAt("c4"))
            assertEquals(listOf("d1" to 0, "d2" to 1), order("w2"))
            assertEquals(tsText, updatedAt("d1"))
            assertEquals(tsText, updatedAt("d2"))
        }
    }

    @Test
    fun deletingTheLastItemMovesNothing() {
        runBlocking {
            seed("w1", "c1", "c2", "c3")

            assertTrue(repo.softDelete("c3", now))

            assertEquals(listOf("c1" to 0, "c2" to 1), order())
            assertEquals(tsText, updatedAt("c1"))
            assertEquals(tsText, updatedAt("c2"))
        }
    }

    @Test
    fun softDeleteIsRefusedForAMissingOrAlreadyDeletedItem() {
        runBlocking {
            seed("w1", "c1", "c2")

            assertFalse(repo.softDelete("missing", now))
            assertTrue(repo.softDelete("c1", now))
            assertFalse(repo.softDelete("c1", now))
            assertEquals(listOf("c2" to 0), order())
        }
    }

    @Test
    fun anItemCanBeInsertedAfterADeletionAtTheCompactedEnd() {
        runBlocking {
            seed("w1", "c1", "c2", "c3")
            assertTrue(repo.softDelete("c1", now))

            assertTrue(repo.insert(item("c9"), now))

            assertEquals(listOf("c2" to 0, "c3" to 1, "c9" to 2), order())
        }
    }

    @Test
    fun reorderAssignsThePositionOfEachIdAndTouchesOnlyTheMovedRows() {
        runBlocking {
            seed("w1", "c1", "c2", "c3")

            assertTrue(repo.reorder("w1", listOf("c1", "c3", "c2"), now))

            assertEquals(listOf("c1" to 0, "c3" to 1, "c2" to 2), order())
            assertEquals(tsText, updatedAt("c1"))
            assertEquals(nowText, updatedAt("c3"))
            assertEquals(nowText, updatedAt("c2"))
        }
    }

    @Test
    fun reorderWithTheSameOrderWritesNothing() {
        runBlocking {
            seed("w1", "c1", "c2")

            assertTrue(repo.reorder("w1", listOf("c1", "c2"), now))

            assertEquals(listOf("c1" to 0, "c2" to 1), order())
            assertEquals(tsText, updatedAt("c1"))
            assertEquals(tsText, updatedAt("c2"))
        }
    }

    @Test
    fun reorderIsRefusedUnlessTheIdsAreExactlyTheLiveItemsOfTheWork() {
        runBlocking {
            seed("w1", "c1", "c2", "c3")
            seed("w2", "d1")
            assertTrue(repo.softDelete("c3", now))
            val untouched = listOf("c1" to 0, "c2" to 1)

            assertFalse(repo.reorder("w1", listOf("c2"), now))
            assertFalse(repo.reorder("w1", listOf("c2", "c1", "c3"), now))
            assertFalse(repo.reorder("w1", listOf("c2", "c1", "d1"), now))
            assertFalse(repo.reorder("w1", listOf("c2", "c2"), now))
            assertFalse(repo.reorder("w1", listOf("c2", "c1", "c1"), now))
            assertFalse(repo.reorder("w1", emptyList(), now))

            assertEquals(untouched, order())
            assertEquals(tsText, updatedAt("c1"))
            assertEquals(tsText, updatedAt("c2"))
        }
    }

    @Test
    fun reorderOnADeletedOrMissingWorkIsRefusedEvenWithAnEmptyList() {
        runBlocking {
            assertFalse(repo.reorder("wgone", emptyList(), now))
            assertFalse(repo.reorder("w9", emptyList(), now))
        }
    }

    @Test
    fun listReturnsLiveItemsOfTheWorkInPositionOrder() {
        runBlocking {
            db.execAll(
                Fx.checklistItem(id = "'c1'", position = "1"),
                Fx.checklistItem(id = "'c2'", position = "0"),
                Fx.checklistItem(id = "'c3'", workId = "'w2'", position = "0"),
            )

            assertEquals(listOf("c2", "c1"), repo.listByWork("w1").map { it.id })
            assertEquals(listOf("c3"), repo.listByWork("w2").map { it.id })
            assertEquals(emptyList<ChecklistItem>(), repo.listByWork("wgone"))
        }
    }

    @Test
    fun observeEmitsAgainAfterAWrite() {
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val collected = async {
                repo.observeByWork("w1").onEach { started.complete(Unit) }.take(2).toList()
            }
            withTimeout(5_000) { started.await() }

            repo.insert(item("c1"), now)

            val lists = withTimeout(5_000) { collected.await() }
            assertEquals(listOf(0, 1), lists.map { it.size })
        }
    }
}

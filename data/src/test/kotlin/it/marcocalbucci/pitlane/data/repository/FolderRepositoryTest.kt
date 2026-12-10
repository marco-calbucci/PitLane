package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.Folder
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * [SqlDelightFolderRepository] on the real schema (JDBC, foreign keys ON). m1 and m2 are live,
 * m3 is deleted; "sys" is the system folder "Manutenzioni" of m1. Fixtures are created with raw
 * SQL (created_at and updated_at are [Fx.TS]).
 */
class FolderRepositoryTest {
    private val now = Instant.parse("2026-12-09T08:00:00.000Z")
    private val nowText = "2026-12-09T08:00:00.000Z"
    private val tsText = "2026-11-30T10:00:00.000Z"
    private val created = Instant.parse("2026-12-01T10:00:00.000Z")

    private lateinit var db: TestDatabase
    private lateinit var repo: SqlDelightFolderRepository

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repo = SqlDelightFolderRepository(db.db, EmptyCoroutineContext)
        db.execAll(
            Fx.motorcycle(),
            Fx.motorcycle(id = "'m2'"),
            Fx.motorcycle(id = "'m3'", deletedAt = Fx.TS),
            Fx.folder(id = "'sys'", name = "'Manutenzioni'", isSystem = "1"),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun raw(id: String, parent: String? = null, name: String = id, moto: String = "m1") {
        db.exec(Fx.folder("'$id'", "'$moto'", parent?.let { "'$it'" } ?: "NULL", "'$name'", "0"))
    }

    private fun markDeleted(id: String) {
        db.exec("UPDATE folder SET deleted_at = ${Fx.TS} WHERE id = '$id'")
    }

    private fun folder(
        id: String,
        parentId: String? = null,
        name: String = "Cartella $id",
        motorcycleId: String = "m1",
        isSystem: Boolean = false,
    ) = Folder(id, motorcycleId, parentId, name, isSystem, created)

    private fun count(): Long? = db.scalar("SELECT count(*) FROM folder")

    private fun updatedAt(id: String): String? = db.scalarText("SELECT updated_at FROM folder WHERE id = '$id'")

    private fun parentOf(id: String): String? = db.scalarText("SELECT parent_id FROM folder WHERE id = '$id'")

    private fun nameOf(id: String): String? = db.scalarText("SELECT name FROM folder WHERE id = '$id'")

    // --- create and read ---

    @Test
    fun createWritesARootAndASubfolderKeepingTheCreationTime() {
        runBlocking {
            assertEquals(true, repo.create(folder("a"), now))
            assertEquals(true, repo.create(folder("b", parentId = "a"), now))

            assertEquals(folder("a"), repo.find("a"))
            assertEquals(folder("b", parentId = "a"), repo.find("b"))
            assertEquals(nowText, updatedAt("a"))
            assertEquals("2026-12-01T10:00:00.000Z", db.scalarText("SELECT created_at FROM folder WHERE id = 'a'"))
            assertNull(db.scalarText("SELECT deleted_at FROM folder WHERE id = 'a'"))
        }
    }

    @Test
    fun aSubfolderOfASubfolderOfTheSystemFolderIsAllowed() {
        runBlocking {
            raw("sub", parent = "sys")

            assertEquals(true, repo.create(folder("deep", parentId = "sub"), now))
        }
    }

    @Test
    fun createIsRefusedWhenTheParentIsNotAValidContainer() {
        runBlocking {
            raw("gone")
            markDeleted("gone")
            raw("foreign", moto = "m2")
            val before = count()

            for (parent in listOf("missing", "gone", "foreign", "sys")) {
                assertEquals("parent $parent", false, repo.create(folder("x", parentId = parent), now))
            }

            assertEquals(before, count())
        }
    }

    @Test
    fun createIsRefusedForASystemFolderAndForAMissingOrDeletedMotorcycle() {
        runBlocking {
            val before = count()

            assertEquals(false, repo.create(folder("s2", isSystem = true), now))
            assertEquals(false, repo.create(folder("x", motorcycleId = "m3"), now))
            assertEquals(false, repo.create(folder("x", motorcycleId = "ghost"), now))

            assertEquals(before, count())
        }
    }

    @Test
    fun observeAllAndListAllPutTheSystemFolderFirstThenNamesIgnoringCaseThenIds() {
        runBlocking {
            raw("z1", name = "gamma")
            raw("z2", name = "Beta")
            raw("z3", name = "alfa")
            raw("z4", name = "alfa")
            raw("other", moto = "m2")
            raw("gone", name = "aaa")
            markDeleted("gone")

            val expected = listOf("sys", "z3", "z4", "z2", "z1")

            assertEquals(expected, repo.observeAll("m1").first().map { it.id })
            assertEquals(expected, repo.listAll("m1").map { it.id })
            assertEquals(listOf("other"), repo.listAll("m2").map { it.id })
        }
    }

    @Test
    fun findReturnsNullForAMissingOrDeletedFolder() {
        runBlocking {
            raw("gone")
            markDeleted("gone")

            assertNull(repo.find("gone"))
            assertNull(repo.find("missing"))
        }
    }

    @Test
    fun observeAllEmitsAgainAfterAWrite() {
        runBlocking {
            val firstReceived = CompletableDeferred<Unit>()
            val emissions = async {
                repo.observeAll("m1")
                    .onEach { firstReceived.complete(Unit) }
                    .take(2)
                    .toList()
            }
            withTimeout(5_000) { firstReceived.await() }

            repo.create(folder("a"), now)

            val lists = withTimeout(5_000) { emissions.await() }
            assertEquals(listOf("sys"), lists[0].map { it.id })
            assertEquals(listOf("sys", "a"), lists[1].map { it.id })
        }
    }

    // --- rename ---

    @Test
    fun renameChangesTheNameAndUpdatedAt() {
        runBlocking {
            raw("a")

            assertEquals(true, repo.rename("a", "Motore", now))

            assertEquals("Motore", nameOf("a"))
            assertEquals(nowText, updatedAt("a"))
        }
    }

    @Test
    fun renameIsRefusedForASystemMissingOrDeletedFolder() {
        runBlocking {
            raw("gone")
            markDeleted("gone")

            assertEquals(false, repo.rename("sys", "Altro", now))
            assertEquals(false, repo.rename("missing", "Altro", now))
            assertEquals(false, repo.rename("gone", "Altro", now))

            assertEquals("Manutenzioni", nameOf("sys"))
            assertEquals("gone", nameOf("gone"))
            assertEquals(tsText, updatedAt("sys"))
        }
    }

    // --- move ---

    @Test
    fun moveGoesInsideAnotherFolderToTheRootAndOutOfTheSystemFolder() {
        runBlocking {
            raw("a")
            raw("b")
            raw("sub", parent = "sys")

            assertEquals(true, repo.move("a", "b", now))
            assertEquals("b", parentOf("a"))
            assertEquals(nowText, updatedAt("a"))

            assertEquals(true, repo.move("a", null, now))
            assertNull(parentOf("a"))

            // A subfolder of "Manutenzioni" is a normal folder: it can leave it...
            assertEquals(true, repo.move("sub", null, now))
            assertNull(parentOf("sub"))
            // ...and a folder can go inside a subfolder of it.
            raw("sub2", parent = "sys")
            assertEquals(true, repo.move("a", "sub2", now))
            assertEquals("sub2", parentOf("a"))
        }
    }

    @Test
    fun moveUnderTheCurrentParentWritesNothing() {
        runBlocking {
            raw("a")
            raw("b", parent = "a")

            assertEquals(true, repo.move("b", "a", now))
            assertEquals(true, repo.move("a", null, now))

            assertEquals(tsText, updatedAt("b"))
            assertEquals(tsText, updatedAt("a"))
        }
    }

    @Test
    fun moveIsRefusedForInvalidDestinationsAndCycles() {
        runBlocking {
            raw("a")
            raw("a1", parent = "a")
            raw("a2", parent = "a1")
            raw("foreign", moto = "m2")
            raw("gone")
            markDeleted("gone")
            raw("b")

            assertEquals("itself", false, repo.move("a", "a", now))
            assertEquals("child", false, repo.move("a", "a1", now))
            assertEquals("grandchild", false, repo.move("a", "a2", now))
            assertEquals("system", false, repo.move("b", "sys", now))
            assertEquals("other motorcycle", false, repo.move("b", "foreign", now))
            assertEquals("missing", false, repo.move("b", "missing", now))
            assertEquals("deleted", false, repo.move("b", "gone", now))

            assertNull(parentOf("a"))
            assertNull(parentOf("b"))
            assertEquals(tsText, updatedAt("a"))
            assertEquals(tsText, updatedAt("b"))
        }
    }

    @Test
    fun aSystemMissingOrDeletedFolderCannotBeMoved() {
        runBlocking {
            raw("a")
            raw("gone")
            markDeleted("gone")

            assertEquals(false, repo.move("sys", "a", now))
            assertEquals(false, repo.move("missing", "a", now))
            assertEquals(false, repo.move("gone", "a", now))

            assertNull(parentOf("sys"))
        }
    }

    @Test
    fun moveTerminatesOnACycleAlreadyInTheData() {
        runBlocking {
            raw("x")
            raw("y")
            raw("z")
            // A cycle created by hand, as a bad import could: x -> y -> z -> x (each value is the parent).
            db.exec("UPDATE folder SET parent_id = 'y' WHERE id = 'x'")
            db.exec("UPDATE folder SET parent_id = 'z' WHERE id = 'y'")
            db.exec("UPDATE folder SET parent_id = 'x' WHERE id = 'z'")

            // Current parent is y: true, and nothing is written, even inside the cycle.
            assertEquals(true, repo.move("x", "y", now))
            // Different parent inside the cycle: refused, nothing is written.
            assertEquals(false, repo.move("x", "z", now))

            assertEquals("y", parentOf("x"))
            assertEquals("z", parentOf("y"))
            assertEquals("x", parentOf("z"))
            for (id in listOf("x", "y", "z")) {
                assertEquals(tsText, updatedAt(id))
            }
        }
    }

    // --- soft delete ---

    @Test
    fun anEmptyFolderIsDeletedLogically() {
        runBlocking {
            raw("a")

            assertEquals(true, repo.softDeleteIfEmpty("a", now))

            assertEquals(nowText, db.scalarText("SELECT deleted_at FROM folder WHERE id = 'a'"))
            assertEquals(nowText, updatedAt("a"))
            assertNull(repo.find("a"))
            assertEquals(listOf("sys"), repo.observeAll("m1").first().map { it.id })
        }
    }

    @Test
    fun aFolderWithLiveSubfoldersOrWorksIsKept() {
        runBlocking {
            raw("withSub")
            raw("child", parent = "withSub")
            raw("withWork")
            db.exec(Fx.work(id = "'w1'", folderId = "'withWork'"))
            raw("withArchived")
            db.exec(Fx.work(id = "'w2'", folderId = "'withArchived'", archivedAt = Fx.TS))

            assertEquals(false, repo.softDeleteIfEmpty("withSub", now))
            assertEquals(false, repo.softDeleteIfEmpty("withWork", now))
            assertEquals(false, repo.softDeleteIfEmpty("withArchived", now))

            for (id in listOf("withSub", "withWork", "withArchived")) {
                assertNull(db.scalarText("SELECT deleted_at FROM folder WHERE id = '$id'"))
                assertEquals(tsText, updatedAt(id))
            }
        }
    }

    @Test
    fun aFolderCanBeDeletedOnceItsChildrenAreGone() {
        runBlocking {
            raw("a")
            raw("child", parent = "a")
            db.exec(Fx.work(id = "'w1'", folderId = "'a'"))
            assertEquals(false, repo.softDeleteIfEmpty("a", now))

            assertEquals(true, repo.softDeleteIfEmpty("child", now))
            assertEquals(false, repo.softDeleteIfEmpty("a", now))
            db.exec("UPDATE work SET deleted_at = ${Fx.TS} WHERE id = 'w1'")

            assertEquals(true, repo.softDeleteIfEmpty("a", now))
        }
    }

    @Test
    fun aSystemMissingOrAlreadyDeletedFolderIsNotDeleted() {
        runBlocking {
            raw("gone")
            markDeleted("gone")

            assertEquals(false, repo.softDeleteIfEmpty("sys", now))
            assertEquals(false, repo.softDeleteIfEmpty("missing", now))
            assertEquals(false, repo.softDeleteIfEmpty("gone", now))

            assertNull(db.scalarText("SELECT deleted_at FROM folder WHERE id = 'sys'"))
            assertEquals(tsText, db.scalarText("SELECT deleted_at FROM folder WHERE id = 'gone'"))
        }
    }
}

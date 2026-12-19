package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.RideFolder
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RideFolderRepositoryTest {
    private lateinit var t: TestDatabase
    private lateinit var repo: SqlDelightRideFolderRepository

    private val created = Instant.parse("2026-12-01T10:00:00Z")
    private val now = Instant.parse("2026-12-02T08:00:00.250Z")

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.seedBase()
        t.exec(Fx.rideFolder(id = "'rfs'", name = "'Senza cartella'", isSystem = "1"))
        repo = SqlDelightRideFolderRepository(t.db, EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun folder(id: String, motorcycleId: String = "m1", isSystem: Boolean = false) =
        RideFolder(id = id, motorcycleId = motorcycleId, name = "Cartella $id", isSystem = isSystem, createdAt = created)

    private fun count(sql: String): Long = t.scalar(sql) ?: -1L

    @Test
    fun createInsertsAUserFolderWithItsCreationTime() {
        runBlocking {
            assertTrue(repo.create(folder("rf2"), now))

            assertEquals("Cartella rf2", repo.find("rf2")?.name)
            assertEquals("2026-12-01T10:00:00.000Z", t.scalarText("SELECT created_at FROM ride_folder WHERE id = 'rf2'"))
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM ride_folder WHERE id = 'rf2'"))
            assertEquals(0L, count("SELECT is_system FROM ride_folder WHERE id = 'rf2'"))
        }
    }

    @Test
    fun createRefusesTheSystemFolderAndANotLiveMotorcycle() {
        runBlocking {
            t.exec(Fx.motorcycle(id = "'m-del'"))
            t.exec("UPDATE motorcycle SET deleted_at = ${Fx.TS} WHERE id = 'm-del'")
            val before = count("SELECT count(*) FROM ride_folder")

            assertFalse(repo.create(folder("sys", isSystem = true), now))
            assertFalse(repo.create(folder("x", motorcycleId = "nope"), now))
            assertFalse(repo.create(folder("y", motorcycleId = "m-del"), now))

            assertEquals(before, count("SELECT count(*) FROM ride_folder"))
        }
    }

    @Test
    fun renameWorksOnTheSystemFolderToo() {
        runBlocking {
            assertTrue(repo.rename("rfs", "Giri liberi", now))
            assertTrue(repo.rename("rf1", "Pista", now))

            assertEquals("Giri liberi", repo.find("rfs")?.name)
            assertEquals("Pista", repo.find("rf1")?.name)
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM ride_folder WHERE id = 'rfs'"))
        }
    }

    @Test
    fun renameRefusesMissingAndDeletedFolders() {
        runBlocking {
            t.exec("UPDATE ride_folder SET deleted_at = ${Fx.TS} WHERE id = 'rf1'")

            assertFalse(repo.rename("nope", "x", now))
            assertFalse(repo.rename("rf1", "x", now))
        }
    }

    @Test
    fun anEmptyUserFolderIsDeletedLogically() {
        runBlocking {
            assertTrue(repo.softDeleteIfEmpty("rf1", now))

            assertNull(repo.find("rf1"))
            assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM ride_folder WHERE id = 'rf1'"))
            assertFalse(repo.softDeleteIfEmpty("rf1", now))
        }
    }

    @Test
    fun theSystemFolderIsNeverDeleted() {
        runBlocking {
            assertFalse(repo.softDeleteIfEmpty("rfs", now))
            assertEquals("Senza cartella", repo.find("rfs")?.name)
        }
    }

    @Test
    fun aFolderWithASavedRideOrTheRecordingRideIsNotDeleted() {
        runBlocking {
            t.exec(Fx.rideFolder(id = "'rf2'", name = "'Con giro'"))
            t.exec(Fx.rideFolder(id = "'rf3'", name = "'In corso'"))
            t.exec(Fx.ride(id = "'saved'", rideFolderId = "'rf2'"))
            t.exec(Fx.recordingRide(id = "'live'", rideFolderId = "'rf3'"))

            assertFalse(repo.softDeleteIfEmpty("rf2", now))
            assertFalse(repo.softDeleteIfEmpty("rf3", now))
            assertEquals(3L, count("SELECT count(*) FROM ride_folder WHERE deleted_at IS NULL AND id IN ('rf1', 'rf2', 'rf3')"))
        }
    }

    @Test
    fun aFolderWithOnlyDeletedRidesCanBeDeleted() {
        runBlocking {
            t.exec(Fx.ride(id = "'gone'", deletedAt = Fx.TS))

            assertTrue(repo.softDeleteIfEmpty("rf1", now))
        }
    }

    @Test
    fun listsContainOnlyLiveFoldersOfTheMotorcycle() {
        runBlocking {
            t.exec(Fx.rideFolder(id = "'rf2'", name = "'Zeta'"))
            t.exec(Fx.rideFolder(id = "'rf3'", name = "'alfa'"))
            t.exec("UPDATE ride_folder SET deleted_at = ${Fx.TS} WHERE id = 'rf3'")
            t.exec(Fx.motorcycle(id = "'m2'"))
            t.exec(Fx.rideFolder(id = "'other'", motorcycleId = "'m2'"))

            val ids = repo.listAll("m1").map { it.id }.toSet()

            assertEquals(setOf("rf1", "rf2", "rfs"), ids)
            assertEquals(ids, repo.observeAll("m1").first().map { it.id }.toSet())
            assertNull(repo.find("rf3"))
        }
    }
}

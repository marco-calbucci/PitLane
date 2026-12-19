package it.marcocalbucci.pitlane.data.purge

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * [TrashPurger] on the real schema (JDBC, `PRAGMA foreign_keys = ON`, see [TestDatabase]) and on a
 * temporary folder of attachment files.
 */
class TrashPurgerTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val now = Instant.parse("2026-12-31T12:00:00.000Z")

    private lateinit var db: TestDatabase
    private lateinit var directory: File
    private lateinit var purger: TrashPurger

    @Before
    fun setUp() {
        db = TestDatabase.create()
        directory = temporary.newFolder("attachments")
        val store = AttachmentFileStore(directory, EmptyCoroutineContext)
        purger = TrashPurger(db.db, store, ioContext = EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun purge(): PurgeResult = runBlocking { purger.purge(now) }

    private fun delete(table: String, id: String, at: String = EXPIRED) {
        db.exec("UPDATE $table SET deleted_at = $at WHERE id = '$id'")
    }

    private fun rows(table: String): Long? = db.scalar("SELECT count(*) FROM $table")

    private fun exists(table: String, id: String): Boolean =
        db.scalar("SELECT count(*) FROM $table WHERE id = '$id'") == 1L

    private fun file(name: String, age: Duration = Duration.ofHours(48)): File {
        val file = File(directory, name).apply { writeText("x") }
        assertTrue(file.setLastModified(now.minus(age).toEpochMilli()))
        return file
    }

    private fun filesOnDisk(): List<String> = directory.list()?.sorted() ?: emptyList()

    /** One row or more in every purged table, all expired except the live ride folder `rf1`. */
    private fun seedExpiredMotorcycle() {
        db.seedBase()
        db.execAll(
            Fx.odometer(),
            Fx.attribute(),
            Fx.checklistItem(),
            Fx.due(),
            Fx.history(workId = "'w1'", hadLinkedWork = "1"),
            Fx.attachment(),
            Fx.attachment(id = "'at2'", workId = "NULL", stepId = "'st1'", fileName = "'a2.jpg'"),
            Fx.rideFolder(id = "'rf2'", name = "'Pista'"),
        )
        delete("motorcycle", "m1")
        delete("odometer_reading", "o1")
        delete("folder", "f1")
        delete("work", "w1")
        delete("work_attribute", "a1")
        delete("work_checklist_item", "c1")
        delete("disassembly_section", "s1")
        delete("disassembly_step", "st1")
        delete("maintenance", "mt1")
        delete("maintenance_due", "d1")
        delete("maintenance_history", "h1")
        delete("attachment", "at1")
        delete("attachment", "at2")
        delete("ride_folder", "rf2")
    }

    @Test
    fun onlyWhatWasDeletedMoreThanThirtyDaysAgoIsPurged() {
        db.execAll(
            Fx.motorcycle(),
            Fx.folder(),
            Fx.work(),
            Fx.checklistItem(id = "'limit'"),
            Fx.checklistItem(id = "'before'", position = "1"),
            Fx.checklistItem(id = "'live'", position = "2"),
            Fx.attachment(id = "'limit'", fileName = "'limit.jpg'"),
            Fx.attachment(id = "'before'", fileName = "'before.jpg'", position = "1"),
        )
        delete("work_checklist_item", "limit", AT_LIMIT)
        delete("work_checklist_item", "before", JUST_BEFORE_LIMIT)
        delete("attachment", "limit", AT_LIMIT)
        delete("attachment", "before", JUST_BEFORE_LIMIT)
        file("limit.jpg")
        file("before.jpg")

        val result = purge()

        assertTrue(exists("work_checklist_item", "limit"))
        assertTrue(!exists("work_checklist_item", "before"))
        assertTrue(exists("work_checklist_item", "live"))
        assertTrue(exists("attachment", "limit"))
        assertTrue(!exists("attachment", "before"))
        assertEquals(listOf("limit.jpg"), filesOnDisk())
        assertEquals(PurgeResult(emptyList(), 0), result)
    }

    @Test
    fun aMissingAttachmentFileDoesNotKeepItsRow() {
        db.execAll(Fx.motorcycle(), Fx.folder(), Fx.work(), Fx.attachment())
        delete("attachment", "at1")

        val result = purge()

        assertEquals(0L, rows("attachment"))
        assertEquals(PurgeResult(emptyList(), 0), result)
    }

    @Test
    fun aFileThatCannotBeDeletedKeepsItsRowAndAllItsAncestors() {
        seedExpiredMotorcycle()
        file("a1.jpg")
        // A folder with something inside cannot be deleted, on any operating system.
        val locked = File(directory, "a2.jpg").apply { mkdirs() }
        File(locked, "child").writeText("x")

        val first = purge()

        assertEquals(PurgeResult(listOf("a2.jpg"), 0), first)
        assertTrue(!exists("attachment", "at1"))
        assertTrue(exists("attachment", "at2"))
        assertTrue(exists("disassembly_step", "st1"))
        assertTrue(exists("disassembly_section", "s1"))
        assertTrue(exists("work", "w1"))
        assertTrue(exists("folder", "f1"))
        assertTrue(exists("motorcycle", "m1"))
        assertTrue("the live ride folder of a kept motorcycle stays", exists("ride_folder", "rf1"))
        assertEquals(0L, rows("work_attribute"))
        assertEquals(0L, rows("work_checklist_item"))
        assertEquals(0L, rows("odometer_reading"))

        assertTrue(locked.deleteRecursively())
        val second = purge()

        assertEquals(PurgeResult(emptyList(), 0), second)
        PURGED_TABLES.forEach { assertEquals(it, 0L, rows(it)) }
    }

    @Test
    fun onlyOldOrphanFilesAreDeleted() {
        db.execAll(
            Fx.motorcycle(),
            Fx.folder(),
            Fx.work(),
            Fx.attachment(id = "'live'", fileName = "'live.jpg'"),
            Fx.attachment(id = "'recent'", fileName = "'deleted.jpg'", position = "1"),
        )
        delete("attachment", "recent", AT_LIMIT)
        file("live.jpg")
        file("deleted.jpg")
        file("young.jpg", Duration.ofHours(23))
        file("old.jpg", Duration.ofHours(25))
        file("upload-young.tmp", Duration.ofHours(1))
        file("upload-old.tmp", Duration.ofHours(25))

        val result = purge()

        assertEquals(PurgeResult(emptyList(), 2), result)
        assertEquals(listOf("deleted.jpg", "live.jpg", "upload-young.tmp", "young.jpg"), filesOnDisk())
    }

    @Test
    fun nestedFoldersArePurgedFromTheLeavesUp() {
        db.execAll(
            Fx.motorcycle(),
            Fx.folder(id = "'f1'"),
            Fx.folder(id = "'f2'", parentId = "'f1'"),
            Fx.folder(id = "'f3'", parentId = "'f2'"),
            Fx.folder(id = "'g1'"),
            Fx.folder(id = "'g2'", parentId = "'g1'"),
        )
        listOf("f1", "f2", "f3", "g1").forEach { delete("folder", it) }

        purge()

        assertEquals(2L, rows("folder"))
        assertTrue("a folder with a live child stays", exists("folder", "g1"))
        assertTrue(exists("folder", "g2"))
    }

    @Test
    fun theHistoryOfAPurgedWorkLosesItsWorkIdAndNothingElse() {
        db.execAll(
            Fx.motorcycle(),
            Fx.folder(),
            Fx.work(id = "'w1'"),
            Fx.work(id = "'w2'"),
            Fx.maintenance(),
            Fx.history(id = "'h1'", workId = "'w1'", hadLinkedWork = "1"),
            Fx.history(id = "'h2'", workId = "'w2'", hadLinkedWork = "1"),
        )
        delete("work", "w1")

        purge()

        assertTrue(!exists("work", "w1"))
        assertEquals(
            1L,
            db.scalar("SELECT count(*) FROM maintenance_history WHERE id = 'h1' AND work_id IS NULL AND had_linked_work = 1"),
        )
        assertEquals(Fx.TS.trim('\''), db.scalarText("SELECT updated_at FROM maintenance_history WHERE id = 'h1'"))
        assertEquals("w2", db.scalarText("SELECT work_id FROM maintenance_history WHERE id = 'h2'"))
    }

    @Test
    fun aPurgedMotorcycleTakesItsRideFoldersEvenIfNeverDeleted() {
        seedExpiredMotorcycle()
        db.execAll(Fx.motorcycle(id = "'m2'"), Fx.rideFolder(id = "'other'", motorcycleId = "'m2'"))
        file("a1.jpg")
        file("a2.jpg")

        val result = purge()

        assertEquals(PurgeResult(emptyList(), 0), result)
        assertTrue(!exists("motorcycle", "m1"))
        assertTrue(!exists("ride_folder", "rf1"))
        assertTrue(!exists("ride_folder", "rf2"))
        assertTrue(exists("motorcycle", "m2"))
        assertTrue(exists("ride_folder", "other"))
        assertEquals(emptyList<String>(), filesOnDisk())
    }

    @Test
    fun aRideKeepsItsFolderAndItsMotorcycleWhenTheMotorcycleIsExpired() {
        db.execAll(Fx.motorcycle(), Fx.rideFolder(), Fx.ride())
        delete("motorcycle", "m1")

        val result = purge()

        assertEquals(PurgeResult(emptyList(), 0), result)
        assertTrue(exists("ride", "r1"))
        assertTrue("a live folder used by a ride is not removed", exists("ride_folder", "rf1"))
        assertTrue(exists("motorcycle", "m1"))
    }

    @Test
    fun aWorkKeptByAnAttachmentKeepsTheWorkIdOfItsLiveHistory() {
        db.execAll(
            Fx.motorcycle(),
            Fx.folder(),
            Fx.work(),
            Fx.attachment(),
            Fx.maintenance(),
            Fx.history(workId = "'w1'", hadLinkedWork = "1"),
        )
        delete("work", "w1")
        delete("attachment", "at1")
        File(directory, "a1.jpg").apply {
            mkdirs()
            File(this, "child").writeText("x")
        }

        val result = purge()

        assertEquals(PurgeResult(listOf("a1.jpg"), 0), result)
        assertTrue(exists("work", "w1"))
        assertEquals("w1", db.scalarText("SELECT work_id FROM maintenance_history WHERE id = 'h1'"))
        assertEquals(Fx.TS.trim('\''), db.scalarText("SELECT updated_at FROM maintenance_history WHERE id = 'h1'"))
    }

    @Test
    fun runningThePurgeTwiceChangesNothingTheSecondTime() {
        seedExpiredMotorcycle()
        db.execAll(
            Fx.motorcycle(id = "'m2'"),
            Fx.folder(id = "'f2'", motorcycleId = "'m2'"),
            Fx.work(id = "'w2'", motorcycleId = "'m2'", folderId = "'f2'"),
            Fx.attachment(id = "'live'", motorcycleId = "'m2'", workId = "'w2'", fileName = "'live.jpg'"),
        )
        file("a1.jpg")
        file("a2.jpg")
        file("live.jpg")
        file("orphan.jpg")

        val first = purge()
        val afterFirst = PURGED_TABLES.map { it to rows(it) }
        val second = purge()

        assertEquals(PurgeResult(emptyList(), 1), first)
        assertEquals(PurgeResult(emptyList(), 0), second)
        assertEquals(afterFirst, PURGED_TABLES.map { it to rows(it) })
        assertEquals(1L, rows("attachment"))
        assertEquals(listOf("live.jpg"), filesOnDisk())
    }

    @Test
    fun aPurgedRideTakesItsPointsAndItsExpiredReading() {
        db.execAll(
            Fx.motorcycle(),
            Fx.rideFolder(),
            Fx.odometer(source = "'gps'"),
            Fx.ride(odometerReadingId = "'o1'"),
            Fx.ridePoint(seq = "0"),
            Fx.ridePoint(seq = "1"),
        )
        delete("ride", "r1")
        delete("odometer_reading", "o1")

        purge()

        assertEquals(0L, rows("ride_point"))
        assertEquals(0L, rows("ride"))
        assertEquals(0L, rows("odometer_reading"))
        assertTrue(exists("motorcycle", "m1"))
        assertTrue(exists("ride_folder", "rf1"))
    }

    @Test
    fun theLiveReadingOfAPurgedRideStays() {
        db.execAll(
            Fx.motorcycle(),
            Fx.rideFolder(),
            Fx.odometer(source = "'gps'"),
            Fx.ride(odometerReadingId = "'o1'"),
        )
        delete("ride", "r1")

        purge()

        assertEquals(0L, rows("ride"))
        assertTrue(exists("odometer_reading", "o1"))
    }

    @Test
    fun aRideDeletedExactlyAtTheLimitKeepsItsPoints() {
        db.execAll(Fx.motorcycle(), Fx.rideFolder(), Fx.ride(), Fx.ridePoint())
        delete("ride", "r1", AT_LIMIT)

        purge()

        assertTrue(exists("ride", "r1"))
        assertEquals(1L, rows("ride_point"))
    }

    @Test
    fun theRecordingRideIsNeverPurged() {
        db.execAll(Fx.motorcycle(), Fx.rideFolder(), Fx.recordingRide(), Fx.ridePoint())
        delete("motorcycle", "m1")
        delete("ride_folder", "rf1")

        purge()

        assertTrue(exists("ride", "r1"))
        assertEquals(1L, rows("ride_point"))
        assertTrue(exists("ride_folder", "rf1"))
        assertTrue(exists("motorcycle", "m1"))
    }

    @Test
    fun aFavoriteStaysWhileARideReferencesItAndIsPurgedOtherwise() {
        db.execAll(
            Fx.motorcycle(),
            Fx.rideFolder(),
            Fx.favorite(id = "'used'"),
            Fx.favorite(id = "'unused'"),
            Fx.ride(id = "'r1'", favoriteRouteId = "'used'"),
            // A ride without favorite makes the subquery contain a NULL, which must not block the purge.
            Fx.ride(id = "'r2'"),
        )
        delete("favorite_route", "used")
        delete("favorite_route", "unused")

        purge()

        assertTrue(exists("favorite_route", "used"))
        assertTrue(!exists("favorite_route", "unused"))
    }

    @Test
    fun aPurgedMotorcycleGoesTogetherWithItsRidesAndRideFolders() {
        db.execAll(Fx.motorcycle(), Fx.rideFolder(), Fx.ride(), Fx.ridePoint())
        delete("motorcycle", "m1")
        delete("ride_folder", "rf1")
        delete("ride", "r1")

        val result = purge()

        assertEquals(PurgeResult(emptyList(), 0), result)
        listOf("ride_point", "ride", "ride_folder", "motorcycle").forEach { assertEquals(it, 0L, rows(it)) }
    }

    private companion object {
        /** `now` minus 30 days is `2026-12-01T12:00:00.000Z`. */
        const val EXPIRED = "'2026-11-01T10:00:00.000Z'"
        const val AT_LIMIT = "'2026-12-01T12:00:00.000Z'"
        const val JUST_BEFORE_LIMIT = "'2026-12-01T11:59:59.999Z'"

        val PURGED_TABLES = listOf(
            "attachment",
            "work_attribute",
            "work_checklist_item",
            "disassembly_step",
            "disassembly_section",
            "work",
            "folder",
            "maintenance_due",
            "maintenance_history",
            "maintenance",
            "odometer_reading",
            "ride_point",
            "ride",
            "ride_folder",
            "favorite_route",
            "motorcycle",
        )
    }
}

package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.domain.model.BackupImportOutcome
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** `source` is the device that exports, `target` the one that imports. */
class BackupReplaceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var source: TestDatabase
    private lateinit var target: TestDatabase
    private lateinit var sourceFiles: File
    private lateinit var targetFiles: File

    @Before
    fun setUp() {
        source = TestDatabase.create()
        target = TestDatabase.create()
        sourceFiles = folder.newFolder()
        targetFiles = folder.newFolder()
        sourceFiles.resolve("a1.jpg").writeBytes(PHOTO)
        source.seedBase()
        source.execAll(
            Fx.motorcycle(id = "'m2'", deletedAt = Fx.TS),
            Fx.folder(id = "'sys'", name = "'Manutenzioni'", isSystem = "1"),
            Fx.rideFolder(id = "'rsys'", isSystem = "1"),
            Fx.work(id = "'w9'", folderId = "'sys'"),
            Fx.odometer(),
            Fx.due(),
            Fx.history(),
            Fx.attribute(),
            Fx.checklistItem(),
            Fx.attachment(),
            Fx.favorite(),
            Fx.ride(),
            Fx.ridePoint(),
        )
    }

    @After
    fun tearDown() {
        source.close()
        target.close()
    }

    private fun export(database: TestDatabase, files: File): ByteArray {
        val output = ByteArrayOutputStream()
        val exporter = ZipBackupExporter(
            database = database.db,
            fileStore = AttachmentFileStore(files),
            now = { Instant.parse("2026-12-26T10:00:00Z") },
        )
        runBlocking { exporter.export(output, "0.2.0") }
        return output.toByteArray()
    }

    private fun data(backup: ByteArray): JsonElement {
        ZipInputStream(ByteArrayInputStream(backup)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "data.json") return Json.parseToJsonElement(zip.readBytes().decodeToString())
            }
        }
        error("data.json not found")
    }

    private fun replace(backup: ByteArray, activeId: String?): BackupImportOutcome = runBlocking {
        BackupReplacer(
            database = target.db,
            fileStore = AttachmentFileStore(targetFiles),
            now = { Instant.parse("2026-12-27T10:00:00Z") },
        ).replace(ByteArrayInputStream(backup), activeId, SystemFolderNames("Manutenzioni", "Senza cartella"))
    }

    @Test
    fun anEmptyDeviceGetsTheSameDataAndFiles() {
        val backup = export(source, sourceFiles)

        val outcome = replace(backup, activeId = null) as BackupImportOutcome.Done

        assertEquals(emptyList<String>(), outcome.missingFiles)
        assertEquals(data(backup), data(export(target, targetFiles)))
        assertArrayEquals(PHOTO, targetFiles.resolve("a1.jpg").readBytes())
        assertEquals(listOf("a1.jpg"), targetFiles.list()?.toList())
    }

    @Test
    fun importingTwiceChangesNothing() {
        val backup = export(source, sourceFiles)
        replace(backup, activeId = null)

        val outcome = replace(backup, activeId = "m1") as BackupImportOutcome.Done

        assertEquals(0, outcome.preview.added)
        assertEquals(0, outcome.preview.updated)
        assertEquals(0, outcome.preview.deleted)
        assertFalse(outcome.preview.deletesActiveMotorcycle)
    }

    @Test
    fun theActiveMotorcycleDeletedInTheBackupIsAnnounced() {
        replace(export(source, sourceFiles), activeId = null)
        source.exec("UPDATE motorcycle SET deleted_at = ${Fx.TS_LATER} WHERE id = 'm1'")

        val outcome = replace(export(source, sourceFiles), activeId = "m1") as BackupImportOutcome.Done

        assertTrue(outcome.preview.deletesActiveMotorcycle)
        assertEquals(0L, target.scalar("SELECT count(*) FROM motorcycle WHERE id = 'm1' AND deleted_at IS NULL"))
    }

    @Test
    fun theActiveMotorcycleGoesBackToTheBackup() {
        val backup = export(source, sourceFiles)
        replace(backup, activeId = null)
        target.execAll(
            "UPDATE work SET title = 'Nuovo titolo' WHERE id = 'w1'",
            Fx.work(id = "'w2'"),
        )

        replace(backup, activeId = "m1")

        assertEquals("Catena", target.scalarText("SELECT title FROM work WHERE id = 'w1'"))
        assertEquals(1L, target.scalar("SELECT count(*) FROM work WHERE id = 'w2' AND deleted_at IS NOT NULL"))
    }

    @Test
    fun anotherMotorcycleIsLeftAlone() {
        target.exec(Fx.motorcycle(id = "'mx'"))

        replace(export(source, sourceFiles), activeId = "mx")

        assertEquals(1L, target.scalar("SELECT count(*) FROM motorcycle WHERE id = 'mx' AND deleted_at IS NULL"))
        assertEquals(1L, target.scalar("SELECT count(*) FROM motorcycle WHERE id = 'm1' AND deleted_at IS NULL"))
    }

    @Test
    fun aDeletedMotorcycleComesBack() {
        val backup = export(source, sourceFiles)
        replace(backup, activeId = null)
        target.execAll(
            "UPDATE motorcycle SET deleted_at = ${Fx.TS_LATER} WHERE id = 'm1'",
            "UPDATE work SET deleted_at = ${Fx.TS_LATER} WHERE motorcycle_id = 'm1'",
        )

        replace(backup, activeId = null)

        assertEquals(1L, target.scalar("SELECT count(*) FROM motorcycle WHERE id = 'm1' AND deleted_at IS NULL"))
        assertEquals(2L, target.scalar("SELECT count(*) FROM work WHERE deleted_at IS NULL"))
    }

    @Test
    fun theLocalSystemFolderWins() {
        target.execAll(
            Fx.motorcycle(),
            Fx.folder(id = "'local'", name = "'Manutenzioni'", isSystem = "1"),
        )

        replace(export(source, sourceFiles), activeId = "m1")

        assertEquals("local", target.scalarText("SELECT folder_id FROM work WHERE id = 'w9'"))
        assertEquals(1L, target.scalar("SELECT count(*) FROM folder WHERE is_system = 1"))
    }

    @Test
    fun nothingIsImportedWhileRecording() {
        target.execAll(Fx.motorcycle(id = "'mx'"), Fx.rideFolder(motorcycleId = "'mx'"))
        target.exec(Fx.recordingRide(id = "'rx'", motorcycleId = "'mx'"))

        val outcome = replace(export(source, sourceFiles), activeId = "mx")

        assertEquals(BackupImportOutcome.RideInProgress, outcome)
        assertEquals(1L, target.scalar("SELECT count(*) FROM motorcycle"))
    }

    private companion object {
        val PHOTO = byteArrayOf(1, 2, 3, 4)
    }
}

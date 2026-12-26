package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.domain.model.BackupInspection
import it.marcocalbucci.pitlane.domain.model.BackupProblemReason
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The backups are written by the real exporter and then altered. */
class BackupReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var test: TestDatabase

    @Before
    fun setUp() {
        test = TestDatabase.create()
        test.seedBase()
        test.execAll(
            Fx.odometer(),
            Fx.due(),
            Fx.history(),
            Fx.attribute(),
            Fx.checklistItem(),
            Fx.attachment(),
            Fx.attachment(id = "'at2'", fileName = "'a2.jpg'", position = "1"),
            Fx.favorite(),
            Fx.ride(),
            Fx.ridePoint(),
        )
    }

    @After
    fun tearDown() {
        test.close()
    }

    /** Entries of a fresh export: `a1.jpg` is on disk, `a2.jpg` is missing. */
    private fun export(): LinkedHashMap<String, ByteArray> {
        val directory = folder.newFolder()
        directory.resolve("a1.jpg").writeBytes(byteArrayOf(1, 2, 3, 4))
        val exporter = ZipBackupExporter(
            database = test.db,
            fileStore = AttachmentFileStore(directory),
            now = { Instant.parse("2026-12-26T10:00:00Z") },
        )
        val output = ByteArrayOutputStream()
        runBlocking { exporter.export(output, "0.2.0") }

        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    private fun zip(entries: Map<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun inspect(bytes: ByteArray): BackupInspection =
        runBlocking { ZipBackupReader().inspect(ByteArrayInputStream(bytes)) }

    private fun LinkedHashMap<String, ByteArray>.json(name: String): JsonObject =
        Json.parseToJsonElement(getValue(name).decodeToString()).jsonObject

    private fun LinkedHashMap<String, ByteArray>.put(name: String, json: JsonElement) {
        put(name, json.toString().toByteArray(Charsets.UTF_8))
    }

    /** Changes fields of the first row of [table]. */
    private fun altered(table: String, vararg fields: Pair<String, JsonElement>): ByteArray {
        val entries = export()
        val data = entries.json("data.json")
        val rows = data.getValue(table).jsonArray.toMutableList()
        rows[0] = JsonObject(rows[0].jsonObject + fields)
        entries.put("data.json", JsonObject(data + (table to JsonArray(rows))))
        return zip(entries)
    }

    private fun assertProblem(reason: BackupProblemReason, where: String, inspection: BackupInspection) {
        val problem = (inspection as BackupInspection.Invalid).problem
        assertEquals(reason, problem.reason)
        assertEquals(where, problem.where)
    }

    @Test
    fun acceptsWhatTheExporterWrites() {
        val info = (inspect(zip(export())) as BackupInspection.Valid).info

        assertEquals("0.2.0", info.appVersion)
        assertEquals(Instant.parse("2026-12-26T10:00:00Z"), info.exportedAt)
        assertEquals(17, info.counts.size)
        assertEquals(2, info.counts["attachment"])
        assertEquals(listOf("a2.jpg"), info.missingAttachments)
    }

    @Test
    fun acceptsABackupWithoutRides() {
        test.exec(
            "INSERT INTO app_setting(key, value, updated_at) VALUES ('backup.include_rides', '0', ${Fx.TS})",
        )

        val info = (inspect(zip(export())) as BackupInspection.Valid).info

        assertFalse(info.includesRides)
        assertEquals(13, info.counts.size)
    }

    @Test
    fun aFileThatIsNotAZipIsNotABackup() {
        assertEquals(BackupInspection.NotABackup, inspect("ciao".toByteArray()))
    }

    @Test
    fun anInterruptedExportIsNotABackup() {
        val entries = export()
        entries.remove("manifest.json")

        assertEquals(BackupInspection.NotABackup, inspect(zip(entries)))
    }

    @Test
    fun refusesANewerFormat() {
        val entries = export()
        val manifest = entries.json("manifest.json")
        entries.put("manifest.json", JsonObject(manifest + ("format_version" to JsonPrimitive(2))))

        assertEquals(BackupInspection.NewerVersion, inspect(zip(entries)))
    }

    @Test
    fun ignoresUnknownFields() {
        val bytes = altered("motorcycle", "colour" to JsonPrimitive("red"))

        assertEquals(true, inspect(bytes) is BackupInspection.Valid)
    }

    @Test
    fun refusesAWrongType() {
        val inspection = inspect(altered("odometer_reading", "km_m" to JsonPrimitive("1000")))

        assertProblem(BackupProblemReason.WrongType, "odometer_reading", inspection)
    }

    @Test
    fun refusesAValueTheSchemaDoesNotAllow() {
        val inspection = inspect(altered("work", "status" to JsonPrimitive("lost")))

        assertProblem(BackupProblemReason.InvalidValue, "work", inspection)
    }

    @Test
    fun refusesAReferenceToAMissingParent() {
        val inspection = inspect(altered("work", "folder_id" to JsonPrimitive("nowhere")))

        assertProblem(BackupProblemReason.BrokenReference, "work", inspection)
    }

    @Test
    fun acceptsAReferenceTheImportCanClear() {
        val bytes = altered(
            "maintenance_history",
            "work_id" to JsonPrimitive("purged"),
            "had_linked_work" to JsonPrimitive(1),
        )

        assertEquals(true, inspect(bytes) is BackupInspection.Valid)
    }

    @Test
    fun refusesAFolderThatContainsItself() {
        val inspection = inspect(altered("folder", "parent_id" to JsonPrimitive("f1")))

        assertProblem(BackupProblemReason.BrokenReference, "folder", inspection)
    }

    @Test
    fun refusesAnAttachmentThatIsNeitherPresentNorListedAsMissing() {
        val entries = export()
        entries.remove("attachments/a1.jpg")

        assertProblem(BackupProblemReason.AttachmentFile, "attachment", inspect(zip(entries)))
    }

    @Test
    fun refusesAPathInsideAnAttachmentName() {
        val entries = export()
        entries["attachments/../evil.jpg"] = byteArrayOf(1)

        assertProblem(BackupProblemReason.AttachmentFile, "attachments/../evil.jpg", inspect(zip(entries)))
    }

    @Test
    fun refusesATableWithFewerRowsThanDeclared() {
        val entries = export()
        val data = entries.json("data.json")
        entries.put("data.json", JsonObject(data + ("ride_point" to JsonArray(emptyList()))))

        assertProblem(BackupProblemReason.Structure, "ride_point", inspect(zip(entries)))
    }
}

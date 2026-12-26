package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.domain.model.BackupExportSummary
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupExportTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var test: TestDatabase

    private class Export(val summary: BackupExportSummary, val entries: Map<String, ByteArray>) {
        val data = parse("data.json")
        val manifest = parse("manifest.json")

        fun ids(table: String): List<String> =
            data.getValue(table).jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }

        private fun parse(name: String): JsonObject =
            Json.parseToJsonElement(entries.getValue(name).decodeToString()).jsonObject
    }

    @Before
    fun setUp() {
        test = TestDatabase.create()
        test.seedBase()
        test.execAll(
            Fx.motorcycle(id = "'m2'", deletedAt = Fx.TS),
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
            Fx.recordingRide(id = "'r2'"),
            Fx.ridePoint(rideId = "'r2'"),
        )
    }

    @After
    fun tearDown() {
        test.close()
    }

    private fun export(): Export {
        val directory = folder.newFolder()
        directory.resolve("a1.jpg").writeBytes(PHOTO)
        val exporter = ZipBackupExporter(
            database = test.db,
            fileStore = AttachmentFileStore(directory),
            now = { Instant.parse("2026-12-26T10:00:00Z") },
        )
        val output = ByteArrayOutputStream()
        val summary = runBlocking { exporter.export(output, "0.2.0") }

        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return Export(summary, entries)
    }

    @Test
    fun exportsEveryTableIncludingDeletedRows() {
        val export = export()

        assertEquals(17, export.data.size)
        assertTrue(export.data.filterKeys { it != "app_setting" }.values.all { it.jsonArray.isNotEmpty() })
        assertEquals(listOf("m1", "m2"), export.ids("motorcycle"))
        val motorcycle = export.data.getValue("motorcycle").jsonArray.first().jsonObject
        assertEquals(JsonNull, motorcycle.getValue("plate"))
        assertEquals("2002", motorcycle.getValue("year").jsonPrimitive.content)

        assertEquals("manifest.json", export.entries.keys.last())
        assertEquals("1", export.manifest.getValue("format_version").jsonPrimitive.content)
        assertEquals("0.2.0", export.manifest.getValue("app_version").jsonPrimitive.content)
        assertEquals("2026-12-26T10:00:00.000Z", export.manifest.getValue("exported_at").jsonPrimitive.content)
        val counts = export.manifest.getValue("counts").jsonObject
        assertEquals("2", counts.getValue("motorcycle").jsonPrimitive.content)
    }

    @Test
    fun leavesOutTheRideBeingRecorded() {
        val export = export()

        assertEquals(listOf("r1"), export.ids("ride"))
        val points = export.data.getValue("ride_point").jsonArray
        assertEquals(listOf("r1"), points.map { it.jsonObject.getValue("ride_id").jsonPrimitive.content })
    }

    @Test
    fun leavesOutTheRideTablesWhenTheSettingSaysSo() {
        test.exec(
            "INSERT INTO app_setting(key, value, updated_at) VALUES ('backup.include_rides', '0', ${Fx.TS})",
        )

        val export = export()

        assertFalse(export.summary.includesRides)
        assertEquals("0", export.manifest.getValue("include_rides").jsonPrimitive.content)
        listOf("ride_folder", "favorite_route", "ride", "ride_point").forEach {
            assertFalse(it, it in export.data)
        }
        assertEquals(1, export.data.getValue("app_setting").jsonArray.size)
    }

    @Test
    fun listsAMissingAttachmentWithoutStopping() {
        val export = export()

        assertArrayEquals(PHOTO, export.entries.getValue("attachments/a1.jpg"))
        assertFalse("attachments/a2.jpg" in export.entries)
        assertEquals(listOf("a2.jpg"), export.summary.missingAttachments)
        val missing = export.manifest.getValue("missing_attachments").jsonArray
        assertEquals(listOf("a2.jpg"), missing.map { it.jsonPrimitive.content })
        assertEquals(listOf("at1", "at2"), export.ids("attachment"))
    }

    private companion object {
        val PHOTO = byteArrayOf(1, 2, 3, 4)
    }
}

package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.domain.model.BackupFormat
import it.marcocalbucci.pitlane.domain.model.BackupInfo
import it.marcocalbucci.pitlane.domain.model.BackupInspection
import it.marcocalbucci.pitlane.domain.model.BackupProblem
import it.marcocalbucci.pitlane.domain.model.BackupProblemReason
import it.marcocalbucci.pitlane.domain.rules.AttachmentValidator
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.time.Instant
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A validated backup: every row of [tables] respects the constraints of the schema. */
internal class BackupContent(
    val info: BackupInfo,
    val tables: Map<String, List<JsonObject>>,
)

/** Stops the reading with the [outcome] to report. */
internal class BackupRejected(val outcome: BackupInspection) : Exception()

internal fun rejectBackup(reason: BackupProblemReason, where: String, detail: String? = null): Nothing =
    throw BackupRejected(BackupInspection.Invalid(BackupProblem(reason, where, detail)))

/** Reads the ZIP backup written by [ZipBackupExporter]. */
class ZipBackupReader(
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {

    suspend fun inspect(input: InputStream): BackupInspection = withContext(ioContext) {
        try {
            BackupInspection.Valid(read(input).info)
        } catch (rejected: BackupRejected) {
            rejected.outcome
        }
    }

    private class Entries(
        val data: ByteArray?,
        val manifest: ByteArray?,
        val attachments: Set<String>,
    )

    /**
     * Throws [BackupRejected]. [input] is always closed. [onAttachment] receives the content of every
     * attachment file while the ZIP is read, before the validation: it must not write in place.
     */
    internal fun read(
        input: InputStream,
        onAttachment: ((String, InputStream) -> Unit)? = null,
    ): BackupContent {
        val entries = try {
            input.use { stream -> ZipInputStream(stream).use { readEntries(it, onAttachment) } }
        } catch (_: ZipException) {
            throw BackupRejected(BackupInspection.NotABackup)
        } catch (_: EOFException) {
            throw BackupRejected(BackupInspection.NotABackup)
        }
        val manifest = parseObject(entries.manifest ?: throw BackupRejected(BackupInspection.NotABackup), MANIFEST)

        // Versions first: a newer backup may differ in everything else.
        val format = manifest.int("format_version")
        val schema = manifest.int("schema_version")
        if (format > BackupFormat.FORMAT_VERSION || schema > BackupFormat.SCHEMA_VERSION) {
            throw BackupRejected(BackupInspection.NewerVersion)
        }
        // Version 1 is the first one: there is nothing older to convert.
        if (format < 1 || schema < 1) rejectBackup(BackupProblemReason.InvalidValue, MANIFEST, "version")

        val includeRides = when (manifest.int("include_rides")) {
            0 -> false
            1 -> true
            else -> rejectBackup(BackupProblemReason.InvalidValue, MANIFEST, "include_rides")
        }
        val appVersion = manifest.string("app_version")
        val exportedAt = manifest.string("exported_at").let {
            if (!isTimestamp(it)) rejectBackup(BackupProblemReason.InvalidValue, MANIFEST, "exported_at")
            Instant.parse(it)
        }
        val missing = (manifest["missing_attachments"] as? JsonArray ?: structure("missing_attachments"))
            .map { it.stringOrNull() ?: structure("missing_attachments") }
        val declaredCounts = manifest["counts"] as? JsonObject ?: structure("counts")

        val data = parseObject(entries.data ?: throw BackupRejected(BackupInspection.NotABackup), DATA)
        val names = if (includeRides) BASE_TABLES + RIDE_TABLES else BASE_TABLES
        // Unknown tables are ignored, like unknown fields.
        val tables = names.associateWith { name ->
            val rows = data[name] as? JsonArray ?: rejectBackup(BackupProblemReason.Structure, name)
            rows.map { it as? JsonObject ?: rejectBackup(BackupProblemReason.Structure, name) }
        }
        for ((name, rows) in tables) {
            if ((declaredCounts[name] as? JsonPrimitive)?.content?.toIntOrNull() != rows.size) {
                rejectBackup(BackupProblemReason.Structure, name, "count")
            }
        }

        BackupValidator.validate(tables)

        val listedMissing = missing.toSet()
        for (row in tables.getValue("attachment")) {
            val fileName = row.getValue("file_name").stringOrNull().orEmpty()
            if (fileName !in entries.attachments && fileName !in listedMissing) {
                rejectBackup(BackupProblemReason.AttachmentFile, "attachment", fileName)
            }
        }

        val info = BackupInfo(appVersion, exportedAt, includeRides, tables.mapValues { it.value.size }, missing)
        return BackupContent(info, tables)
    }

    private fun readEntries(zip: ZipInputStream, onAttachment: ((String, InputStream) -> Unit)?): Entries {
        var data: ByteArray? = null
        var manifest: ByteArray? = null
        val attachments = HashSet<String>()
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name
            when {
                name == DATA -> {
                    if (data != null) rejectBackup(BackupProblemReason.DuplicateKey, name)
                    data = zip.readLimited(name)
                }
                name == MANIFEST -> {
                    if (manifest != null) rejectBackup(BackupProblemReason.DuplicateKey, name)
                    manifest = zip.readLimited(name)
                }
                name.startsWith(ATTACHMENTS) -> {
                    val fileName = name.removePrefix(ATTACHMENTS)
                    // No separators and no "..": nothing can be written outside the attachments folder.
                    if (!AttachmentValidator.isValidFileName(fileName)) {
                        rejectBackup(BackupProblemReason.AttachmentFile, name)
                    }
                    attachments += fileName
                    onAttachment?.invoke(fileName, zip)
                    // Read to the end so that a damaged file is found now.
                    zip.drain()
                }
            }
            zip.closeEntry()
        }
        return Entries(data, manifest, attachments)
    }

    private fun InputStream.readLimited(name: String): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            if (output.size() + read > MAX_JSON_BYTES) rejectBackup(BackupProblemReason.Structure, name, "too large")
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun InputStream.drain() {
        val buffer = ByteArray(BUFFER_SIZE)
        while (read(buffer) >= 0) Unit
    }

    private fun parseObject(bytes: ByteArray, name: String): JsonObject {
        val element = try {
            Json.parseToJsonElement(bytes.decodeToString())
        } catch (_: IllegalArgumentException) {
            // SerializationException included.
            rejectBackup(BackupProblemReason.Structure, name)
        }
        return element as? JsonObject ?: rejectBackup(BackupProblemReason.Structure, name)
    }

    private fun structure(field: String): Nothing =
        rejectBackup(BackupProblemReason.Structure, MANIFEST, field)

    private fun JsonElement.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.string(field: String): String = this[field]?.stringOrNull() ?: structure(field)

    private fun JsonObject.int(field: String): Int =
        (this[field] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull() ?: structure(field)

    private companion object {
        const val DATA = "data.json"
        const val MANIFEST = "manifest.json"
        const val ATTACHMENTS = "attachments/"
        const val BUFFER_SIZE = 64 * 1024

        /** Guard against a file built to fill the memory. */
        const val MAX_JSON_BYTES = 128 * 1024 * 1024

        val BASE_TABLES = listOf(
            "motorcycle", "odometer_reading", "maintenance", "maintenance_due", "maintenance_history",
            "folder", "work", "work_attribute", "work_checklist_item", "disassembly_section",
            "disassembly_step", "attachment", "app_setting",
        )
        val RIDE_TABLES = listOf("ride_folder", "favorite_route", "ride", "ride_point")
    }
}

package it.marcocalbucci.pitlane.data.backup

import it.marcocalbucci.pitlane.data.db.IsoTimestamps
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.domain.model.BackupExportSummary
import it.marcocalbucci.pitlane.domain.repository.BackupExporter
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.OutputStream
import java.time.Instant
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * ZIP backup v1: `data.json`, `attachments/<file_name>` and, last, `manifest.json`, so that an
 * interrupted export never has a manifest.
 */
class ZipBackupExporter(
    private val database: PitlaneDatabase,
    private val fileStore: AttachmentFileStore,
    private val now: () -> Instant = Instant::now,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : BackupExporter {

    override suspend fun export(output: OutputStream, appVersion: String): BackupExportSummary =
        withContext(ioContext) {
            output.use { stream ->
                val (includeRides, tables) = database.transactionWithResult {
                    // Riga assente = valore predefinito: percorsi inclusi.
                    val include = database.appSettingQueries.selectValue(INCLUDE_RIDES_KEY).executeAsOneOrNull() != "0"
                    include to database.readBackupTables(include)
                }
                val counts = tables.mapValues { it.value.size }
                val fileNames = tables.getValue("attachment").map { it.fileName() }
                val missing = mutableListOf<String>()

                ZipOutputStream(stream).use { zip ->
                    zip.writeJson("data.json", JsonObject(tables))

                    // Foto e video sono gia' compressi.
                    zip.setLevel(Deflater.NO_COMPRESSION)
                    for (fileName in fileNames) {
                        ensureActive()
                        val source = try {
                            fileStore.fileOf(fileName)?.let { FileInputStream(it) }
                        } catch (_: FileNotFoundException) {
                            null
                        }
                        if (source == null) {
                            missing += fileName
                            continue
                        }
                        source.use { input ->
                            zip.putNextEntry(ZipEntry("attachments/$fileName"))
                            input.copyTo(zip)
                            zip.closeEntry()
                        }
                    }

                    zip.setLevel(Deflater.DEFAULT_COMPRESSION)
                    zip.writeJson(
                        "manifest.json",
                        manifestJson(appVersion, IsoTimestamps.format(now()), includeRides, counts, missing),
                    )
                }
                BackupExportSummary(counts, missing, includeRides)
            }
        }

    private fun JsonElement.fileName(): String = jsonObject.getValue("file_name").jsonPrimitive.content

    private fun ZipOutputStream.writeJson(name: String, json: JsonElement) {
        putNextEntry(ZipEntry(name))
        write(json.toString().toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private companion object {
        const val INCLUDE_RIDES_KEY = "backup.include_rides"
    }
}

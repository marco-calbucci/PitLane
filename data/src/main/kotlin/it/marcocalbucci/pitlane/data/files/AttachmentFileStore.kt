package it.marcocalbucci.pitlane.data.files

import it.marcocalbucci.pitlane.domain.rules.AttachmentValidator
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Outcome of [AttachmentFileStore.deleteIfPresent]. */
enum class FileDeletion {
    Deleted,

    /** There was no such file: nothing left to delete. */
    Absent,

    /** The file may still be on disk (I/O error), or the name is not one of this store. */
    Failed,
}

/**
 * Files of the attachments, flat in [directory] (`filesDir/attachments/<uuid>.<ext>` in the app).
 * The directory is a parameter so the tests run on the PC without Android.
 *
 * A file never appears under its final name unless it is complete, and never stays on disk if the
 * metadata could not be recorded. Logical deletion of an attachment does not touch its file: only
 * the purge deletes it, before the database row.
 */
class AttachmentFileStore(
    private val directory: File,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    /**
     * Writes [source] to a temporary file in [directory], renames it to [fileName] and then calls
     * [record], which must insert the metadata and tell whether it was recorded. [source] is always closed.
     *
     * Returns `true` if the file is stored and recorded. Returns `false`, leaving nothing on disk,
     * if [fileName] is not valid (see `AttachmentValidator.isValidFileName`), a file with that name
     * already exists, or [record] returned `false` (refused metadata, owner no longer live). If
     * writing, renaming or [record] throws, the temporary or renamed file is deleted and the
     * exception is rethrown.
     */
    suspend fun store(fileName: String, source: InputStream, record: suspend () -> Boolean): Boolean =
        withContext(ioContext) {
            source.use { input ->
                if (!AttachmentValidator.isValidFileName(fileName)) return@withContext false
                directory.mkdirs()
                val target = File(directory, fileName)
                if (target.exists()) return@withContext false

                val temp = File.createTempFile("upload-", ".tmp", directory)
                try {
                    temp.outputStream().use { output -> input.copyTo(output) }
                    if (!temp.renameTo(target)) throw IOException("Cannot rename ${temp.name} to $fileName")
                } catch (error: Throwable) {
                    temp.delete()
                    throw error
                }

                val recorded = try {
                    ensureActive()
                    // Una volta avviato record() la riga puo' essere committata: non si annulla a meta'.
                    withContext(NonCancellable) { record() }
                } catch (error: Throwable) {
                    target.delete()
                    throw error
                }
                if (!recorded) {
                    target.delete()
                    return@withContext false
                }
                // Il file e la riga sono coerenti: l'annullamento arrivato durante record() si rilancia qui,
                // senza cancellare il file.
                ensureActive()
                true
            }
        }

    /**
     * A folder where an import puts the files before the database is written. The leftovers of an
     * interrupted import are removed: one import at a time.
     */
    fun newImportStaging(): ImportStaging {
        directory.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith(STAGING_PREFIX) }
            .forEach { it.deleteRecursively() }
        return ImportStaging(File(directory, STAGING_PREFIX + UUID.randomUUID()))
    }

    inner class ImportStaging internal constructor(private val folder: File) {
        fun write(fileName: String, source: InputStream) {
            if (!AttachmentValidator.isValidFileName(fileName)) return
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create ${folder.name}")
            // The source is not closed: it is the whole ZIP.
            File(folder, fileName).outputStream().use { output -> source.copyTo(output) }
        }

        /** Puts a staged file in place; one already there is kept. False if the file is nowhere. */
        fun moveIn(fileName: String): Boolean {
            val target = fileOf(fileName) ?: return false
            if (target.isFile) return true
            val staged = File(folder, fileName)
            return staged.isFile && staged.renameTo(target)
        }

        fun discard() {
            folder.deleteRecursively()
        }
    }

    /**
     * Where the attachment [fileName] lives, for reading it; null if the name is not one of this
     * store. The file is not checked for existence.
     */
    fun fileOf(fileName: String): File? =
        if (AttachmentValidator.isValidFileName(fileName)) File(directory, fileName) else null

    /** Deletes a file. False if the name is not valid or there is no such file. */
    suspend fun delete(fileName: String): Boolean = withContext(ioContext) {
        AttachmentValidator.isValidFileName(fileName) && File(directory, fileName).delete()
    }

    /**
     * Deletes a file for the purge, telling a file that is gone ([FileDeletion.Deleted] or
     * [FileDeletion.Absent]) from one that could not be deleted. An invalid name is
     * [FileDeletion.Failed] and nothing outside [directory] is touched.
     */
    suspend fun deleteIfPresent(fileName: String): FileDeletion = withContext(ioContext) {
        if (!AttachmentValidator.isValidFileName(fileName)) return@withContext FileDeletion.Failed
        try {
            if (Files.deleteIfExists(File(directory, fileName).toPath())) {
                FileDeletion.Deleted
            } else {
                FileDeletion.Absent
            }
        } catch (_: IOException) {
            FileDeletion.Failed
        }
    }

    /**
     * Deletes the orphans older than [minAge] with respect to [now]: the files whose name is not in
     * [knownFileNames], temporary `upload-*.tmp` of interrupted writes included (they never have a
     * row). The age protects a [store] still in progress. Folders are ignored. Returns how many
     * files were deleted; one that cannot be deleted is left for the next run.
     */
    suspend fun deleteOrphans(
        knownFileNames: Set<String>,
        now: Instant,
        minAge: Duration = Duration.ofHours(ORPHAN_MIN_AGE_HOURS),
    ): Int = withContext(ioContext) {
        val limit = now.minus(minAge).toEpochMilli()
        directory.listFiles().orEmpty().count { file ->
            val modified = file.lastModified()
            // lastModified() is 0 when it cannot be read: such a file is kept.
            file.isFile && file.name !in knownFileNames && modified > 0L && modified < limit && file.delete()
        }
    }

    private companion object {
        const val ORPHAN_MIN_AGE_HOURS = 24L
        const val STAGING_PREFIX = "import-staging-"
    }
}

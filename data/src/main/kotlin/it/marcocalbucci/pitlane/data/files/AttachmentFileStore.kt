package it.marcocalbucci.pitlane.data.files

import it.marcocalbucci.pitlane.domain.rules.AttachmentValidator
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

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

    /** Deletes the file of the purge. False if the name is not valid or there is no such file. */
    suspend fun delete(fileName: String): Boolean = withContext(ioContext) {
        AttachmentValidator.isValidFileName(fileName) && File(directory, fileName).delete()
    }
}

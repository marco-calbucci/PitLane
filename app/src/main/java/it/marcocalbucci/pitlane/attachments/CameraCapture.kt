package it.marcocalbucci.pitlane.attachments

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Temporary files for the system camera, in `cache/camera`, shared through the [FileProvider]
 * declared in the manifest. The app has no camera permission: the camera app takes the photo.
 */
class CameraCapture(
    context: Context,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    /** [uri] goes to the camera app, [file] to [AttachmentImporter.importCaptured]. */
    class Capture(val file: File, val uri: Uri)

    private val appContext: Context = context.applicationContext

    /** Removes the old temporary files and creates an empty one for a new shot. */
    suspend fun prepare(): Capture = withContext(ioContext) {
        val directory = File(appContext.cacheDir, DIRECTORY)
        directory.mkdirs()
        val now = System.currentTimeMillis()
        directory.listFiles().orEmpty()
            .filter { it.isFile && AttachmentImportRules.isStaleCapture(it.lastModified(), now) }
            .forEach { it.delete() }

        val file = File(directory, "capture-${UUID.randomUUID()}.jpg")
        file.createNewFile()
        Capture(file, FileProvider.getUriForFile(appContext, appContext.packageName + AUTHORITY_SUFFIX, file))
    }

    private companion object {
        /** Same names as in `res/xml/camera_paths.xml` and in the manifest. */
        const val DIRECTORY = "camera"
        const val AUTHORITY_SUFFIX = ".camera"
    }
}

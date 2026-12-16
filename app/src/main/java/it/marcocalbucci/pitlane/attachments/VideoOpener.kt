package it.marcocalbucci.pitlane.attachments

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of [VideoOpener.open]. */
enum class VideoOpenResult { Opened, Missing, NoApp, Failed }

/** Opens a stored video with an app of the system, which may only read it. */
class VideoOpener(
    context: Context,
    private val files: AttachmentFileStore,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val appContext: Context = context.applicationContext

    suspend fun open(fileName: String, mimeType: String): VideoOpenResult = try {
        val uri = withContext(ioContext) {
            files.fileOf(fileName)
                ?.takeIf { it.isFile }
                ?.let { FileProvider.getUriForFile(appContext, "${appContext.packageName}.attachments", it) }
        }
        if (uri == null) {
            VideoOpenResult.Missing
        } else {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType)
                // NEW_TASK: the activity is started from the application context.
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            VideoOpenResult.Opened
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: ActivityNotFoundException) {
        VideoOpenResult.NoApp
    } catch (_: RuntimeException) {
        VideoOpenResult.Failed
    }
}

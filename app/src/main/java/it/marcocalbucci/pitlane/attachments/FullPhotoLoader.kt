package it.marcocalbucci.pitlane.attachments

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the full screen viewer can show. */
sealed interface FullPhoto {
    data class Ready(val bitmap: Bitmap) : FullPhoto

    /** The file is not on disk. */
    data object Missing : FullPhoto

    /** The file is there but it cannot be decoded. */
    data object Unreadable : FullPhoto
}

/**
 * A stored photo at full size, with no cache: it lives as long as the screen that shows it. The
 * stored photos are already upright: no EXIF to apply.
 */
class FullPhotoLoader(
    private val files: AttachmentFileStore,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    suspend fun load(fileName: String): FullPhoto = withContext(ioContext) {
        val file = files.fileOf(fileName)
        if (file == null || !file.isFile) FullPhoto.Missing else decode(file)
    }

    private fun decode(file: File): FullPhoto = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = AttachmentFormat.sampleSize(bounds.outWidth, bounds.outHeight, DEFENSIVE_SIDE_PX)
        }
        BitmapFactory.decodeFile(file.path, options)
            ?.let { FullPhoto.Ready(it) }
            ?: FullPhoto.Unreadable
    } catch (_: IOException) {
        FullPhoto.Unreadable
    } catch (_: OutOfMemoryError) {
        FullPhoto.Unreadable
    } catch (_: RuntimeException) {
        // BitmapFactory signals a bad file with unchecked exceptions.
        FullPhoto.Unreadable
    }

    private companion object {
        const val DEFENSIVE_SIDE_PX = 2560
    }
}

package it.marcocalbucci.pitlane.attachments

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** What a tile of an attachment can show. */
sealed interface Thumbnail {
    data class Ready(val bitmap: Bitmap) : Thumbnail

    /** The file is not on disk. */
    data object Missing : Thumbnail

    /** The file is there but no picture can be taken from it. */
    data object Unreadable : Thumbnail
}

/**
 * Small pictures of the stored attachments, kept in memory only. At most [MAX_DECODES] files are
 * decoded at the same time. The bitmaps are shared with the cache: never recycle them.
 */
class ThumbnailLoader(
    private val files: AttachmentFileStore,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val cache = object : LruCache<String, Bitmap>(cacheSizeKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount / 1024
    }
    private val permits = Semaphore(MAX_DECODES)

    /** [sizePx] is the wanted short side. */
    suspend fun load(fileName: String, kind: AttachmentKind, sizePx: Int): Thumbnail {
        val key = "$fileName@$sizePx"
        cache.get(key)?.let { return Thumbnail.Ready(it) }
        return permits.withPermit {
            withContext(ioContext) {
                val file = files.fileOf(fileName)
                if (file == null || !file.isFile) {
                    Thumbnail.Missing
                } else {
                    val bitmap = cache.get(key) ?: decode(file, kind, sizePx)?.also { cache.put(key, it) }
                    if (bitmap == null) Thumbnail.Unreadable else Thumbnail.Ready(bitmap)
                }
            }
        }
    }

    /** Null if the file cannot be decoded. */
    private fun decode(file: File, kind: AttachmentKind, sizePx: Int): Bitmap? = try {
        when (kind) {
            AttachmentKind.Photo -> decodePhoto(file, sizePx)
            AttachmentKind.Video -> decodeVideo(file, sizePx)
        }
    } catch (_: IOException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: RuntimeException) {
        // BitmapFactory and MediaMetadataRetriever signal a bad file with unchecked exceptions.
        null
    }

    /** The stored photos are already upright: no EXIF to apply. */
    private fun decodePhoto(file: File, sizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = AttachmentFormat.sampleSize(bounds.outWidth, bounds.outHeight, sizePx)
        }
        return BitmapFactory.decodeFile(file.path, options)
    }

    private fun decodeVideo(file: File, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                // The frame is fitted in the box keeping its ratio: twice the side covers up to 2:1.
                retriever.getScaledFrameAtTime(
                    ANY_TIME,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    sizePx * 2,
                    sizePx * 2,
                )
            } else {
                retriever.getFrameAtTime(ANY_TIME, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { scaleDown(it, sizePx) }
            }
        } finally {
            retriever.release()
        }
    }

    private fun scaleDown(frame: Bitmap, sizePx: Int): Bitmap {
        val shortSide = minOf(frame.width, frame.height)
        if (shortSide <= sizePx) return frame
        val ratio = sizePx.toFloat() / shortSide
        val scaled = Bitmap.createScaledBitmap(
            frame,
            (frame.width * ratio).roundToInt().coerceAtLeast(1),
            (frame.height * ratio).roundToInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== frame) frame.recycle()
        return scaled
    }

    private companion object {
        const val MAX_DECODES = 3

        /** A negative time lets the retriever choose a representative frame. */
        const val ANY_TIME = -1L

        /** One eighth of the heap of the app. */
        fun cacheSizeKb(): Int = (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()
    }
}

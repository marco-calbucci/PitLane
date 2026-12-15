package it.marcocalbucci.pitlane.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads size, rotation and duration of a video with `MediaMetadataRetriever` and hands the raw values
 * to [VideoMetadata]. If anything fails the result is [VideoInfo.Empty]: a video whose metadata
 * cannot be read is still saved.
 */
class VideoMetadataReader(
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    suspend fun read(context: Context, uri: Uri): VideoInfo = withContext(ioContext) {
        readFrom { it.setDataSource(context, uri) }
    }

    suspend fun read(file: File): VideoInfo = withContext(ioContext) {
        readFrom { it.setDataSource(file.absolutePath) }
    }

    private fun readFrom(setSource: (MediaMetadataRetriever) -> Unit): VideoInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            setSource(retriever)
            VideoMetadata.of(
                rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull(),
                rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull(),
                rotationDegrees = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull(),
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
            )
        } catch (_: RuntimeException) {
            // setDataSource and extractMetadata signal an unreadable file with unchecked exceptions.
            VideoInfo.Empty
        } finally {
            try {
                retriever.release()
            } catch (_: RuntimeException) {
                // Nothing left to do: the result is already decided.
            }
        }
    }
}

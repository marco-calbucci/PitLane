package it.marcocalbucci.pitlane.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of [PhotoProcessor.process]. */
sealed interface PhotoResult {
    /** A JPEG, upright, at most [PhotoGeometry.MAX_LONG_SIDE] on the long side, without EXIF or GPS data. */
    class Ready(val bytes: ByteArray, val width: Int, val height: Int) : PhotoResult

    /** The source is not a photo the device can decode, or it is too big for the memory available. */
    data object Unreadable : PhotoResult
}

/**
 * Turns a photo picked by the user into the file the app stores: it is read with the EXIF
 * orientation applied, reduced to [PhotoGeometry.MAX_LONG_SIDE] if bigger (never enlarged), drawn on
 * white if it has transparency and encoded as JPEG quality [JPEG_QUALITY]. Nothing of the original
 * metadata (EXIF, GPS) is copied: the output is a new bitmap.
 *
 * [open] must return a new stream at every call (the source is read three times: size, orientation,
 * pixels); the stream is always closed here. A null stream is [PhotoResult.Unreadable].
 * The geometry lives in [PhotoGeometry], which is tested on the PC.
 */
class PhotoProcessor(
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    suspend fun process(open: () -> InputStream?): PhotoResult = withContext(ioContext) {
        try {
            decode(open)
        } catch (_: IOException) {
            PhotoResult.Unreadable
        } catch (_: OutOfMemoryError) {
            PhotoResult.Unreadable
        } catch (_: RuntimeException) {
            // BitmapFactory and Bitmap signal a corrupt or unsupported image with unchecked exceptions.
            PhotoResult.Unreadable
        }
    }

    private fun decode(open: () -> InputStream?): PhotoResult {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open() ?: return PhotoResult.Unreadable).use { BitmapFactory.decodeStream(it, null, bounds) }

        val orientation = (open() ?: return PhotoResult.Unreadable).use { stream ->
            try {
                ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: IOException) {
                ExifInterface.ORIENTATION_NORMAL
            }
        }

        val plan = PhotoGeometry.plan(bounds.outWidth, bounds.outHeight, orientation) ?: return PhotoResult.Unreadable

        val options = BitmapFactory.Options().apply { inSampleSize = plan.inSampleSize }
        val decoded = (open() ?: return PhotoResult.Unreadable).use { BitmapFactory.decodeStream(it, null, options) }
            ?: return PhotoResult.Unreadable

        var upright: Bitmap? = null
        var flat: Bitmap? = null
        try {
            upright = orient(decoded, plan)
            flat = if (upright.hasAlpha()) onWhite(upright) else upright
            val output = ByteArrayOutputStream()
            if (!flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) return PhotoResult.Unreadable
            return PhotoResult.Ready(output.toByteArray(), flat.width, flat.height)
        } finally {
            // The same instance can come back from a step that had nothing to do: recycle each once.
            val all = listOfNotNull(decoded, upright, flat).distinct()
            all.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /** Rotation, mirror and scale in one pass; the scale brings the decoded size to the planned one. */
    private fun orient(decoded: Bitmap, plan: PhotoGeometry.Plan): Bitmap {
        val orientedWidth = if (plan.swapsAxes) decoded.height else decoded.width
        val orientedHeight = if (plan.swapsAxes) decoded.width else decoded.height
        val matrix = Matrix().apply {
            postRotate(plan.rotationDegrees.toFloat())
            if (plan.mirrorHorizontal) postScale(-1f, 1f)
            postScale(plan.targetWidth.toFloat() / orientedWidth, plan.targetHeight.toFloat() / orientedHeight)
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    private fun onWhite(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, null)
        }
        return result
    }

    companion object {
        const val JPEG_QUALITY: Int = 85
    }
}

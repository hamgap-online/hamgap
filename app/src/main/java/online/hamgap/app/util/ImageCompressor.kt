package online.hamgap.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream

/** A compressed JPEG plus its final pixel size, so the UI can reserve the right space. */
class CompressedImage(val bytes: ByteArray, val width: Int, val height: Int)

/**
 * Shrinks a picked photo before upload: honours the EXIF rotation (camera photos are often
 * stored sideways), caps the longest side and lowers the JPEG quality until it fits.
 */
object ImageCompressor {

    fun compress(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1280,
        maxBytes: Int = 220 * 1024
    ): CompressedImage? {
        val decoded = decode(context, uri, maxDimension) ?: return null
        var bitmap = scaleDown(rotate(decoded, orientation(context, uri)), maxDimension)
        var quality = 78
        var bytes = toJpeg(bitmap, quality)
        while (bytes.size > maxBytes && quality > 40) {
            quality -= 12
            bytes = toJpeg(bitmap, quality)
        }
        while (bytes.size > maxBytes && bitmap.width > 480) {
            bitmap = Bitmap.createScaledBitmap(
                bitmap,
                bitmap.width * 3 / 4,
                bitmap.height * 3 / 4,
                true
            )
            bytes = toJpeg(bitmap, 60)
        }
        return CompressedImage(bytes, bitmap.width, bitmap.height)
    }

    private fun decode(context: Context, uri: Uri, maxDimension: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDimension * 2) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }.getOrNull()

    private fun orientation(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun rotate(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleDown(bitmap: Bitmap, max: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= max) return bitmap
        val ratio = max.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun toJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }
}

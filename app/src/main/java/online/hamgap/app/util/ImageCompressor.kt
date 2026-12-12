package online.hamgap.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream

/**
 * Squeezes a picked photo down to a size that fits comfortably in a Firestore document.
 * Firestore allows 1 MiB per document, so the target is well under that.
 */
object ImageCompressor {
    private const val MAX_DIMENSION = 1280
    private const val MAX_BYTES = 220 * 1024

    fun compress(context: Context, uri: Uri): ByteArray? {
        val bitmap = decode(context, uri) ?: return null
        var scaled = scaleDown(bitmap, MAX_DIMENSION)
        var quality = 75
        var bytes = toJpeg(scaled, quality)
        while (bytes.size > MAX_BYTES && quality > 35) {
            quality -= 15
            bytes = toJpeg(scaled, quality)
        }
        while (bytes.size > MAX_BYTES && scaled.width > 480) {
            val nextWidth = scaled.width * 3 / 4
            val nextHeight = scaled.height * 3 / 4
            scaled = Bitmap.createScaledBitmap(scaled, nextWidth, nextHeight, true)
            bytes = toJpeg(scaled, 60)
        }
        return bytes
    }

    private fun decode(context: Context, uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > MAX_DIMENSION * 2) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }.getOrNull()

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

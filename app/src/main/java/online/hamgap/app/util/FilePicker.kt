package online.hamgap.app.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.util.Locale

/** A file the user picked: real name, real type and its bytes. */
class PickedFile(val name: String, val mime: String, val bytes: ByteArray)

/** What the picker knows before the bytes are read, enough to show a preview card. */
class FileMeta(val name: String, val mime: String, val size: Long)

/**
 * Reads any file the system picker hands over. The bridge sends the bytes through Apps Script,
 * so there is a hard cap: a bigger file would time out and fail halfway.
 */
object FilePicker {

    /** The Apps Script bridge caps the base64 body at 8 MB, so ~6 MB is the real ceiling. */
    const val MAX_BYTES = 6L * 1024 * 1024

    const val TOO_LARGE = "فایل بزرگ‌تر از ۶ مگابایت است"
    const val READ_FAILED = "فایل خوانده نشد، یکی دیگر انتخاب کن"

    /** Name, type and size without touching the bytes, for the preview before sending. */
    fun describe(context: Context, uri: Uri): FileMeta {
        val resolver = context.contentResolver
        var name = ""
        var size = -1L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) name = cursor.getString(nameIndex).orEmpty()
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }
        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: "application/octet-stream"
        return FileMeta(
            name = name.ifBlank { "file-" + System.currentTimeMillis() },
            mime = mime,
            size = size.coerceAtLeast(0L)
        )
    }

    fun read(context: Context, uri: Uri): Result<PickedFile> = runCatching {
        val resolver = context.contentResolver
        val meta = describe(context, uri)
        val name = meta.name
        val size = meta.size
        if (size > MAX_BYTES) error(TOO_LARGE)

        val bytes = resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                buffer.write(chunk, 0, read)
                if (buffer.size() > MAX_BYTES) error(TOO_LARGE)
            }
            buffer.toByteArray()
        } ?: error(READ_FAILED)

        if (bytes.isEmpty()) error(READ_FAILED)
        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: "application/octet-stream"
        PickedFile(
            name = name.ifBlank { "file-" + System.currentTimeMillis() },
            mime = mime,
            bytes = bytes
        )
    }
}

/** "۸۴۲ کیلوبایت" / "۲٫۴ مگابایت" for the file card. */
fun Long.fileSizeLabel(): String {
    val kb = this / 1024.0
    val text = when {
        this >= 1024L * 1024L -> String.format(Locale.US, "%.1f", kb / 1024.0) + " مگابایت"
        this >= 1024L -> String.format(Locale.US, "%.0f", kb) + " کیلوبایت"
        else -> "$this بایت"
    }
    return text.replace('.', '٫').toPersianDigits()
}

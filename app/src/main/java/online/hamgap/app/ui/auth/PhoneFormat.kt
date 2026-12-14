package online.hamgap.app.ui.auth

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** طول کدی که واتساپ می‌فرستد. */
const val OTP_LENGTH = 6

/** رقم‌ها را سه‌تا‌سه‌تا جدا می‌کند: 745872028 به 745 872 028. */
fun groupDigits(digits: String): String = digits.chunked(3).joinToString(" ")

/**
 * فقط نمایش را فاصله‌دار می‌کند و مقدار واقعی فیلد همان رقم‌های خالص می‌ماند، پس چیزی که
 * به سرور می‌رود هیچ فاصله‌ای ندارد. نگاشت جای مکان‌نما را درست نگه می‌دارد.
 */
object PhoneGroupTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val spaced = groupDigits(raw)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val o = offset.coerceIn(0, raw.length)
                return (o + (o - 1).coerceAtLeast(0) / 3).coerceAtMost(spaced.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val t = offset.coerceIn(0, spaced.length)
                return (t - t / 4).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(spaced), mapping)
    }
}

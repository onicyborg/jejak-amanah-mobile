package id.jejakamanah.core.format

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Tampilkan angka rupiah dengan titik ribuan saat diketik (1250000 → 1.250.000); nilai yang disimpan tetap angka polos. */
object ThousandsTransformation : VisualTransformation {
    fun format(digits: String): String = digits.reversed().chunked(3).joinToString(".").reversed()

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = format(raw)
        val map = object : OffsetMapping {
            // Jumlah titik sebelum kursor = titik total dikurangi titik di kanan kursor.
            override fun originalToTransformed(offset: Int): Int {
                if (raw.isEmpty()) return 0
                val dotsBefore = (raw.length - 1) / 3 - (raw.length - offset) / 3
                return offset + dotsBefore.coerceAtLeast(0)
            }

            override fun transformedToOriginal(offset: Int): Int =
                (offset - out.take(offset).count { it == '.' }).coerceIn(0, raw.length)
        }
        return TransformedText(AnnotatedString(out), map)
    }
}

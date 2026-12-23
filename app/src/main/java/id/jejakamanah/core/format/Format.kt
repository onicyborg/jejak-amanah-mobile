package id.jejakamanah.core.format

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

// Rupiah dan tanggal WIB (brand §7, SRS C-09). Selalu Asia/Jakarta, bukan zona waktu HP.
private val WIB: ZoneId = ZoneId.of("Asia/Jakarta")
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

/** 4250000 → "Rp 4.250.000" */
fun formatRupiah(amount: Long): String {
    val nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))
    val text = nf.format(kotlin.math.abs(amount))
    return if (amount < 0) "-Rp $text" else "Rp $text"
}

/** "16 Des 2026" */
fun formatDate(instant: Instant): String {
    val d = instant.atZone(WIB)
    return "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]} ${d.year}"
}

/** "16 Des 2026, 14.30 WIB" */
fun formatDateTime(instant: Instant): String {
    val d = instant.atZone(WIB)
    return "%s, %02d.%02d WIB".format(formatDate(instant), d.hour, d.minute)
}

/** Bandingkan versi "1.2.10" vs "1.2.9" per angka (untuk cek pembaruan APK, D6). */
fun compareVersions(a: String, b: String): Int {
    val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
    val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
        if (c != 0) return c
    }
    return 0
}

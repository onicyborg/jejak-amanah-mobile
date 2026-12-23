package id.jejakamanah.core.format

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun rupiahPakaiTitikTanpaDesimal() {
        assertEquals("Rp 4.250.000", formatRupiah(4_250_000))
        assertEquals("Rp 0", formatRupiah(0))
        assertEquals("-Rp 75.000", formatRupiah(-75_000))
    }

    @Test
    fun tanggalSelaluWib() {
        // 17:30 UTC = 00:30 WIB hari berikutnya
        assertEquals("16 Des 2026", formatDate(Instant.parse("2026-12-15T17:30:00Z")))
        assertEquals("16 Des 2026, 14.30 WIB", formatDateTime(Instant.parse("2026-12-16T07:30:00Z")))
    }

    @Test
    fun watermarkIkutZonaTempatFoto() {
        val at = Instant.parse("2026-12-23T16:59:00Z")
        assertEquals("23 Des 2026, 23.59 WIB", formatDateTimeIn(at, java.time.ZoneId.of("Asia/Jakarta")))
        assertEquals("24 Des 2026, 00.59 WITA", formatDateTimeIn(at, java.time.ZoneId.of("Asia/Makassar")))
        assertEquals("24 Des 2026, 01.59 WIT", formatDateTimeIn(at, java.time.ZoneId.of("Asia/Jayapura")))
        assertEquals("UTC+5:30", zoneLabel(java.time.ZoneId.of("Asia/Kolkata"), at))
    }
}

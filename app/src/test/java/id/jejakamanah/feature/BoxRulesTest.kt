package id.jejakamanah.feature

import id.jejakamanah.core.util.uuid7
import id.jejakamanah.feature.qr.parseBoxQr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxRulesTest {
    private val id = "0193f5a2-7c1e-7abc-8def-0123456789ab"

    @Test fun `QR stiker kotak dibaca (FR-BOX-014)`() {
        assertEquals(id, parseBoxQr("JA:BOX:$id"))
        assertEquals(id, parseBoxQr("  JA:BOX:${id.uppercase()}\n"))
    }

    @Test fun `QR lain ditolak`() {
        assertNull(parseBoxQr("https://example.com/$id"))
        assertNull(parseBoxQr("JA:TRIP:$id"))
        assertNull(parseBoxQr("JA:BOX:bukan-uuid"))
        assertNull(parseBoxQr("xJA:BOX:$id"))
    }

    @Test fun `uuid7 berformat v7 dan urut waktu`() {
        val a = uuid7(1_700_000_000_000)
        val b = uuid7(1_700_000_000_001)
        assertTrue(Regex("^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$").matches(a))
        assertTrue(a < b)
        assertTrue((1..200).map { uuid7() }.toSet().size == 200)
    }
}

package id.jejakamanah.feature

import id.jejakamanah.feature.cash.CountingUi
import id.jejakamanah.feature.notification.routeFor
import id.jejakamanah.feature.trip.distanceM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripLogicTest {
    @Test fun `tautan notifikasi diarahkan ke layar yang benar`() {
        assertEquals("witness/abc", routeFor("jejakamanah://countings/abc"))
        assertEquals("trip/t1/confirm", routeFor("jejakamanah://trips/t1"))
        assertEquals("cash", routeFor("jejakamanah://cash/transfers/e1"))
        assertNull(routeFor("jejakamanah://unknown"))
        assertNull(routeFor(null))
    }

    @Test fun `jarak haversine kira-kira benar`() {
        // ±111 m per 0,001 derajat lintang
        val d = distanceM(-0.5, 117.1, -0.501, 117.1)
        assertTrue(d in 105.0..117.0)
    }

    @Test fun `total rincian pecahan dihitung dari lembar dan uang logam (FR-CNT-003)`() {
        val ui = CountingUi(amount = "1.250.000", sheets = mapOf(100_000L to "12", 50_000L to "1"), coins = "0")
        assertEquals(1_250_000L, ui.amountValue)
        assertEquals(1_250_000L, ui.denominationTotal)
    }
}

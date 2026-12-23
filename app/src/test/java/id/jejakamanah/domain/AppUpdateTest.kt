package id.jejakamanah.domain

import id.jejakamanah.domain.model.AppVersionInfo
import id.jejakamanah.domain.model.UpdateStatus
import id.jejakamanah.domain.model.statusFor
import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdateTest {
    private val info = AppVersionInfo(minVersion = "1.2.0", latestVersion = "1.10.0", downloadUrl = null)

    @Test
    fun bandingkanPerAngkaBukanTeks() {
        assertEquals(UpdateStatus.UPDATE_AVAILABLE, info.statusFor("1.9.0")) // "1.9" < "1.10"
        assertEquals(UpdateStatus.UP_TO_DATE, info.statusFor("1.10.0"))
    }

    @Test
    fun diBawahMinimumWajibPerbarui() {
        assertEquals(UpdateStatus.UPDATE_REQUIRED, info.statusFor("1.1.9"))
    }
}

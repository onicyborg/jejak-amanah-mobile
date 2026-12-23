package id.jejakamanah.domain.model

import id.jejakamanah.core.format.compareVersions

data class AppVersionInfo(val minVersion: String, val latestVersion: String, val downloadUrl: String?)

enum class UpdateStatus { UP_TO_DATE, UPDATE_AVAILABLE, UPDATE_REQUIRED }

/** Keputusan D6 (APK langsung): di bawah minimum → wajib perbarui; di bawah terbaru → banner. */
fun AppVersionInfo.statusFor(installed: String): UpdateStatus = when {
    compareVersions(installed, minVersion) < 0 -> UpdateStatus.UPDATE_REQUIRED
    compareVersions(installed, latestVersion) < 0 -> UpdateStatus.UPDATE_AVAILABLE
    else -> UpdateStatus.UP_TO_DATE
}

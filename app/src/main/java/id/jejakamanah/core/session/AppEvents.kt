package id.jejakamanah.core.session

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Kejadian global dari lapisan jaringan: sesi habis, atau server menolak versi lama (426, D6). */
@Singleton
class AppEvents @Inject constructor() {
    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired = _sessionExpired.asStateFlow()
    private val _upgradeRequired = MutableStateFlow(false)
    val upgradeRequired = _upgradeRequired.asStateFlow()

    fun sessionExpired() { _sessionExpired.value = true }
    fun resetSessionExpired() { _sessionExpired.value = false }
    fun upgradeRequired() { _upgradeRequired.value = true }
}

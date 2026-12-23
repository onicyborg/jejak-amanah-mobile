package id.jejakamanah.feature.auth

import id.jejakamanah.core.network.ApiException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.data.repository.LoginResult
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.domain.model.Role
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUi(
    val identifier: String = "",
    val password: String = "",
    val challengeId: String? = null,
    val code: String = "",
    val useBackup: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class LoginViewModel @Inject constructor(private val session: SessionRepository) : ViewModel() {
    private val _ui = MutableStateFlow(LoginUi())
    val ui = _ui.asStateFlow()

    fun onIdentifier(v: String) = _ui.update { it.copy(identifier = v, error = null) }
    fun onPassword(v: String) = _ui.update { it.copy(password = v, error = null) }
    fun onCode(v: String) {
        val max = if (_ui.value.useBackup) 11 else 6
        val clean = if (_ui.value.useBackup) v.uppercase().take(max) else v.filter(Char::isDigit).take(max)
        _ui.update { it.copy(code = clean, error = null) }
        if (!_ui.value.useBackup && clean.length == 6) submitCode()
    }
    fun toggleBackup() = _ui.update { it.copy(useBackup = !it.useBackup, code = "", error = null) }
    fun backToPassword() = _ui.update { it.copy(challengeId = null, code = "", error = null) }

    fun submit() {
        val s = _ui.value
        if (s.identifier.isBlank() || s.password.isBlank()) {
            _ui.update { it.copy(error = "Isi nomor HP/username dan kata sandi.") }
            return
        }
        run {
            when (val r = session.login(s.identifier, s.password)) {
                is LoginResult.NeedTotp -> _ui.update { it.copy(challengeId = r.challengeId, password = "") }
                LoginResult.Done -> _ui.update { it.copy(password = "") }
            }
        }
    }

    fun submitCode() {
        val s = _ui.value
        val id = s.challengeId ?: return
        run { session.loginTotp(id, s.code) }
    }

    private fun run(block: suspend () -> Unit) {
        if (_ui.value.loading) return
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                block()
                _ui.update { it.copy(loading = false) }
            } catch (e: Exception) {
                // Tantangan kode keamanan hanya berlaku 5 menit; bila habis, mulai lagi dari kata sandi.
                val expired = _ui.value.challengeId != null && (e as? ApiException)?.code == "UNAUTHENTICATED"
                _ui.update {
                    if (expired) it.copy(loading = false, challengeId = null, code = "", error = "Waktu memasukkan kode keamanan habis. Masukkan kata sandi lagi.")
                    else it.copy(loading = false, error = e.userMessage(), code = "")
                }
            }
        }
    }
}

data class PasswordUi(
    val current: String = "",
    val new: String = "",
    val repeat: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class ChangePasswordViewModel @Inject constructor(private val session: SessionRepository) : ViewModel() {
    private val _ui = MutableStateFlow(PasswordUi())
    val ui = _ui.asStateFlow()

    fun onCurrent(v: String) = _ui.update { it.copy(current = v, error = null) }
    fun onNew(v: String) = _ui.update { it.copy(new = v, error = null) }
    fun onRepeat(v: String) = _ui.update { it.copy(repeat = v, error = null) }

    fun submit() {
        val s = _ui.value
        if (s.new.length < 8 || s.new != s.repeat || s.current.isBlank() || s.loading) return
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                session.changePassword(s.current, s.new)
                _ui.update { PasswordUi(done = true) }
            } catch (e: Exception) {
                _ui.update { it.copy(loading = false, error = e.userMessage()) }
            }
        }
    }
}

@HiltViewModel
class ModeViewModel @Inject constructor(private val session: SessionRepository) : ViewModel() {
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun choose(mode: Role, onDone: () -> Unit = {}) {
        if (_loading.value) return
        _loading.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                session.setMode(mode)
                onDone()
            } catch (e: Exception) {
                _error.value = e.userMessage()
            } finally {
                _loading.value = false
            }
        }
    }
}

package id.jejakamanah.feature.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.data.remote.api.models.TotpSetupDto
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.feature.common.MonoText
import id.jejakamanah.feature.common.TotpField
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TotpSetupUi(
    val loading: Boolean = true,
    val setup: TotpSetupDto? = null,
    val code: String = "",
    val sending: Boolean = false,
    val error: String? = null,
    val backupCodes: List<String>? = null,
)

@HiltViewModel
class TotpSetupViewModel @Inject constructor(private val finance: FinanceRepository, private val session: SessionRepository) : ViewModel() {
    private val _ui = MutableStateFlow(TotpSetupUi())
    val ui = _ui.asStateFlow()
    init { load() }
    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, error = null) }
        runCatching { finance.totpSetup() }
            .onSuccess { s -> _ui.update { it.copy(loading = false, setup = s) } }
            .onFailure { e -> _ui.update { it.copy(loading = false, error = e.userMessage()) } }
    }
    fun onCode(v: String) = _ui.update { it.copy(code = v, error = null) }
    fun activate() = viewModelScope.launch {
        _ui.update { it.copy(sending = true, error = null) }
        runCatching { finance.totpActivate(_ui.value.code) }
            .onSuccess { codes -> _ui.update { it.copy(sending = false, backupCodes = codes) }; runCatching { session.reloadMe() } }
            .onFailure { e -> _ui.update { it.copy(sending = false, error = e.userMessage(), code = "") } }
    }
}

/** M03 Pasang Google Authenticator + kode cadangan (FR-AUTH-014). Layar dikunci dari screenshot. */
@Composable
fun TotpSetupScreen(onDone: () -> Unit, vm: TotpSetupViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    SecureScreen()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar("Kode keamanan", onBack = onDone)
        val s = ui.setup
        val codes = ui.backupCodes
        when {
            codes != null -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Banner("Kode keamanan aktif.", icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800)
                    Text("Kode cadangan", style = MaterialTheme.typography.titleMedium)
                    Text("Tulis di kertas dan simpan di tempat aman. Setiap kode hanya bisa dipakai sekali bila HP hilang atau Google Authenticator terhapus.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                    CardBox { codes.forEach { MonoText(it) } }
                    Banner("Kode ini tidak akan ditampilkan lagi.", icon = Icons.Outlined.WarningAmber)
                }
                BottomActions { PrimaryButton("Sudah saya catat", onDone) }
            }
            ui.loading -> LoadingState()
            s == null -> ErrorState(ui.error ?: "Butuh sinyal untuk langkah ini.", { vm.load() })
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("1. Pasang Google Authenticator dari Play Store bila belum ada.", style = MaterialTheme.typography.bodyLarge)
                    Text("2. Tambahkan akun Jejak Amanah:", style = MaterialTheme.typography.bodyLarge)
                    PrimaryButton("Buka Google Authenticator", { openAuthenticator(ctx, s.otpauthUrl) })
                    Text("Atau pindai kode QR ini dari HP lain, atau ketik kunci di bawah secara manual.", style = MaterialTheme.typography.bodySmall, color = Slate700)
                    val qr = remember(s.qrPngBase64) {
                        runCatching { Base64.decode(s.qrPngBase64.substringAfter(","), Base64.DEFAULT) }.getOrNull()
                            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                    }
                    qr?.let { Image(it, "Kode QR kode keamanan", Modifier.size(200.dp).align(Alignment.CenterHorizontally)) }
                    CardBox {
                        Text("Kunci", style = MaterialTheme.typography.labelLarge)
                        MonoText(s.secret.chunked(4).joinToString(" "))
                        SecondaryButton("Salin kunci", { copy(ctx, s.secret) })
                    }
                    Text("3. Masukkan 6 angka yang muncul di Google Authenticator.", style = MaterialTheme.typography.bodyLarge)
                    TotpField(ui.code, vm::onCode)
                    ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
                }
                BottomActions { PrimaryButton("Aktifkan", vm::activate, loading = ui.sending, enabled = ui.code.length == 6) }
            }
        }
    }
}

private fun openAuthenticator(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.authenticator2"))) } }
}

private fun copy(ctx: Context, text: String) {
    val clip = ClipData.newPlainText("Kunci", text).apply {
        // Android 13+: jangan tampilkan isi kunci di pratinjau papan klip.
        description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}

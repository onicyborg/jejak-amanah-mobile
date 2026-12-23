package id.jejakamanah.feature.auth

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.R
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Green600
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy50
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.domain.model.Role

/** Layar berisi kode keamanan tidak boleh di-screenshot (NFR-SEC-08). */
@Composable
fun SecureScreen() {
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
fun LoginScreen(vm: LoginViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var show by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().background(Color.White).imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Box(Modifier.size(56.dp).background(Navy800, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(56.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Jejak Amanah", style = MaterialTheme.typography.headlineMedium, color = Navy800)
                Text("Setiap amanah sampai tujuan.", style = MaterialTheme.typography.bodyMedium, color = Slate500)
            }
            if (ui.challengeId == null) {
                LabeledField("Nomor HP atau username", ui.identifier, vm::onIdentifier, placeholder = "Mis. 0812 3456 7890 atau fauzi", keyboard = KeyboardType.Email)
                LabeledField("Kata sandi", ui.password, vm::onPassword, helper = "Lupa kata sandi? Hubungi admin.", password = !show, error = ui.error)
                Row(Modifier.clickable { show = !show }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null, tint = Navy800, modifier = Modifier.size(18.dp))
                    Text(if (show) "Sembunyikan kata sandi" else "Tampilkan kata sandi", style = MaterialTheme.typography.bodySmall, color = Navy800)
                }
            } else {
                SecureScreen()
                Text("Kode keamanan", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (ui.useBackup) "Masukkan salah satu kode cadangan yang Anda simpan." else "HP ini baru. Buka Google Authenticator lalu masukkan 6 angka untuk Jejak Amanah.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                LabeledField(
                    if (ui.useBackup) "Kode cadangan" else "6 angka",
                    ui.code, vm::onCode,
                    keyboard = if (ui.useBackup) KeyboardType.Ascii else KeyboardType.NumberPassword,
                )
                TextButton(onClick = vm::toggleBackup) { Text(if (ui.useBackup) "Pakai Google Authenticator" else "Pakai kode cadangan", color = Navy800) }
                TextButton(onClick = vm::backToPassword) { Text("Kembali", color = Slate500) }
            }
            if (ui.challengeId != null) ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
        }
        BottomActions {
            if (ui.challengeId == null) {
                PrimaryButton("Masuk", { focus.clearFocus(); vm.submit() }, loading = ui.loading)
            } else {
                PrimaryButton("Lanjut", vm::submitCode, loading = ui.loading, enabled = ui.code.length >= 6)
            }
        }
    }
}

@Composable
fun ChangePasswordScreen(onLogout: () -> Unit, onBack: (() -> Unit)? = null, firstTime: Boolean = true, vm: ChangePasswordViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    if (ui.done && onBack != null) {
        onBack()
        return
    }
    val longEnough = ui.new.length >= 8
    val same = ui.new.isNotEmpty() && ui.new == ui.repeat
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar("Buat kata sandi baru", onBack = onBack ?: onLogout)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (firstTime) {
                Banner("Ini pertama kali Anda masuk. Ganti kata sandi dari admin dengan kata sandi Anda sendiri.", icon = Icons.Outlined.Lock, bg = Navy100, fg = Navy800)
            }
            LabeledField(if (firstTime) "Kata sandi dari admin" else "Kata sandi sekarang", ui.current, vm::onCurrent, password = true)
            LabeledField("Kata sandi baru", ui.new, vm::onNew, password = true, helper = "Minimal 8 karakter.")
            LabeledField("Ulangi kata sandi baru", ui.repeat, vm::onRepeat, password = true, helper = "Ketik sekali lagi untuk memastikan.")
            Column(
                Modifier.fillMaxWidth().background(Color.White, MaterialTheme.shapes.medium).border(1.dp, Slate200, MaterialTheme.shapes.medium).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Check("Minimal 8 karakter", longEnough)
                Check("Kedua kata sandi sama", same)
            }
            ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
        }
        BottomActions { PrimaryButton("Simpan kata sandi", vm::submit, loading = ui.loading, enabled = longEnough && same && ui.current.isNotBlank()) }
    }
}

@Composable
private fun Check(text: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Outlined.CheckCircle, if (ok) "Terpenuhi" else "Belum", tint = if (ok) Green600 else Slate200, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** M26 "Masuk sebagai": SA memilih mode peran untuk HP ini (FR-AUTH-017). */
@Composable
fun ModeSelectScreen(onLogout: () -> Unit, vm: ModeViewModel = hiltViewModel()) {
    var pick by rememberSaveable { mutableStateOf(Role.FIELD_TEAM) }
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("Masuk sebagai", style = MaterialTheme.typography.headlineMedium, color = Navy800)
            Text("Anda super admin. Pilih tampilan yang ingin dipakai di HP ini. Bisa diganti kapan saja.", style = MaterialTheme.typography.bodyMedium)
            ModeCard(Icons.Outlined.Route, "Tim lapangan", "Untuk turun ke lapangan", listOf("Pendataan kotak amal", "Perjalanan & pengambilan kotak", "Serahkan dana"), pick == Role.FIELD_TEAM) { pick = Role.FIELD_TEAM }
            ModeCard(Icons.Outlined.AccountBalance, "Bendahara", "Untuk mengurus dana masuk", listOf("Terima serah terima", "Setor ke bank", "Pantau setoran"), pick == Role.TREASURER) { pick = Role.TREASURER }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Info, null, tint = Slate500, modifier = Modifier.size(18.dp))
                Text("Kelola pengguna, pengaturan, dan verifikasi setoran bank hanya tersedia di web.", style = MaterialTheme.typography.bodySmall, color = Slate500)
            }
            error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
            TextButton(onClick = onLogout) { Text("Keluar", color = Slate500) }
        }
        BottomActions {
            PrimaryButton("Lanjut sebagai ${if (pick == Role.FIELD_TEAM) "Tim lapangan" else "Bendahara"}", { vm.choose(pick) }, loading = loading)
        }
    }
}

@Composable
fun ModeCard(icon: ImageVector, title: String, subtitle: String, points: List<String>, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(if (selected) Navy50 else Color.White, MaterialTheme.shapes.medium)
            .border(if (selected) 2.dp else 1.dp, if (selected) Navy800 else Slate200, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(if (selected) Navy800 else Navy100, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (selected) Color.White else Navy800)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Navy800)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Slate500)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
        points.forEach {
            Row(Modifier.padding(start = 56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, null, tint = Green600, modifier = Modifier.size(16.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Normal)
            }
        }
    }
}

package id.jejakamanah.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import id.jejakamanah.core.network.APP_VERSION
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy200
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red600
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.domain.model.Me
import id.jejakamanah.domain.model.Role
import id.jejakamanah.domain.model.initials
import id.jejakamanah.domain.model.roleLabel

/** M25 Akun & pengaturan. SA: pilih peran di HP ini (M27); fitur penuh super admin di web. */
@Composable
fun AccountScreen(
    me: Me,
    unsent: Int,
    switchingMode: Boolean,
    onSwitchMode: (Role) -> Unit,
    onChangePassword: () -> Unit,
    onQueue: () -> Unit,
    onLogout: () -> Unit,
    onAreas: (() -> Unit)? = null,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().background(Navy800).statusBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp).background(Navy200, CircleShape), contentAlignment = Alignment.Center) {
                Text(initials(me.fullName), style = MaterialTheme.typography.titleLarge, color = Navy800)
            }
            Column {
                Text(me.fullName, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text("${roleLabel(me.role)} · ${me.phone}", style = MaterialTheme.typography.bodySmall, color = Navy200)
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (me.role == Role.SUPER_ADMIN) {
                Section("PERAN DI HP INI") {
                    Row(Modifier.fillMaxWidth().padding(12.dp).background(Navy100, RoundedCornerShape(12.dp)).padding(4.dp)) {
                        listOf(Role.FIELD_TEAM, Role.TREASURER).forEach { r ->
                            val sel = me.activeMode == r
                            Box(
                                Modifier.weight(1f).height(44.dp).background(if (sel) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable(enabled = !sel && !switchingMode) { onSwitchMode(r) },
                                contentAlignment = Alignment.Center,
                            ) { Text(roleLabel(r), style = MaterialTheme.typography.labelLarge, color = Navy800) }
                        }
                    }
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Computer, null, tint = Slate500, modifier = Modifier.size(20.dp))
                        Text("Fitur super admin (pengguna, master, pengaturan, verifikasi) ada di web.", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    }
                }
            }
            if (onAreas != null) {
                Section("DATA LAPANGAN") {
                    Item(Icons.Outlined.Map, "Kelola area", "Tambah, ubah, atau nonaktifkan area", onClick = onAreas)
                }
            }
            Section("KEAMANAN") {
                Item(Icons.Outlined.Key, "Ganti kata sandi", onClick = onChangePassword)
                HorizontalDivider(color = Slate200)
                Item(Icons.Outlined.Shield, "Kode keamanan", if (me.totpEnabled) "Aktif" else "Belum aktif. Aktifkan lewat web.")
            }
            Section("APLIKASI") {
                Item(Icons.Outlined.Sync, "Data belum terkirim", if (unsent == 0) "Semua terkirim" else "$unsent data", onClick = onQueue)
                HorizontalDivider(color = Slate200)
                Item(Icons.Outlined.Info, "Versi aplikasi", APP_VERSION)
            }
            Row(
                Modifier.fillMaxWidth().background(Color.White, MaterialTheme.shapes.medium).border(1.dp, Slate200, MaterialTheme.shapes.medium)
                    .clickable { confirmLogout = true }.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = Red600)
                Text("Keluar", style = MaterialTheme.typography.titleMedium, color = Red600)
            }
        }
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Keluar dari akun?") },
            text = {
                Text(
                    if (unsent > 0) "Masih ada $unsent data yang belum terkirim. Bila keluar sekarang, data itu ikut terhapus dari HP ini. Sebaiknya kirim dulu saat ada sinyal."
                    else "Anda perlu masuk lagi dengan nomor HP dan kata sandi.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text(if (unsent > 0) "Tetap keluar" else "Keluar", color = Red600) } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = Slate500)
        Column(Modifier.fillMaxWidth().background(Color.White, MaterialTheme.shapes.medium).border(1.dp, Slate200, MaterialTheme.shapes.medium)) { content() }
    }
}

@Composable
private fun Item(icon: ImageVector, title: String, value: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Navy800)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            value?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Slate500) }
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Slate500)
    }
}

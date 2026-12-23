package id.jejakamanah.feature.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.theme.AmountXl
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green600
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy200
import id.jejakamanah.core.ui.theme.Navy700
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.domain.model.Me
import id.jejakamanah.domain.model.Role
import id.jejakamanah.domain.model.UpdateStatus
import id.jejakamanah.domain.model.roleLabel

/** M05 Beranda: dana di tangan, serah terima masuk, progres pendataan kotak (F-MAP-06) dan status kirim data. */
@Composable
fun HomeScreen(
    me: Me,
    progress: BoxProgress?,
    unsent: Int,
    online: Boolean,
    update: UpdateStatus,
    onSwitchMode: () -> Unit,
    onAdd: () -> Unit,
    onList: () -> Unit,
    onScan: () -> Unit,
    onQueue: () -> Unit,
    onUpdate: () -> Unit,
    unread: Int = 0,
    onNotifications: () -> Unit = {},
    onSetupTotp: () -> Unit = {},
    onBatches: () -> Unit = {},
    onGive: () -> Unit = {},
    onDeposit: () -> Unit = {},
    onHandover: (String) -> Unit = {},
    onTrip: (String) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(Navy800).statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Assalamu'alaikum,", style = MaterialTheme.typography.bodyMedium, color = Navy200)
                    Text(me.displayName, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                }
                androidx.compose.material3.BadgedBox(badge = { if (unread > 0) androidx.compose.material3.Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                    androidx.compose.material3.IconButton(onClick = onNotifications) {
                        Icon(Icons.Outlined.Notifications, if (unread > 0) "Notifikasi, $unread belum dibaca" else "Notifikasi", tint = Color.White)
                    }
                }
            }
            if (me.role == Role.SUPER_ADMIN) {
                Row(
                    Modifier.padding(top = 6.dp).border(1.dp, Navy200, RoundedCornerShape(999.dp)).background(Navy700, RoundedCornerShape(999.dp))
                        .clickable(onClick = onSwitchMode).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Shield, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Super admin · Mode ${roleLabel(me.activeMode)}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Icon(Icons.Outlined.ExpandMore, "Ganti peran", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (update == UpdateStatus.UPDATE_AVAILABLE) {
                Row(
                    Modifier.fillMaxWidth().background(Navy100, MaterialTheme.shapes.small).clickable(onClick = onUpdate).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.SystemUpdate, null, tint = Navy800)
                    Text("Versi baru tersedia. Ketuk untuk memperbarui.", style = MaterialTheme.typography.bodyMedium, color = Navy800, modifier = Modifier.weight(1f))
                }
            }
            if (!me.totpEnabled) {
                Row(
                    Modifier.fillMaxWidth().background(Navy100, MaterialTheme.shapes.small).clickable(onClick = onSetupTotp).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Shield, null, tint = Navy800)
                    Text("Pasang kode keamanan (Google Authenticator) sebelum menghitung atau menyerahkan uang.", style = MaterialTheme.typography.bodyMedium, color = Navy800, modifier = Modifier.weight(1f))
                }
            }
            if (!online) Banner(if (unsent > 0) "Tanpa sinyal. $unsent data aman di HP dan dikirim otomatis saat ada sinyal." else "Tanpa sinyal. Anda tetap bisa mendata kotak.")

            if (me.can("handover.view")) FundsCard(me, onBatches, onGive, onDeposit, onHandover, onTrip)
            if (me.effectiveRole != Role.TREASURER) {
                CardBox {
                    Text("Pendataan kotak", style = MaterialTheme.typography.titleLarge)
                    val p = progress
                    if (p == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${p.total}", style = AmountXl)
                            Text("kotak terdata", style = MaterialTheme.typography.bodyMedium, color = Slate500, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        val frac = if (p.total == 0) 0f else p.verified.toFloat() / p.total
                        LinearProgressIndicator(progress = { frac }, Modifier.fillMaxWidth().height(8.dp), color = Green600, trackColor = Slate200, drawStopIndicator = {})
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Stat("Terverifikasi", p.verified)
                            Stat("Draft", p.draft)
                            Stat("Saya hari ini", p.mineToday)
                        }
                    }
                    if (me.can("box.create")) PrimaryButton("Tambah kotak", onAdd, icon = Icons.Outlined.Add)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickAction(Icons.AutoMirrored.Outlined.List, "Daftar kotak", Modifier.weight(1f), onList)
                        QuickAction(Icons.Outlined.QrCodeScanner, "Scan QR", Modifier.weight(1f), onScan)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().background(Color.White, MaterialTheme.shapes.medium).border(1.dp, Slate200, MaterialTheme.shapes.medium)
                    .clickable(onClick = onQueue).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val (icon, bg, fg) = when {
                    unsent == 0 -> Triple(Icons.Outlined.CloudDone, Green100, Green800)
                    online -> Triple(Icons.Outlined.CloudUpload, Navy100, Navy800)
                    else -> Triple(Icons.Outlined.CloudOff, Navy100, Navy800)
                }
                Box(Modifier.size(44.dp).background(bg, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text("Data belum terkirim", style = MaterialTheme.typography.titleMedium)
                    Text(if (unsent == 0) "Semua data sudah terkirim" else "$unsent data menunggu dikirim", style = MaterialTheme.typography.bodySmall, color = Slate500)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Slate500)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int) {
    Column {
        Text("$value", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Slate500)
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).border(1.dp, Navy800, MaterialTheme.shapes.small).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = Navy800, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Navy800)
    }
}

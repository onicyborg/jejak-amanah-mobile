package id.jejakamanah.feature.box

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoveDown
import androidx.compose.material.icons.outlined.Warehouse
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.core.format.formatDate
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.JetBrainsMono
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Navy950
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.repository.photos
import id.jejakamanah.domain.model.PhotoKind
import java.time.Instant

/** M08 Detail kotak: foto, data, navigasi, riwayat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxDetailScreen(
    canEdit: Boolean,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    canPlace: Boolean = false,
    onPlace: (String) -> Unit = {},
    onMove: (String) -> Unit = {},
    onRecordPickup: (tripId: String, boxId: String) -> Unit = { _, _ -> },
    onStartTrip: () -> Unit = {},
    vm: BoxDetailViewModel = hiltViewModel(),
) {
    val box by vm.box.collectAsStateWithLifecycle()
    val trip by vm.trip.collectAsStateWithLifecycle()
    var showWithdraw by remember { mutableStateOf(false) }
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var showHistory by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Detail kotak", onBack = onBack) {
            // Kotak tidak terpasang: lokasi diisi lewat "Pasang di sini", bukan ubah data.
            if (canEdit && box?.status == "ACTIVE") IconButton(onClick = { onEdit(vm.boxId) }) { Icon(Icons.Outlined.Edit, "Ubah kotak", tint = Navy800) }
        }
        val b = box
        if (b == null) {
            if (loaded) EmptyState("Kotak tidak ditemukan", "Kotak ini belum ada di HP. Sambungkan internet lalu coba lagi.") else LoadingState()
            return
        }
        val photos = b.photos()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val main = photos.firstOrNull { it.kind == "POSITION" } ?: photos.firstOrNull()
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(MaterialTheme.shapes.medium)) {
                BoxPhoto(main?.mediaId, Modifier.fillMaxSize(), thumb = false, contentDescription = "Foto kotak")
                main?.let {
                    Text(
                        PhotoKind.valueOf(it.kind).label.uppercase(),
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Navy950.copy(alpha = 0.7f)).padding(8.dp),
                        color = Color.White, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val rest = photos.filter { it != main }
            if (rest.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rest.take(3).forEach { BoxPhoto(it.mediaId, Modifier.size(width = 96.dp, height = 72.dp).clip(MaterialTheme.shapes.small), contentDescription = PhotoKind.valueOf(it.kind).label) }
                }
            }
            Text(b.displayName, style = MaterialTheme.typography.headlineMedium, color = Navy800)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoxStatusPill(b.status)
                if (b.pendingSync) PendingPill()
            }
            CardBox {
                InfoRow("Kode", b.codeLabel(), mono = b.code != null)
                InfoRow("Area", b.areaName ?: "-")
                InfoRow("Terakhir diambil", b.lastPickedAtMs?.let { "${formatDate(Instant.ofEpochMilli(it))} (${daysSince(it)} hari)" } ?: "Belum pernah")
                b.targetIntervalDays?.let { InfoRow("Target", "Setiap $it hari") }
                InfoRow("PIC kotak", b.picUserName ?: "-")
                InfoRow("Kontak tempat", listOfNotNull(b.contactName, b.contactPhone).joinToString(" · ").ifBlank { "-" })
                InfoRow("Didaftarkan", "${b.createdByName}, ${formatDate(Instant.ofEpochMilli(b.createdAtMs))}")
            }
            if (b.lat != null && b.lng != null) CardBox {
                Text("Alamat", style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(b.address, b.landmark?.let { "Patokan: $it" }).joinToString(". ").ifBlank { "Belum diisi" }, style = MaterialTheme.typography.bodyMedium)
                Text("%.5f, %.5f".format(java.util.Locale.US, b.lat, b.lng), style = MaterialTheme.typography.bodySmall, color = Slate500, fontFamily = JetBrainsMono)
            }
            if (canPlace) PlacementCard(
                status = b.status, trip = trip,
                onPlace = { onPlace(b.id) }, onMove = { onMove(b.id) }, onWithdraw = { showWithdraw = true },
                onRecordPickup = { trip.tripId?.let { onRecordPickup(it, b.id) } }, onStartTrip = onStartTrip,
            )
            b.notes?.let { CardBox { Text("Catatan", style = MaterialTheme.typography.titleMedium); Text(it, style = MaterialTheme.typography.bodyMedium) } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (b.lat != null && b.lng != null) {
                    SecondaryButton("Navigasi", { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(navigateUri(b.lat, b.lng)))) }, Modifier.weight(1f), Icons.Outlined.Navigation)
                }
                SecondaryButton("Riwayat", { showHistory = true; vm.loadHistory() }, Modifier.weight(1f), Icons.Outlined.History, enabled = !b.pendingSync || b.code != null)
            }
        }
        if (showWithdraw) WithdrawSheet(b.displayName, onDismiss = { showWithdraw = false }) { reason ->
            vm.withdraw(reason)
            showWithdraw = false
        }
        if (showHistory) {
            ModalBottomSheet(onDismissRequest = { showHistory = false }, containerColor = Color.White) {
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Riwayat perubahan", style = MaterialTheme.typography.titleLarge)
                    when (val h = history) {
                        null -> LoadingState()
                        else -> h.fold(
                            onSuccess = { items ->
                                if (items.isEmpty()) Text("Belum ada riwayat.", color = Slate500)
                                items.forEach {
                                    Column(Modifier.padding(vertical = 4.dp)) {
                                        Text(it.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text("${it.actor} · ${runCatching { formatDateTime(Instant.parse(it.atIso)) }.getOrDefault(it.atIso)}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                                        it.note?.let { n -> Text(n, style = MaterialTheme.typography.bodyMedium) }
                                    }
                                    HorizontalDivider()
                                }
                            },
                            onFailure = { ErrorState("Riwayat butuh sinyal. ${it.message ?: ""}".trim(), vm::loadHistory) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Slate500, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = if (mono) JetBrainsMono else null, textAlign = TextAlign.End, modifier = Modifier.weight(0.58f))
    }
}

/** Pasang (kotak gudang) atau tarik/pindah (kotak terpasang, saat perjalanan). FR-BOX-017..019. */
@Composable
private fun PlacementCard(
    status: String,
    trip: TripContext,
    onPlace: () -> Unit,
    onMove: () -> Unit,
    onWithdraw: () -> Unit,
    onRecordPickup: () -> Unit,
    onStartTrip: () -> Unit,
) {
    when (placementAction(status, trip)) {
        PlacementAction.PLACE -> CardBox {
            Text("Kotak di gudang", style = MaterialTheme.typography.titleMedium)
            Text("Pasang kotak ini di tempat titipan: tentukan titik, isi data tempat, lalu foto.", style = MaterialTheme.typography.bodyMedium)
            PrimaryButton("Pasang di sini", onPlace, icon = Icons.Outlined.AddLocationAlt)
        }
        PlacementAction.NONE -> Unit
        else -> CardBox {
            Text("Tarik atau pindahkan kotak", style = MaterialTheme.typography.titleMedium)
            when (placementAction(status, trip)) {
                PlacementAction.START_TRIP -> {
                    Text("Bisa dilakukan saat perjalanan berjalan, supaya isi kotak ikut tercatat.", style = MaterialTheme.typography.bodyMedium, color = Slate500)
                    SecondaryButton("Mulai perjalanan", onStartTrip, icon = Icons.Outlined.DirectionsWalk)
                }
                PlacementAction.RECORD_PICKUP -> {
                    Text("Catat dulu pengambilan isi kotak ini di perjalanan Anda, lalu kembali ke sini.", style = MaterialTheme.typography.bodyMedium, color = Slate500)
                    PrimaryButton("Catat pengambilan", onRecordPickup, icon = Icons.Outlined.Inventory2)
                }
                else -> {
                    Text("Isi kotak sudah tercatat di perjalanan ini.", style = MaterialTheme.typography.bodyMedium, color = Slate500)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton("Tarik kotak", onWithdraw, Modifier.weight(1f), Icons.Outlined.Warehouse)
                        SecondaryButton("Pindahkan", onMove, Modifier.weight(1f), Icons.Outlined.MoveDown)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WithdrawSheet(name: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tarik kotak dari tempatnya?", style = MaterialTheme.typography.titleLarge, color = Navy800)
            Text("$name akan kembali ke gudang. Tempat ini tetap tercatat di riwayat penempatan.", style = MaterialTheme.typography.bodyMedium)
            LabeledField("Alasan *", reason, { reason = it }, helper = "Contoh: tempat tutup, pemilik minta kotak diambil.", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Batal", onDismiss, Modifier.weight(1f))
                PrimaryButton("Tarik kotak", { onConfirm(reason) }, Modifier.weight(1f), enabled = reason.trim().length >= 3)
            }
        }
    }
}

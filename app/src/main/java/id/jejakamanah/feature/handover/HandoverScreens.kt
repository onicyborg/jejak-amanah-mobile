package id.jejakamanah.feature.handover

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.core.format.ThousandsTransformation
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.format.formatRupiah
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.Pill
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.Amber100
import id.jejakamanah.core.ui.theme.Amber800
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate100
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.data.remote.api.models.HandoverDto
import id.jejakamanah.data.repository.MemberRef
import id.jejakamanah.feature.auth.SecureScreen
import id.jejakamanah.feature.camera.CameraCapture
import id.jejakamanah.feature.common.EvidenceSlot
import id.jejakamanah.feature.common.MonoText
import id.jejakamanah.feature.common.TotpField
import id.jejakamanah.feature.trip.PersonPicker

private fun roleName(role: String) = when (role) {
    "TREASURER" -> "Bendahara"
    "SUPER_ADMIN" -> "Super admin"
    else -> "Tim lapangan"
}

/** Label + warna status serah terima, selalu dengan teks (brand §3.7). */
@Composable
fun HandoverStatusPill(status: String) {
    val (text, bg, fg) = when (status) {
        "PENDING" -> Triple("Menunggu penerima", Navy100, Navy800)
        "ACCEPTED" -> Triple("Diterima", Green100, Green800)
        "ACCEPTED_WITH_DISCREPANCY" -> Triple("Diterima, ada selisih", Amber100, Amber800)
        "REJECTED" -> Triple("Ditolak", Red100, Red800)
        "CANCELLED" -> Triple("Dibatalkan", Slate100, Slate700)
        "EXPIRED" -> Triple("Kedaluwarsa", Slate100, Slate700)
        else -> Triple(status, Slate100, Slate700)
    }
    Pill(text, bg, fg)
}

// ---------------------------------------------------------------- M19 Serahkan dana

@Composable
fun GiveHandoverScreen(onClose: () -> Unit, onOpen: (String) -> Unit, onSetupTotp: () -> Unit, vm: GiveHandoverViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    if (ui.capturing) {
        CameraCapture("Foto uang diserahkan", me.fullName, "SERAH TERIMA", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    var picker by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar(if (ui.step <= 3) "Serahkan dana · Langkah ${ui.step} dari 3" else "Serahkan dana", onBack = if (ui.step in 2..3) vm::back else onClose)
        when {
            ui.loading -> LoadingState()
            ui.loadError != null -> ErrorState(ui.loadError ?: "", { vm.load() })
            !me.totpEnabled -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Banner("Serah terima memakai kode keamanan. Pasang Google Authenticator dulu.", icon = Icons.Outlined.ErrorOutline)
                PrimaryButton("Pasang kode keamanan", onSetupTotp)
            }
            ui.batches.isEmpty() && ui.done == null -> EmptyState("Tidak ada dana untuk diserahkan", "Setoran yang sedang Anda pegang akan muncul di sini.")
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (ui.step) {
                        1 -> {
                            Text("Setoran yang diserahkan", style = MaterialTheme.typography.titleMedium)
                            ui.batches.forEach { b ->
                                Row(Modifier.fillMaxWidth().clickable { vm.toggle(b.id) }, verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(b.id in ui.selected, { vm.toggle(b.id) })
                                    MonoText(b.code, Modifier.weight(1f))
                                    Text(formatRupiah(b.currentAmount), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text("Penerima", style = MaterialTheme.typography.titleMedium)
                            CardBox(Modifier.clickable { picker = true }) {
                                Text(ui.receiver?.fullName ?: "Pilih penerima", style = MaterialTheme.typography.bodyLarge)
                                Text(ui.receiver?.let { roleName(it.role.value) } ?: "Ketuk untuk memilih", style = MaterialTheme.typography.bodySmall, color = Slate500)
                            }
                            Text("Penerima harus ada di dekat Anda dan memasukkan kode keamanannya sendiri.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                        }
                        2 -> EvidenceSlot("Foto uang saat diserahkan", ui.photoId, required = true, onTake = vm::startCapture, helper = "Foto uang bersama amplop atau kantongnya.")
                        3 -> {
                            Text("Anda akan menyerahkan", style = MaterialTheme.typography.bodyLarge)
                            Text(formatRupiah(ui.total), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
                            Text("kepada ${ui.receiver?.fullName} (${ui.receiver?.role?.value?.let(::roleName)}), ${ui.selected.size} setoran.", style = MaterialTheme.typography.bodyLarge)
                            Text("Dana tetap tercatat di Anda sampai penerima mengonfirmasi.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                            TotpField(ui.totp, vm::onCode)
                        }
                        else -> ui.done?.let { h ->
                            Banner("Serah terima ${h.code} dibuat.", icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800)
                            Text("Minta ${h.receiver.fullName} membuka notifikasi di HP-nya, menghitung uangnya, lalu memasukkan kode keamanannya.", style = MaterialTheme.typography.bodyLarge)
                            Text("Batas waktu sampai ${formatDateTime(h.expiresAt.toInstant())}.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                            PrimaryButton("Lihat status", { onOpen(h.id) })
                        }
                    }
                    ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
                }
                if (ui.step <= 3) {
                    BottomActions {
                        if (ui.step < 3) PrimaryButton("Lanjut", vm::next)
                        else PrimaryButton("Serahkan", vm::submit, loading = ui.sending, enabled = ui.totp.length == 6)
                    }
                }
            }
        }
    }
    if (picker) {
        PersonPicker(
            "Pilih penerima", ui.receivers.map { MemberRef(it.id, "${it.fullName} · ${roleName(it.role.value)}") }, ui.receiverId,
            onPick = { vm.pickReceiver(it.id); picker = false }, onDismiss = { picker = false },
        )
    }
}

// ---------------------------------------------------------------- M20 Terima dana / M21 Tanda terima

@Composable
fun HandoverScreen(onBack: () -> Unit, onBatch: (String) -> Unit, onSetupTotp: () -> Unit, vm: HandoverViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    if (ui.capturing) {
        CameraCapture("Foto uang diterima", me.fullName, "TERIMA ${ui.handover?.code ?: ""}", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    val ctx = LocalContext.current
    LaunchedEffect(ui.receiptUrl) {
        ui.receiptUrl?.let { url ->
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            vm.receiptOpened()
        }
    }
    val h = ui.handover
    val respond = h != null && h.status == HandoverDto.Status.PENDING && h.receiver.id == me.id
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar(h?.code?.let { "Serah terima $it" } ?: "Serah terima", onBack = onBack)
        when {
            ui.loading -> LoadingState()
            h == null -> ErrorState(ui.loadError ?: "Butuh sinyal untuk langkah ini.", { vm.load() })
            respond && !me.totpEnabled -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Banner("Menerima dana memakai kode keamanan. Pasang Google Authenticator dulu.", icon = Icons.Outlined.ErrorOutline)
                PrimaryButton("Pasang kode keamanan", onSetupTotp)
            }
            else -> {
                if (h.status != HandoverDto.Status.PENDING) SecureScreen() // tanda terima (NFR-SEC-08)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Summary(h, onBatch)
                    when {
                        respond -> RespondForm(ui, vm)
                        h.status == HandoverDto.Status.PENDING -> {
                            Banner("Menunggu ${h.receiver.fullName} mengonfirmasi. Halaman ini diperbarui sendiri.", icon = Icons.Outlined.HourglassTop)
                            Text("Batas waktu ${formatDateTime(h.expiresAt.toInstant())}.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                        }
                        else -> Result(h)
                    }
                    ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
                }
                BottomActions {
                    when {
                        respond -> PrimaryButton(
                            if (ui.decision == Decision.REJECT) "Tolak serah terima" else "Terima dana", vm::submit,
                            loading = ui.sending, enabled = ui.totp.length == 6,
                        )
                        h.status == HandoverDto.Status.PENDING && h.giver.id == me.id -> SecondaryButton("Batalkan serah terima", vm::cancel, enabled = !ui.sending)
                        h.receiptStatus == HandoverDto.ReceiptStatus.READY -> PrimaryButton("Buka tanda terima (PDF)", vm::openReceipt, loading = ui.opening)
                        h.receiptStatus == HandoverDto.ReceiptStatus.GENERATING -> PrimaryButton("Tanda terima sedang dibuat…", {}, enabled = false)
                        else -> SecondaryButton("Kembali", onBack)
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(h: HandoverDto, onBatch: (String) -> Unit) {
    CardBox {
        HandoverStatusPill(h.status.value)
        Text(formatRupiah(h.receivedTotalAmount ?: h.totalAmount), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
        if (h.receivedTotalAmount != null && h.receivedTotalAmount != h.totalAmount) {
            Text("Diserahkan ${formatRupiah(h.totalAmount)}, selisih ${formatRupiah(h.totalAmount - h.receivedTotalAmount!!)}", style = MaterialTheme.typography.bodyMedium, color = Amber800)
        }
        Text("Dari ${h.giver.fullName} (${roleName(h.giver.role.value)})", style = MaterialTheme.typography.bodyLarge)
        Text("Ke ${h.receiver.fullName} (${roleName(h.receiver.role.value)})", style = MaterialTheme.typography.bodyLarge)
        Text("Diserahkan ${formatDateTime(h.givenAt.toInstant())}", style = MaterialTheme.typography.bodySmall, color = Slate500)
    }
    h.items.forEach { i ->
        Row(Modifier.fillMaxWidth().clickable { onBatch(i.batchId) }.padding(vertical = 4.dp)) {
            MonoText(i.batchCode, Modifier.weight(1f))
            Text(formatRupiah(i.amountReceived ?: i.amountGiven))
        }
    }
    BoxPhoto(h.givePhotoMediaId, Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.medium), thumb = false, contentDescription = "Foto saat diserahkan")
}

@Composable
private fun RespondForm(ui: HandoverUi, vm: HandoverViewModel) {
    val h = ui.handover ?: return
    Text("Hitung uangnya dulu, lalu pilih hasilnya", style = MaterialTheme.typography.titleMedium)
    listOf(
        Decision.ACCEPT to "Terima, jumlahnya sesuai",
        Decision.DISCREPANCY to "Terima, tapi jumlahnya berbeda",
        Decision.REJECT to "Tolak serah terima",
    ).forEach { (d, label) ->
        Row(Modifier.fillMaxWidth().clickable { vm.decide(d) }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(ui.decision == d, { vm.decide(d) })
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (ui.decision == Decision.DISCREPANCY) {
        h.items.forEach { i ->
            LabeledField(
                "Diterima untuk ${i.batchCode} (diserahkan ${formatRupiah(i.amountGiven)})", ui.received[i.batchId] ?: "", { vm.setReceived(i.batchId, it) },
                keyboard = KeyboardType.Number, visualTransformation = ThousandsTransformation,
            )
        }
        Text("Total diterima ${formatRupiah(ui.receivedTotal)}", fontWeight = FontWeight.SemiBold)
    }
    if (ui.decision != Decision.ACCEPT) {
        LabeledField(if (ui.decision == Decision.REJECT) "Alasan menolak" else "Penjelasan selisih", ui.reason, vm::setReason, singleLine = false)
    }
    if (ui.decision != Decision.REJECT) {
        EvidenceSlot("Foto uang yang Anda terima", ui.photoId, required = true, onTake = vm::startCapture)
    }
    TotpField(ui.totp, vm::onCode)
}

@Composable
private fun Result(h: HandoverDto) {
    when (h.status) {
        HandoverDto.Status.ACCEPTED -> Banner("Dana sudah diterima. Jazakallahu khairan.", icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800)
        HandoverDto.Status.ACCEPTED_WITH_DISCREPANCY -> Banner("Dana diterima dengan selisih. Bendahara dan super admin sudah diberi tahu.", icon = Icons.Outlined.ErrorOutline)
        HandoverDto.Status.REJECTED -> Banner("Serah terima ditolak. Dana tetap dipegang pemberi.", icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800)
        HandoverDto.Status.CANCELLED -> Banner("Serah terima dibatalkan. Dana tetap dipegang pemberi.", icon = Icons.Outlined.ErrorOutline)
        HandoverDto.Status.EXPIRED -> Banner("Waktu konfirmasi habis. Dana tetap dipegang pemberi; buat serah terima baru bila perlu.", icon = Icons.Outlined.HourglassTop)
        else -> Unit
    }
    h.reason?.let { Text("Alasan: $it", style = MaterialTheme.typography.bodyMedium, color = Slate700) }
    h.respondedAt?.let { Text("Dijawab ${formatDateTime(it.toInstant())}", style = MaterialTheme.typography.bodySmall, color = Slate500) }
    if (h.isDistanceFlagged) Banner("Jarak pemberi dan penerima ${h.distanceM?.toInt() ?: "?"} m, lebih jauh dari batas. Dicatat untuk diperiksa.", icon = Icons.Outlined.LocationOff)
    h.receivePhotoMediaId?.let { BoxPhoto(it, Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.medium), thumb = false, contentDescription = "Foto saat diterima") }
    h.receiptSha256?.let {
        Text("Sidik jari tanda terima", style = MaterialTheme.typography.bodySmall, color = Slate500)
        MonoText(it.take(32) + "…", color = Slate700)
    }
}

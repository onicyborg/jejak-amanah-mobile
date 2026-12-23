package id.jejakamanah.feature.cash

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.format.ThousandsTransformation
import id.jejakamanah.core.format.formatRupiah
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.FundStatus
import id.jejakamanah.core.ui.component.FundStatusBadge
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.data.repository.MemberRef
import id.jejakamanah.feature.camera.CameraCapture
import id.jejakamanah.feature.common.EvidenceSlot
import id.jejakamanah.feature.common.MonoText
import id.jejakamanah.feature.common.TotpField
import id.jejakamanah.feature.common.tripStatusLabel
import id.jejakamanah.feature.trip.PersonPicker
import id.jejakamanah.feature.trip.ReasonDialog

private val NEED_SIGNAL = "Butuh sinyal untuk langkah ini."

@Composable
fun CashScreen(onBack: () -> Unit, onCount: () -> Unit, onTrip: (String) -> Unit, vm: CashViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    if (ui.capturing) {
        CameraCapture("Foto kas yang diterima", me.fullName, "TERIMA KAS", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    var transferSheet by remember { mutableStateOf(false) }
    var rejecting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Kas lapangan", onBack = onBack)
        val d = ui.data
        when {
            ui.loading -> LoadingState()
            d == null -> ErrorState(ui.error ?: NEED_SIGNAL, { vm.load() })
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    d.incomingTransfers.forEach { t ->
                        CardBox {
                            Text("${t.fromUser.fullName} ingin menyerahkan kas lapangannya", style = MaterialTheme.typography.titleMedium)
                            Text("${t.tripCount} perjalanan · diminta ${formatDateTime(t.requestedAt.toInstant())}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                            t.note?.let { Text("Catatan: $it", style = MaterialTheme.typography.bodySmall) }
                            PrimaryButton("Terima kas", { vm.openRespond(t) }, icon = Icons.Outlined.CheckCircle)
                        }
                    }
                    val c = d.cycle
                    if (c == null) {
                        EmptyState("Kas lapangan kosong", "Uang hasil perjalanan yang Anda simpan akan tampil di sini.")
                    } else {
                        CardBox {
                            FundStatusBadge(FundStatus.UNCOUNTED)
                            Text("${c.tripCount} perjalanan · ${c.boxCount} kotak", style = MaterialTheme.typography.headlineSmall, color = Navy800)
                            c.firstTripAt?.let { Text("Sejak ${formatDateTime(it.toInstant())}${c.ageDays?.let { d -> " ($d hari)" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = Slate500) }
                            Text("Jumlah uang baru diketahui saat penghitungan.", style = MaterialTheme.typography.bodySmall, color = Slate700)
                            c.pendingTransfer?.let { p ->
                                Banner("Menunggu ${p.toUser.fullName} menerima kas ini.", icon = Icons.Outlined.HourglassTop)
                            }
                        }
                        if (c.activeTripCount > 0) Banner("Ada ${c.activeTripCount} perjalanan belum selesai. Penghitungan bisa setelah semuanya selesai.", icon = Icons.Outlined.HourglassTop)
                        Text("Perjalanan di kas ini", style = MaterialTheme.typography.titleMedium)
                        c.trips.forEach { t ->
                            Row(Modifier.fillMaxWidth().clickable { onTrip(t.id) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    MonoText(t.code)
                                    Text("${t.tripHolder.fullName} · ${t.pickupCount} kotak", style = MaterialTheme.typography.bodySmall, color = Slate500)
                                }
                                Text(tripStatusLabel(t.status.value), style = MaterialTheme.typography.labelMedium, color = Slate700)
                            }
                        }
                        if (ui.gallery.isNotEmpty()) {
                            Text("Galeri foto sebelum & sesudah", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ui.gallery.forEach { g ->
                                    Column(Modifier.size(width = 140.dp, height = 170.dp)) {
                                        BoxPhoto(g.mediaId, Modifier.size(140.dp).clip(MaterialTheme.shapes.small), contentDescription = "Foto ${if (g.kind.value == "BEFORE") "sebelum" else "sesudah"} ${g.tripCode}")
                                        Text(
                                            "${if (g.kind.value == "BEFORE") "Sebelum" else "Sesudah"} · ${g.tripCode.takeLast(5)}" +
                                                when (g.note?.value) { "CASH_EMPTY" -> " (kas kosong)"; "MISSING" -> " (tidak ada)"; else -> "" },
                                            style = MaterialTheme.typography.labelSmall, color = Slate700,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val c = d.cycle
                if (c != null && c.pendingTransfer == null) {
                    BottomActions {
                        PrimaryButton("Hitung uang", onCount, enabled = c.canCount)
                        SecondaryButton("Serahkan kas ke rekan", { vm.loadPeople(); transferSheet = true }, icon = Icons.Outlined.SwapHoriz)
                    }
                }
            }
        }
    }
    if (transferSheet) {
        PersonPicker(
            "Serahkan kas ke", ui.people.map { MemberRef(it.id, it.fullName) }, null,
            onPick = { vm.requestTransfer(it.id, null); transferSheet = false }, onDismiss = { transferSheet = false },
        )
    }
    ui.responding?.let { t ->
        AlertDialog(
            onDismissRequest = { vm.openRespond(null) },
            title = { Text("Terima kas dari ${t.fromUser.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Foto uang yang Anda terima sebagai bukti. Setelah diterima, kas ini tercatat atas nama Anda.")
                    EvidenceSlot("Foto kas diterima", ui.transferPhotoId, required = true, onTake = vm::startCapture)
                }
            },
            confirmButton = { TextButton(onClick = { vm.respond(true, null) }, enabled = ui.transferPhotoId != null && !ui.sending) { Text("Terima") } },
            dismissButton = { TextButton(onClick = { rejecting = true }) { Text("Tolak", color = Red800) } },
        )
    }
    if (rejecting) {
        ReasonDialog("Tolak kas?", "Tulis alasan menolak agar pengirim tahu.", "Tolak", onConfirm = { vm.respond(false, it); rejecting = false }, onDismiss = { rejecting = false })
    }
    ui.message?.let { m -> AlertDialog(onDismissRequest = vm::ackMessage, confirmButton = { TextButton(onClick = vm::ackMessage) { Text("Oke") } }, text = { Text(m) }) }
}

// ---------------------------------------------------------------- M16 Penghitungan

@Composable
fun CountingScreen(onClose: () -> Unit, onBatch: (String) -> Unit, onSetupTotp: () -> Unit, vm: CountingViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    if (ui.capturing) {
        CameraCapture("Foto uang dihitung", me.fullName, "PENGHITUNGAN", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    var witnessSheet by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar(if (ui.step <= 4) "Penghitungan · Langkah ${ui.step} dari 4" else "Penghitungan", onBack = if (ui.step in 2..4) vm::back else onClose)
        when {
            ui.loading -> LoadingState()
            ui.cycleId == null && ui.error != null -> ErrorState(ui.error ?: NEED_SIGNAL, { vm.load() })
            !me.totpEnabled -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Banner("Penghitungan memakai kode keamanan. Pasang Google Authenticator dulu.", icon = Icons.Outlined.ErrorOutline)
                PrimaryButton("Pasang kode keamanan", onSetupTotp)
            }
            !ui.canCount && ui.step < 5 -> EmptyState("Belum bisa menghitung", ui.blockedReason ?: "", icon = Icons.Outlined.HourglassTop)
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (ui.step) {
                        1 -> {
                            Text("Hitung seluruh uang di kas lapangan (${ui.tripCount} perjalanan, ${ui.boxCount} kotak).", style = MaterialTheme.typography.bodyLarge)
                            LabeledField(
                                "Jumlah uang bersih (Rp)", ui.amount, { v -> vm.edit { it.copy(amount = v.filter(Char::isDigit).take(13)) } },
                                keyboard = KeyboardType.Number, helper = "Cukup ketik angkanya, titik muncul sendiri.",
                                visualTransformation = ThousandsTransformation,
                            )
                            Row(Modifier.clickable { vm.edit { it.copy(useDenominations = !it.useDenominations) } }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(ui.useDenominations, { c -> vm.edit { it.copy(useDenominations = c) } })
                                Text("Isi rincian pecahan (boleh dilewati)")
                            }
                            if (ui.useDenominations) {
                                DENOMINATIONS.forEach { d ->
                                    LabeledField("Lembar ${formatRupiah(d)}", ui.sheets[d] ?: "", { v -> vm.edit { it.copy(sheets = it.sheets + (d to v.filter(Char::isDigit).take(6))) } }, keyboard = KeyboardType.Number)
                                }
                                LabeledField("Total uang logam (Rp)", ui.coins, { v -> vm.edit { it.copy(coins = v.filter(Char::isDigit).take(10)) } }, keyboard = KeyboardType.Number, visualTransformation = ThousandsTransformation)
                                Text("Total rincian: ${formatRupiah(ui.denominationTotal)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                                    color = if (ui.denominationTotal == ui.amountValue) Green800 else Slate700)
                            }
                        }
                        2 -> EvidenceSlot("Foto uang hasil hitung", ui.photoId, required = true, onTake = vm::startCapture, helper = "Susun uang agar terlihat jelas dalam satu foto.")
                        3 -> {
                            Text("Saksi (boleh dilewati)", style = MaterialTheme.typography.titleMedium)
                            Text("Bila ada rekan yang ikut menyaksikan, pilih namanya. Batch terbentuk setelah saksi memasukkan kode keamanannya (maks. 30 menit).", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                            CardBox(Modifier.clickable { witnessSheet = true }) {
                                Text(ui.witnesses.firstOrNull { it.id == ui.witnessId }?.fullName ?: "Tanpa saksi", style = MaterialTheme.typography.bodyLarge)
                                Text("Ketuk untuk memilih", style = MaterialTheme.typography.bodySmall, color = Slate500)
                            }
                            LabeledField("Catatan (boleh kosong)", ui.note, { v -> vm.edit { it.copy(note = v.take(300)) } }, singleLine = false)
                        }
                        4 -> {
                            Text("Anda akan mencatat hasil penghitungan", style = MaterialTheme.typography.bodyLarge)
                            Text(formatRupiah(ui.amountValue ?: 0), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
                            Text("dari ${ui.tripCount} perjalanan. Angka ini tidak bisa diubah setelah disimpan.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                            TotpField(ui.totp, { v -> vm.edit { it.copy(totp = v) } })
                        }
                        else -> CountingResult(ui, onBatch, onClose)
                    }
                    ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
                }
                if (ui.step <= 4) {
                    BottomActions {
                        if (ui.step < 4) PrimaryButton("Lanjut", vm::next)
                        else PrimaryButton("Simpan penghitungan", vm::submit, loading = ui.sending, enabled = ui.totp.length == 6)
                    }
                }
            }
        }
    }
    if (witnessSheet) {
        PersonPicker(
            "Pilih saksi", listOf(MemberRef("", "Tanpa saksi")) + ui.witnesses.map { MemberRef(it.id, it.fullName) }, ui.witnessId ?: "",
            onPick = { p -> vm.edit { it.copy(witnessId = p.id.ifBlank { null }) }; witnessSheet = false }, onDismiss = { witnessSheet = false },
        )
    }
}

@Composable
private fun CountingResult(ui: CountingUi, onBatch: (String) -> Unit, onClose: () -> Unit) {
    val b = ui.batch
    when {
        b != null -> {
            Banner("Penghitungan tersimpan.", icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800)
            CardBox {
                MonoText("Setoran ${b.code}")
                Text(formatRupiah(b.countedAmount), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
                Text("${b.boxCount} kotak${b.avgPerBox?.let { " · rata-rata ${formatRupiah(it)} per kotak" } ?: ""}", style = MaterialTheme.typography.bodyMedium)
                FundStatusBadge(FundStatus.FIELD_HELD, label = "Dipegang oleh ${b.holder.fullName}")
            }
            PrimaryButton("Lihat batch", { onBatch(b.id) })
            SecondaryButton("Kembali", onClose)
        }
        ui.awaitingWitness != null -> {
            Banner("Menunggu ${ui.witnessName ?: "saksi"} memasukkan kode keamanannya di HP-nya.", icon = Icons.Outlined.HourglassTop)
            Text("Biarkan layar ini terbuka. Batch terbentuk otomatis setelah saksi mengonfirmasi.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
        }
        ui.expired -> {
            Banner("Waktu konfirmasi saksi habis. Penghitungan belum tersimpan; silakan ulangi.", icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800)
            SecondaryButton("Kembali", onClose)
        }
    }
}

@Composable
fun WitnessScreen(onClose: () -> Unit, onBatch: (String) -> Unit, vm: WitnessViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar("Konfirmasi saksi", onBack = onClose)
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val b = ui.done
            if (b != null) {
                Banner("Terima kasih. Batch ${b.code} sudah terbentuk.", icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800)
                PrimaryButton("Lihat batch", { onBatch(b.id) })
            } else {
                Text("Anda diminta menjadi saksi penghitungan. Pastikan Anda ikut melihat uang dihitung, lalu masukkan kode keamanan Anda.", style = MaterialTheme.typography.bodyLarge)
                TotpField(ui.totp, vm::onCode, ui.error)
            }
        }
        if (ui.done == null) BottomActions { PrimaryButton("Saya saksikan", vm::submit, loading = ui.sending, enabled = ui.totp.length == 6) }
    }
}

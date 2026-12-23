package id.jejakamanah.feature.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.feature.box.displayName
import id.jejakamanah.core.database.PickupEntity
import id.jejakamanah.core.database.TripEntity
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.FilterChipPill
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.Pill
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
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
import id.jejakamanah.data.repository.MemberRef
import id.jejakamanah.data.repository.members
import id.jejakamanah.feature.camera.CameraCapture
import id.jejakamanah.feature.common.EvidenceSlot
import id.jejakamanah.feature.common.MonoText
import id.jejakamanah.feature.common.PICKUP_CONDITIONS
import id.jejakamanah.feature.common.conditionLabel
import id.jejakamanah.feature.common.tripStatusLabel
import java.time.Instant
import kotlin.math.roundToInt

private fun TripEntity.label() = code ?: "Perjalanan baru"

@Composable
private fun TripStatusPill(t: TripEntity) {
    val (bg, fg) = when (t.status) {
        "IN_PROGRESS" -> Navy100 to Navy800
        "AWAITING_CONFIRM", "IN_CASH" -> Amber100 to Amber800
        "COUNTED" -> Green100 to Green800
        else -> Slate100 to Slate700
    }
    Pill(tripStatusLabel(t.status), bg, fg)
}

// ---------------------------------------------------------------- Tab Perjalanan

@Composable
fun TripsScreen(
    onStart: () -> Unit,
    onOpenActive: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onCash: () -> Unit,
    onBatches: () -> Unit,
    vm: TripsHomeViewModel = hiltViewModel(),
) {
    val active by vm.active.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Perjalanan")
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val a = active
                if (a != null) {
                    CardBox(Modifier.clickable { onOpenActive(a.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Perjalanan berlangsung", style = MaterialTheme.typography.titleMedium, color = Navy800)
                                Text("Mulai ${formatDateTime(Instant.ofEpochMilli(a.startedAtMs))}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = Navy800)
                        }
                        PrimaryButton("Lanjutkan perjalanan", { onOpenActive(a.id) }, icon = Icons.Outlined.DirectionsWalk)
                    }
                } else {
                    CardBox {
                        Text("Siap berangkat?", style = MaterialTheme.typography.titleMedium, color = Navy800)
                        Text("Catat perjalanan pengambilan kotak. Bisa dimulai tanpa sinyal.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                        PrimaryButton("Mulai perjalanan", onStart, icon = Icons.Outlined.Add)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Kas lapangan", onCash, Modifier.weight(1f), icon = Icons.Outlined.AccountBalanceWallet)
                    SecondaryButton("Batch saya", onBatches, Modifier.weight(1f))
                }
            }
            if (ui.awaiting.isNotEmpty()) {
                item { Text("Perlu konfirmasi Anda", style = MaterialTheme.typography.titleMedium) }
                items(ui.awaiting, key = { "a" + it.id }) { t ->
                    CardBox(Modifier.clickable { onConfirm(t.id) }) {
                        MonoText(t.code)
                        Text("${t.tripHolder.fullName} · ${t.pickupCount} kotak", style = MaterialTheme.typography.bodyMedium)
                        Text("Periksa ringkasan lalu setujui atau sanggah.", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    }
                }
            }
            item { Text("Riwayat", style = MaterialTheme.typography.titleMedium) }
            val history = recent.filter { it.status != "IN_PROGRESS" }
            if (history.isEmpty()) item { EmptyState("Belum ada riwayat", "Perjalanan yang sudah selesai akan tampil di sini.") }
            items(history, key = { it.id }) { t -> TripRow(t, onClick = if (t.status == "AWAITING_CONFIRM" || t.status == "IN_CASH") ({ onConfirm(t.id) }) else null) }
        }
    }
}

@Composable
private fun TripRow(t: TripEntity, onClick: (() -> Unit)?) {
    CardBox(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MonoText(t.label())
                Text(formatDateTime(Instant.ofEpochMilli(t.startedAtMs)), style = MaterialTheme.typography.bodySmall, color = Slate500)
                Text("Penyimpan kas: ${t.cashKeeperName}", style = MaterialTheme.typography.bodySmall, color = Slate700)
            }
            TripStatusPill(t)
        }
        if (t.pendingSync) Pill("Belum terkirim", Amber100, Amber800, Icons.Outlined.CloudUpload)
        if (t.beforePhotoMissingFlag) Pill("Foto sebelum tidak ada", Red100, Red800, Icons.Outlined.WarningAmber)
    }
}

// ---------------------------------------------------------------- M12 Mulai perjalanan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartTripScreen(onClose: () -> Unit, onStarted: (String) -> Unit, vm: StartTripViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val teams by vm.teams.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    if (ui.capturing) {
        CameraCapture("Foto dana sebelum", me.fullName, "PERJALANAN · SEBELUM", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    var keeperSheet by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Mulai perjalanan", onBack = onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (teams.isNotEmpty()) {
                Text("Tim", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    teams.forEach { t -> FilterChipPill(t.name, ui.teamId == t.id) { vm.chooseTeam(t) } }
                    FilterChipPill("Tanpa tim", ui.teamId == null) { vm.chooseTeam(null) }
                }
            }
            Text("Anggota yang ikut", style = MaterialTheme.typography.titleMedium)
            Text("Anda (${me.displayName}) otomatis tercatat sebagai pemegang dana perjalanan.", style = MaterialTheme.typography.bodySmall, color = Slate500)
            val choices = people.filter { it.id != me.id && it.role != "TREASURER" }
            if (choices.isEmpty()) {
                // Daftar kosong sama sekali = belum pernah dimuat; berisi tapi tanpa rekan = memang belum ada rekan.
                val hint = if (people.isEmpty()) "Daftar rekan belum ada di HP. Sambungkan internet sebentar untuk memuatnya."
                else "Belum ada rekan tim lapangan lain. Perjalanan tetap bisa dicatat sendiri."
                Text(hint, style = MaterialTheme.typography.bodySmall, color = Slate500)
            }
            choices.forEach { p ->
                val ref = MemberRef(p.id, p.fullName)
                Row(Modifier.fillMaxWidth().clickable { vm.toggleMember(ref) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(ui.members.any { it.id == p.id }, { vm.toggleMember(ref) })
                    Text(p.fullName, style = MaterialTheme.typography.bodyLarge)
                }
            }
            HorizontalDivider()
            Text("Penyimpan kas", style = MaterialTheme.typography.titleMedium)
            CardBox(Modifier.clickable { keeperSheet = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ui.keeper?.name ?: "-", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text("Uang hasil perjalanan disimpan orang ini sampai dihitung.", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    }
                    Text("Ganti", color = Navy800, style = MaterialTheme.typography.labelLarge)
                }
            }
            HorizontalDivider()
            when {
                ui.checking -> Text("Memeriksa kas lapangan…", color = Slate500)
                ui.beforeRequired -> {
                    Banner("Kas lapangan ${ui.keeper?.name ?: ""} sudah berisi uang. Foto uang di kas sebelum berangkat.", icon = Icons.Outlined.WarningAmber)
                    EvidenceSlot("Foto dana sebelum", ui.beforePhotoId, required = true, onTake = vm::startCapture, error = ui.error?.takeIf { ui.beforePhotoId == null })
                }
                else -> {
                    Text("Kas lapangan masih kosong, jadi foto sebelum tidak wajib.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                    if (ui.requirementOffline) Text("Dicek dari data di HP karena tanpa sinyal. Server memeriksa ulang saat terkirim.", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    EvidenceSlot("Foto dana sebelum", ui.beforePhotoId, required = false, onTake = vm::startCapture)
                }
            }
            if (ui.error != null && !(ui.beforeRequired && ui.beforePhotoId == null)) Banner(ui.error!!, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800)
        }
        BottomActions { PrimaryButton("Mulai perjalanan", { vm.start(onStarted) }, loading = ui.saving, enabled = !ui.checking && ui.keeper != null) }
    }
    if (keeperSheet) {
        PersonPicker(
            title = "Pilih penyimpan kas",
            options = listOf(MemberRef(me.id, me.fullName + " (saya)")) + people.filter { it.id != me.id && it.role != "TREASURER" }.map { MemberRef(it.id, it.fullName) },
            selected = ui.keeper?.id,
            onPick = { vm.setKeeper(MemberRef(it.id, it.name.removeSuffix(" (saya)"))); keeperSheet = false },
            onDismiss = { keeperSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonPicker(title: String, options: List<MemberRef>, selected: String?, onPick: (MemberRef) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Navy800)
            Spacer(Modifier.size(8.dp))
            if (options.isEmpty()) Text("Belum ada pilihan. Sambungkan internet untuk memuat daftar.", color = Slate500)
            options.forEach { o ->
                Row(Modifier.fillMaxWidth().clickable { onPick(o) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(o.id == selected, { onPick(o) })
                    Text(o.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- M13 Perjalanan berlangsung

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveTripScreen(
    scannedBoxId: String?,
    onScanned: () -> Unit,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onFinish: () -> Unit,
    onCancelled: () -> Unit,
    vm: ActiveTripViewModel = hiltViewModel(),
) {
    val trip by vm.trip.collectAsStateWithLifecycle()
    val pickups by vm.pickups.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val candidates by vm.candidates.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    LaunchedEffect(Unit) { vm.locateNow() }
    LaunchedEffect(scannedBoxId) { scannedBoxId?.let { vm.pickBox(it); onScanned() } }
    val t = trip ?: run { LoadingState(); return }
    if (t.status != "IN_PROGRESS") {
        LaunchedEffect(t.status) { onBack() }
        return
    }
    if (ui.capturing == Capture.PICKUP) {
        CameraCapture("Foto kotak", me.fullName, "${t.code ?: "PERJALANAN"} · ${ui.draft?.box?.code ?: "KOTAK"}", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    var listSheet by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<PickupEntity?>(null) }
    var cancelling by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar(t.label(), onBack = onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                CardBox {
                    Text("Mulai ${formatDateTime(Instant.ofEpochMilli(t.startedAtMs))}", style = MaterialTheme.typography.bodyMedium)
                    Text("Penyimpan kas: ${t.cashKeeperName}", style = MaterialTheme.typography.bodyMedium)
                    val names = t.members().joinToString { it.name }
                    Text("Anggota: ${if (names.isBlank()) "hanya Anda" else "Anda, $names"}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    if (t.pendingSync) Pill("Belum terkirim, akan dikirim saat ada sinyal", Amber100, Amber800, Icons.Outlined.CloudUpload)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Pindai QR", onScan, Modifier.weight(1f), icon = Icons.Outlined.QrCodeScanner)
                    SecondaryButton("Pilih kotak", { listSheet = true }, Modifier.weight(1f), icon = Icons.Outlined.Add)
                }
            }
            item { Text("Kotak dicatat (${pickups.size})", style = MaterialTheme.typography.titleMedium) }
            if (pickups.isEmpty()) item { EmptyState("Belum ada kotak", "Pindai QR di kotak atau pilih dari daftar kotak terdekat.") }
            items(pickups, key = { it.id }) { p -> PickupRow(p) { removing = p } }
            if (pickups.isEmpty()) item { TextButton(onClick = { cancelling = true }) { Text("Batalkan perjalanan", color = Red800) } }
        }
        BottomActions { PrimaryButton("Selesai perjalanan", onFinish, enabled = pickups.isNotEmpty(), icon = Icons.Outlined.CheckCircle) }
    }

    ui.message?.let { m ->
        AlertDialog(onDismissRequest = vm::ackMessage, confirmButton = { TextButton(onClick = vm::ackMessage) { Text("Oke") } }, text = { Text(m) })
    }
    if (listSheet) {
        ModalBottomSheet(onDismissRequest = { listSheet = false }, containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pilih kotak", style = MaterialTheme.typography.titleLarge, color = Navy800)
                LabeledField("Cari nama tempat atau kode", query, { vm.query.value = it })
                LazyColumn(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    if (candidates.isEmpty()) item { Text("Tidak ada kotak yang cocok.", color = Slate500, modifier = Modifier.padding(vertical = 12.dp)) }
                    items(candidates, key = { it.first.id }) { (b, d) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { listSheet = false; vm.pickBox(b.id) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(b.displayName, style = MaterialTheme.typography.bodyLarge)
                                MonoText(b.code ?: "Kode belum ada", color = Slate500)
                            }
                            d?.let { Text(distanceText(it), style = MaterialTheme.typography.bodySmall, color = Slate500) }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    ui.draft?.let { d -> PickupSheet(d, ui.saving, vm::editDraft, { vm.startCapture(Capture.PICKUP) }, vm::savePickup, vm::closeDraft) }
    removing?.let { p ->
        ReasonDialog(
            title = "Hapus ${p.boxName}?",
            body = "Kotak dihapus dari perjalanan ini. Tulis alasannya agar tercatat.",
            confirm = "Hapus",
            onConfirm = { vm.removePickup(p, it); removing = null },
            onDismiss = { removing = null },
        )
    }
    if (cancelling) {
        ReasonDialog(
            title = "Batalkan perjalanan?",
            body = "Perjalanan ini belum mencatat kotak. Tulis alasan singkat.",
            confirm = "Batalkan",
            onConfirm = { vm.cancel(it, onCancelled); cancelling = false },
            onDismiss = { cancelling = false },
        )
    }
}

private fun distanceText(m: Double) = if (m < 1000) "${m.roundToInt()} m" else "%.1f km".format(m / 1000)

@Composable
private fun PickupRow(p: PickupEntity, onRemove: () -> Unit) {
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.boxName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                MonoText(p.boxCode ?: "-", color = Slate500)
                Text("${conditionLabel(p.condition)} · ${formatDateTime(Instant.ofEpochMilli(p.pickedAtMs))}", style = MaterialTheme.typography.bodySmall, color = Slate700)
            }
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.DeleteOutline, "Hapus ${p.boxName}", tint = Red800) }
        }
        if (p.distanceFlagged) Pill("Jauh dari lokasi kotak${p.distanceM?.let { " (" + distanceText(it) + ")" } ?: ""}", Amber100, Amber800, Icons.Outlined.WarningAmber)
        if (p.isMock) Pill("Lokasi HP terdeteksi palsu", Red100, Red800, Icons.Outlined.WarningAmber)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PickupSheet(
    d: PickupDraft,
    saving: Boolean,
    edit: ((PickupDraft) -> PickupDraft) -> Unit,
    onPhoto: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(d.box.displayName, style = MaterialTheme.typography.titleLarge, color = Navy800)
            MonoText(d.box.code ?: "-", color = Slate500)
            Text("Kondisi kotak", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PICKUP_CONDITIONS.forEach { (k, label) -> FilterChipPill(label, d.condition == k) { edit { it.copy(condition = k) } } }
            }
            EvidenceSlot("Foto kotak", d.photoId, required = false, onTake = onPhoto)
            LabeledField("Catatan (boleh kosong)", d.note, { v -> edit { it.copy(note = v.take(500)) } }, singleLine = false)
            PrimaryButton("Catat kotak", onSave, loading = saving)
        }
    }
}

@Composable
fun ReasonDialog(title: String, body: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit, minLength: Int = 3) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body)
                LabeledField("Alasan", reason, { reason = it.take(300) }, singleLine = false)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(reason.trim()) }, enabled = reason.trim().length >= minLength) { Text(confirm, color = Red800) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kembali") } },
    )
}

// ---------------------------------------------------------------- M14 Selesai perjalanan

@Composable
fun FinishTripScreen(onBack: () -> Unit, onDone: () -> Unit, vm: ActiveTripViewModel = hiltViewModel()) {
    val trip by vm.trip.collectAsStateWithLifecycle()
    val pickups by vm.pickups.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    val t = trip ?: run { LoadingState(); return }
    if (ui.capturing == Capture.AFTER) {
        CameraCapture("Foto dana sesudah", me.fullName, "${t.code ?: "PERJALANAN"} · SESUDAH", ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured)
        return
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Selesai perjalanan", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CardBox {
                Text("Ringkasan", style = MaterialTheme.typography.titleMedium)
                Text("${pickups.size} kotak dicatat", style = MaterialTheme.typography.headlineSmall, color = Navy800)
                val byCondition = pickups.groupBy { it.condition }.map { (k, v) -> "${conditionLabel(k)}: ${v.size}" }
                Text(byCondition.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Slate700)
                Text("Uang diserahkan ke kas lapangan ${t.cashKeeperName}.", style = MaterialTheme.typography.bodyMedium)
            }
            EvidenceSlot(
                "Foto dana sesudah", ui.afterPhotoId, required = true, onTake = { vm.startCapture(Capture.AFTER) },
                helper = "Foto seluruh uang hasil perjalanan sebelum disimpan.", error = ui.error,
            )
            if (t.members().isNotEmpty()) Text("Anggota akan diminta mengonfirmasi ringkasan ini bila fitur konfirmasi dinyalakan admin.", style = MaterialTheme.typography.bodySmall, color = Slate500)
        }
        BottomActions { PrimaryButton("Simpan & selesai", { vm.finish(onDone) }, loading = ui.saving) }
    }
}

// ---------------------------------------------------------------- Konfirmasi perjalanan (anggota & penyimpan kas)

@Composable
fun TripConfirmScreen(onBack: () -> Unit, vm: TripConfirmViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var disputing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar(ui.trip?.code ?: "Perjalanan", onBack = onBack)
        val t = ui.trip
        when {
            ui.loading -> LoadingState()
            t == null -> ErrorState(ui.error ?: "Butuh sinyal untuk langkah ini.", vm::load)
            else -> {
                val meId = vm.meId
                val mine = t.members.firstOrNull { it.id == meId }
                val canConfirm = t.status.value == "AWAITING_CONFIRM" && mine?.confirmation?.value == "PENDING" && t.tripHolder.id != meId
                val canKeeper = t.cashKeeper.id == meId && t.cashKeeperConfirmedAt == null && t.status.value in setOf("AWAITING_CONFIRM", "IN_CASH")
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardBox {
                        Text(tripStatusLabel(t.status.value), style = MaterialTheme.typography.labelLarge, color = Navy800)
                        Text("Pemegang: ${t.tripHolder.fullName}", style = MaterialTheme.typography.bodyMedium)
                        Text("Penyimpan kas: ${t.cashKeeper.fullName}", style = MaterialTheme.typography.bodyMedium)
                        Text("${t.pickupCount} kotak · mulai ${formatDateTime(t.startedAt.toInstant())}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    }
                    t.pickups.filter { it.deletedAt == null }.forEach { p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.boxPlaceName, style = MaterialTheme.typography.bodyLarge)
                                Text(conditionLabel(p.condition.value), style = MaterialTheme.typography.bodySmall, color = Slate500)
                            }
                            MonoText(p.boxCode, color = Slate500)
                        }
                    }
                    ui.done?.let { Banner(it, icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800) }
                    ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
                }
                if (canConfirm || canKeeper) {
                    BottomActions {
                        if (canKeeper) PrimaryButton("Dana sudah saya terima", vm::keeperConfirm, loading = ui.sending)
                        if (canConfirm) {
                            PrimaryButton("Ringkasan sesuai", { vm.answer(true, null) }, loading = ui.sending)
                            SecondaryButton("Tidak sesuai", { disputing = true })
                        }
                    }
                }
            }
        }
    }
    if (disputing) {
        ReasonDialog(
            "Ringkasan tidak sesuai?", "Tulis apa yang berbeda. Admin akan memeriksanya.", "Kirim sanggahan",
            onConfirm = { vm.answer(false, it); disputing = false }, onDismiss = { disputing = false },
        )
    }
}

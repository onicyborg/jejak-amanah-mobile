package id.jejakamanah.feature.box

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.LOCATION
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.PermissionGate
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.map.PinPickerMap
import id.jejakamanah.core.ui.theme.Amber800
import id.jejakamanah.core.ui.theme.JetBrainsMono
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy400
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Navy950
import id.jejakamanah.core.ui.theme.Red600
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.domain.model.PhotoKind
import id.jejakamanah.feature.camera.CameraCapture
import java.util.Locale
import kotlin.math.roundToInt

/** M09 Form tambah/ubah kotak: lokasi → data → foto. Tersimpan di HP dulu, dikirim saat ada sinyal. */
@Composable
fun BoxFormScreen(onClose: () -> Unit, onSaved: (String) -> Unit, vm: BoxFormViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(ui.saved) { if (ui.saved) onSaved(vm.boxId) }
    ui.capturing?.let { kind ->
        BackHandler { vm.cancelCapture() }
        CameraCapture(
            title = "Foto ${kind.label.lowercase()}",
            userName = vm.userName,
            contextLabel = "KOTAK · ${kind.label.uppercase()}",
            mediaId = ui.captureId,
            locate = vm::currentFix,
            onClose = vm::cancelCapture,
            onCaptured = { p, fix -> vm.onCaptured(kind, ui.captureId, p, fix) },
        )
        return
    }
    val firstStep = if (vm.isEdit) 2 else 1
    BackHandler(enabled = ui.step > firstStep) { vm.back() }
    PermissionGate(
        LOCATION,
        title = "Izinkan lokasi",
        reason = "Lokasi dipakai untuk menandai titik kotak amal di peta, supaya tim lain bisa menemukannya. Lokasi hanya diambil saat Anda mendata kotak.",
        onCancel = onClose,
    ) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
            TopBar(if (vm.isEdit) "Ubah kotak" else "Tambah kotak", onBack = { if (ui.step > firstStep) vm.back() else onClose() })
            StepHeader(ui.step, vm.isEdit)
            when (ui.step) {
                1 -> LocationStep(ui, vm)
                2 -> DataStep(ui, vm)
                else -> PhotoStep(ui, vm)
            }
        }
    }
}

@Composable
private fun StepHeader(step: Int, edit: Boolean) {
    val total = if (edit) 2 else 3
    val index = if (edit) step - 1 else step
    val title = when (step) { 1 -> "Tentukan lokasi kotak"; 2 -> "Isi data tempat"; else -> "Foto kotak dan tempatnya" }
    Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Langkah $index dari $total", style = MaterialTheme.typography.bodySmall, color = Navy400)
        Text(title, style = MaterialTheme.typography.titleLarge, color = Navy800)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i < index) Navy800 else Slate200, RoundedCornerShape(2.dp))) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LocationStep(ui: BoxFormUi, vm: BoxFormViewModel) {
    val f = ui.form
    // Dipanggil di dalam PermissionGate: izin lokasi sudah ada.
    LaunchedEffect(Unit) { if (f.lat == null && !ui.locating) vm.locate() }
    var mapFailed by remember { mutableStateOf(false) }
    val showMap = !mapFailed && f.lat != null && f.lng != null
    Box(Modifier.weight(1f).fillMaxWidth()) {
        if (showMap) {
            PinPickerMap(f.lat!!, f.lng!!, onMove = vm::setPin, onFail = { mapFailed = true }, modifier = Modifier.fillMaxSize())
            Icon(Icons.Outlined.GpsFixed, "Titik kotak", tint = Red600, modifier = Modifier.align(Alignment.Center).size(36.dp))
        } else {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardBox {
                    Text("Titik kotak", style = MaterialTheme.typography.titleMedium)
                    if (ui.locating && f.lat == null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Mencari lokasi GPS…", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else if (f.lat != null && f.lng != null) {
                        Text("%.6f, %.6f".format(Locale.US, f.lat, f.lng), style = MaterialTheme.typography.bodyLarge, fontFamily = JetBrainsMono)
                        f.accuracyM?.let { Text("Akurasi GPS ±${it.roundToInt()} m", style = MaterialTheme.typography.bodyMedium, color = Navy800) }
                    }
                    Text("Berdirilah di dekat kotak saat mengambil lokasi.", style = MaterialTheme.typography.bodySmall, color = Slate500)
                }
            }
        }
        if (showMap) f.accuracyM?.let {
            Row(
                Modifier.padding(12.dp).background(Color.White, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 6.dp).align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.GpsFixed, null, Modifier.size(16.dp), tint = Navy800)
                Text("Akurasi GPS ±${it.roundToInt()} m", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    BottomActions {
        ui.locationError?.let { Banner(it) }
        if ((ui.form.accuracyM ?: 0.0) > 30) Banner("Akurasi masih kurang tepat (±${ui.form.accuracyM!!.roundToInt()} m). Tunggu sebentar di tempat terbuka lalu tekan Pakai lokasi saya.", icon = Icons.Outlined.WarningAmber)
        if (ui.isMock) Banner("Lokasi palsu terdeteksi. Data tetap tersimpan tetapi ditandai untuk dicek admin.", icon = Icons.Outlined.WarningAmber)
        if (showMap) Text("Geser peta sampai pin tepat di posisi kotak.", style = MaterialTheme.typography.bodySmall, color = Slate500)
        SecondaryButton(if (ui.locating) "Mencari lokasi…" else "Pakai lokasi saya", vm::locate, icon = Icons.Outlined.GpsFixed, enabled = !ui.locating)
        PrimaryButton("Simpan lokasi", vm::confirmLocation, enabled = ui.form.lat != null, loading = ui.locating && ui.form.lat != null, icon = Icons.Outlined.Check)
    }
    if (ui.showDuplicate) DuplicateSheet(ui, vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DuplicateSheet(ui: BoxFormUi, vm: BoxFormViewModel) {
    var reason by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = vm::dismissDuplicate, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mungkin kotak ini sudah terdata", style = MaterialTheme.typography.titleLarge, color = Navy800)
            Banner("Ada ${ui.nearby.size} kotak aktif dalam ${ui.radiusM} m dari titik ini. Pastikan ini bukan kotak yang sama.", icon = Icons.Outlined.WarningAmber)
            ui.nearby.forEach {
                Column {
                    Text(it.placeName, style = MaterialTheme.typography.titleMedium)
                    Text("${it.code} · ${it.distanceM} m dari titik ini", style = MaterialTheme.typography.bodySmall, color = Slate500)
                }
            }
            LabeledField("Alasan tetap menyimpan", reason, { reason = it }, helper = "Wajib diisi bila tetap menyimpan. Contoh: kotak kedua di toko sebelah.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Batal", vm::dismissDuplicate, Modifier.weight(1f))
                androidx.compose.material3.Button(
                    onClick = { vm.keepDespiteDuplicate(reason) },
                    enabled = reason.isNotBlank(),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = MaterialTheme.shapes.small,
                ) { Text("Tetap simpan") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.DataStep(ui: BoxFormUi, vm: BoxFormViewModel) {
    val f = ui.form
    val areas by vm.areas.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (ui.offlineCheck) Banner("Tanpa sinyal. Cek kotak terdekat dan alamat otomatis dilakukan saat data terkirim.")
        LabeledField("Nama tempat *", f.placeName, { v -> vm.edit { it.copy(placeName = v) } }, helper = "Nama toko, masjid, atau tempat kotak dipasang.", error = ui.errors["placeName"])
        LabeledField(
            if (f.addressFromGoogle) "Alamat (otomatis, bisa diubah)" else "Alamat",
            f.address, { v -> vm.edit { it.copy(address = v, addressFromGoogle = false) } },
            helper = if (f.addressFromGoogle) "Diisi otomatis dari peta. Ubah bila kurang tepat." else null, singleLine = false,
        )
        LabeledField("Patokan", f.landmark, { v -> vm.edit { it.copy(landmark = v) } }, helper = "Membantu petugas lain menemukan kotak.")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Area *", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Box {
                OutlinedTextField(
                    value = areas.firstOrNull { it.id == f.areaId }?.let { "${it.name} (${it.code})" } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    placeholder = { Text("Pilih area", color = Slate500) },
                    isError = ui.errors["area"] != null,
                    trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
                    shape = MaterialTheme.shapes.small,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.matchParentSize().clickable(onClickLabel = "Pilih area") { open = true })
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    areas.forEach { a ->
                        DropdownMenuItem(text = { Text("${a.name} (${a.code})") }, onClick = { vm.edit { it.copy(areaId = a.id) }; open = false })
                    }
                }
            }
            val err = ui.errors["area"] ?: if (areas.isEmpty()) "Belum ada daftar area. Pastikan ada sinyal; bila tetap kosong, minta admin menambah area di web." else null
            val area = areas.firstOrNull { it.id == f.areaId }
            Text(
                err ?: if (!vm.isEdit && area != null && f.code.isBlank()) "Kode kotak dibuat otomatis: JA-${area.code}-…" else " ",
                style = MaterialTheme.typography.bodySmall, color = if (err != null) MaterialTheme.colorScheme.error else Slate500,
            )
        }
        if (!vm.isEdit) {
            LabeledField("Kode lama (bila ada)", f.code, { v -> vm.edit { it.copy(code = v.uppercase()) } }, helper = "Isi bila kotak sudah punya kode di catatan kertas. Kosongkan untuk kode otomatis.")
        }
        LabeledField("Nama PIC tempat", f.picName, { v -> vm.edit { it.copy(picName = v) } })
        LabeledField("No. HP PIC", f.picPhone, { v -> vm.edit { it.copy(picPhone = v) } }, keyboard = KeyboardType.Phone)
        LabeledField("Target diambil setiap (hari)", f.targetIntervalDays, { v -> vm.edit { it.copy(targetIntervalDays = v.filter(Char::isDigit).take(3)) } }, keyboard = KeyboardType.Number, error = ui.errors["target"], helper = "Opsional.")
        LabeledField("Catatan", f.notes, { v -> vm.edit { it.copy(notes = v) } }, singleLine = false)
    }
    BottomActions { PrimaryButton("Lanjut ke foto", vm::toPhotos, icon = Icons.Outlined.PhotoCamera) }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PhotoStep(ui: BoxFormUi, vm: BoxFormViewModel) {
    val kinds = PhotoKind.entries
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        kinds.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { k -> PhotoTile(k, ui.photos[k.name]?.mediaId, Modifier.weight(1f)) { vm.startCapture(k) } }
            }
        }
        Banner("Tanpa sinyal pun bisa. Kotak disimpan di HP dan dikirim otomatis saat ada sinyal.", icon = Icons.Outlined.CloudOff, bg = Navy100, fg = Navy800)
    }
    BottomActions {
        val missing = vm.missingRequired
        Text(
            if (missing == 0) "Foto wajib lengkap" else "${2 - missing} dari 2 foto wajib sudah diambil",
            style = MaterialTheme.typography.bodySmall, color = Slate500, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        PrimaryButton(if (vm.isEdit) "Simpan perubahan" else "Simpan kotak", vm::save, enabled = missing == 0, loading = ui.saving, icon = Icons.Outlined.Check)
    }
}

@Composable
private fun PhotoTile(kind: PhotoKind, mediaId: String?, modifier: Modifier, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier.aspectRatio(1f).clip(shape).clickable(onClick = onClick)
            .then(if (mediaId == null) Modifier.background(Color.White).border(1.5.dp, Navy400, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (mediaId != null) {
            BoxPhoto(mediaId, Modifier.fillMaxSize(), contentDescription = kind.label)
            Text(
                "${kind.label.uppercase()} · ketuk untuk ganti",
                Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Navy950.copy(alpha = 0.7f)).padding(6.dp),
                color = Color.White, style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Outlined.AddAPhoto, null, tint = Navy800)
                Text(kind.label + if (kind.required) " *" else "", style = MaterialTheme.typography.bodyMedium, color = Navy800)
                Text(if (kind.required) "Wajib" else "Opsional", style = MaterialTheme.typography.bodySmall, color = if (kind.required) Amber800 else Slate500)
            }
        }
    }
}


package id.jejakamanah.feature.bank

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.camera.importImage
import id.jejakamanah.core.format.ThousandsTransformation
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.format.formatRupiah
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.location.LocationProvider
import id.jejakamanah.core.sync.GALLERY_KIND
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
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.remote.api.models.BankAccountDto
import id.jejakamanah.data.remote.api.models.BankDepositDto
import id.jejakamanah.data.remote.api.models.MyBatchDto
import id.jejakamanah.data.repository.CustodyRepository
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.feature.auth.SecureScreen
import id.jejakamanah.feature.camera.CameraCapture
import id.jejakamanah.feature.common.EvidenceSlot
import id.jejakamanah.feature.common.MonoText
import id.jejakamanah.feature.common.TotpField
import id.jejakamanah.feature.common.localPhoto
import id.jejakamanah.feature.trip.me
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- M22 Setor ke bank

data class DepositUi(
    val loading: Boolean = true,
    val loadError: String? = null,
    val step: Int = 1,
    val batches: List<MyBatchDto> = emptyList(),
    val selected: Set<String> = emptySet(),
    val accounts: List<BankAccountDto> = emptyList(),
    val accountId: String? = null,
    val date: String = LocalDate.now(ZoneId.of("Asia/Jakarta")).toString(),
    val amount: String = "",
    val reason: String = "",
    val capturing: String? = null, // purpose yang sedang difoto
    val captureId: String = "",
    val slipId: String? = null,
    val mutationId: String? = null,
    val totp: String = "",
    val attemptId: String = uuid7(),
    val sending: Boolean = false,
    val error: String? = null,
    val done: BankDepositDto? = null,
) {
    val batchesTotal get() = batches.filter { it.id in selected }.sumOf { it.currentAmount }
    val amountValue get() = amount.toLongOrNull()
    val account get() = accounts.firstOrNull { it.id == accountId }
}

@HiltViewModel
class DepositViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val custody: CustodyRepository,
    private val finance: FinanceRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    private val preselect: String? = handle["batch"]
    val me get() = session.me()
    private val _ui = MutableStateFlow(DepositUi())
    val ui = _ui.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, loadError = null) }
        runCatching { custody.me() to custody.bankAccounts().filter { it.isActive } }
            .onSuccess { (d, accounts) ->
                val held = d.batches.filter { it.status == MyBatchDto.Status.HELD }
                val sel = if (preselect != null && held.any { it.id == preselect }) setOf(preselect) else held.map { it.id }.toSet()
                _ui.update {
                    it.copy(
                        loading = false, batches = held, selected = sel, accounts = accounts, accountId = accounts.singleOrNull()?.id,
                        amount = held.filter { b -> b.id in sel }.sumOf { b -> b.currentAmount }.toString(),
                    )
                }
            }
            .onFailure { e -> _ui.update { it.copy(loading = false, loadError = e.userMessage()) } }
    }

    fun toggle(id: String) = _ui.update { u ->
        val sel = if (id in u.selected) u.selected - id else u.selected + id
        u.copy(selected = sel, amount = u.batches.filter { it.id in sel }.sumOf { it.currentAmount }.toString(), error = null)
    }
    fun edit(f: (DepositUi) -> DepositUi) = _ui.update { f(it).copy(error = null) }
    fun startCapture(purpose: String) = _ui.update { it.copy(capturing = purpose, captureId = uuid7()) }
    fun cancelCapture() = _ui.update { it.copy(capturing = null) }
    suspend fun locate(): GeoFix? = location.current()
    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val u = _ui.value
        val purpose = u.capturing ?: return
        viewModelScope.launch {
            finance.savePhoto(localPhoto(u.captureId, "deposit", purpose, p, fix))
            _ui.update { if (purpose == "BANK_SLIP") it.copy(capturing = null, slipId = u.captureId) else it.copy(capturing = null, mutationId = u.captureId) }
        }
    }

    /** BR-24: tangkapan layar mutasi boleh dari galeri. */
    fun onGalleryPicked(uri: Uri) = viewModelScope.launch {
        val id = uuid7()
        runCatching {
            val p = withContext(Dispatchers.IO) { importImage(ctx, uri, File(ctx.filesDir, "media/$id.jpg")) }
            finance.savePhoto(localPhoto(id, "deposit", "BANK_MUTATION", p, null).copy(kind = GALLERY_KIND))
        }
            .onSuccess { _ui.update { it.copy(mutationId = id, error = null) } }
            .onFailure { _ui.update { it.copy(error = "Gambar tidak bisa dibaca. Pilih tangkapan layar lain.") } }
    }

    fun next() {
        val u = _ui.value
        val err = when (u.step) {
            1 -> when {
                u.selected.isEmpty() -> "Pilih minimal satu setoran."
                u.accountId == null -> "Pilih rekening tujuan."
                runCatching { LocalDate.parse(u.date) }.isFailure -> "Tulis tanggal setor dengan format TTTT-BB-HH, misalnya 2026-12-23."
                (u.amountValue ?: 0) <= 0 -> "Isi jumlah yang disetor lebih dari Rp 0."
                u.amountValue != u.batchesTotal && u.reason.isBlank() -> "Jumlah berbeda dari total setoran. Tulis alasannya." // BR-20
                else -> null
            }
            2 -> when {
                u.slipId == null -> "Foto slip setoran wajib diambil." // BR-19
                u.mutationId == null -> "Tangkapan layar mutasi rekening wajib dilampirkan."
                else -> null
            }
            else -> null
        }
        _ui.update { if (err != null) it.copy(error = err) else it.copy(step = it.step + 1, error = null) }
    }

    fun back() = _ui.update { it.copy(step = (it.step - 1).coerceAtLeast(1), error = null) }

    fun submit() {
        val u = _ui.value
        if (u.totp.length != 6 || u.sending) return
        _ui.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            runCatching {
                custody.createDeposit(
                    u.attemptId, u.selected.toList(), u.accountId!!, u.date, u.amountValue!!, u.slipId!!, u.mutationId!!,
                    u.reason.takeIf { u.amountValue != u.batchesTotal }, null, u.totp,
                )
            }
                .onSuccess { d -> _ui.update { it.copy(sending = false, done = d, step = 4) } }
                .onFailure { e -> _ui.update { it.copy(sending = false, totp = "", error = e.userMessage()) } }
        }
    }
}

@Composable
fun DepositScreen(onClose: () -> Unit, onOpen: (String) -> Unit, onSetupTotp: () -> Unit, vm: DepositViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val me = vm.me ?: return
    ui.capturing?.let { purpose ->
        CameraCapture(
            if (purpose == "BANK_SLIP") "Foto slip setoran" else "Foto layar mutasi", me.fullName, "SETOR BANK",
            ui.captureId, vm::locate, vm::cancelCapture, vm::onCaptured,
        )
        return
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::onGalleryPicked) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar(if (ui.step <= 3) "Setor ke bank · Langkah ${ui.step} dari 3" else "Setor ke bank", onBack = if (ui.step in 2..3) vm::back else onClose)
        when {
            ui.loading -> LoadingState()
            ui.loadError != null -> ErrorState(ui.loadError ?: "", { vm.load() })
            !me.totpEnabled -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Banner("Setoran bank memakai kode keamanan. Pasang Google Authenticator dulu.", icon = Icons.Outlined.ErrorOutline)
                PrimaryButton("Pasang kode keamanan", onSetupTotp)
            }
            ui.batches.isEmpty() && ui.done == null -> EmptyState("Tidak ada dana untuk disetor", "Setoran yang sudah Anda terima akan muncul di sini.")
            ui.accounts.isEmpty() && ui.done == null -> EmptyState("Belum ada rekening tujuan", "Minta super admin menambahkan rekening di web (Data master).")
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (ui.step) {
                        1 -> {
                            Text("Setoran yang disetor", style = MaterialTheme.typography.titleMedium)
                            ui.batches.forEach { b ->
                                Row(Modifier.fillMaxWidth().clickable { vm.toggle(b.id) }, verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(b.id in ui.selected, { vm.toggle(b.id) })
                                    MonoText(b.code, Modifier.weight(1f))
                                    Text(formatRupiah(b.currentAmount), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text("Rekening tujuan", style = MaterialTheme.typography.titleMedium)
                            ui.accounts.forEach { a ->
                                Row(Modifier.fillMaxWidth().clickable { vm.edit { it.copy(accountId = a.id) } }, verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(ui.accountId == a.id, { vm.edit { it.copy(accountId = a.id) } })
                                    Column {
                                        Text("${a.bankName} · ${a.accountNumber}", style = MaterialTheme.typography.bodyLarge)
                                        Text("a.n. ${a.accountHolder}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                                    }
                                }
                            }
                            LabeledField("Tanggal setor", ui.date, { v -> vm.edit { it.copy(date = v.take(10)) } }, helper = "Format TTTT-BB-HH, sesuai tanggal di slip.")
                            LabeledField(
                                "Jumlah disetor (Rp)", ui.amount, { v -> vm.edit { it.copy(amount = v.filter(Char::isDigit).take(13)) } },
                                keyboard = KeyboardType.Number, visualTransformation = ThousandsTransformation,
                                helper = "Total setoran terpilih ${formatRupiah(ui.batchesTotal)}.",
                            )
                            if (ui.amountValue != null && ui.amountValue != ui.batchesTotal) {
                                LabeledField("Alasan jumlah berbeda", ui.reason, { v -> vm.edit { it.copy(reason = v.take(500)) } }, singleLine = false)
                            }
                        }
                        2 -> {
                            EvidenceSlot("Foto slip setoran", ui.slipId, required = true, onTake = { vm.startCapture("BANK_SLIP") }, helper = "Foto slip dari teller atau struk ATM dengan kamera aplikasi.")
                            EvidenceSlot("Mutasi rekening", ui.mutationId, required = true, onTake = { vm.startCapture("BANK_MUTATION") }, helper = "Foto layar mutasi, atau pilih tangkapan layar dari galeri.")
                            SecondaryButton("Pilih tangkapan layar dari galeri", { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, icon = Icons.Outlined.PhotoLibrary)
                        }
                        3 -> {
                            Text("Anda akan mencatat setoran bank", style = MaterialTheme.typography.bodyLarge)
                            Text(formatRupiah(ui.amountValue ?: 0), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
                            Text("ke ${ui.account?.bankName} ${ui.account?.accountNumber}, ${ui.selected.size} setoran, tanggal ${ui.date}.", style = MaterialTheme.typography.bodyLarge)
                            Text("Super admin akan memeriksa slip dan mutasinya.", style = MaterialTheme.typography.bodyMedium, color = Slate700)
                            TotpField(ui.totp, { v -> vm.edit { it.copy(totp = v) } })
                        }
                        else -> ui.done?.let { d ->
                            Banner("Setoran ${d.code} tercatat. Menunggu verifikasi super admin.", icon = Icons.Outlined.CheckCircle, bg = Green100, fg = Green800)
                            PrimaryButton("Lihat setoran", { onOpen(d.id) })
                        }
                    }
                    ui.error?.let { Banner(it, icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800) }
                }
                if (ui.step <= 3) {
                    BottomActions {
                        if (ui.step < 3) PrimaryButton("Lanjut", vm::next)
                        else PrimaryButton("Simpan setoran", vm::submit, loading = ui.sending, enabled = ui.totp.length == 6)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Detail setoran bank

@HiltViewModel
class DepositDetailViewModel @Inject constructor(handle: SavedStateHandle, private val custody: CustodyRepository) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    private val _ui = MutableStateFlow<Pair<BankDepositDto?, String?>>(null to null)
    val ui = _ui.asStateFlow()
    init { load() }
    fun load() = viewModelScope.launch {
        _ui.value = null to null
        runCatching { custody.deposit(id) }
            .onSuccess { _ui.value = it to null }
            .onFailure { _ui.value = null to it.userMessage() }
    }
}

@Composable
fun DepositDetailScreen(onBack: () -> Unit, onBatch: (String) -> Unit, vm: DepositDetailViewModel = hiltViewModel()) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val (d, error) = state
    SecureScreen()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar(d?.code?.let { "Setoran bank $it" } ?: "Setoran bank", onBack = onBack)
        when {
            d == null && error == null -> LoadingState()
            d == null -> ErrorState(error ?: "", { vm.load() })
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardBox {
                    when (d.status) {
                        BankDepositDto.Status.VERIFIED -> Pill("Terverifikasi", Green100, Green800, Icons.Outlined.CheckCircle)
                        BankDepositDto.Status.NEEDS_REVISION -> Pill("Perlu perbaikan", Red100, Red800, Icons.Outlined.ErrorOutline)
                        else -> Pill("Menunggu verifikasi", Amber100, Amber800, Icons.Outlined.HourglassTop)
                    }
                    Text(formatRupiah(d.amount), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
                    Text("${d.bankAccount.bankName} · ${d.bankAccount.accountNumber}", style = MaterialTheme.typography.bodyLarge)
                    Text("Disetor ${d.depositedAt} oleh ${d.createdBy.fullName}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    if (d.amount != d.batchesTotal) Text("Total setoran ${formatRupiah(d.batchesTotal)}. Alasan: ${d.differenceReason ?: "-"}", style = MaterialTheme.typography.bodyMedium, color = Amber800)
                }
                d.revisionReason?.let {
                    Banner("Perlu diperbaiki: $it. Dana kembali ke Anda; buat setoran baru dengan bukti yang benar.", icon = Icons.Outlined.ErrorOutline, bg = Red100, fg = Red800)
                }
                d.verifiedBy?.let { v -> Text("Diverifikasi ${v.fullName}${d.verifiedAt?.let { ", ${formatDateTime(it.toInstant())}" } ?: ""}", style = MaterialTheme.typography.bodyMedium) }
                d.items.forEach { i ->
                    Row(Modifier.fillMaxWidth().clickable { onBatch(i.batchId) }.padding(vertical = 4.dp)) {
                        MonoText(i.batchCode, Modifier.weight(1f))
                        Text(formatRupiah(i.amount))
                    }
                }
                Text("Slip setoran", style = MaterialTheme.typography.titleMedium)
                BoxPhoto(d.slipMediaId, Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium), thumb = false, contentDescription = "Slip setoran")
                Text("Mutasi rekening", style = MaterialTheme.typography.titleMedium)
                BoxPhoto(d.mutationMediaId, Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium), thumb = false, contentDescription = "Mutasi rekening")
            }
        }
    }
}

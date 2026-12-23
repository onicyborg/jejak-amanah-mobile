package id.jejakamanah.feature.cash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.location.LocationProvider
import id.jejakamanah.core.network.ApiException
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.remote.api.models.BatchDetailDto
import id.jejakamanah.data.remote.api.models.CashMeDto
import id.jejakamanah.data.remote.api.models.CashTransferDto
import id.jejakamanah.data.remote.api.models.GalleryItemDto
import id.jejakamanah.data.remote.api.models.PersonDto
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.feature.common.localPhoto
import id.jejakamanah.feature.trip.me
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- M15 Kas lapangan

data class CashUi(
    val loading: Boolean = true,
    val data: CashMeDto? = null,
    val gallery: List<GalleryItemDto> = emptyList(),
    val people: List<PersonDto> = emptyList(),
    val error: String? = null,
    val sending: Boolean = false,
    val message: String? = null,
    val responding: CashTransferDto? = null,
    val capturing: Boolean = false,
    val captureId: String = uuid7(),
    val transferPhotoId: String? = null,
)

@HiltViewModel
class CashViewModel @Inject constructor(
    private val finance: FinanceRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
) : ViewModel() {
    val me get() = session.me()
    private val _ui = MutableStateFlow(CashUi())
    val ui = _ui.asStateFlow()

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = it.data == null, error = null) }
        runCatching {
            val d = finance.cashMe()
            val g = d.cycle?.let { finance.gallery(it.id) } ?: emptyList()
            d to g
        }.onSuccess { (d, g) -> _ui.update { it.copy(loading = false, data = d, gallery = g) } }
            .onFailure { e -> _ui.update { it.copy(loading = false, error = e.userMessage()) } }
    }

    fun loadPeople() = viewModelScope.launch {
        runCatching { finance.handoverPeople() }.onSuccess { p -> _ui.update { it.copy(people = p.filter { x -> x.id != me?.id }) } }
    }

    /** FR-CASH-004: minta rekan menerima seluruh kas lapangan saya. */
    fun requestTransfer(toUserId: String, note: String?) = act("Permintaan terkirim. Menunggu rekan menerima.") {
        finance.requestTransfer(_ui.value.data!!.cycle!!.id, toUserId, note)
    }

    fun openRespond(t: CashTransferDto?) = _ui.update { it.copy(responding = t, transferPhotoId = null) }
    fun startCapture() = _ui.update { it.copy(capturing = true, captureId = uuid7()) }
    fun cancelCapture() = _ui.update { it.copy(capturing = false) }
    suspend fun locate(): GeoFix? = location.current()
    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val id = _ui.value.captureId
        viewModelScope.launch {
            finance.savePhoto(localPhoto(id, "cash-transfer", "CASH_TRANSFER", p, fix))
            _ui.update { it.copy(capturing = false, transferPhotoId = id) }
        }
    }

    fun respond(accept: Boolean, note: String?) {
        val t = _ui.value.responding ?: return
        act(if (accept) "Kas diterima dan tercatat atas nama Anda." else "Permintaan ditolak.") {
            finance.respondTransfer(t.eventId, accept, _ui.value.transferPhotoId, location.current(), note)
            _ui.update { it.copy(responding = null) }
        }
    }

    fun ackMessage() = _ui.update { it.copy(message = null) }

    private fun act(success: String, block: suspend () -> Unit) = viewModelScope.launch {
        _ui.update { it.copy(sending = true) }
        runCatching { block() }
            .onSuccess { _ui.update { it.copy(sending = false, message = success) }; load() }
            .onFailure { e -> _ui.update { it.copy(sending = false, message = e.userMessage()) } }
    }
}

// ---------------------------------------------------------------- M16 Penghitungan

/** Pecahan uang yang bisa diisi (FR-CNT-003); `coins` = total uang logam dalam rupiah. */
val DENOMINATIONS = listOf(100_000L, 50_000L, 20_000L, 10_000L, 5_000L, 2_000L, 1_000L)

data class CountingUi(
    val step: Int = 1,
    val loading: Boolean = true,
    val cycleId: String? = null,
    val tripCount: Int = 0,
    val boxCount: Int = 0,
    val canCount: Boolean = false,
    val blockedReason: String? = null,
    val amount: String = "",
    val useDenominations: Boolean = false,
    val sheets: Map<Long, String> = emptyMap(),
    val coins: String = "",
    val photoId: String? = null,
    val capturing: Boolean = false,
    val captureId: String = uuid7(),
    val witnesses: List<PersonDto> = emptyList(),
    val witnessId: String? = null,
    val note: String = "",
    val totp: String = "",
    val attemptId: String = uuid7(),
    val sending: Boolean = false,
    val error: String? = null,
    val awaitingWitness: String? = null,
    val witnessName: String? = null,
    val batch: BatchDetailDto? = null,
    val expired: Boolean = false,
) {
    val amountValue: Long? get() = amount.filter(Char::isDigit).toLongOrNull()
    val denominationTotal: Long get() = sheets.entries.sumOf { (k, v) -> k * (v.toLongOrNull() ?: 0) } + (coins.filter(Char::isDigit).toLongOrNull() ?: 0)
}

@HiltViewModel
class CountingViewModel @Inject constructor(
    private val finance: FinanceRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
) : ViewModel() {
    val me get() = session.me()
    private val _ui = MutableStateFlow(CountingUi())
    val ui = _ui.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, error = null) }
        runCatching { finance.cashMe() to runCatching { finance.handoverPeople() }.getOrDefault(emptyList()) }
            .onSuccess { (d, people) ->
                val c = d.cycle
                val reason = when {
                    c == null || c.tripCount == 0 -> "Kas lapangan Anda masih kosong."
                    c.activeTripCount > 0 -> "Masih ada perjalanan yang belum selesai. Selesaikan dulu sebelum menghitung."
                    c.pendingTransfer != null -> "Kas sedang dalam proses pindah ke rekan. Tunggu sampai selesai."
                    !c.canCount -> "Kas lapangan belum bisa dihitung sekarang."
                    else -> null
                }
                _ui.update {
                    it.copy(
                        loading = false, cycleId = c?.id, tripCount = c?.tripCount ?: 0, boxCount = c?.boxCount ?: 0,
                        canCount = reason == null, blockedReason = reason, witnesses = people.filter { p -> p.id != me?.id },
                    )
                }
            }
            .onFailure { e -> _ui.update { it.copy(loading = false, error = e.userMessage()) } }
    }

    fun edit(f: (CountingUi) -> CountingUi) = _ui.update { f(it).copy(error = null) }
    fun startCapture() = _ui.update { it.copy(capturing = true, captureId = uuid7()) }
    fun cancelCapture() = _ui.update { it.copy(capturing = false) }
    suspend fun locate(): GeoFix? = location.current()
    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val id = _ui.value.captureId
        viewModelScope.launch {
            finance.savePhoto(localPhoto(id, _ui.value.cycleId ?: "counting", "COUNTING", p, fix))
            _ui.update { it.copy(capturing = false, photoId = id) }
        }
    }

    fun next() {
        val u = _ui.value
        val err = when (u.step) {
            1 -> when {
                (u.amountValue ?: 0) <= 0 -> "Isi jumlah uang bersih lebih dari Rp 0." // BR-10
                u.useDenominations && u.denominationTotal != u.amountValue -> "Total rincian pecahan belum sama dengan jumlah uang."
                else -> null
            }
            2 -> if (u.photoId == null) "Foto uang hasil penghitungan wajib diambil." else null
            else -> null
        }
        _ui.update { if (err != null) it.copy(error = err) else it.copy(step = it.step + 1, error = null) }
    }

    fun back() = _ui.update { it.copy(step = (it.step - 1).coerceAtLeast(1), error = null) }

    fun submit() {
        val u = _ui.value
        if (u.totp.length != 6) {
            _ui.update { it.copy(error = "Isi 6 angka kode keamanan.") }
            return
        }
        _ui.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            runCatching {
                val denoms = if (u.useDenominations) {
                    u.sheets.mapNotNull { (k, v) -> v.toLongOrNull()?.takeIf { it > 0 }?.let { k.toString() to it } }.toMap() +
                        listOfNotNull(u.coins.filter(Char::isDigit).toLongOrNull()?.takeIf { it > 0 }?.let { "coins" to it })
                } else null
                finance.count(u.attemptId, u.cycleId!!, u.amountValue!!, denoms, u.photoId!!, u.witnessId, u.note, u.totp)
            }.onSuccess { r ->
                when (r.status.value) {
                    "DONE" -> _ui.update { it.copy(sending = false, batch = r.batch, step = 5) }
                    "AWAITING_WITNESS" -> {
                        _ui.update { it.copy(sending = false, awaitingWitness = r.id, witnessName = r.witness?.fullName, step = 5) }
                        pollWitness(r.id)
                    }
                    else -> _ui.update { it.copy(sending = false, expired = true, step = 5) }
                }
            }.onFailure { e ->
                // Kode keamanan sudah terpakai/salah: kosongkan supaya diisi ulang; percobaan baru = Idempotency-Key baru.
                val code = (e as? ApiException)?.code
                _ui.update {
                    it.copy(
                        sending = false, error = e.userMessage(), totp = "",
                        attemptId = if (code != null && code.startsWith("TOTP")) uuid7() else it.attemptId,
                    )
                }
            }
        }
    }

    /** Menunggu saksi memasukkan kodenya (FR-CNT-004). Batas 30 menit di server. */
    private fun pollWitness(id: String) = viewModelScope.launch {
        while (true) {
            delay(5000)
            val r = runCatching { finance.counting(id) }.getOrNull() ?: continue
            when (r.status.value) {
                "DONE" -> { _ui.update { it.copy(batch = r.batch, awaitingWitness = null) }; return@launch }
                "EXPIRED" -> { _ui.update { it.copy(expired = true, awaitingWitness = null) }; return@launch }
            }
        }
    }
}

// ---------------------------------------------------------------- Saksi penghitungan

data class WitnessUi(val totp: String = "", val sending: Boolean = false, val error: String? = null, val done: BatchDetailDto? = null)

@HiltViewModel
class WitnessViewModel @Inject constructor(handle: androidx.lifecycle.SavedStateHandle, private val finance: FinanceRepository) : ViewModel() {
    val countingId: String = checkNotNull(handle["id"])
    private val _ui = MutableStateFlow(WitnessUi())
    val ui = _ui.asStateFlow()
    fun onCode(v: String) = _ui.update { it.copy(totp = v, error = null) }
    fun submit() = viewModelScope.launch {
        _ui.update { it.copy(sending = true, error = null) }
        runCatching { finance.witnessConfirm(countingId, _ui.value.totp) }
            .onSuccess { r -> _ui.update { it.copy(sending = false, done = r.batch) } }
            .onFailure { e -> _ui.update { it.copy(sending = false, error = e.userMessage(), totp = "") } }
    }
}

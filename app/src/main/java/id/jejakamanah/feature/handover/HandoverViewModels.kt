package id.jejakamanah.feature.handover

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.location.LocationProvider
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.remote.api.models.HandoverDto
import id.jejakamanah.data.remote.api.models.MyBatchDto
import id.jejakamanah.data.remote.api.models.PersonDto
import id.jejakamanah.data.remote.api.models.RespondHandoverDto
import id.jejakamanah.data.repository.CustodyRepository
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.feature.common.localPhoto
import id.jejakamanah.feature.trip.me
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- M19 Serahkan dana

data class GiveUi(
    val loading: Boolean = true,
    val step: Int = 1,
    val batches: List<MyBatchDto> = emptyList(),
    val selected: Set<String> = emptySet(),
    val receivers: List<PersonDto> = emptyList(),
    val receiverId: String? = null,
    val capturing: Boolean = false,
    val captureId: String = "",
    val photoId: String? = null,
    val totp: String = "",
    val attemptId: String = uuid7(),
    val sending: Boolean = false,
    val error: String? = null,
    val loadError: String? = null,
    val done: HandoverDto? = null,
) {
    val total get() = batches.filter { it.id in selected }.sumOf { it.currentAmount }
    val receiver get() = receivers.firstOrNull { it.id == receiverId }
}

@HiltViewModel
class GiveHandoverViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val custody: CustodyRepository,
    private val finance: FinanceRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
) : ViewModel() {
    private val preselect: String? = handle["batch"]
    val me get() = session.me()
    private val _ui = MutableStateFlow(GiveUi())
    val ui = _ui.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, loadError = null) }
        runCatching { custody.me() to custody.receivers() }
            .onSuccess { (d, people) ->
                val held = d.batches.filter { it.status == MyBatchDto.Status.HELD }
                _ui.update {
                    it.copy(
                        loading = false, batches = held, receivers = people.filter { p -> p.id != me?.id },
                        selected = if (preselect != null && held.any { b -> b.id == preselect }) setOf(preselect) else held.map { b -> b.id }.toSet(),
                    )
                }
            }
            .onFailure { e -> _ui.update { it.copy(loading = false, loadError = e.userMessage()) } }
    }

    fun toggle(id: String) = _ui.update { u -> u.copy(selected = if (id in u.selected) u.selected - id else u.selected + id, error = null) }
    fun pickReceiver(id: String) = _ui.update { it.copy(receiverId = id, error = null) }
    fun onCode(v: String) = _ui.update { it.copy(totp = v, error = null) }
    fun startCapture() = _ui.update { it.copy(capturing = true, captureId = uuid7()) }
    fun cancelCapture() = _ui.update { it.copy(capturing = false) }
    suspend fun locate(): GeoFix? = location.current()
    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val id = _ui.value.captureId
        viewModelScope.launch {
            finance.savePhoto(localPhoto(id, "handover", "HANDOVER_GIVE", p, fix))
            _ui.update { it.copy(capturing = false, photoId = id) }
        }
    }

    fun next() {
        val u = _ui.value
        val err = when (u.step) {
            1 -> when {
                u.selected.isEmpty() -> "Pilih minimal satu setoran yang akan diserahkan."
                u.receiverId == null -> "Pilih penerima dana."
                else -> null
            }
            2 -> if (u.photoId == null) "Foto uang saat diserahkan wajib diambil." else null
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
                val fix = location.current()
                custody.give(u.attemptId, u.selected.toList(), u.receiverId!!, u.photoId!!, fix, u.totp)
            }
                .onSuccess { h -> _ui.update { it.copy(sending = false, done = h, step = 4) } }
                .onFailure { e -> _ui.update { it.copy(sending = false, totp = "", error = e.userMessage()) } }
        }
    }
}

// ---------------------------------------------------------------- M20 Terima dana / M21 Tanda terima

enum class Decision { ACCEPT, DISCREPANCY, REJECT }

data class HandoverUi(
    val loading: Boolean = true,
    val handover: HandoverDto? = null,
    val loadError: String? = null,
    val decision: Decision = Decision.ACCEPT,
    val received: Map<String, String> = emptyMap(),
    val reason: String = "",
    val capturing: Boolean = false,
    val captureId: String = "",
    val photoId: String? = null,
    val totp: String = "",
    val attemptId: String = uuid7(),
    val sending: Boolean = false,
    val error: String? = null,
    val opening: Boolean = false,
    val receiptUrl: String? = null,
) {
    val receivedTotal get() = handover?.items?.sumOf { received[it.batchId]?.toLongOrNull() ?: it.amountGiven } ?: 0
}

@HiltViewModel
class HandoverViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val custody: CustodyRepository,
    private val finance: FinanceRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    val me get() = session.me()
    private val _ui = MutableStateFlow(HandoverUi())
    val ui = _ui.asStateFlow()
    private var poll: Job? = null

    init { load() }

    fun load() = viewModelScope.launch {
        runCatching { custody.handover(id) }
            .onSuccess { h -> _ui.update { it.copy(loading = false, handover = h, loadError = null) }; keepFresh(h) }
            .onFailure { e -> _ui.update { it.copy(loading = false, loadError = if (it.handover == null) e.userMessage() else null) } }
    }

    /** Pemberi menunggu jawaban penerima, atau tanda terima masih dibuat: segarkan tiap 4 detik. */
    private fun keepFresh(h: HandoverDto) {
        val waiting = (h.status == HandoverDto.Status.PENDING && h.giver.id == me?.id) || h.receiptStatus == HandoverDto.ReceiptStatus.GENERATING
        if (!waiting) { poll?.cancel(); poll = null; return }
        if (poll?.isActive == true) return
        poll = viewModelScope.launch {
            while (isActive) {
                delay(4_000)
                val fresh = runCatching { custody.handover(id) }.getOrNull() ?: continue
                _ui.update { it.copy(handover = fresh) }
                val still = (fresh.status == HandoverDto.Status.PENDING && fresh.giver.id == me?.id) || fresh.receiptStatus == HandoverDto.ReceiptStatus.GENERATING
                if (!still) break
            }
        }
    }

    fun decide(d: Decision) = _ui.update { it.copy(decision = d, error = null) }
    fun setReceived(batchId: String, v: String) = _ui.update { it.copy(received = it.received + (batchId to v.filter(Char::isDigit).take(13)), error = null) }
    fun setReason(v: String) = _ui.update { it.copy(reason = v.take(500), error = null) }
    fun onCode(v: String) = _ui.update { it.copy(totp = v, error = null) }
    fun startCapture() = _ui.update { it.copy(capturing = true, captureId = uuid7()) }
    fun cancelCapture() = _ui.update { it.copy(capturing = false) }
    suspend fun locate(): GeoFix? = location.current()
    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val pid = _ui.value.captureId
        viewModelScope.launch {
            finance.savePhoto(localPhoto(pid, id, "HANDOVER_RECEIVE", p, fix))
            _ui.update { it.copy(capturing = false, photoId = pid) }
        }
    }

    fun submit() {
        val u = _ui.value
        val h = u.handover ?: return
        val err = when {
            u.decision != Decision.REJECT && u.photoId == null -> "Foto uang yang Anda terima wajib diambil."
            u.decision == Decision.DISCREPANCY && h.items.any { (u.received[it.batchId] ?: "").isEmpty() } -> "Isi jumlah yang Anda terima untuk setiap setoran."
            u.decision == Decision.DISCREPANCY && u.receivedTotal == h.totalAmount -> "Jumlah diterima sama dengan yang diserahkan. Pilih \"Terima, sesuai\"."
            u.decision != Decision.ACCEPT && u.reason.isBlank() -> "Tulis alasannya agar pemberi paham."
            u.totp.length != 6 -> "Isi 6 angka kode keamanan."
            else -> null
        }
        if (err != null) { _ui.update { it.copy(error = err) }; return }
        if (u.sending) return
        _ui.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            runCatching {
                val fix = location.current()
                val decision = when (u.decision) {
                    Decision.ACCEPT -> RespondHandoverDto.Decision.ACCEPT
                    Decision.DISCREPANCY -> RespondHandoverDto.Decision.ACCEPT_WITH_DISCREPANCY
                    Decision.REJECT -> RespondHandoverDto.Decision.REJECT
                }
                val items = if (u.decision == Decision.DISCREPANCY) h.items.associate { it.batchId to u.received.getValue(it.batchId).toLong() } else null
                custody.respond(u.attemptId, id, decision, items, u.reason.takeIf { u.decision != Decision.ACCEPT }, u.photoId.takeIf { u.decision != Decision.REJECT }, fix, u.totp)
            }
                .onSuccess { fresh -> _ui.update { it.copy(sending = false, handover = fresh, totp = "") }; keepFresh(fresh) }
                .onFailure { e -> _ui.update { it.copy(sending = false, totp = "", error = e.userMessage()) }; load() }
        }
    }

    fun cancel() = viewModelScope.launch {
        _ui.update { it.copy(sending = true, error = null) }
        runCatching { custody.cancel(id, null) }
            .onSuccess { fresh -> _ui.update { it.copy(sending = false, handover = fresh) }; keepFresh(fresh) }
            .onFailure { e -> _ui.update { it.copy(sending = false, error = e.userMessage()) } }
    }

    /** M21: alamat PDF tanda terima berlaku 5 menit; diminta saat tombol diketuk. */
    fun openReceipt() = viewModelScope.launch {
        _ui.update { it.copy(opening = true, error = null) }
        runCatching { custody.receiptUrl(id) }
            .onSuccess { r -> _ui.update { it.copy(opening = false, receiptUrl = r.url) } }
            .onFailure { e -> _ui.update { it.copy(opening = false, error = e.userMessage()) } }
    }

    fun receiptOpened() = _ui.update { it.copy(receiptUrl = null) }
}

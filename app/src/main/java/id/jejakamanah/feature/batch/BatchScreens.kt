package id.jejakamanah.feature.batch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.format.formatRupiah
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.FundStatus
import id.jejakamanah.core.ui.component.FundStatusBadge
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.data.remote.api.models.BatchDetailDto
import id.jejakamanah.data.remote.api.models.BatchDto
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.feature.common.MonoText
import id.jejakamanah.feature.trip.me
import id.jejakamanah.feature.handover.HandoverStatusPill
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Status dana batch untuk badge (brand §3.7). Peran pemegang menentukan "tim lapangan" vs "bendahara". */
fun batchStatus(status: String, holderRole: String, hasDiscrepancy: Boolean): FundStatus = when {
    status == "VERIFIED" -> FundStatus.VERIFIED
    status == "DEPOSITED" -> FundStatus.DEPOSITED
    status == "IN_HANDOVER" -> FundStatus.IN_HANDOVER
    hasDiscrepancy -> FundStatus.DISCREPANCY
    holderRole == "FIELD_TEAM" -> FundStatus.FIELD_HELD
    else -> FundStatus.TREASURER_HELD
}

data class LoadState<T>(val loading: Boolean = true, val data: T? = null, val error: String? = null)

@HiltViewModel
class MyBatchesViewModel @Inject constructor(private val finance: FinanceRepository) : ViewModel() {
    private val _ui = MutableStateFlow(LoadState<List<BatchDto>>())
    val ui = _ui.asStateFlow()
    fun load() = viewModelScope.launch {
        _ui.value = _ui.value.copy(loading = _ui.value.data == null, error = null)
        runCatching { finance.myBatches() }
            .onSuccess { _ui.value = LoadState(false, it) }
            .onFailure { _ui.value = LoadState(false, _ui.value.data, it.userMessage()) }
    }
}

@HiltViewModel
class BatchDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val finance: FinanceRepository,
    private val session: id.jejakamanah.data.repository.SessionRepository,
) : ViewModel() {
    val me get() = session.me()
    private val id: String = checkNotNull(handle["id"])
    private val _ui = MutableStateFlow(LoadState<BatchDetailDto>())
    val ui = _ui.asStateFlow()
    init { load() }
    fun load() = viewModelScope.launch {
        _ui.value = LoadState()
        runCatching { finance.batch(id) }
            .onSuccess { _ui.value = LoadState(false, it) }
            .onFailure { _ui.value = LoadState(false, null, it.userMessage()) }
    }
}

// ---------------------------------------------------------------- M17 Batch saya

@Composable
fun MyBatchesScreen(onBack: (() -> Unit)?, onOpen: (String) -> Unit, vm: MyBatchesViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Batch saya", onBack = onBack)
        val list = ui.data
        when {
            ui.loading -> LoadingState()
            list == null -> ErrorState(ui.error ?: "Butuh sinyal untuk langkah ini.", { vm.load() })
            list.isEmpty() -> EmptyState("Belum ada batch", "Batch terbentuk setelah kas lapangan dihitung.")
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("Total dipegang: ${formatRupiah(list.sumOf { it.currentAmount })}", style = MaterialTheme.typography.titleMedium, color = Navy800)
                }
                items(list, key = { it.id }) { b ->
                    CardBox(Modifier.clickable { onOpen(b.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MonoText(b.code, Modifier.weight(1f))
                            FundStatusBadge(batchStatus(b.status.value, b.holder.role.value, b.hasDiscrepancy))
                        }
                        Text(formatRupiah(b.currentAmount), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Navy800)
                        Text("${b.boxCount} kotak · dihitung ${formatDateTime(b.countedAt.toInstant())}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- M18 Detail batch

private val EVENT_LABEL = mapOf(
    "CREATED" to "Dihitung & batch dibuat",
    "HANDOVER_ACCEPTED" to "Diserahkan",
    "BANK_DEPOSITED" to "Disetor ke bank",
    "BANK_VERIFIED" to "Setoran terverifikasi",
    "BANK_REVISION" to "Setoran perlu diperbaiki",
)

@Composable
fun BatchDetailScreen(
    onBack: () -> Unit,
    onGive: (String) -> Unit = {},
    onDeposit: (String) -> Unit = {},
    onHandover: (String) -> Unit = {},
    onBankDeposit: (String) -> Unit = {},
    vm: BatchDetailViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (ui.data != null) vm.load() }
    val me = vm.me
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar(ui.data?.code?.let { "Setoran $it" } ?: "Batch", onBack = onBack)
        val b = ui.data
        when {
            ui.loading -> LoadingState()
            b == null -> ErrorState(ui.error ?: "Butuh sinyal untuk langkah ini.", { vm.load() })
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardBox {
                    FundStatusBadge(batchStatus(b.status.value, b.holder.role.value, b.hasDiscrepancy))
                    Text(formatRupiah(b.currentAmount), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Navy800)
                    if (b.currentAmount != b.countedAmount) Text("Hasil hitung awal ${formatRupiah(b.countedAmount)}", style = MaterialTheme.typography.bodySmall, color = Slate700)
                    Text("Dipegang oleh ${b.holder.fullName} sejak ${formatDateTime(b.holderSince.toInstant())}", style = MaterialTheme.typography.bodyMedium)
                    Text("${b.boxCount} kotak · ${b.tripCount} perjalanan${b.avgPerBox?.let { " · rata-rata ${formatRupiah(it)}/kotak" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    Text("Dihitung ${b.countedBy.fullName}${b.witness?.let { ", saksi ${it.fullName}" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                }
                // M18: pemegang bisa menyerahkan (BR-13) atau, bila bendahara, menyetor ke bank (BR-18).
                if (me != null && b.holder.id == me.id && b.status.value == "HELD") {
                    if (me.can("handover.create")) PrimaryButton("Serahkan dana", { onGive(b.id) })
                    if (me.can("bank.create")) SecondaryButton("Setor ke bank", { onDeposit(b.id) })
                }
                BoxPhoto(b.countingPhotoMediaId, Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium), thumb = false, contentDescription = "Foto penghitungan")
                b.denominations?.takeIf { it.isNotEmpty() }?.let { d ->
                    CardBox {
                        Text("Rincian pecahan", style = MaterialTheme.typography.titleMedium)
                        d.entries.sortedByDescending { it.key.toLongOrNull() ?: 0 }.forEach { (k, v) ->
                            Row {
                                Text(if (k == "coins") "Uang logam" else "${formatRupiah(k.toLong())} × $v", Modifier.weight(1f))
                                Text(formatRupiah(if (k == "coins") v else k.toLong() * v))
                            }
                        }
                    }
                }
                Text("Riwayat", style = MaterialTheme.typography.titleMedium)
                b.events.forEach { e ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(Navy800))
                        Column(Modifier.weight(1f)) {
                            Text(EVENT_LABEL[e.event.value] ?: e.event.value, style = MaterialTheme.typography.bodyLarge)
                            val who = listOfNotNull(e.fromUser?.fullName, e.toUser?.fullName).distinct().joinToString(" → ")
                            if (who.isNotBlank()) Text(who, style = MaterialTheme.typography.bodySmall, color = Slate700)
                            Text(formatDateTime(e.createdAt.toInstant()), style = MaterialTheme.typography.bodySmall, color = Slate500)
                        }
                    }
                }
                if (b.handovers.isNotEmpty()) {
                    Text("Serah terima", style = MaterialTheme.typography.titleMedium)
                    b.handovers.forEach { h ->
                        CardBox(Modifier.clickable { onHandover(h.id) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MonoText(h.code, Modifier.weight(1f))
                                HandoverStatusPill(h.status.value)
                            }
                            Text("${h.giver.fullName} → ${h.receiver.fullName} · ${formatRupiah(h.amountReceived ?: h.amountGiven)}", style = MaterialTheme.typography.bodyMedium)
                            Text(formatDateTime(h.givenAt.toInstant()), style = MaterialTheme.typography.bodySmall, color = Slate500)
                        }
                    }
                }
                if (b.deposits.isNotEmpty()) {
                    Text("Setoran bank", style = MaterialTheme.typography.titleMedium)
                    b.deposits.forEach { d ->
                        CardBox(Modifier.clickable { onBankDeposit(d.id) }) {
                            MonoText(d.code)
                            Text("${d.bankName} · ${formatRupiah(d.amount)} · ${when (d.status.value) { "VERIFIED" -> "Terverifikasi"; "NEEDS_REVISION" -> "Perlu perbaikan"; else -> "Menunggu verifikasi" }}", style = MaterialTheme.typography.bodyMedium)
                            Text("Disetor ${d.depositedAt} oleh ${d.createdBy.fullName}", style = MaterialTheme.typography.bodySmall, color = Slate500)
                        }
                    }
                }
                Text("Perjalanan", style = MaterialTheme.typography.titleMedium)
                b.trips.forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        MonoText(t.code, Modifier.weight(1f))
                        Text("${t.pickupCount} kotak", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Slate200))
                }
            }
        }
    }
}

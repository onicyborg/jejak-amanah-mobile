package id.jejakamanah.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.format.formatRupiah
import id.jejakamanah.core.ui.component.CardBox
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.theme.AmountXl
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.remote.api.models.HandoverDto
import id.jejakamanah.data.remote.api.models.MeDashboardDto
import id.jejakamanah.data.repository.CustodyRepository
import id.jejakamanah.domain.model.Me
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FundsUi(val loading: Boolean = true, val me: MeDashboardDto? = null, val incoming: List<HandoverDto> = emptyList(), val offline: Boolean = false)

@HiltViewModel
class HomeFundsViewModel @Inject constructor(private val custody: CustodyRepository) : ViewModel() {
    private val _ui = MutableStateFlow(FundsUi())
    val ui = _ui.asStateFlow()
    fun load() = viewModelScope.launch {
        runCatching { custody.me() to custody.incoming() }
            .onSuccess { (d, inc) -> _ui.value = FundsUi(false, d, inc) }
            .onFailure { _ui.value = _ui.value.copy(loading = false, offline = true) }
    }
}

/** M05: dana yang sedang dipegang, serah terima masuk (FR-NTF-003) dan perjalanan aktif. */
@Composable
fun FundsCard(
    me: Me,
    onBatches: () -> Unit,
    onGive: () -> Unit,
    onDeposit: () -> Unit,
    onHandover: (String) -> Unit,
    onTrip: (String) -> Unit,
    vm: HomeFundsViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    val d = ui.me
    ui.incoming.forEach { h ->
        Row(
            Modifier.fillMaxWidth().background(Green100, MaterialTheme.shapes.medium).clickable { onHandover(h.id) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.SwapHoriz, null, tint = Green800)
            Column(Modifier.weight(1f)) {
                Text("${h.giver.fullName} menyerahkan ${formatRupiah(h.totalAmount)}", style = MaterialTheme.typography.titleMedium, color = Green800)
                Text("Ketuk untuk menghitung dan mengonfirmasi", style = MaterialTheme.typography.bodySmall, color = Green800)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Green800)
        }
    }
    d?.activeTripId?.let { id ->
        Row(
            Modifier.fillMaxWidth().background(Navy100, MaterialTheme.shapes.medium).clickable { onTrip(id) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.DirectionsWalk, null, tint = Navy800)
            Text("Perjalanan sedang berlangsung", style = MaterialTheme.typography.titleMedium, color = Navy800, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Navy800)
        }
    }
    CardBox {
        Text("Dana di tangan Anda", style = MaterialTheme.typography.bodyMedium)
        Text(if (d == null) "–" else formatRupiah(d.heldTotal), style = AmountXl)
        when {
            d == null && ui.offline -> Text("Butuh sinyal untuk melihat dana terbaru.", style = MaterialTheme.typography.bodySmall, color = Slate500)
            d != null -> {
                val held = d.batches.count { it.status.value == "HELD" }
                val parts = buildList {
                    add("$held setoran dipegang")
                    if (d.outgoingHandovers > 0) add("${d.outgoingHandovers} menunggu penerima")
                    d.openCycle?.let { add("kas lapangan ${it.boxCount} kotak belum dihitung") }
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Slate500, fontWeight = FontWeight.Normal)
                if (held > 0 && me.can("bank.create")) PrimaryButton("Setor ke bank", onDeposit, icon = Icons.Outlined.AccountBalance)
                if (held > 0 && me.can("handover.create")) {
                    if (me.can("bank.create")) SecondaryButton("Serahkan dana", onGive, icon = Icons.Outlined.SwapHoriz)
                    else PrimaryButton("Serahkan dana", onGive, icon = Icons.Outlined.SwapHoriz)
                }
            }
        }
        SecondaryButton("Batch saya", onBatches, icon = Icons.AutoMirrored.Outlined.List)
    }
}

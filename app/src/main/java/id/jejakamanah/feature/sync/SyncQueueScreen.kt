package id.jejakamanah.feature.sync

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.database.BoxDao
import id.jejakamanah.core.database.LocalPhotoDao
import id.jejakamanah.core.database.SyncOutboxDao
import id.jejakamanah.core.database.SyncState
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.network.Connectivity
import id.jejakamanah.core.sync.SyncWorker
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.Pill
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.repository.BoxPhotoOp
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.OpType
import id.jejakamanah.data.repository.json
import id.jejakamanah.domain.model.PhotoKind
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QueueItem(
    val opId: String,
    val boxId: String,
    val title: String,
    val subtitle: String,
    val state: SyncState,
    val errorCode: String?,
    val errorMessage: String?,
)

@HiltViewModel
class SyncQueueViewModel @Inject constructor(
    outbox: SyncOutboxDao,
    private val boxes: BoxDao,
    private val photos: LocalPhotoDao,
    private val repo: BoxRepository,
    connectivity: Connectivity,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val online = connectivity.online.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val running = SyncWorker.workInfo(ctx).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val items = combine(outbox.observeUnsent(), boxes.observeAll()) { ops, all ->
        val byId = all.associateBy { it.id }
        ops.map { op ->
            val boxId = OpType.boxIdOf(op.type, op.payloadJson) ?: ""
            val label = when (op.type) {
                OpType.BOX_CREATE -> "Kotak baru"
                OpType.BOX_UPDATE -> "Ubah data"
                OpType.BOX_PLACE -> "Pasang kotak"
                OpType.BOX_MOVE -> "Pindah kotak"
                OpType.BOX_WITHDRAW -> "Tarik kotak"
                OpType.BOX_PHOTO -> json.decodeFromString(BoxPhotoOp.serializer(), op.payloadJson).let { "Foto ${PhotoKind.valueOf(it.kind).label.lowercase()}" }
                else -> "Perjalanan"
            }
            val b = byId[boxId]
            val nPhotos = if (op.type == OpType.BOX_CREATE) photos.forBox(boxId).count { !it.uploaded } else 0
            val parts = op.lastError?.split("|", limit = 2)
            QueueItem(
                opId = op.opId, boxId = boxId,
                title = if (b == null) label else "$label: ${b.placeName ?: b.code ?: "-"}",
                subtitle = listOfNotNull(
                    formatDateTime(Instant.ofEpochMilli(op.createdAtEpochMs)),
                    if (nPhotos > 0) "$nPhotos foto" else null,
                ).joinToString(" · "),
                state = op.state,
                errorCode = parts?.takeIf { it.size == 2 }?.get(0),
                errorMessage = parts?.last(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun sendNow() = SyncWorker.enqueue(ctx, includeFailed = true)

    fun giveReason(item: QueueItem, reason: String) {
        viewModelScope.launch {
            repo.setDuplicateReason(item.opId, item.boxId, reason)
            sendNow()
        }
    }
}

/** M24 Data belum terkirim. */
@Composable
fun SyncQueueScreen(onBack: () -> Unit, vm: SyncQueueViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    var reasonFor by remember { mutableStateOf<QueueItem?>(null) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Data belum terkirim", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!online) Banner("Tanpa sinyal. Data aman di HP dan akan dikirim otomatis.")
            val list = items.orEmpty()
            if (items != null && list.isEmpty()) {
                EmptyState("Semua data sudah terkirim", "Tidak ada data yang menunggu.", icon = Icons.Outlined.Sync)
            } else if (list.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().background(Color.White, MaterialTheme.shapes.medium).border(1.dp, Slate200, MaterialTheme.shapes.medium)) {
                    list.forEachIndexed { i, it ->
                        if (i > 0) HorizontalDivider(color = Slate200, modifier = Modifier.padding(horizontal = 16.dp))
                        QueueRow(it, online) { reasonFor = it }
                    }
                }
                Text("Jangan hapus aplikasi atau data aplikasi sebelum semua terkirim.", style = MaterialTheme.typography.bodySmall, color = Slate500)
            }
        }
        BottomActions { SecondaryButton("Coba kirim sekarang", vm::sendNow, icon = Icons.Outlined.Sync, enabled = online && !items.isNullOrEmpty()) }
    }
    reasonFor?.let { item ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reasonFor = null },
            title = { Text("Alasan tetap menyimpan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.errorMessage ?: "Ada kotak aktif lain di dekat titik ini.")
                    LabeledField("Alasan", reason, { reason = it }, helper = "Contoh: kotak kedua di toko sebelah.")
                }
            },
            confirmButton = { TextButton(onClick = { vm.giveReason(item, reason); reasonFor = null }, enabled = reason.isNotBlank()) { Text("Kirim ulang") } },
            dismissButton = { TextButton(onClick = { reasonFor = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun QueueRow(item: QueueItem, online: Boolean, onReason: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(if (item.state == SyncState.FAILED) Red100 else Navy100, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(
                when (item.state) { SyncState.FAILED -> Icons.Outlined.ErrorOutline; SyncState.SYNCING -> Icons.Outlined.Sync; else -> Icons.Outlined.CloudOff },
                null, tint = if (item.state == SyncState.FAILED) Red800 else Navy800,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = Slate500)
            if (item.state == SyncState.FAILED) {
                Text(item.errorMessage ?: "Gagal dikirim.", style = MaterialTheme.typography.bodySmall, color = Red800)
                if (item.errorCode == "DUPLICATE_REASON_REQUIRED") {
                    Text("Isi alasan", style = MaterialTheme.typography.labelLarge, color = Navy800, modifier = Modifier.clickable(onClick = onReason).padding(vertical = 6.dp))
                }
            } else if (item.state == SyncState.PENDING && item.errorMessage != null && online) {
                Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = Slate500)
            }
        }
        when (item.state) {
            SyncState.SYNCING -> Pill("Mengirim", Navy100, Navy800)
            SyncState.FAILED -> Pill("Perlu dicek", Red100, Red800)
            SyncState.SYNCED -> Pill("Terkirim", Green100, Green800)
            SyncState.PENDING -> Pill("Menunggu", Color.White, Navy800)
        }
    }
}

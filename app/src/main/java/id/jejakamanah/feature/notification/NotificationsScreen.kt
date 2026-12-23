package id.jejakamanah.feature.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.format.formatDateTime
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Green600
import id.jejakamanah.core.ui.theme.Navy50
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.remote.api.models.NotificationDto
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.userMessage
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotifUi(val loading: Boolean = true, val items: List<NotificationDto>? = null, val error: String? = null)

@HiltViewModel
class NotificationsViewModel @Inject constructor(private val finance: FinanceRepository) : ViewModel() {
    private val _ui = MutableStateFlow(NotifUi())
    val ui = _ui.asStateFlow()
    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = it.items == null, error = null) }
        runCatching { finance.notifications().data }
            .onSuccess { list -> _ui.update { NotifUi(false, list) } }
            .onFailure { e -> _ui.update { it.copy(loading = false, error = e.userMessage()) } }
    }
    fun open(n: NotificationDto) = viewModelScope.launch {
        if (n.readAt == null) runCatching { finance.markRead(n.id) }
    }
    fun readAll() = viewModelScope.launch { runCatching { finance.markAllRead() }; load() }
}

/** Ubah tautan notifikasi (jejakamanah://…) ke rute layar di aplikasi. */
fun routeFor(deepLink: String?): String? {
    val path = deepLink?.removePrefix("jejakamanah://") ?: return null
    val parts = path.split("/")
    return when (parts.firstOrNull()) {
        "countings" -> parts.getOrNull(1)?.let { "witness/$it" }
        "trips" -> parts.getOrNull(1)?.let { "trip/$it/confirm" }
        "cash" -> "cash"
        "batches" -> parts.getOrNull(1)?.let { "batch/$it" }
        "handovers" -> parts.getOrNull(1)?.let { "handover/$it" }
        "bank-deposits" -> parts.getOrNull(1)?.let { "deposit/$it" }
        else -> null
    }
}

/** M23 Notifikasi. Push belum aktif sampai proyek Firebase disiapkan; daftar ini diambil dari server. */
@Composable
fun NotificationsScreen(onBack: () -> Unit, onOpen: (String) -> Unit, vm: NotificationsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Notifikasi", onBack = onBack) {
            if (ui.items?.any { it.readAt == null } == true) TextButton(onClick = vm::readAll) { Text("Tandai dibaca", color = Navy800) }
        }
        val list = ui.items
        when {
            ui.loading -> LoadingState()
            list == null -> ErrorState(ui.error ?: "Butuh sinyal untuk langkah ini.", { vm.load() })
            list.isEmpty() -> EmptyState("Belum ada notifikasi", "Permintaan konfirmasi dan kabar penting akan muncul di sini.")
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(list, key = { it.id }) { n ->
                    Row(
                        Modifier.fillMaxWidth().background(if (n.readAt == null) Navy50 else Color.Transparent)
                            .clickable { vm.open(n); routeFor(n.deepLink)?.let(onOpen) }.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.padding(top = 6.dp).size(8.dp).background(if (n.readAt == null) Green600 else Color.Transparent, CircleShape))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(n.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (n.readAt == null) FontWeight.SemiBold else FontWeight.Normal)
                            n.body?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            Text(formatDateTime(n.createdAt.toInstant()), style = MaterialTheme.typography.bodySmall, color = Slate500)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

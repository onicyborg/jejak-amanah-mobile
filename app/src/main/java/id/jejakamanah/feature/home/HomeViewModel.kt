package id.jejakamanah.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.database.SyncOutboxDao
import id.jejakamanah.core.network.APP_VERSION
import id.jejakamanah.core.network.Connectivity
import id.jejakamanah.core.session.AppEvents
import id.jejakamanah.core.sync.SyncWorker
import id.jejakamanah.data.repository.AppInfoRepository
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.SessionState
import id.jejakamanah.domain.model.AppVersionInfo
import id.jejakamanah.domain.model.UpdateStatus
import id.jejakamanah.domain.model.statusFor
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BoxProgress(val total: Int, val verified: Int, val draft: Int, val mineToday: Int, val pending: Int)

/** Keadaan seluruh aplikasi: sesi, pembaruan APK (D6), sinyal, antrean. */
@HiltViewModel
class AppViewModel @Inject constructor(
    val session: SessionRepository,
    private val appInfo: AppInfoRepository,
    private val events: AppEvents,
    outbox: SyncOutboxDao,
    connectivity: Connectivity,
    boxes: BoxRepository,
    @ApplicationContext private val ctx: Context,
    private val finance: id.jejakamanah.data.repository.FinanceRepository,
) : ViewModel() {
    private val _unread = MutableStateFlow(0)
    /** Jumlah notifikasi belum dibaca (M23), disegarkan saat aplikasi ke depan. */
    val unread = _unread.asStateFlow()

    val state = session.state
    val unsent = outbox.unsentCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val online = connectivity.online.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    private val _version = MutableStateFlow<AppVersionInfo?>(null)
    val version = _version.asStateFlow()
    val update = combine(_version, events.upgradeRequired) { v, forced ->
        if (forced) UpdateStatus.UPDATE_REQUIRED else v?.statusFor(APP_VERSION) ?: UpdateStatus.UP_TO_DATE
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UpdateStatus.UP_TO_DATE)
    val sessionExpired = events.sessionExpired

    private val todayStart = LocalDate.now(ZoneId.of("Asia/Jakarta")).atStartOfDay(ZoneId.of("Asia/Jakarta")).toInstant().toEpochMilli()
    val progress = combine(boxes.observeAll(), state) { list, s ->
        val myId = (s as? id.jejakamanah.data.repository.SessionState.SignedIn)?.me?.id
        BoxProgress(
            total = list.count { it.status != "INACTIVE" },
            verified = list.count { it.dataStatus == "VERIFIED" },
            draft = list.count { it.dataStatus == "DRAFT" },
            mineToday = list.count { it.createdById == myId && it.createdAtMs >= todayStart },
            pending = list.count { it.pendingSync },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { session.restore() }
        // Setelah masuk, ganti mode, atau selesai ganti kata sandi wajib (sebelumnya server menolak 403):
        // kirim antrean dan tarik kotak + area terbaru.
        viewModelScope.launch {
            state.map { s ->
                (s as? SessionState.SignedIn)?.me
                    ?.takeIf { it.effectiveRole != null && !it.mustChangePassword }
                    ?.let { me -> me.id to me.effectiveRole }
            }
                .distinctUntilChanged()
                .collect { key -> if (key != null) SyncWorker.enqueue(ctx) }
        }
    }

    /** Dipanggil saat aplikasi dibuka/kembali ke depan (D6): cek versi dan jalankan sinkron. */
    fun onResume() {
        viewModelScope.launch { runCatching { appInfo.version() }.onSuccess { _version.value = it } }
        viewModelScope.launch {
            if (state.value is id.jejakamanah.data.repository.SessionState.SignedIn) runCatching { finance.unreadCount() }.onSuccess { _unread.value = it }
        }
        SyncWorker.enqueue(ctx)
    }

    fun ackSessionExpired() {
        events.resetSessionExpired()
        viewModelScope.launch { session.signOutLocal(clearData = false) }
    }
}


package id.jejakamanah.feature.trip

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.feature.box.displayName
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.database.PickupEntity
import id.jejakamanah.core.database.TeamEntity
import id.jejakamanah.core.database.TripEntity
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.location.LocationProvider
import id.jejakamanah.core.network.Connectivity
import id.jejakamanah.core.sync.SyncWorker
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.remote.api.models.TripDto
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.FinanceRepository
import id.jejakamanah.data.repository.MemberRef
import id.jejakamanah.data.repository.PickupInput
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.SessionState
import id.jejakamanah.data.repository.StartInput
import id.jejakamanah.data.repository.TripRepository
import id.jejakamanah.data.repository.members
import id.jejakamanah.data.repository.userMessage
import id.jejakamanah.domain.model.Me
import id.jejakamanah.feature.common.localPhoto
import javax.inject.Inject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun SessionRepository.me(): Me? = (state.value as? SessionState.SignedIn)?.me

// ---------------------------------------------------------------- Tab Perjalanan

data class TripsHomeUi(val awaiting: List<TripDto> = emptyList(), val loadingAwaiting: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TripsHomeViewModel @Inject constructor(
    private val repo: TripRepository,
    private val finance: FinanceRepository,
    session: SessionRepository,
    private val connectivity: Connectivity,
) : ViewModel() {
    val me = session.state.filterIsInstance<SessionState.SignedIn>().map { it.me }.stateIn(viewModelScope, SharingStarted.Eagerly, session.me())
    val active: StateFlow<TripEntity?> = me.flatMapLatest { m -> m?.let { repo.observeActive(it.id) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val recent = repo.observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _ui = MutableStateFlow(TripsHomeUi())
    val ui = _ui.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            repo.refresh()
            if (!connectivity.isOnline()) return@launch
            _ui.update { it.copy(loadingAwaiting = true) }
            val uid = me.value?.id
            // FR-TRIP-010: perjalanan yang menunggu konfirmasi saya sebagai anggota.
            val list = runCatching { finance.awaitingTrips() }.getOrDefault(emptyList())
                .filter { t -> t.members.any { it.id == uid && it.confirmation.value == "PENDING" } && t.tripHolder.id != uid }
            _ui.update { it.copy(awaiting = list, loadingAwaiting = false) }
        }
    }
}

// ---------------------------------------------------------------- M12 Mulai perjalanan

data class StartUi(
    val teamId: String? = null,
    val members: List<MemberRef> = emptyList(),
    val keeper: MemberRef? = null,
    val beforeRequired: Boolean = false,
    val requirementOffline: Boolean = false,
    val checking: Boolean = false,
    val beforePhotoId: String? = null,
    val capturing: Boolean = false,
    val captureId: String = uuid7(),
    val saving: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class StartTripViewModel @Inject constructor(
    private val repo: TripRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val me get() = session.me()
    val teams = repo.observeTeams().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val people = repo.observePeople().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _ui = MutableStateFlow(StartUi())
    val ui = _ui.asStateFlow()
    private var defaultsApplied = false

    init {
        viewModelScope.launch { repo.refresh() }
        viewModelScope.launch {
            teams.collect { list ->
                if (defaultsApplied) return@collect
                val m = me ?: return@collect
                defaultsApplied = true
                val team = list.firstOrNull()
                if (team != null) chooseTeam(team) else setKeeper(MemberRef(m.id, m.fullName))
            }
        }
    }

    /** Pilih tim: anggota & penyimpan kas default diambil dari master tim (F-TRP-01). */
    fun chooseTeam(team: TeamEntity?) {
        val m = me ?: return
        if (team == null) {
            _ui.update { it.copy(teamId = null, members = emptyList()) }
            setKeeper(MemberRef(m.id, m.fullName))
            return
        }
        _ui.update { it.copy(teamId = team.id, members = team.members().filter { it.id != m.id }) }
        setKeeper(team.defaultCashKeeperId?.let { MemberRef(it, team.defaultCashKeeperName ?: "") } ?: MemberRef(m.id, m.fullName))
    }

    fun toggleMember(p: MemberRef) = _ui.update { u ->
        u.copy(members = if (u.members.any { it.id == p.id }) u.members.filterNot { it.id == p.id } else u.members + p)
    }

    fun setKeeper(k: MemberRef) {
        _ui.update { it.copy(keeper = k, checking = true) }
        viewModelScope.launch {
            val (required, offline) = repo.beforePhotoRequired(k.id)
            _ui.update { it.copy(beforeRequired = required, requirementOffline = offline, checking = false) }
        }
    }

    fun startCapture() = _ui.update { it.copy(capturing = true, captureId = uuid7(), error = null) }
    fun cancelCapture() = _ui.update { it.copy(capturing = false) }
    suspend fun locate(): GeoFix? = location.current()

    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val id = _ui.value.captureId
        viewModelScope.launch {
            repo.savePhoto(localPhoto(id, "trip-start", "CASH_BEFORE", p, fix))
            _ui.update { it.copy(capturing = false, beforePhotoId = id) }
        }
    }

    fun start(onStarted: (String) -> Unit) {
        val u = _ui.value
        val m = me ?: return
        val keeper = u.keeper ?: return
        if (u.beforeRequired && u.beforePhotoId == null) {
            _ui.update { it.copy(error = "Foto dana sebelum berangkat wajib, karena kas lapangan sudah berisi uang.") } // BR-05
            return
        }
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            runCatching {
                val fix = location.current()
                val team = teams.value.firstOrNull { it.id == u.teamId }
                repo.start(m, StartInput(team?.id, team?.name, u.members, keeper, u.beforePhotoId, fix))
            }.onSuccess { id ->
                SyncWorker.enqueue(ctx)
                onStarted(id)
            }.onFailure { e -> _ui.update { it.copy(saving = false, error = e.message ?: e.userMessage()) } }
        }
    }
}

// ---------------------------------------------------------------- M13 / M14

enum class Capture { PICKUP, AFTER }

data class PickupDraft(val box: BoxEntity, val condition: String = "NORMAL", val note: String = "", val photoId: String? = null)

data class ActiveUi(
    val draft: PickupDraft? = null,
    val fix: GeoFix? = null,
    val capturing: Capture? = null,
    val captureId: String = uuid7(),
    val afterPhotoId: String? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

@HiltViewModel
class ActiveTripViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: TripRepository,
    private val boxes: BoxRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val tripId: String = checkNotNull(handle["id"])
    val me get() = session.me()
    val trip = repo.observeTrip(tripId).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val pickups = repo.observePickups(tripId).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _ui = MutableStateFlow(ActiveUi())
    val ui = _ui.asStateFlow()
    val query = MutableStateFlow("")

    /** Kotak terdekat dulu (dari data di HP), tanpa kotak yang sudah dicatat (BR-07). */
    val candidates = combine(boxes.observeAll(), pickups, query, _ui) { all, picked, q, u ->
        val taken = picked.map { it.boxId }.toSet()
        all.asSequence()
            .filter { it.status == "ACTIVE" && it.lat != null && it.lng != null && it.id !in taken }
            .filter { q.isBlank() || (it.placeName ?: "").contains(q, true) || (it.code ?: "").contains(q, true) }
            .map { it to u.fix?.let { f -> distanceM(f.lat, f.lng, it.lat!!, it.lng!!) } }
            .sortedBy { it.second ?: Double.MAX_VALUE }
            .take(30).toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun locateNow() = viewModelScope.launch { _ui.update { it.copy(fix = location.current()) } }
    suspend fun locate(): GeoFix? = location.current()

    fun pickBox(boxId: String) = viewModelScope.launch {
        val box = boxes.get(boxId)
        when {
            box == null -> _ui.update { it.copy(message = "Kotak tidak ditemukan di HP. Sinkronkan data lalu coba lagi.") }
            pickups.value.any { it.boxId == boxId } -> _ui.update { it.copy(message = "Kotak ini sudah dicatat di perjalanan ini.") }
            else -> _ui.update { it.copy(draft = PickupDraft(box)) }
        }
    }

    fun editDraft(f: (PickupDraft) -> PickupDraft) = _ui.update { u -> u.copy(draft = u.draft?.let(f)) }
    fun closeDraft() = _ui.update { it.copy(draft = null) }
    fun ackMessage() = _ui.update { it.copy(message = null) }

    fun startCapture(c: Capture) = _ui.update { it.copy(capturing = c, captureId = uuid7(), error = null) }
    fun cancelCapture() = _ui.update { it.copy(capturing = null) }
    fun onCaptured(p: ProcessedPhoto, fix: GeoFix?) {
        val u = _ui.value
        val c = u.capturing ?: return
        viewModelScope.launch {
            repo.savePhoto(localPhoto(u.captureId, tripId, if (c == Capture.PICKUP) "PICKUP" else "CASH_AFTER", p, fix))
            _ui.update {
                if (c == Capture.PICKUP) it.copy(capturing = null, draft = it.draft?.copy(photoId = u.captureId), fix = fix ?: it.fix)
                else it.copy(capturing = null, afterPhotoId = u.captureId)
            }
        }
    }

    fun savePickup() {
        val t = trip.value ?: return
        val d = _ui.value.draft ?: return
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            runCatching {
                val fix = location.current() ?: _ui.value.fix
                repo.addPickup(t, PickupInput(d.box.id, d.box.code, d.box.displayName, d.condition, d.photoId, d.note, fix))
            }.onSuccess {
                SyncWorker.enqueue(ctx)
                _ui.update { it.copy(saving = false, draft = null, message = "${d.box.displayName} dicatat.") }
            }.onFailure { e -> _ui.update { it.copy(saving = false, message = e.message ?: e.userMessage()) } }
        }
    }

    fun removePickup(p: PickupEntity, reason: String) = viewModelScope.launch {
        repo.removePickup(p, reason)
        SyncWorker.enqueue(ctx)
        _ui.update { it.copy(message = "${p.boxName} dihapus dari perjalanan.") }
    }

    fun cancel(reason: String, onDone: () -> Unit) {
        val t = trip.value ?: return
        viewModelScope.launch {
            runCatching { repo.cancel(t, reason) }
                .onSuccess { SyncWorker.enqueue(ctx); onDone() }
                .onFailure { e -> _ui.update { it.copy(message = e.message ?: e.userMessage()) } }
        }
    }

    fun finish(onDone: () -> Unit) {
        val t = trip.value ?: return
        val photo = _ui.value.afterPhotoId
        if (photo == null) {
            _ui.update { it.copy(error = "Foto dana sesudah perjalanan wajib diambil.") } // BR-06
            return
        }
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            repo.finish(t, photo, location.current())
            SyncWorker.enqueue(ctx)
            onDone()
        }
    }
}

// ---------------------------------------------------------------- Konfirmasi anggota (FR-TRIP-010)

data class ConfirmUi(
    val trip: id.jejakamanah.data.remote.api.models.TripDetailDto? = null,
    val loading: Boolean = true,
    val sending: Boolean = false,
    val error: String? = null,
    val done: String? = null,
)

@HiltViewModel
class TripConfirmViewModel @Inject constructor(handle: SavedStateHandle, private val finance: FinanceRepository, private val session: SessionRepository) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    val meId get() = session.me()?.id
    private val _ui = MutableStateFlow(ConfirmUi())
    val ui = _ui.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = true, error = null) }
        runCatching { finance.trip(id) }
            .onSuccess { t -> _ui.update { it.copy(trip = t, loading = false) } }
            .onFailure { e -> _ui.update { it.copy(loading = false, error = e.userMessage()) } }
    }

    fun answer(agree: Boolean, note: String?) = viewModelScope.launch {
        _ui.update { it.copy(sending = true, error = null) }
        runCatching { finance.confirmTrip(id, agree, note) }
            .onSuccess { t -> _ui.update { it.copy(trip = t, sending = false, done = if (agree) "Terima kasih, ringkasan sudah Anda setujui." else "Sanggahan terkirim ke admin.") } }
            .onFailure { e -> _ui.update { it.copy(sending = false, error = e.userMessage()) } }
    }

    fun keeperConfirm() = viewModelScope.launch {
        _ui.update { it.copy(sending = true, error = null) }
        runCatching { finance.keeperConfirm(id) }
            .onSuccess { t -> _ui.update { it.copy(trip = t, sending = false, done = "Dana perjalanan dicatat sudah Anda terima.") } }
            .onFailure { e -> _ui.update { it.copy(sending = false, error = e.userMessage()) } }
    }
}

/** Jarak dua titik (haversine), hanya untuk mengurutkan daftar; pengecekan resmi dilakukan server dengan PostGIS. */
fun distanceM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
    return r * 2 * atan2(sqrt(a), sqrt(1 - a))
}

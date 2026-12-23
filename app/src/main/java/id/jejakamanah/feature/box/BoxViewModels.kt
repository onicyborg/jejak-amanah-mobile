package id.jejakamanah.feature.box

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.sync.SyncWorker
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.HistoryItem
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.SessionState
import id.jejakamanah.data.repository.TripRepository
import id.jejakamanah.data.repository.userMessage
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BoxFilter(val q: String = "", val areaId: String? = null, val activeOnly: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BoxListViewModel @Inject constructor(
    private val repo: BoxRepository,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val filter = MutableStateFlow(BoxFilter())
    val areas = repo.activeAreas().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val boxes = filter.flatMapLatest { f ->
        repo.search(f.q.trim(), f.areaId, if (f.activeOnly) "ACTIVE" else null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    init { refresh() }

    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            _error.value = runCatching { repo.pull() }.exceptionOrNull()?.userMessage()
            SyncWorker.enqueue(ctx)
            _refreshing.value = false
        }
    }
}

/** Tarik/pindah butuh perjalanan berjalan milik saya, dan isi kotak sudah dicatat di perjalanan itu (BR-36). */
data class TripContext(val tripId: String?, val pickedHere: Boolean)

enum class PlacementAction { PLACE, START_TRIP, RECORD_PICKUP, WITHDRAW_OR_MOVE, NONE }

/** Langkah berikutnya di detail kotak (FR-BOX-017..019): gudang → pasang; terpasang → perjalanan → catat isi → tarik/pindah. */
fun placementAction(status: String, trip: TripContext) = when {
    status == "STORED" -> PlacementAction.PLACE
    status != "ACTIVE" -> PlacementAction.NONE
    trip.tripId == null -> PlacementAction.START_TRIP
    !trip.pickedHere -> PlacementAction.RECORD_PICKUP
    else -> PlacementAction.WITHDRAW_OR_MOVE
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BoxDetailViewModel @Inject constructor(
    private val repo: BoxRepository,
    trips: TripRepository,
    session: SessionRepository,
    @ApplicationContext private val ctx: Context,
    handle: SavedStateHandle,
) : ViewModel() {
    val boxId: String = checkNotNull(handle["id"])
    val box = repo.observe(boxId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val myId = (session.state.value as? SessionState.SignedIn)?.me?.id
    val trip = (if (myId == null) flowOf(null) else trips.observeActive(myId)).flatMapLatest { t ->
        if (t == null) flowOf(TripContext(null, false))
        else trips.observePickups(t.id).map { list -> TripContext(t.id, list.any { it.boxId == boxId }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripContext(null, false))

    fun withdraw(reason: String) = viewModelScope.launch {
        val b = box.value ?: return@launch
        if (b.status != "ACTIVE" || reason.trim().length < 3) return@launch
        repo.withdrawLocal(b, reason)
        SyncWorker.enqueue(ctx)
    }
    private val _history = MutableStateFlow<Result<List<HistoryItem>>?>(null)
    val history = _history.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded = _loaded.asStateFlow()

    init {
        viewModelScope.launch {
            if (repo.get(boxId) == null) runCatching { repo.pull() }
            _loaded.value = true
        }
    }

    fun loadHistory() {
        _history.value = null
        viewModelScope.launch { _history.value = runCatching { repo.history(boxId) } }
    }
}

@HiltViewModel
class MapViewModel @Inject constructor(repo: BoxRepository) : ViewModel() {
    val filter = MutableStateFlow("ALL") // ALL, NEVER, ACTIVE
    // Peta hanya kotak yang punya titik (terpasang); kotak di gudang tidak punya lokasi.
    val boxes = combine(repo.observeAll(), filter) { all, f ->
        val list = all.filter { it.lat != null && it.lng != null }
        when (f) {
            "NEVER" -> list.filter { it.status == "ACTIVE" && it.lastPickedAtMs == null }
            "ACTIVE" -> list.filter { it.status == "ACTIVE" }
            else -> list
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

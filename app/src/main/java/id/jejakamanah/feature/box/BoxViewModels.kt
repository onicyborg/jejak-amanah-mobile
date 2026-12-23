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
import id.jejakamanah.data.repository.userMessage
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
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

@HiltViewModel
class BoxDetailViewModel @Inject constructor(
    private val repo: BoxRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    val boxId: String = checkNotNull(handle["id"])
    val box = repo.observe(boxId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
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

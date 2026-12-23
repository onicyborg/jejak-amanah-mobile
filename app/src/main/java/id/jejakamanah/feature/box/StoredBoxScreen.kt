package id.jejakamanah.feature.box

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.sync.SyncWorker
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.SelectField
import id.jejakamanah.core.ui.component.SelectOption
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.SessionState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StoredBoxUi(
    val code: String = "",
    val areaId: String? = null,
    val notes: String = "",
    val error: String? = null,
    val saving: Boolean = false,
    val savedId: String? = null,
)

@HiltViewModel
class StoredBoxViewModel @Inject constructor(
    private val repo: BoxRepository,
    private val session: SessionRepository,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    private val _ui = MutableStateFlow(StoredBoxUi())
    val ui = _ui.asStateFlow()
    val areas = repo.activeAreas().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun edit(f: (StoredBoxUi) -> StoredBoxUi) = _ui.update { f(it).copy(error = null) }

    fun save() {
        val s = _ui.value
        val me = (session.state.value as? SessionState.SignedIn)?.me ?: return
        val code = s.code.trim().uppercase()
        if (s.saving) return
        if (code.length < 3) return _ui.update { it.copy(error = "Isi kode yang tertulis di stiker kotak.") }
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            if (repo.byCode(code) != null) {
                _ui.update { it.copy(saving = false, error = "Kode $code sudah terdata. Cari kotaknya di daftar kotak.") }
                return@launch
            }
            val id = uuid7()
            repo.createStoredLocal(id, code, areas.value.firstOrNull { it.id == s.areaId }, s.notes, me)
            SyncWorker.enqueue(ctx)
            _ui.update { it.copy(saving = false, savedId = id) }
        }
    }
}

/** Catat kotak gudang (FR-BOX-001, BR-37): kotak yang belum dipasang. Kode diketik dari stiker. */
@Composable
fun StoredBoxScreen(onClose: () -> Unit, onSaved: (String) -> Unit, vm: StoredBoxViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val areas by vm.areas.collectAsStateWithLifecycle()
    LaunchedEffect(ui.savedId) { ui.savedId?.let(onSaved) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopBar("Catat kotak gudang", onBack = onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Banner(
                "Untuk kotak yang belum dipasang. Kotak tidak tampil di peta sampai dipasang lewat \"Pasang di sini\".",
                icon = Icons.Outlined.Info, bg = Navy100, fg = Navy800,
            )
            LabeledField(
                "Kode kotak *", ui.code, { v -> vm.edit { it.copy(code = v.uppercase()) } },
                helper = "Ketik kode yang tertulis di stiker kotak, mis. JA-BJB-0012.", error = ui.error,
            )
            SelectField(
                label = "Area",
                options = listOf(SelectOption("", "Tanpa area", "")) + areas.map { SelectOption(it.id, "${it.name} (${it.code})", it.code) },
                selectedId = ui.areaId ?: "",
                onSelect = { id -> vm.edit { it.copy(areaId = id.ifBlank { null }) } },
                placeholder = "Tanpa area",
                searchPlaceholder = "Cari nama atau kode area",
                helper = "Opsional. Area ikut tempat saat kotak dipasang.",
            )
            LabeledField("Catatan", ui.notes, { v -> vm.edit { it.copy(notes = v) } }, singleLine = false)
        }
        BottomActions { PrimaryButton("Simpan kotak gudang", vm::save, loading = ui.saving, icon = Icons.Outlined.Check) }
    }
}

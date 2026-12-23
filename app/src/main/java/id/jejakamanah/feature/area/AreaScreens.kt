package id.jejakamanah.feature.area

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.ErrorState
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.Pill
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red600
import id.jejakamanah.core.ui.theme.Slate100
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.data.remote.api.models.AreaDto
import id.jejakamanah.data.repository.AreaRepository
import id.jejakamanah.data.repository.userMessage
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** null = tutup; [area] null = tambah baru. */
data class AreaEditor(val area: AreaDto?, val code: String, val name: String, val description: String, val saving: Boolean = false, val error: String? = null)

data class AreaUi(val loading: Boolean = true, val items: List<AreaDto>? = null, val error: String? = null, val editor: AreaEditor? = null)

private val CODE = Regex("^[A-Z]{2,6}$")

@HiltViewModel
class AreasViewModel @Inject constructor(private val repo: AreaRepository) : ViewModel() {
    private val _ui = MutableStateFlow(AreaUi())
    val ui = _ui.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(loading = it.items == null, error = null) }
        runCatching { repo.list() }
            .onSuccess { list -> _ui.update { it.copy(loading = false, items = list) } }
            .onFailure { e -> _ui.update { it.copy(loading = false, error = e.userMessage()) } }
    }

    fun openNew() = _ui.update { it.copy(editor = AreaEditor(null, "", "", "")) }
    fun openEdit(a: AreaDto) = _ui.update { it.copy(editor = AreaEditor(a, a.code, a.name, a.description.orEmpty())) }
    fun close() = _ui.update { it.copy(editor = null) }
    fun edit(f: (AreaEditor) -> AreaEditor) = _ui.update { s -> s.copy(editor = s.editor?.let { f(it).copy(error = null) }) }

    fun save() {
        val e = _ui.value.editor ?: return
        val code = e.code.trim()
        val name = e.name.trim()
        val err = when {
            !CODE.matches(code) -> "Kode area berisi 2–6 huruf, misalnya BJB."
            name.length < 2 -> "Nama area minimal 2 huruf."
            else -> null
        }
        if (err != null) { _ui.update { it.copy(editor = e.copy(error = err)) }; return }
        submit {
            val a = e.area
            if (a == null) repo.create(code, name, e.description.trim().ifBlank { null })
            else repo.update(a.id, code = code.takeIf { it != a.code }, name = name, description = e.description.trim())
        }
    }

    fun toggleActive() {
        val a = _ui.value.editor?.area ?: return
        submit { repo.update(a.id, isActive = !a.isActive) }
    }

    private fun submit(block: suspend () -> AreaDto) = viewModelScope.launch {
        _ui.update { it.copy(editor = it.editor?.copy(saving = true, error = null)) }
        runCatching { block() }
            .onSuccess { saved ->
                _ui.update { s ->
                    val list = s.items.orEmpty().filterNot { it.id == saved.id } + saved
                    s.copy(items = list.sortedBy { it.code }, editor = null)
                }
            }
            .onFailure { e -> _ui.update { it.copy(editor = it.editor?.copy(saving = false, error = e.userMessage())) } }
    }
}

/** Kelola area oleh tim lapangan (FR-MST-001). Tidak ada hapus: area dinonaktifkan saja. */
@Composable
fun AreasScreen(onBack: () -> Unit, vm: AreasViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar("Kelola area", onBack = onBack)
        when {
            ui.items == null && ui.loading -> Column(Modifier.weight(1f)) { LoadingState() }
            ui.items == null -> Column(Modifier.weight(1f)) { ErrorState(ui.error ?: "", vm::load) }
            ui.items!!.isEmpty() -> Column(Modifier.weight(1f)) {
                EmptyState("Belum ada area", "Tambahkan area tempat kotak amal dipasang, misalnya per kecamatan.", icon = Icons.Outlined.Map)
            }
            else -> {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Cari nama atau kode area", color = Slate500) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Slate500) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp),
                )
                val q = query.trim()
                val shown = ui.items!!.filter { q.isEmpty() || it.name.contains(q, true) || it.code.contains(q, true) }
                LazyColumn(Modifier.weight(1f)) {
                    if (shown.isEmpty()) item { Text("Tidak ada area yang cocok dengan \"$q\".", Modifier.padding(16.dp), color = Slate500) }
                    items(shown, key = { it.id }) { a ->
                        AreaRow(a) { vm.openEdit(a) }
                        HorizontalDivider(color = Slate200)
                    }
                }
            }
        }
        BottomActions { PrimaryButton("Tambah area", vm::openNew, icon = Icons.Outlined.Add) }
    }
    ui.editor?.let { AreaDialog(it, vm) }
}

@Composable
private fun AreaRow(a: AreaDto, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Ubah area", onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (a.isActive) MaterialTheme.colorScheme.onBackground else Slate500)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(a.code, Navy100, Navy800)
                Text(if (a.boxSeq == 0) "Belum ada kotak" else "${a.boxSeq} kotak", style = MaterialTheme.typography.bodySmall, color = Slate500)
                if (!a.isActive) Pill("Nonaktif", Slate100, Slate700)
            }
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Slate500)
    }
}

@Composable
private fun AreaDialog(e: AreaEditor, vm: AreasViewModel) {
    val a = e.area
    val codeLocked = (a?.boxSeq ?: 0) > 0
    var confirmToggle by remember(a?.id) { mutableStateOf(false) }
    LaunchedEffect(a?.isActive) { confirmToggle = false }
    AlertDialog(
        onDismissRequest = { if (!e.saving) vm.close() },
        title = { Text(if (a == null) "Tambah area" else "Ubah area") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LabeledField(
                    "Kode area *", e.code,
                    { v -> vm.edit { it.copy(code = v.filter(Char::isLetter).uppercase().take(6)) } },
                    enabled = !codeLocked && !e.saving,
                    helper = if (codeLocked) "Kode tidak bisa diganti karena sudah tercetak di stiker kotak." else "2–6 huruf, dipakai di kode kotak: JA-${e.code.ifBlank { "KODE" }}-0001",
                )
                LabeledField("Nama area *", e.name, { v -> vm.edit { it.copy(name = v.take(100)) } }, enabled = !e.saving, placeholder = "Contoh: Banjarbaru Kota")
                LabeledField("Keterangan", e.description, { v -> vm.edit { it.copy(description = v.take(500)) } }, enabled = !e.saving, singleLine = false, helper = "Opsional, misalnya batas wilayah.")
                if (a != null) {
                    if (!confirmToggle) {
                        TextButton(onClick = { confirmToggle = true }, enabled = !e.saving) {
                            Text(if (a.isActive) "Nonaktifkan area" else "Aktifkan lagi", color = if (a.isActive) Red600 else Navy800)
                        }
                    } else {
                        Text(
                            if (a.isActive) "Area nonaktif tidak bisa dipilih untuk kotak baru. Kotak yang sudah ada tetap aman." else "Area akan bisa dipilih lagi untuk kotak baru.",
                            style = MaterialTheme.typography.bodySmall, color = Slate700,
                        )
                        Row {
                            TextButton(onClick = { confirmToggle = false }) { Text("Batal") }
                            TextButton(onClick = vm::toggleActive, enabled = !e.saving) {
                                Text(if (a.isActive) "Ya, nonaktifkan" else "Ya, aktifkan", color = if (a.isActive) Red600 else Navy800)
                            }
                        }
                    }
                }
                e.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = vm::save, enabled = !e.saving) { Text(if (e.saving) "Menyimpan…" else "Simpan", fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = vm::close, enabled = !e.saving) { Text("Batal") } },
    )
}

package id.jejakamanah.feature.box

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.FilterChipPill
import id.jejakamanah.core.ui.component.LoadingState
import id.jejakamanah.core.ui.component.Pill
import id.jejakamanah.core.ui.component.TopBar
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.Amber100
import id.jejakamanah.core.ui.theme.Amber800
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.JetBrainsMono
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.repository.photos

/** M07 Daftar & cari kotak. Data dari HP (bisa tanpa sinyal); tarik ke bawah untuk menyegarkan. */
@Composable
fun BoxListScreen(
    canCreate: Boolean,
    onBack: (() -> Unit)?,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    vm: BoxListViewModel = hiltViewModel(),
) {
    val f by vm.filter.collectAsStateWithLifecycle()
    val boxes by vm.boxes.collectAsStateWithLifecycle()
    val areas by vm.areas.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Kotak amal", onBack = onBack) {
                IconButton(onClick = onScan) { Icon(Icons.Outlined.QrCodeScanner, "Scan QR kotak", tint = Navy800) }
            }
            Column(Modifier.background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = f.q,
                    onValueChange = { q -> vm.filter.value = f.copy(q = q) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text("Cari kode atau nama tempat", color = Slate500) },
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipPill("Semua area", f.areaId == null) { vm.filter.value = f.copy(areaId = null) }
                    areas.forEach { a -> FilterChipPill(a.name, f.areaId == a.id) { vm.filter.value = f.copy(areaId = if (f.areaId == a.id) null else a.id) } }
                    FilterChipPill("Aktif", f.activeOnly) { vm.filter.value = f.copy(activeOnly = !f.activeOnly) }
                    FilterChipPill("Draft", f.draftOnly) { vm.filter.value = f.copy(draftOnly = !f.draftOnly) }
                }
            }
            HorizontalDivider(color = Slate200)
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
                val list = boxes
                when {
                    list == null -> LoadingState()
                    list.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            error?.let { Banner(it, modifier = Modifier.padding(16.dp)) }
                            EmptyState(
                                if (f == BoxFilter()) "Belum ada kotak" else "Tidak ada yang cocok",
                                if (f == BoxFilter()) "Kotak yang Anda daftarkan akan muncul di sini." else "Coba kata kunci atau filter lain.",
                            )
                        }
                    }
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 12.dp, 16.dp, 96.dp)) {
                        item {
                            error?.let { Banner(it, modifier = Modifier.padding(bottom = 10.dp)) }
                            val draft = list.count { it.dataStatus == "DRAFT" }
                            Text("${list.size} kotak · $draft belum terverifikasi", style = MaterialTheme.typography.bodySmall, color = Slate500, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        items(list, key = { it.id }) { b ->
                            BoxRow(b) { onOpen(b.id) }
                        }
                    }
                }
            }
        }
        if (canCreate) {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Navy800,
                contentColor = Color.White,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("Tambah kotak", style = MaterialTheme.typography.labelLarge) },
            )
        }
    }
}

@Composable
fun BoxRow(b: BoxEntity, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color.White, MaterialTheme.shapes.small).clickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxPhoto(b.photos().firstOrNull { it.kind == "STOREFRONT" }?.mediaId ?: b.photos().firstOrNull()?.mediaId, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(b.placeName, style = MaterialTheme.typography.titleMedium)
            Text("${b.codeLabel()} · ${b.areaName}", style = MaterialTheme.typography.bodySmall, color = Slate500, fontFamily = if (b.code != null) JetBrainsMono else null)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    b.pendingSync -> PendingPill()
                    b.status != "ACTIVE" -> BoxStatusPill(b.status)
                    b.lastPickedAtMs != null -> {
                        val d = daysSince(b.lastPickedAtMs) ?: 0
                        if ((b.targetIntervalDays ?: 14) < d) Pill("$d hari lalu", Amber100, Amber800) else Pill("$d hari lalu", Green100, Green800)
                    }
                    else -> DataStatusPill(b.dataStatus)
                }
            }
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Slate500)
    }
    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
}

package id.jejakamanah.feature.map

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.jejakamanah.feature.box.displayName
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.ui.component.EmptyState
import id.jejakamanah.core.ui.component.FilterChipPill
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.map.BoxClusterMap
import id.jejakamanah.core.ui.map.MapPoint
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.Green600
import id.jejakamanah.core.ui.theme.JetBrainsMono
import id.jejakamanah.core.ui.theme.Navy600
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.data.repository.photos
import id.jejakamanah.feature.box.MapViewModel
import id.jejakamanah.feature.box.codeLabel
import id.jejakamanah.feature.box.markerColor
import id.jejakamanah.feature.box.navigateUri
import kotlin.math.hypot

/** M06 Peta kotak amal (dari data di HP, jadi tetap tampil tanpa sinyal). */
@Composable
fun MapScreen(onOpen: (String) -> Unit, onList: () -> Unit, vm: MapViewModel = hiltViewModel()) {
    val boxes by vm.boxes.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<BoxEntity?>(null) }
    var mapFailed by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(Color(0xFFE8EFE6))) {
        if (boxes.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("Belum ada kotak di peta", "Kotak yang sudah didata akan tampil di sini.")
            }
        } else if (!mapFailed) {
            val points = remember(boxes) { boxes.map { MapPoint(it.id, it.lat!!, it.lng!!, markerColor(it)) } }
            BoxClusterMap(
                points, selected?.id, onSelect = { id -> selected = boxes.find { it.id == id } }, onFail = { mapFailed = true },
                modifier = Modifier.fillMaxSize(), top = 140.dp, bottom = if (selected != null) 170.dp else 0.dp,
            )
        } else {
            SimpleBoxMap(boxes, selected?.id) { selected = it }
        }
        Column(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Peta kotak amal", style = MaterialTheme.typography.titleLarge, color = Navy800, modifier = Modifier.weight(1f))
                IconButton(onClick = onList) { Icon(Icons.AutoMirrored.Outlined.List, "Daftar kotak", tint = Navy800) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipPill("Semua", filter == "ALL") { vm.filter.value = "ALL" }
                FilterChipPill("Belum pernah diambil", filter == "NEVER") { vm.filter.value = "NEVER" }
                FilterChipPill("Aktif", filter == "ACTIVE") { vm.filter.value = "ACTIVE" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Legend(Green600, "Sudah diambil")
                Legend(Navy600, "Belum pernah")
                Legend(Color(0xFF94A3B8), "Nonaktif")
            }
        }
        selected?.let { b ->
            Column(
                Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().background(Color.White, MaterialTheme.shapes.medium).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BoxPhoto(b.photos().firstOrNull()?.mediaId, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(b.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull(b.codeLabel(), b.areaName).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Slate500, fontFamily = if (b.code != null) JetBrainsMono else null)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Navigasi", { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(navigateUri(b.lat!!, b.lng!!)))) }, Modifier.weight(1f), Icons.Outlined.Navigation)
                    Button(onClick = { onOpen(b.id) }, modifier = Modifier.weight(1f).size(width = 0.dp, height = 48.dp), shape = MaterialTheme.shapes.small) { Text("Detail") }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Slate500)
    }
}

/** Cadangan bila latar peta gagal dimuat (mis. belum pernah ada sinyal): titik digambar menurut koordinat, bisa diketuk. */
@Composable
private fun SimpleBoxMap(boxes: List<BoxEntity>, selectedId: String?, onSelect: (BoxEntity?) -> Unit) {
    // Rentang minimal ±100 m, titik dipusatkan agar kotak yang berdekatan tidak menempel di tepi.
    // MapViewModel hanya mengirim kotak yang punya titik.
    val spanLat = (boxes.maxOf { it.lat!! } - boxes.minOf { it.lat!! }).coerceAtLeast(0.002) * 1.2
    val spanLng = (boxes.maxOf { it.lng!! } - boxes.minOf { it.lng!! }).coerceAtLeast(0.002) * 1.2
    val minLat = (boxes.maxOf { it.lat!! } + boxes.minOf { it.lat!! }) / 2 - spanLat / 2
    val minLng = (boxes.maxOf { it.lng!! } + boxes.minOf { it.lng!! }) / 2 - spanLng / 2
    Column(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().padding(top = 150.dp, bottom = 170.dp, start = 24.dp, end = 24.dp).pointerInput(boxes) {
                detectTapGestures { tap ->
                    val hit = boxes.minByOrNull { b -> val p = project(b, size.width.toFloat(), size.height.toFloat(), minLat, minLng, spanLat, spanLng); hypot(p.x - tap.x, p.y - tap.y) }
                    val p = hit?.let { project(it, size.width.toFloat(), size.height.toFloat(), minLat, minLng, spanLat, spanLng) }
                    onSelect(if (p != null && hypot(p.x - tap.x, p.y - tap.y) < 60f) hit else null)
                }
            },
        ) {
            drawRect(Slate200, style = Stroke(2f))
            boxes.forEach { b ->
                val p = project(b, size.width, size.height, minLat, minLng, spanLat, spanLng)
                val sel = b.id == selectedId
                drawCircle(Color.White, if (sel) 22f else 16f, p)
                drawCircle(markerColor(b), if (sel) 17f else 12f, p)
            }
        }
    }
}

private fun project(b: BoxEntity, w: Float, h: Float, minLat: Double, minLng: Double, spanLat: Double, spanLng: Double) = Offset(
    ((b.lng!! - minLng) / spanLng * w).toFloat(),
    (h - (b.lat!! - minLat) / spanLat * h).toFloat(),
)

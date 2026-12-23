package id.jejakamanah.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.database.LocalPhotoEntity
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.ui.component.LabeledField
import id.jejakamanah.core.ui.photo.BoxPhoto
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red600
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500
import id.jejakamanah.feature.auth.SecureScreen

/** Catatan foto bukti yang baru diambil; diunggah oleh antrean atau langsung sebelum langkah uang. */
fun localPhoto(mediaId: String, ownerId: String, purpose: String, p: ProcessedPhoto, fix: GeoFix?) = LocalPhotoEntity(
    mediaId = mediaId, boxId = ownerId, kind = purpose, filePath = p.file.absolutePath, sha256 = p.sha256,
    sizeBytes = p.sizeBytes, lat = fix?.lat, lng = fix?.lng, accuracyM = fix?.accuracyM, isMock = fix?.isMock ?: false,
    capturedAtMs = p.capturedAtMs, purpose = purpose,
)

/** Kotak foto bukti: ketuk untuk membuka kamera aplikasi (BR-24), ketuk lagi untuk mengulang. */
@Composable
fun EvidenceSlot(label: String, mediaId: String?, required: Boolean, onTake: () -> Unit, helper: String? = null, error: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label + if (required) " *" else " (boleh dilewati)", style = MaterialTheme.typography.bodyMedium)
        Box(
            Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.medium)
                .border(1.dp, if (error != null) Red600 else Slate200, MaterialTheme.shapes.medium)
                .background(Color.White).clickable(onClick = onTake),
            contentAlignment = Alignment.Center,
        ) {
            if (mediaId != null) {
                BoxPhoto(mediaId, Modifier.matchParentSize(), contentDescription = label)
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).background(Navy800, MaterialTheme.shapes.small).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.CameraAlt, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Foto ulang", style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.CameraAlt, null, tint = Navy800, modifier = Modifier.size(32.dp))
                    Text("Ambil foto", style = MaterialTheme.typography.labelLarge, color = Navy800)
                }
            }
        }
        (error ?: helper)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (error != null) Red600 else Slate500) }
    }
}

/** Isian 6 angka kode keamanan (Google Authenticator). Layar dikunci dari screenshot (NFR-SEC-08). */
@Composable
fun TotpField(value: String, onChange: (String) -> Unit, error: String? = null, label: String = "Kode keamanan (6 angka)") {
    SecureScreen()
    LabeledField(
        label, value, { v -> onChange(v.filter(Char::isDigit).take(6)) },
        keyboard = KeyboardType.NumberPassword, error = error,
        helper = "Buka Google Authenticator, lihat 6 angka untuk Jejak Amanah.",
    )
}

@Composable
fun MonoText(text: String, modifier: Modifier = Modifier, color: Color = Navy800) =
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, color = color)

fun tripStatusLabel(s: String) = when (s) {
    "IN_PROGRESS" -> "Berlangsung"
    "AWAITING_CONFIRM" -> "Menunggu konfirmasi"
    "IN_CASH" -> "Di kas lapangan"
    "COUNTED" -> "Sudah dihitung"
    "CANCELLED" -> "Dibatalkan"
    else -> s
}

val PICKUP_CONDITIONS = listOf(
    "NORMAL" to "Normal, ada isinya",
    "EMPTY" to "Kosong",
    "DAMAGED" to "Rusak",
    "LOST" to "Kotak hilang",
    "PLACE_CLOSED" to "Tempat tutup",
    "RELOCATED" to "Kotak dipindah",
)

fun conditionLabel(c: String) = PICKUP_CONDITIONS.firstOrNull { it.first == c }?.second ?: c

package id.jejakamanah.feature.box

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.ui.component.Pill
import id.jejakamanah.core.ui.theme.Amber100
import id.jejakamanah.core.ui.theme.Amber800
import id.jejakamanah.core.ui.theme.Green100
import id.jejakamanah.core.ui.theme.Green600
import id.jejakamanah.core.ui.theme.Green800
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy600
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Red100
import id.jejakamanah.core.ui.theme.Red800
import id.jejakamanah.core.ui.theme.Slate100
import id.jejakamanah.core.ui.theme.Slate700
import id.jejakamanah.domain.model.BOX_STATUS_LABEL
import java.util.concurrent.TimeUnit

@Composable
fun BoxStatusPill(status: String) {
    val (bg, fg) = when (status) {
        "ACTIVE" -> Green100 to Green800
        "DAMAGED", "LOST" -> Red100 to Red800
        else -> Slate100 to Slate700
    }
    Pill(BOX_STATUS_LABEL[status] ?: status, bg, fg)
}

@Composable
fun DataStatusPill(dataStatus: String) {
    if (dataStatus == "VERIFIED") Pill("Data terverifikasi", Green600, Color.White, Icons.Outlined.CheckCircle)
    else Pill("Draft", Navy100, Navy800)
}

@Composable
fun PendingPill() = Pill("Belum terkirim", Amber100, Amber800, Icons.Outlined.CloudUpload)

fun BoxEntity.codeLabel() = code ?: "Kode dibuat saat terkirim"

fun daysSince(ms: Long?): Long? = ms?.let { TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it) }

/** Warna marker (brand §3.8), sama dengan web. */
fun markerColor(b: BoxEntity): Color = when {
    b.status != "ACTIVE" -> Color(0xFF94A3B8)
    b.lastPickedAtMs != null -> Green600
    else -> Navy600
}

fun navigateUri(lat: Double, lng: Double) = "https://www.google.com/maps/dir/?api=1&destination=$lat,$lng"

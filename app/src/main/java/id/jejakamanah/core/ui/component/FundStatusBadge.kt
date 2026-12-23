package id.jejakamanah.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

/** Status dana (brand §3.7). Satu-satunya tempat warna status; selalu dengan label teks. */
enum class FundStatus(val label: String, val bg: Color, val fg: Color, val prefix: String = "") {
    UNCOUNTED("Belum dihitung", Amber100, Amber800),
    FIELD_HELD("Di tim lapangan", Navy100, Navy800),
    IN_HANDOVER("Menunggu penerima", Color.White, Navy800),
    TREASURER_HELD("Di bendahara", Navy800, Color.White),
    DEPOSITED("Disetor", Green100, Green800),
    VERIFIED("Terverifikasi", Green600, Color.White, prefix = "✔ "),
    DISCREPANCY("Selisih", Amber100, Amber800, prefix = "⚠ "),
    REJECTED("Ditolak", Red100, Red800),
    EXPIRED("Kedaluwarsa", Slate100, Slate700),
}

@Composable
fun FundStatusBadge(status: FundStatus, modifier: Modifier = Modifier, label: String = status.label) {
    val shape = RoundedCornerShape(999.dp)
    val base = modifier.background(status.bg, shape)
    Row(
        modifier = (if (status == FundStatus.IN_HANDOVER) base.border(1.dp, Navy600, shape) else base)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = status.prefix + label,
            color = status.fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (status == FundStatus.VERIFIED) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

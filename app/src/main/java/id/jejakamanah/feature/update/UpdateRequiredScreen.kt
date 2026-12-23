package id.jejakamanah.feature.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.jejakamanah.core.ui.component.Banner
import id.jejakamanah.core.ui.component.BottomActions
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.theme.Navy100
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.core.ui.theme.Slate500

/** Versi di bawah minimum atau server menjawab 426 (D6): aplikasi tidak bisa dipakai sampai diperbarui. */
@Composable
fun UpdateRequiredScreen(downloadUrl: String?, unsent: Int, onOpen: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.weight(1f).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(72.dp).background(Navy100, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = Navy800, modifier = Modifier.size(36.dp))
            }
            Text("Perbarui aplikasi", style = MaterialTheme.typography.headlineMedium, color = Navy800)
            Text(
                "Versi aplikasi ini sudah tidak bisa dipakai. Pasang versi terbaru supaya data tetap aman dan bisa dikirim.",
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            if (unsent > 0) Banner("Ada $unsent data belum terkirim. Data tetap tersimpan di HP dan terkirim setelah aplikasi diperbarui. Pasang pembaruan di atas aplikasi ini; jangan hapus aplikasinya dulu.")
            if (downloadUrl == null) Text("Minta tautan unduhan terbaru ke admin.", style = MaterialTheme.typography.bodySmall, color = Slate500)
        }
        BottomActions { PrimaryButton("Unduh versi terbaru", onOpen, enabled = downloadUrl != null, icon = Icons.Outlined.SystemUpdate) }
    }
}

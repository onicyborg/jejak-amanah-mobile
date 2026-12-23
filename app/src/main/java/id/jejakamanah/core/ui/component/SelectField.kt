package id.jejakamanah.core.ui.component

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.jejakamanah.core.ui.theme.Green600
import id.jejakamanah.core.ui.theme.Slate200
import id.jejakamanah.core.ui.theme.Slate500

data class SelectOption(val id: String, val label: String, val keywords: String = "")

/** Teks satu baris; bila tidak muat, berjalan pelan ke kiri supaya tetap terbaca utuh. */
@Composable
fun MarqueeText(text: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Text(
        text,
        modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_200, repeatDelayMillis = 1_500, velocity = 28.dp),
        maxLines = 1,
        color = color,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/**
 * Field pilihan (dropdown) dengan kolom cari. Daftar pilihan selebar field, bukan selebar teks terpanjang.
 * [footer] untuk aksi tambahan di bawah daftar, misalnya "Tambah area baru".
 */
@Composable
fun SelectField(
    label: String,
    options: List<SelectOption>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Pilih",
    helper: String? = null,
    error: String? = null,
    searchPlaceholder: String = "Cari…",
    footer: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var widthPx by remember { mutableIntStateOf(0) }
    val close = { open = false; query = "" }
    val selected = options.firstOrNull { it.id == selectedId }
    val borderColor = when {
        error != null -> MaterialTheme.colorScheme.error
        open -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Box {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .onSizeChanged { widthPx = it.width }
                    .border(if (open) 2.dp else 1.dp, borderColor, MaterialTheme.shapes.small)
                    .clickable(role = Role.DropdownList, onClickLabel = "Pilih $label") { open = true }
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected != null) MarqueeText(selected.label, Modifier.weight(1f))
                else Text(placeholder, Modifier.weight(1f), color = Slate500, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Icon(Icons.Outlined.ArrowDropDown, null, tint = Slate500)
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = close,
                modifier = Modifier.width(with(LocalDensity.current) { widthPx.toDp() }).heightIn(max = 380.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(searchPlaceholder, color = Slate500) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Slate500) },
                    shape = MaterialTheme.shapes.small,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                )
                val q = query.trim()
                val shown = if (q.isEmpty()) options else options.filter { it.label.contains(q, true) || it.keywords.contains(q, true) }
                if (shown.isEmpty()) {
                    Text("Tidak ada yang cocok dengan \"$q\".", Modifier.padding(16.dp), color = Slate500, style = MaterialTheme.typography.bodyMedium)
                }
                shown.forEach { o ->
                    DropdownMenuItem(
                        text = { MarqueeText(o.label) },
                        trailingIcon = if (o.id == selectedId) ({ Icon(Icons.Outlined.Check, "Dipilih", tint = Green600) }) else null,
                        onClick = { onSelect(o.id); close() },
                    )
                }
                if (footer != null) {
                    HorizontalDivider(color = Slate200)
                    footer(close)
                }
            }
        }
        val msg = error ?: helper
        if (msg != null) Text(msg, style = MaterialTheme.typography.bodySmall, color = if (error != null) MaterialTheme.colorScheme.error else Slate500)
    }
}

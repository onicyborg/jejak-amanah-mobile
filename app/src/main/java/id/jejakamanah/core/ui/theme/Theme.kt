package id.jejakamanah.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Brand §9.3. Warna dinamis (Material You) sengaja tidak dipakai agar brand konsisten.
private val LightColors = lightColorScheme(
    primary = Navy800, onPrimary = Color.White,
    primaryContainer = Navy100, onPrimaryContainer = Navy900,
    secondary = Navy600, onSecondary = Color.White,
    tertiary = Green600, onTertiary = Color.White,
    tertiaryContainer = Green100, onTertiaryContainer = Green800,
    error = Red600, onError = Color.White,
    errorContainer = Red100, onErrorContainer = Red800,
    background = Slate50, onBackground = Slate900,
    surface = Color.White, onSurface = Slate900,
    surfaceVariant = Navy50, onSurfaceVariant = Slate700,
    outline = Slate200,
    // Dialog, menu, dan lembar memakai warna "container"; tanpa ini Material memberi ungu muda bawaan.
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White, surfaceTint = Color.Transparent,
)

@Composable
fun JejakAmanahTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = JejakAmanahTypography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), // tombol & input
            medium = RoundedCornerShape(16.dp), // kartu
            large = RoundedCornerShape(20.dp),
        ),
        content = content,
    )
}

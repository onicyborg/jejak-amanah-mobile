package id.jejakamanah.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.jejakamanah.R

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)

/** Untuk kode STR-…, SRT-…, PJL-… */
val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, weight: FontWeight, lineHeight: Int) =
    TextStyle(fontFamily = PlusJakartaSans, fontSize = size.sp, fontWeight = weight, lineHeight = lineHeight.sp)

/** Nominal besar "Dana di tangan Anda" (amount-xl, brand §4.3). Angka tabular. */
val AmountXl = style(32, FontWeight.Bold, 40).copy(fontFeatureSettings = "tnum")

// Skala mobile brand §4.3: isi 18 sp, minimum 16 sp, tombol 16 sp semibold.
val JejakAmanahTypography = Typography(
    headlineMedium = style(24, FontWeight.Bold, 32), // title-lg
    titleLarge = style(20, FontWeight.SemiBold, 28), // title-md
    titleMedium = style(18, FontWeight.SemiBold, 26),
    bodyLarge = style(18, FontWeight.Normal, 26), // body-lg
    bodyMedium = style(16, FontWeight.Normal, 24), // body-md
    labelLarge = style(16, FontWeight.SemiBold, 24), // tombol
    bodySmall = style(14, FontWeight.Medium, 20), // caption
    labelMedium = style(14, FontWeight.Medium, 20),
)

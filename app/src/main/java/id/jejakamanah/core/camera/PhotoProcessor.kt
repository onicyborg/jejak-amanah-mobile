package id.jejakamanah.core.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import id.jejakamanah.R
import id.jejakamanah.core.location.GeoFix
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

data class ProcessedPhoto(val file: File, val sha256: String, val sizeBytes: Long, val capturedAtMs: Long)

/**
 * Baris watermark (SRS §12): waktu di zona tempat foto diambil (WIB/WITA/WIT), koordinat + akurasi, nama, konteks.
 * Zona = zona waktu HP, yang diatur otomatis dari jaringan operator di tempat itu.
 */
fun watermarkLines(
    atMs: Long,
    fix: GeoFix?,
    userName: String,
    context: String,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
): List<String> {
    val time = id.jejakamanah.core.format.formatDateTimeIn(java.time.Instant.ofEpochMilli(atMs), zone)
    val loc = fix?.let { "%.5f, %.5f (±%d m)".format(Locale.US, it.lat, it.lng, it.accuracyM.roundToInt()) } ?: "Lokasi belum didapat"
    return listOf("$time · $loc", "$userName · $context")
}

/**
 * Olah foto kamera: putar sesuai EXIF, sisi terpanjang 1600 px, tanam watermark, JPEG 80,
 * tulis EXIF waktu + GPS, lalu SHA-256 dari berkas akhir (diperiksa server saat complete).
 */
fun processPhoto(ctx: Context, raw: File, out: File, lines: List<String>, fix: GeoFix?, atMs: Long): ProcessedPhoto {
    val orientation = ExifInterface(raw).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(raw.path, bounds)
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
    var bmp = BitmapFactory.decodeFile(raw.path, BitmapFactory.Options().apply { inSampleSize = sample })
    val rotate = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val scale = 1600f / max(bmp.width, bmp.height)
    val m = Matrix().apply {
        if (scale < 1f) postScale(scale, scale)
        postRotate(rotate)
    }
    if (rotate != 0f || scale < 1f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    val mutable = bmp.copy(Bitmap.Config.ARGB_8888, true)
    drawWatermark(ctx, mutable, lines)

    out.parentFile?.mkdirs()
    out.outputStream().use { mutable.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    ExifInterface(out).apply {
        // Sama dengan watermark: jam setempat + selisihnya dari UTC.
        val zone = TimeZone.getDefault()
        val fmt = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = zone }
        setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, fmt.format(atMs))
        setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, SimpleDateFormat("XXX", Locale.US).apply { timeZone = zone }.format(atMs))
        fix?.let { setLatLong(it.lat, it.lng) }
        saveAttributes()
    }
    raw.delete()
    val bytes = out.readBytes()
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    return ProcessedPhoto(out, sha, bytes.size.toLong(), atMs)
}

private fun drawWatermark(ctx: Context, bmp: Bitmap, lines: List<String>) {
    val c = Canvas(bmp)
    val textSize = bmp.width / 38f
    val pad = textSize * 0.7f
    val font = runCatching { ResourcesCompat.getFont(ctx, R.font.plus_jakarta_sans_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; this.textSize = textSize; typeface = font }
    val boxH = pad * 2 + textSize * 1.35f * (lines.size + 1)
    c.drawRect(0f, bmp.height - boxH, bmp.width.toFloat(), bmp.height.toFloat(), Paint().apply { color = Color.argb(150, 13, 27, 46) })
    var y = bmp.height - boxH + pad + textSize
    paint.color = Color.rgb(134, 239, 172)
    c.drawText("JEJAK AMANAH", pad, y, paint)
    paint.color = Color.WHITE
    lines.forEach {
        y += textSize * 1.35f
        c.drawText(it, pad, y, paint)
    }
}

/** Gambar dari galeri (hanya tangkapan layar mutasi, BR-24): perkecil ke 1600 px, JPEG 80, hitung SHA-256. */
fun importImage(ctx: Context, uri: android.net.Uri, out: File): ProcessedPhoto {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
    var bmp = ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        ?: error("Gambar tidak bisa dibaca")
    val scale = 1600f / max(bmp.width, bmp.height)
    if (scale < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
    out.parentFile?.mkdirs()
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    val bytes = out.readBytes()
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    return ProcessedPhoto(out, sha, bytes.size.toLong(), System.currentTimeMillis())
}

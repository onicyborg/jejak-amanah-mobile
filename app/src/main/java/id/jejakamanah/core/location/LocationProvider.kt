package id.jejakamanah.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Context
import android.location.Location
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class GeoFix(val lat: Double, val lng: Double, val accuracyM: Double, val isMock: Boolean, val atMs: Long)

/** Lokasi hanya diambil saat ada aksi, tidak dilacak di latar (NFR-PRV-02). */
@Singleton
class LocationProvider @Inject constructor(@ApplicationContext private val context: Context) {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Null bila izin belum ada, GPS mati, atau waktu habis. Tidak pernah melempar error ke UI. */
    @SuppressLint("MissingPermission")
    suspend fun current(): GeoFix? {
        if (!hasPermission()) return null
        val token = CancellationTokenSource()
        val loc = runCatching {
            withTimeoutOrNull(20_000) { client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token).await() }
        }.getOrNull() ?: run {
            token.cancel()
            runCatching { client.lastLocation.await() }.getOrNull()
        }
        return loc?.toFix()
    }

    private fun Location.toFix() = GeoFix(
        lat = latitude,
        lng = longitude,
        accuracyM = accuracy.toDouble(),
        isMock = if (Build.VERSION.SDK_INT >= 31) isMock else @Suppress("DEPRECATION") isFromMockProvider,
        atMs = time,
    )
}

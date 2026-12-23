package id.jejakamanah.core.ui.map

import android.content.Context
import android.provider.Settings
import kotlin.math.pow
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.jejakamanah.BuildConfig
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.all
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.expressions.Expression.toNumber
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Titik di peta. [color] mengikuti warna marker brand §3.8. */
data class MapPoint(val id: String, val lat: Double, val lng: Double, val color: Color)

private const val NAVY = "#1E3A5F"
private const val SOURCE = "boxes"
private const val CLUSTERS = "clusters"
private const val POINTS = "points"
private const val PULSE = "points-pulse"
private const val PULSE_MS = 2200L

private fun mapView(ctx: Context): MapView {
    MapLibre.getInstance(ctx)
    return MapView(ctx).apply { onCreate(null) }
}

/** MapView MapLibre yang mengikuti siklus hidup layar. [onFail] dipanggil bila gaya peta gagal dimuat (mis. tanpa sinyal pertama kali). */
@Composable
private fun rememberMapView(onFail: () -> Unit): MapView {
    val ctx = LocalContext.current
    val view = remember { mapView(ctx) }
    val fail by rememberUpdatedState(onFail)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, view) {
        val failListener = MapView.OnDidFailLoadingMapListener { fail() }
        view.addOnDidFailLoadingMapListener(failListener)
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            view.removeOnDidFailLoadingMapListener(failListener)
            view.onPause(); view.onStop(); view.onDestroy()
        }
    }
    return view
}

private fun MapLibreMap.basicUi() {
    uiSettings.isRotateGesturesEnabled = false
    uiSettings.isTiltGesturesEnabled = false
    uiSettings.isCompassEnabled = false
}

private fun hex(c: Color) = String.format("#%06X", 0xFFFFFF and c.toArgb())

private fun features(points: List<MapPoint>, selectedId: String?) = FeatureCollection.fromFeatures(
    points.map { p ->
        Feature.fromGeometry(Point.fromLngLat(p.lng, p.lat)).apply {
            addStringProperty("id", p.id)
            addStringProperty("color", hex(p.color))
            addBooleanProperty("selected", p.id == selectedId)
        }
    },
)

/**
 * Peta kotak dengan pengelompokan titik (F-MAP-01/03), MapLibre + OpenStreetMap.
 * [top]/[bottom] = ruang yang tertutup panel di atas/bawah peta, agar titik tidak tersembunyi.
 */
@Composable
fun BoxClusterMap(
    points: List<MapPoint>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onFail: () -> Unit,
    modifier: Modifier = Modifier,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
) {
    val view = rememberMapView(onFail)
    val select by rememberUpdatedState(onSelect)
    var style by remember { mutableStateOf<Style?>(null) }
    val density = LocalDensity.current
    val padTop = with(density) { top.roundToPx() }
    val padBottom = with(density) { bottom.roundToPx() }

    LaunchedEffect(view) {
        view.getMapAsync { m ->
            m.basicUi()
            m.setStyle(Style.Builder().fromUri(BuildConfig.MAP_STYLE_URL)) { s ->
                s.addSource(
                    GeoJsonSource(
                        SOURCE, features(points, selectedId),
                        GeoJsonOptions().withCluster(true).withClusterRadius(48).withClusterMaxZoom(14),
                    ),
                )
                s.addLayer(
                    CircleLayer(CLUSTERS, SOURCE).withFilter(has("point_count")).withProperties(
                        circleColor(NAVY),
                        circleRadius(step(toNumber(get("point_count")), literal(16f), stop(50, 20f), stop(500, 26f))),
                        circleStrokeWidth(3f), circleStrokeColor("#FFFFFF"),
                    ),
                )
                s.addLayer(
                    SymbolLayer("cluster-count", SOURCE).withFilter(has("point_count")).withProperties(
                        textField(get("point_count_abbreviated")), textFont(arrayOf("Noto Sans Bold")),
                        textSize(13f), textColor(AndroidColor.WHITE), textAllowOverlap(true),
                    ),
                )
                // Lingkaran lembut di sekeliling titik agar terlihat di atas peta yang ramai.
                s.addLayer(
                    CircleLayer("points-halo", SOURCE).withFilter(not(has("point_count"))).withProperties(
                        circleColor(get("color")),
                        // Titik terpilih memakai detak sebagai gantinya, agar gelombang tidak tertutup lingkaran diam.
                        circleOpacity(switchCase(get("selected"), literal(0f), literal(0.25f))),
                        circleRadius(18f),
                        circleStrokeWidth(1f), circleStrokeColor(get("color")),
                        circleStrokeOpacity(switchCase(get("selected"), literal(0f), literal(0.5f))),
                    ),
                )
                // Detak pelan, hanya untuk titik yang dipilih (lihat LaunchedEffect di bawah).
                s.addLayer(
                    CircleLayer(PULSE, SOURCE).withFilter(all(not(has("point_count")), eq(get("selected"), literal(true))))
                        .withProperties(circleColor(get("color")), circleOpacity(0f), circleRadius(12f))
                        .apply {
                            // Tanpa transisi bawaan: nilai diatur tiap frame, transisi membuatnya tersendat.
                            circleRadiusTransition = TransitionOptions(0, 0)
                            circleOpacityTransition = TransitionOptions(0, 0)
                        },
                )
                s.addLayer(
                    CircleLayer(POINTS, SOURCE).withFilter(not(has("point_count"))).withProperties(
                        circleColor(get("color")),
                        circleRadius(switchCase(get("selected"), literal(12f), literal(10f))),
                        circleStrokeWidth(3f),
                        circleStrokeColor(switchCase(get("selected"), literal(NAVY), literal("#FFFFFF"))),
                    ),
                )
                if (points.isNotEmpty()) {
                    val bounds = LatLngBounds.Builder().apply { points.forEach { include(LatLng(it.lat, it.lng)) } }
                        .include(LatLng(points[0].lat, points[0].lng)).build()
                    // Kotak yang berdekatan (atau satu kotak): jangan perbesar melewati level jalan.
                    if (bounds.latitudeSpan < 0.004 && bounds.longitudeSpan < 0.004) {
                        m.moveCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(bounds.center).zoom(16.0)
                                    .padding(0.0, padTop.toDouble(), 0.0, padBottom.toDouble()).build(),
                            ),
                        )
                    } else {
                        m.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 80, padTop + 40, 80, padBottom + 40))
                    }
                }
                style = s
            }
            m.addOnMapClickListener { at ->
                val px = m.projection.toScreenLocation(at)
                val cluster = m.queryRenderedFeatures(px, CLUSTERS).firstOrNull()
                if (cluster != null) {
                    val src = m.style?.getSourceAs<GeoJsonSource>(SOURCE)
                    val zoom = src?.getClusterExpansionZoom(cluster)?.toDouble() ?: (m.cameraPosition.zoom + 2)
                    val c = cluster.geometry() as Point
                    m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(c.latitude(), c.longitude()), zoom))
                    return@addOnMapClickListener true
                }
                select(m.queryRenderedFeatures(px, POINTS).firstOrNull()?.getStringProperty("id"))
                true
            }
        }
    }

    LaunchedEffect(style, points, selectedId) {
        style?.getSourceAs<GeoJsonSource>(SOURCE)?.setGeoJson(features(points, selectedId))
    }

    // Detak pelan titik terpilih: lingkaran membesar dan memudar setiap 2 detik.
    // Mati bila "Hapus animasi" aktif (skala animator 0). Berhenti saat layar ditinggalkan.
    val animScale = remember {
        Settings.Global.getFloat(view.context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    LaunchedEffect(style, selectedId, animScale) {
        val layer = style?.getLayerAs<CircleLayer>(PULSE) ?: return@LaunchedEffect
        if (selectedId == null || animScale == 0f) {
            layer.setProperties(circleOpacity(0f))
            return@LaunchedEffect
        }
        try {
            while (true) {
                withFrameNanos { nanos ->
                    // Gelombang keluar dari bawah titik (12 → 32), melambat di ujung dan memudar halus ke 0.
                    val t = (nanos / 1_000_000L % PULSE_MS) / PULSE_MS.toFloat()
                    val ease = 1f - (1f - t).pow(3)
                    layer.setProperties(circleRadius(12f + 20f * ease), circleOpacity(0.45f * (1f - t).pow(2)))
                }
            }
        } finally {
            layer.setProperties(circleOpacity(0f))
        }
    }

    AndroidView(factory = { view }, modifier = modifier)
}

/** Peta pemilih titik: pin tetap di tengah, peta digeser; [onMove] menerima titik tengah setelah peta berhenti. */
@Composable
fun PinPickerMap(lat: Double, lng: Double, onMove: (Double, Double) -> Unit, onFail: () -> Unit, modifier: Modifier = Modifier) {
    val view = rememberMapView(onFail)
    val move by rememberUpdatedState(onMove)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    LaunchedEffect(view) {
        view.getMapAsync { m ->
            m.basicUi()
            m.cameraPosition = CameraPosition.Builder().target(LatLng(lat, lng)).zoom(18.0).build()
            m.setStyle(Style.Builder().fromUri(BuildConfig.MAP_STYLE_URL))
            m.addOnCameraIdleListener { m.cameraPosition.target?.let { move(it.latitude, it.longitude) } }
            map = m
        }
    }
    // Titik baru dari GPS ("Pakai lokasi saya"): pindahkan peta. Geseran dari peta sendiri (< ~1 m) diabaikan.
    LaunchedEffect(map, lat, lng) {
        val m = map ?: return@LaunchedEffect
        val t = m.cameraPosition.target ?: return@LaunchedEffect
        if (t.distanceTo(LatLng(lat, lng)) > 1.0) m.animateCamera(CameraUpdateFactory.newLatLng(LatLng(lat, lng)))
    }
    AndroidView(factory = { view }, modifier = modifier)
}

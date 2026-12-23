package id.jejakamanah.feature.qr

import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import id.jejakamanah.core.ui.component.CAMERA
import id.jejakamanah.core.ui.component.PermissionGate
import id.jejakamanah.core.ui.component.SecondaryButton
import id.jejakamanah.core.ui.theme.Navy950
import java.util.concurrent.Executors

private val BOX_QR = Regex("^JA:BOX:([0-9a-fA-F-]{36})$")

/** Isi stiker QR kotak `JA:BOX:{uuid}` (FR-BOX-013/014). Selain itu ditolak. */
fun parseBoxQr(raw: String): String? = BOX_QR.find(raw.trim())?.groupValues?.get(1)?.lowercase()

@Composable
fun ScanQrScreen(onClose: () -> Unit, onSearchByCode: () -> Unit, onFound: (String) -> Unit) {
    PermissionGate(
        CAMERA,
        title = "Izinkan kamera",
        reason = "Kamera dipakai untuk membaca stiker QR di kotak amal.",
        onCancel = onClose,
    ) { ScanBody(onClose, onSearchByCode, onFound) }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun ScanBody(onClose: () -> Unit, onSearchByCode: () -> Unit, onFound: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var torch by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    val previewView = remember { PreviewView(ctx) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()) }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                val img = proxy.image
                if (img == null || done) { proxy.close(); return@setAnalyzer }
                scanner.process(InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener { codes ->
                        val raw = codes.firstOrNull()?.rawValue ?: return@addOnSuccessListener
                        val id = parseBoxQr(raw)
                        if (id != null && !done) {
                            done = true
                            onFound(id)
                        } else if (id == null) {
                            message = "QR ini bukan stiker kotak Jejak Amanah. Coba stiker yang lain, atau cari dengan kode."
                        }
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            provider.unbindAll()
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() }
            executor.shutdown()
            scanner.close()
        }
    }

    Box(Modifier.fillMaxSize().background(Navy950)) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        Row(Modifier.fillMaxWidth().background(Navy950.copy(alpha = 0.7f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Tutup", tint = Color.White) }
            Text("Scan QR kotak", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
            IconButton(onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                Icon(if (torch) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff, if (torch) "Senter nyala" else "Senter mati", tint = Color.White)
            }
        }
        Canvas(Modifier.align(Alignment.Center).size(240.dp)) {
            val l = size.minDimension / 6
            val w = 6.dp.toPx()
            val s = size
            listOf(
                Offset(0f, 0f) to listOf(Offset(l, 0f), Offset(0f, l)),
                Offset(s.width, 0f) to listOf(Offset(s.width - l, 0f), Offset(s.width, l)),
                Offset(0f, s.height) to listOf(Offset(l, s.height), Offset(0f, s.height - l)),
                Offset(s.width, s.height) to listOf(Offset(s.width - l, s.height), Offset(s.width, s.height - l)),
            ).forEach { (c, ends) -> ends.forEach { drawLine(Color.White, c, it, w, StrokeCap.Square) } }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Navy950.copy(alpha = 0.7f)).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(message ?: "Arahkan kamera ke stiker QR di kotak amal", color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Box(Modifier.background(Color.White, MaterialTheme.shapes.small)) {
                SecondaryButton("Cari dengan kode", onSearchByCode, icon = Icons.Outlined.Search)
            }
        }
    }
}

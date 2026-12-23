package id.jejakamanah.feature.camera

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.camera.processPhoto
import id.jejakamanah.core.camera.watermarkLines
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.ui.component.CAMERA_LOCATION
import id.jejakamanah.core.ui.component.PermissionGate
import id.jejakamanah.core.ui.theme.Navy950
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * M10 Kamera bukti: hanya kamera aplikasi (BR-24). Watermark tampil di layar dan ditanam ke foto.
 * [locate] dipanggil saat kamera dibuka agar koordinat di watermark segar.
 */
@Composable
fun CameraCapture(
    title: String,
    userName: String,
    contextLabel: String,
    mediaId: String,
    locate: suspend () -> GeoFix?,
    onClose: () -> Unit,
    onCaptured: (ProcessedPhoto, GeoFix?) -> Unit,
) {
    PermissionGate(
        CAMERA_LOCATION,
        title = "Izinkan kamera & lokasi",
        reason = "Foto bukti diambil langsung dari aplikasi dan diberi tanda waktu serta lokasi, supaya jelas kapan dan di mana foto diambil. Lokasi hanya dipakai saat Anda mengambil foto.",
        onCancel = onClose,
    ) {
        CameraBody(title, userName, contextLabel, mediaId, locate, onClose, onCaptured)
    }
}

@Composable
private fun CameraBody(
    title: String,
    userName: String,
    contextLabel: String,
    mediaId: String,
    locate: suspend () -> GeoFix?,
    onClose: () -> Unit,
    onCaptured: (ProcessedPhoto, GeoFix?) -> Unit,
) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var fix by remember { mutableStateOf<GeoFix?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var flash by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    LaunchedEffect(Unit) { fix = locate() }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    LaunchedEffect(flash) { capture.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF }
    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } }
    }

    val lines = watermarkLines(now, fix, userName, contextLabel)
    Box(Modifier.fillMaxSize().background(Navy950)) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        Row(
            Modifier.fillMaxWidth().background(Navy950.copy(alpha = 0.7f)).statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Tutup kamera", tint = Color.White) }
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().background(Navy950.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White) }
                if (fix == null) Text("Mencari lokasi GPS…", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFDE68A))
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFCA5A5)) }
            }
            Row(
                Modifier.fillMaxWidth().background(Navy950).navigationBarsPadding().padding(vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(48.dp))
                Box(
                    Modifier.size(76.dp).semantics { contentDescription = "Ambil foto" }.border(4.dp, Color.White, CircleShape).padding(6.dp).background(Color.White, CircleShape)
                        .clickable(enabled = !busy, onClickLabel = "Ambil foto", role = Role.Button) {
                            busy = true
                            error = null
                            val raw = File(ctx.cacheDir, "raw-$mediaId.jpg")
                            capture.takePicture(
                                ImageCapture.OutputFileOptions.Builder(raw).build(),
                                ContextCompat.getMainExecutor(ctx),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        scope.launch {
                                            val at = System.currentTimeMillis()
                                            val out = File(ctx.filesDir, "media/$mediaId.jpg")
                                            val p = withContext(Dispatchers.Default) {
                                                runCatching { processPhoto(ctx, raw, out, watermarkLines(at, fix, userName, contextLabel), fix, at) }
                                            }
                                            busy = false
                                            p.onSuccess { onCaptured(it, fix) }.onFailure { error = "Foto gagal diproses. Coba lagi." }
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        busy = false
                                        error = "Kamera gagal mengambil foto. Coba lagi."
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) { if (busy) CircularProgressIndicator(Modifier.size(32.dp)) }
                IconButton(onClick = { flash = !flash }, modifier = Modifier.size(48.dp)) {
                    Icon(if (flash) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff, if (flash) "Lampu kilat nyala" else "Lampu kilat mati", tint = Color.White)
                }
            }
        }
    }
}

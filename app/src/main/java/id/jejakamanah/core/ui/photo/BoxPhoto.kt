package id.jejakamanah.core.ui.photo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import id.jejakamanah.core.ui.theme.Navy200
import id.jejakamanah.core.ui.theme.Navy400

/** Mencari alamat foto: berkas lokal bila diambil di HP ini, atau URL sementara dari server. */
fun interface PhotoResolver {
    suspend fun url(mediaId: String, thumb: Boolean): String?
}

val LocalPhotoResolver = compositionLocalOf<PhotoResolver> { PhotoResolver { _, _ -> null } }

@Composable
fun BoxPhoto(mediaId: String?, modifier: Modifier = Modifier, thumb: Boolean = true, contentDescription: String? = null) {
    val resolver = LocalPhotoResolver.current
    val url by produceState<String?>(null, mediaId) { value = mediaId?.let { resolver.url(it, thumb) } }
    var failed by remember(url) { mutableStateOf(false) }
    Box(modifier.background(Navy200), contentAlignment = Alignment.Center) {
        if (url != null && !failed) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                onError = { failed = true },
            )
        } else {
            Icon(if (mediaId == null) Icons.Outlined.Image else Icons.Outlined.ImageNotSupported, contentDescription, tint = Navy400)
        }
    }
}

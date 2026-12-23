package id.jejakamanah

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import id.jejakamanah.core.security.AppLock
import id.jejakamanah.core.ui.component.PrimaryButton
import id.jejakamanah.core.ui.photo.LocalPhotoResolver
import id.jejakamanah.core.ui.photo.PhotoResolver
import id.jejakamanah.core.ui.theme.JejakAmanahTheme
import id.jejakamanah.core.ui.theme.Navy800
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.SessionState
import id.jejakamanah.feature.app.JejakAmanahRoot
import javax.inject.Inject

/** FragmentActivity (bukan ComponentActivity) karena BiometricPrompt untuk kunci aplikasi (M04). */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var boxes: BoxRepository
    @Inject lateinit var lock: AppLock
    @Inject lateinit var session: SessionRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val resolver = remember { PhotoResolver { id, thumb -> boxes.photoUrl(id, thumb) } }
            val locked by lock.locked.collectAsStateWithLifecycle()
            JejakAmanahTheme {
                CompositionLocalProvider(LocalPhotoResolver provides resolver) {
                    if (locked) LockScreen { lock.unlock(this) } else JejakAmanahRoot()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lock.onForeground(session.state.value is SessionState.SignedIn)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.onBackground()
    }
}

@androidx.compose.runtime.Composable
private fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Aplikasi terkunci", style = MaterialTheme.typography.headlineSmall, color = Navy800)
        Text("Demi keamanan dana, buka dengan sidik jari, wajah, atau kunci layar HP.", style = MaterialTheme.typography.bodyLarge)
        PrimaryButton("Buka kunci", onUnlock)
    }
}

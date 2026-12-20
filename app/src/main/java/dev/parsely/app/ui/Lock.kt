package dev.parsely.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import dev.parsely.app.data.TagStore
import dev.parsely.app.model.AppLock

/** What Home's menu needs to show and change the app lock. */
data class LockControl(
    val enabled: Boolean = false,
    /** Whether the phone has a fingerprint or screen lock to unlock with. */
    val available: Boolean = false,
    val onToggle: () -> Unit = {},
)

/** What a sign-in is for. */
enum class LockPurpose { UNLOCK, TURN_ON, TURN_OFF }

/**
 * Holds the app lock across screen turns. It is never saved with the screen's state, so an app
 * the system closed in the background opens locked again.
 */
class LockViewModel(app: Application) : AndroidViewModel(app) {
    private val store = TagStore(app)
    val lock = AppLock(store.appLock())

    var locked by mutableStateOf(lock.locked)
        private set
    var enabled by mutableStateOf(lock.enabled)
        private set

    /** What the sign-in in progress is for. */
    var purpose: LockPurpose? = null

    /** Whether the lock screen has asked once since it last locked; after that the user taps Unlock. */
    var prompted = false

    /** True the first time it is called after the app locked. */
    fun takeAutoPrompt(): Boolean = !prompted.also { prompted = true }

    fun sync() {
        if (lock.locked && !locked) prompted = false
        locked = lock.locked
        enabled = lock.enabled
    }

    fun turn(on: Boolean) {
        lock.setEnabled(on)
        store.setAppLock(on)
        sync()
    }

    fun screenLockRemoved() {
        lock.screenLockRemoved()
        store.setAppLock(false)
        sync()
    }
}

/** Shown instead of the app while it is locked; nothing of the app is composed behind it. */
@Composable
fun LockScreen(onUnlock: () -> Unit, autoPrompt: () -> Boolean = { false }) {
    // Asks once by itself when it appears; after a cancel the user taps Unlock.
    LaunchedEffect(Unit) { if (autoPrompt()) onUnlock() }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text("Parsely is locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onUnlock) { Text("Unlock") }
        }
    }
}

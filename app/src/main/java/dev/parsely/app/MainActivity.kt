package dev.parsely.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.parsely.app.ui.AppViewModel
import dev.parsely.app.ui.BackupActions
import dev.parsely.app.ui.LockControl
import dev.parsely.app.ui.LockPurpose
import dev.parsely.app.ui.LockScreen
import dev.parsely.app.ui.LockViewModel
import dev.parsely.app.ui.ParselyApp
import dev.parsely.app.ui.ParselyTheme
import java.time.LocalDate

// A FragmentActivity, which the fingerprint and screen lock prompt needs.
class MainActivity : FragmentActivity() {
    private val lockVm: LockViewModel by viewModels()
    private val appVm: AppViewModel by viewModels()
    private lateinit var prompt: BiometricPrompt

    // Here, not in a screen: with the app lock on, the screens can be gone when the file picker comes back.
    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) appVm.saveBackup(uri)
    }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) appVm.openBackup(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Made here, not on demand, so a prompt that is showing when the screen turns still reports back.
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = finishAuth(true)

            // Cancelled, too many tries, or the app left mid-prompt: stay as it was.
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = finishAuth(false)

            // A finger that didn't match; the prompt stays open for another try.
            override fun onAuthenticationFailed() = Unit
        })
        applySecureFlag()
        setContent {
            ParselyTheme {
                if (lockVm.locked) {
                    LockScreen(
                        onUnlock = { authenticate(LockPurpose.UNLOCK) },
                        autoPrompt = lockVm::takeAutoPrompt,
                    )
                } else {
                    ParselyApp(
                        vm = appVm,
                        backup = BackupActions(
                            save = { saveBackup.launch("parsely-backup-${LocalDate.now()}.json") },
                            // Any type: file apps don't agree on what a .json file is.
                            restore = { openBackup.launch(arrayOf("*/*")) },
                        ),
                        hasSmsPermission = {
                            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) ==
                                PackageManager.PERMISSION_GRANTED
                        },
                        lock = LockControl(
                            enabled = lockVm.enabled,
                            available = canAuthenticate(),
                            onToggle = { authenticate(if (lockVm.enabled) LockPurpose.TURN_OFF else LockPurpose.TURN_ON) },
                        ),
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // With no screen lock left on the phone nothing could unlock the app, so the lock goes off.
        if (lockVm.enabled && !canAuthenticate()) lockVm.screenLockRemoved()
        lockVm.lock.onStart(SystemClock.elapsedRealtime())
        lockVm.sync()
        applySecureFlag()
    }

    override fun onStop() {
        super.onStop()
        lockVm.lock.onStop(SystemClock.elapsedRealtime(), isChangingConfigurations)
    }

    private fun canAuthenticate(): Boolean =
        BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    private fun authenticate(purpose: LockPurpose) {
        if (lockVm.lock.authenticating) return
        if (!canAuthenticate()) {
            if (lockVm.enabled) lockVm.screenLockRemoved()
            return
        }
        lockVm.purpose = purpose
        lockVm.lock.authStarted()
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(
                when (purpose) {
                    LockPurpose.UNLOCK -> "Unlock Parsely"
                    LockPurpose.TURN_ON -> "Turn on app lock"
                    LockPurpose.TURN_OFF -> "Turn off app lock"
                },
            )
            .setSubtitle("Use your fingerprint, face or screen lock")
            // With the screen lock allowed there is no separate cancel button to set.
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    private fun finishAuth(success: Boolean) {
        val purpose = lockVm.purpose
        lockVm.purpose = null
        lockVm.lock.authEnded(success && purpose == LockPurpose.UNLOCK)
        if (success) {
            when (purpose) {
                LockPurpose.TURN_ON -> lockVm.turn(true)
                LockPurpose.TURN_OFF -> lockVm.turn(false)
                else -> Unit
            }
        }
        lockVm.sync()
        applySecureFlag()
    }

    /** While the lock is on, the app's screens are kept out of the recent apps view and screenshots. */
    private fun applySecureFlag() {
        if (lockVm.enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

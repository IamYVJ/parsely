package dev.parsely.app.model

/**
 * When the app should ask for the fingerprint or screen lock again. Plain Kotlin, driven by the
 * activity's lifecycle; times are from a clock that keeps counting while the phone sleeps.
 *
 * It starts locked when the lock is on, and locks again after the app has been in the background
 * for [graceMs]. Turning the screen or the app's own sign-in prompt (which on older Android opens a
 * screen of its own) never locks it.
 */
class AppLock(enabled: Boolean, private val graceMs: Long = GRACE_MS) {
    var enabled: Boolean = enabled
        private set

    var locked: Boolean = enabled
        private set

    /** Whether the sign-in prompt is showing; leaving for it doesn't count as leaving the app. */
    var authenticating: Boolean = false
        private set

    private var stoppedAt: Long? = null

    /** The app went to the background, unless it is only being recreated (e.g. the screen turned). */
    fun onStop(now: Long, changingConfigurations: Boolean) {
        if (changingConfigurations || authenticating) return
        stoppedAt = now
    }

    /** The app came back to the front. */
    fun onStart(now: Long) {
        val since = stoppedAt
        stoppedAt = null
        if (enabled && !authenticating && since != null && now - since >= graceMs) locked = true
    }

    fun authStarted() {
        authenticating = true
    }

    /** The prompt closed; [success] unlocks. A cancel or an error leaves the app locked. */
    fun authEnded(success: Boolean) {
        authenticating = false
        if (success) locked = false
    }

    /** Turns the lock on or off; done only after the user has signed in, so it never locks them out. */
    fun setEnabled(on: Boolean) {
        enabled = on
        if (!on) locked = false
    }

    /**
     * The phone no longer has a screen lock, so nothing could unlock the app: turn the lock off.
     * Removing the screen lock needed it, so this lets nobody in who couldn't get in before.
     */
    fun screenLockRemoved() = setEnabled(false)

    companion object {
        /** Long enough to share an export and come back, short enough to protect a phone left unlocked. */
        const val GRACE_MS = 30_000L
    }
}

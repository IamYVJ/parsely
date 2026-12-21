package dev.parsely.app.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    @Test fun startsLockedOnlyWhenOn() {
        assertTrue(AppLock(enabled = true).locked)
        assertFalse(AppLock(enabled = false).locked)
    }

    @Test fun signingInUnlocksAndCancellingDoesNot() {
        val l = AppLock(true)
        l.authStarted()
        l.authEnded(success = false)
        assertTrue(l.locked)
        l.authStarted()
        l.authEnded(success = true)
        assertFalse(l.locked)
    }

    @Test fun locksAfterTheGraceInTheBackground() {
        val l = AppLock(true, graceMs = 30_000).apply { authStarted(); authEnded(true) }
        l.onStop(now = 0, changingConfigurations = false)
        l.onStart(now = 10_000)
        assertFalse(l.locked) // back within the grace, e.g. from the share sheet
        l.onStop(now = 20_000, changingConfigurations = false)
        l.onStart(now = 50_000)
        assertTrue(l.locked)
    }

    @Test fun turningTheScreenNeverLocks() {
        val l = AppLock(true, graceMs = 0).apply { authStarted(); authEnded(true) }
        l.onStop(now = 0, changingConfigurations = true)
        l.onStart(now = 60_000)
        assertFalse(l.locked)
    }

    @Test fun thePromptsOwnScreenNeverLocks() {
        val l = AppLock(true, graceMs = 0)
        l.authStarted()
        l.onStop(now = 0, changingConfigurations = false) // the PIN screen opens over the app
        l.onStart(now = 60_000)
        l.authEnded(success = true)
        assertFalse(l.locked)
    }

    @Test fun offNeverLocks() {
        val l = AppLock(false, graceMs = 0)
        l.onStop(now = 0, changingConfigurations = false)
        l.onStart(now = 60_000)
        assertFalse(l.locked)
    }

    @Test fun turningOffOrLosingTheScreenLockUnlocks() {
        val l = AppLock(true)
        l.screenLockRemoved()
        assertFalse(l.locked)
        assertFalse(l.enabled)
        val m = AppLock(true).apply { authStarted(); authEnded(true) }
        m.setEnabled(false)
        m.onStop(0, false)
        m.onStart(Long.MAX_VALUE)
        assertFalse(m.locked)
    }
}

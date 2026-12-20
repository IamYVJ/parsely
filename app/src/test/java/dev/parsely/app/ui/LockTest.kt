package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.model.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LockTest {
    @get:Rule val rule = createComposeRule()

    @Test fun lockScreenAsksOnceByItselfThenOnTap() {
        var asks = 0
        var first = true
        rule.setContent {
            MaterialTheme { LockScreen(onUnlock = { asks++ }, autoPrompt = { first.also { first = false } }) }
        }
        rule.waitForIdle()
        assertEquals(1, asks)
        rule.onNodeWithText("Parsely is locked").assertExists()
        rule.onNodeWithText("Unlock").performClick()
        assertEquals(2, asks)
    }

    private fun home(lock: LockControl) {
        rule.setContent {
            MaterialTheme {
                HomeScreen(
                    state = UiState(loading = false),
                    onOpenCategory = {}, onTagSenders = {}, onRefresh = {}, onToggleCombined = {}, onOpenCombined = {},
                    onSearch = {}, onLabels = {}, onSubscriptions = {}, lock = lock,
                )
            }
        }
    }

    @Test fun homeMenuTurnsTheLockOnOrOff() {
        var toggles = 0
        home(LockControl(enabled = false, available = true, onToggle = { toggles++ }))
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Lock with fingerprint or PIN").performClick()
        assertEquals(1, toggles)
    }

    @Test fun withoutAScreenLockTheItemIsOff() {
        home(LockControl(enabled = false, available = false))
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("App lock needs a screen lock").assertIsNotEnabled()
    }
}

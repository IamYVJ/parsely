package dev.parsely.app.ui

import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.model.Screen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    @Test fun openScreensSurviveTurningThePhone() {
        val tester = StateRestorationTester(rule)
        lateinit var screens: SnapshotStateList<Screen>
        tester.setContent { screens = rememberScreens() }
        rule.runOnIdle {
            screens.add(Screen.CategoryDetail("c"))
            screens.add(Screen.Senders)
        }
        tester.emulateSavedInstanceStateRestore()
        rule.runOnIdle {
            assertEquals(listOf(Screen.Home, Screen.CategoryDetail("c"), Screen.Senders), screens.toList())
        }
    }
}

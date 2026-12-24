package dev.parsely.app.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the app asks of the phone goes through the activity, whose library has to take the request. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun asksToReadMessages() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.onNodeWithText("Allow SMS access").performClick()
            scenario.onActivity {
                assertEquals(listOf(Manifest.permission.READ_SMS), shadowOf(it).lastRequestedPermission.requestedPermissions.toList())
            }
        }
    }

    @Test fun picksTheBackupToRestore() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.READ_SMS)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            rule.onNodeWithContentDescription("More").performClick()
            rule.onNodeWithText("Settings").performClick()
            rule.onNodeWithText("Restore a backup").performClick()
            scenario.onActivity {
                assertEquals(Intent.ACTION_OPEN_DOCUMENT, shadowOf(it).nextStartedActivity.action)
            }
        }
    }
}

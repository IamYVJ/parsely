package dev.parsely.app.ui

import android.app.Application
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.UiState
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val done = mutableListOf<String>()

    private fun show(state: UiState) = rule.setContent {
        MaterialTheme {
            SettingsScreen(
                state = state,
                onBack = {},
                onLabels = { done += "labels" },
                onSubscriptions = { done += "subscriptions" },
                lock = LockControl(available = true, onToggle = { done += "lock" }),
                backup = BackupActions(save = { done += "save" }, restore = { done += "restore" }),
                onKeepHistory = { done += "keep $it" },
            )
        }
    }

    @Test fun hasEverythingHomesMenuHad() {
        show(UiState(loading = false, categories = listOf(Category("c", "Cards"))))
        for (row in listOf(
            "Spending by label", "Subscriptions", "Lock with fingerprint or PIN",
            "Keep transactions of deleted messages", "Save a backup", "Restore a backup",
        )) rule.onNodeWithText(row).performScrollTo().performClick()
        assertEquals(listOf("labels", "subscriptions", "lock", "keep false", "save", "restore"), done)
    }

    @Test fun turningTheHistoryOffAsksWhenTransactionsWouldGo() {
        val saved = Entry(
            sms = Sms(-1, "HDFCBK", "spent", 0),
            senderKey = "HDFCBK",
            account = "XX1111",
            txn = Transaction(TxnType.DEBIT, 3000.0, "INR", "Shop", "XX1111", null),
        )
        show(UiState(loading = false, entries = listOf(saved), tags = mapOf("HDFCBK" to "c"), categories = listOf(Category("c", "Cards"))))
        rule.onNodeWithText("Keep transactions of deleted messages").performClick()
        assertEquals(emptyList<String>(), done)
        rule.onNodeWithText("Remove 1 transaction?").assertExists()
        rule.onNodeWithText("Remove").performClick()
        assertEquals(listOf("keep false"), done)
    }

    @Test fun theHistoryCantBeTurnedOffBeforeTheMessagesAreRead() {
        show(UiState(loading = true))
        rule.onNodeWithText("Keep transactions of deleted messages").assertIsNotEnabled()
    }

    @Test fun aQuestionOpensToItsAnswer() {
        rule.setContent { MaterialTheme { FaqsScreen(onBack = {}) } }
        rule.onNodeWithText("no internet permission", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Do my messages leave my phone?").performClick()
        rule.onNodeWithText("no internet permission", substring = true).assertExists()
    }

    @Test fun supportOpensItsLinks() {
        rule.setContent { MaterialTheme { SupportScreen(onBack = {}) } }
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        for ((row, url) in listOf("Report an issue" to ISSUES_URL, "Contact the developer" to LINKEDIN_URL)) {
            rule.onNodeWithText(row).performClick()
            val intent = app.nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(url, intent.dataString)
        }
    }
}

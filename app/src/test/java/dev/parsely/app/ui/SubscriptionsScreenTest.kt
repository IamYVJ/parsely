package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.UiState
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SubscriptionsScreenTest {
    @get:Rule val rule = createComposeRule()
    private var nextId = 1L

    private fun pay(d: LocalDate, merchant: String, amount: Double) = Entry(
        sms = Sms(nextId++, "HDFCBK", "", d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()),
        senderKey = "HDFCBK",
        account = "XX1",
        txn = Transaction(TxnType.DEBIT, amount, "INR", merchant, "XX1", null),
    )

    @Test fun eachCadenceHasItsOwnTotal() {
        val entries = listOf(10, 11, 12).map { pay(LocalDate.of(2026, it, 5), "NETFLIX", 649.0) } +
            listOf(2025, 2026).map { pay(LocalDate.of(it, 11, 2), "Amazon Prime", 1499.0) }
        val state = UiState(
            loading = false,
            entries = entries.sortedByDescending { it.sms.date },
            tags = mapOf("HDFCBK" to "c"),
            categories = listOf(Category("c", "Bank")),
        )
        rule.setContent { MaterialTheme { SubscriptionsScreen(state, onBack = {}, today = LocalDate.of(2026, 12, 20)) } }
        rule.onNodeWithText("Every month").assertExists()
        rule.onNodeWithText("Every year").assertExists()
        rule.onNodeWithText("Every 3 months").assertDoesNotExist()
        rule.onNodeWithText("2 subscriptions, at their latest amounts").assertExists()
        // Once as the total and once on the plan.
        rule.onAllNodesWithText(money(1499.0, "INR")).assertCountEquals(2)
        rule.onNodeWithText("Every year · Next around", substring = true).assertExists()
    }
}

package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.UiState
import dev.parsely.app.parse.Bill
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()

    private val today = LocalDate.now()
    private fun at(d: LocalDate) = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun bill(id: Long, account: String, total: Double, due: LocalDate) = Entry(
        sms = Sms(id, "HDFCBK", "bill", at(today.minusDays(5))),
        senderKey = "HDFCBK",
        account = account,
        txn = null,
        bill = Bill(account, total, 250.0, "INR", due),
    )

    private fun payment(id: Long, account: String, amount: Double) = Entry(
        sms = Sms(id, "HDFCBK", "paid", at(today.minusDays(1))),
        senderKey = "HDFCBK",
        account = account,
        txn = Transaction(TxnType.CREDIT, amount, "INR", null, account, null),
    )

    private var opened: String? = null

    private fun show(state: UiState, progress: () -> Float = { 0f }) {
        rule.setContent {
            MaterialTheme {
                HomeScreen(
                    state = state,
                    onOpenCategory = { opened = it },
                    onTagSenders = {},
                    onRefresh = { opened = "Refresh" },
                    onToggleCombined = {},
                    onOpenCombined = {},
                    onSearch = {},
                    onSettings = { opened = "Settings" },
                    onFaqs = { opened = "FAQs" },
                    onSupport = { opened = "Support" },
                    progress = progress,
                )
            }
        }
    }

    @Test fun showsUnpaidAndPaidBills() {
        show(
            UiState(
                loading = false,
                entries = listOf(payment(3, "XX2222", 800.0), bill(1, "XX1111", 5000.0, today.plusDays(10)), bill(2, "XX2222", 800.0, today.plusDays(3))),
                tags = mapOf("HDFCBK" to "c"),
                categories = listOf(Category("c", "Cards")),
                cardNames = mapOf("HDFCBK|XX1111" to "Regalia"),
            ),
        )
        rule.onNodeWithText("Card bills").assertExists()
        rule.onNodeWithText("Regalia").assertExists()
        rule.onNodeWithText("Due ${shortDate(today.plusDays(10))} · in 10 days · minimum ₹250").assertExists()
        rule.onNodeWithText("Paid · was due ${shortDate(today.plusDays(3))}").assertExists()
        rule.onNodeWithText("Regalia").performClick()
        assertEquals("c", opened)
    }

    @Test fun showsBudgetLeftAndOver() {
        val spend = Entry(
            sms = Sms(9, "HDFCBK", "spent", at(today)),
            senderKey = "HDFCBK",
            account = "XX1111",
            txn = Transaction(TxnType.DEBIT, 3000.0, "INR", "Shop", "XX1111", null),
        )
        show(
            UiState(
                loading = false,
                entries = listOf(spend),
                tags = mapOf("HDFCBK" to "c", "HSBCIN" to "d"),
                categories = listOf(Category("c", "Cards"), Category("d", "Other")),
                budgets = mapOf("c" to 2000.0, "d" to 500.0),
            ),
        )
        rule.onNodeWithText("₹1,000 over the ₹2,000 budget").assertExists()
        rule.onNodeWithText("₹500 left of ₹500").assertExists()
    }

    @Test fun aNewMonthStartsFromZeroWithTheAppOpen() {
        val spend = Entry(
            sms = Sms(9, "HDFCBK", "spent", at(LocalDate.of(2026, 12, 31))),
            senderKey = "HDFCBK",
            account = "XX1111",
            txn = Transaction(TxnType.DEBIT, 3000.0, "INR", "Shop", "XX1111", null),
        )
        val state = UiState(loading = false, entries = listOf(spend), tags = mapOf("HDFCBK" to "c"), categories = listOf(Category("c", "Cards")))
        var day by mutableStateOf(LocalDate.of(2026, 12, 31))
        rule.setContent {
            MaterialTheme {
                HomeScreen(
                    state = state,
                    onOpenCategory = {},
                    onTagSenders = {},
                    onRefresh = {},
                    onToggleCombined = {},
                    onOpenCombined = {},
                    onSearch = {},
                    onSettings = {},
                    onFaqs = {},
                    onSupport = {},
                    today = day,
                )
            }
        }
        rule.onNodeWithText("Spent in December 2026").assertExists()
        rule.onNodeWithText("1 transaction").assertExists()
        // Midnight passes and no message comes in.
        day = LocalDate.of(2027, 1, 1)
        rule.waitForIdle()
        rule.onNodeWithText("Spent in January 2027").assertExists()
        rule.onNodeWithText("0 transactions").assertExists()
    }

    @Test fun theMenuHasSettingsFaqsAndSupportEvenWithNoCategories() {
        show(UiState(loading = false))
        rule.onNodeWithText("Tag senders").assertExists()
        for (item in listOf("Settings", "FAQs", "Support", "Refresh")) {
            rule.onNodeWithContentDescription("More").performClick()
            rule.onNodeWithText(item).performClick()
            assertEquals(item, opened)
        }
    }

    @Test fun loadingShowsHowFarItIs() {
        var done by mutableStateOf(0f)
        show(UiState(), progress = { done })
        rule.onNodeWithText("Reading your messages…").assertExists()
        rule.onNodeWithText("Tag senders").assertDoesNotExist()
        done = 0.6f
        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.6f, 0f..1f))).assertExists()
    }

    @Test fun thePillPicksWhatIsAddedUp() {
        fun spent(id: Long, key: String, amount: Double) = Entry(
            sms = Sms(id, key, "spent", at(today)),
            senderKey = key,
            account = null,
            txn = Transaction(TxnType.DEBIT, amount, "INR", "Shop", null, null),
        )
        val both = UiState(
            loading = false,
            entries = listOf(spent(1, "HDFCBK", 3000.0), spent(2, "HSBCIN", 450.0)),
            tags = mapOf("HDFCBK" to "c", "HSBCIN" to "d"),
            categories = listOf(Category("c", "Cards"), Category("d", "Other")),
        )
        var state by mutableStateOf(both)
        rule.setContent {
            MaterialTheme {
                HomeScreen(
                    state = state,
                    onOpenCategory = {},
                    onTagSenders = {},
                    onRefresh = {},
                    onToggleCombined = { state = state.copy(combined = state.combinedToggling(it)) },
                    onOpenCombined = {},
                    onSearch = {},
                    onSettings = {},
                    onFaqs = {},
                    onSupport = {},
                )
            }
        }
        rule.onNodeWithText("₹3,450", substring = true).assertExists()
        rule.onNodeWithText("All categories").performClick()
        rule.onNode(hasText("Cards") and hasAnyAncestor(isPopup())).performClick()
        rule.onNodeWithText("₹3,450", substring = true).assertDoesNotExist()
        rule.onNodeWithText("1 of 2 categories").assertExists()
        // The one left can't be taken out as well.
        rule.onNode(hasText("Other") and hasAnyAncestor(isPopup())).assertIsNotEnabled()
    }

    @Test fun noBillsNoSection() {
        show(UiState(loading = false, tags = mapOf("HDFCBK" to "c"), categories = listOf(Category("c", "Cards"))))
        rule.onNodeWithText("Card bills").assertDoesNotExist()
    }
}

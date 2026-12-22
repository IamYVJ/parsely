package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.RefundLink
import dev.parsely.app.model.UiState
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun e(id: Long, merchant: String, amount: Double) = Entry(
        sms = Sms(id, "HDFCBK", "Spent Rs $amount at $merchant", 1_700_000_000_000 + id),
        senderKey = "HDFCBK",
        account = "XX1111",
        txn = Transaction(TxnType.DEBIT, amount, "INR", merchant, "XX1111", null),
    )

    private val state = UiState(
        loading = false,
        entries = listOf(e(1, "Swiggy", 450.0), e(2, "Uber", 1299.0)),
        tags = mapOf("HDFCBK" to "c"),
        categories = listOf(Category("c", "Cards")),
    )

    @Test fun findsByMerchantAndAmount() {
        rule.setContent { MaterialTheme { SearchScreen(state, onBack = {}, labelActions = LabelActions({ _, _ -> }, { _, _ -> })) } }
        rule.onNode(hasSetTextAction()).performTextInput("₹1,299")
        rule.onNodeWithText("Uber").assertExists()
        rule.onNodeWithText("Swiggy").assertDoesNotExist()
        rule.onNodeWithText("1 match").assertExists()
    }

    @Test fun aRefundNamingNoMerchantIsLabelledAsItsPurchase() {
        val refund = Entry(
            sms = Sms(3, "HDFCBK", "Your txn has been reversed", 1_700_000_000_003),
            senderKey = "HDFCBK",
            account = "XX1111",
            txn = Transaction(TxnType.CREDIT, 450.0, "INR", null, "XX1111", null, refund = true),
            refundOf = RefundLink(1, 1_700_000_000_001, "Swiggy"),
        )
        rule.setContent {
            MaterialTheme { SearchScreen(state.copy(entries = listOf(refund)), onBack = {}, labelActions = LabelActions({ _, _ -> }, { _, _ -> })) }
        }
        rule.onNode(hasSetTextAction()).performTextInput("reversed")
        rule.onNodeWithText("Swiggy").performClick()
        rule.onNodeWithText("Label Swiggy").performClick()
        // The dialog names the purchase's merchant.
        rule.onNodeWithText("For every Swiggy transaction, on every card.").assertExists()
    }

    @Test fun saysWhenNothingMatches() {
        rule.setContent { MaterialTheme { SearchScreen(state, onBack = {}, labelActions = LabelActions({ _, _ -> }, { _, _ -> })) } }
        rule.onNode(hasSetTextAction()).performTextInput("zomato")
        rule.onNodeWithText("No transactions match.").assertExists()
    }
}

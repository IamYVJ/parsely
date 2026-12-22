package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.UiState
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CorrectDialogTest {
    @get:Rule val rule = createComposeRule()

    private val entry = Entry(
        sms = Sms(1, "HDFCBK", "Spent Rs 450 at Swiggy", 1_700_000_000_000),
        senderKey = "HDFCBK",
        account = "XX1111",
        txn = Transaction(TxnType.DEBIT, 450.0, "INR", "Swiggy", "XX1111", null),
    )
    private val got = mutableListOf<Correction?>()

    private fun show(e: Entry) = rule.setContent {
        MaterialTheme { CorrectDialog(e, onDismiss = {}, onCorrect = { got += it }) }
    }

    @Test fun changesDirectionAndAmount() {
        show(entry)
        rule.onNodeWithText("Received").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("45.50")
        rule.onNodeWithText("Save").performClick()
        assertEquals(listOf<Correction?>(Correction(type = TxnType.CREDIT, amount = 45.5)), got)
    }

    @Test fun aCorrectedMessageCanGoBack() {
        show(entry.copy(txn = entry.txn!!.copy(amount = 45.0), correction = Correction(amount = 45.0), original = entry.txn))
        rule.onNodeWithText("Go back to spent ₹450").performClick()
        assertEquals(listOf<Correction?>(null), got)
    }

    @Test fun opensFromATransaction() {
        val state = UiState(
            loading = false,
            entries = listOf(entry),
            tags = mapOf("HDFCBK" to "c"),
            categories = listOf(Category("c", "Cards")),
        )
        rule.setContent {
            MaterialTheme {
                SearchScreen(state, onBack = {}, labelActions = LabelActions({ _, _ -> }, { _, _ -> }), onCorrect = { _, c -> got += c })
            }
        }
        rule.onNode(hasSetTextAction()).performTextInput("swiggy")
        rule.onNodeWithText("Swiggy").performClick()
        rule.onNodeWithText("Correct this message").performClick()
        rule.onNodeWithText("Not a transaction").performClick()
        assertEquals(listOf<Correction?>(Correction(ignored = true)), got)
    }
}

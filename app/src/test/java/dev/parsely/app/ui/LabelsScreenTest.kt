package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.Category
import dev.parsely.app.data.Label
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
class LabelsScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun e(id: Long, merchant: String, amount: Double) = Entry(
        sms = Sms(id, "HDFCBK", "", System.currentTimeMillis() - id),
        senderKey = "HDFCBK",
        account = "XX1111",
        txn = Transaction(TxnType.DEBIT, amount, "INR", merchant, "XX1111", null),
    )

    private val added = mutableListOf<Pair<String, String>>()
    private val set = mutableListOf<Pair<String, String?>>()

    private fun show(state: UiState) {
        rule.setContent {
            MaterialTheme {
                LabelsScreen(
                    state = state,
                    onBack = {},
                    labelActions = LabelActions(set = { k, id -> set += k to id }, add = { k, n -> added += k to n }),
                    onRenameLabel = { _, _ -> },
                    onDeleteLabel = {},
                )
            }
        }
    }

    private val base = UiState(
        loading = false,
        entries = listOf(e(1, "Swiggy", 450.0), e(2, "Uber", 1299.0)),
        tags = mapOf("HDFCBK" to "c"),
        categories = listOf(Category("c", "Cards")),
    )

    @Test fun labelAnUnlabelledMerchantWithANewLabel() {
        show(base)
        // With no labels, everything is under No label, shown open.
        rule.onNodeWithText("No label").assertExists()
        rule.onNodeWithText("Swiggy").performClick()
        rule.onNodeWithText("Label Swiggy").assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Food")
        rule.onNodeWithText("Add").performClick()
        assertEquals(listOf("swiggy" to "Food"), added)
    }

    @Test fun showsTotalsPerLabel() {
        show(base.copy(labels = listOf(Label("t", "Travel")), merchantLabels = mapOf("uber" to "t")))
        rule.onNodeWithText("Travel").assertExists()
        rule.onNodeWithText("₹1,299").assertExists()
        rule.onNodeWithText("1 transaction · 74%").assertExists()
        // Pick an existing label for Swiggy.
        rule.onNodeWithText("No label").performClick()
        rule.onNodeWithText("Swiggy").performClick()
        rule.onNodeWithText("Label Swiggy").assertExists()
        // The second "Travel" is the dialog's choice.
        rule.onAllNodesWithText("Travel")[1].performClick()
        assertEquals(listOf<Pair<String, String?>>("swiggy" to "t"), set)
    }
}

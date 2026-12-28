package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Category
import dev.parsely.app.data.Correction
import dev.parsely.app.data.Label
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Sms
import dev.parsely.app.model.Entry
import dev.parsely.app.model.Period
import dev.parsely.app.model.SenderInfo
import dev.parsely.app.model.UiState
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Open dialogs, and what was picked or typed in them, are still there after the phone is turned. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogsSurviveTurningTest {
    @get:Rule val rule = createComposeRule()
    private val tester = StateRestorationTester(rule)

    private fun entry(id: Long, merchant: String, amount: Double) = Entry(
        sms = Sms(id, "HDFCBK", "", System.currentTimeMillis() - id),
        senderKey = "HDFCBK",
        account = "XX1111",
        txn = Transaction(TxnType.DEBIT, amount, "INR", merchant, "XX1111", null),
    )

    private val cards = listOf(AccountInfo("XX1111", 5, 5), AccountInfo("XX2222", 4, 4))
    private val category = Category("c", "Cards")
    private val full = UiState(
        loading = false,
        entries = listOf(entry(1, "Swiggy", 450.0), entry(2, "Uber", 1299.0)),
        senders = listOf(SenderInfo("HDFCBK", listOf("HDFCBK"), 9, 9, Sms(1, "HDFCBK", "", 0), cards, cards)),
        tags = mapOf("HDFCBK" to "c"),
        categories = listOf(category),
        labels = listOf(Label("t", "Travel")),
        merchantLabels = mapOf("uber" to "t"),
    )
    private var state by mutableStateOf(full)

    private val added = mutableListOf<String>()
    private val saved = mutableListOf<SenderEdit>()
    private val corrected = mutableListOf<Pair<Long, Correction?>>()
    private val done = mutableListOf<String>()
    private val labelActions = LabelActions(set = { k, id -> done += "set $k $id" }, add = { k, n -> done += "add $k $n" })

    private fun show(content: @Composable () -> Unit) = tester.setContent { MaterialTheme { content() } }

    private fun showSenders() = show {
        SendersScreen(
            state, onBack = {},
            onSaveSender = { _, edit, _ -> saved += edit },
            onAddCategory = { added += it; Category("new-${added.size}", it) },
        )
    }

    private fun showCategory() = show {
        CategoryScreen(
            state, category, setOf("c"), onBack = {}, onManageSenders = {},
            onRename = { done += "rename $it" }, onDelete = { done += "delete" }, onSetBudget = { done += "budget $it" },
            onAddCategory = { null }, onSaveSender = { _, edit, _ -> saved += edit },
            labelActions = labelActions, onCorrect = { e, c -> corrected += e.sms.id to c },
        )
    }

    private fun showLabels() = show {
        LabelsScreen(
            state, onBack = {}, labelActions = labelActions,
            onRenameLabel = { id, name -> done += "rename $id $name" }, onDeleteLabel = { done += "delete $it" },
        )
    }

    private fun turn() = tester.emulateSavedInstanceStateRestore()
    private fun tap(text: String) = rule.onNodeWithText(text).performClick()
    private fun inDialog(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(isDialog()))
    private fun inMenu(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(isPopup())).performClick()
    private fun field() = rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
    private fun more(item: String) {
        rule.onNodeWithContentDescription("More").performClick()
        inMenu(item)
    }
    private fun correct(merchant: String) = openFromRow(merchant, "Correct this message")

    /** Opens a dialog from a transaction, whose row names its card, unlike its merchant's in Top merchants. */
    private fun openFromRow(merchant: String, action: String) {
        val list = rule.onNode(hasScrollToNodeAction())
        val row = hasText(merchant) and hasText("XX1111", substring = true)
        list.performScrollToNode(row)
        rule.onNode(row).performClick()
        list.performScrollToNode(hasText(action))
        rule.onNodeWithText(action).performScrollTo().performClick()
    }

    @Test fun tagsPickedAndACategoryMadeForThem() {
        showSenders()
        tap("HDFCBK")
        tap("Split by card")
        rule.onAllNodesWithText("Same as everything else").onFirst().performClick()
        inMenu("New category…")
        rule.onNode(hasSetTextAction() and hasText("e.g. HDFC Credit Card")).performTextInput("Regalia")
        turn()
        tap("Add")
        turn()
        rule.onNodeWithText("Regalia").assertExists()
        tap("Save")
        assertEquals(listOf("Regalia"), added)
        assertEquals(listOf(SenderEdit("c", mapOf("XX1111" to "new-1"), emptyMap(), emptyMap())), saved)
        rule.onNodeWithText("Tag HDFCBK").assertDoesNotExist()
    }

    @Test fun aCardsNameAndMerge() {
        showSenders()
        tap("HDFCBK")
        rule.onNodeWithContentDescription("Card options for XX2222").performScrollTo().performClick()
        inMenu("Name this card")
        rule.onNode(hasSetTextAction() and hasText("e.g. Regalia card")).performTextInput("Regalia")
        turn()
        rule.onNodeWithText("Name XX2222").assertExists()
        rule.onAllNodesWithText("Save")[1].performClick()
        rule.onNodeWithContentDescription("Card options for XX1111").performScrollTo().performClick()
        inMenu("Same card as…")
        tap("Regalia (XX2222)")
        turn()
        tap("Merge")
        turn()
        tap("Save")
        assertEquals(listOf(SenderEdit("c", emptyMap(), mapOf("XX2222" to "Regalia"), mapOf("XX1111" to "XX2222"))), saved)
    }

    @Test fun cancellingAfterwardsSavesNothing() {
        showSenders()
        tap("HDFCBK")
        tap("No category")
        turn()
        tap("Cancel")
        rule.onNodeWithText("Tag HDFCBK").assertDoesNotExist()
        assertEquals(emptyList<SenderEdit>(), saved)
        // Opened again, it starts from what is saved, not from what was cancelled.
        tap("HDFCBK")
        tap("Save")
        assertEquals("c", saved.single().whole)
    }

    @Test fun theDialogWaitsForMessagesStillBeingRead() {
        // Closed by the phone in the background, the app starts again with no messages read.
        var starts = 0
        var read by mutableStateOf(false)
        show {
            val first = remember { starts++ == 0 }
            SendersScreen(
                if (first || read) full else UiState(categories = full.categories, tags = full.tags), onBack = {},
                onSaveSender = { _, edit, _ -> saved += edit }, onAddCategory = { null },
            )
        }
        tap("HDFCBK")
        tap("No category")
        turn()
        rule.onNodeWithText("Tag HDFCBK").assertDoesNotExist()
        rule.runOnIdle { read = true }
        tap("Save")
        assertEquals(null, saved.single().whole)
    }

    @Test fun tagsPickedFromATransaction() {
        showCategory()
        openFromRow("Uber", "Move, name or merge XX1111")
        rule.onAllNodesWithText("Same as everything else").onFirst().performScrollTo().performClick()
        inMenu("Cards")
        turn()
        tap("Save")
        assertEquals(listOf(SenderEdit("c", mapOf("XX1111" to "c"), emptyMap(), emptyMap())), saved)
    }

    @Test fun aCorrectionOnACategoryPage() {
        showCategory()
        correct("Uber")
        inDialog("Received").performClick()
        field().performTextReplacement("45.50")
        turn()
        tap("Save")
        assertEquals(listOf<Pair<Long, Correction?>>(2L to Correction(type = TxnType.CREDIT, amount = 45.5)), corrected)
        rule.onNodeWithText("The message itself is not changed.").assertDoesNotExist()
    }

    @Test fun aCorrectionWhoseMessageIsGoneIsNotMadeToAnother() {
        var starts = 0
        val without = full.copy(entries = full.entries.filter { it.sms.id == 1L })
        show {
            val first = remember { starts++ == 0 }
            CategoryScreen(
                if (first) full else without, category, setOf("c"), onBack = {}, onManageSenders = {}, onRename = {}, onDelete = {},
                onSetBudget = {}, onAddCategory = { null }, onSaveSender = { _, _, _ -> }, labelActions = labelActions,
            )
        }
        correct("Uber")
        field().performTextReplacement("45.50")
        turn()
        correct("Swiggy")
        rule.onNode(hasSetTextAction() and hasText("45.50")).assertDoesNotExist()
        rule.onNode(hasSetTextAction() and hasText("450", substring = true)).assertExists()
    }

    @Test fun aCorrectionInSearch() {
        show { SearchScreen(state, onBack = {}, labelActions = labelActions, onCorrect = { e, c -> corrected += e.sms.id to c }) }
        rule.onNode(hasSetTextAction()).performTextInput("uber")
        tap("Uber")
        rule.onNodeWithText("Correct this message").performScrollTo().performClick()
        field().performTextReplacement("45.50")
        turn()
        tap("Save")
        assertEquals(listOf<Pair<Long, Correction?>>(2L to Correction(amount = 45.5)), corrected)
    }

    @Test fun theBudgetRenameAndDeleteOfACategory() {
        showCategory()
        more("Set monthly budget")
        field().performTextInput("5000")
        turn()
        tap("Save")
        more("Rename")
        field().performTextReplacement("Credit cards")
        turn()
        tap("Save")
        more("Delete category")
        turn()
        tap("Delete")
        assertEquals(listOf("budget 5000.0", "rename Credit cards", "delete"), done)
    }

    @Test fun aNewLabelBeingTyped() {
        showLabels()
        tap("No label")
        tap("Swiggy")
        field().performTextInput("Food")
        turn()
        rule.onNodeWithText("Label Swiggy").assertExists()
        tap("Add")
        assertEquals(listOf("add swiggy Food"), done)
    }

    @Test fun theRenameAndDeleteOfALabel() {
        showLabels()
        rule.onNodeWithContentDescription("Label options").performClick()
        inMenu("Rename")
        field().performTextReplacement("Trips")
        turn()
        tap("Save")
        rule.onNodeWithContentDescription("Label options").performClick()
        inMenu("Delete label")
        turn()
        tap("Delete")
        assertEquals(listOf("rename t Trips", "delete t"), done)
    }

    @Test fun theDateRangePicker() {
        show { PeriodBar(period = Period.thisMonth(), onChange = {}) }
        rule.onNodeWithContentDescription("Change period").performClick()
        tap("Custom range…")
        turn()
        rule.onNodeWithText("Pick the first and last day").assertExists()
    }

    @Test fun theQuestionBeforeForgettingTransactions() {
        state = full.copy(entries = listOf(entry(-1, "Shop", 3000.0)))
        show { SettingsScreen(state, onBack = {}, onLabels = {}, onSubscriptions = {}, onKeepHistory = { done += "keep $it" }) }
        tap("Keep transactions of deleted messages")
        turn()
        tap("Remove")
        assertEquals(listOf("keep false"), done)
    }
}

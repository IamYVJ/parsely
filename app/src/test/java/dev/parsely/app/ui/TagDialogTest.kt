package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Category
import dev.parsely.app.data.SenderEdit
import dev.parsely.app.data.Sms
import dev.parsely.app.model.SenderInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
// Real text measurement and hit testing; the default stub graphics drop taps on some controls.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TagDialogTest {
    @get:Rule val rule = createComposeRule()

    private val cards = listOf(AccountInfo("XX1111", 5, 5), AccountInfo("XX2222", 4, 4))
    private val sender = SenderInfo("HDFCBK", listOf("HDFCBK"), 9, 9, Sms(1, "HDFCBK", "", 0), cards, cards)
    private val savings = Category("savings", "Savings")
    private val nothingSaved = SenderEdit(whole = null, perAccount = emptyMap(), names = emptyMap(), aliases = emptyMap())

    private var added = mutableListOf<String>()
    private var saved: SenderEdit? = null
    private var dismissed = false

    private fun show(saved: SenderEdit = nothingSaved) {
        rule.setContent {
            MaterialTheme {
                TagDialog(
                    sender = sender,
                    categories = listOf(savings),
                    saved = saved,
                    onDismiss = { dismissed = true },
                    onAddCategory = { name -> added += name; Category("new-${added.size}", name) },
                    onSave = { edit, _ -> this.saved = edit },
                )
            }
        }
    }

    /** Opens the category picker of the first card still on "Same as everything else". */
    private fun openFirstCardPicker() {
        rule.onAllNodesWithText("Same as everything else").onFirst().performClick()
    }

    /** Picks [name] in the open dropdown menu, not a chip that shows the same text. */
    private fun pickInMenu(name: String) {
        rule.onNode(hasText(name) and hasAnyAncestor(isPopup())).performClick()
    }

    private fun newCategory(name: String) {
        pickInMenu("New category…")
        rule.onNode(hasSetTextAction()).performTextInput(name)
        rule.onNodeWithText("Add").performClick()
    }

    @Test fun switchToSplitAndSave() {
        show()
        rule.onNodeWithText("Split by card").performClick()
        openFirstCardPicker()
        pickInMenu("Savings")
        rule.onNodeWithText("Save").performClick()

        val edit = saved!!
        assertNull(edit.whole)
        assertEquals(mapOf("XX1111" to "savings"), edit.perAccount)
        assertTrue(added.isEmpty())
    }

    @Test fun cancelLeavesNoNewCategory() {
        show()
        rule.onNodeWithText("Split by card").performClick()
        openFirstCardPicker()
        newCategory("HDFC Card")
        rule.onNodeWithText("Cancel").performClick()

        assertTrue(dismissed)
        assertNull(saved)
        assertTrue(added.isEmpty())
    }

    @Test fun newCategoryIsCreatedOnceOnSave() {
        show()
        rule.onNodeWithText("Split by card").performClick()
        openFirstCardPicker()
        newCategory("HDFC Card")
        // Put the second card in the same new category.
        openFirstCardPicker()
        pickInMenu("HDFC Card")
        rule.onNodeWithText("Save").performClick()

        assertEquals(listOf("HDFC Card"), added)
        assertEquals(mapOf("XX1111" to "new-1", "XX2222" to "new-1"), saved!!.perAccount)
    }

    @Test fun togetherSaveClearsCardTags() {
        show(nothingSaved.copy(whole = "savings", perAccount = mapOf("XX2222" to "savings")))
        rule.onNodeWithText("Together").performClick()
        rule.onNodeWithText("Save").performClick()
        assertEquals("savings", saved!!.whole)
        assertEquals(emptyMap<String, String>(), saved!!.perAccount)
    }
}

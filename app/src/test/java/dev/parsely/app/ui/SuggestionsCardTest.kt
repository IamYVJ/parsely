package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.data.AccountInfo
import dev.parsely.app.data.Category
import dev.parsely.app.data.Sms
import dev.parsely.app.model.SenderInfo
import dev.parsely.app.model.SuggestionGroup
import dev.parsely.app.model.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SuggestionsCardTest {
    @get:Rule val rule = createComposeRule()

    private fun sender(key: String, card: String) = AccountInfo(card, 3, 3).let {
        SenderInfo(key, listOf(key), 3, 3, Sms(key.hashCode().toLong(), key, "debited", 0), listOf(it), listOf(it))
    }

    private val state = UiState(
        loading = false,
        senders = listOf(sender("HDFCBK", "XX1111"), sender("HDFCBN", "XX2222"), sender("ICICIB", "XX3333"), sender("AMAZON", "XX1111")),
    )

    private var accepted = listOf<SuggestionGroup>()
    private var dismissed = listOf<SuggestionGroup>()
    private val actions = SuggestionActions(accept = { accepted = it }, dismiss = { dismissed = it })

    private fun home(s: UiState = state) {
        rule.setContent {
            MaterialTheme {
                HomeScreen(
                    state = s,
                    onOpenCategory = {}, onTagSenders = {}, onRefresh = {}, onToggleCombined = {}, onOpenCombined = {},
                    onSearch = {}, onSettings = {}, onFaqs = {}, onSupport = {}, suggestionActions = actions,
                )
            }
        }
    }

    @Test fun emptyHomeOffersTheBanksFound() {
        home()
        rule.onNodeWithText("Suggested categories").assertExists()
        rule.onNodeWithText("HDFC Bank (new)").assertExists()
        rule.onNodeWithText("6 transactions · HDFCBK, HDFCBN").assertExists()
        rule.onNodeWithText("ICICI Bank (new)").assertExists()
        rule.onNodeWithText("AMAZON").assertDoesNotExist()
    }

    @Test fun addTakesOneGroupAndAddAllTakesEvery() {
        home()
        rule.onNodeWithContentDescription("Add HDFC Bank").performClick()
        assertEquals(listOf("HDFCBK", "HDFCBN"), accepted.single().senderKeys)
        // Scrolling only brings it to the screen's edge, under the Tag senders button; a person scrolls on.
        rule.onNodeWithText("Add all").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(2, accepted.size)
    }

    @Test fun theCrossSaysNo() {
        home()
        rule.onNodeWithContentDescription("Not ICICI Bank").performScrollTo().performClick()
        assertEquals(listOf("ICICIB"), dismissed.single().senderKeys)
    }

    @Test fun notNowHidesThemAll() {
        home()
        rule.onNodeWithText("Not now").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(2, dismissed.size)
    }

    @Test fun homeShowsThreeThenTheRestOnRequest() {
        val more = listOf("AXISBK", "KOTAKB", "INDUSB").map { sender(it, "XX7777") }
        home(state.copy(senders = state.senders + more))
        rule.onNodeWithText("Show 2 more").assertExists()
        rule.onAllNodesWithText("(new)", substring = true).assertCountEquals(3)
        rule.onNodeWithText("Show 2 more").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.onAllNodesWithText("(new)", substring = true).assertCountEquals(5)
    }

    @Test fun homeWithCategoriesShowsThemAboveTheCards() {
        val cards = Category("c1", "Cards")
        home(state.copy(categories = listOf(cards), tags = mapOf("HDFCBK" to "c1")))
        rule.onNodeWithText("Suggested categories").assertExists()
        rule.onAllNodesWithText("Cards")[0].assertExists() // HDFCBN follows HDFCBK into Cards
        rule.onNodeWithText("3 transactions · HDFCBN").assertExists()
    }

    @Test fun sendersLineShortensLongLists() {
        assertEquals("A, B and 3 more", sendersLine(listOf("A", "B", "C", "D", "E")))
    }
}

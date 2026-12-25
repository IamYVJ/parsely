package dev.parsely.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.parsely.app.model.Period
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PeriodBarTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2026, 12, 20)
    private var shown: Period = Period.Month(YearMonth.of(2026, 12))

    private fun show() {
        rule.setContent {
            var p by remember { mutableStateOf(shown) }
            MaterialTheme { PeriodBar(period = p, onChange = { p = it; shown = it }, today = today) }
        }
    }

    @Test fun stepsAndSwitchesKind() {
        show()
        rule.onNodeWithText("December 2026").assertExists()
        rule.onNodeWithContentDescription("Next period").assertIsNotEnabled() // the future has nothing
        rule.onNodeWithContentDescription("Previous period").performClick()
        rule.onNodeWithText("November 2026").assertExists()
        rule.onNodeWithContentDescription("Change period").performClick()
        rule.onNodeWithText("Year").performClick()
        assertEquals(Period.InYear(2026), shown)
        rule.onNodeWithContentDescription("Previous period").performClick()
        rule.onNodeWithText("2025").assertExists()
        rule.onNodeWithContentDescription("Change period").performClick()
        rule.onNodeWithText("All time").performClick()
        rule.onNodeWithText("All time").assertExists()
        rule.onNodeWithContentDescription("Previous period").assertIsNotEnabled()
    }

    @Test fun switchesToTheFinancialYear() {
        shown = Period.Month(YearMonth.of(2026, 2))
        show()
        rule.onNodeWithContentDescription("Change period").performClick()
        rule.onNodeWithText("Financial year").performClick()
        rule.onNodeWithText("FY 2025–26").assertExists()
        rule.onNodeWithContentDescription("Next period").performClick()
        rule.onNodeWithText("FY 2026–27").assertExists()
        rule.onNodeWithContentDescription("Next period").assertIsNotEnabled()
        assertEquals("FY 2099–00", periodLabel(Period.FinancialYear(2099)))
    }

    @Test fun customRangeOpensThePicker() {
        show()
        rule.onNodeWithContentDescription("Change period").performClick()
        rule.onNodeWithText("Custom range…").performClick()
        rule.onNodeWithText("Pick the first and last day").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Pick the first and last day").assertDoesNotExist()
    }

    @Test fun rangeLabels() {
        assertEquals("5 Jan – 10 Feb 2026", periodLabel(Period.Range(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 10))))
        assertEquals("28 Dec 2025 – 3 Jan 2026", periodLabel(Period.Range(LocalDate.of(2025, 12, 28), LocalDate.of(2026, 1, 3))))
        assertEquals("5 Jan 2026", periodLabel(Period.Range(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 5))))
    }
}

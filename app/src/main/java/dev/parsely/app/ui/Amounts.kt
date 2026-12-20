package dev.parsely.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.Totals

/** Spent and Received side by side, each shrinking to fit its half rather than wrapping. */
@Composable
internal fun SpentReceived(totals: Totals, style: TextStyle) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("Spent", style = MaterialTheme.typography.labelMedium)
            FitText(moneyMap(totals.spent), style, debitColor())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Received", style = MaterialTheme.typography.labelMedium)
            FitText(moneyMap(totals.received), style, creditColor())
        }
    }
}

/** One line of text that steps its size down until it fits, to at most half of [style]'s size. */
@Composable
internal fun FitText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var scale by remember(text, style) { mutableStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    Text(
        text,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        style = style.copy(fontSize = style.fontSize * scale),
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { layout ->
            if (layout.didOverflowWidth && scale > MIN_SCALE) scale = (scale * 0.9f).coerceAtLeast(MIN_SCALE) else ready = true
        },
    )
}

private const val MIN_SCALE = 0.5f

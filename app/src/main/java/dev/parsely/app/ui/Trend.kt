package dev.parsely.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.Trend
import java.time.format.DateTimeFormatter

private val shortMonth = DateTimeFormatter.ofPattern("MMM")

/** Bars of monthly spending. Tap a bar to read its month; the newest month is read out first. */
@Composable
fun TrendCard(trend: Trend) {
    var selected by remember(trend) { mutableIntStateOf(trend.points.lastIndex) }
    val max = trend.points.maxOf { it.amount }.takeIf { it > 0 } ?: 1.0
    val bar = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.primaryContainer
    val description = "Spent by month: " +
        trend.points.joinToString { "${monthLabel(it.month)} ${money(it.amount, trend.currency)}" }
    val picked = trend.points[selected]

    GroupTitle("Spent by month", Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp))
    Panel(Modifier.padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    monthLabel(picked.month),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(money(picked.amount, trend.currency), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                trend.points.forEachIndexed { i, p ->
                    // The whole column is the tap target, not just the bar.
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable { selected = i },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (p.amount > 0) {
                            Box(
                                Modifier.fillMaxWidth(0.5f)
                                    .fillMaxHeight((p.amount / max).toFloat().coerceAtLeast(0.02f))
                                    .background(
                                        if (i == selected) bar else rest,
                                        RoundedCornerShape(8.dp),
                                    ),
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                trend.points.forEachIndexed { i, p ->
                    Text(
                        p.month.format(shortMonth),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (trend.otherCurrencies) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Only ${trend.currency} spending is charted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

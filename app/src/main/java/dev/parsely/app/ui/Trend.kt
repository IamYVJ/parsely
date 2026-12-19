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
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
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
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class MonthPoint(val month: YearMonth, val amount: Double)

/** Spending per month in one currency, oldest first. */
data class Trend(val currency: String, val points: List<MonthPoint>, val otherCurrencies: Boolean)

/**
 * Money spent in each of the [months] months up to [end], in the currency spent most.
 * Transfers between accounts that are both in [entries] are left out, as in [totals].
 */
fun monthlySpent(entries: List<Entry>, end: YearMonth, months: Int): Trend {
    val range = (months - 1 downTo 0).map { end.minusMonths(it.toLong()) }
    val first = range.first()
    val byMonth = entries.filter { it.txn != null }
        .groupBy { yearMonth(it.sms.date) }
        .filterKeys { it >= first && it <= end }
        .mapValues { it.value.totals() }
    val currency = byMonth.values.flatMap { it.spent.entries }
        .groupBy({ it.key }, { it.value }).maxByOrNull { it.value.sum() }?.key ?: "INR"
    val others = byMonth.values.any { t -> t.spent.keys.any { it != currency } }
    return Trend(currency, range.map { MonthPoint(it, byMonth[it]?.spent?.get(currency) ?: 0.0) }, others)
}

private val shortMonth = DateTimeFormatter.ofPattern("MMM")

/** Bars of monthly spending. Tap a bar to read its month; the newest month is read out first. */
@Composable
fun TrendCard(trend: Trend) {
    var selected by remember(trend) { mutableIntStateOf(trend.points.lastIndex) }
    val max = trend.points.maxOf { it.amount }.takeIf { it > 0 } ?: 1.0
    val bar = debitColor()
    val description = "Spent by month: " +
        trend.points.joinToString { "${monthLabel(it.month)} ${money(it.amount, trend.currency)}" }
    val picked = trend.points[selected]

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Spent by month", style = MaterialTheme.typography.labelMedium)
            Text(
                "${monthLabel(picked.month)}: ${money(picked.amount, trend.currency)}",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().height(112.dp).semantics { contentDescription = description },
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
                                        bar.copy(alpha = if (i == selected) 1f else 0.5f),
                                        RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                    ),
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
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

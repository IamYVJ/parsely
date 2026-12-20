package dev.parsely.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parsely.app.model.MerchantTotal

private const val TOP = 5

/** Where the money went: spending per merchant, most first. Tapping one picks it; [picked] is its key. */
@Composable
internal fun MerchantsCard(merchants: List<MerchantTotal>, picked: String?, onPick: (key: String) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val max = merchants.maxOf { it.amount }.takeIf { it > 0 } ?: 1.0
    val shown = if (all) merchants else merchants.take(TOP)
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                "Top merchants",
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.labelMedium,
            )
            shown.forEach { m ->
                val selected = m.key == picked
                Column(
                    Modifier.fillMaxWidth()
                        .clickable { onPick(m.key) }
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${m.count} transaction${if (m.count == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(money(m.amount, m.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    // Share of the top merchant's spending.
                    Box(
                        Modifier.fillMaxWidth((m.amount / max).toFloat().coerceIn(0.02f, 1f)).height(4.dp)
                            .background(debitColor(), RoundedCornerShape(2.dp)),
                    )
                }
            }
            if (merchants.size > TOP) {
                TextButton(onClick = { all = !all }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (all) "Show top $TOP" else "Show all ${merchants.size}")
                }
            }
        }
    }
}

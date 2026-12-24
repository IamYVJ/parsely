package dev.parsely.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal const val ISSUES_URL = "https://github.com/IamYVJ/parsely/issues/new"

internal const val LINKEDIN_URL = "https://www.linkedin.com/in/yashvardhanjain-yvj/"

private val FAQS = listOf(
    "Do my messages leave my phone?" to
        "No. Parsely has no internet permission, so it can't send anything anywhere. Data leaves the app only in a file " +
        "you make yourself: a CSV export or a backup.",
    "How do I start?" to
        "Tap Tag senders on Home, pick a sender such as your bank, and put it in a category. Parsely also suggests " +
        "categories for the banks it finds in your messages.",
    "One bank sends messages for several cards. Can I separate them?" to
        "Yes. Open that sender in Tag senders and choose Split by card. Each card or account can then go in its own category.",
    "An amount is wrong, or something isn't a transaction. What can I do?" to
        "Tap the transaction and choose Correct this message. You can change the amount, switch it between spent and " +
        "received, or say it isn't a transaction.",
    "Why is a message missing from the transactions?" to
        "OTPs, offers, bill reminders and declined payments are left out, and so is a second message about the same " +
        "payment. Choose All messages in a category to see everything from its senders.",
    "Why isn't my card bill payment counted as spending?" to
        "When both accounts are in the same view, money moved between them is left out of Spent and Received, so it " +
        "isn't counted twice.",
    "What happens when I delete an SMS?" to
        "A transaction in one of your categories stays, because Parsely keeps its own copy of that message on the phone. " +
        "To stop this and remove the copies, turn off Keep transactions of deleted messages in Settings.",
    "How do I move to a new phone?" to
        "Choose Save a backup in Settings, copy the file to the new phone, and choose Restore a backup there. The file " +
        "has your categories, labels, budgets and corrections, but no messages. It isn't encrypted, so keep it somewhere private.",
    "How do I lock the app?" to
        "Turn on Lock with fingerprint or PIN in Settings. Your phone needs a screen lock for this.",
)

@Composable
fun FaqsScreen(onBack: () -> Unit) {
    MenuPage("FAQs", onBack) {
        FAQS.forEach { (question, answer) -> Faq(question, answer) }
    }
}

@Composable
private fun Faq(question: String, answer: String) {
    var open by rememberSaveable(question) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (open) "Hide the answer" else "Show the answer") { open = !open }
            .animateContentSize()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleMedium)
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
        }
        if (open) {
            Text(
                answer,
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider()
}

@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    MenuPage("Support", onBack) {
        LinkRow("Report an issue", "Opens a new issue on GitHub") { openLink(context, ISSUES_URL) }
        LinkRow("Contact the developer", "Opens LinkedIn") { openLink(context, LINKEDIN_URL) }
        Text(
            "GitHub issues are public. Leave out card numbers, names and amounts if you quote a bank message.",
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Opens [url] in the browser, or the app that handles it: Parsely itself has no internet access. */
private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open the link", Toast.LENGTH_LONG).show()
    }
}

package dev.parsely.app.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Writes [csv] to the app's cache as [name].csv and opens the share sheet for it, so the user picks
 * where it goes. Older exports are removed first, so only the latest is kept.
 */
fun shareCsv(context: Context, name: String, csv: String) {
    val dir = File(context.cacheDir, "exports")
    dir.deleteRecursively()
    dir.mkdirs()
    val safe = name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "parsely" }
    val file = File(dir, "$safe.csv")
    // A byte order mark, so Excel reads ₹ and other non-ASCII text as UTF-8.
    file.writeText("\uFEFF" + csv, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Export ${file.name}"))
}

/** A file name for an export: the category, and the month or "all time". */
fun exportName(title: String, period: String): String = "$title $period"

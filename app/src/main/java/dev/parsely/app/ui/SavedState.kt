package dev.parsely.app.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import dev.parsely.app.data.Category
import dev.parsely.app.data.SenderEdit

// How open dialogs are saved, so turning the phone or a trip to another app keeps them and what was typed.
// Only ids, names and picks are saved, never a message.

private fun flat(m: Map<String, String>): ArrayList<String> = m.flatMapTo(ArrayList()) { (k, v) -> listOf(k, v) }
private fun unflat(l: List<String>): Map<String, String> = l.chunked(2).associate { (k, v) -> k to v }

internal val SenderEditSaver: Saver<SenderEdit, Any> = listSaver<SenderEdit, ArrayList<String>>(
    save = { e -> listOf(ArrayList(listOfNotNull(e.whole)), flat(e.perAccount), flat(e.names), flat(e.aliases)) },
    restore = { (whole, perAccount, names, aliases) ->
        SenderEdit(whole.firstOrNull(), unflat(perAccount), unflat(names), unflat(aliases))
    },
)

internal val CategoriesSaver: Saver<List<Category>, Any> = listSaver<List<Category>, String>(
    save = { cs -> cs.flatMap { listOf(it.id, it.name) } },
    restore = { l -> l.chunked(2).map { (id, name) -> Category(id, name) } },
)

internal val LabelTargetSaver: Saver<LabelTarget?, Any> = listSaver<LabelTarget?, String>(
    save = { t -> if (t == null) emptyList() else listOf(t.key, t.name) },
    restore = { (key, name) -> LabelTarget(key, name) },
)

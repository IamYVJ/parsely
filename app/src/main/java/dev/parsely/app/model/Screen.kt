package dev.parsely.app.model

/** A screen of the app. Plain Kotlin, so what is open can be saved as text and unit tested. */
sealed interface Screen {
    /** A string that [Screen.parse] turns back into this screen. */
    val key: String

    data object Home : Screen { override val key get() = "home" }
    data object Senders : Screen { override val key get() = "senders" }
    data object Combined : Screen { override val key get() = "combined" }
    data object Search : Screen { override val key get() = "search" }
    data object Labels : Screen { override val key get() = "labels" }
    data object Subscriptions : Screen { override val key get() = "subscriptions" }
    data object Settings : Screen { override val key get() = "settings" }
    data object Faqs : Screen { override val key get() = "faqs" }
    data object Support : Screen { override val key get() = "support" }
    data class CategoryDetail(val id: String) : Screen { override val key get() = "$CATEGORY$id" }

    companion object {
        private const val CATEGORY = "category:"

        /** The screen [key] names; Home when it names none. */
        fun parse(key: String): Screen =
            if (key.startsWith(CATEGORY)) CategoryDetail(key.removePrefix(CATEGORY))
            else listOf(Senders, Combined, Search, Labels, Subscriptions, Settings, Faqs, Support).firstOrNull { it.key == key } ?: Home
    }
}

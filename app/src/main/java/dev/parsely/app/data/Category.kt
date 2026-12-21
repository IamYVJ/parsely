package dev.parsely.app.data

/** A category the user made, such as "HSBC Credit Card". */
data class Category(val id: String, val name: String)

/** A spending label the user made, such as "Food", given to merchants across every card. */
data class Label(val id: String, val name: String)

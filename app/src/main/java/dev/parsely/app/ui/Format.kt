package dev.parsely.app.ui

import android.icu.text.NumberFormat
import android.icu.util.Currency
import android.icu.util.ULocale
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val indiaLocale = ULocale("en_IN")

fun money(amount: Double, currency: String): String {
    val nf = NumberFormat.getCurrencyInstance(indiaLocale)
    runCatching { nf.currency = Currency.getInstance(currency) }
    nf.maximumFractionDigits = 2
    nf.minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
    return nf.format(amount)
}

/** "₹1,200 + $40" for totals that span currencies; "₹0" when empty. */
fun moneyMap(map: Map<String, Double>): String =
    if (map.isEmpty()) money(0.0, "INR")
    else map.entries.sortedByDescending { it.value }.joinToString(" + ") { money(it.value, it.key) }

private val zone: ZoneId get() = ZoneId.systemDefault()
private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")
private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM")
private val dayYearFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val shortFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a")
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayMonthFmt = DateTimeFormatter.ofPattern("d MMM")
private val dayMonthYearFmt = DateTimeFormatter.ofPattern("d MMM yyyy")

fun timeOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(timeFmt)
fun shortDateTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(shortFmt)
fun monthLabel(ym: YearMonth): String = ym.format(monthFmt)

/** "5 Jan", with the year when it isn't this year's. */
fun shortDate(d: LocalDate): String =
    d.format(if (d.year == LocalDate.now(zone).year) dayMonthFmt else dayMonthYearFmt)

fun dayLabel(d: LocalDate): String {
    val today = LocalDate.now(zone)
    return when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(if (d.year == today.year) dayFmt else dayYearFmt)
    }
}

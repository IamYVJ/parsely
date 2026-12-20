package dev.parsely.app.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private val zone: ZoneId get() = ZoneId.systemDefault()

fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
fun yearMonth(millis: Long): YearMonth = YearMonth.from(Instant.ofEpochMilli(millis).atZone(zone))

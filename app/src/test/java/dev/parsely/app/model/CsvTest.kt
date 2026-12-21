package dev.parsely.app.model

import dev.parsely.app.data.Category
import dev.parsely.app.data.Label
import dev.parsely.app.data.Sms
import dev.parsely.app.parse.Transaction
import dev.parsely.app.parse.TxnType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CsvTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test fun cellsAreQuotedWhenNeeded() {
        assertEquals("Swiggy", Csv.cell("Swiggy"))
        assertEquals("\"Big, Basket\"", Csv.cell("Big, Basket"))
        assertEquals("\"Say \"\"hi\"\"\"", Csv.cell("Say \"hi\""))
        assertEquals("\"two\nlines\"", Csv.cell("two\nlines"))
    }

    @Test fun formulasAreDefused() {
        assertEquals("'=HYPERLINK(1)", Csv.cell("=HYPERLINK(1)"))
        assertEquals("'+91", Csv.cell("+91"))
        assertEquals("'-5", Csv.cell("-5"))
        assertEquals("'@SUM(A1)", Csv.cell("@SUM(A1)"))
        assertEquals("\"'=A1,B1\"", Csv.cell("=A1,B1"))
    }

    @Test fun amountsArePlain() {
        assertEquals("1299", Csv.amount(1299.0))
        assertEquals("1299.50", Csv.amount(1299.5))
        assertEquals("12345678", Csv.amount(12345678.0))
    }

    @Test fun rowsOldestFirstWithEveryColumn() {
        val buy = Entry(
            Sms(1, "HDFCBK", "", at("2026-12-05T14:30")), "HDFCBK", "XX1234",
            Transaction(TxnType.DEBIT, 1299.5, "INR", "Swiggy, Bangalore", "XX1234", null),
        )
        val salary = Entry(
            Sms(2, "HDFCBK", "", at("2026-12-01T09:05")), "HDFCBK", "XX1234",
            Transaction(TxnType.CREDIT, 50000.0, "INR", null, "XX1234", null),
        )
        val otp = Entry(Sms(3, "HDFCBK", "Your OTP is 123456", at("2026-12-02T10:00")), "HDFCBK", null, null)
        val state = UiState(
            entries = listOf(buy, salary, otp),
            tags = mapOf("HDFCBK" to "c"),
            categories = listOf(Category("c", "Cards")),
            cardNames = mapOf("HDFCBK|XX1234" to "Regalia"),
            labels = listOf(Label("f", "Food")),
            merchantLabels = mapOf("swiggy bangalore" to "f"),
        )
        val lines = state.toCsv(state.entries, zone).split("\r\n")
        assertEquals("Date,Time,Type,Amount,Currency,Merchant,Card,Sender,Category,Label,Note", lines[0])
        assertEquals("2026-12-01,09:05,Credit,50000,INR,,Regalia,HDFCBK,Cards,,", lines[1])
        assertEquals("2026-12-05,14:30,Debit,1299.50,INR,\"Swiggy, Bangalore\",Regalia,HDFCBK,Cards,Food,", lines[2])
        assertEquals(listOf(""), lines.drop(3))
    }
}

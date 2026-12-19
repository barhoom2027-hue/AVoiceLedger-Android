package com.example

import com.example.data.CustomerEntity
import com.example.data.PaymentMethod
import com.example.data.TransactionEntity
import com.example.data.TransactionType
import com.example.export.ExcelExporter
import com.example.export.ExportReportBuilder
import com.example.export.WordExporter
import com.example.voice.ArabicVoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class VoiceLedgerUnitTest {

    @Test
    fun parseDebitDeferredArabicDigits() {
        val parsed = ArabicVoiceParser.parse("محمد أحمد عليه 500 ريال بضاعة آجل")
        assertEquals("محمد أحمد", parsed.customerName)
        assertEquals("500", parsed.amountText)
        assertEquals(TransactionType.DEBIT, parsed.type)
        assertEquals(PaymentMethod.DEFERRED, parsed.paymentMethod)
        assertTrue(parsed.subject.contains("بضاعة"))
    }

    @Test
    fun parseCreditCashArabicIndicDigits() {
        val parsed = ArabicVoiceParser.parse("سالم دفع ٢٥٠ نقداً له دفعة حساب")
        assertEquals("سالم", parsed.customerName)
        assertEquals("250", parsed.amountText)
        assertEquals(TransactionType.CREDIT, parsed.type)
        assertEquals(PaymentMethod.CASH, parsed.paymentMethod)
    }

    @Test
    fun parseArabicSpokenNumberWords() {
        val parsed = ArabicVoiceParser.parse("خالد له ألفين وخمسمائة فاتورة كهرباء كاش")
        assertEquals("خالد", parsed.customerName)
        assertEquals("2500", parsed.amountText)
        assertEquals(TransactionType.CREDIT, parsed.type)
        assertEquals(PaymentMethod.CASH, parsed.paymentMethod)
    }

    @Test
    fun parseFixedCustomerLedgerEntry() {
        val customer = CustomerEntity(id = 7L, name = "أحمد علي")
        val parsed = ArabicVoiceParser.parse("عليه 1200 بضاعة آجل", fixedCustomer = customer)
        assertEquals(7L, parsed.matchedCustomerId)
        assertEquals("أحمد علي", parsed.customerName)
        assertEquals("1200", parsed.amountText)
        assertEquals(TransactionType.DEBIT, parsed.type)
        assertEquals(PaymentMethod.DEFERRED, parsed.paymentMethod)
    }

    @Test
    fun excelAndWordExportsProduceValidZipPackages() {
        val customer = CustomerEntity(id = 1L, name = "أحمد & علي", phone = "0501234567")
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                customerId = 1L,
                subject = "بضاعة <جديدة>",
                amount = 500.0,
                type = TransactionType.DEBIT.code,
                paymentMethod = PaymentMethod.DEFERRED.code,
                notes = "ملاحظة اختبار",
                isVoiceEntry = true,
                rawTranscript = "أحمد عليه 500 بضاعة آجل",
            ),
            TransactionEntity(
                id = 2L,
                customerId = 1L,
                subject = "دفعة نقدية",
                amount = 200.0,
                type = TransactionType.CREDIT.code,
                paymentMethod = PaymentMethod.CASH.code,
            ),
        )
        val report = ExportReportBuilder.buildForCustomer("دفتر الصوت", "ر.س", customer, txs)
        assertEquals(-300.0, report.netBalance, 0.001)

        val xlsx = File.createTempFile("test_ledger_", ".xlsx")
        val docx = File.createTempFile("test_ledger_", ".docx")
        try {
            ExcelExporter.export(report, xlsx)
            WordExporter.export(report, docx)
            ZipFile(xlsx).use { z ->
                assertTrue(z.getEntry("[Content_Types].xml") != null)
                assertTrue(z.getEntry("xl/worksheets/sheet1.xml") != null)
                val sheetXml = z.getInputStream(z.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().readText()
                assertTrue(sheetXml.contains("rightToLeft=\"1\""))
                assertTrue(sheetXml.contains("أحمد &amp; علي"))
            }
            ZipFile(docx).use { z ->
                assertTrue(z.getEntry("[Content_Types].xml") != null)
                assertTrue(z.getEntry("word/document.xml") != null)
                val docXml = z.getInputStream(z.getEntry("word/document.xml")).bufferedReader().readText()
                assertTrue(docXml.contains("<w:bidi/>"))
                assertTrue(docXml.contains("بضاعة &lt;جديدة&gt;"))
            }
        } finally {
            xlsx.delete()
            docx.delete()
        }
    }
}

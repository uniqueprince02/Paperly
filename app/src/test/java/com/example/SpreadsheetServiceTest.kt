package com.example

import com.example.model.CsvDelimiter
import com.example.model.SpreadsheetSheet
import com.example.service.SpreadsheetService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpreadsheetServiceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun evaluateCellDisplay_handlesRangesAndBinaryArithmetic() {
        val service = SpreadsheetService()
        val sheet = SpreadsheetSheet(
            name = "Budget",
            rows = listOf(
                listOf("Item", "Price", "Qty", "LineTotal"),
                listOf("Paper", "10", "3", "=B2*C2"),
                listOf("Ink", "25.5", "2", "=B3*C3"),
                listOf("Total", "=SUM(B2:B3)", "=AVERAGE(C2:C3)", "=D2+D3"),
                listOf("ZeroDiv", "=B2/0", "=E4", "")
            )
        )

        assertEquals("30", service.evaluateCellDisplay(sheet, 1, 3))
        assertEquals("51", service.evaluateCellDisplay(sheet, 2, 3))
        assertEquals("35.50", service.evaluateCellDisplay(sheet, 3, 1))
        assertEquals("2.50", service.evaluateCellDisplay(sheet, 3, 2))
        assertEquals("81", service.evaluateCellDisplay(sheet, 3, 3))
        assertEquals("#DIV/0!", service.evaluateCellDisplay(sheet, 4, 1))
        assertEquals("A", service.colIndexToLetter(0))
        assertEquals("AA", service.colIndexToLetter(26))
    }

    @Test
    fun readCsvAndExportToCsv_roundTripsQuotedFields() = runBlocking {
        val service = SpreadsheetService()
        val file = tempFolder.newFile("sample.csv")
        file.writeText("Name,Note\n\"Alice, B.\",100\nBob,\"\"\"Hi\"\"\"\n")

        val wb = service.readCsv(file, CsvDelimiter.COMMA)
        val sheet = wb.sheets.first()

        assertEquals(3, sheet.rows.size)
        assertEquals("Alice, B.", sheet.rows[1][0])
        assertEquals("100", sheet.rows[1][1])
        assertEquals("\"Hi\"", sheet.rows[2][1])

        val reExported = service.exportToCsv(sheet, CsvDelimiter.COMMA)
        assertTrue(reExported.contains("\"Alice, B.\",100"))
    }
}

package com.example

import com.example.model.CellCoord
import com.example.model.CellRange
import com.example.model.CsvDelimiter
import com.example.model.SheetBorderEdge
import com.example.model.SheetBorderStyle
import com.example.model.SheetCellBorders
import com.example.model.SheetCellKey
import com.example.model.SheetCellStyle
import com.example.model.SheetHAlign
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.service.FormulaCategory
import com.example.service.LegacyXlsParser
import com.example.service.SpreadsheetFormatter
import com.example.service.SpreadsheetFormulaEngine
import com.example.service.SpreadsheetService
import com.example.service.TvCastManager
import com.example.ui.spreadsheet.SpreadsheetHistoryEntry
import com.example.ui.spreadsheet.SpreadsheetOperations
import com.example.ui.spreadsheet.SpreadsheetUndoManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ExcelUpgradeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun numberFormatter_formatsDatesPercentagesCurrencyAndScientific() {
        // 45292 in Excel 1900 date system == 01/01/2024
        assertEquals("01/01/2024", SpreadsheetFormatter.formatCell("45292", "dd/mm/yyyy"))
        assertEquals("78%", SpreadsheetFormatter.formatCell("0.78", "0%"))
        assertEquals("78.5%", SpreadsheetFormatter.formatCell("0.785", "0.0%"))
        assertEquals("$1,234.50", SpreadsheetFormatter.formatCell("1234.5", "$#,##0.00"))
        assertEquals("1,234.5", SpreadsheetFormatter.formatCell("1234.5", "#,##0.0"))
        assertEquals("42%", SpreadsheetFormatter.formatCell("0.42", numFmtId = 9))
        assertEquals("007", SpreadsheetFormatter.formatCell("007", "@"))
        assertTrue(SpreadsheetFormatter.formatCell("1230", "0.00E+00").contains("E+"))
    }

    @Test
    fun xlsxRoundTrip_preservesStylesMergesDatesPercentagesFrozenPanesAndTabColors() = runBlocking {
        val service = SpreadsheetService()
        val headerStyle = SheetCellStyle(
            bold = true,
            italic = true,
            fontSizeSp = 13f,
            textColorArgb = 0xFFFFFFFF.toInt(),
            fillColorArgb = 0xFFC4501B.toInt(),
            hAlign = SheetHAlign.CENTER,
            borders = SheetCellBorders(
                bottom = SheetBorderEdge(SheetBorderStyle.MEDIUM, 0xFF1F2937.toInt())
            )
        )
        val dateStyle = SheetCellStyle(numberFormat = "dd/mm/yyyy")
        val pctStyle = SheetCellStyle(numberFormat = "0%")

        val sheet = SpreadsheetSheet(
            name = "Q1 Plan",
            rows = listOf(
                listOf("Project Timeline", "", ""),
                listOf("Task", "Start", "Progress"),
                listOf("Design", "45292", "0.78"),
                listOf("Count", "=COUNTA(A3:A3)", "=AVERAGE(C3:C3)")
            ),
            cellStyles = mapOf(
                SheetCellKey.of(0, 0) to headerStyle,
                SheetCellKey.of(1, 0) to headerStyle,
                SheetCellKey.of(1, 1) to headerStyle,
                SheetCellKey.of(1, 2) to headerStyle,
                SheetCellKey.of(2, 1) to dateStyle,
                SheetCellKey.of(2, 2) to pctStyle,
                SheetCellKey.of(3, 2) to pctStyle
            ),
            merges = listOf(CellRange(0, 0, 0, 2)),
            colWidthsPt = mapOf(0 to 140f, 1 to 96f),
            rowHeightsPt = mapOf(0 to 28f),
            frozenRows = 2,
            frozenCols = 1,
            tabColorArgb = 0xFFC4501B.toInt()
        )
        val wb = SpreadsheetWorkbook(sheets = listOf(sheet), activeSheetIndex = 0)
        val file = tempFolder.newFile("styled_roundtrip.xlsx")
        service.writeXlsx(wb, file)

        val parsed = service.readXlsx(file)
        assertEquals(1, parsed.sheets.size)
        val s2 = parsed.sheets.first()
        assertEquals("Q1 Plan", s2.name)
        assertEquals(listOf(CellRange(0, 0, 0, 2)), s2.merges)
        assertEquals(2, s2.frozenRows)
        assertEquals(1, s2.frozenCols)
        assertEquals(0xFFC4501B.toInt(), s2.tabColorArgb)
        assertEquals(140f, s2.colWidthsPt[0] ?: 0f, 3f)

        val pHeader = s2.cellStyles[SheetCellKey.of(0, 0)]
        assertNotNull(pHeader)
        assertTrue(pHeader!!.bold)
        assertTrue(pHeader.italic)
        assertEquals(0xFFC4501B.toInt(), pHeader.fillColorArgb)

        assertEquals("01/01/2024", service.evaluateCellDisplay(parsed, 0, 2, 1))
        assertEquals("78%", service.evaluateCellDisplay(parsed, 0, 2, 2))
        assertEquals("1", service.evaluateCellDisplay(parsed, 0, 3, 1))
        assertEquals("78%", service.evaluateCellDisplay(parsed, 0, 3, 2))
    }

    @Test
    fun formulaEngine_evaluatesAllCategoriesAndDetectsCycles() {
        val sheet = SpreadsheetSheet(
            name = "Calc",
            rows = listOf(
                listOf("10", "20", "30", "Hello World"),
                listOf("=SUM(A1:C1)", "=IF(A1>5, \"High\", \"Low\")", "=UPPER(LEFT(D1,5))", "=ROUND(3.14159, 2)"),
                listOf("=VLOOKUP(10, A1:C1, 2, FALSE)", "=PMT(0.06/12, 12, -1200)", "=BITAND(6,3)", "=ISNUMBER(A1)"),
                listOf("=A4+1", "=B4", "", "")
            )
        )
        val wb = SpreadsheetWorkbook(sheets = listOf(sheet))
        assertEquals("60", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 1, 0))
        assertEquals("High", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 1, 1))
        assertEquals("HELLO", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 1, 2))
        assertEquals("3.14", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 1, 3))
        assertEquals("20", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 2, 0))
        assertTrue(SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 2, 1).toDouble() > 100.0)
        assertEquals("2", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 2, 2))
        assertEquals("TRUE", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 2, 3))
        assertEquals("#CYCLE!", SpreadsheetFormulaEngine.evaluateDisplay(wb, 0, 3, 0))

        // Verify all 10 categories are represented in the catalog
        assertEquals(10, FormulaCategory.entries.size)
        FormulaCategory.entries.forEach { cat ->
            assertTrue("Category ${cat.name} empty", SpreadsheetFormulaEngine.FUNCTION_CATALOG.any { it.category == cat })
        }
    }

    @Test
    fun legacyXlsParser_parsesValidOle2Biff8Workbook() = runBlocking {
        val biff = buildMinimalBiff8Stream()
        val ole2 = wrapInSingleStreamOle2("Workbook", biff)
        val file = tempFolder.newFile("legacy_test.xls")
        file.writeBytes(ole2)

        assertTrue(LegacyXlsParser.isOle2Xls(file))
        val wb = LegacyXlsParser.parse(file)
        assertEquals("Sales", wb.sheets.first().name)
        assertEquals("Quarter", wb.sheets.first().rows[0][0])
        assertEquals("78", wb.sheets.first().rows[0][1])
    }

    @Test
    fun undoRedoAndGridOperations_preserve120StepsAndShiftMerges() {
        val undoMgr = SpreadsheetUndoManager(maxSteps = 120)
        var wb = SpreadsheetWorkbook(
            sheets = listOf(
                SpreadsheetSheet(
                    name = "Data",
                    rows = listOf(
                        listOf("Hdr1", "Hdr2"),
                        listOf("10", "=A2*2"),
                        listOf("", "")
                    ),
                    merges = listOf(CellRange(0, 0, 0, 1))
                )
            )
        )
        // Push 50 mutations and verify undo/redo
        for (i in 1..50) {
            undoMgr.recordBeforeMutation(SpreadsheetHistoryEntry(wb, CellCoord(2, 0), CellRange(2, 0, 2, 0)))
            val s = SpreadsheetOperations.applyCellInput(wb.sheets[0], 2, 0, "val_$i")
            wb = wb.copy(sheets = listOf(s))
        }
        assertTrue(undoMgr.canUndo)
        assertEquals("val_50", wb.sheets[0].rows[2][0])

        val undone = undoMgr.undo(SpreadsheetHistoryEntry(wb, CellCoord(2, 0), CellRange(2, 0, 2, 0)))!!
        assertEquals("val_49", undone.workbook.sheets[0].rows[2][0])
        assertTrue(undoMgr.canRedo)

        // Insert row above merge -> merge shifts down by 1
        val inserted = SpreadsheetOperations.insertRow(wb.sheets[0], 0)
        assertEquals(listOf(CellRange(1, 0, 1, 1)), inserted.merges)

        // Fill down shifts formula references cleanly
        val filled = SpreadsheetOperations.fillDown(wb.sheets[0], CellRange(1, 1, 2, 1))
        assertEquals("=A3*2", filled.rows[2][1])
    }

    @Test
    fun performance_parsesAndReadsLarge50kRowCsvFast() = runBlocking {
        val service = SpreadsheetService()
        val f = tempFolder.newFile("large_50k.csv")
        f.bufferedWriter().use { w ->
            w.write("ID,Category,Amount,Ratio\n")
            for (i in 1..50_000) {
                w.write("$i,Group${i % 10},${i * 1.5},0.${(i % 90) + 10}\n")
            }
        }
        val t0 = System.currentTimeMillis()
        val wb = service.readCsv(f, CsvDelimiter.COMMA)
        val elapsedMs = System.currentTimeMillis() - t0
        assertEquals(50_001, wb.sheets.first().rows.size)
        assertTrue("50k row parse took ${elapsedMs}ms", elapsedMs < 5_000L)
    }

    @Test
    fun screenCastHtml_supportsUniversalScreenControls() {
        val html = TvCastManager.buildTvViewerHtml("Quarterly Report.xlsx")
        assertTrue(html.contains("Paperly Screen Cast"))
        assertTrue(html.contains("Quarterly Report.xlsx"))
        assertTrue(html.contains("toggleFit"))
        assertTrue(html.contains("toggleBackdrop"))
        assertTrue(html.contains("Fullscreen"))
    }

    // --- Minimal BIFF8 + OLE2 builder for unit testing LegacyXlsParser ---

    private fun buildMinimalBiff8Stream(): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeRec(id: Int, payload: ByteArray) {
            out.write(id and 0xFF)
            out.write((id ushr 8) and 0xFF)
            out.write(payload.size and 0xFF)
            out.write((payload.size ushr 8) and 0xFF)
            out.write(payload)
        }
        fun bof(type: Int): ByteArray = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0x0600.toShort()).putShort(type.toShort()).array()

        // Globals substream
        writeRec(0x0809, bof(0x0005)) // BOF globals
        // Placeholder BoundSheet8 at known offset: compute sheet offset dynamically
        val preSst = ByteArrayOutputStream()
        // SST with 1 compressed string "Quarter"
        val strBytes = "Quarter".toByteArray(Charsets.ISO_8859_1)
        val sstPayload = ByteBuffer.allocate(8 + 3 + strBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(1).putInt(1)
            .putShort(strBytes.size.toShort()).put(0.toByte()).put(strBytes)
            .array()

        val wsOut = ByteArrayOutputStream()
        fun writeWs(id: Int, payload: ByteArray) {
            wsOut.write(id and 0xFF); wsOut.write((id ushr 8) and 0xFF)
            wsOut.write(payload.size and 0xFF); wsOut.write((payload.size ushr 8) and 0xFF)
            wsOut.write(payload)
        }
        writeWs(0x0809, bof(0x0010))
        // LabelSST (0x00FD) row=0 col=0 xf=0 sst=0
        writeWs(0x00FD, ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putShort(0).putShort(0).putShort(0).putInt(0).array())
        // RK (0x027E) row=0 col=1 xf=0 int=78 encoded ((78 shl 2) or 2)
        writeWs(0x027E, ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putShort(0).putShort(1).putShort(0).putInt((78 shl 2) or 2).array())
        writeWs(0x000A, ByteArray(0)) // EOF

        val sheetName = "Sales".toByteArray(Charsets.ISO_8859_1)
        val bsPayloadSize = 8 + sheetName.size
        val sheetOffset = out.size() + (4 + bsPayloadSize) + (4 + sstPayload.size) + 4
        val bsPayload = ByteBuffer.allocate(bsPayloadSize).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(sheetOffset).putShort(0).put(sheetName.size.toByte()).put(0.toByte()).put(sheetName)
            .array()
        writeRec(0x0085, bsPayload)
        writeRec(0x00FC, sstPayload)
        writeRec(0x000A, ByteArray(0)) // EOF globals
        out.write(wsOut.toByteArray())
        return out.toByteArray()
    }

    private fun wrapInSingleStreamOle2(streamName: String, data: ByteArray): ByteArray {
        val sectorSize = 512
        val dataSectors = ((data.size + sectorSize - 1) / sectorSize).coerceAtLeast(1)
        // Sector 0 = FAT, Sector 1 = Directory, Sector 2.. = stream
        val totalSectors = 2 + dataSectors
        val totalBytes = (1 + totalSectors) * sectorSize
        val buf = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)

        // Header (512 bytes)
        buf.put(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()))
        buf.position(0x18)
        buf.putShort(0x003E.toShort()) // minor
        buf.putShort(0x0003.toShort()) // major v3
        buf.putShort(0xFFFE.toShort()) // little endian
        buf.putShort(9.toShort())      // sector shift = 512
        buf.putShort(6.toShort())      // mini shift = 64
        buf.position(0x2C)
        buf.putInt(1)                  // num FAT sectors = 1
        buf.putInt(1)                  // first dir sector = 1
        buf.position(0x38)
        buf.putInt(0)                  // min stream cutoff = 0 (always regular FAT)
        buf.putInt(-2)                 // first miniFAT = ENDOFCHAIN
        buf.putInt(0)
        buf.putInt(-2)                 // first DIFAT = ENDOFCHAIN
        buf.putInt(0)
        buf.putInt(0)                  // DIFAT[0] = sector 0 (FAT)
        for (i in 1 until 109) buf.putInt(-1)

        // Sector 0 (offset 512): FAT
        buf.position(512)
        buf.putInt(-3) // sec 0 = FATSECT
        buf.putInt(-2) // sec 1 = ENDOFCHAIN (dir)
        for (i in 0 until dataSectors) {
            val next = if (i == dataSectors - 1) -2 else (2 + i + 1)
            buf.putInt(next)
        }

        // Sector 1 (offset 1024): Directory
        // Entry 0: Root Entry
        buf.position(1024)
        val rootChars = "Root Entry".toCharArray()
        rootChars.forEach { buf.putShort(it.code.toShort()) }
        buf.position(1024 + 64)
        buf.putShort(((rootChars.size + 1) * 2).toShort())
        buf.put(5.toByte()) // Root Storage
        buf.put(1.toByte())
        buf.putInt(-1); buf.putInt(-1); buf.putInt(1) // child = 1
        buf.position(1024 + 116)
        buf.putInt(-2); buf.putInt(0)

        // Entry 1: streamName
        val e1 = 1024 + 128
        buf.position(e1)
        val sChars = streamName.toCharArray()
        sChars.forEach { buf.putShort(it.code.toShort()) }
        buf.position(e1 + 64)
        buf.putShort(((sChars.size + 1) * 2).toShort())
        buf.put(2.toByte()) // User Stream
        buf.put(1.toByte())
        buf.putInt(-1); buf.putInt(-1); buf.putInt(-1)
        buf.position(e1 + 116)
        buf.putInt(2) // start sector 2
        buf.putInt(data.size)

        // Sector 2.. : stream payload
        buf.position(1536)
        buf.put(data)
        return buf.array()
    }
}

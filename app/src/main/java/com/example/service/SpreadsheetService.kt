package com.example.service

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Xml
import com.example.model.CsvDelimiter
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

class SpreadsheetService {

    suspend fun readCsv(file: File, delimiter: CsvDelimiter = CsvDelimiter.COMMA): SpreadsheetWorkbook =
        withContext(Dispatchers.IO) {
            val content = file.readText(Charsets.UTF_8)
            val lines = content.lines()
            val parsedRows = mutableListOf<List<String>>()
            for (line in lines) {
                if (line.isEmpty() && parsedRows.isNotEmpty()) continue
                parsedRows.add(parseCsvLine(line, delimiter.char))
            }
            val normalized = normalizeRows(parsedRows)
            SpreadsheetWorkbook(
                sheets = listOf(SpreadsheetSheet(name = "Sheet1", rows = normalized)),
                activeSheetIndex = 0,
                delimiter = delimiter
            )
        }

    private fun parseCsvLine(line: String, sep: Char): List<String> {
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == sep && !inQuotes -> {
                    cells.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        cells.add(cur.toString())
        return cells
    }

    suspend fun readXlsx(file: File): SpreadsheetWorkbook = withContext(Dispatchers.IO) {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetNames = entries["xl/workbook.xml"]?.let { parseSheetNames(it) } ?: emptyList()

        val worksheetKeys = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sortedBy { key ->
                key.removePrefix("xl/worksheets/sheet").removeSuffix(".xml").toIntOrNull() ?: 999
            }

        if (worksheetKeys.isEmpty()) {
            throw IllegalStateException("Invalid XLSX: no worksheet XML entries found.")
        }

        val sheets = worksheetKeys.mapIndexed { idx, key ->
            val rows = parseWorksheet(entries[key]!!, sharedStrings)
            val name = sheetNames.getOrNull(idx) ?: "Sheet${idx + 1}"
            SpreadsheetSheet(name = name, rows = normalizeRows(rows))
        }

        SpreadsheetWorkbook(sheets = sheets, activeSheetIndex = 0)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), "UTF-8")
        }
        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) current.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> if (parser.name == "si") {
                    list.add(current.toString())
                    inSi = false
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), "UTF-8")
        }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                parser.getAttributeValue(null, "name")?.let { names.add(it) }
            }
            event = parser.next()
        }
        return names
    }

    private fun parseWorksheet(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rowMap = sortedMapOf<Int, MutableMap<Int, String>>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(bytes.inputStream(), "UTF-8")
        }

        var currentRowIdx = 0
        var currentColIdx = 0
        var cellType = ""
        var inCell = false
        var cellValue = ""
        var cellFormula = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        val rAttr = parser.getAttributeValue(null, "r")?.toIntOrNull()
                        currentRowIdx = if (rAttr != null) (rAttr - 1).coerceAtLeast(0) else currentRowIdx
                    }
                    "c" -> {
                        inCell = true
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        val ref = parser.getAttributeValue(null, "r").orEmpty()
                        currentColIdx = parseColIndexFromRef(ref) ?: currentColIdx
                        cellValue = ""
                        cellFormula = ""
                    }
                    "f" -> if (inCell) cellFormula = parser.nextText()
                    "v" -> if (inCell) cellValue = parser.nextText()
                    "t" -> if (inCell && cellType == "inlineStr") cellValue = parser.nextText()
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "c" -> {
                        val resolved = when {
                            cellFormula.isNotBlank() -> "=$cellFormula"
                            cellType == "s" -> {
                                val idx = cellValue.toIntOrNull()
                                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else cellValue
                            }
                            cellType == "b" -> if (cellValue == "1") "TRUE" else "FALSE"
                            else -> cellValue
                        }
                        val row = rowMap.getOrPut(currentRowIdx) { mutableMapOf() }
                        row[currentColIdx] = resolved
                        currentColIdx++
                        inCell = false
                    }
                    "row" -> currentRowIdx++
                }
            }
            event = parser.next()
        }

        if (rowMap.isEmpty()) return listOf(listOf("", "", ""))
        val maxRow = rowMap.keys.maxOrNull() ?: 0
        val maxCol = rowMap.values.flatMap { it.keys }.maxOrNull() ?: 0
        return (0..maxRow).map { r ->
            val cols = rowMap[r] ?: emptyMap()
            (0..maxCol).map { c -> cols[c].orEmpty() }
        }
    }

    private fun parseColIndexFromRef(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }.uppercase(Locale.US)
        if (letters.isEmpty()) return null
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return idx - 1
    }

    fun colIndexToLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    fun evaluateCellDisplay(sheet: SpreadsheetSheet, row: Int, col: Int, visited: Set<Pair<Int, Int>> = emptySet()): String {
        val raw = sheet.rows.getOrNull(row)?.getOrNull(col) ?: return ""
        if (!raw.startsWith("=")) return raw
        if ((row to col) in visited) return "#CYCLE!"
        val nextVisited = visited + (row to col)
        val expr = raw.drop(1).trim().uppercase(Locale.US)
        val fnMatch = Regex("^(SUM|AVERAGE|COUNT|MIN|MAX)\\(([^)]+)\\)$").matchEntire(expr)
        if (fnMatch != null) {
            val fn = fnMatch.groupValues[1]
            val arg = fnMatch.groupValues[2].trim()
            val numbers = extractRangeNumbers(sheet, arg, nextVisited)
            val value = when (fn) {
                "SUM" -> numbers.sum()
                "AVERAGE" -> if (numbers.isEmpty()) 0.0 else numbers.average()
                "COUNT" -> numbers.size.toDouble()
                "MIN" -> numbers.minOrNull() ?: 0.0
                "MAX" -> numbers.maxOrNull() ?: 0.0
                else -> return raw
            }
            return formatEvaluatedNumber(value)
        }
        val binMatch = Regex("^([A-Z]+\\d+|\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*([A-Z]+\\d+|\\d+(?:\\.\\d+)?)$").matchEntire(expr)
        if (binMatch != null) {
            val lhs = resolveOperand(sheet, binMatch.groupValues[1], nextVisited) ?: return raw
            val op = binMatch.groupValues[2]
            val rhs = resolveOperand(sheet, binMatch.groupValues[3], nextVisited) ?: return raw
            val result = when (op) {
                "+" -> lhs + rhs
                "-" -> lhs - rhs
                "*" -> lhs * rhs
                "/" -> if (abs(rhs) < 1e-12) return "#DIV/0!" else lhs / rhs
                else -> return raw
            }
            return formatEvaluatedNumber(result)
        }
        return raw
    }

    private fun resolveOperand(sheet: SpreadsheetSheet, token: String, visited: Set<Pair<Int, Int>>): Double? {
        val ref = parseCellRef(token)
        return if (ref != null) {
            evaluateCellDisplay(sheet, ref.first, ref.second, visited).toDoubleOrNull()
        } else {
            token.toDoubleOrNull()
        }
    }

    private fun formatEvaluatedNumber(value: Double): String {
        return if (abs(value - value.roundToInt().toDouble()) < 1e-9 && abs(value) < Long.MAX_VALUE / 2) {
            value.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    private fun extractRangeNumbers(
        sheet: SpreadsheetSheet,
        arg: String,
        visited: Set<Pair<Int, Int>>
    ): List<Double> {
        val nums = mutableListOf<Double>()
        for (part in arg.split(",")) {
            val token = part.trim()
            if (":" in token) {
                val bounds = token.split(":")
                val start = parseCellRef(bounds.getOrNull(0).orEmpty())
                val end = parseCellRef(bounds.getOrNull(1).orEmpty())
                if (start != null && end != null) {
                    for (r in minOf(start.first, end.first)..maxOf(start.first, end.first)) {
                        for (c in minOf(start.second, end.second)..maxOf(start.second, end.second)) {
                            evaluateCellDisplay(sheet, r, c, visited).toDoubleOrNull()?.let { nums.add(it) }
                        }
                    }
                }
            } else {
                val cell = parseCellRef(token)
                if (cell != null) {
                    evaluateCellDisplay(sheet, cell.first, cell.second, visited).toDoubleOrNull()?.let { nums.add(it) }
                } else {
                    token.toDoubleOrNull()?.let { nums.add(it) }
                }
            }
        }
        return nums
    }

    private fun parseCellRef(ref: String): Pair<Int, Int>? {
        val letters = ref.takeWhile { it.isLetter() }
        val digits = ref.drop(letters.length)
        val col = parseColIndexFromRef(letters) ?: return null
        val row = digits.toIntOrNull()?.minus(1) ?: return null
        return if (row >= 0 && col >= 0) row to col else null
    }

    suspend fun writeXlsx(workbook: SpreadsheetWorkbook, outputFile: File): File = withContext(Dispatchers.IO) {
        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun put(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val sheetOverrides = workbook.sheets.indices.joinToString("\n") { i ->
                """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
$sheetOverrides
</Types>"""
            )

            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            val wbRels = workbook.sheets.indices.joinToString("\n") { i ->
                """  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
            }
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$wbRels
</Relationships>"""
            )

            val sheetsXml = workbook.sheets.mapIndexed { i, s ->
                """    <sheet name="${escapeXml(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("\n")
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetsXml
  </sheets>
</workbook>"""
            )

            workbook.sheets.forEachIndexed { idx, sheet ->
                val rowsXml = buildString {
                    sheet.rows.forEachIndexed { rIdx, row ->
                        append("<row r=\"${rIdx + 1}\">")
                        row.forEachIndexed { cIdx, raw ->
                            val ref = "${colIndexToLetter(cIdx)}${rIdx + 1}"
                            if (raw.startsWith("=")) {
                                val evaluated = evaluateCellDisplay(sheet, rIdx, cIdx)
                                append("<c r=\"$ref\"><f>${escapeXml(raw.drop(1))}</f><v>${escapeXml(evaluated)}</v></c>")
                            } else if (raw.toDoubleOrNull() != null && raw.isNotBlank()) {
                                append("<c r=\"$ref\"><v>${escapeXml(raw)}</v></c>")
                            } else if (raw.isNotEmpty()) {
                                append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${escapeXml(raw)}</t></is></c>")
                            }
                        }
                        append("</row>\n")
                    }
                }
                put(
                    "xl/worksheets/sheet${idx + 1}.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
$rowsXml
  </sheetData>
</worksheet>"""
                )
            }
        }
        outputFile
    }

    fun exportToCsv(sheet: SpreadsheetSheet, delimiter: CsvDelimiter): String {
        val sep = delimiter.char
        return sheet.rows.joinToString("\n") { row ->
            row.joinToString(sep.toString()) { cell ->
                val valToWrite = cell
                if (valToWrite.contains(sep) || valToWrite.contains('"') || valToWrite.contains('\n')) {
                    "\"${valToWrite.replace("\"", "\"\"")}\""
                } else {
                    valToWrite
                }
            }
        }
    }

    fun exportToJson(sheet: SpreadsheetSheet): String {
        val rows = sheet.rows
        if (rows.isEmpty()) return "[]"
        val headers = rows.first().mapIndexed { i, h -> h.ifBlank { "col_${i + 1}" } }
        val arr = JSONArray()
        for (r in 1 until rows.size) {
            val obj = JSONObject()
            headers.forEachIndexed { cIdx, h ->
                obj.put(h, evaluateCellDisplay(sheet, r, cIdx))
            }
            arr.put(obj)
        }
        return arr.toString(2)
    }

    suspend fun exportToPdf(sheet: SpreadsheetSheet, outputFile: File): File =
        exportToPdf(SpreadsheetWorkbook(sheets = listOf(sheet)), outputFile)

    suspend fun exportToPdf(workbook: SpreadsheetWorkbook, outputFile: File): File = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val margin = 32f
        val usableWidth = pageWidth - margin * 2

        val sheetTitlePaint = TextPaint().apply {
            color = Color.parseColor("#9E3C0E")
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val headerBg = Paint().apply { color = Color.parseColor("#FCE6DB") }
        val zebraBg = Paint().apply { color = Color.parseColor("#FAF7F2") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#D9CEC2")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerText = TextPaint().apply {
            color = Color.parseColor("#1F1A17")
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val cellText = TextPaint().apply {
            color = Color.parseColor("#1F1A17")
            textSize = 9.5f
            isAntiAlias = true
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var y = margin

        fun newPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            y = margin
        }

        workbook.sheets.forEachIndexed { sheetIdx, sheet ->
            if (sheetIdx > 0) {
                newPage()
            }
            if (workbook.sheets.size > 1 || sheet.name.isNotBlank()) {
                page.canvas.drawText(sheet.name.ifBlank { "Sheet ${sheetIdx + 1}" }, margin, y + 12f, sheetTitlePaint)
                y += 22f
            }

            val cols = (sheet.rows.maxOfOrNull { it.size } ?: 1).coerceIn(1, 14)
            // Compute proportional column widths from sampled row lengths
            val weights = FloatArray(cols) { cIdx ->
                val maxLen = sheet.rows.take(40).maxOfOrNull { row ->
                    evaluateCellDisplay(sheet, sheet.rows.indexOf(row), cIdx).length
                } ?: 4
                maxLen.coerceIn(4, 28).toFloat()
            }
            val weightSum = weights.sum().coerceAtLeast(1f)
            val colWidths = FloatArray(cols) { cIdx ->
                ((weights[cIdx] / weightSum) * usableWidth).coerceAtLeast(46f)
            }
            val totalColW = colWidths.sum()
            val scaleDown = if (totalColW > usableWidth) usableWidth / totalColW else 1f
            for (c in 0 until cols) colWidths[c] *= scaleDown

            sheet.rows.forEachIndexed { rIdx, _ ->
                val layouts = (0 until cols).map { cIdx ->
                    val display = evaluateCellDisplay(sheet, rIdx, cIdx)
                    val tp = if (rIdx == 0) headerText else cellText
                    val textW = (colWidths[cIdx] - 8f).toInt().coerceAtLeast(20)
                    StaticLayout.Builder.obtain(display, 0, display.length, tp, textW)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.05f)
                        .build()
                }
                val rowHeight = (layouts.maxOfOrNull { it.height } ?: 14).toFloat().plus(10f).coerceAtLeast(22f)
                if (y + rowHeight > pageHeight - margin) {
                    newPage()
                }

                var x = margin
                for (cIdx in 0 until cols) {
                    val w = colWidths[cIdx]
                    when {
                        rIdx == 0 -> page.canvas.drawRect(x, y, x + w, y + rowHeight, headerBg)
                        rIdx % 2 == 1 -> page.canvas.drawRect(x, y, x + w, y + rowHeight, zebraBg)
                    }
                    page.canvas.drawRect(x, y, x + w, y + rowHeight, borderPaint)
                    page.canvas.save()
                    page.canvas.translate(x + 4f, y + 5f)
                    layouts[cIdx].draw(page.canvas)
                    page.canvas.restore()
                    x += w
                }
                y += rowHeight
            }
        }
        pdf.finishPage(page)
        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        outputFile
    }

    private fun normalizeRows(raw: List<List<String>>): List<List<String>> {
        if (raw.isEmpty()) return listOf(listOf("", "", ""), listOf("", "", ""))
        val maxCols = (raw.maxOfOrNull { it.size } ?: 3).coerceAtLeast(3)
        return raw.map { row ->
            if (row.size == maxCols) row else row + List(maxCols - row.size) { "" }
        }
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}

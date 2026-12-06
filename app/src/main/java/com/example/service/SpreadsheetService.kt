package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.CellRange
import com.example.model.ConditionalFormatRule
import com.example.model.ConditionalRuleType
import com.example.model.CsvDelimiter
import com.example.model.SheetBorderEdge
import com.example.model.SheetBorderStyle
import com.example.model.SheetCellBorders
import com.example.model.SheetCellKey
import com.example.model.SheetCellStyle
import com.example.model.SheetEmbeddedImage
import com.example.model.SheetHAlign
import com.example.model.SheetPageSetup
import com.example.model.SheetVAlign
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.SAXParserFactory
import kotlin.math.abs
import kotlin.math.roundToInt

class SpreadsheetService {

    suspend fun readWorkbook(
        file: File,
        delimiterOverride: CsvDelimiter? = null
    ): SpreadsheetWorkbook = withContext(Dispatchers.IO) {
        val ext = file.extension.lowercase(Locale.US)
        when {
            LegacyXlsParser.isOle2Xls(file) || ext == "xls" -> readXlsx(file)
            ext == "csv" || ext == "tsv" -> {
                val chosen = delimiterOverride ?: detectCsvDelimiter(file.readText(Charsets.UTF_8).take(4096))
                readCsv(file, chosen)
            }
            else -> readXlsx(file)
        }
    }

    fun detectCsvDelimiter(sampleText: String): CsvDelimiter {
        val lines = sampleText.lineSequence().take(8).filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return CsvDelimiter.COMMA
        val commaCount = lines.sumOf { line -> line.count { it == ',' } }
        val semiCount = lines.sumOf { line -> line.count { it == ';' } }
        val tabCount = lines.sumOf { line -> line.count { it == '\t' } }
        return when {
            tabCount > commaCount && tabCount >= semiCount -> CsvDelimiter.TAB
            semiCount > commaCount && semiCount >= tabCount -> CsvDelimiter.SEMICOLON
            else -> CsvDelimiter.COMMA
        }
    }

    suspend fun readCsv(file: File, delimiter: CsvDelimiter = CsvDelimiter.COMMA): SpreadsheetWorkbook =
        withContext(Dispatchers.IO) {
            val content = file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            val lines = content.split(Regex("\r?\n"))
            val parsedRows = mutableListOf<List<String>>()
            for (line in lines) {
                if (line.isEmpty() && parsedRows.isNotEmpty()) continue
                parsedRows.add(parseCsvLine(line, delimiter.char))
            }
            val normalized = normalizeRows(parsedRows)
            SpreadsheetWorkbook(
                sheets = listOf(SpreadsheetSheet(name = "Sheet1", rows = normalized)),
                activeSheetIndex = 0,
                delimiter = delimiter,
                sourceFormat = "csv"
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
        if (LegacyXlsParser.isOle2Xls(file)) {
            return@withContext LegacyXlsParser.parse(file)
        }

        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val themeColors = entries["xl/theme/theme1.xml"]?.let { parseThemeColors(it) } ?: defaultThemeColors()
        val parsedStyles = entries["xl/styles.xml"]?.let { parseStylesXml(it, themeColors) } ?: ParsedStyles()
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStringsSax(it) } ?: emptyList()

        val wbRels = entries["xl/_rels/workbook.xml.rels"]?.let { parseRelationships(it) } ?: emptyMap()
        val wbMeta = entries["xl/workbook.xml"]?.let { parseWorkbookMeta(it, wbRels) }
            ?: WorkbookMeta(sheets = emptyList(), date1904 = false)

        val resolvedSheetsMeta: List<WorkbookSheetEntry> = if (wbMeta.sheets.isNotEmpty()) {
            wbMeta.sheets
        } else {
            entries.keys
                .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .sortedBy { key ->
                    key.removePrefix("xl/worksheets/sheet").removeSuffix(".xml").toIntOrNull() ?: 999
                }
                .mapIndexed { idx, path -> WorkbookSheetEntry("Sheet${idx + 1}", path, isHidden = false) }
        }

        if (resolvedSheetsMeta.isEmpty()) {
            throw IllegalStateException("Invalid XLSX: no worksheet XML entries found.")
        }

        val sheets = resolvedSheetsMeta.mapIndexed { idx, meta ->
            val sheetBytes = entries[meta.targetPath]
                ?: entries[meta.targetPath.trimStart('/')]
            if (sheetBytes == null) {
                SpreadsheetSheet(
                    name = meta.name.ifBlank { "Sheet${idx + 1}" },
                    rows = listOf(listOf("", "", ""), listOf("", "", "")),
                    isHidden = meta.isHidden,
                    sourceSheetPath = meta.targetPath
                )
            } else {
                val relsPath = buildRelsPath(meta.targetPath)
                val sheetRels = entries[relsPath]?.let { parseRelationships(it) } ?: emptyMap()
                val baseDir = meta.targetPath.substringBeforeLast('/', "xl/worksheets")

                val commentsMap = resolveCommentsForSheet(entries, sheetRels, baseDir)
                val imagesList = resolveImagesForSheet(entries, sheetRels, baseDir)

                parseWorksheetSax(
                    bytes = sheetBytes,
                    sheetName = meta.name.ifBlank { "Sheet${idx + 1}" },
                    isHidden = meta.isHidden,
                    sourceSheetPath = meta.targetPath,
                    sharedStrings = sharedStrings,
                    styles = parsedStyles,
                    sheetRels = sheetRels,
                    comments = commentsMap,
                    images = imagesList
                )
            }
        }

        val firstVisible = sheets.indexOfFirst { !it.isHidden }.coerceAtLeast(0)
        SpreadsheetWorkbook(
            sheets = sheets,
            activeSheetIndex = firstVisible,
            freezeHeaderRow = sheets.getOrNull(firstVisible)?.frozenRows?.let { it > 0 } ?: true,
            delimiter = CsvDelimiter.COMMA,
            date1904 = wbMeta.date1904,
            originalEntries = entries,
            sourceFormat = "xlsx"
        )
    }

    private data class WorkbookSheetEntry(
        val name: String,
        val targetPath: String,
        val isHidden: Boolean
    )

    private data class WorkbookMeta(
        val sheets: List<WorkbookSheetEntry>,
        val date1904: Boolean
    )

    private data class RelTarget(
        val id: String,
        val type: String,
        val target: String,
        val targetMode: String
    )

    private fun buildRelsPath(partPath: String): String {
        val dir = partPath.substringBeforeLast('/', "")
        val file = partPath.substringAfterLast('/')
        return if (dir.isBlank()) "_rels/$file.rels" else "$dir/_rels/$file.rels"
    }

    private fun resolveRelPath(baseDir: String, target: String): String {
        val clean = target.trimStart('/')
        if (target.startsWith("/")) return clean
        val combined = if (baseDir.isBlank()) clean else "$baseDir/$clean"
        val parts = ArrayList<String>()
        for (seg in combined.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    private fun parseRelationships(bytes: ByteArray): Map<String, RelTarget> {
        val map = linkedMapOf<String, RelTarget>()
        val doc = parseDom(bytes) ?: return map
        val list = doc.getElementsByTagName("Relationship")
        for (i in 0 until list.length) {
            val el = list.item(i) as? Element ?: continue
            val id = el.getAttribute("Id")
            val type = el.getAttribute("Type")
            val target = el.getAttribute("Target")
            val mode = el.getAttribute("TargetMode")
            if (id.isNotBlank() && target.isNotBlank()) {
                map[id] = RelTarget(id, type, target, mode)
            }
        }
        return map
    }

    private fun parseWorkbookMeta(bytes: ByteArray, rels: Map<String, RelTarget>): WorkbookMeta {
        val doc = parseDom(bytes) ?: return WorkbookMeta(emptyList(), false)
        var date1904 = false
        val wbPrList = doc.getElementsByTagName("workbookPr")
        if (wbPrList.length > 0) {
            val el = wbPrList.item(0) as? Element
            val dAttr = el?.getAttribute("date1904")
            date1904 = dAttr == "1" || dAttr.equals("true", ignoreCase = true)
        }

        val entries = mutableListOf<WorkbookSheetEntry>()
        val sheetNodes = doc.getElementsByTagName("sheet")
        for (i in 0 until sheetNodes.length) {
            val el = sheetNodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name").ifBlank { "Sheet${i + 1}" }
            val state = el.getAttribute("state")
            val rId = el.getAttribute("r:id").ifBlank {
                el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
            }
            val relTarget = rels[rId]?.target
            val resolvedPath = if (relTarget != null) {
                resolveRelPath("xl", relTarget)
            } else {
                "xl/worksheets/sheet${i + 1}.xml"
            }
            entries.add(
                WorkbookSheetEntry(
                    name = name,
                    targetPath = resolvedPath,
                    isHidden = state == "hidden" || state == "veryHidden"
                )
            )
        }
        return WorkbookMeta(entries, date1904)
    }

    private fun parseThemeColors(bytes: ByteArray): IntArray {
        val defaults = defaultThemeColors()
        val doc = parseDom(bytes) ?: return defaults
        val slotNames = listOf(
            "lt1", "dk1", "lt2", "dk2",
            "accent1", "accent2", "accent3", "accent4", "accent5", "accent6",
            "hlink", "folHlink"
        )
        slotNames.forEachIndexed { idx, tag ->
            val nodes = doc.getElementsByTagNameNS("*", tag).let {
                if (it.length > 0) it else doc.getElementsByTagName("a:$tag")
            }
            val container = (if (nodes.length > 0) nodes.item(0) else doc.getElementsByTagName(tag).item(0)) as? Element
            if (container != null) {
                val color = extractDrawingColorChild(container)
                if (color != null) defaults[idx] = color
            }
        }
        return defaults
    }

    private fun extractDrawingColorChild(parent: Element): Int? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            val local = el.localName ?: el.tagName.substringAfter(':')
            when (local) {
                "srgbClr" -> parseHexColor(el.getAttribute("val"))?.let { return it }
                "sysClr" -> {
                    val last = el.getAttribute("lastClr").ifBlank { el.getAttribute("val") }
                    parseHexColor(last)?.let { return it }
                }
            }
        }
        return null
    }

    private fun defaultThemeColors(): IntArray = intArrayOf(
        0xFFFFFFFF.toInt(), // 0 lt1
        0xFF000000.toInt(), // 1 dk1
        0xFFEEECE1.toInt(), // 2 lt2
        0xFF1F497D.toInt(), // 3 dk2
        0xFF4F81BD.toInt(), // 4 accent1
        0xFFC0504D.toInt(), // 5 accent2
        0xFF9BBB59.toInt(), // 6 accent3
        0xFF8064A2.toInt(), // 7 accent4
        0xFF4BACC6.toInt(), // 8 accent5
        0xFFF79646.toInt(), // 9 accent6
        0xFF0000FF.toInt(), // 10 hlink
        0xFF800080.toInt()  // 11 folHlink
    )

    private data class RawFontDef(
        val family: String = "Sans",
        val sizeSp: Float = 11f,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
        val colorArgb: Int? = null
    )

    private data class RawFillDef(
        val patternType: String = "none",
        val fgColorArgb: Int? = null
    )

    private data class ParsedDxf(
        val fillColorArgb: Int? = null,
        val textColorArgb: Int? = null
    )

    private data class ParsedStyles(
        val xfs: List<SheetCellStyle> = emptyList(),
        val dxfs: List<ParsedDxf> = emptyList()
    )

    private fun parseStylesXml(bytes: ByteArray, themeColors: IntArray): ParsedStyles {
        val doc = parseDom(bytes) ?: return ParsedStyles()

        val indexedPalette = defaultIndexedPalette()
        val indexedNodes = doc.getElementsByTagName("indexedColors")
        if (indexedNodes.length > 0) {
            val rgbColors = (indexedNodes.item(0) as? Element)?.getElementsByTagName("rgbColor")
            if (rgbColors != null && rgbColors.length > 0) {
                for (i in 0 until rgbColors.length) {
                    val el = rgbColors.item(i) as? Element ?: continue
                    parseHexColor(el.getAttribute("rgb"))?.let { indexedPalette[i] = it }
                }
            }
        }

        val numFmts = mutableMapOf<Int, String>()
        val numFmtNodes = doc.getElementsByTagName("numFmt")
        for (i in 0 until numFmtNodes.length) {
            val el = numFmtNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("numFmtId").toIntOrNull() ?: continue
            val code = el.getAttribute("formatCode")
            if (code.isNotBlank()) numFmts[id] = code
        }

        val fonts = mutableListOf<RawFontDef>()
        val fontsParent = firstElementByTag(doc, "fonts")
        if (fontsParent != null) {
            for (el in childElements(fontsParent, "font")) {
                val familyName = firstChildElement(el, "name")?.getAttribute("val").orEmpty()
                val sizeSp = firstChildElement(el, "sz")?.getAttribute("val")?.toFloatOrNull()?.coerceIn(7f, 72f) ?: 11f
                val b = firstChildElement(el, "b")?.let { it.getAttribute("val") != "0" } ?: false
                val itFlag = firstChildElement(el, "i")?.let { it.getAttribute("val") != "0" } ?: false
                val uEl = firstChildElement(el, "u")
                val uFlag = uEl != null && uEl.getAttribute("val") != "none"
                val strikeFlag = firstChildElement(el, "strike")?.let { it.getAttribute("val") != "0" } ?: false
                val color = firstChildElement(el, "color")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                val mappedFamily = when {
                    familyName.contains("Courier", true) || familyName.contains("Mono", true) || familyName.contains("Consolas", true) -> "Monospace"
                    familyName.contains("Times", true) || familyName.contains("Georgia", true) || familyName.contains("Garamond", true) -> "Serif"
                    else -> "Sans"
                }
                fonts.add(RawFontDef(mappedFamily, sizeSp, b, itFlag, uFlag, strikeFlag, color))
            }
        }

        val fills = mutableListOf<RawFillDef>()
        val fillsParent = firstElementByTag(doc, "fills")
        if (fillsParent != null) {
            for (el in childElements(fillsParent, "fill")) {
                val pFill = firstChildElement(el, "patternFill")
                if (pFill != null) {
                    val pType = pFill.getAttribute("patternType").ifBlank { "none" }
                    val fg = firstChildElement(pFill, "fgColor")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                    val bg = firstChildElement(pFill, "bgColor")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                    val effective = when (pType) {
                        "none", "" -> null
                        "solid" -> fg ?: bg
                        else -> fg ?: bg
                    }
                    fills.add(RawFillDef(pType, effective))
                } else {
                    fills.add(RawFillDef())
                }
            }
        }

        val borders = mutableListOf<SheetCellBorders>()
        val bordersParent = firstElementByTag(doc, "borders")
        if (bordersParent != null) {
            for (el in childElements(bordersParent, "border")) {
                fun edge(tag: String): SheetBorderEdge {
                    val sideEl = firstChildElement(el, tag) ?: return SheetBorderEdge()
                    val style = mapOoxmlBorderStyle(sideEl.getAttribute("style"))
                    if (style == SheetBorderStyle.NONE) return SheetBorderEdge()
                    val col = firstChildElement(sideEl, "color")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                        ?: 0xFF000000.toInt()
                    return SheetBorderEdge(style, col)
                }
                borders.add(
                    SheetCellBorders(
                        top = edge("top"),
                        right = edge("right"),
                        bottom = edge("bottom"),
                        left = edge("left")
                    )
                )
            }
        }

        val xfs = mutableListOf<SheetCellStyle>()
        val cellXfsParent = firstElementByTag(doc, "cellXfs")
        if (cellXfsParent != null) {
            childElements(cellXfsParent, "xf").forEachIndexed { idx, el ->
                val numFmtId = el.getAttribute("numFmtId").toIntOrNull() ?: 0
                val fontId = el.getAttribute("fontId").toIntOrNull() ?: 0
                val fillId = el.getAttribute("fillId").toIntOrNull() ?: 0
                val borderId = el.getAttribute("borderId").toIntOrNull() ?: 0

                val f = fonts.getOrNull(fontId) ?: RawFontDef()
                val fl = fills.getOrNull(fillId) ?: RawFillDef()
                val br = borders.getOrNull(borderId) ?: SheetCellBorders()

                val alignEl = firstChildElement(el, "alignment")
                val hAlign = when (alignEl?.getAttribute("horizontal")?.lowercase(Locale.US)) {
                    "left" -> SheetHAlign.LEFT
                    "center", "centercontinuous", "distributed", "justify" -> SheetHAlign.CENTER
                    "right" -> SheetHAlign.RIGHT
                    else -> SheetHAlign.GENERAL
                }
                val vAlign = when (alignEl?.getAttribute("vertical")?.lowercase(Locale.US)) {
                    "top" -> SheetVAlign.TOP
                    "center", "distributed", "justify" -> SheetVAlign.MIDDLE
                    else -> SheetVAlign.BOTTOM
                }
                val wrap = alignEl?.getAttribute("wrapText") == "1" || alignEl?.getAttribute("wrapText") == "true"
                val rotRaw = alignEl?.getAttribute("textRotation")?.toIntOrNull() ?: 0
                val rot = when {
                    rotRaw in 1..90 -> rotRaw
                    rotRaw in 91..180 -> 90 - rotRaw
                    else -> 0
                }
                val indent = alignEl?.getAttribute("indent")?.toIntOrNull()?.coerceIn(0, 10) ?: 0
                val fmtCode = numFmts[numFmtId] ?: SpreadsheetFormatter.resolveBuiltinFormat(numFmtId)

                xfs.add(
                    SheetCellStyle(
                        fontFamily = f.family,
                        fontSizeSp = f.sizeSp,
                        bold = f.bold,
                        italic = f.italic,
                        underline = f.underline,
                        strikethrough = f.strike,
                        textColorArgb = f.colorArgb,
                        fillColorArgb = fl.fgColorArgb,
                        borders = br,
                        hAlign = hAlign,
                        vAlign = vAlign,
                        wrapText = wrap,
                        textRotationDeg = rot,
                        indent = indent,
                        numberFormat = fmtCode,
                        numFmtId = numFmtId,
                        xfIndex = idx
                    )
                )
            }
        }

        val dxfs = mutableListOf<ParsedDxf>()
        val dxfsParent = firstElementByTag(doc, "dxfs")
        if (dxfsParent != null) {
            for (el in childElements(dxfsParent, "dxf")) {
                val textColor = firstChildElement(el, "font")?.let { fEl ->
                    firstChildElement(fEl, "color")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                }
                val fillColor = firstChildElement(el, "fill")?.let { fillEl ->
                    firstChildElement(fillEl, "patternFill")?.let { pf ->
                        firstChildElement(pf, "bgColor")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                            ?: firstChildElement(pf, "fgColor")?.let { resolveColorElement(it, themeColors, indexedPalette) }
                    }
                }
                dxfs.add(ParsedDxf(fillColorArgb = fillColor, textColorArgb = textColor))
            }
        }

        return ParsedStyles(xfs = xfs, dxfs = dxfs)
    }

    private fun resolveColorElement(el: Element, themeColors: IntArray, indexedPalette: IntArray): Int? {
        if (el.getAttribute("auto") == "1") return null
        val rgbAttr = el.getAttribute("rgb")
        val base = when {
            rgbAttr.isNotBlank() -> parseHexColor(rgbAttr)
            el.hasAttribute("theme") -> {
                val tIdx = el.getAttribute("theme").toIntOrNull() ?: return null
                // OOXML theme index mapping: 0=lt1, 1=dk1, 2=lt2, 3=dk2, 4..9=accent1..6, 10=hlink, 11=folHlink
                themeColors.getOrNull(tIdx)
            }
            el.hasAttribute("indexed") -> {
                val iIdx = el.getAttribute("indexed").toIntOrNull() ?: return null
                if (iIdx == 64 || iIdx == 65) null else indexedPalette.getOrNull(iIdx)
            }
            else -> null
        } ?: return null

        val tint = el.getAttribute("tint").toDoubleOrNull()
        return if (tint != null && abs(tint) > 1e-4) applyTint(base, tint) else base
    }

    private fun parseHexColor(hex: String): Int? {
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            6 -> clean.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            8 -> clean.toLongOrNull(16)?.toInt()
            else -> null
        }
    }

    private fun applyTint(argb: Int, tint: Double): Int {
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        fun tintChannel(c: Int): Int {
            val out = if (tint < 0) c * (1.0 + tint) else c + (255.0 - c) * tint
            return out.roundToInt().coerceIn(0, 255)
        }
        return (a shl 24) or (tintChannel(r) shl 16) or (tintChannel(g) shl 8) or tintChannel(b)
    }

    private fun mapOoxmlBorderStyle(raw: String): SheetBorderStyle = when (raw.lowercase(Locale.US)) {
        "", "none" -> SheetBorderStyle.NONE
        "thin", "hair" -> SheetBorderStyle.THIN
        "medium", "mediumdashed", "mediumdashdot", "mediumdashdotdot", "slantdashdot" -> SheetBorderStyle.MEDIUM
        "thick" -> SheetBorderStyle.THICK
        "dashed", "dashdot", "dashdotdot" -> SheetBorderStyle.DASHED
        "dotted" -> SheetBorderStyle.DOTTED
        "double" -> SheetBorderStyle.DOUBLE
        else -> SheetBorderStyle.THIN
    }

    private fun parseSharedStringsSax(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val current = StringBuilder()
        var inSi = false
        var inT = false
        var skipPhonetic = false

        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newSAXParser()
        parser.parse(ByteArrayInputStream(bytes), object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "si" -> { inSi = true; current.clear() }
                    "rPh" -> skipPhonetic = true
                    "t" -> if (inSi && !skipPhonetic) inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inT) current.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "t" -> inT = false
                    "rPh" -> skipPhonetic = false
                    "si" -> {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
        })
        return list
    }

    private data class SharedFormulaMaster(
        val formulaBody: String,
        val baseRow: Int,
        val baseCol: Int
    )

    private fun parseWorksheetSax(
        bytes: ByteArray,
        sheetName: String,
        isHidden: Boolean,
        sourceSheetPath: String,
        sharedStrings: List<String>,
        styles: ParsedStyles,
        sheetRels: Map<String, RelTarget>,
        comments: Map<Long, String>,
        images: List<SheetEmbeddedImage>
    ): SpreadsheetSheet {
        val rowMap = sortedMapOf<Int, MutableMap<Int, String>>()
        val cellStyles = mutableMapOf<Long, SheetCellStyle>()
        val cachedFormulas = mutableMapOf<Long, String>()
        val merges = mutableListOf<CellRange>()
        val colWidths = mutableMapOf<Int, Float>()
        val rowHeights = mutableMapOf<Int, Float>()
        val hiddenCols = mutableSetOf<Int>()
        val hiddenRows = mutableSetOf<Int>()
        val hyperlinks = mutableMapOf<Long, String>()
        val conditionalRules = mutableListOf<ConditionalFormatRule>()

        var defaultColWidthPt = 64f
        var defaultRowHeightPt = 20f
        var frozenRows = 0
        var frozenCols = 0
        var tabColorArgb: Int? = null
        var pageSetup = SheetPageSetup()

        val sharedMasters = mutableMapOf<String, SharedFormulaMaster>()

        var currentRowIdx = 0
        var currentColIdx = 0
        var inCell = false
        var cellType = ""
        var cellXfIdx = -1
        var inF = false
        var inV = false
        var inT = false
        val formulaBuf = StringBuilder()
        val valueBuf = StringBuilder()
        var currentSharedSi: String? = null
        var currentSharedIsMaster = false

        // Conditional formatting parser state
        var activeCfRange: CellRange? = null
        var activeCfType: ConditionalRuleType? = null
        var activeCfDxfId: Int? = null
        var inFormulaCf = false
        val cfFormulaBuf = StringBuilder()

        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newSAXParser()
        parser.parse(ByteArrayInputStream(bytes), object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String, attrs: Attributes?) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "tabColor" -> {
                        val rgb = attrs?.getValue("rgb").orEmpty()
                        parseHexColor(rgb)?.let { tabColorArgb = it }
                    }
                    "sheetFormatPr" -> {
                        attrs?.getValue("defaultColWidth")?.toFloatOrNull()?.let { wChars ->
                            defaultColWidthPt = (wChars * 6.4f).coerceIn(28f, 240f)
                        }
                        attrs?.getValue("defaultRowHeight")?.toFloatOrNull()?.let { hPt ->
                            defaultRowHeightPt = hPt.coerceIn(14f, 120f)
                        }
                    }
                    "pane" -> {
                        val state = attrs?.getValue("state")
                        if (state == "frozen" || state == "frozenSplit") {
                            frozenCols = attrs.getValue("xSplit")?.toDoubleOrNull()?.roundToInt()?.coerceIn(0, 20) ?: 0
                            frozenRows = attrs.getValue("ySplit")?.toDoubleOrNull()?.roundToInt()?.coerceIn(0, 20) ?: 0
                        }
                    }
                    "col" -> {
                        val minCol = (attrs?.getValue("min")?.toIntOrNull() ?: 1) - 1
                        val maxCol = (attrs?.getValue("max")?.toIntOrNull() ?: (minCol + 1)) - 1
                        val wChars = attrs?.getValue("width")?.toFloatOrNull()
                        val custom = attrs?.getValue("customWidth")
                        val hidden = attrs?.getValue("hidden") == "1" || attrs?.getValue("hidden") == "true"
                        val safeMax = minOf(maxCol, 512)
                        for (c in maxOf(0, minCol)..safeMax) {
                            if (wChars != null && (custom != "0" || wChars > 0f)) {
                                colWidths[c] = (wChars * 6.4f).coerceIn(18f, 420f)
                            }
                            if (hidden) hiddenCols.add(c)
                        }
                    }
                    "row" -> {
                        val rAttr = attrs?.getValue("r")?.toIntOrNull()
                        if (rAttr != null) currentRowIdx = (rAttr - 1).coerceAtLeast(0)
                        currentColIdx = 0
                        val ht = attrs?.getValue("ht")?.toFloatOrNull()
                        if (ht != null) rowHeights[currentRowIdx] = ht.coerceIn(12f, 260f)
                        if (attrs?.getValue("hidden") == "1" || attrs?.getValue("hidden") == "true") {
                            hiddenRows.add(currentRowIdx)
                        }
                    }
                    "c" -> {
                        inCell = true
                        cellType = attrs?.getValue("t").orEmpty()
                        cellXfIdx = attrs?.getValue("s")?.toIntOrNull() ?: -1
                        val ref = attrs?.getValue("r").orEmpty()
                        currentColIdx = parseColIndexFromRef(ref) ?: currentColIdx
                        formulaBuf.clear()
                        valueBuf.clear()
                        currentSharedSi = null
                        currentSharedIsMaster = false
                    }
                    "f" -> if (inCell) {
                        inF = true
                        formulaBuf.clear()
                        val fType = attrs?.getValue("t")
                        val si = attrs?.getValue("si")
                        val fRef = attrs?.getValue("ref")
                        if (fType == "shared" && !si.isNullOrBlank()) {
                            currentSharedSi = si
                            currentSharedIsMaster = !fRef.isNullOrBlank()
                        }
                    }
                    "v" -> if (inCell) {
                        inV = true
                        valueBuf.clear()
                    }
                    "t" -> if (inCell && cellType == "inlineStr") {
                        inT = true
                    }
                    "mergeCell" -> {
                        val ref = attrs?.getValue("ref").orEmpty()
                        parseRangeRef(ref)?.let { merges.add(it) }
                    }
                    "hyperlink" -> {
                        val ref = attrs?.getValue("ref").orEmpty()
                        val rId = attrs?.getValue("r:id") ?: attrs?.getValue("id").orEmpty()
                        val loc = attrs?.getValue("location").orEmpty()
                        val url = sheetRels[rId]?.target?.takeIf { it.isNotBlank() } ?: loc
                        val range = parseRangeRef(ref)
                        if (url.isNotBlank() && range != null) {
                            for (r in range.minRow..minOf(range.maxRow, range.minRow + 10)) {
                                for (c in range.minCol..minOf(range.maxCol, range.minCol + 10)) {
                                    hyperlinks[SheetCellKey.of(r, c)] = url
                                }
                            }
                        }
                    }
                    "conditionalFormatting" -> {
                        val sqref = attrs?.getValue("sqref").orEmpty().split(' ').firstOrNull().orEmpty()
                        activeCfRange = parseRangeRef(sqref)
                    }
                    "cfRule" -> if (activeCfRange != null) {
                        val ruleType = attrs?.getValue("type").orEmpty()
                        val op = attrs?.getValue("operator").orEmpty()
                        activeCfDxfId = attrs?.getValue("dxfId")?.toIntOrNull()
                        activeCfType = when {
                            ruleType == "cellIs" && op == "greaterThan" -> ConditionalRuleType.GREATER_THAN
                            ruleType == "cellIs" && op == "lessThan" -> ConditionalRuleType.LESS_THAN
                            ruleType == "cellIs" && op == "equal" -> ConditionalRuleType.EQUAL_TO
                            ruleType == "containsText" -> ConditionalRuleType.TEXT_CONTAINS
                            ruleType == "duplicateValues" -> ConditionalRuleType.DUPLICATES
                            else -> null
                        }
                        cfFormulaBuf.clear()
                    }
                    "formula" -> if (activeCfRange != null && activeCfType != null) {
                        inFormulaCf = true
                        cfFormulaBuf.clear()
                    }
                    "pageMargins" -> {
                        pageSetup = pageSetup.copy(
                            marginLeftIn = attrs?.getValue("left")?.toFloatOrNull() ?: pageSetup.marginLeftIn,
                            marginRightIn = attrs?.getValue("right")?.toFloatOrNull() ?: pageSetup.marginRightIn,
                            marginTopIn = attrs?.getValue("top")?.toFloatOrNull() ?: pageSetup.marginTopIn,
                            marginBottomIn = attrs?.getValue("bottom")?.toFloatOrNull() ?: pageSetup.marginBottomIn
                        )
                    }
                    "pageSetup" -> {
                        val orient = attrs?.getValue("orientation").orEmpty()
                        pageSetup = pageSetup.copy(
                            landscape = orient.equals("landscape", ignoreCase = true),
                            paperSize = attrs?.getValue("paperSize")?.toIntOrNull() ?: pageSetup.paperSize,
                            fitToWidth = attrs?.getValue("fitToWidth")?.toIntOrNull() ?: pageSetup.fitToWidth,
                            fitToHeight = attrs?.getValue("fitToHeight")?.toIntOrNull() ?: pageSetup.fitToHeight
                        )
                    }
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                when {
                    inF -> formulaBuf.append(ch, start, length)
                    inV || inT -> valueBuf.append(ch, start, length)
                    inFormulaCf -> cfFormulaBuf.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "f" -> {
                        inF = false
                        val si = currentSharedSi
                        if (si != null) {
                            val rawBody = formulaBuf.toString()
                            if (currentSharedIsMaster && rawBody.isNotBlank()) {
                                sharedMasters[si] = SharedFormulaMaster(rawBody, currentRowIdx, currentColIdx)
                            } else if (rawBody.isBlank()) {
                                sharedMasters[si]?.let { master ->
                                    val dRow = currentRowIdx - master.baseRow
                                    val dCol = currentColIdx - master.baseCol
                                    formulaBuf.append(shiftFormulaRefs(master.formulaBody, dRow, dCol))
                                }
                            }
                        }
                    }
                    "v" -> inV = false
                    "t" -> inT = false
                    "formula" -> inFormulaCf = false
                    "cfRule" -> {
                        val rng = activeCfRange
                        val typ = activeCfType
                        if (rng != null && typ != null) {
                            val dxf = activeCfDxfId?.let { styles.dxfs.getOrNull(it) }
                            conditionalRules.add(
                                ConditionalFormatRule(
                                    range = rng,
                                    type = typ,
                                    value1 = cfFormulaBuf.toString().trim().removeSurrounding("\""),
                                    fillColorArgb = dxf?.fillColorArgb ?: 0xFFFEE2E2.toInt(),
                                    textColorArgb = dxf?.textColorArgb ?: 0xFF991B1B.toInt()
                                )
                            )
                        }
                        activeCfType = null
                        activeCfDxfId = null
                    }
                    "conditionalFormatting" -> activeCfRange = null
                    "c" -> {
                        val key = SheetCellKey.of(currentRowIdx, currentColIdx)
                        if (cellXfIdx in styles.xfs.indices) {
                            cellStyles[key] = styles.xfs[cellXfIdx]
                        }
                        val fStr = formulaBuf.toString()
                        val vStr = valueBuf.toString()
                        val resolved = when {
                            fStr.isNotBlank() -> {
                                if (vStr.isNotBlank()) cachedFormulas[key] = vStr
                                "=$fStr"
                            }
                            cellType == "s" -> {
                                val idx = vStr.toIntOrNull()
                                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else vStr
                            }
                            cellType == "b" -> if (vStr == "1") "TRUE" else "FALSE"
                            else -> vStr
                        }
                        if (resolved.isNotEmpty() || cellXfIdx in styles.xfs.indices) {
                            val row = rowMap.getOrPut(currentRowIdx) { mutableMapOf() }
                            row[currentColIdx] = resolved
                        }
                        currentColIdx++
                        inCell = false
                    }
                    "row" -> currentRowIdx++
                }
            }
        })

        val maxStyleRow = cellStyles.keys.maxOfOrNull { SheetCellKey.rowOf(it) } ?: 0
        val maxStyleCol = cellStyles.keys.maxOfOrNull { SheetCellKey.colOf(it) } ?: 0
        val maxRow = maxOf(rowMap.keys.maxOrNull() ?: 0, maxStyleRow).coerceAtLeast(1)
        val maxCol = maxOf(rowMap.values.flatMap { it.keys }.maxOrNull() ?: 0, maxStyleCol).coerceAtLeast(2)

        val rows = (0..maxRow).map { r ->
            val cols = rowMap[r] ?: emptyMap()
            (0..maxCol).map { c -> cols[c].orEmpty() }
        }

        return SpreadsheetSheet(
            name = sheetName,
            rows = rows,
            cellStyles = cellStyles,
            cachedFormulas = cachedFormulas,
            merges = merges,
            colWidthsPt = colWidths,
            rowHeightsPt = rowHeights,
            defaultColWidthPt = defaultColWidthPt,
            defaultRowHeightPt = defaultRowHeightPt,
            hiddenRows = hiddenRows,
            hiddenCols = hiddenCols,
            frozenRows = frozenRows,
            frozenCols = frozenCols,
            tabColorArgb = tabColorArgb,
            isHidden = isHidden,
            comments = comments,
            hyperlinks = hyperlinks,
            conditionalRules = conditionalRules,
            images = images,
            pageSetup = pageSetup,
            sourceSheetPath = sourceSheetPath
        )
    }

    private fun resolveCommentsForSheet(
        entries: Map<String, ByteArray>,
        sheetRels: Map<String, RelTarget>,
        baseDir: String
    ): Map<Long, String> {
        val commentRel = sheetRels.values.firstOrNull {
            it.type.endsWith("/comments") || it.target.contains("comments", ignoreCase = true)
        } ?: return emptyMap()
        val path = resolveRelPath(baseDir, commentRel.target)
        val bytes = entries[path] ?: return emptyMap()
        val doc = parseDom(bytes) ?: return emptyMap()
        val map = mutableMapOf<Long, String>()
        val commentNodes = doc.getElementsByTagName("comment")
        for (i in 0 until commentNodes.length) {
            val el = commentNodes.item(i) as? Element ?: continue
            val ref = el.getAttribute("ref")
            val coord = parseCellRef(ref) ?: continue
            val sb = StringBuilder()
            val tNodes = el.getElementsByTagName("t")
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            val txt = sb.toString().trim()
            if (txt.isNotEmpty()) {
                map[SheetCellKey.of(coord.first, coord.second)] = txt
            }
        }
        return map
    }

    private fun resolveImagesForSheet(
        entries: Map<String, ByteArray>,
        sheetRels: Map<String, RelTarget>,
        baseDir: String
    ): List<SheetEmbeddedImage> {
        val drawingRel = sheetRels.values.firstOrNull {
            it.type.endsWith("/drawing") || it.target.contains("drawing", ignoreCase = true)
        } ?: return emptyList()
        val drawingPath = resolveRelPath(baseDir, drawingRel.target)
        val drawingBytes = entries[drawingPath] ?: return emptyList()
        val drawingRels = entries[buildRelsPath(drawingPath)]?.let { parseRelationships(it) } ?: emptyMap()
        val drawingBase = drawingPath.substringBeforeLast('/', "xl/drawings")
        val doc = parseDom(drawingBytes) ?: return emptyList()

        val images = mutableListOf<SheetEmbeddedImage>()
        fun processAnchors(tagName: String) {
            val anchors = doc.getElementsByTagName(tagName)
            for (i in 0 until anchors.length) {
                val anchor = anchors.item(i) as? Element ?: continue
                val fromEl = firstChildElement(anchor, "from") ?: continue
                val toEl = firstChildElement(anchor, "to")
                val fromCol = firstChildElement(fromEl, "col")?.textContent?.trim()?.toIntOrNull() ?: continue
                val fromRow = firstChildElement(fromEl, "row")?.textContent?.trim()?.toIntOrNull() ?: continue
                val toCol = toEl?.let { firstChildElement(it, "col")?.textContent?.trim()?.toIntOrNull() } ?: (fromCol + 3)
                val toRow = toEl?.let { firstChildElement(it, "row")?.textContent?.trim()?.toIntOrNull() } ?: (fromRow + 5)

                val blipNodes = anchor.getElementsByTagName("a:blip").let {
                    if (it.length > 0) it else anchor.getElementsByTagName("blip")
                }
                val blip = blipNodes.item(0) as? Element ?: continue
                val embedId = blip.getAttribute("r:embed").ifBlank {
                    blip.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "embed")
                }
                val mediaTarget = drawingRels[embedId]?.target ?: continue
                val mediaPath = resolveRelPath(drawingBase, mediaTarget)
                val imgBytes = entries[mediaPath] ?: continue
                val mime = when (mediaPath.substringAfterLast('.', "").lowercase(Locale.US)) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "webp" -> "image/webp"
                    else -> "image/png"
                }
                images.add(
                    SheetEmbeddedImage(
                        fromRow = fromRow,
                        fromCol = fromCol,
                        toRow = maxOf(fromRow + 1, toRow),
                        toCol = maxOf(fromCol + 1, toCol),
                        imageBytes = imgBytes,
                        mimeType = mime
                    )
                )
            }
        }
        processAnchors("xdr:twoCellAnchor")
        processAnchors("twoCellAnchor")
        processAnchors("xdr:oneCellAnchor")
        processAnchors("oneCellAnchor")
        return images
    }

    private fun shiftFormulaRefs(formula: String, dRow: Int, dCol: Int): String {
        if (dRow == 0 && dCol == 0) return formula
        val sb = StringBuilder()
        var i = 0
        var inQuotes = false
        val refRegex = Regex("(\\$?)([A-Z]{1,3})(\\$?)(\\d{1,7})")
        while (i < formula.length) {
            val ch = formula[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                sb.append(ch)
                i++
                continue
            }
            if (!inQuotes && (ch == '$' || ch in 'A'..'Z')) {
                val match = refRegex.matchAt(formula, i)
                val prevOk = i == 0 || !formula[i - 1].isLetterOrDigit() && formula[i - 1] != '_'
                val nextIdx = match?.range?.last?.plus(1) ?: i
                val nextOk = nextIdx >= formula.length || (formula[nextIdx] != '(' && !formula[nextIdx].isLetterOrDigit())
                if (match != null && prevOk && nextOk) {
                    val absCol = match.groupValues[1] == "$"
                    val colIdx = parseColIndexFromRef(match.groupValues[2])
                    val absRow = match.groupValues[3] == "$"
                    val rowIdx = match.groupValues[4].toIntOrNull()
                    if (colIdx != null && rowIdx != null) {
                        val newCol = if (absCol) colIdx else (colIdx + dCol).coerceAtLeast(0)
                        val newRow = if (absRow) rowIdx else (rowIdx + dRow).coerceAtLeast(1)
                        sb.append(if (absCol) "$" else "")
                        sb.append(colIndexToLetter(newCol))
                        sb.append(if (absRow) "$" else "")
                        sb.append(newRow)
                        i = nextIdx
                        continue
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    fun parseRangeRef(ref: String): CellRange? {
        val clean = ref.trim()
        if (clean.isEmpty()) return null
        val parts = clean.split(':')
        val start = parseCellRef(parts[0]) ?: return null
        val end = if (parts.size > 1) parseCellRef(parts[1]) ?: start else start
        return CellRange(start.first, start.second, end.first, end.second).normalized()
    }

    fun parseColIndexFromRef(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }.uppercase(Locale.US)
        if (letters.isEmpty() || letters.length > 3) return null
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

    fun evaluateCellDisplay(
        sheet: SpreadsheetSheet,
        row: Int,
        col: Int,
        visited: Set<Pair<Int, Int>> = emptySet()
    ): String = SpreadsheetFormulaEngine.evaluateDisplay(
        sheet = sheet,
        row = row,
        col = col,
        visited = visited
    )

    fun evaluateCellDisplay(
        workbook: SpreadsheetWorkbook,
        sheetIndex: Int,
        row: Int,
        col: Int
    ): String = SpreadsheetFormulaEngine.evaluateDisplay(
        workbook = workbook,
        sheetIndex = sheetIndex,
        row = row,
        col = col
    )

    fun parseCellRef(ref: String): Pair<Int, Int>? {
        val clean = ref.trim().replace("$", "")
        val letters = clean.takeWhile { it.isLetter() }
        val digits = clean.drop(letters.length)
        val col = parseColIndexFromRef(letters) ?: return null
        val row = digits.toIntOrNull()?.minus(1) ?: return null
        return if (row >= 0 && col >= 0) row to col else null
    }

    /**
     * Round-trip OOXML writer preserving styles, number formats, fonts, fills, borders,
     * alignments, column widths, row heights, hidden rows/cols, frozen panes, merged cells,
     * tab colors, hyperlinks, comments, conditional rules, pageSetup, and untouched package entries.
     */
    suspend fun writeXlsx(workbook: SpreadsheetWorkbook, outputFile: File): File = withContext(Dispatchers.IO) {
        val preservedPaths = workbook.originalEntries.keys.filter { path ->
            path != "[Content_Types].xml" &&
                path != "_rels/.rels" &&
                path != "xl/workbook.xml" &&
                path != "xl/_rels/workbook.xml.rels" &&
                path != "xl/styles.xml" &&
                path != "xl/sharedStrings.xml" &&
                path != "xl/calcChain.xml" &&
                !path.startsWith("xl/worksheets/") &&
                !path.startsWith("xl/comments")
        }

        // 1. Collect & deduplicate styles (index 0 = default style)
        val stylePool = mutableListOf(SheetCellStyle())
        val styleToIdx = linkedMapOf<SheetCellStyle, Int>(SheetCellStyle() to 0)
        fun indexOfStyle(style: SheetCellStyle?): Int {
            if (style == null) return 0
            val canonical = style.copy(xfIndex = -1)
            return styleToIdx.getOrPut(canonical) {
                stylePool.add(canonical)
                stylePool.lastIndex
            }
        }
        workbook.sheets.forEach { sheet ->
            sheet.cellStyles.values.forEach { indexOfStyle(it) }
        }

        // 2. Build Styles XML parts
        val stylesXmlResult = buildStylesXml(stylePool)

        // 3. Collect shared strings table across all sheets
        val sharedStrings = mutableListOf<String>()
        val sharedStrIndex = linkedMapOf<String, Int>()
        fun internString(text: String): Int = sharedStrIndex.getOrPut(text) {
            sharedStrings.add(text)
            sharedStrings.lastIndex
        }

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun putBytes(path: String, data: ByteArray) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(data)
                zos.closeEntry()
            }

            fun putXml(path: String, xml: String) = putBytes(path, xml.toByteArray(Charsets.UTF_8))

            preservedPaths.forEach { path ->
                workbook.originalEntries[path]?.let { putBytes(path, it) }
            }

            val hasTheme = preservedPaths.contains("xl/theme/theme1.xml")
            val commentSheetIndices = mutableListOf<Int>()
            workbook.sheets.forEachIndexed { i, sheet ->
                if (sheet.comments.isNotEmpty()) commentSheetIndices.add(i + 1)
            }

            val sheetOverrides = workbook.sheets.indices.joinToString("\n") { i ->
                """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            val commentOverrides = commentSheetIndices.joinToString("\n") { num ->
                """  <Override PartName="/xl/comments$num.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.comments+xml"/>"""
            }
            val themeOverride = if (hasTheme) {
                """  <Override PartName="/xl/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>"""
            } else ""

            putXml(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="png" ContentType="image/png"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Default Extension="jpeg" ContentType="image/jpeg"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
$themeOverride
$sheetOverrides
$commentOverrides
</Types>"""
            )

            putXml(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            var relIdCounter = 1
            val wbRels = buildString {
                workbook.sheets.indices.forEach { i ->
                    append("""  <Relationship Id="rId$relIdCounter" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""" + "\n")
                    relIdCounter++
                }
                append("""  <Relationship Id="rId$relIdCounter" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" + "\n")
                relIdCounter++
                append("""  <Relationship Id="rId$relIdCounter" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>""" + "\n")
                relIdCounter++
                if (hasTheme) {
                    append("""  <Relationship Id="rId$relIdCounter" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""" + "\n")
                }
            }
            putXml(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$wbRels</Relationships>"""
            )

            val sheetsXml = workbook.sheets.mapIndexed { i, s ->
                val stateAttr = if (s.isHidden) """ state="hidden"""" else ""
                """    <sheet name="${escapeXml(s.name)}" sheetId="${i + 1}"$stateAttr r:id="rId${i + 1}"/>"""
            }.joinToString("\n")
            val wbPrXml = if (workbook.date1904) """  <workbookPr date1904="1"/>""" else """  <workbookPr/>"""
            putXml(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
$wbPrXml
  <bookViews><workbookView activeTab="${workbook.activeSheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0))}"/></bookViews>
  <sheets>
$sheetsXml
  </sheets>
</workbook>"""
            )

            putXml("xl/styles.xml", stylesXmlResult)

            // 4. Write each worksheet
            workbook.sheets.forEachIndexed { idx, sheet ->
                val sheetNum = idx + 1
                val sheetRelList = mutableListOf<Triple<String, String, String>>() // id, type, target (+external)
                val hyperlinkRefs = mutableListOf<Pair<String, String>>() // ref, rId
                var localRelIdx = 1

                sheet.hyperlinks.forEach { (key, url) ->
                    val r = SheetCellKey.rowOf(key)
                    val c = SheetCellKey.colOf(key)
                    val rId = "rId${localRelIdx++}"
                    sheetRelList.add(Triple(rId, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink", url))
                    hyperlinkRefs.add("${colIndexToLetter(c)}${r + 1}" to rId)
                }

                if (sheet.comments.isNotEmpty()) {
                    val rId = "rId${localRelIdx++}"
                    sheetRelList.add(Triple(rId, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/comments", "../comments$sheetNum.xml"))
                    val commentsXml = buildString {
                        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n")
                        append("""<comments xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><authors><author>Paperly</author></authors><commentList>""")
                        sheet.comments.forEach { (key, note) ->
                            val r = SheetCellKey.rowOf(key)
                            val c = SheetCellKey.colOf(key)
                            append("""<comment ref="${colIndexToLetter(c)}${r + 1}" authorId="0"><text><t>${escapeXml(note)}</t></text></comment>""")
                        }
                        append("</commentList></comments>")
                    }
                    putXml("xl/comments$sheetNum.xml", commentsXml)
                }

                if (sheetRelList.isNotEmpty()) {
                    val relsXml = buildString {
                        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n")
                        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" + "\n")
                        sheetRelList.forEach { (id, type, target) ->
                            val mode = if (type.endsWith("/hyperlink")) """ TargetMode="External"""" else ""
                            append("""  <Relationship Id="$id" Type="$type" Target="${escapeXml(target)}"$mode/>""" + "\n")
                        }
                        append("</Relationships>")
                    }
                    putXml("xl/worksheets/_rels/sheet$sheetNum.xml.rels", relsXml)
                }

                val sheetPrXml = sheet.tabColorArgb?.let { argb ->
                    """  <sheetPr><tabColor rgb="${argbToHex8(argb)}"/></sheetPr>"""
                } ?: "  <sheetPr/>"

                val paneXml = if (sheet.frozenRows > 0 || sheet.frozenCols > 0) {
                    val topLeft = "${colIndexToLetter(sheet.frozenCols)}${sheet.frozenRows + 1}"
                    val xAttr = if (sheet.frozenCols > 0) """ xSplit="${sheet.frozenCols}"""" else ""
                    val yAttr = if (sheet.frozenRows > 0) """ ySplit="${sheet.frozenRows}"""" else ""
                    val activePane = when {
                        sheet.frozenRows > 0 && sheet.frozenCols > 0 -> "bottomRight"
                        sheet.frozenRows > 0 -> "bottomLeft"
                        else -> "topRight"
                    }
                    """<pane$xAttr$yAttr topLeftCell="$topLeft" activePane="$activePane" state="frozen"/>"""
                } else ""

                val sheetViewsXml = """  <sheetViews><sheetView tabSelected="${if (idx == workbook.activeSheetIndex) 1 else 0}" workbookViewId="0">$paneXml</sheetView></sheetViews>"""

                val colsXml = if (sheet.colWidthsPt.isNotEmpty() || sheet.hiddenCols.isNotEmpty()) {
                    val colIndices = (sheet.colWidthsPt.keys + sheet.hiddenCols).toSortedSet()
                    buildString {
                        append("  <cols>\n")
                        colIndices.forEach { cIdx ->
                            val wChars = ((sheet.colWidthsPt[cIdx] ?: sheet.defaultColWidthPt) / 6.4f).coerceIn(2f, 80f)
                            val hidAttr = if (cIdx in sheet.hiddenCols) """ hidden="1"""" else ""
                            append("""    <col min="${cIdx + 1}" max="${cIdx + 1}" width="${String.format(Locale.US, "%.2f", wChars)}" customWidth="1"$hidAttr/>""" + "\n")
                        }
                        append("  </cols>\n")
                    }
                } else ""

                val maxRowCount = maxOf(
                    sheet.rows.size,
                    (sheet.cellStyles.keys.maxOfOrNull { SheetCellKey.rowOf(it) } ?: -1) + 1
                )
                val rowsXml = buildString {
                    for (rIdx in 0 until maxRowCount) {
                        val rowList = sheet.rows.getOrNull(rIdx).orEmpty()
                        val styledCols = sheet.cellStyles.keys
                            .filter { SheetCellKey.rowOf(it) == rIdx }
                            .map { SheetCellKey.colOf(it) }
                        val maxC = maxOf(rowList.size - 1, styledCols.maxOrNull() ?: -1)
                        val customH = sheet.rowHeightsPt[rIdx]
                        val isHidRow = rIdx in sheet.hiddenRows
                        if (maxC < 0 && customH == null && !isHidRow) continue

                        val htAttr = customH?.let { """ ht="${String.format(Locale.US, "%.1f", it)}" customHeight="1"""" } ?: ""
                        val hidAttr = if (isHidRow) """ hidden="1"""" else ""
                        append("<row r=\"${rIdx + 1}\"$htAttr$hidAttr>")
                        for (cIdx in 0..maxC) {
                            val raw = rowList.getOrNull(cIdx).orEmpty()
                            val key = SheetCellKey.of(rIdx, cIdx)
                            val style = sheet.cellStyles[key]
                            val sIdx = indexOfStyle(style)
                            val sAttr = if (sIdx > 0) " s=\"$sIdx\"" else ""
                            if (raw.isEmpty() && sIdx == 0) continue

                            val ref = "${colIndexToLetter(cIdx)}${rIdx + 1}"
                            when {
                                raw.startsWith("=") -> {
                                    val evaluatedRaw = SpreadsheetFormulaEngine.evaluateRaw(
                                        workbook = workbook,
                                        sheetIndex = idx,
                                        row = rIdx,
                                        col = cIdx
                                    )
                                    val isNum = evaluatedRaw.toDoubleOrNull() != null
                                    val tAttr = if (isNum) "" else " t=\"str\""
                                    append("<c r=\"$ref\"$sAttr$tAttr><f>${escapeXml(raw.drop(1))}</f><v>${escapeXml(evaluatedRaw)}</v></c>")
                                }
                                raw.equals("TRUE", true) || raw.equals("FALSE", true) -> {
                                    append("<c r=\"$ref\"$sAttr t=\"b\"><v>${if (raw.equals("TRUE", true)) "1" else "0"}</v></c>")
                                }
                                raw.toDoubleOrNull() != null && raw.isNotBlank() && style?.numberFormat != "@" -> {
                                    append("<c r=\"$ref\"$sAttr><v>${escapeXml(raw)}</v></c>")
                                }
                                raw.isNotEmpty() -> {
                                    val sstIdx = internString(raw)
                                    append("<c r=\"$ref\"$sAttr t=\"s\"><v>$sstIdx</v></c>")
                                }
                                else -> {
                                    append("<c r=\"$ref\"$sAttr/>")
                                }
                            }
                        }
                        append("</row>\n")
                    }
                }

                val mergesXml = if (sheet.merges.isNotEmpty()) {
                    buildString {
                        append("""  <mergeCells count="${sheet.merges.size}">""" + "\n")
                        sheet.merges.forEach { m ->
                            val r1 = m.minRow + 1
                            val r2 = m.maxRow + 1
                            val ref = "${colIndexToLetter(m.minCol)}$r1:${colIndexToLetter(m.maxCol)}$r2"
                            append("""    <mergeCell ref="$ref"/>""" + "\n")
                        }
                        append("  </mergeCells>\n")
                    }
                } else ""

                val hyperlinksXml = if (hyperlinkRefs.isNotEmpty()) {
                    buildString {
                        append("  <hyperlinks>\n")
                        hyperlinkRefs.forEach { (ref, rId) ->
                            append("""    <hyperlink ref="$ref" r:id="$rId"/>""" + "\n")
                        }
                        append("  </hyperlinks>\n")
                    }
                } else ""

                val orient = if (sheet.pageSetup.landscape) "landscape" else "portrait"
                val pageXml = """  <pageMargins left="${sheet.pageSetup.marginLeftIn}" right="${sheet.pageSetup.marginRightIn}" top="${sheet.pageSetup.marginTopIn}" bottom="${sheet.pageSetup.marginBottomIn}" header="0.3" footer="0.3"/>
  <pageSetup paperSize="${sheet.pageSetup.paperSize}" orientation="$orient" fitToWidth="${sheet.pageSetup.fitToWidth}" fitToHeight="${sheet.pageSetup.fitToHeight}"/>"""

                val fmtPr = """  <sheetFormatPr defaultColWidth="${String.format(Locale.US, "%.2f", sheet.defaultColWidthPt / 6.4f)}" defaultRowHeight="${String.format(Locale.US, "%.1f", sheet.defaultRowHeightPt)}"/>"""

                putXml(
                    "xl/worksheets/sheet$sheetNum.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
$sheetPrXml
$sheetViewsXml
$fmtPr
$colsXml  <sheetData>
$rowsXml  </sheetData>
$mergesXml$hyperlinksXml$pageXml
</worksheet>"""
                )
            }

            // 5. Write sharedStrings.xml after collecting all strings
            val sstXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n")
                append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">""" + "\n")
                sharedStrings.forEach { s ->
                    val preserve = if (s.startsWith(" ") || s.endsWith(" ")) """ xml:space="preserve"""" else ""
                    append("<si><t$preserve>${escapeXml(s)}</t></si>\n")
                }
                append("</sst>")
            }
            putXml("xl/sharedStrings.xml", sstXml)
        }
        outputFile
    }

    private fun buildStylesXml(stylePool: List<SheetCellStyle>): String {
        val customNumFmts = linkedMapOf<String, Int>()
        var nextCustomFmtId = 164

        fun resolveNumFmtId(style: SheetCellStyle): Int {
            val fmt = style.numberFormat
            if (fmt.isNullOrBlank()) return style.numFmtId
            val builtinMatch = (0..49).firstOrNull { SpreadsheetFormatter.resolveBuiltinFormat(it) == fmt }
            if (builtinMatch != null) return builtinMatch
            return customNumFmts.getOrPut(fmt) { nextCustomFmtId++ }
        }

        data class FontKey(
            val family: String, val sizeSp: Float, val bold: Boolean, val italic: Boolean,
            val underline: Boolean, val strike: Boolean, val colorArgb: Int?
        )
        val fonts = mutableListOf(FontKey("Sans", 11f, false, false, false, false, null))
        val fontMap = linkedMapOf(fonts[0] to 0)

        data class FillKey(val fillArgb: Int?)
        val fills = mutableListOf(FillKey(null), FillKey(-1)) // 0=none, 1=gray125 reserved
        val fillMap = linkedMapOf(FillKey(null) to 0)

        val borders = mutableListOf(SheetCellBorders())
        val borderMap = linkedMapOf(SheetCellBorders() to 0)

        val xfLines = mutableListOf<String>()
        stylePool.forEach { style ->
            val fmtId = resolveNumFmtId(style)
            val fKey = FontKey(
                style.fontFamily, style.fontSizeSp, style.bold, style.italic,
                style.underline, style.strikethrough, style.textColorArgb
            )
            val fontId = fontMap.getOrPut(fKey) { fonts.add(fKey); fonts.lastIndex }
            val fillId = if (style.fillColorArgb == null) 0 else fillMap.getOrPut(FillKey(style.fillColorArgb)) {
                fills.add(FillKey(style.fillColorArgb))
                fills.lastIndex
            }
            val borderId = borderMap.getOrPut(style.borders) {
                borders.add(style.borders)
                borders.lastIndex
            }

            val hAttr = when (style.hAlign) {
                SheetHAlign.GENERAL -> ""
                SheetHAlign.LEFT -> """ horizontal="left""""
                SheetHAlign.CENTER -> """ horizontal="center""""
                SheetHAlign.RIGHT -> """ horizontal="right""""
            }
            val vAttr = when (style.vAlign) {
                SheetVAlign.TOP -> """ vertical="top""""
                SheetVAlign.MIDDLE -> """ vertical="center""""
                SheetVAlign.BOTTOM -> ""
            }
            val wrapAttr = if (style.wrapText) """ wrapText="1"""" else ""
            val indentAttr = if (style.indent > 0) """ indent="${style.indent}"""" else ""
            val rotVal = when {
                style.textRotationDeg > 0 -> style.textRotationDeg
                style.textRotationDeg < 0 -> 90 - style.textRotationDeg
                else -> 0
            }
            val rotAttr = if (rotVal != 0) """ textRotation="$rotVal"""" else ""
            val alignXml = if (hAttr.isNotEmpty() || vAttr.isNotEmpty() || wrapAttr.isNotEmpty() || indentAttr.isNotEmpty() || rotAttr.isNotEmpty()) {
                "<alignment$hAttr$vAttr$wrapAttr$indentAttr$rotAttr/>"
            } else ""

            val applyAlign = if (alignXml.isNotEmpty()) """ applyAlignment="1"""" else ""
            val applyNum = if (fmtId != 0) """ applyNumberFormat="1"""" else ""
            val applyFont = if (fontId != 0) """ applyFont="1"""" else ""
            val applyFill = if (fillId != 0) """ applyFill="1"""" else ""
            val applyBorder = if (borderId != 0) """ applyBorder="1"""" else ""

            xfLines.add("""    <xf numFmtId="$fmtId" fontId="$fontId" fillId="$fillId" borderId="$borderId" xfId="0"$applyNum$applyFont$applyFill$applyBorder$applyAlign>$alignXml</xf>""")
        }

        val numFmtsXml = if (customNumFmts.isNotEmpty()) {
            buildString {
                append("""  <numFmts count="${customNumFmts.size}">""" + "\n")
                customNumFmts.forEach { (code, id) ->
                    append("""    <numFmt numFmtId="$id" formatCode="${escapeXml(code)}"/>""" + "\n")
                }
                append("  </numFmts>\n")
            }
        } else ""

        val fontsXml = buildString {
            append("""  <fonts count="${fonts.size}">""" + "\n")
            fonts.forEach { f ->
                val ooxmlName = when (f.family) {
                    "Monospace" -> "Courier New"
                    "Serif" -> "Times New Roman"
                    else -> "Calibri"
                }
                append("    <font>")
                if (f.bold) append("<b/>")
                if (f.italic) append("<i/>")
                if (f.underline) append("<u/>")
                if (f.strike) append("<strike/>")
                append("""<sz val="${String.format(Locale.US, "%.1f", f.sizeSp)}"/>""")
                f.colorArgb?.let { append("""<color rgb="${argbToHex8(it)}"/>""") }
                append("""<name val="$ooxmlName"/></font>""" + "\n")
            }
            append("  </fonts>\n")
        }

        val fillsXml = buildString {
            append("""  <fills count="${fills.size}">""" + "\n")
            fills.forEachIndexed { i, fill ->
                when {
                    i == 0 -> append("""    <fill><patternFill patternType="none"/></fill>""" + "\n")
                    i == 1 -> append("""    <fill><patternFill patternType="gray125"/></fill>""" + "\n")
                    else -> {
                        val rgb = argbToHex8(fill.fillArgb ?: 0xFFFFFFFF.toInt())
                        append("""    <fill><patternFill patternType="solid"><fgColor rgb="$rgb"/><bgColor indexed="64"/></patternFill></fill>""" + "\n")
                    }
                }
            }
            append("  </fills>\n")
        }

        val bordersXml = buildString {
            fun sideXml(tag: String, e: SheetBorderEdge): String {
                if (e.style == SheetBorderStyle.NONE) return "<$tag/>"
                val stName = when (e.style) {
                    SheetBorderStyle.THIN -> "thin"
                    SheetBorderStyle.MEDIUM -> "medium"
                    SheetBorderStyle.THICK -> "thick"
                    SheetBorderStyle.DASHED -> "dashed"
                    SheetBorderStyle.DOTTED -> "dotted"
                    SheetBorderStyle.DOUBLE -> "double"
                    SheetBorderStyle.NONE -> "none"
                }
                return """<$tag style="$stName"><color rgb="${argbToHex8(e.colorArgb)}"/></$tag>"""
            }
            append("""  <borders count="${borders.size}">""" + "\n")
            borders.forEach { b ->
                append("    <border>${sideXml("left", b.left)}${sideXml("right", b.right)}${sideXml("top", b.top)}${sideXml("bottom", b.bottom)}<diagonal/></border>\n")
            }
            append("  </borders>\n")
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
$numFmtsXml$fontsXml$fillsXml$bordersXml  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="${xfLines.size}">
${xfLines.joinToString("\n")}
  </cellXfs>
</styleSheet>"""
    }

    private fun argbToHex8(argb: Int): String = String.format(Locale.US, "%08X", argb)

    fun exportToCsv(sheet: SpreadsheetSheet, delimiter: CsvDelimiter): String {
        val sep = delimiter.char
        return sheet.rows.joinToString("\n") { row ->
            row.joinToString(sep.toString()) { cell ->
                if (cell.contains(sep) || cell.contains('"') || cell.contains('\n')) {
                    "\"${cell.replace("\"", "\"\"")}\""
                } else {
                    cell
                }
            }
        }
    }

    fun exportToJson(sheet: SpreadsheetSheet): String {
        val rows = sheet.rows
        if (rows.isEmpty()) return "[]"
        val headers = rows.first().mapIndexed { i, h -> h.ifBlank { "col_${i + 1}" } }
        val elements = mutableListOf<JsonObject>()
        for (r in 1 until rows.size) {
            val map = linkedMapOf<String, JsonPrimitive>()
            headers.forEachIndexed { cIdx, h ->
                map[h] = JsonPrimitive(evaluateCellDisplay(sheet, r, cIdx))
            }
            elements.add(JsonObject(map))
        }
        val prettyJson = Json { prettyPrint = true }
        return prettyJson.encodeToString(JsonArray.serializer(), JsonArray(elements))
    }

    suspend fun exportToPdf(sheet: SpreadsheetSheet, outputFile: File): File =
        exportToPdf(SpreadsheetWorkbook(sheets = listOf(sheet)), outputFile)

    suspend fun exportToPdf(workbook: SpreadsheetWorkbook, outputFile: File): File = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        var pageNum = 0

        workbook.sheets.forEachIndexed { sheetIdx, sheet ->
            val landscape = sheet.pageSetup.landscape || (sheet.rows.maxOfOrNull { it.size } ?: 0) > 6
            val pageWidth = if (landscape) 842 else 595
            val pageHeight = if (landscape) 595 else 842
            val margin = 28f
            val usableWidth = pageWidth - margin * 2

            val visibleCols = (0 until (sheet.rows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1))
                .filter { it !in sheet.hiddenCols }
                .take(20)
                .ifEmpty { listOf(0) }

            val rawColWidths = visibleCols.map { cIdx ->
                sheet.colWidthsPt[cIdx] ?: estimateAutoColWidth(workbook, sheetIdx, cIdx)
            }
            val totalRaw = rawColWidths.sum().coerceAtLeast(1f)
            val scale = (usableWidth / totalRaw).coerceAtMost(1.35f)
            val colWidths = rawColWidths.map { (it * scale).coerceAtLeast(24f) }

            val colStartX = mutableMapOf<Int, Float>()
            var runX = margin
            visibleCols.forEachIndexed { i, cIdx ->
                colStartX[cIdx] = runX
                runX += colWidths[i]
            }

            // Build merge lookup: slave -> master, master -> CellRange
            val mergeMasterFor = HashMap<Long, CellRange>()
            val mergeSlaves = HashSet<Long>()
            sheet.merges.forEach { m ->
                val norm = m.normalized()
                mergeMasterFor[SheetCellKey.of(norm.minRow, norm.minCol)] = norm
                for (r in norm.minRow..norm.maxRow) {
                    for (c in norm.minCol..norm.maxCol) {
                        if (r != norm.minRow || c != norm.minCol) {
                            mergeSlaves.add(SheetCellKey.of(r, c))
                        }
                    }
                }
            }

            var page: PdfDocument.Page? = null
            var y = margin

            fun beginPage() {
                page?.let { pdf.finishPage(it) }
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                y = margin
                if (workbook.sheets.size > 1 || sheet.name.isNotBlank()) {
                    val titlePaint = TextPaint().apply {
                        color = Color.parseColor("#C4501B")
                        textSize = 11f
                        typeface = Typeface.DEFAULT_BOLD
                        isAntiAlias = true
                    }
                    page!!.canvas.drawText(sheet.name.ifBlank { "Sheet ${sheetIdx + 1}" }, margin, y + 10f, titlePaint)
                    y += 18f
                }
            }
            beginPage()

            val fillPaint = Paint()
            val borderPaint = Paint().apply { style = Paint.Style.STROKE }

            for (rIdx in sheet.rows.indices) {
                if (rIdx in sheet.hiddenRows) continue

                var rowHeight = sheet.rowHeightsPt[rIdx] ?: sheet.defaultRowHeightPt
                val cellDraws = mutableListOf<Triple<Int, Float, StaticLayout>>() // cIdx, width, layout

                visibleCols.forEachIndexed { idxInVis, cIdx ->
                    val key = SheetCellKey.of(rIdx, cIdx)
                    if (key in mergeSlaves) return@forEachIndexed
                    val merge = mergeMasterFor[key]
                    val spanW = if (merge != null) {
                        visibleCols.indices
                            .filter { visibleCols[it] in merge.minCol..merge.maxCol }
                            .sumOf { colWidths[it].toDouble() }
                            .toFloat()
                    } else {
                        colWidths[idxInVis]
                    }.coerceAtLeast(24f)

                    val style = sheet.cellStyles[key]
                    val display = evaluateCellDisplay(workbook, sheetIdx, rIdx, cIdx)
                    val tp = buildPdfTextPaint(style)
                    val textW = (spanW - 6f).toInt().coerceAtLeast(10)
                    val isNumeric = display.replace(",", "").replace("%", "").replace("$", "").toDoubleOrNull() != null
                    val hAlign = when (style?.hAlign ?: SheetHAlign.GENERAL) {
                        SheetHAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                        SheetHAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                        SheetHAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
                        SheetHAlign.GENERAL -> if (isNumeric) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                    }
                    val layout = StaticLayout.Builder.obtain(display, 0, display.length, tp, textW)
                        .setAlignment(hAlign)
                        .setMaxLines(if (style?.wrapText == true) 12 else 1)
                        .build()
                    if (merge == null && style?.wrapText == true) {
                        rowHeight = maxOf(rowHeight, layout.height + 6f)
                    }
                    cellDraws.add(Triple(cIdx, spanW, layout))
                }

                if (y + rowHeight > pageHeight - margin) {
                    beginPage()
                }

                val canvas = page!!.canvas
                visibleCols.forEachIndexed { idxInVis, cIdx ->
                    val key = SheetCellKey.of(rIdx, cIdx)
                    if (key in mergeSlaves) return@forEachIndexed
                    val x = colStartX[cIdx] ?: return@forEachIndexed
                    val merge = mergeMasterFor[key]
                    val drawW = if (merge != null) {
                        visibleCols.indices
                            .filter { visibleCols[it] in merge.minCol..merge.maxCol }
                            .sumOf { colWidths[it].toDouble() }
                            .toFloat()
                    } else colWidths[idxInVis]

                    val style = sheet.cellStyles[key]
                    val bg = style?.fillColorArgb
                    if (bg != null) {
                        fillPaint.color = bg
                        canvas.drawRect(x, y, x + drawW, y + rowHeight, fillPaint)
                    }

                    // Faint gridline + explicit borders
                    borderPaint.color = Color.parseColor("#E5E7EB")
                    borderPaint.strokeWidth = 0.4f
                    borderPaint.pathEffect = null
                    canvas.drawRect(x, y, x + drawW, y + rowHeight, borderPaint)

                    val borders = style?.borders
                    if (borders != null && borders.hasAny) {
                        drawPdfBorderEdge(canvas, borderPaint, borders.top, x, y, x + drawW, y)
                        drawPdfBorderEdge(canvas, borderPaint, borders.bottom, x, y + rowHeight, x + drawW, y + rowHeight)
                        drawPdfBorderEdge(canvas, borderPaint, borders.left, x, y, x, y + rowHeight)
                        drawPdfBorderEdge(canvas, borderPaint, borders.right, x + drawW, y, x + drawW, y + rowHeight)
                    }
                }

                cellDraws.forEach { (cIdx, spanW, layout) ->
                    val x = colStartX[cIdx] ?: return@forEach
                    val style = sheet.cellStyles[SheetCellKey.of(rIdx, cIdx)]
                    val yOffset = when (style?.vAlign ?: SheetVAlign.BOTTOM) {
                        SheetVAlign.TOP -> 3f
                        SheetVAlign.MIDDLE -> ((rowHeight - layout.height) / 2f).coerceAtLeast(2f)
                        SheetVAlign.BOTTOM -> (rowHeight - layout.height - 3f).coerceAtLeast(2f)
                    }
                    canvas.save()
                    canvas.clipRect(x, y, x + spanW, y + rowHeight)
                    canvas.translate(x + 3f, y + yOffset)
                    layout.draw(canvas)
                    canvas.restore()
                }
                y += rowHeight
            }
            page?.let { pdf.finishPage(it); page = null }
        }

        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        outputFile
    }

    fun renderSheetPageBitmap(
        workbook: SpreadsheetWorkbook,
        sheetIndex: Int,
        maxWidthPx: Int = 1440,
        maxHeightPx: Int = 1800
    ): Bitmap {
        val sheet = workbook.sheets.getOrElse(sheetIndex) { workbook.sheets.first() }
        val visibleCols = (0 until (sheet.rows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1))
            .filter { it !in sheet.hiddenCols }
            .take(18)
            .ifEmpty { listOf(0) }

        val colWidths = visibleCols.map { cIdx ->
            sheet.colWidthsPt[cIdx] ?: estimateAutoColWidth(workbook, sheetIndex, cIdx)
        }
        val totalContentW = colWidths.sum().coerceAtLeast(120f)
        val rowCount = sheet.rows.size.coerceAtMost(80)
        val rowHeights = (0 until rowCount).map { r ->
            if (r in sheet.hiddenRows) 0f else (sheet.rowHeightsPt[r] ?: sheet.defaultRowHeightPt)
        }
        val totalContentH = rowHeights.sum().coerceAtLeast(60f)

        val scale = (maxWidthPx.toFloat() / totalContentW).coerceIn(0.6f, 3.0f)
        val outW = (totalContentW * scale).roundToInt().coerceIn(320, maxWidthPx)
        val outH = (totalContentH * scale).roundToInt().coerceIn(240, maxHeightPx)

        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.scale(scale, scale)

        val colStartX = HashMap<Int, Float>()
        var rx = 0f
        visibleCols.forEachIndexed { idx, cIdx ->
            colStartX[cIdx] = rx
            rx += colWidths[idx]
        }

        val fillPaint = Paint()
        val borderPaint = Paint().apply { style = Paint.Style.STROKE }

        var y = 0f
        for (rIdx in 0 until rowCount) {
            val rh = rowHeights[rIdx]
            if (rh <= 0f) continue
            visibleCols.forEachIndexed { idx, cIdx ->
                val x = colStartX[cIdx] ?: return@forEachIndexed
                val cw = colWidths[idx]
                val key = SheetCellKey.of(rIdx, cIdx)
                val style = sheet.cellStyles[key]
                style?.fillColorArgb?.let { bg ->
                    fillPaint.color = bg
                    canvas.drawRect(x, y, x + cw, y + rh, fillPaint)
                }
                borderPaint.color = Color.parseColor("#E5E7EB")
                borderPaint.strokeWidth = 0.5f
                borderPaint.pathEffect = null
                canvas.drawRect(x, y, x + cw, y + rh, borderPaint)

                val display = evaluateCellDisplay(workbook, sheetIndex, rIdx, cIdx)
                if (display.isNotEmpty()) {
                    val tp = buildPdfTextPaint(style)
                    val layout = StaticLayout.Builder.obtain(display, 0, display.length, tp, (cw - 6f).toInt().coerceAtLeast(10))
                        .setMaxLines(if (style?.wrapText == true) 6 else 1)
                        .build()
                    canvas.save()
                    canvas.clipRect(x, y, x + cw, y + rh)
                    canvas.translate(x + 3f, y + ((rh - layout.height) / 2f).coerceAtLeast(1f))
                    layout.draw(canvas)
                    canvas.restore()
                }
            }
            y += rh
        }
        return bmp
    }

    private fun estimateAutoColWidth(workbook: SpreadsheetWorkbook, sheetIdx: Int, colIdx: Int): Float {
        val sheet = workbook.sheets[sheetIdx]
        var maxChars = 4
        for (r in 0 until minOf(sheet.rows.size, 60)) {
            val len = evaluateCellDisplay(workbook, sheetIdx, r, colIdx).length
            if (len > maxChars) maxChars = len
        }
        return (maxChars.coerceIn(4, 24) * 5.6f + 10f)
    }

    private fun buildPdfTextPaint(style: SheetCellStyle?): TextPaint {
        val family = when (style?.fontFamily) {
            "Serif" -> Typeface.SERIF
            "Monospace" -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        val tfStyle = when {
            style?.bold == true && style.italic -> Typeface.BOLD_ITALIC
            style?.bold == true -> Typeface.BOLD
            style?.italic == true -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return TextPaint().apply {
            color = style?.textColorArgb ?: Color.parseColor("#111827")
            textSize = (style?.fontSizeSp ?: 10f).coerceIn(7f, 24f)
            typeface = Typeface.create(family, tfStyle)
            isUnderlineText = style?.underline == true
            isStrikeThruText = style?.strikethrough == true
            isAntiAlias = true
        }
    }

    private fun drawPdfBorderEdge(
        canvas: Canvas,
        paint: Paint,
        edge: SheetBorderEdge,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float
    ) {
        if (edge.style == SheetBorderStyle.NONE) return
        paint.color = edge.colorArgb
        paint.strokeWidth = when (edge.style) {
            SheetBorderStyle.MEDIUM -> 1.5f
            SheetBorderStyle.THICK -> 2.4f
            else -> 0.8f
        }
        paint.pathEffect = when (edge.style) {
            SheetBorderStyle.DASHED -> DashPathEffect(floatArrayOf(4f, 3f), 0f)
            SheetBorderStyle.DOTTED -> DashPathEffect(floatArrayOf(1.5f, 2f), 0f)
            else -> null
        }
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun normalizeRows(raw: List<List<String>>): List<List<String>> {
        if (raw.isEmpty()) return listOf(listOf("", "", ""), listOf("", "", ""))
        val maxCols = (raw.maxOfOrNull { it.size } ?: 3).coerceAtLeast(3)
        return raw.map { row ->
            if (row.size == maxCols) row else row + List(maxCols - row.size) { "" }
        }
    }

    private fun parseDom(bytes: ByteArray): org.w3c.dom.Document? = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }.getOrNull()

    private fun firstElementByTag(doc: org.w3c.dom.Document, tag: String): Element? {
        val list = doc.getElementsByTagName(tag)
        return if (list.length > 0) list.item(0) as? Element else null
    }

    private fun childElements(parent: Element, localName: String): List<Element> {
        val result = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val el = node as Element
                val name = el.localName ?: el.tagName.substringAfter(':')
                if (name == localName) result.add(el)
            }
        }
        return result
    }

    private fun firstChildElement(parent: Element, localName: String): Element? =
        childElements(parent, localName).firstOrNull()

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun defaultIndexedPalette(): IntArray = intArrayOf(
        0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt(),
        0xFF0000FF.toInt(), 0xFFFFFF00.toInt(), 0xFFFF00FF.toInt(), 0xFF00FFFF.toInt(),
        0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt(),
        0xFF0000FF.toInt(), 0xFFFFFF00.toInt(), 0xFFFF00FF.toInt(), 0xFF00FFFF.toInt(),
        0xFF800000.toInt(), 0xFF008000.toInt(), 0xFF000080.toInt(), 0xFF808000.toInt(),
        0xFF800080.toInt(), 0xFF008080.toInt(), 0xFFC0C0C0.toInt(), 0xFF808080.toInt(),
        0xFF9999FF.toInt(), 0xFF993366.toInt(), 0xFFFFFFCC.toInt(), 0xFFCCFFFF.toInt(),
        0xFF660066.toInt(), 0xFFFF8080.toInt(), 0xFF0066CC.toInt(), 0xFFCCCCFF.toInt(),
        0xFF000080.toInt(), 0xFFFF00FF.toInt(), 0xFFFFFF00.toInt(), 0xFF00FFFF.toInt(),
        0xFF800080.toInt(), 0xFF800000.toInt(), 0xFF008080.toInt(), 0xFF0000FF.toInt(),
        0xFF00CCFF.toInt(), 0xFFCCFFFF.toInt(), 0xFFCCFFCC.toInt(), 0xFFFFFF99.toInt(),
        0xFF99CCFF.toInt(), 0xFFFF99CC.toInt(), 0xFFCC99FF.toInt(), 0xFFFFCC99.toInt(),
        0xFF3366FF.toInt(), 0xFF33CCCC.toInt(), 0xFF99CC00.toInt(), 0xFFFFCC00.toInt(),
        0xFFFF9900.toInt(), 0xFFFF6600.toInt(), 0xFF666699.toInt(), 0xFF969696.toInt(),
        0xFF003366.toInt(), 0xFF339966.toInt(), 0xFF003300.toInt(), 0xFF333300.toInt(),
        0xFF993300.toInt(), 0xFF993366.toInt(), 0xFF333399.toInt(), 0xFF333333.toInt(),
        0xFF000000.toInt()
    )
}

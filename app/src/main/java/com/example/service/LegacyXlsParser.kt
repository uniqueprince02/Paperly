package com.example.service

import com.example.model.CellRange
import com.example.model.SheetBorderEdge
import com.example.model.SheetBorderStyle
import com.example.model.SheetCellBorders
import com.example.model.SheetCellKey
import com.example.model.SheetCellStyle
import com.example.model.SheetHAlign
import com.example.model.SheetVAlign
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-Kotlin reader for legacy binary Excel (.xls / OLE2 BIFF8) workbooks.
 * Extracts OLE2 Workbook/Book stream and parses fonts, formats, XFs, palette,
 * SST shared strings, cell values, cached formulas, RPN formula text, column widths,
 * row heights, merged regions, frozen panes, hyperlinks, and sheet tabs.
 */
object LegacyXlsParser {

    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
    )

    private const val FREE_SECT = -1
    private const val END_OF_CHAIN = -2
    private val LATIN1: Charset = Charset.forName("windows-1252")

    // BIFF8 Record Types
    private const val REC_BOF = 0x0809
    private const val REC_EOF = 0x000A
    private const val REC_FILEPASS = 0x002F
    private const val REC_DATEMODE = 0x0022
    private const val REC_FONT = 0x0031
    private const val REC_CONTINUE = 0x003C
    private const val REC_PANE = 0x0041
    private const val REC_COLINFO = 0x007D
    private const val REC_BOUNDSHEET = 0x0085
    private const val REC_PALETTE = 0x0092
    private const val REC_MULRK = 0x00BD
    private const val REC_MULBLANK = 0x00BE
    private const val REC_XF = 0x00E0
    private const val REC_MERGECELLS = 0x00E5
    private const val REC_SST = 0x00FC
    private const val REC_LABELSST = 0x00FD
    private const val REC_HLINK = 0x01B8
    private const val REC_BLANK = 0x0201
    private const val REC_NUMBER = 0x0203
    private const val REC_LABEL = 0x0204
    private const val REC_BOOLERR = 0x0205
    private const val REC_STRING = 0x0207
    private const val REC_ROW = 0x0208
    private const val REC_WINDOW2 = 0x023E
    private const val REC_RK = 0x027E
    private const val REC_FORMAT = 0x041E
    private const val REC_FORMULA = 0x0006
    private const val REC_RSTRING = 0x00D6

    private data class BiffRecord(
        val offset: Int,
        val id: Int,
        val data: ByteArray,
        val rawSlices: List<ByteArray>
    )

    private data class BoundSheetInfo(
        val name: String,
        val bofOffset: Int,
        val isHidden: Boolean,
        val isWorksheet: Boolean
    )

    private data class XlsFont(
        val sizeSp: Float = 11f,
        val family: String = "Sans",
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
        val colorIdx: Int = 0x7FFF
    )

    fun isOle2Xls(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 512) return false
        val header = ByteArray(8)
        file.inputStream().use { inp ->
            if (inp.read(header) < 8) return false
        }
        return header.contentEquals(OLE2_MAGIC)
    }

    fun isOle2Bytes(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        for (i in 0 until 8) {
            if (bytes[i] != OLE2_MAGIC[i]) return false
        }
        return true
    }

    suspend fun parse(file: File): SpreadsheetWorkbook = parseBytes(file.readBytes())

    fun parseBytes(fileBytes: ByteArray): SpreadsheetWorkbook {
        if (!isOle2Bytes(fileBytes)) {
            throw IllegalStateException("File is not a valid legacy .xls OLE2 workbook.")
        }
        val wbStream = extractWorkbookStream(fileBytes)
            ?: throw IllegalStateException("Legacy .xls Workbook stream was not found.")
        return parseBiffStream(wbStream)
    }

    private fun extractWorkbookStream(bytes: ByteArray): ByteArray? {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val sectorShift = buf.getShort(0x1E).toInt() and 0xFFFF
        val sectorSize = 1 shl sectorShift
        val miniShift = buf.getShort(0x20).toInt() and 0xFFFF
        val miniSectorSize = 1 shl miniShift
        val fatCount = buf.getInt(0x2C)
        val firstDirSector = buf.getInt(0x30)
        val miniCutoff = buf.getInt(0x38)
        val firstMiniFatSector = buf.getInt(0x3C)
        val miniFatCount = buf.getInt(0x40)
        var difatSector = buf.getInt(0x44)
        val difatCount = buf.getInt(0x48)

        fun sectorOffset(sectorId: Int): Int = (sectorId + 1) * sectorSize

        val fatSectorIds = mutableListOf<Int>()
        for (i in 0 until 109) {
            if (fatSectorIds.size >= fatCount) break
            val sec = buf.getInt(0x4C + i * 4)
            if (sec >= 0) fatSectorIds.add(sec)
        }
        var difatLoops = 0
        while (difatSector >= 0 && difatLoops < difatCount + 4 && fatSectorIds.size < fatCount) {
            val off = sectorOffset(difatSector)
            if (off + sectorSize > bytes.size) break
            val entriesPerSec = (sectorSize / 4) - 1
            for (i in 0 until entriesPerSec) {
                if (fatSectorIds.size >= fatCount) break
                val sec = buf.getInt(off + i * 4)
                if (sec >= 0) fatSectorIds.add(sec)
            }
            difatSector = buf.getInt(off + entriesPerSec * 4)
            difatLoops++
        }

        val intsPerSec = sectorSize / 4
        val fat = IntArray(fatSectorIds.size * intsPerSec) { END_OF_CHAIN }
        fatSectorIds.forEachIndexed { fIdx, secId ->
            val off = sectorOffset(secId)
            if (off + sectorSize <= bytes.size) {
                for (i in 0 until intsPerSec) {
                    fat[fIdx * intsPerSec + i] = buf.getInt(off + i * 4)
                }
            }
        }

        fun readSectorChain(startSec: Int, expectedSize: Int = Int.MAX_VALUE): ByteArray {
            if (startSec < 0) return ByteArray(0)
            val out = ByteArrayOutputStream()
            var sec = startSec
            val visited = HashSet<Int>()
            while (sec >= 0 && sec < fat.size && visited.add(sec) && out.size() < expectedSize) {
                val off = sectorOffset(sec)
                if (off < 0 || off + sectorSize > bytes.size) break
                val remain = expectedSize - out.size()
                out.write(bytes, off, minOf(sectorSize, remain))
                sec = fat[sec]
            }
            return out.toByteArray()
        }

        val dirBytes = readSectorChain(firstDirSector)
        val entryCount = dirBytes.size / 128
        var rootStartSec = FREE_SECT
        var rootSize = 0
        var targetStartSec = FREE_SECT
        var targetSize = 0
        var foundPriority = 0 // 2 = Workbook, 1 = Book

        for (i in 0 until entryCount) {
            val base = i * 128
            val nameLen = (ByteBuffer.wrap(dirBytes, base + 0x40, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF)
            val charBytes = (nameLen - 2).coerceIn(0, 62)
            val entryName = String(dirBytes, base, charBytes, Charsets.UTF_16LE)
            val type = dirBytes[base + 0x42].toInt() and 0xFF
            val startSec = ByteBuffer.wrap(dirBytes, base + 0x74, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val streamSize = ByteBuffer.wrap(dirBytes, base + 0x78, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (type == 5) { // Root Entry
                rootStartSec = startSec
                rootSize = streamSize
            } else if (type == 2) {
                if (entryName.equals("Workbook", ignoreCase = true) && foundPriority < 2) {
                    targetStartSec = startSec
                    targetSize = streamSize
                    foundPriority = 2
                } else if (entryName.equals("Book", ignoreCase = true) && foundPriority < 1) {
                    targetStartSec = startSec
                    targetSize = streamSize
                    foundPriority = 1
                }
            }
        }

        if (targetStartSec < 0 || targetSize <= 0) return null
        if (targetSize >= miniCutoff || firstMiniFatSector < 0 || rootStartSec < 0) {
            return readSectorChain(targetStartSec, targetSize)
        }

        val miniStream = readSectorChain(rootStartSec, rootSize)
        val miniFatBytes = readSectorChain(firstMiniFatSector, miniFatCount * sectorSize)
        val miniFatBuf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
        val miniFat = IntArray(miniFatBytes.size / 4) { idx -> miniFatBuf.getInt(idx * 4) }

        val out = ByteArrayOutputStream()
        var sec = targetStartSec
        val visited = HashSet<Int>()
        while (sec >= 0 && sec < miniFat.size && visited.add(sec) && out.size() < targetSize) {
            val off = sec * miniSectorSize
            if (off + miniSectorSize > miniStream.size) break
            val remain = targetSize - out.size()
            out.write(miniStream, off, minOf(miniSectorSize, remain))
            sec = miniFat[sec]
        }
        return out.toByteArray()
    }

    private fun parseBiffStream(stream: ByteArray): SpreadsheetWorkbook {
        val records = readRecordsWithContinue(stream)
        if (records.any { it.id == REC_FILEPASS }) {
            throw IllegalStateException("Password-protected .xls workbooks cannot be opened without removing the password first.")
        }

        var date1904 = false
        val palette = defaultBiffPalette()
        val fonts = mutableListOf<XlsFont>()
        val formats = mutableMapOf<Int, String>()
        val styles = mutableListOf<SheetCellStyle>()
        val boundSheets = mutableListOf<BoundSheetInfo>()
        var sstStrings: List<String> = emptyList()

        // Parse Workbook Globals up to first REC_EOF
        for (rec in records) {
            if (rec.id == REC_EOF) break
            when (rec.id) {
                REC_DATEMODE -> if (rec.data.size >= 2) {
                    date1904 = u16(rec.data, 0) == 1
                }
                REC_PALETTE -> if (rec.data.size >= 2) {
                    val count = u16(rec.data, 0)
                    for (i in 0 until count) {
                        val pos = 2 + i * 4
                        if (pos + 4 <= rec.data.size) {
                            val r = rec.data[pos].toInt() and 0xFF
                            val g = rec.data[pos + 1].toInt() and 0xFF
                            val b = rec.data[pos + 2].toInt() and 0xFF
                            palette[8 + i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    }
                }
                REC_FONT -> {
                    // BIFF8 reserves font index 4 as unused
                    if (fonts.size == 4) fonts.add(XlsFont())
                    fonts.add(parseFontRecord(rec.data))
                }
                REC_FORMAT -> if (rec.data.size >= 5) {
                    val fmtIdx = u16(rec.data, 0)
                    val fmtStr = readBiff8UnicodeString(rec.data, 2).first
                    if (fmtStr.isNotBlank()) formats[fmtIdx] = fmtStr
                }
                REC_XF -> {
                    styles.add(parseXfRecord(rec.data, fonts, formats, palette))
                }
                REC_BOUNDSHEET -> if (rec.data.size >= 8) {
                    val bofOffset = s32(rec.data, 0)
                    val visibility = rec.data[4].toInt() and 0x03
                    val sheetType = rec.data[5].toInt() and 0xFF
                    val name = readBiff8ShortUnicodeString(rec.data, 6)
                    boundSheets.add(
                        BoundSheetInfo(
                            name = name.ifBlank { "Sheet${boundSheets.size + 1}" },
                            bofOffset = bofOffset,
                            isHidden = visibility != 0,
                            isWorksheet = sheetType == 0x00
                        )
                    )
                }
                REC_SST -> {
                    sstStrings = parseSstSlices(rec.rawSlices)
                }
            }
        }

        val worksheets = boundSheets.filter { it.isWorksheet }
        if (worksheets.isEmpty()) {
            // Single-sheet fallback scan from second BOF
            val secondBof = records.drop(1).firstOrNull { it.id == REC_BOF }
            if (secondBof != null) {
                val sheet = parseWorksheetSubstream(
                    records = records.filter { it.offset >= secondBof.offset },
                    name = "Sheet1",
                    isHidden = false,
                    styles = styles,
                    sstStrings = sstStrings
                )
                return SpreadsheetWorkbook(
                    sheets = listOf(sheet),
                    activeSheetIndex = 0,
                    freezeHeaderRow = sheet.frozenRows > 0,
                    date1904 = date1904,
                    sourceFormat = "xls"
                )
            }
            throw IllegalStateException("No worksheets found inside legacy .xls file.")
        }

        val sheets = worksheets.map { info ->
            val startIdx = records.indexOfFirst { it.offset >= info.bofOffset }.coerceAtLeast(0)
            val sub = mutableListOf<BiffRecord>()
            for (i in startIdx until records.size) {
                sub.add(records[i])
                if (records[i].id == REC_EOF && i > startIdx) break
            }
            parseWorksheetSubstream(
                records = sub,
                name = info.name,
                isHidden = info.isHidden,
                styles = styles,
                sstStrings = sstStrings
            )
        }

        val firstVisible = sheets.indexOfFirst { !it.isHidden }.coerceAtLeast(0)
        return SpreadsheetWorkbook(
            sheets = sheets,
            activeSheetIndex = firstVisible,
            freezeHeaderRow = sheets.getOrNull(firstVisible)?.frozenRows?.let { it > 0 } ?: false,
            date1904 = date1904,
            sourceFormat = "xls"
        )
    }

    private fun parseWorksheetSubstream(
        records: List<BiffRecord>,
        name: String,
        isHidden: Boolean,
        styles: List<SheetCellStyle>,
        sstStrings: List<String>
    ): SpreadsheetSheet {
        val cellMap = sortedMapOf<Int, MutableMap<Int, String>>()
        val cellStyles = mutableMapOf<Long, SheetCellStyle>()
        val cachedFormulas = mutableMapOf<Long, String>()
        val merges = mutableListOf<CellRange>()
        val colWidths = mutableMapOf<Int, Float>()
        val rowHeights = mutableMapOf<Int, Float>()
        val hiddenCols = mutableSetOf<Int>()
        val hiddenRows = mutableSetOf<Int>()
        val hyperlinks = mutableMapOf<Long, String>()
        var frozenRows = 0
        var frozenCols = 0
        var freezeFlag = false
        var lastFormulaCoord: Pair<Int, Int>? = null

        fun setCell(r: Int, c: Int, xfIdx: Int, value: String?) {
            if (xfIdx in styles.indices) {
                cellStyles[SheetCellKey.of(r, c)] = styles[xfIdx]
            }
            if (value != null) {
                cellMap.getOrPut(r) { mutableMapOf() }[c] = value
            }
        }

        for (rec in records) {
            val d = rec.data
            when (rec.id) {
                REC_COLINFO -> if (d.size >= 10) {
                    val colFirst = u16(d, 0)
                    val colLast = u16(d, 2)
                    val colWidthUnits = u16(d, 4) // 1/256 char width
                    val grbit = u16(d, 8)
                    val widthPt = ((colWidthUnits / 256f) * 6.2f).coerceIn(18f, 380f)
                    val colHidden = (grbit and 0x0001) != 0
                    for (c in colFirst..minOf(colLast, 512)) {
                        colWidths[c] = widthPt
                        if (colHidden) hiddenCols.add(c)
                    }
                }
                REC_ROW -> if (d.size >= 14) {
                    val r = u16(d, 0)
                    val rawH = u16(d, 6)
                    val grbit = u16(d, 12)
                    val zeroHeight = (grbit and 0x0020) != 0
                    val unsynced = (grbit and 0x0040) != 0
                    if (zeroHeight) hiddenRows.add(r)
                    if ((rawH and 0x8000) == 0 && (unsynced || rawH != 0)) {
                        rowHeights[r] = ((rawH and 0x7FFF) / 20f).coerceIn(12f, 240f)
                    }
                }
                REC_LABELSST -> if (d.size >= 10) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    val sstIdx = s32(d, 6)
                    val text = sstStrings.getOrNull(sstIdx).orEmpty()
                    setCell(r, c, xf, text)
                }
                REC_LABEL, REC_RSTRING -> if (d.size >= 8) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    val text = readBiff8UnicodeString(d, 6).first
                    setCell(r, c, xf, text)
                }
                REC_NUMBER -> if (d.size >= 14) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    val num = f64(d, 6)
                    setCell(r, c, xf, SpreadsheetFormatter.formatGeneralNumber(num))
                }
                REC_RK -> if (d.size >= 10) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    val num = decodeRk(s32(d, 6))
                    setCell(r, c, xf, SpreadsheetFormatter.formatGeneralNumber(num))
                }
                REC_MULRK -> if (d.size >= 10) {
                    val r = u16(d, 0)
                    val firstCol = u16(d, 2)
                    val lastCol = u16(d, d.size - 2)
                    var pos = 4
                    var c = firstCol
                    while (pos + 6 <= d.size - 2 && c <= lastCol) {
                        val xf = u16(d, pos)
                        val num = decodeRk(s32(d, pos + 2))
                        setCell(r, c, xf, SpreadsheetFormatter.formatGeneralNumber(num))
                        pos += 6
                        c++
                    }
                }
                REC_BLANK -> if (d.size >= 6) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    setCell(r, c, xf, null)
                }
                REC_MULBLANK -> if (d.size >= 8) {
                    val r = u16(d, 0)
                    val firstCol = u16(d, 2)
                    val lastCol = u16(d, d.size - 2)
                    var pos = 4
                    var c = firstCol
                    while (pos + 2 <= d.size - 2 && c <= lastCol) {
                        val xf = u16(d, pos)
                        setCell(r, c, xf, null)
                        pos += 2
                        c++
                    }
                }
                REC_BOOLERR -> if (d.size >= 8) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    val v = d[6].toInt() and 0xFF
                    val isErr = (d[7].toInt() and 0xFF) == 1
                    val txt = if (isErr) biffErrorString(v) else if (v != 0) "TRUE" else "FALSE"
                    setCell(r, c, xf, txt)
                }
                REC_FORMULA -> if (d.size >= 22) {
                    val r = u16(d, 0)
                    val c = u16(d, 2)
                    val xf = u16(d, 4)
                    val cachedVal = decodeFormulaCachedValue(d)
                    val cce = u16(d, 20)
                    val formulaText = if (cce > 0 && 22 + cce <= d.size) {
                        decodeSimpleRpn(d, 22, cce)
                    } else null
                    val key = SheetCellKey.of(r, c)
                    if (cachedVal != null) {
                        cachedFormulas[key] = cachedVal
                    }
                    if (!formulaText.isNullOrBlank()) {
                        setCell(r, c, xf, "=$formulaText")
                    } else {
                        setCell(r, c, xf, cachedVal ?: "")
                    }
                    lastFormulaCoord = r to c
                }
                REC_STRING -> {
                    val coord = lastFormulaCoord
                    if (coord != null && d.size >= 3) {
                        val txt = readBiff8UnicodeString(d, 0).first
                        val key = SheetCellKey.of(coord.first, coord.second)
                        cachedFormulas[key] = txt
                        val existing = cellMap[coord.first]?.get(coord.second).orEmpty()
                        if (!existing.startsWith("=")) {
                            cellMap.getOrPut(coord.first) { mutableMapOf() }[coord.second] = txt
                        }
                    }
                    lastFormulaCoord = null
                }
                REC_MERGECELLS -> if (d.size >= 2) {
                    val count = u16(d, 0)
                    for (i in 0 until count) {
                        val pos = 2 + i * 8
                        if (pos + 8 <= d.size) {
                            val r1 = u16(d, pos)
                            val r2 = u16(d, pos + 2)
                            val c1 = u16(d, pos + 4)
                            val c2 = u16(d, pos + 6)
                            merges.add(CellRange(r1, c1, r2, c2).normalized())
                        }
                    }
                }
                REC_WINDOW2 -> if (d.size >= 2) {
                    val options = u16(d, 0)
                    freezeFlag = (options and 0x0008) != 0
                }
                REC_PANE -> if (d.size >= 4) {
                    val x = u16(d, 0)
                    val y = u16(d, 2)
                    frozenCols = x.coerceAtMost(20)
                    frozenRows = y.coerceAtMost(20)
                }
                REC_HLINK -> if (d.size >= 32) {
                    val r1 = u16(d, 0)
                    val r2 = u16(d, 2)
                    val c1 = u16(d, 4)
                    val c2 = u16(d, 6)
                    val url = extractAsciiOrUtf16Url(d)
                    if (!url.isNullOrBlank()) {
                        for (r in r1..minOf(r2, r1 + 10)) {
                            for (c in c1..minOf(c2, c1 + 10)) {
                                hyperlinks[SheetCellKey.of(r, c)] = url
                            }
                        }
                    }
                }
            }
        }

        if (!freezeFlag) {
            frozenRows = 0
            frozenCols = 0
        }

        val maxStyleRow = cellStyles.keys.maxOfOrNull { SheetCellKey.rowOf(it) } ?: 0
        val maxStyleCol = cellStyles.keys.maxOfOrNull { SheetCellKey.colOf(it) } ?: 0
        val maxRow = maxOf(cellMap.keys.maxOrNull() ?: 0, maxStyleRow).coerceAtLeast(1)
        val maxCol = maxOf(cellMap.values.flatMap { it.keys }.maxOrNull() ?: 0, maxStyleCol).coerceAtLeast(2)

        val rows = (0..maxRow).map { r ->
            val cols = cellMap[r] ?: emptyMap()
            (0..maxCol).map { c -> cols[c].orEmpty() }
        }

        return SpreadsheetSheet(
            name = name,
            rows = rows,
            cellStyles = cellStyles,
            cachedFormulas = cachedFormulas,
            merges = merges,
            colWidthsPt = colWidths,
            rowHeightsPt = rowHeights,
            hiddenRows = hiddenRows,
            hiddenCols = hiddenCols,
            frozenRows = frozenRows,
            frozenCols = frozenCols,
            isHidden = isHidden,
            hyperlinks = hyperlinks
        )
    }

    private fun readRecordsWithContinue(stream: ByteArray): List<BiffRecord> {
        val result = mutableListOf<BiffRecord>()
        var pos = 0
        var activeSlices: MutableList<ByteArray>? = null
        var activeJoined: ByteArrayOutputStream? = null
        var activeId = 0
        var activeOffset = 0

        fun flushActive() {
            val joined = activeJoined
            val slices = activeSlices
            if (joined != null && slices != null) {
                result.add(BiffRecord(activeOffset, activeId, joined.toByteArray(), slices))
            }
            activeSlices = null
            activeJoined = null
        }

        while (pos + 4 <= stream.size) {
            val recId = u16(stream, pos)
            val recLen = u16(stream, pos + 2)
            val bodyStart = pos + 4
            if (bodyStart + recLen > stream.size) break
            val slice = stream.copyOfRange(bodyStart, bodyStart + recLen)
            if (recId == REC_CONTINUE && activeJoined != null && activeSlices != null) {
                activeSlices!!.add(slice)
                activeJoined!!.write(slice)
            } else {
                flushActive()
                activeOffset = pos
                activeId = recId
                activeSlices = mutableListOf(slice)
                activeJoined = ByteArrayOutputStream(recLen).apply { write(slice) }
            }
            pos = bodyStart + recLen
        }
        flushActive()
        return result
    }

    /**
     * Decodes BIFF8 SST across original + CONTINUE record slices (handles mid-string encoding flips).
     */
    private fun parseSstSlices(slices: List<ByteArray>): List<String> {
        if (slices.isEmpty() || slices[0].size < 8) return emptyList()
        val uniqueCount = s32(slices[0], 4).coerceIn(0, 250_000)
        val out = ArrayList<String>(uniqueCount)

        var sliceIdx = 0
        var pos = 8

        fun currentSlice(): ByteArray = slices[sliceIdx]

        fun ensureBytes(needed: Int): Boolean {
            if (sliceIdx >= slices.size) return false
            if (pos + needed <= currentSlice().size) return true
            return false
        }

        fun nextSliceAt(newPos: Int = 0): Boolean {
            sliceIdx++
            pos = newPos
            return sliceIdx < slices.size
        }

        fun readU8(): Int {
            if (pos >= currentSlice().size && !nextSliceAt(0)) return 0
            return currentSlice()[pos++].toInt() and 0xFF
        }

        fun readU16(): Int {
            if (pos + 2 > currentSlice().size && !nextSliceAt(0)) return 0
            val v = u16(currentSlice(), pos)
            pos += 2
            return v
        }

        fun readS32(): Int {
            if (pos + 4 > currentSlice().size && !nextSliceAt(0)) return 0
            val v = s32(currentSlice(), pos)
            pos += 4
            return v
        }

        for (item in 0 until uniqueCount) {
            if (sliceIdx >= slices.size) break
            if (!ensureBytes(3)) {
                if (!nextSliceAt(0) || currentSlice().size < 3) break
            }
            val charCount = readU16()
            var flags = readU8()
            var isUtf16 = (flags and 0x01) != 0
            val hasAsian = (flags and 0x04) != 0
            val hasRich = (flags and 0x08) != 0
            val richRuns = if (hasRich) readU16() else 0
            val asianBytes = if (hasAsian) readS32() else 0

            val sb = StringBuilder(charCount)
            var remaining = charCount
            while (remaining > 0 && sliceIdx < slices.size) {
                val slice = currentSlice()
                val availBytes = slice.size - pos
                if (availBytes <= 0) {
                    if (!nextSliceAt(0)) break
                    val contFlags = readU8()
                    isUtf16 = (contFlags and 0x01) != 0
                    continue
                }
                val bytesPerChar = if (isUtf16) 2 else 1
                val canReadChars = minOf(remaining, availBytes / bytesPerChar)
                if (canReadChars == 0) {
                    if (!nextSliceAt(0)) break
                    val contFlags = readU8()
                    isUtf16 = (contFlags and 0x01) != 0
                    continue
                }
                val byteLen = canReadChars * bytesPerChar
                val chunk = if (isUtf16) {
                    String(slice, pos, byteLen, Charsets.UTF_16LE)
                } else {
                    String(slice, pos, byteLen, LATIN1)
                }
                sb.append(chunk)
                pos += byteLen
                remaining -= canReadChars
            }
            out.add(sb.toString())

            // Skip formatting runs + asian phonetic bytes safely across slices
            var extraBytes = richRuns * 4 + asianBytes
            while (extraBytes > 0 && sliceIdx < slices.size) {
                val avail = currentSlice().size - pos
                if (avail <= 0) {
                    if (!nextSliceAt(0)) break
                    continue
                }
                val skip = minOf(extraBytes, avail)
                pos += skip
                extraBytes -= skip
            }
        }
        return out
    }

    private fun parseFontRecord(d: ByteArray): XlsFont {
        if (d.size < 16) return XlsFont()
        val heightTwips = u16(d, 0)
        val grbit = u16(d, 2)
        val colorIdx = u16(d, 4)
        val weight = u16(d, 6)
        val underlineByte = d[10].toInt() and 0xFF
        val familyCode = d[11].toInt() and 0xFF
        val fontName = readBiff8ShortUnicodeString(d, 14)
        val mappedFamily = when {
            fontName.contains("Courier", true) || fontName.contains("Mono", true) || familyCode == 3 -> "Monospace"
            fontName.contains("Times", true) || fontName.contains("Georgia", true) || familyCode == 1 -> "Serif"
            else -> "Sans"
        }
        return XlsFont(
            sizeSp = (heightTwips / 20f).coerceIn(7f, 48f),
            family = mappedFamily,
            bold = weight >= 650,
            italic = (grbit and 0x02) != 0,
            strike = (grbit and 0x08) != 0,
            underline = underlineByte != 0,
            colorIdx = colorIdx
        )
    }

    private fun parseXfRecord(
        d: ByteArray,
        fonts: List<XlsFont>,
        formats: Map<Int, String>,
        palette: Map<Int, Int>
    ): SheetCellStyle {
        if (d.size < 20) return SheetCellStyle()
        val fontIdx = u16(d, 0)
        val numFmtIdx = u16(d, 2)
        val alignByte = d[6].toInt() and 0xFF
        val rotByte = d[7].toInt() and 0xFF
        val indentByte = d[8].toInt() and 0xFF
        val borderLo = s32(d, 10)
        val borderHi = s32(d, 14)
        val fillWord = u16(d, 18)

        val font = fonts.getOrNull(fontIdx) ?: XlsFont()
        val hAlign = when (alignByte and 0x07) {
            1 -> SheetHAlign.LEFT
            2, 6 -> SheetHAlign.CENTER
            3 -> SheetHAlign.RIGHT
            else -> SheetHAlign.GENERAL
        }
        val wrapText = (alignByte and 0x08) != 0
        val vAlign = when ((alignByte ushr 4) and 0x07) {
            0 -> SheetVAlign.TOP
            1 -> SheetVAlign.MIDDLE
            else -> SheetVAlign.BOTTOM
        }
        val rotDeg = when (rotByte) {
            in 1..90 -> rotByte
            in 91..180 -> 90 - rotByte
            else -> 0
        }
        val indent = indentByte and 0x0F

        val leftStyle = mapBiffBorderStyle(borderLo and 0x0F)
        val rightStyle = mapBiffBorderStyle((borderLo ushr 4) and 0x0F)
        val topStyle = mapBiffBorderStyle((borderLo ushr 8) and 0x0F)
        val bottomStyle = mapBiffBorderStyle((borderLo ushr 12) and 0x0F)
        val leftColorIdx = (borderLo ushr 16) and 0x7F
        val rightColorIdx = (borderLo ushr 23) and 0x7F
        val topColorIdx = borderHi and 0x7F
        val bottomColorIdx = (borderHi ushr 7) and 0x7F

        val pattern = (borderHi ushr 26) and 0x3F
        val fgColorIdx = fillWord and 0x7F
        val fillArgb = if (pattern == 1) resolvePaletteColor(fgColorIdx, palette) else null

        val customFmt = formats[numFmtIdx] ?: SpreadsheetFormatter.resolveBuiltinFormat(numFmtIdx)
        val textArgb = if (font.colorIdx == 0x7FFF || font.colorIdx == 64 || font.colorIdx == 8) null
        else resolvePaletteColor(font.colorIdx, palette)

        return SheetCellStyle(
            fontFamily = font.family,
            fontSizeSp = font.sizeSp,
            bold = font.bold,
            italic = font.italic,
            underline = font.underline,
            strikethrough = font.strike,
            textColorArgb = textArgb,
            fillColorArgb = fillArgb,
            borders = SheetCellBorders(
                top = SheetBorderEdge(topStyle, resolvePaletteColor(topColorIdx, palette) ?: 0xFF000000.toInt()),
                right = SheetBorderEdge(rightStyle, resolvePaletteColor(rightColorIdx, palette) ?: 0xFF000000.toInt()),
                bottom = SheetBorderEdge(bottomStyle, resolvePaletteColor(bottomColorIdx, palette) ?: 0xFF000000.toInt()),
                left = SheetBorderEdge(leftStyle, resolvePaletteColor(leftColorIdx, palette) ?: 0xFF000000.toInt())
            ),
            hAlign = hAlign,
            vAlign = vAlign,
            wrapText = wrapText,
            textRotationDeg = rotDeg,
            indent = indent,
            numberFormat = customFmt,
            numFmtId = numFmtIdx
        )
    }

    private fun mapBiffBorderStyle(code: Int): SheetBorderStyle = when (code) {
        0 -> SheetBorderStyle.NONE
        1 -> SheetBorderStyle.THIN
        2 -> SheetBorderStyle.MEDIUM
        3, 9, 11 -> SheetBorderStyle.DASHED
        4, 7 -> SheetBorderStyle.DOTTED
        5 -> SheetBorderStyle.THICK
        6 -> SheetBorderStyle.DOUBLE
        else -> SheetBorderStyle.THIN
    }

    private fun resolvePaletteColor(idx: Int, palette: Map<Int, Int>): Int? {
        if (idx == 0x7FFF || idx == 64 || idx == 65) return null
        return palette[idx] ?: defaultBiffPalette()[idx]
    }

    private fun decodeFormulaCachedValue(d: ByteArray): String? {
        if (d.size < 14) return null
        val b0 = d[6].toInt() and 0xFF
        val b6 = d[12].toInt() and 0xFF
        val b7 = d[13].toInt() and 0xFF
        if (b6 == 0xFF && b7 == 0xFF) {
            return when (b0) {
                0 -> null // Followed by STRING record
                1 -> if ((d[8].toInt() and 0xFF) != 0) "TRUE" else "FALSE"
                2 -> biffErrorString(d[8].toInt() and 0xFF)
                3 -> ""
                else -> null
            }
        }
        val num = f64(d, 6)
        return SpreadsheetFormatter.formatGeneralNumber(num)
    }

    /**
     * Decodes common BIFF8 RPN expressions (binary ops, refs, areas, SUM/AVERAGE/COUNT/MIN/MAX/IF/ROUND).
     */
    private fun decodeSimpleRpn(d: ByteArray, start: Int, len: Int): String? {
        val stack = ArrayDeque<String>()
        var pos = start
        val end = minOf(d.size, start + len)
        try {
            while (pos < end) {
                val ptg = d[pos++].toInt() and 0xFF
                val base = if (ptg >= 0x20) (ptg and 0x1F) or (ptg and 0x60).let { if (ptg >= 0x40) (ptg - 0x20) else ptg } else ptg
                val normalized = when {
                    ptg in 0x40..0x5F -> ptg - 0x20
                    ptg in 0x60..0x7F -> ptg - 0x40
                    else -> ptg
                }
                when (normalized) {
                    0x03 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a+$b") }
                    0x04 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a-$b") }
                    0x05 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a*$b") }
                    0x06 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a/$b") }
                    0x07 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a^$b") }
                    0x08 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a&$b") }
                    0x09 -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a<$b") }
                    0x0A -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a<=$b") }
                    0x0B -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a=$b") }
                    0x0C -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a>=$b") }
                    0x0D -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a>$b") }
                    0x0E -> { val b = stack.removeLast(); val a = stack.removeLast(); stack.addLast("$a<>$b") }
                    0x12 -> { val a = stack.removeLast(); stack.addLast("+$a") }
                    0x13 -> { val a = stack.removeLast(); stack.addLast("-$a") }
                    0x14 -> { val a = stack.removeLast(); stack.addLast("$a%") }
                    0x15 -> { val a = stack.removeLast(); stack.addLast("($a)") }
                    0x16 -> stack.addLast("")
                    0x17 -> {
                        if (pos + 2 > end) return null
                        val cch = d[pos++].toInt() and 0xFF
                        val utf16 = (d[pos++].toInt() and 0x01) != 0
                        val bytesNeed = cch * (if (utf16) 2 else 1)
                        if (pos + bytesNeed > end) return null
                        val str = if (utf16) String(d, pos, bytesNeed, Charsets.UTF_16LE) else String(d, pos, bytesNeed, LATIN1)
                        pos += bytesNeed
                        stack.addLast("\"${str.replace("\"", "\"\"")}\"")
                    }
                    0x19 -> { // PtgAttr
                        if (pos + 3 > end) return null
                        val grbit = d[pos].toInt() and 0xFF
                        val wAttr = u16(d, pos + 1)
                        pos += 3
                        if ((grbit and 0x10) != 0 && stack.isNotEmpty()) {
                            val a = stack.removeLast()
                            stack.addLast("SUM($a)")
                        } else if ((grbit and 0x04) != 0) {
                            pos += (wAttr + 1) * 2
                        }
                    }
                    0x1D -> { if (pos >= end) return null; stack.addLast(if ((d[pos++].toInt() and 0xFF) != 0) "TRUE" else "FALSE") }
                    0x1E -> { if (pos + 2 > end) return null; stack.addLast(u16(d, pos).toString()); pos += 2 }
                    0x1F -> { if (pos + 8 > end) return null; stack.addLast(SpreadsheetFormatter.formatGeneralNumber(f64(d, pos))); pos += 8 }
                    0x21, 0x22 -> {
                        val hasArgCount = normalized == 0x22
                        val argc: Int
                        val iftab: Int
                        if (hasArgCount) {
                            if (pos + 3 > end) return null
                            argc = d[pos].toInt() and 0x7F
                            iftab = u16(d, pos + 1) and 0x7FFF
                            pos += 3
                        } else {
                            if (pos + 2 > end) return null
                            iftab = u16(d, pos) and 0x7FFF
                            pos += 2
                            argc = fixedBiffFuncArgCount(iftab) ?: return null
                        }
                        val fnName = biffFuncName(iftab) ?: return null
                        if (stack.size < argc) return null
                        val args = ArrayList<String>(argc)
                        repeat(argc) { args.add(0, stack.removeLast()) }
                        stack.addLast("$fnName(${args.joinToString(",")})")
                    }
                    0x24 -> { // PtgRef
                        if (pos + 4 > end) return null
                        val r = u16(d, pos)
                        val cRaw = u16(d, pos + 2)
                        pos += 4
                        val c = cRaw and 0x00FF
                        stack.addLast("${colLetters(c)}${r + 1}")
                    }
                    0x25 -> { // PtgArea
                        if (pos + 8 > end) return null
                        val r1 = u16(d, pos)
                        val r2 = u16(d, pos + 2)
                        val c1 = u16(d, pos + 4) and 0x00FF
                        val c2 = u16(d, pos + 6) and 0x00FF
                        pos += 8
                        stack.addLast("${colLetters(c1)}${r1 + 1}:${colLetters(c2)}${r2 + 1}")
                    }
                    else -> return null
                }
            }
            return stack.singleOrNull()
        } catch (_: Exception) {
            return null
        }
    }

    private fun colLetters(col: Int): String {
        var n = col
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun fixedBiffFuncArgCount(id: Int): Int? = when (id) {
        0 -> 1 // COUNT
        2 -> 1 // ISNA
        3 -> 1 // ISERROR
        10 -> 0 // NA
        15 -> 1 // SIN
        16 -> 1 // COS
        17 -> 1 // TAN
        20 -> 1 // SQRT
        21 -> 1 // EXP
        22 -> 1 // LN
        23 -> 1 // LOG10
        24 -> 1 // ABS
        25 -> 1 // INT
        26 -> 1 // SIGN
        27 -> 2 // ROUND
        30 -> 2 // REPT
        31 -> 3 // MID
        32 -> 1 // LEN
        33 -> 1 // VALUE
        34 -> 0 // TRUE
        35 -> 0 // FALSE
        38 -> 1 // NOT
        39 -> 2 // MOD
        63 -> 0 // RAND
        65 -> 3 // DATE
        66 -> 3 // TIME
        67 -> 1 // DAY
        68 -> 1 // MONTH
        69 -> 1 // YEAR
        74 -> 0 // NOW
        112 -> 1 // LOWER
        113 -> 1 // UPPER
        114 -> 1 // PROPER
        118 -> 1 // TRIM
        121 -> 1 // CLEAN
        129 -> 1 // ISBLANK
        212 -> 2 // ROUNDUP
        213 -> 2 // ROUNDDOWN
        221 -> 0 // TODAY
        229 -> 1 // ISNUMBER
        230 -> 1 // ISTEXT
        else -> null
    }

    private fun biffFuncName(id: Int): String? = when (id) {
        0 -> "COUNT"
        1 -> "IF"
        2 -> "ISNA"
        3 -> "ISERROR"
        4 -> "SUM"
        5 -> "AVERAGE"
        6 -> "MIN"
        7 -> "MAX"
        8 -> "ROW"
        9 -> "COLUMN"
        10 -> "NA"
        11 -> "NPV"
        12 -> "STDEV"
        15 -> "SIN"
        16 -> "COS"
        17 -> "TAN"
        20 -> "SQRT"
        21 -> "EXP"
        22 -> "LN"
        23 -> "LOG10"
        24 -> "ABS"
        25 -> "INT"
        26 -> "SIGN"
        27 -> "ROUND"
        28 -> "LOOKUP"
        29 -> "INDEX"
        30 -> "REPT"
        31 -> "MID"
        32 -> "LEN"
        33 -> "VALUE"
        34 -> "TRUE"
        35 -> "FALSE"
        36 -> "AND"
        37 -> "OR"
        38 -> "NOT"
        39 -> "MOD"
        46 -> "VAR"
        56 -> "PV"
        57 -> "FV"
        58 -> "NPER"
        59 -> "PMT"
        63 -> "RAND"
        64 -> "MATCH"
        65 -> "DATE"
        66 -> "TIME"
        67 -> "DAY"
        68 -> "MONTH"
        69 -> "YEAR"
        70 -> "WEEKDAY"
        71 -> "HOUR"
        72 -> "MINUTE"
        73 -> "SECOND"
        74 -> "NOW"
        101 -> "HLOOKUP"
        102 -> "VLOOKUP"
        109 -> "LOG"
        111 -> "CHAR"
        112 -> "LOWER"
        113 -> "UPPER"
        114 -> "PROPER"
        115 -> "LEFT"
        116 -> "RIGHT"
        117 -> "EXACT"
        118 -> "TRIM"
        119 -> "REPLACE"
        120 -> "SUBSTITUTE"
        121 -> "CLEAN"
        124 -> "FIND"
        127 -> "ISTEXT"
        128 -> "ISNUMBER"
        129 -> "ISBLANK"
        142 -> "SLN"
        169 -> "COUNTA"
        198 -> "ISLOGICAL"
        212 -> "ROUNDUP"
        213 -> "ROUNDDOWN"
        221 -> "TODAY"
        227 -> "MEDIAN"
        228 -> "SUMPRODUCT"
        336 -> "CONCATENATE"
        337 -> "POWER"
        344 -> "SUBTOTAL"
        345 -> "SUMIF"
        346 -> "COUNTIF"
        347 -> "COUNTBLANK"
        else -> null
    }

    private fun extractAsciiOrUtf16Url(d: ByteArray): String? {
        val text = String(d, Charsets.UTF_16LE)
        val match = Regex("(https?://[^\\u0000\\s]+|mailto:[^\\u0000\\s]+)").find(text)
        return match?.value?.trimEnd('\u0000')
    }

    private fun decodeRk(rk: Int): Double {
        val div100 = (rk and 0x01) != 0
        val isInt = (rk and 0x02) != 0
        val value = if (isInt) {
            (rk shr 2).toDouble()
        } else {
            val bits = (rk.toLong() and 0xFFFFFFFCL) shl 32
            java.lang.Double.longBitsToDouble(bits)
        }
        return if (div100) value / 100.0 else value
    }

    private fun biffErrorString(code: Int): String = when (code) {
        0x00 -> "#NULL!"
        0x07 -> "#DIV/0!"
        0x0F -> "#VALUE!"
        0x17 -> "#REF!"
        0x1D -> "#NAME?"
        0x24 -> "#NUM!"
        0x2A -> "#N/A"
        else -> "#ERR!"
    }

    private fun readBiff8UnicodeString(d: ByteArray, offset: Int): Pair<String, Int> {
        if (offset + 3 > d.size) return "" to 0
        val charCount = u16(d, offset)
        val flags = d[offset + 2].toInt() and 0xFF
        var pos = offset + 3
        val isUtf16 = (flags and 0x01) != 0
        val hasRich = (flags and 0x08) != 0
        val hasAsian = (flags and 0x04) != 0
        if (hasRich && pos + 2 <= d.size) pos += 2
        if (hasAsian && pos + 4 <= d.size) pos += 4
        val byteLen = (charCount * (if (isUtf16) 2 else 1)).coerceAtMost((d.size - pos).coerceAtLeast(0))
        val text = if (isUtf16) {
            String(d, pos, byteLen, Charsets.UTF_16LE)
        } else {
            String(d, pos, byteLen, LATIN1)
        }
        return text to (pos + byteLen - offset)
    }

    private fun readBiff8ShortUnicodeString(d: ByteArray, offset: Int): String {
        if (offset + 2 > d.size) return ""
        val charCount = d[offset].toInt() and 0xFF
        val flags = d[offset + 1].toInt() and 0xFF
        val isUtf16 = (flags and 0x01) != 0
        val pos = offset + 2
        val byteLen = (charCount * (if (isUtf16) 2 else 1)).coerceAtMost((d.size - pos).coerceAtLeast(0))
        return if (isUtf16) {
            String(d, pos, byteLen, Charsets.UTF_16LE)
        } else {
            String(d, pos, byteLen, LATIN1)
        }
    }

    private fun u16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun s32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun f64(b: ByteArray, off: Int): Double =
        ByteBuffer.wrap(b, off, 8).order(ByteOrder.LITTLE_ENDIAN).double

    private fun defaultBiffPalette(): MutableMap<Int, Int> {
        val colors = intArrayOf(
            0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF,
            0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF,
            0x800000, 0x008000, 0x000080, 0x808000, 0x800080, 0x008080, 0xC0C0C0, 0x808080,
            0x9999FF, 0x993366, 0xFFFFCC, 0xCCFFFF, 0x660066, 0xFF8080, 0x0066CC, 0xCCCCFF,
            0x000080, 0xFF00FF, 0xFFFF00, 0x00FFFF, 0x800080, 0x800000, 0x008080, 0x0000FF,
            0x00CCFF, 0xCCFFFF, 0xCCFFCC, 0xFFFF99, 0x99CCFF, 0xFF99CC, 0xCC99FF, 0xFFCC99,
            0x3366FF, 0x33CCCC, 0x99CC00, 0xFFCC00, 0xFF9900, 0xFF6600, 0x666699, 0x969696,
            0x003366, 0x339966, 0x003300, 0x333300, 0x993300, 0x993366, 0x333399, 0x333333
        )
        val map = mutableMapOf<Int, Int>()
        colors.forEachIndexed { i, rgb -> map[i] = (0xFF shl 24) or rgb }
        return map
    }
}

package com.example.service

import com.example.model.PptxSlide
import com.example.model.SlideFill
import com.example.model.SlideParagraph
import com.example.model.SlidePathCmd
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideTextRun
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin reader for legacy binary PowerPoint (.ppt / OLE2 Compound Binary File) presentations.
 * Follows CurrentUser -> UserEditAtom -> PersistPtr directory to resolve live slides, masters,
 * BLIP images, OfficeArt shapes/curves/gradients, and StyleTextPropAtom rich typography.
 */
object LegacyPptParser {

    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
    )

    private const val FREE_SECT = -1
    private const val END_OF_CHAIN = -2

    // [MS-PPT] / [MS-ODRAW] record types
    private const val RT_DOCUMENT = 0x03E8
    private const val RT_DOCUMENT_ATOM = 0x03E9
    private const val RT_SLIDE = 0x03EE
    private const val RT_SLIDE_ATOM = 0x03EF
    private const val RT_NOTES = 0x03F0
    private const val RT_DOC_ENCRYPTION_ATOM = 0x03F1
    private const val RT_ENVIRONMENT = 0x03F2
    private const val RT_SLIDE_PERSIST_ATOM = 0x03F3
    private const val RT_MAIN_MASTER = 0x03F8
    private const val RT_PP_DRAWING_GROUP = 0x040B
    private const val RT_PP_DRAWING = 0x040C
    private const val RT_COLOR_SCHEME_ATOM = 0x07F0
    private const val RT_FONT_COLLECTION = 0x07D5
    private const val RT_FONT_ENTITY_ATOM = 0x0FB7
    private const val RT_OE_PLACEHOLDER_ATOM = 0x0BC3
    private const val RT_CLIENT_TEXTBOX = 0x0F0D
    private const val RT_CLIENT_DATA = 0x0F11
    private const val RT_OUTLINE_TEXT_REF_ATOM = 0x0F9E
    private const val RT_TEXT_HEADER_ATOM = 0x0F9F
    private const val RT_TEXT_CHARS_ATOM = 0x0FA0
    private const val RT_STYLE_TEXT_PROP_ATOM = 0x0FA1
    private const val RT_TX_MASTER_STYLE_ATOM = 0x0FA3
    private const val RT_TEXT_BYTES_ATOM = 0x0FA8
    private const val RT_SLIDE_LIST_WITH_TEXT = 0x0FF0
    private const val RT_USER_EDIT_ATOM = 0x0FF5
    private const val RT_CURRENT_USER_ATOM = 0x0FF6
    private const val RT_PERSIST_PTR_FULL = 0x1771
    private const val RT_PERSIST_PTR_INC = 0x1772

    // OfficeArt record types
    private const val OA_DGG_CONTAINER = 0xF000
    private const val OA_BSTORE_CONTAINER = 0xF001
    private const val OA_DG_CONTAINER = 0xF002
    private const val OA_SPGR_CONTAINER = 0xF003
    private const val OA_SP_CONTAINER = 0xF004
    private const val OA_FBSE = 0xF007
    private const val OA_FSPGR = 0xF009
    private const val OA_FSP = 0xF00A
    private const val OA_FOPT = 0xF00B
    private const val OA_CHILD_ANCHOR = 0xF00F
    private const val OA_CLIENT_ANCHOR = 0xF010
    private const val OA_SECONDARY_FOPT = 0xF121
    private const val OA_TERTIARY_FOPT = 0xF122

    private const val OA_BLIP_EMF = 0xF01A
    private const val OA_BLIP_WMF = 0xF01B
    private const val OA_BLIP_PICT = 0xF01C
    private const val OA_BLIP_JPEG = 0xF01D
    private const val OA_BLIP_PNG = 0xF01E
    private const val OA_BLIP_DIB = 0xF01F
    private const val OA_BLIP_TIFF = 0xF029
    private const val OA_BLIP_CMYK_JPEG = 0xF02A

    private val LATIN1: Charset = Charset.forName("windows-1252")

    private data class RecordHeader(
        val startPos: Int,
        val bodyStart: Int,
        val bodyEnd: Int,
        val recVer: Int,
        val recInstance: Int,
        val recType: Int,
        val recLen: Int
    ) {
        val isContainer: Boolean get() = recVer == 0x0F
    }

    private data class BoxF(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    private data class MasterTextLevelStyle(
        val hasBullet: Boolean? = null,
        val bulletChar: Char? = null,
        val align: SlideTextAlign? = null,
        val fontSizePt: Float? = null,
        val colorArgb: Int? = null,
        val bold: Boolean? = null,
        val italic: Boolean? = null,
        val underline: Boolean? = null,
        val shadow: Boolean? = null,
        val fontFamily: String? = null,
        val leftMarginPt: Float? = null,
        val indentPt: Float? = null
    )

    private data class SlwtTextEntry(
        val textType: Int,
        val rawText: String,
        val styleBody: ByteArray?
    )

    private data class SlidePersistEntry(
        val persistIdRef: Int,
        val slideId: Int,
        val slwtTexts: MutableList<SlwtTextEntry> = mutableListOf()
    )

    private data class MasterInfo(
        val colorScheme: IntArray,
        val background: SlideFill?,
        val decorativeElements: List<SlideVisualElement>,
        val placeholderBoundsByType: Map<Int, BoxF>,
        val placeholderBoundsByPos: Map<Int, BoxF>,
        val textStylesByType: Map<Int, List<MasterTextLevelStyle>>
    )

    fun isOle2File(bytes: ByteArray): Boolean {
        if (bytes.size < OLE2_MAGIC.size) return false
        for (i in OLE2_MAGIC.indices) {
            if (bytes[i] != OLE2_MAGIC[i]) return false
        }
        return true
    }

    fun parse(bytes: ByteArray): List<PptxSlide> {
        if (bytes.size < 512) {
            throw IllegalStateException("Invalid .ppt file: file is too small.")
        }
        if (!isOle2File(bytes)) {
            throw IllegalStateException("Invalid .ppt binary header.")
        }

        val streams = readOle2Streams(bytes)

        val encryptedSummary = streams.keys.any {
            it.equals("EncryptedSummary", ignoreCase = true) || it.equals("Encryption", ignoreCase = true)
        }
        if (encryptedSummary) {
            throw IllegalStateException("Password-protected .ppt files are not supported.")
        }

        val pptStream = streams.entries.firstOrNull {
            it.key.equals("PowerPoint Document", ignoreCase = true)
        }?.value ?: throw IllegalStateException("No PowerPoint Document stream found in this .ppt file.")

        val currentUserStream = streams.entries.firstOrNull {
            it.key.equals("CurrentUser", ignoreCase = true)
        }?.value
        val picturesStream = streams.entries.firstOrNull {
            it.key.equals("Pictures", ignoreCase = true)
        }?.value ?: ByteArray(0)

        return parsePowerPointDocumentStream(
            stream = pptStream,
            currentUserStream = currentUserStream,
            picturesStream = picturesStream
        )
    }

    private fun readOle2Streams(bytes: ByteArray): Map<String, ByteArray> {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val sectorShift = buf.getShort(0x1E).toInt() and 0xFFFF
        val miniSectorShift = buf.getShort(0x20).toInt() and 0xFFFF
        if (sectorShift !in 7..16 || miniSectorShift !in 4..sectorShift) {
            throw IllegalStateException("Unsupported .ppt sector geometry.")
        }
        val sectorSize = 1 shl sectorShift
        val miniSectorSize = 1 shl miniSectorShift

        val firstDirSector = buf.getInt(0x30)
        val miniStreamCutoff = buf.getInt(0x38).toLong() and 0xFFFFFFFFL
        val firstMiniFatSector = buf.getInt(0x3C)
        val numMiniFatSectors = buf.getInt(0x40)
        val firstDifatSector = buf.getInt(0x44)
        val numDifatSectors = buf.getInt(0x48)

        fun sectorOffset(sector: Int): Int {
            val offset = (sector.toLong() + 1L) * sectorSize.toLong()
            if (offset < 0 || offset >= bytes.size) return -1
            return offset.toInt()
        }

        val fatSectors = mutableListOf<Int>()
        for (i in 0 until 109) {
            val sec = buf.getInt(0x4C + i * 4)
            if (sec >= 0) fatSectors.add(sec)
        }

        var difatSec = firstDifatSector
        var difatLoops = 0
        val intsPerSector = sectorSize / 4
        while (difatSec >= 0 && difatLoops < numDifatSectors.coerceAtLeast(0) + 16) {
            val off = sectorOffset(difatSec)
            if (off < 0 || off + sectorSize > bytes.size) break
            for (i in 0 until intsPerSector - 1) {
                val sec = buf.getInt(off + i * 4)
                if (sec >= 0) fatSectors.add(sec)
            }
            difatSec = buf.getInt(off + (intsPerSector - 1) * 4)
            difatLoops++
        }

        val fat = IntArray(fatSectors.size * intsPerSector) { END_OF_CHAIN }
        fatSectors.forEachIndexed { fIdx, sec ->
            val off = sectorOffset(sec)
            if (off >= 0 && off + sectorSize <= bytes.size) {
                val base = fIdx * intsPerSector
                for (i in 0 until intsPerSector) {
                    fat[base + i] = buf.getInt(off + i * 4)
                }
            }
        }

        fun readFatChain(startSector: Int, maxBytes: Long = Long.MAX_VALUE): ByteArray {
            if (startSector < 0) return ByteArray(0)
            val out = ArrayList<Byte>()
            var cur = startSector
            val visited = HashSet<Int>()
            while (cur in fat.indices && cur != END_OF_CHAIN && cur != FREE_SECT && visited.add(cur)) {
                val off = sectorOffset(cur)
                if (off < 0) break
                val avail = (bytes.size - off).coerceAtMost(sectorSize)
                for (i in 0 until avail) {
                    out.add(bytes[off + i])
                    if (out.size.toLong() >= maxBytes) break
                }
                if (out.size.toLong() >= maxBytes) break
                cur = fat[cur]
            }
            val limit = if (maxBytes < Int.MAX_VALUE) minOf(out.size, maxBytes.toInt()) else out.size
            val arr = ByteArray(limit)
            for (i in 0 until limit) arr[i] = out[i]
            return arr
        }

        val dirBytes = readFatChain(firstDirSector)
        if (dirBytes.size < 128) {
            throw IllegalStateException("Corrupt .ppt directory stream.")
        }

        data class DirEntry(
            val name: String,
            val type: Int,
            val startSector: Int,
            val streamSize: Long
        )

        val entries = mutableListOf<DirEntry>()
        val dirBuf = ByteBuffer.wrap(dirBytes).order(ByteOrder.LITTLE_ENDIAN)
        val entryCount = dirBytes.size / 128
        for (i in 0 until entryCount) {
            val base = i * 128
            val nameByteLen = (dirBuf.getShort(base + 0x40).toInt() and 0xFFFF).coerceIn(0, 64)
            val entryType = dirBytes[base + 0x42].toInt() and 0xFF
            val startSec = dirBuf.getInt(base + 0x74)
            val sizeLow = dirBuf.getInt(base + 0x78).toLong() and 0xFFFFFFFFL
            val name = if (nameByteLen >= 2) {
                String(dirBytes, base, (nameByteLen - 2).coerceAtLeast(0), Charsets.UTF_16LE)
            } else ""
            entries.add(DirEntry(name, entryType, startSec, sizeLow))
        }

        val rootEntry = entries.firstOrNull { it.type == 5 }
        val miniStream = if (rootEntry != null && rootEntry.startSector >= 0) {
            readFatChain(rootEntry.startSector, rootEntry.streamSize)
        } else ByteArray(0)

        val miniFatBytes = if (firstMiniFatSector >= 0 && numMiniFatSectors > 0) {
            readFatChain(firstMiniFatSector)
        } else ByteArray(0)
        val miniFat = if (miniFatBytes.size >= 4) {
            val mb = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
            IntArray(miniFatBytes.size / 4) { mb.getInt(it * 4) }
        } else IntArray(0)

        fun readMiniChain(startMiniSector: Int, maxBytes: Long): ByteArray {
            if (startMiniSector < 0 || miniStream.isEmpty() || miniFat.isEmpty()) return ByteArray(0)
            val out = ArrayList<Byte>(maxBytes.coerceAtMost(256_000L).toInt())
            var cur = startMiniSector
            val visited = HashSet<Int>()
            while (cur in miniFat.indices && cur != END_OF_CHAIN && cur != FREE_SECT && visited.add(cur)) {
                val off = cur * miniSectorSize
                if (off < 0 || off >= miniStream.size) break
                val avail = (miniStream.size - off).coerceAtMost(miniSectorSize)
                for (i in 0 until avail) {
                    out.add(miniStream[off + i])
                    if (out.size.toLong() >= maxBytes) break
                }
                if (out.size.toLong() >= maxBytes) break
                cur = miniFat[cur]
            }
            val limit = minOf(out.size, maxBytes.toInt().coerceAtLeast(0))
            val arr = ByteArray(limit)
            for (i in 0 until limit) arr[i] = out[i]
            return arr
        }

        val result = LinkedHashMap<String, ByteArray>()
        for (entry in entries) {
            if (entry.type == 2 && entry.name.isNotBlank() && entry.streamSize > 0L) {
                val data = if (entry.streamSize < miniStreamCutoff && miniStream.isNotEmpty() && miniFat.isNotEmpty()) {
                    readMiniChain(entry.startSector, entry.streamSize)
                } else {
                    readFatChain(entry.startSector, entry.streamSize)
                }
                result[entry.name] = data
            }
        }
        return result
    }

    internal fun parsePowerPointDocumentStream(
        stream: ByteArray,
        currentUserStream: ByteArray? = null,
        picturesStream: ByteArray = ByteArray(0)
    ): List<PptxSlide> {
        if (stream.size < 8) {
            throw IllegalStateException("Invalid PowerPoint Document stream.")
        }

        // 1. Check encryption & build persistDirectory from UserEditAtom chain
        val persistDirectory = LinkedHashMap<Int, Int>()
        var docOffset = -1

        val currentEditOffset = currentUserStream?.let { parseCurrentEditOffset(it) } ?: -1
        if (currentEditOffset in 0 until stream.size - 8) {
            val editChain = mutableListOf<Triple<Int, Int, Int>>() // (offsetPersistDir, docPersistIdRef, editOffset)
            var curOffset = currentEditOffset
            val visited = HashSet<Int>()
            while (curOffset in 0 until stream.size - 8 && visited.add(curOffset)) {
                val hdr = readHeader(stream, curOffset, stream.size) ?: break
                if (hdr.recType != RT_USER_EDIT_ATOM || hdr.recLen < 20) break
                val offsetLastEdit = s32(stream, hdr.bodyStart + 8)
                val offsetPersistDir = s32(stream, hdr.bodyStart + 12)
                val docPersistIdRef = s32(stream, hdr.bodyStart + 16)
                editChain.add(Triple(offsetPersistDir, docPersistIdRef, curOffset))
                if (offsetLastEdit <= 0 || offsetLastEdit == curOffset) break
                curOffset = offsetLastEdit
            }
            for ((persistDirOffset, _, _) in editChain.asReversed()) {
                readPersistPtrBlock(stream, persistDirOffset, persistDirectory)
            }
            val latestDocPersistId = editChain.firstOrNull()?.second ?: -1
            docOffset = persistDirectory[latestDocPersistId] ?: -1
        }

        // Also scan top-level records for encryption + fallback doc offset / PersistPtr if CurrentUser wasn't present
        var fallbackDocOffset = -1
        run {
            var pos = 0
            while (pos + 8 <= stream.size) {
                val hdr = readHeader(stream, pos, stream.size) ?: break
                if (hdr.recType == RT_DOC_ENCRYPTION_ATOM) {
                    throw IllegalStateException("Password-protected .ppt files are not supported.")
                }
                if (hdr.recType == RT_DOCUMENT) {
                    fallbackDocOffset = pos
                } else if ((hdr.recType == RT_PERSIST_PTR_FULL || hdr.recType == RT_PERSIST_PTR_INC) && persistDirectory.isEmpty()) {
                    parsePersistPtrPayload(stream, hdr.bodyStart, hdr.bodyEnd, persistDirectory)
                }
                pos = hdr.bodyEnd
            }
        }

        if (docOffset < 0) docOffset = fallbackDocOffset

        val docHdr = if (docOffset >= 0) readHeader(stream, docOffset, stream.size) else null
        if (docHdr != null && docHdr.recType == RT_DOCUMENT) {
            return parseWithActiveDocument(stream, docHdr, persistDirectory, picturesStream)
        }

        // Ultimate fallback for synthetic / stripped test streams without RT_DOCUMENT wrapper
        return parseFallbackStream(stream)
    }

    private fun parseCurrentEditOffset(currentUserStream: ByteArray): Int {
        if (currentUserStream.size < 16) return -1
        val hdr = readHeader(currentUserStream, 0, currentUserStream.size) ?: return -1
        if (hdr.recType != RT_CURRENT_USER_ATOM || hdr.recLen < 12) return -1
        // CurrentUserAtom: +0 size(4), +4 headerToken(4), +8 offsetToCurrentEdit(4)
        return s32(currentUserStream, hdr.bodyStart + 8)
    }

    private fun readPersistPtrBlock(stream: ByteArray, offset: Int, out: MutableMap<Int, Int>) {
        if (offset < 0 || offset + 8 > stream.size) return
        val hdr = readHeader(stream, offset, stream.size) ?: return
        if (hdr.recType == RT_PERSIST_PTR_FULL || hdr.recType == RT_PERSIST_PTR_INC) {
            parsePersistPtrPayload(stream, hdr.bodyStart, hdr.bodyEnd, out)
        }
    }

    private fun parsePersistPtrPayload(
        stream: ByteArray,
        start: Int,
        end: Int,
        out: MutableMap<Int, Int>
    ) {
        var pos = start
        while (pos + 4 <= end) {
            val info = s32(stream, pos)
            pos += 4
            val startId = info and 0x000FFFFF
            val count = (info ushr 20) and 0x0FFF
            for (i in 0 until count) {
                if (pos + 4 > end) return
                val offset = s32(stream, pos)
                pos += 4
                if (offset >= 0) {
                    out[startId + i] = offset
                }
            }
        }
    }

    private fun parseWithActiveDocument(
        stream: ByteArray,
        docHdr: RecordHeader,
        persistDirectory: Map<Int, Int>,
        picturesStream: ByteArray
    ): List<PptxSlide> {
        var slideMasterUnitsW = 5760f
        var slideMasterUnitsH = 4320f
        val fontNames = mutableListOf<String>()
        val envTextStyles = mutableMapOf<Int, List<MasterTextLevelStyle>>()
        val bstoreOffsets = mutableListOf<Int>()
        val embeddedBlips = mutableMapOf<Int, ByteArray>() // 1-based inline fallback
        val masterEntries = mutableListOf<SlidePersistEntry>()
        val slideEntries = mutableListOf<SlidePersistEntry>()
        val notesEntries = mutableListOf<SlidePersistEntry>()

        for (child in iterChildren(stream, docHdr.bodyStart, docHdr.bodyEnd)) {
            when (child.recType) {
                RT_DOC_ENCRYPTION_ATOM -> {
                    throw IllegalStateException("Password-protected .ppt files are not supported.")
                }
                RT_DOCUMENT_ATOM -> {
                    if (child.recLen >= 8) {
                        val sx = s32(stream, child.bodyStart).toFloat()
                        val sy = s32(stream, child.bodyStart + 4).toFloat()
                        if (sx > 100f && sy > 100f) {
                            slideMasterUnitsW = sx
                            slideMasterUnitsH = sy
                        }
                    }
                }
                RT_ENVIRONMENT -> {
                    for (envChild in iterChildren(stream, child.bodyStart, child.bodyEnd)) {
                        when (envChild.recType) {
                            RT_FONT_COLLECTION -> {
                                for (f in iterChildren(stream, envChild.bodyStart, envChild.bodyEnd)) {
                                    if (f.recType == RT_FONT_ENTITY_ATOM && f.recLen >= 2) {
                                        val len = min(64, f.recLen)
                                        val raw = String(stream, f.bodyStart, len - (len % 2), Charsets.UTF_16LE)
                                        fontNames.add(raw.substringBefore('\u0000').trim())
                                    }
                                }
                            }
                            RT_TX_MASTER_STYLE_ATOM -> {
                                envTextStyles[envChild.recInstance] = parseTxMasterStyleAtom(
                                    stream, envChild.bodyStart, envChild.bodyEnd, defaultColorScheme(), fontNames
                                )
                            }
                        }
                    }
                }
                RT_PP_DRAWING_GROUP -> {
                    parseBStoreContainer(stream, child.bodyStart, child.bodyEnd, bstoreOffsets, embeddedBlips)
                }
                RT_SLIDE_LIST_WITH_TEXT -> {
                    val parsed = parseSlideListWithTextEntries(stream, child.bodyStart, child.bodyEnd)
                    when (child.recInstance) {
                        0 -> slideEntries.addAll(parsed)
                        1 -> masterEntries.addAll(parsed)
                        2 -> notesEntries.addAll(parsed)
                    }
                }
            }
        }

        val picturesByOneBasedIndex = buildPictureLookup(picturesStream, bstoreOffsets, embeddedBlips)
        val slideWidthPt = (slideMasterUnitsW / 8f).coerceAtLeast(100f)
        val slideHeightPt = (slideMasterUnitsH / 8f).coerceAtLeast(100f)

        // Parse masters (indexed by SlidePersistEntry.slideId!)
        val mastersBySlideId = HashMap<Int, MasterInfo>()
        var defaultMaster: MasterInfo? = null
        for (mEntry in masterEntries) {
            val mOffset = persistDirectory[mEntry.persistIdRef] ?: continue
            val mHdr = readHeader(stream, mOffset, stream.size) ?: continue
            if (mHdr.recType == RT_MAIN_MASTER || mHdr.recType == RT_SLIDE) {
                val masterInfo = parseMasterContainer(
                    stream = stream,
                    hdr = mHdr,
                    slideW = slideMasterUnitsW,
                    slideH = slideMasterUnitsH,
                    pictures = picturesByOneBasedIndex,
                    fontNames = fontNames,
                    fallbackStyles = envTextStyles
                )
                mastersBySlideId[mEntry.slideId] = masterInfo
                if (defaultMaster == null) defaultMaster = masterInfo
            }
        }

        // Parse notes containers keyed by notesId (SlidePersistEntry.slideId)
        val notesBySlideId = HashMap<Int, String>()
        for (nEntry in notesEntries) {
            val inlineText = nEntry.slwtTexts
                .flatMap { normalizeLines(it.rawText) }
                .filter { it != "*" }
            val containerOffset = persistDirectory[nEntry.persistIdRef]
            val containerText = if (containerOffset != null) {
                readHeader(stream, containerOffset, stream.size)?.let { nHdr ->
                    collectPlainLinesFromContainer(stream, nHdr.bodyStart, nHdr.bodyEnd)
                }.orEmpty()
            } else emptyList()
            val combined = (if (inlineText.isNotEmpty()) inlineText else containerText)
                .filter { it.isNotBlank() && it != "*" }
            if (combined.isNotEmpty()) {
                notesBySlideId[nEntry.slideId] = combined.joinToString("\n")
            }
        }

        // Parse presentation slides
        if (slideEntries.isEmpty()) {
            val standalone = collectStandaloneSlideContainers(stream)
            if (standalone.isEmpty()) {
                throw IllegalStateException("Invalid PPT: no readable slides found in this presentation.")
            }
            return standalone.mapIndexed { idx, sHdr ->
                buildSlideFromContainer(
                    index = idx + 1,
                    stream = stream,
                    slideHdr = sHdr,
                    slwtTexts = emptyList(),
                    slideW = slideMasterUnitsW,
                    slideH = slideMasterUnitsH,
                    slideWidthPt = slideWidthPt,
                    slideHeightPt = slideHeightPt,
                    mastersBySlideId = mastersBySlideId,
                    defaultMaster = defaultMaster,
                    notesBySlideId = notesBySlideId,
                    pictures = picturesByOneBasedIndex,
                    fontNames = fontNames,
                    fallbackStyles = envTextStyles
                )
            }
        }

        return slideEntries.mapIndexed { idx, entry ->
            val slideOffset = persistDirectory[entry.persistIdRef]
            val slideHdr = slideOffset?.let { readHeader(stream, it, stream.size) }
                ?.takeIf { it.recType == RT_SLIDE }
            if (slideHdr != null) {
                buildSlideFromContainer(
                    index = idx + 1,
                    stream = stream,
                    slideHdr = slideHdr,
                    slwtTexts = entry.slwtTexts,
                    slideW = slideMasterUnitsW,
                    slideH = slideMasterUnitsH,
                    slideWidthPt = slideWidthPt,
                    slideHeightPt = slideHeightPt,
                    mastersBySlideId = mastersBySlideId,
                    defaultMaster = defaultMaster,
                    notesBySlideId = notesBySlideId,
                    pictures = picturesByOneBasedIndex,
                    fontNames = fontNames,
                    fallbackStyles = envTextStyles
                )
            } else {
                // Slide container missing in persistDirectory; still render SlideListWithText text cleanly
                val plainLines = entry.slwtTexts.flatMap { normalizeLines(it.rawText) }
                val elements = buildFallbackTextElements(entry.slwtTexts, defaultColorScheme(), envTextStyles)
                val fallbackNotes = notesBySlideId[entry.slideId]
                    ?: notesEntries.getOrNull(idx)?.let { nEntry ->
                        nEntry.slwtTexts.flatMap { normalizeLines(it.rawText) }
                            .filter { it.isNotBlank() && it != "*" }
                            .joinToString("\n")
                    }.orEmpty()
                PptxSlide(
                    index = idx + 1,
                    title = plainLines.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" },
                    bodyLines = plainLines.drop(1),
                    notes = fallbackNotes,
                    slideWidthPt = slideWidthPt,
                    slideHeightPt = slideHeightPt,
                    background = SlideFill.Solid(0xFFFFFFFF.toInt()),
                    elements = elements
                )
            }
        }
    }

    private fun parseFallbackStream(stream: ByteArray): List<PptxSlide> {
        val slideLists = mutableListOf<List<SlidePersistEntry>>()
        val standaloneSlides = mutableListOf<RecordHeader>()

        fun walk(start: Int, end: Int) {
            for (hdr in iterChildren(stream, start, end)) {
                when (hdr.recType) {
                    RT_SLIDE_LIST_WITH_TEXT -> if (hdr.recInstance == 0) {
                        val parsed = parseSlideListWithTextEntries(stream, hdr.bodyStart, hdr.bodyEnd)
                        if (parsed.isNotEmpty()) slideLists.add(parsed)
                    }
                    RT_SLIDE -> standaloneSlides.add(hdr)
                    RT_MAIN_MASTER -> Unit
                    else -> if (hdr.isContainer) walk(hdr.bodyStart, hdr.bodyEnd)
                }
            }
        }
        walk(0, stream.size)

        val entries = slideLists.lastOrNull { list -> list.any { it.slwtTexts.isNotEmpty() } }
            ?: slideLists.lastOrNull()

        if (!entries.isNullOrEmpty()) {
            return entries.mapIndexed { idx, entry ->
                val lines = entry.slwtTexts.flatMap { normalizeLines(it.rawText) }
                PptxSlide(
                    index = idx + 1,
                    title = lines.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" },
                    bodyLines = lines.drop(1),
                    notes = "",
                    slideWidthPt = 720f,
                    slideHeightPt = 540f,
                    background = SlideFill.Solid(0xFFFFFFFF.toInt()),
                    elements = buildFallbackTextElements(entry.slwtTexts, defaultColorScheme(), emptyMap())
                )
            }
        }

        if (standaloneSlides.isNotEmpty()) {
            return standaloneSlides.mapIndexed { idx, hdr ->
                buildSlideFromContainer(
                    index = idx + 1,
                    stream = stream,
                    slideHdr = hdr,
                    slwtTexts = emptyList(),
                    slideW = 5760f,
                    slideH = 4320f,
                    slideWidthPt = 720f,
                    slideHeightPt = 540f,
                    mastersBySlideId = emptyMap(),
                    defaultMaster = null,
                    notesBySlideId = emptyMap(),
                    pictures = emptyMap(),
                    fontNames = emptyList(),
                    fallbackStyles = emptyMap()
                )
            }
        }

        throw IllegalStateException("Invalid PPT: no readable slides found in this presentation.")
    }

    private fun parseSlideListWithTextEntries(stream: ByteArray, start: Int, end: Int): List<SlidePersistEntry> {
        val entries = mutableListOf<SlidePersistEntry>()
        var current: SlidePersistEntry? = null
        var curTextType = 4
        var curRawText: String? = null
        var curStyle: ByteArray? = null

        fun flushText() {
            val raw = curRawText
            if (raw != null) {
                if (current == null) {
                    current = SlidePersistEntry(persistIdRef = -1, slideId = -1)
                    entries.add(current!!)
                }
                current!!.slwtTexts.add(SlwtTextEntry(curTextType, raw, curStyle))
            }
            curRawText = null
            curStyle = null
        }

        for (hdr in iterChildren(stream, start, end)) {
            when (hdr.recType) {
                RT_SLIDE_PERSIST_ATOM -> {
                    flushText()
                    val persistRef = if (hdr.recLen >= 4) s32(stream, hdr.bodyStart) else -1
                    val slideId = if (hdr.recLen >= 16) s32(stream, hdr.bodyStart + 12) else -1
                    current = SlidePersistEntry(persistIdRef = persistRef, slideId = slideId)
                    entries.add(current!!)
                    curTextType = 4
                }
                RT_TEXT_HEADER_ATOM -> {
                    flushText()
                    curTextType = if (hdr.recLen >= 4) s32(stream, hdr.bodyStart) else 4
                }
                RT_TEXT_CHARS_ATOM -> {
                    if (curRawText != null) flushText()
                    curRawText = String(stream, hdr.bodyStart, hdr.recLen - (hdr.recLen % 2), Charsets.UTF_16LE)
                }
                RT_TEXT_BYTES_ATOM -> {
                    if (curRawText != null) flushText()
                    curRawText = String(stream, hdr.bodyStart, hdr.recLen, LATIN1)
                }
                RT_STYLE_TEXT_PROP_ATOM -> {
                    curStyle = stream.copyOfRange(hdr.bodyStart, hdr.bodyEnd)
                }
            }
        }
        flushText()
        return entries
    }

    private fun parseMasterContainer(
        stream: ByteArray,
        hdr: RecordHeader,
        slideW: Float,
        slideH: Float,
        pictures: Map<Int, ByteArray>,
        fontNames: List<String>,
        fallbackStyles: Map<Int, List<MasterTextLevelStyle>>
    ): MasterInfo {
        var scheme = defaultColorScheme()
        var ppDrawingHdr: RecordHeader? = null
        val textStyles = fallbackStyles.toMutableMap()

        for (child in iterChildren(stream, hdr.bodyStart, hdr.bodyEnd)) {
            when (child.recType) {
                RT_COLOR_SCHEME_ATOM -> {
                    if (child.recLen >= 32) {
                        scheme = parseColorSchemeAtom(stream, child.bodyStart)
                    }
                }
                RT_TX_MASTER_STYLE_ATOM -> {
                    textStyles[child.recInstance] = parseTxMasterStyleAtom(
                        stream, child.bodyStart, child.bodyEnd, scheme, fontNames
                    )
                }
                RT_PP_DRAWING -> ppDrawingHdr = child
            }
        }

        var bgFill: SlideFill? = null
        val decorative = mutableListOf<SlideVisualElement>()
        val phByType = HashMap<Int, BoxF>()
        val phByPos = HashMap<Int, BoxF>()

        if (ppDrawingHdr != null) {
            val dgHdr = iterChildren(stream, ppDrawingHdr.bodyStart, ppDrawingHdr.bodyEnd)
                .firstOrNull { it.recType == OA_DG_CONTAINER }
            if (dgHdr != null) {
                val parsedShapes = parseDrawingShapes(
                    stream = stream,
                    dgHdr = dgHdr,
                    slideW = slideW,
                    slideH = slideH,
                    colorScheme = scheme,
                    pictures = pictures,
                    fontNames = fontNames,
                    textStyles = textStyles,
                    slwtTexts = emptyList(),
                    isMaster = true
                )
                bgFill = parsedShapes.background
                for (shape in parsedShapes.shapes) {
                    if (shape.isPlaceholder) {
                        shape.placeholderType?.let { phByType[it] = shape.box }
                        shape.placeholderPos?.let { phByPos[it] = shape.box }
                    } else if (shape.visualElement != null) {
                        decorative.add(shape.visualElement)
                    }
                }
            }
        }

        return MasterInfo(
            colorScheme = scheme,
            background = bgFill,
            decorativeElements = decorative,
            placeholderBoundsByType = phByType,
            placeholderBoundsByPos = phByPos,
            textStylesByType = textStyles
        )
    }

    private fun buildSlideFromContainer(
        index: Int,
        stream: ByteArray,
        slideHdr: RecordHeader,
        slwtTexts: List<SlwtTextEntry>,
        slideW: Float,
        slideH: Float,
        slideWidthPt: Float,
        slideHeightPt: Float,
        mastersBySlideId: Map<Int, MasterInfo>,
        defaultMaster: MasterInfo?,
        notesBySlideId: Map<Int, String>,
        pictures: Map<Int, ByteArray>,
        fontNames: List<String>,
        fallbackStyles: Map<Int, List<MasterTextLevelStyle>>
    ): PptxSlide {
        var masterIdRef = -1
        var notesIdRef = -1
        var followMasterObjects = true
        var followMasterScheme = true
        var followMasterBackground = true
        var slideScheme: IntArray? = null
        var ppDrawingHdr: RecordHeader? = null

        for (child in iterChildren(stream, slideHdr.bodyStart, slideHdr.bodyEnd)) {
            when (child.recType) {
                RT_SLIDE_ATOM -> {
                    if (child.recLen >= 22) {
                        masterIdRef = s32(stream, child.bodyStart + 12)
                        notesIdRef = s32(stream, child.bodyStart + 16)
                        val flags = u16(stream, child.bodyStart + 20)
                        followMasterObjects = (flags and 0x01) != 0
                        followMasterScheme = (flags and 0x02) != 0
                        followMasterBackground = (flags and 0x04) != 0
                    }
                }
                RT_COLOR_SCHEME_ATOM -> {
                    if (child.recLen >= 32) {
                        slideScheme = parseColorSchemeAtom(stream, child.bodyStart)
                    }
                }
                RT_PP_DRAWING -> ppDrawingHdr = child
            }
        }

        val master = mastersBySlideId[masterIdRef] ?: defaultMaster
        val activeScheme = when {
            !followMasterScheme && slideScheme != null -> slideScheme
            slideScheme != null && master == null -> slideScheme
            master != null -> master.colorScheme
            else -> defaultColorScheme()
        }
        val activeStyles = master?.textStylesByType ?: fallbackStyles

        val elements = mutableListOf<SlideVisualElement>()
        if (followMasterObjects && master != null) {
            elements.addAll(master.decorativeElements)
        }

        var slideBg: SlideFill? = null
        val extractedSlideTextLines = mutableListOf<String>()
        val usedSlwtIndices = HashSet<Int>()

        if (ppDrawingHdr != null) {
            val dgHdr = iterChildren(stream, ppDrawingHdr.bodyStart, ppDrawingHdr.bodyEnd)
                .firstOrNull { it.recType == OA_DG_CONTAINER }
            if (dgHdr != null) {
                val parsed = parseDrawingShapes(
                    stream = stream,
                    dgHdr = dgHdr,
                    slideW = slideW,
                    slideH = slideH,
                    colorScheme = activeScheme,
                    pictures = pictures,
                    fontNames = fontNames,
                    textStyles = activeStyles,
                    slwtTexts = slwtTexts,
                    isMaster = false,
                    masterPhByType = master?.placeholderBoundsByType.orEmpty(),
                    masterPhByPos = master?.placeholderBoundsByPos.orEmpty(),
                    usedSlwtIndices = usedSlwtIndices
                )
                slideBg = parsed.background
                for (item in parsed.shapes) {
                    item.visualElement?.let { elements.add(it) }
                    extractedSlideTextLines.addAll(item.plainLines)
                }
            }
        }

        // If SlideListWithText has text entries not claimed by OutlineTextRefAtom, include them so no text is ever lost
        val unclaimedSlwt = slwtTexts.filterIndexed { idx, _ -> idx !in usedSlwtIndices }
        if (unclaimedSlwt.isNotEmpty() && extractedSlideTextLines.isEmpty()) {
            elements.addAll(buildFallbackTextElements(unclaimedSlwt, activeScheme, activeStyles))
        }
        val slwtLines = slwtTexts.flatMap { normalizeLines(it.rawText) }
        val finalLines = (if (extractedSlideTextLines.isNotEmpty()) extractedSlideTextLines else slwtLines)
            .filter { it.isNotBlank() }

        val resolvedBg = slideBg
            ?: (if (followMasterBackground) master?.background else null)
            ?: SlideFill.Solid(activeScheme[0])

        val notes = notesBySlideId[notesIdRef].orEmpty()

        return PptxSlide(
            index = index,
            title = finalLines.firstOrNull().orEmpty().ifBlank { "Slide $index" },
            bodyLines = finalLines.drop(1),
            notes = notes,
            slideWidthPt = slideWidthPt,
            slideHeightPt = slideHeightPt,
            background = resolvedBg,
            elements = elements
        )
    }

    private data class ParsedShapeResult(
        val box: BoxF,
        val isPlaceholder: Boolean,
        val placeholderType: Int?,
        val placeholderPos: Int?,
        val visualElement: SlideVisualElement?,
        val plainLines: List<String>
    )

    private data class DrawingParseOutput(
        val background: SlideFill?,
        val shapes: List<ParsedShapeResult>
    )

    private data class FoptProps(
        val rotationDeg: Float = 0f,
        val pib: Int = 0,
        val cropTopFrac: Float = 0f,
        val cropBottomFrac: Float = 0f,
        val cropLeftFrac: Float = 0f,
        val cropRightFrac: Float = 0f,
        val transparentColorRaw: Int? = null,
        val fillType: Int = 0,
        val fillColorRaw: Int? = null,
        val fillOpacity: Float = 1f,
        val fillBackColorRaw: Int? = null,
        val fillBackOpacity: Float = 1f,
        val fillBlipIndex: Int = 0,
        val fillAngleDeg: Float = 90f,
        val fillShadeColors: List<Pair<Int, Float>> = emptyList(),
        val fFilledExplicit: Boolean? = null,
        val lineColorRaw: Int? = null,
        val lineOpacity: Float = 1f,
        val lineWidthPt: Float? = null,
        val lineDashing: Int = 0,
        val fLineExplicit: Boolean? = null,
        val geoLeft: Int = 0,
        val geoTop: Int = 0,
        val geoRight: Int = 21600,
        val geoBottom: Int = 21600,
        val shapePath: Int = 1,
        val vertices: List<Pair<Float, Float>> = emptyList(),
        val segments: List<Int> = emptyList(),
        val marginLeftPt: Float = 7.2f,
        val marginTopPt: Float = 3.6f,
        val marginRightPt: Float = 7.2f,
        val marginBottomPt: Float = 3.6f,
        val anchorText: Int = 0
    )

    private fun parseDrawingShapes(
        stream: ByteArray,
        dgHdr: RecordHeader,
        slideW: Float,
        slideH: Float,
        colorScheme: IntArray,
        pictures: Map<Int, ByteArray>,
        fontNames: List<String>,
        textStyles: Map<Int, List<MasterTextLevelStyle>>,
        slwtTexts: List<SlwtTextEntry>,
        isMaster: Boolean,
        masterPhByType: Map<Int, BoxF> = emptyMap(),
        masterPhByPos: Map<Int, BoxF> = emptyMap(),
        usedSlwtIndices: MutableSet<Int> = mutableSetOf()
    ): DrawingParseOutput {
        var bgFill: SlideFill? = null
        val outShapes = mutableListOf<ParsedShapeResult>()

        fun processSingleSp(
            spHdr: RecordHeader,
            groupParentRect: BoxF?,
            groupInternalRect: BoxF?,
            inheritedFlipH: Boolean,
            inheritedFlipV: Boolean
        ) {
            var spType = 0
            var fDeleted = false
            var fPatriarch = false
            var fGroup = false
            var fFlipH = inheritedFlipH
            var fFlipV = inheritedFlipV
            var fBackground = false
            var clientAnchor: BoxF? = null
            var childAnchor: BoxF? = null
            var fopt = FoptProps()
            var textboxHdr: RecordHeader? = null
            var clientDataHdr: RecordHeader? = null

            for (c in iterChildren(stream, spHdr.bodyStart, spHdr.bodyEnd)) {
                when (c.recType) {
                    OA_FSP -> {
                        spType = c.recInstance
                        if (c.recLen >= 8) {
                            val flags = s32(stream, c.bodyStart + 4)
                            fGroup = (flags and 0x01) != 0
                            fPatriarch = (flags and 0x04) != 0
                            fDeleted = (flags and 0x08) != 0
                            if ((flags and 0x40) != 0) fFlipH = !fFlipH
                            if ((flags and 0x80) != 0) fFlipV = !fFlipV
                            fBackground = (flags and 0x400) != 0
                        }
                    }
                    OA_CLIENT_ANCHOR -> {
                        if (c.recLen == 8) {
                            val top = s16(stream, c.bodyStart).toFloat()
                            val left = s16(stream, c.bodyStart + 2).toFloat()
                            val right = s16(stream, c.bodyStart + 4).toFloat()
                            val bottom = s16(stream, c.bodyStart + 6).toFloat()
                            clientAnchor = BoxF(left, top, right, bottom)
                        } else if (c.recLen >= 16) {
                            val left = s32(stream, c.bodyStart).toFloat()
                            val top = s32(stream, c.bodyStart + 4).toFloat()
                            val right = s32(stream, c.bodyStart + 8).toFloat()
                            val bottom = s32(stream, c.bodyStart + 12).toFloat()
                            clientAnchor = BoxF(left, top, right, bottom)
                        }
                    }
                    OA_CHILD_ANCHOR -> {
                        if (c.recLen >= 16) {
                            val left = s32(stream, c.bodyStart).toFloat()
                            val top = s32(stream, c.bodyStart + 4).toFloat()
                            val right = s32(stream, c.bodyStart + 8).toFloat()
                            val bottom = s32(stream, c.bodyStart + 12).toFloat()
                            childAnchor = BoxF(left, top, right, bottom)
                        }
                    }
                    OA_FOPT, OA_SECONDARY_FOPT, OA_TERTIARY_FOPT -> {
                        fopt = parseFopt(stream, c, fopt)
                    }
                    RT_CLIENT_TEXTBOX -> textboxHdr = c
                    RT_CLIENT_DATA -> clientDataHdr = c
                }
            }

            if (fDeleted || fPatriarch || fGroup) return

            if (fBackground) {
                bgFill = buildFillFromFopt(fopt, colorScheme, pictures)
                    ?: bgFill
                return
            }

            // Placeholder metadata from ClientData -> OEPlaceholderAtom
            var phPos: Int? = null
            var phType: Int? = null
            if (clientDataHdr != null) {
                for (cdChild in iterChildren(stream, clientDataHdr.bodyStart, clientDataHdr.bodyEnd)) {
                    if (cdChild.recType == RT_OE_PLACEHOLDER_ATOM && cdChild.recLen >= 6) {
                        phPos = s32(stream, cdChild.bodyStart)
                        phType = stream[cdChild.bodyStart + 4].toInt() and 0xFF
                    }
                }
            }
            val isPlaceholder = phType != null && phType != 0

            // Compute resolved box
            var resolvedBox = if (groupParentRect != null && groupInternalRect != null && childAnchor != null) {
                val gw = (groupInternalRect.width).takeIf { it != 0f } ?: 1f
                val gh = (groupInternalRect.height).takeIf { it != 0f } ?: 1f
                val nl = groupParentRect.left + (childAnchor.left - groupInternalRect.left) * groupParentRect.width / gw
                val nt = groupParentRect.top + (childAnchor.top - groupInternalRect.top) * groupParentRect.height / gh
                val nr = groupParentRect.left + (childAnchor.right - groupInternalRect.left) * groupParentRect.width / gw
                val nb = groupParentRect.top + (childAnchor.bottom - groupInternalRect.top) * groupParentRect.height / gh
                BoxF(nl, nt, nr, nb)
            } else {
                clientAnchor
            }

            if ((resolvedBox == null || (resolvedBox.width == 0f && resolvedBox.height == 0f)) && isPlaceholder) {
                resolvedBox = (phPos?.let { masterPhByPos[it] } ?: phType?.let { masterPhByType[it] })
            }
            if (resolvedBox == null) return

            val minX = min(resolvedBox.left, resolvedBox.right)
            val minY = min(resolvedBox.top, resolvedBox.bottom)
            val maxX = max(resolvedBox.left, resolvedBox.right)
            val maxY = max(resolvedBox.top, resolvedBox.bottom)
            val boxW = maxX - minX
            val boxH = maxY - minY

            // On Master, record placeholder geometry and skip drawing placeholder boilerplate text
            if (isMaster && isPlaceholder) {
                outShapes.add(
                    ParsedShapeResult(
                        box = BoxF(minX, minY, maxX, maxY),
                        isPlaceholder = true,
                        placeholderType = phType,
                        placeholderPos = phPos,
                        visualElement = null,
                        plainLines = emptyList()
                    )
                )
                return
            }

            // Picture shape (pib or PictureFrame fillBlipIndex)
            val resolvedPicIdx = when {
                fopt.pib > 0 && pictures.containsKey(fopt.pib) -> fopt.pib
                spType == 75 && fopt.fillBlipIndex > 0 && pictures.containsKey(fopt.fillBlipIndex) -> fopt.fillBlipIndex
                else -> 0
            }
            if (resolvedPicIdx > 0) {
                val imgBytes = pictures[resolvedPicIdx]!!
                val stroke = buildStrokeFromFopt(fopt, colorScheme, defaultHasLine = false)
                val transparentColorArgb = fopt.transparentColorRaw?.let {
                    resolveOfficeArtColor(it, colorScheme, 1f)
                }
                val pic = SlideVisualElement.PictureElement(
                    xFrac = minX / slideW,
                    yFrac = minY / slideH,
                    wFrac = boxW / slideW,
                    hFrac = boxH / slideH,
                    rotationDeg = fopt.rotationDeg,
                    flipH = fFlipH,
                    flipV = fFlipV,
                    imageBytes = imgBytes,
                    cropLeftFrac = fopt.cropLeftFrac,
                    cropTopFrac = fopt.cropTopFrac,
                    cropRightFrac = fopt.cropRightFrac,
                    cropBottomFrac = fopt.cropBottomFrac,
                    stroke = stroke,
                    transparentColorArgb = transparentColorArgb
                )
                outShapes.add(
                    ParsedShapeResult(BoxF(minX, minY, maxX, maxY), isPlaceholder, phType, phPos, pic, emptyList())
                )
                if (textboxHdr == null) return
            }

            // Text extraction (direct atoms OR OutlineTextRefAtom referencing SlideListWithText)
            var textBody: SlideTextBody? = null
            var shapeLines: List<String> = emptyList()
            if (textboxHdr != null) {
                val parsedText = parseClientTextbox(
                    stream = stream,
                    textboxHdr = textboxHdr,
                    fopt = fopt,
                    colorScheme = colorScheme,
                    fontNames = fontNames,
                    textStyles = textStyles,
                    slwtTexts = slwtTexts,
                    usedSlwtIndices = usedSlwtIndices,
                    placeholderType = phType
                )
                textBody = parsedText?.first
                shapeLines = parsedText?.second.orEmpty()
            } else if (isPlaceholder && slwtTexts.isNotEmpty()) {
                val nextUnusedIdx = slwtTexts.indices.firstOrNull { it !in usedSlwtIndices }
                if (nextUnusedIdx != null) {
                    usedSlwtIndices.add(nextUnusedIdx)
                    val entry = slwtTexts[nextUnusedIdx]
                    val built = buildTextBodyFromEntry(entry, fopt, colorScheme, fontNames, textStyles)
                    textBody = built
                    shapeLines = normalizeLines(entry.rawText)
                }
            }

            val isLine = spType == 20 || spType in 32..40
            val isTextBoxOnly = spType == 202 || (isPlaceholder && spType == 1 && fopt.fFilledExplicit != true && fopt.fillColorRaw == null)
            val defaultFilled = !isLine && !isTextBoxOnly && spType != 75
            val defaultLine = !isTextBoxOnly && spType != 75

            val fill = if (isLine) null else {
                val wantsFill = fopt.fFilledExplicit ?: (fopt.fillColorRaw != null || fopt.fillBlipIndex > 0 || defaultFilled)
                if (wantsFill) buildFillFromFopt(fopt, colorScheme, pictures) ?: SlideFill.Solid(colorScheme[4]) else null
            }
            val stroke = buildStrokeFromFopt(fopt, colorScheme, defaultHasLine = defaultLine)

            val shapeKind = when {
                isLine -> SlideShapeKind.LINE
                fopt.vertices.isNotEmpty() -> SlideShapeKind.CUSTOM_PATH
                spType == 2 -> SlideShapeKind.ROUND_RECT
                spType == 3 -> SlideShapeKind.ELLIPSE
                spType == 4 -> SlideShapeKind.DIAMOND
                spType == 5 -> SlideShapeKind.TRIANGLE
                spType == 6 -> SlideShapeKind.RIGHT_TRIANGLE
                spType == 13 || spType == 66 -> SlideShapeKind.ARROW_RIGHT
                spType == 67 -> SlideShapeKind.ARROW_LEFT
                spType == 9 -> SlideShapeKind.HEXAGON
                spType == 12 -> SlideShapeKind.STAR
                else -> SlideShapeKind.RECTANGLE
            }

            val customPaths = if (shapeKind == SlideShapeKind.CUSTOM_PATH) {
                buildCustomPathsFromFopt(fopt)
            } else emptyList()

            if (fill == null && stroke == null && textBody == null) return

            val element = SlideVisualElement.ShapeElement(
                xFrac = minX / slideW,
                yFrac = minY / slideH,
                wFrac = boxW / slideW,
                hFrac = boxH / slideH,
                rotationDeg = fopt.rotationDeg,
                flipH = fFlipH,
                flipV = fFlipV,
                kind = shapeKind,
                roundRadiusFrac = 0.12f,
                customPaths = customPaths,
                fill = fill,
                stroke = stroke,
                textBody = textBody
            )
            outShapes.add(
                ParsedShapeResult(BoxF(minX, minY, maxX, maxY), isPlaceholder, phType, phPos, element, shapeLines)
            )
        }

        fun walkSpgr(
            spgrHdr: RecordHeader,
            parentBox: BoxF?,
            internalBox: BoxF?,
            isRootGroup: Boolean,
            flipH: Boolean,
            flipV: Boolean
        ) {
            val children = iterChildren(stream, spgrHdr.bodyStart, spgrHdr.bodyEnd).toList()
            if (!isRootGroup && children.isNotEmpty() && children.first().recType == OA_SP_CONTAINER) {
                // First child defines group bounds + internal FSPGR coords
                val grpHdr = children.first()
                var grpAnchor: BoxF? = null
                var grpChildAnchor: BoxF? = null
                var fspgr: BoxF? = null
                var grpFlipH = flipH
                var grpFlipV = flipV
                var grpDeleted = false

                for (gc in iterChildren(stream, grpHdr.bodyStart, grpHdr.bodyEnd)) {
                    when (gc.recType) {
                        OA_FSP -> if (gc.recLen >= 8) {
                            val flags = s32(stream, gc.bodyStart + 4)
                            grpDeleted = (flags and 0x08) != 0
                            if ((flags and 0x40) != 0) grpFlipH = !grpFlipH
                            if ((flags and 0x80) != 0) grpFlipV = !grpFlipV
                        }
                        OA_FSPGR -> if (gc.recLen >= 16) {
                            fspgr = BoxF(
                                s32(stream, gc.bodyStart).toFloat(),
                                s32(stream, gc.bodyStart + 4).toFloat(),
                                s32(stream, gc.bodyStart + 8).toFloat(),
                                s32(stream, gc.bodyStart + 12).toFloat()
                            )
                        }
                        OA_CLIENT_ANCHOR -> if (gc.recLen == 8) {
                            val t = s16(stream, gc.bodyStart).toFloat()
                            val l = s16(stream, gc.bodyStart + 2).toFloat()
                            val r = s16(stream, gc.bodyStart + 4).toFloat()
                            val b = s16(stream, gc.bodyStart + 6).toFloat()
                            grpAnchor = BoxF(l, t, r, b)
                        } else if (gc.recLen >= 16) {
                            val l = s32(stream, gc.bodyStart).toFloat()
                            val t = s32(stream, gc.bodyStart + 4).toFloat()
                            val r = s32(stream, gc.bodyStart + 8).toFloat()
                            val b = s32(stream, gc.bodyStart + 12).toFloat()
                            grpAnchor = BoxF(l, t, r, b)
                        }
                        OA_CHILD_ANCHOR -> if (gc.recLen >= 16) {
                            grpChildAnchor = BoxF(
                                s32(stream, gc.bodyStart).toFloat(),
                                s32(stream, gc.bodyStart + 4).toFloat(),
                                s32(stream, gc.bodyStart + 8).toFloat(),
                                s32(stream, gc.bodyStart + 12).toFloat()
                            )
                        }
                    }
                }
                if (grpDeleted) return

                val mappedParentBox = if (parentBox != null && internalBox != null && grpChildAnchor != null) {
                    val gw = internalBox.width.takeIf { it != 0f } ?: 1f
                    val gh = internalBox.height.takeIf { it != 0f } ?: 1f
                    BoxF(
                        parentBox.left + (grpChildAnchor.left - internalBox.left) * parentBox.width / gw,
                        parentBox.top + (grpChildAnchor.top - internalBox.top) * parentBox.height / gh,
                        parentBox.left + (grpChildAnchor.right - internalBox.left) * parentBox.width / gw,
                        parentBox.top + (grpChildAnchor.bottom - internalBox.top) * parentBox.height / gh
                    )
                } else {
                    grpAnchor ?: grpChildAnchor
                }

                for (i in 1 until children.size) {
                    val ch = children[i]
                    when (ch.recType) {
                        OA_SP_CONTAINER -> processSingleSp(ch, mappedParentBox, fspgr, grpFlipH, grpFlipV)
                        OA_SPGR_CONTAINER -> walkSpgr(ch, mappedParentBox, fspgr, false, grpFlipH, grpFlipV)
                    }
                }
            } else {
                for (ch in children) {
                    when (ch.recType) {
                        OA_SP_CONTAINER -> processSingleSp(ch, parentBox, internalBox, flipH, flipV)
                        OA_SPGR_CONTAINER -> walkSpgr(ch, parentBox, internalBox, false, flipH, flipV)
                    }
                }
            }
        }

        for (child in iterChildren(stream, dgHdr.bodyStart, dgHdr.bodyEnd)) {
            when (child.recType) {
                OA_SPGR_CONTAINER -> walkSpgr(child, null, null, isRootGroup = true, flipH = false, flipV = false)
                OA_SP_CONTAINER -> processSingleSp(child, null, null, false, false)
            }
        }

        return DrawingParseOutput(bgFill, outShapes)
    }

    private fun parseFopt(stream: ByteArray, hdr: RecordHeader, initial: FoptProps): FoptProps {
        val count = hdr.recInstance
        val tableBytes = count * 6
        if (hdr.recLen < tableBytes) return initial

        var p = initial
        var complexCursor = hdr.bodyStart + tableBytes
        for (i in 0 until count) {
            val entryPos = hdr.bodyStart + i * 6
            val opid = u16(stream, entryPos)
            val propId = opid and 0x3FFF
            val fComplex = (opid and 0x8000) != 0
            val opVal = s32(stream, entryPos + 2)

            if (fComplex) {
                val len = opVal.coerceAtLeast(0)
                val cStart = complexCursor
                val cEnd = min(hdr.bodyEnd, cStart + len)
                complexCursor = cEnd
                if (cEnd > cStart) {
                    when (propId) {
                        0x0145 -> p = p.copy(vertices = parseMsoVertices(stream, cStart, cEnd))
                        0x0146 -> p = p.copy(segments = parseMsoSegments(stream, cStart, cEnd))
                        0x0197 -> p = p.copy(fillShadeColors = parseMsoShadeColors(stream, cStart, cEnd))
                    }
                }
            } else {
                when (propId) {
                    0x0004 -> p = p.copy(rotationDeg = opVal / 65536f)
                    0x0081 -> p = p.copy(marginLeftPt = (opVal / 12700f).coerceIn(0f, 72f))
                    0x0082 -> p = p.copy(marginTopPt = (opVal / 12700f).coerceIn(0f, 72f))
                    0x0083 -> p = p.copy(marginRightPt = (opVal / 12700f).coerceIn(0f, 72f))
                    0x0084 -> p = p.copy(marginBottomPt = (opVal / 12700f).coerceIn(0f, 72f))
                    0x0087 -> p = p.copy(anchorText = opVal)
                    0x0100 -> p = p.copy(cropTopFrac = (opVal / 65536f).coerceIn(0f, 0.9f))
                    0x0101 -> p = p.copy(cropBottomFrac = (opVal / 65536f).coerceIn(0f, 0.9f))
                    0x0102 -> p = p.copy(cropLeftFrac = (opVal / 65536f).coerceIn(0f, 0.9f))
                    0x0103 -> p = p.copy(cropRightFrac = (opVal / 65536f).coerceIn(0f, 0.9f))
                    0x0104 -> p = p.copy(pib = opVal)
                    0x0107 -> if (((opVal ushr 24) and 0xFF) != 0xFF) {
                        p = p.copy(transparentColorRaw = opVal)
                    }
                    0x0140 -> p = p.copy(geoLeft = opVal)
                    0x0141 -> p = p.copy(geoTop = opVal)
                    0x0142 -> p = p.copy(geoRight = opVal)
                    0x0143 -> p = p.copy(geoBottom = opVal)
                    0x0144 -> p = p.copy(shapePath = opVal)
                    0x0180 -> p = p.copy(fillType = opVal)
                    0x0181 -> p = p.copy(fillColorRaw = opVal)
                    0x0182 -> p = p.copy(fillOpacity = (opVal / 65536f).coerceIn(0f, 1f))
                    0x0183 -> p = p.copy(fillBackColorRaw = opVal)
                    0x0184 -> p = p.copy(fillBackOpacity = (opVal / 65536f).coerceIn(0f, 1f))
                    0x0186 -> p = p.copy(fillBlipIndex = opVal)
                    0x018B -> p = p.copy(fillAngleDeg = 90f - (opVal / 65536f))
                    0x01BF -> {
                        if ((opVal and 0x00100000) != 0) {
                            p = p.copy(fFilledExplicit = (opVal and 0x0010) != 0)
                        }
                    }
                    0x01C0 -> p = p.copy(lineColorRaw = opVal)
                    0x01C1 -> p = p.copy(lineOpacity = (opVal / 65536f).coerceIn(0f, 1f))
                    0x01CB -> p = p.copy(lineWidthPt = (opVal / 12700f).coerceIn(0.4f, 24f))
                    0x01CE -> p = p.copy(lineDashing = opVal)
                    0x01FF -> {
                        if ((opVal and 0x00080000) != 0) {
                            p = p.copy(fLineExplicit = (opVal and 0x0008) != 0)
                        }
                    }
                }
            }
        }
        return p
    }

    private fun parseMsoVertices(stream: ByteArray, start: Int, end: Int): List<Pair<Float, Float>> {
        if (start + 6 > end) return emptyList()
        val nElems = u16(stream, start)
        val cbElem = u16(stream, start + 4)
        var pos = start + 6
        val out = ArrayList<Pair<Float, Float>>(nElems)
        for (i in 0 until nElems) {
            when (cbElem) {
                8 -> {
                    if (pos + 8 > end) break
                    out.add(s32(stream, pos).toFloat() to s32(stream, pos + 4).toFloat())
                    pos += 8
                }
                else -> { // 4 bytes (2 x s16) or 0xFFF0
                    if (pos + 4 > end) break
                    out.add(s16(stream, pos).toFloat() to s16(stream, pos + 2).toFloat())
                    pos += 4
                }
            }
        }
        return out
    }

    private fun parseMsoSegments(stream: ByteArray, start: Int, end: Int): List<Int> {
        if (start + 6 > end) return emptyList()
        val nElems = u16(stream, start)
        val cbElem = u16(stream, start + 4).coerceAtLeast(2)
        var pos = start + 6
        val out = ArrayList<Int>(nElems)
        for (i in 0 until nElems) {
            if (pos + 2 > end) break
            out.add(u16(stream, pos))
            pos += cbElem
        }
        return out
    }

    private fun parseMsoShadeColors(stream: ByteArray, start: Int, end: Int): List<Pair<Int, Float>> {
        if (start + 6 > end) return emptyList()
        val nElems = u16(stream, start)
        val cbElem = u16(stream, start + 4).coerceAtLeast(8)
        var pos = start + 6
        val out = ArrayList<Pair<Int, Float>>(nElems)
        for (i in 0 until nElems) {
            if (pos + 8 > end) break
            val col = s32(stream, pos)
            val stop = (s32(stream, pos + 4) / 65536f).coerceIn(0f, 1f)
            out.add(col to stop)
            pos += cbElem
        }
        return out
    }

    private fun buildCustomPathsFromFopt(fopt: FoptProps): List<List<SlidePathCmd>> {
        val verts = fopt.vertices
        if (verts.isEmpty()) return emptyList()
        val minX = fopt.geoLeft.toFloat()
        val minY = fopt.geoTop.toFloat()
        val spanX = (fopt.geoRight - fopt.geoLeft).toFloat().takeIf { it != 0f } ?: 21600f
        val spanY = (fopt.geoBottom - fopt.geoTop).toFloat().takeIf { it != 0f } ?: 21600f

        fun norm(pt: Pair<Float, Float>): Pair<Float, Float> =
            ((pt.first - minX) / spanX) to ((pt.second - minY) / spanY)

        val cmds = mutableListOf<SlidePathCmd>()
        if (fopt.segments.isEmpty()) {
            val first = norm(verts[0])
            cmds.add(SlidePathCmd.MoveTo(first.first, first.second))
            for (i in 1 until verts.size) {
                val p = norm(verts[i])
                cmds.add(SlidePathCmd.LineTo(p.first, p.second))
            }
            if (fopt.shapePath % 2 == 1) cmds.add(SlidePathCmd.Close)
            return listOf(cmds)
        }

        var vIdx = 0
        for (seg in fopt.segments) {
            val type = (seg ushr 13) and 0x07
            val count = seg and 0x1FFF
            when (type) {
                0 -> { // lineTo
                    val n = count.coerceAtLeast(1)
                    repeat(n) {
                        if (vIdx < verts.size) {
                            val p = norm(verts[vIdx++])
                            cmds.add(SlidePathCmd.LineTo(p.first, p.second))
                        }
                    }
                }
                1 -> { // curveTo (cubic Bezier)
                    val n = count.coerceAtLeast(1)
                    repeat(n) {
                        if (vIdx + 2 < verts.size) {
                            val c1 = norm(verts[vIdx++])
                            val c2 = norm(verts[vIdx++])
                            val ep = norm(verts[vIdx++])
                            cmds.add(SlidePathCmd.CubicTo(c1.first, c1.second, c2.first, c2.second, ep.first, ep.second))
                        }
                    }
                }
                2 -> { // moveTo
                    if (vIdx < verts.size) {
                        val p = norm(verts[vIdx++])
                        cmds.add(SlidePathCmd.MoveTo(p.first, p.second))
                    }
                }
                3 -> cmds.add(SlidePathCmd.Close)
                4 -> break // end
                5 -> { // escape
                    val escCode = (seg ushr 8) and 0x1F
                    val escCnt = seg and 0xFF
                    if (escCode == 9 && escCnt >= 2) {
                        var rem = escCnt
                        while (rem >= 2 && vIdx + 1 < verts.size) {
                            val c = norm(verts[vIdx++])
                            val ep = norm(verts[vIdx++])
                            cmds.add(SlidePathCmd.QuadTo(c.first, c.second, ep.first, ep.second))
                            rem -= 2
                        }
                    } else {
                        vIdx = (vIdx + escCnt).coerceAtMost(verts.size)
                    }
                }
            }
        }
        return if (cmds.isEmpty()) emptyList() else listOf(cmds)
    }

    private fun buildFillFromFopt(
        fopt: FoptProps,
        colorScheme: IntArray,
        pictures: Map<Int, ByteArray>
    ): SlideFill? {
        if (fopt.fFilledExplicit == false) return null
        if (fopt.fillType == 3 && fopt.fillBlipIndex > 0) {
            pictures[fopt.fillBlipIndex]?.let { return SlideFill.ImageFill(it) }
        }
        val c1 = fopt.fillColorRaw?.let { resolveOfficeArtColor(it, colorScheme, fopt.fillOpacity) }
        val c2 = fopt.fillBackColorRaw?.let { resolveOfficeArtColor(it, colorScheme, fopt.fillBackOpacity) }
        if (fopt.fillType in 4..8) {
            if (fopt.fillShadeColors.size >= 2) {
                val cols = fopt.fillShadeColors.map { (raw, _) -> resolveOfficeArtColor(raw, colorScheme, fopt.fillOpacity) }
                val stops = fopt.fillShadeColors.map { (_, pos) -> pos }
                return SlideFill.LinearGradient(cols, stops, fopt.fillAngleDeg)
            }
            if (c1 != null && c2 != null) {
                return SlideFill.LinearGradient(listOf(c1, c2), listOf(0f, 1f), fopt.fillAngleDeg)
            }
        }
        if (c1 != null) return SlideFill.Solid(c1)
        return null
    }

    private fun buildStrokeFromFopt(
        fopt: FoptProps,
        colorScheme: IntArray,
        defaultHasLine: Boolean
    ): SlideStroke? {
        val wantsLine = fopt.fLineExplicit ?: (fopt.lineColorRaw != null || fopt.lineWidthPt != null || defaultHasLine)
        if (!wantsLine) return null
        val col = fopt.lineColorRaw?.let { resolveOfficeArtColor(it, colorScheme, fopt.lineOpacity) }
            ?: colorScheme[1]
        val w = fopt.lineWidthPt ?: 0.75f
        return SlideStroke(colorArgb = col, widthPt = w, dashed = fopt.lineDashing != 0)
    }

    private fun parseClientTextbox(
        stream: ByteArray,
        textboxHdr: RecordHeader,
        fopt: FoptProps,
        colorScheme: IntArray,
        fontNames: List<String>,
        textStyles: Map<Int, List<MasterTextLevelStyle>>,
        slwtTexts: List<SlwtTextEntry>,
        usedSlwtIndices: MutableSet<Int>,
        placeholderType: Int?
    ): Pair<SlideTextBody, List<String>>? {
        var textType = when (placeholderType) {
            13 -> 0 // Title
            15 -> 6 // CenterTitle
            16 -> 5 // CenterBody / Subtitle
            else -> 4
        }
        var rawText: String? = null
        var styleBytes: ByteArray? = null
        var outlineRefIndex: Int? = null

        for (child in iterChildren(stream, textboxHdr.bodyStart, textboxHdr.bodyEnd)) {
            when (child.recType) {
                RT_OUTLINE_TEXT_REF_ATOM -> {
                    if (child.recLen >= 4) outlineRefIndex = s32(stream, child.bodyStart)
                }
                RT_TEXT_HEADER_ATOM -> {
                    if (child.recLen >= 4) textType = s32(stream, child.bodyStart)
                }
                RT_TEXT_CHARS_ATOM -> {
                    rawText = String(stream, child.bodyStart, child.recLen - (child.recLen % 2), Charsets.UTF_16LE)
                }
                RT_TEXT_BYTES_ATOM -> {
                    rawText = String(stream, child.bodyStart, child.recLen, LATIN1)
                }
                RT_STYLE_TEXT_PROP_ATOM -> {
                    styleBytes = stream.copyOfRange(child.bodyStart, child.bodyEnd)
                }
            }
        }

        val entry = if (rawText != null) {
            SlwtTextEntry(textType, rawText!!, styleBytes)
        } else if (outlineRefIndex != null && outlineRefIndex!! in slwtTexts.indices) {
            usedSlwtIndices.add(outlineRefIndex!!)
            slwtTexts[outlineRefIndex!!]
        } else {
            return null
        }

        val lines = normalizeLines(entry.rawText)
        if (lines.isEmpty()) return null
        val textBody = buildTextBodyFromEntry(entry, fopt, colorScheme, fontNames, textStyles)
        return textBody to lines
    }

    private fun buildTextBodyFromEntry(
        entry: SlwtTextEntry,
        fopt: FoptProps,
        colorScheme: IntArray,
        fontNames: List<String>,
        textStyles: Map<Int, List<MasterTextLevelStyle>>
    ): SlideTextBody {
        val masterLevels = textStyles[entry.textType] ?: textStyles[1] ?: emptyList()
        val raw = entry.rawText
        val charCount = raw.length

        data class PfRun(
            val start: Int,
            val end: Int,
            val level: Int,
            val hasBullet: Boolean?,
            val bulletChar: Char?,
            val bulletColorArgb: Int?,
            val align: SlideTextAlign?,
            val leftMarginPt: Float?,
            val indentPt: Float?,
            val spaceAfterPt: Float?
        )

        data class CfRun(
            val start: Int,
            val end: Int,
            val bold: Boolean?,
            val italic: Boolean?,
            val underline: Boolean?,
            val shadow: Boolean?,
            val fontSizePt: Float?,
            val colorArgb: Int?,
            val fontFamily: String?
        )

        val pfRuns = mutableListOf<PfRun>()
        val cfRuns = mutableListOf<CfRun>()

        val st = entry.styleBody
        if (st != null && st.size >= 8) {
            runCatching {
                var pos = 0
                var covered = 0
                val targetLen = charCount + 1
                while (covered < targetLen && pos + 10 <= st.size) {
                    val count = s32(st, pos).coerceAtLeast(1)
                    val level = u16(st, pos + 4).coerceIn(0, 4)
                    val mask = s32(st, pos + 6)
                    pos += 10

                    var hasBullet: Boolean? = null
                    var bulletChar: Char? = null
                    var bulletCol: Int? = null
                    var align: SlideTextAlign? = null
                    var leftMarginPt: Float? = null
                    var indentPt: Float? = null
                    var spaceAfterPt: Float? = null

                    if ((mask and 0x000F) != 0 && pos + 2 <= st.size) {
                        val bf = u16(st, pos); pos += 2
                        if ((mask and 0x0001) != 0) hasBullet = (bf and 0x01) != 0
                    }
                    if ((mask and 0x0080) != 0 && pos + 2 <= st.size) {
                        val bc = u16(st, pos); pos += 2
                        if (bc in 0x20..0xFFFF) bulletChar = bc.toChar()
                    }
                    if ((mask and 0x0010) != 0 && pos + 2 <= st.size) pos += 2 // bulletFontRef
                    if ((mask and 0x0040) != 0 && pos + 2 <= st.size) pos += 2 // bulletSize
                    if ((mask and 0x0020) != 0 && pos + 4 <= st.size) {
                        bulletCol = resolveColorIndexStruct(st, pos, colorScheme)
                        pos += 4
                    }
                    if ((mask and 0x0800) != 0 && pos + 2 <= st.size) {
                        align = when (u16(st, pos)) {
                            1 -> SlideTextAlign.CENTER
                            2 -> SlideTextAlign.RIGHT
                            3 -> SlideTextAlign.JUSTIFY
                            else -> SlideTextAlign.LEFT
                        }
                        pos += 2
                    }
                    if ((mask and 0x1000) != 0 && pos + 2 <= st.size) pos += 2 // lineSpacing
                    if ((mask and 0x2000) != 0 && pos + 2 <= st.size) pos += 2 // spaceBefore
                    if ((mask and 0x4000) != 0 && pos + 2 <= st.size) {
                        val sp = s16(st, pos)
                        if (sp >= 0) spaceAfterPt = (sp / 8f).coerceAtMost(40f)
                        pos += 2
                    }
                    if ((mask and 0x0100) != 0 && pos + 2 <= st.size) {
                        val lm = s16(st, pos)
                        if (lm >= 0) leftMarginPt = lm / 8f
                        pos += 2
                    }
                    if ((mask and 0x0400) != 0 && pos + 2 <= st.size) {
                        val ind = s16(st, pos)
                        indentPt = ind / 8f
                        pos += 2
                    }
                    if ((mask and 0x8000) != 0 && pos + 2 <= st.size) pos += 2 // defaultTabSize
                    if ((mask and 0x00100000) != 0 && pos + 2 <= st.size) {
                        val tabCnt = u16(st, pos); pos += 2
                        pos = (pos + tabCnt * 4).coerceAtMost(st.size)
                    }
                    if ((mask and 0x00010000) != 0 && pos + 2 <= st.size) pos += 2 // fontAlign
                    if ((mask and 0x000E0000) != 0 && pos + 2 <= st.size) pos += 2 // wrapFlags
                    if ((mask and 0x00200000) != 0 && pos + 2 <= st.size) pos += 2 // textDirection

                    pfRuns.add(
                        PfRun(covered, covered + count, level, hasBullet, bulletChar, bulletCol, align, leftMarginPt, indentPt, spaceAfterPt)
                    )
                    covered += count
                }

                covered = 0
                while (covered < targetLen && pos + 8 <= st.size) {
                    val count = s32(st, pos).coerceAtLeast(1)
                    val mask = s32(st, pos + 4)
                    pos += 8

                    var bold: Boolean? = null
                    var italic: Boolean? = null
                    var underline: Boolean? = null
                    var shadow: Boolean? = null
                    var fontFamily: String? = null
                    var fontSizePt: Float? = null
                    var colorArgb: Int? = null

                    if ((mask and 0x0000FFFF) != 0 && pos + 2 <= st.size) {
                        val cfFlags = u16(st, pos); pos += 2
                        if ((mask and 0x0001) != 0) bold = (cfFlags and 0x01) != 0
                        if ((mask and 0x0002) != 0) italic = (cfFlags and 0x02) != 0
                        if ((mask and 0x0004) != 0) underline = (cfFlags and 0x04) != 0
                        if ((mask and 0x0010) != 0) shadow = (cfFlags and 0x10) != 0
                    }
                    if ((mask and 0x00010000) != 0 && pos + 2 <= st.size) {
                        val fontIdx = u16(st, pos); pos += 2
                        fontFamily = fontNames.getOrNull(fontIdx)
                    }
                    if ((mask and 0x00200000) != 0 && pos + 2 <= st.size) pos += 2 // oldEAFontRef
                    if ((mask and 0x00400000) != 0 && pos + 2 <= st.size) {
                        val ansiIdx = u16(st, pos); pos += 2
                        if (fontFamily.isNullOrBlank()) {
                            fontFamily = fontNames.getOrNull(ansiIdx)
                        }
                    }
                    if ((mask and 0x00800000) != 0 && pos + 2 <= st.size) pos += 2 // symbolFontRef
                    if ((mask and 0x00020000) != 0 && pos + 2 <= st.size) {
                        val sz = u16(st, pos); pos += 2
                        if (sz in 4..200) fontSizePt = sz.toFloat()
                    }
                    if ((mask and 0x00040000) != 0 && pos + 4 <= st.size) {
                        colorArgb = resolveColorIndexStruct(st, pos, colorScheme)
                        pos += 4
                    }
                    if ((mask and 0x00080000) != 0 && pos + 2 <= st.size) pos += 2 // position

                    cfRuns.add(CfRun(covered, covered + count, bold, italic, underline, shadow, fontSizePt, colorArgb, fontFamily))
                    covered += count
                }
            }
        }

        // Split rawText by '\r' or '\n' keeping character offsets for PF/CF run matching
        val paragraphs = mutableListOf<SlideParagraph>()
        var lineStart = 0
        for (i in 0..raw.length) {
            val isBreak = (i == raw.length) || raw[i] == '\r' || raw[i] == '\n'
            if (!isBreak) continue
            val pText = raw.substring(lineStart, i).replace('\u000B', '\n')
            val pf = pfRuns.firstOrNull { lineStart in it.start until it.end }
            val lvl = pf?.level ?: 0
            val mStyle = masterLevels.getOrNull(lvl) ?: masterLevels.firstOrNull()

            val defaultSz = mStyle?.fontSizePt ?: when (entry.textType) {
                0, 6 -> 38f
                5 -> 24f
                1, 7, 8 -> 20f
                else -> 16f
            }
            val defaultCol = mStyle?.colorArgb ?: if (entry.textType == 0 || entry.textType == 6) colorScheme[3] else colorScheme[1]
            val defaultAlign = mStyle?.align ?: if (entry.textType == 0 || entry.textType == 6) SlideTextAlign.CENTER else SlideTextAlign.LEFT
            val defaultBold = mStyle?.bold ?: false
            val defaultShadow = mStyle?.shadow ?: false
            val defaultFamily = mStyle?.fontFamily ?: "Sans"

            val hasBullet = pf?.hasBullet ?: mStyle?.hasBullet ?: false
            val bulletStr = if (hasBullet && pText.isNotBlank()) {
                (pf?.bulletChar ?: mStyle?.bulletChar ?: '•').let { ch ->
                    if (ch.code >= 0xF000) "•" else ch.toString()
                }
            } else null

            val runs = mutableListOf<SlideTextRun>()
            if (cfRuns.isEmpty()) {
                runs.add(
                    SlideTextRun(
                        text = cleanControlChars(pText),
                        fontSizePt = defaultSz,
                        colorArgb = defaultCol,
                        bold = defaultBold,
                        italic = mStyle?.italic ?: false,
                        underline = mStyle?.underline ?: false,
                        fontFamily = defaultFamily,
                        shadow = defaultShadow,
                        shadowColorArgb = colorScheme[2]
                    )
                )
            } else {
                var cursor = lineStart
                while (cursor < i) {
                    val cf = cfRuns.firstOrNull { cursor in it.start until it.end }
                    val segEnd = min(i, cf?.end ?: i).coerceAtLeast(cursor + 1)
                    val segStr = cleanControlChars(raw.substring(cursor, segEnd))
                    if (segStr.isNotEmpty()) {
                        runs.add(
                            SlideTextRun(
                                text = segStr,
                                fontSizePt = cf?.fontSizePt ?: defaultSz,
                                colorArgb = cf?.colorArgb ?: defaultCol,
                                bold = cf?.bold ?: defaultBold,
                                italic = cf?.italic ?: mStyle?.italic ?: false,
                                underline = cf?.underline ?: mStyle?.underline ?: false,
                                fontFamily = cf?.fontFamily ?: defaultFamily,
                                shadow = cf?.shadow ?: defaultShadow,
                                shadowColorArgb = colorScheme[2]
                            )
                        )
                    }
                    cursor = segEnd
                }
            }

            if (runs.isEmpty()) {
                runs.add(SlideTextRun("", fontSizePt = defaultSz, colorArgb = defaultCol))
            }

            paragraphs.add(
                SlideParagraph(
                    runs = runs,
                    align = pf?.align ?: defaultAlign,
                    bullet = bulletStr,
                    bulletColorArgb = pf?.bulletColorArgb ?: runs.firstOrNull()?.colorArgb,
                    indentLevel = lvl,
                    marginLeftPt = pf?.leftMarginPt ?: mStyle?.leftMarginPt ?: (lvl * 14f),
                    indentPt = pf?.indentPt ?: mStyle?.indentPt ?: 0f,
                    spaceAfterPt = pf?.spaceAfterPt ?: 4f
                )
            )
            lineStart = i + 1
        }

        val vAlign = when (fopt.anchorText) {
            1, 4 -> SlideVerticalAlign.MIDDLE
            2, 5 -> SlideVerticalAlign.BOTTOM
            else -> SlideVerticalAlign.TOP
        }
        return SlideTextBody(
            paragraphs = paragraphs,
            verticalAlign = vAlign,
            marginLeftPt = fopt.marginLeftPt,
            marginTopPt = fopt.marginTopPt,
            marginRightPt = fopt.marginRightPt,
            marginBottomPt = fopt.marginBottomPt
        )
    }

    private fun parseTxMasterStyleAtom(
        stream: ByteArray,
        start: Int,
        end: Int,
        colorScheme: IntArray,
        fontNames: List<String> = emptyList()
    ): List<MasterTextLevelStyle> {
        if (start + 2 > end) return emptyList()
        val cLevels = u16(stream, start).coerceIn(0, 5)
        var pos = start + 2
        val out = mutableListOf<MasterTextLevelStyle>()
        runCatching {
            for (lvl in 0 until cLevels) {
                if (pos + 4 > end) break
                val pfMask = s32(stream, pos); pos += 4
                var hasBullet: Boolean? = null
                var bulletChar: Char? = null
                var align: SlideTextAlign? = null
                var leftMargin: Float? = null
                var indent: Float? = null

                if ((pfMask and 0x000F) != 0 && pos + 2 <= end) {
                    val bf = u16(stream, pos); pos += 2
                    if ((pfMask and 0x0001) != 0) hasBullet = (bf and 0x01) != 0
                }
                if ((pfMask and 0x0080) != 0 && pos + 2 <= end) {
                    val bc = u16(stream, pos); pos += 2
                    if (bc in 0x20..0xFFFF) bulletChar = bc.toChar()
                }
                if ((pfMask and 0x0010) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x0040) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x0020) != 0 && pos + 4 <= end) pos += 4
                if ((pfMask and 0x0800) != 0 && pos + 2 <= end) {
                    align = when (u16(stream, pos)) {
                        1 -> SlideTextAlign.CENTER
                        2 -> SlideTextAlign.RIGHT
                        3 -> SlideTextAlign.JUSTIFY
                        else -> SlideTextAlign.LEFT
                    }
                    pos += 2
                }
                if ((pfMask and 0x1000) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x2000) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x4000) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x0100) != 0 && pos + 2 <= end) {
                    val lm = s16(stream, pos); if (lm >= 0) leftMargin = lm / 8f
                    pos += 2
                }
                if ((pfMask and 0x0400) != 0 && pos + 2 <= end) {
                    indent = s16(stream, pos) / 8f
                    pos += 2
                }
                if ((pfMask and 0x8000) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x00100000) != 0 && pos + 2 <= end) {
                    val tc = u16(stream, pos); pos = (pos + 2 + tc * 4).coerceAtMost(end)
                }
                if ((pfMask and 0x00010000) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x000E0000) != 0 && pos + 2 <= end) pos += 2
                if ((pfMask and 0x00200000) != 0 && pos + 2 <= end) pos += 2

                var bold: Boolean? = null
                var italic: Boolean? = null
                var underline: Boolean? = null
                var shadow: Boolean? = null
                var fontFamily: String? = null
                var fontSizePt: Float? = null
                var colorArgb: Int? = null
                if (pos + 4 <= end) {
                    val cfMask = s32(stream, pos); pos += 4
                    if ((cfMask and 0x0000FFFF) != 0 && pos + 2 <= end) {
                        val cf = u16(stream, pos); pos += 2
                        if ((cfMask and 0x0001) != 0) bold = (cf and 0x01) != 0
                        if ((cfMask and 0x0002) != 0) italic = (cf and 0x02) != 0
                        if ((cfMask and 0x0004) != 0) underline = (cf and 0x04) != 0
                        if ((cfMask and 0x0010) != 0) shadow = (cf and 0x10) != 0
                    }
                    if ((cfMask and 0x00010000) != 0 && pos + 2 <= end) {
                        val idx = u16(stream, pos); pos += 2
                        fontFamily = fontNames.getOrNull(idx)
                    }
                    if ((cfMask and 0x00200000) != 0 && pos + 2 <= end) pos += 2
                    if ((cfMask and 0x00400000) != 0 && pos + 2 <= end) {
                        val idx = u16(stream, pos); pos += 2
                        if (fontFamily.isNullOrBlank()) fontFamily = fontNames.getOrNull(idx)
                    }
                    if ((cfMask and 0x00800000) != 0 && pos + 2 <= end) pos += 2
                    if ((cfMask and 0x00020000) != 0 && pos + 2 <= end) {
                        val sz = u16(stream, pos); pos += 2
                        if (sz in 6..200) fontSizePt = sz.toFloat()
                    }
                    if ((cfMask and 0x00040000) != 0 && pos + 4 <= end) {
                        colorArgb = resolveColorIndexStruct(stream, pos, colorScheme)
                        pos += 4
                    }
                    if ((cfMask and 0x00080000) != 0 && pos + 2 <= end) pos += 2
                }

                out.add(
                    MasterTextLevelStyle(
                        hasBullet = hasBullet,
                        bulletChar = bulletChar,
                        align = align,
                        fontSizePt = fontSizePt,
                        colorArgb = colorArgb,
                        bold = bold,
                        italic = italic,
                        underline = underline,
                        shadow = shadow,
                        fontFamily = fontFamily,
                        leftMarginPt = leftMargin,
                        indentPt = indent
                    )
                )
            }
        }
        return out
    }

    private fun parseBStoreContainer(
        stream: ByteArray,
        start: Int,
        end: Int,
        bstoreOffsets: MutableList<Int>,
        embeddedBlips: MutableMap<Int, ByteArray>
    ) {
        for (child in iterChildren(stream, start, end)) {
            when (child.recType) {
                OA_DGG_CONTAINER, OA_BSTORE_CONTAINER -> {
                    parseBStoreContainer(stream, child.bodyStart, child.bodyEnd, bstoreOffsets, embeddedBlips)
                }
                OA_FBSE -> {
                    val idx1Based = bstoreOffsets.size + 1
                    val foDelay = if (child.recLen >= 36) s32(stream, child.bodyStart + 28) else -1
                    bstoreOffsets.add(foDelay)
                    val cbName = if (child.recLen >= 36) (stream[child.bodyStart + 33].toInt() and 0xFF) else 0
                    val inlinePos = child.bodyStart + 36 + cbName
                    if (inlinePos + 8 < child.bodyEnd) {
                        decodeBlipAt(stream, inlinePos, child.bodyEnd)?.let { embeddedBlips[idx1Based] = it }
                    }
                }
            }
        }
    }

    private fun buildPictureLookup(
        picturesStream: ByteArray,
        bstoreOffsets: List<Int>,
        embeddedBlips: Map<Int, ByteArray>
    ): Map<Int, ByteArray> {
        val out = LinkedHashMap<Int, ByteArray>(embeddedBlips)
        if (picturesStream.isEmpty()) return out

        if (bstoreOffsets.isNotEmpty()) {
            bstoreOffsets.forEachIndexed { i, foDelay ->
                val pib = i + 1
                if (!out.containsKey(pib) && foDelay in 0 until picturesStream.size - 8) {
                    decodeBlipAt(picturesStream, foDelay, picturesStream.size)?.let { out[pib] = it }
                }
            }
        }

        if (out.isEmpty()) {
            var pos = 0
            var pib = 1
            while (pos + 8 <= picturesStream.size) {
                val hdr = readHeader(picturesStream, pos, picturesStream.size) ?: break
                decodeBlipRecord(picturesStream, hdr)?.let { out[pib] = it }
                pib++
                pos = hdr.bodyEnd
            }
        }
        return out
    }

    private fun decodeBlipAt(stream: ByteArray, offset: Int, limit: Int): ByteArray? {
        val hdr = readHeader(stream, offset, limit) ?: return null
        return decodeBlipRecord(stream, hdr)
    }

    private fun decodeBlipRecord(stream: ByteArray, hdr: RecordHeader): ByteArray? {
        val hasTwoUids = (hdr.recInstance and 1) != 0
        val headerSkip = if (hasTwoUids) 33 else 17
        val dataStart = (hdr.bodyStart + headerSkip).coerceAtMost(hdr.bodyEnd)
        if (dataStart >= hdr.bodyEnd) return null

        return when (hdr.recType) {
            OA_BLIP_PNG -> {
                val magicOff = findSignature(stream, hdr.bodyStart, hdr.bodyEnd, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
                val off = magicOff ?: dataStart
                stream.copyOfRange(off, hdr.bodyEnd)
            }
            OA_BLIP_JPEG, OA_BLIP_CMYK_JPEG -> {
                val magicOff = findSignature(stream, hdr.bodyStart, hdr.bodyEnd, byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
                val off = magicOff ?: dataStart
                stream.copyOfRange(off, hdr.bodyEnd)
            }
            OA_BLIP_TIFF -> stream.copyOfRange(dataStart, hdr.bodyEnd)
            OA_BLIP_DIB -> wrapDibAsBmp(stream, dataStart, hdr.bodyEnd)
            OA_BLIP_EMF, OA_BLIP_WMF, OA_BLIP_PICT -> {
                MetafileRenderer.extractOfficeArtMetafile(stream, hdr.bodyStart, hdr.bodyEnd, hasTwoUids)
            }
            else -> null
        }
    }

    private fun findSignature(data: ByteArray, start: Int, end: Int, sig: ByteArray): Int? {
        val limit = min(end - sig.size, start + 64)
        for (i in start..limit) {
            var match = true
            for (j in sig.indices) {
                if (data[i + j] != sig[j]) { match = false; break }
            }
            if (match) return i
        }
        return null
    }

    private fun wrapDibAsBmp(stream: ByteArray, start: Int, end: Int): ByteArray? {
        val dibSize = end - start
        if (dibSize < 40) return null
        val biSize = s32(stream, start).coerceAtLeast(40)
        val bitCount = u16(stream, start + 14)
        val compression = s32(stream, start + 16)
        val clrUsed = s32(stream, start + 32)
        val paletteBytes = when {
            clrUsed > 0 -> clrUsed * 4
            bitCount in 1..8 -> (1 shl bitCount) * 4
            compression == 3 && biSize == 40 -> 12
            else -> 0
        }
        val totalSize = 14 + dibSize
        val pixelOffset = 14 + biSize + paletteBytes
        val out = ByteArray(totalSize)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('B'.code.toByte())
        buf.put('M'.code.toByte())
        buf.putInt(totalSize)
        buf.putShort(0)
        buf.putShort(0)
        buf.putInt(pixelOffset.coerceIn(54, totalSize))
        System.arraycopy(stream, start, out, 14, dibSize)
        return out
    }

    private fun buildFallbackTextElements(
        entries: List<SlwtTextEntry>,
        colorScheme: IntArray,
        textStyles: Map<Int, List<MasterTextLevelStyle>>
    ): List<SlideVisualElement> {
        if (entries.isEmpty()) return emptyList()
        val fopt = FoptProps()
        val out = mutableListOf<SlideVisualElement>()
        entries.forEachIndexed { idx, entry ->
            val lines = normalizeLines(entry.rawText)
            if (lines.isEmpty()) return@forEachIndexed
            val isTitle = entry.textType == 0 || entry.textType == 6 || (idx == 0 && entries.size > 1)
            val x = 0.06f
            val y = if (isTitle) 0.06f else if (entries.size == 1) 0.14f else 0.24f
            val w = 0.88f
            val h = if (isTitle) 0.16f else 0.68f
            val body = buildTextBodyFromEntry(entry, fopt, colorScheme, emptyList(), textStyles)
            out.add(
                SlideVisualElement.ShapeElement(
                    xFrac = x,
                    yFrac = y,
                    wFrac = w,
                    hFrac = h,
                    kind = SlideShapeKind.RECTANGLE,
                    textBody = body
                )
            )
        }
        return out
    }

    private fun collectStandaloneSlideContainers(stream: ByteArray): List<RecordHeader> {
        val list = mutableListOf<RecordHeader>()
        for (hdr in iterChildren(stream, 0, stream.size)) {
            if (hdr.recType == RT_SLIDE) list.add(hdr)
        }
        return list
    }

    private fun collectPlainLinesFromContainer(stream: ByteArray, start: Int, end: Int): List<String> {
        val out = mutableListOf<String>()
        for (hdr in iterChildren(stream, start, end)) {
            when (hdr.recType) {
                RT_TEXT_CHARS_ATOM -> out.addAll(normalizeLines(String(stream, hdr.bodyStart, hdr.recLen - (hdr.recLen % 2), Charsets.UTF_16LE)))
                RT_TEXT_BYTES_ATOM -> out.addAll(normalizeLines(String(stream, hdr.bodyStart, hdr.recLen, LATIN1)))
                else -> if (hdr.isContainer) out.addAll(collectPlainLinesFromContainer(stream, hdr.bodyStart, hdr.bodyEnd))
            }
        }
        return out
    }

    private fun defaultColorScheme(): IntArray = intArrayOf(
        0xFFFFFFFF.toInt(), // 0: background
        0xFF000000.toInt(), // 1: text & lines
        0xFF808080.toInt(), // 2: shadows
        0xFF000000.toInt(), // 3: title text
        0xFFBBE0E3.toInt(), // 4: fills
        0xFF333399.toInt(), // 5: accent
        0xFF009999.toInt(), // 6: accent & hyperlink
        0xFF99CC00.toInt()  // 7: accent & followed hyperlink
    )

    private fun parseColorSchemeAtom(stream: ByteArray, offset: Int): IntArray {
        val out = IntArray(8)
        for (i in 0 until 8) {
            val base = offset + i * 4
            val r = stream[base].toInt() and 0xFF
            val g = stream[base + 1].toInt() and 0xFF
            val b = stream[base + 2].toInt() and 0xFF
            out[i] = rgb(r, g, b)
        }
        return out
    }

    private fun resolveOfficeArtColor(raw: Int, scheme: IntArray, opacity: Float): Int {
        val r = raw and 0xFF
        val g = (raw ushr 8) and 0xFF
        val b = (raw ushr 16) and 0xFF
        val flag = (raw ushr 24) and 0xFF
        val base = if ((flag and 0x08) != 0 && (flag and 0x10) == 0) {
            scheme[r.coerceIn(0, 7)]
        } else {
            rgb(r, g, b)
        }
        val a = (opacity.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
        return (a shl 24) or (base and 0x00FFFFFF)
    }

    private fun resolveColorIndexStruct(stream: ByteArray, offset: Int, scheme: IntArray): Int {
        val r = stream[offset].toInt() and 0xFF
        val g = stream[offset + 1].toInt() and 0xFF
        val b = stream[offset + 2].toInt() and 0xFF
        val idx = stream[offset + 3].toInt() and 0xFF
        return if (idx in 0..7) scheme[idx] else rgb(r, g, b)
    }

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun readHeader(stream: ByteArray, pos: Int, limit: Int): RecordHeader? {
        if (pos < 0 || pos + 8 > limit) return null
        val verInst = u16(stream, pos)
        val recVer = verInst and 0x0F
        val recInstance = (verInst ushr 4) and 0x0FFF
        val recType = u16(stream, pos + 2)
        val recLenLong = (s32(stream, pos + 4).toLong() and 0xFFFFFFFFL)
        val bodyStart = pos + 8
        if (recLenLong > (limit - bodyStart).toLong()) return null
        val recLen = recLenLong.toInt()
        return RecordHeader(pos, bodyStart, bodyStart + recLen, recVer, recInstance, recType, recLen)
    }

    private fun iterChildren(stream: ByteArray, start: Int, end: Int): Sequence<RecordHeader> = sequence {
        var pos = start
        while (pos + 8 <= end) {
            val hdr = readHeader(stream, pos, end) ?: break
            yield(hdr)
            pos = hdr.bodyEnd
        }
    }

    private fun u16(data: ByteArray, pos: Int): Int =
        (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)

    private fun s16(data: ByteArray, pos: Int): Int =
        u16(data, pos).toShort().toInt()

    private fun s32(data: ByteArray, pos: Int): Int =
        (data[pos].toInt() and 0xFF) or
            ((data[pos + 1].toInt() and 0xFF) shl 8) or
            ((data[pos + 2].toInt() and 0xFF) shl 16) or
            ((data[pos + 3].toInt() and 0xFF) shl 24)

    private fun cleanControlChars(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\n' || ch == '\t' -> sb.append(ch)
                ch.code >= 0x20 -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun normalizeLines(raw: String): List<String> {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\r' || ch == '\u000B' || ch == '\n' -> sb.append('\n')
                ch == '\t' -> sb.append(' ')
                ch.code >= 0x20 -> sb.append(ch)
            }
        }
        return sb.toString()
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}

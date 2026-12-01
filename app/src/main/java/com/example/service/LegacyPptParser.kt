package com.example.service

import com.example.model.PptxSlide
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Pure Kotlin reader for legacy binary PowerPoint (.ppt / OLE2 Compound Binary File) presentations.
 * Supports FAT and MiniFAT streams, incremental saves, SlideListWithText, Slide containers, and Notes.
 */
object LegacyPptParser {

    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
    )

    private const val FREE_SECT = -1
    private const val END_OF_CHAIN = -2

    // [MS-PPT] record types
    private const val RT_DOCUMENT = 0x03E8
    private const val RT_SLIDE = 0x03EE
    private const val RT_NOTES = 0x03F0
    private const val RT_DOC_ENCRYPTION_ATOM = 0x03F1
    private const val RT_SLIDE_PERSIST_ATOM = 0x03F3
    private const val RT_MAIN_MASTER = 0x03F8
    private const val RT_TEXT_CHARS_ATOM = 0x0FA0   // UTF-16LE
    private const val RT_TEXT_BYTES_ATOM = 0x0FA8   // Windows-1252 / ISO-8859-1
    private const val RT_SLIDE_LIST_WITH_TEXT = 0x0FF0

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

        return parsePowerPointDocumentStream(pptStream)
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

        // Collect FAT sector numbers from DIFAT (header holds first 109)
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

        // Build full FAT table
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

    internal fun parsePowerPointDocumentStream(stream: ByteArray): List<PptxSlide> {
        if (stream.size < 8) {
            throw IllegalStateException("Invalid PowerPoint Document stream.")
        }

        val latin1 = Charset.forName("windows-1252")
        var hasEncryptionAtom = false

        val slideLists = mutableListOf<List<List<String>>>()
        val notesLists = mutableListOf<List<List<String>>>()
        val standaloneSlides = mutableListOf<List<String>>()
        val standaloneNotes = mutableListOf<List<String>>()

        fun readRecordHeader(pos: Int): Triple<Int, Int, Int>? {
            if (pos + 8 > stream.size) return null
            val verInst = ((stream[pos + 1].toInt() and 0xFF) shl 8) or (stream[pos].toInt() and 0xFF)
            val recVer = verInst and 0x0F
            val recInstance = (verInst ushr 4) and 0x0FFF
            val recType = ((stream[pos + 3].toInt() and 0xFF) shl 8) or (stream[pos + 2].toInt() and 0xFF)
            val recLen = ((stream[pos + 7].toInt() and 0xFF) shl 24) or
                ((stream[pos + 6].toInt() and 0xFF) shl 16) or
                ((stream[pos + 5].toInt() and 0xFF) shl 8) or
                (stream[pos + 4].toInt() and 0xFF)
            if (recLen < 0 || pos + 8L + recLen.toLong() > stream.size.toLong()) return null
            val packedHeader = (recVer shl 12) or recInstance
            return Triple(packedHeader, recType, recLen)
        }

        fun decodeTextAtom(recType: Int, dataStart: Int, recLen: Int): List<String> {
            if (recLen <= 0 || dataStart + recLen > stream.size) return emptyList()
            val raw = if (recType == RT_TEXT_CHARS_ATOM) {
                String(stream, dataStart, recLen - (recLen % 2), Charsets.UTF_16LE)
            } else {
                String(stream, dataStart, recLen, latin1)
            }
            return normalizeLines(raw)
        }

        fun collectAllTextAtoms(start: Int, end: Int, outLines: MutableList<String>) {
            var pos = start
            while (pos + 8 <= end) {
                val hdr = readRecordHeader(pos) ?: break
                val (packed, recType, recLen) = hdr
                val recVer = (packed ushr 12) and 0x0F
                val bodyStart = pos + 8
                val bodyEnd = minOf(end, bodyStart + recLen)
                if (recType == RT_DOC_ENCRYPTION_ATOM) {
                    hasEncryptionAtom = true
                }
                if (recVer == 0x0F) {
                    collectAllTextAtoms(bodyStart, bodyEnd, outLines)
                } else if (recType == RT_TEXT_CHARS_ATOM || recType == RT_TEXT_BYTES_ATOM) {
                    outLines.addAll(decodeTextAtom(recType, bodyStart, recLen))
                }
                pos = bodyEnd
            }
        }

        fun parseSlideListWithText(start: Int, end: Int): List<List<String>> {
            val slides = mutableListOf<MutableList<String>>()
            var current: MutableList<String>? = null
            var pos = start
            while (pos + 8 <= end) {
                val hdr = readRecordHeader(pos) ?: break
                val (packed, recType, recLen) = hdr
                val recVer = (packed ushr 12) and 0x0F
                val bodyStart = pos + 8
                val bodyEnd = minOf(end, bodyStart + recLen)
                when {
                    recType == RT_SLIDE_PERSIST_ATOM -> {
                        current = mutableListOf()
                        slides.add(current)
                    }
                    recType == RT_TEXT_CHARS_ATOM || recType == RT_TEXT_BYTES_ATOM -> {
                        if (current == null) {
                            current = mutableListOf()
                            slides.add(current)
                        }
                        current.addAll(decodeTextAtom(recType, bodyStart, recLen))
                    }
                    recVer == 0x0F -> {
                        val nested = mutableListOf<String>()
                        collectAllTextAtoms(bodyStart, bodyEnd, nested)
                        if (nested.isNotEmpty()) {
                            if (current == null) {
                                current = mutableListOf()
                                slides.add(current)
                            }
                            current.addAll(nested)
                        }
                    }
                }
                pos = bodyEnd
            }
            return slides
        }

        fun walkRecords(start: Int, end: Int) {
            var pos = start
            while (pos + 8 <= end) {
                val hdr = readRecordHeader(pos) ?: break
                val (packed, recType, recLen) = hdr
                val recVer = (packed ushr 12) and 0x0F
                val recInstance = packed and 0x0FFF
                val bodyStart = pos + 8
                val bodyEnd = minOf(end, bodyStart + recLen)

                when (recType) {
                    RT_DOC_ENCRYPTION_ATOM -> hasEncryptionAtom = true
                    RT_SLIDE_LIST_WITH_TEXT -> {
                        val parsed = parseSlideListWithText(bodyStart, bodyEnd)
                        when (recInstance) {
                            0 -> if (parsed.isNotEmpty()) slideLists.add(parsed)
                            2 -> if (parsed.isNotEmpty()) notesLists.add(parsed)
                        }
                    }
                    RT_SLIDE -> {
                        val lines = mutableListOf<String>()
                        collectAllTextAtoms(bodyStart, bodyEnd, lines)
                        standaloneSlides.add(lines)
                    }
                    RT_NOTES -> {
                        val lines = mutableListOf<String>()
                        collectAllTextAtoms(bodyStart, bodyEnd, lines)
                        standaloneNotes.add(lines)
                    }
                    RT_MAIN_MASTER -> Unit // Skip master slide template boilerplate
                    else -> {
                        if (recVer == 0x0F) {
                            walkRecords(bodyStart, bodyEnd)
                        }
                    }
                }
                pos = bodyEnd
            }
        }

        walkRecords(0, stream.size)

        if (hasEncryptionAtom) {
            throw IllegalStateException("Password-protected .ppt files are not supported.")
        }

        // Prefer the latest Document's SlideListWithText (handles incremental edits),
        // falling back to individual Slide containers if SlideListWithText has no text.
        val preferredSlides = slideLists.lastOrNull { list -> list.any { it.isNotEmpty() } }
            ?: standaloneSlides.takeIf { it.isNotEmpty() }
            ?: slideLists.lastOrNull()
            ?: emptyList()

        if (preferredSlides.isEmpty()) {
            throw IllegalStateException("Invalid PPT: no readable slides found in this presentation.")
        }

        val preferredNotes = notesLists.lastOrNull { list -> list.any { it.isNotEmpty() } }
            ?: standaloneNotes

        return preferredSlides.mapIndexed { idx, rawLines ->
            val cleaned = rawLines.filter { it.isNotBlank() }
            val noteLines = preferredNotes.getOrNull(idx).orEmpty().filter { it.isNotBlank() }
            PptxSlide(
                index = idx + 1,
                title = cleaned.firstOrNull().orEmpty().ifBlank { "Slide ${idx + 1}" },
                bodyLines = cleaned.drop(1),
                notes = noteLines.joinToString("\n")
            )
        }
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

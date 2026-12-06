package com.example

import com.example.service.LegacyPptParser
import com.example.service.MetafileRenderer
import com.example.ui.screens.paginateTextForDocumentView
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater

class PptParserTest {

    private fun leShort(v: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()

    private fun leInt(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    private fun record(recVer: Int, recInstance: Int, recType: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val verInst = ((recInstance and 0x0FFF) shl 4) or (recVer and 0x0F)
        out.write(leShort(verInst))
        out.write(leShort(recType))
        out.write(leInt(body.size))
        out.write(body)
        return out.toByteArray()
    }

    private fun buildMinimalOle2WithPowerPointStream(pptStream: ByteArray): ByteArray {
        val sectorSize = 512
        val pptSectors = (pptStream.size + sectorSize - 1) / sectorSize
        val fatSectorIndex = 0
        val dirSectorIndex = 1
        val pptStartSector = 2

        val totalSectors = 2 + pptSectors
        val totalBytes = (1 + totalSectors) * sectorSize
        val image = ByteArray(totalBytes)
        val buf = ByteBuffer.wrap(image).order(ByteOrder.LITTLE_ENDIAN)

        // OLE2 Header
        val magic = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
        )
        System.arraycopy(magic, 0, image, 0, magic.size)
        buf.putShort(0x18, 0x003E) // minor version
        buf.putShort(0x1A, 0x0003) // major version 3
        buf.putShort(0x1C, 0xFFFE.toShort()) // little-endian BOM
        buf.putShort(0x1E, 9) // sectorShift = 512
        buf.putShort(0x20, 6) // miniSectorShift = 64
        buf.putInt(0x2C, 1) // 1 FAT sector
        buf.putInt(0x30, dirSectorIndex) // first dir sector
        buf.putInt(0x38, 4096) // miniStreamCutoff
        buf.putInt(0x3C, -2) // no miniFAT
        buf.putInt(0x40, 0)
        buf.putInt(0x44, -2) // no extra DIFAT
        buf.putInt(0x48, 0)
        for (i in 0 until 109) {
            buf.putInt(0x4C + i * 4, if (i == 0) fatSectorIndex else -1)
        }

        // Sector 0: FAT
        val fatOff = (1 + fatSectorIndex) * sectorSize
        for (i in 0 until 128) buf.putInt(fatOff + i * 4, -1)
        buf.putInt(fatOff + fatSectorIndex * 4, -3) // FATSECT
        buf.putInt(fatOff + dirSectorIndex * 4, -2) // ENDOFCHAIN
        for (s in 0 until pptSectors) {
            val sec = pptStartSector + s
            val next = if (s == pptSectors - 1) -2 else sec + 1
            buf.putInt(fatOff + sec * 4, next)
        }

        // Sector 1: Directory entries (Root Entry + PowerPoint Document)
        val dirOff = (1 + dirSectorIndex) * sectorSize
        fun writeDirEntry(slot: Int, name: String, type: Int, startSec: Int, size: Int) {
            val base = dirOff + slot * 128
            val nameBytes = name.toByteArray(Charsets.UTF_16LE)
            System.arraycopy(nameBytes, 0, image, base, nameBytes.size)
            buf.putShort(base + 0x40, (nameBytes.size + 2).toShort())
            image[base + 0x42] = type.toByte()
            buf.putInt(base + 0x74, startSec)
            buf.putInt(base + 0x78, size)
        }
        writeDirEntry(0, "Root Entry", 5, -2, 0)
        writeDirEntry(1, "PowerPoint Document", 2, pptStartSector, pptStream.size)

        // Sectors 2..N: PowerPoint Document stream
        val streamOff = (1 + pptStartSector) * sectorSize
        System.arraycopy(pptStream, 0, image, streamOff, pptStream.size)
        return image
    }

    @Test
    fun legacyPptOle2ParserExtractsSlidesAndNotes() {
        val slideListBody = ByteArrayOutputStream().apply {
            write(record(0, 0, 0x03F3, ByteArray(20))) // Slide 1 persist
            write(record(0, 0, 0x0FA0, "Quarterly Review\rRevenue grew 24%\u000BTeam expanded".toByteArray(Charsets.UTF_16LE)))
            write(record(0, 0, 0x03F3, ByteArray(20))) // Slide 2 persist
            write(record(0, 0, 0x0FA8, "Next Milestones\rLaunch v1.12".toByteArray(Charsets.ISO_8859_1)))
        }.toByteArray()

        val notesListBody = ByteArrayOutputStream().apply {
            write(record(0, 0, 0x03F3, ByteArray(20)))
            write(record(0, 0, 0x0FA8, "Mention Q3 highlight".toByteArray(Charsets.ISO_8859_1)))
        }.toByteArray()

        val docBody = ByteArrayOutputStream().apply {
            write(record(0x0F, 0, 0x0FF0, slideListBody))
            write(record(0x0F, 2, 0x0FF0, notesListBody))
        }.toByteArray()

        val pptStream = record(0x0F, 0, 0x03E8, docBody)
        val ole2 = buildMinimalOle2WithPowerPointStream(pptStream)

        assertTrue(LegacyPptParser.isOle2File(ole2))
        val slides = LegacyPptParser.parse(ole2)
        assertEquals(2, slides.size)
        assertEquals("Quarterly Review", slides[0].title)
        assertEquals(listOf("Revenue grew 24%", "Team expanded"), slides[0].bodyLines)
        assertEquals("Mention Q3 highlight", slides[0].notes)
        assertEquals("Next Milestones", slides[1].title)
        assertEquals(listOf("Launch v1.12"), slides[1].bodyLines)
    }

    @Test
    fun legacyPptOle2ParserHandlesMiniFatStream() {
        val slideBody = ByteArrayOutputStream().apply {
            write(record(0, 0, 0x03F3, ByteArray(20)))
            write(record(0, 0, 0x0FA0, "MiniStream Title\rMiniStream Bullet".toByteArray(Charsets.UTF_16LE)))
        }.toByteArray()
        val pptStream = record(0x0F, 0, 0x03E8, record(0x0F, 0, 0x0FF0, slideBody))

        val sectorSize = 512
        val miniSectorSize = 64
        val miniSectors = (pptStream.size + miniSectorSize - 1) / miniSectorSize
        val totalBytes = 6 * sectorSize // header + FAT(0) + Dir(1) + MiniFAT(2) + MiniStream(3..4)
        val image = ByteArray(totalBytes)
        val buf = ByteBuffer.wrap(image).order(ByteOrder.LITTLE_ENDIAN)
        val magic = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte())
        System.arraycopy(magic, 0, image, 0, magic.size)
        buf.putShort(0x18, 0x003E)
        buf.putShort(0x1A, 0x0003)
        buf.putShort(0x1C, 0xFFFE.toShort())
        buf.putShort(0x1E, 9)
        buf.putShort(0x20, 6)
        buf.putInt(0x2C, 1)
        buf.putInt(0x30, 1) // Dir
        buf.putInt(0x38, 4096)
        buf.putInt(0x3C, 2) // MiniFAT
        buf.putInt(0x40, 1)
        buf.putInt(0x44, -2)
        buf.putInt(0x48, 0)
        for (i in 0 until 109) buf.putInt(0x4C + i * 4, if (i == 0) 0 else -1)

        val fatOff = 1 * sectorSize
        for (i in 0 until 128) buf.putInt(fatOff + i * 4, -1)
        buf.putInt(fatOff + 0 * 4, -3)
        buf.putInt(fatOff + 1 * 4, -2)
        buf.putInt(fatOff + 2 * 4, -2)
        buf.putInt(fatOff + 3 * 4, 4)
        buf.putInt(fatOff + 4 * 4, -2)

        val dirOff = 2 * sectorSize
        fun writeDir(slot: Int, name: String, type: Int, start: Int, size: Int) {
            val base = dirOff + slot * 128
            val nb = name.toByteArray(Charsets.UTF_16LE)
            System.arraycopy(nb, 0, image, base, nb.size)
            buf.putShort(base + 0x40, (nb.size + 2).toShort())
            image[base + 0x42] = type.toByte()
            buf.putInt(base + 0x74, start)
            buf.putInt(base + 0x78, size)
        }
        writeDir(0, "Root Entry", 5, 3, miniSectors * miniSectorSize)
        writeDir(1, "PowerPoint Document", 2, 0, pptStream.size)

        val miniFatOff = 3 * sectorSize
        for (i in 0 until 128) buf.putInt(miniFatOff + i * 4, -1)
        for (i in 0 until miniSectors) buf.putInt(miniFatOff + i * 4, if (i == miniSectors - 1) -2 else i + 1)

        val miniStreamOff = 4 * sectorSize
        System.arraycopy(pptStream, 0, image, miniStreamOff, pptStream.size)

        val slides = LegacyPptParser.parse(image)
        assertEquals(1, slides.size)
        assertEquals("MiniStream Title", slides[0].title)
        assertEquals(listOf("MiniStream Bullet"), slides[0].bodyLines)
    }

    @Test
    fun paginateTextForDocumentViewSplitsLinesAndPagesCleanly() {
        val sample = (1..100).joinToString("\n") { "Line $it: sample MATLAB output or plain text document row." }
        val pages = paginateTextForDocumentView(sample, maxCharsPerLine = 74, maxLinesPerPage = 46)
        assertEquals(3, pages.size)
        assertTrue(pages.first().startsWith("Line 1:"))
        assertTrue(pages.last().contains("Line 100:"))
    }

    @Test
    fun metafileRenderer_detectsEmfAndWmfSignatures() {
        val emf = ByteArray(88)
        val emfBuf = ByteBuffer.wrap(emf).order(ByteOrder.LITTLE_ENDIAN)
        emfBuf.putInt(0, 1) // EMR_HEADER
        emfBuf.putInt(4, 88) // nSize
        emfBuf.putInt(40, 0x464D4520) // " EMF"
        assertTrue(MetafileRenderer.isEmf(emf))
        assertTrue(MetafileRenderer.isMetafile(emf))

        val placeableWmf = ByteArray(40)
        val wmfBuf = ByteBuffer.wrap(placeableWmf).order(ByteOrder.LITTLE_ENDIAN)
        wmfBuf.putInt(0, 0x9AC6CDD7.toInt()) // placeable magic
        wmfBuf.putShort(22, 1) // mtType = disk metafile
        wmfBuf.putShort(24, 9) // mtHeaderSize = 9 words
        assertTrue(MetafileRenderer.isWmf(placeableWmf))
        assertTrue(MetafileRenderer.isMetafile(placeableWmf))
    }

    @Test
    fun metafileRenderer_extractsDeflateOfficeArtMetafileBlip() {
        val emf = ByteArray(88)
        val emfBuf = ByteBuffer.wrap(emf).order(ByteOrder.LITTLE_ENDIAN)
        emfBuf.putInt(0, 1)
        emfBuf.putInt(4, 88)
        emfBuf.putInt(40, 0x464D4520)

        val deflater = Deflater()
        deflater.setInput(emf)
        deflater.finish()
        val compressedOut = ByteArrayOutputStream()
        val tmp = ByteArray(128)
        while (!deflater.finished()) {
            val n = deflater.deflate(tmp)
            if (n > 0) compressedOut.write(tmp, 0, n) else break
        }
        deflater.end()
        val compressed = compressedOut.toByteArray()

        // 16-byte rgbUid1 + 34-byte OfficeArtMetafileHeader + compressed payload
        val blipBody = ByteArray(16 + 34 + compressed.size)
        val hdrBuf = ByteBuffer.wrap(blipBody).order(ByteOrder.LITTLE_ENDIAN)
        hdrBuf.putInt(16 + 0, emf.size) // cbSize (uncompressed)
        hdrBuf.putInt(16 + 28, compressed.size) // cbSave (compressed)
        blipBody[16 + 32] = 0x00 // compression = DEFLATE
        blipBody[16 + 33] = 0xFE.toByte() // filter = none
        System.arraycopy(compressed, 0, blipBody, 16 + 34, compressed.size)

        val extracted = MetafileRenderer.extractOfficeArtMetafile(
            stream = blipBody,
            bodyStart = 0,
            bodyEnd = blipBody.size,
            hasTwoUids = false
        )
        assertArrayEquals(emf, extracted)
    }
}


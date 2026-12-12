package com.example

import com.example.service.MetafileRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MetafileRendererTest {

    @Test
    fun renderEmf_scalesTextByViewportWindowRatioAndExtractsRclBoundsFallbackDimensions() {
        val emf = buildEmfWithWinVpText(
            boundsL = 0, boundsT = 0, boundsR = 120, boundsB = 60,
            frameL = 0, frameT = 0, frameR = 0, frameB = 0, // force rclBounds intrinsic dim fallback
            winExtX = 2400, winExtY = 1200,
            vpExtX = 120, vpExtY = 60,
            lfHeight = -240,
            text = "x=1",
            dx = intArrayOf(160, 160, 160)
        )

        val dims = MetafileRenderer.extractIntrinsicDimensionsPt(emf)
        assertNotNull(dims)
        assertEquals(90f, dims!!.first, 0.5f)
        assertEquals(45f, dims.second, 0.5f)

        val bmp = MetafileRenderer.render(emf, 240, 120)
        assertNotNull(bmp)
        val rendered = bmp!!
        assertEquals(240, rendered.width)
        assertEquals(120, rendered.height)

        // Verify visible dark ink was drawn cleanly inside the bitmap bounds (not giant clipped off-canvas)
        var nonZeroCount = 0
        var topRowInk = 0
        var bottomRowInk = 0
        for (y in 0 until rendered.height) {
            for (x in 0 until rendered.width) {
                val alpha = (rendered.getPixel(x, y) ushr 24) and 0xFF
                if (alpha > 16) {
                    nonZeroCount++
                    if (y < 3) topRowInk++
                    if (y >= rendered.height - 3) bottomRowInk++
                }
            }
        }
        assertTrue("Expected visible rendered text ink, got $nonZeroCount pixels", nonZeroCount > 25)
        // With 20x WindowExt->ViewportExt scaling, 240 twip font renders at ~25px tall (not 480px clipped at edges)
        assertTrue("Expected ink to fit inside canvas without clipping at both top & bottom edges", topRowInk == 0 || bottomRowInk == 0)
    }

    @Test
    fun renderEmf_handlesWorldTransformScaleAndSmallTextOutOffset() {
        val emf = buildEmfWithWorldTransformAndSmallTextOut()
        val bmp = MetafileRenderer.render(emf, 240, 120)
        assertNotNull(bmp)
        val rendered = bmp!!

        var nonZeroCount = 0
        for (y in 0 until rendered.height) {
            for (x in 0 until rendered.width) {
                if (((rendered.getPixel(x, y) ushr 24) and 0xFF) > 16) nonZeroCount++
            }
        }
        assertTrue("Expected EMR_SMALLTEXTOUT ink under WorldTransform, got $nonZeroCount", nonZeroCount > 20)
    }

    @Test
    fun renderWmf_keepsObjectSlotAlignedAcrossCreatePatternBrushAndDrawsSymbolText() {
        val wmf = buildPlaceableWmfWithPatternBrushAndSymbolText()
        assertTrue(MetafileRenderer.isWmf(wmf))
        val bmp = MetafileRenderer.render(wmf, 200, 100)
        assertNotNull(bmp)
        val rendered = bmp!!

        var nonZeroCount = 0
        for (y in 0 until rendered.height) {
            for (x in 0 until rendered.width) {
                if (((rendered.getPixel(x, y) ushr 24) and 0xFF) > 16) nonZeroCount++
            }
        }
        assertTrue("Expected visible Symbol text ink in WMF, got $nonZeroCount", nonZeroCount > 15)
    }

    private fun buildEmfWithWinVpText(
        boundsL: Int, boundsT: Int, boundsR: Int, boundsB: Int,
        frameL: Int, frameT: Int, frameR: Int, frameB: Int,
        winExtX: Int, winExtY: Int,
        vpExtX: Int, vpExtY: Int,
        lfHeight: Int,
        text: String,
        dx: IntArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeRec(fn: (ByteBuffer) -> Unit, size: Int, iType: Int) {
            val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(iType)
            buf.putInt(size)
            fn(buf)
            out.write(buf.array())
        }

        // EMR_HEADER (88 bytes)
        writeRec({ b ->
            b.putInt(boundsL); b.putInt(boundsT); b.putInt(boundsR); b.putInt(boundsB)
            b.putInt(frameL); b.putInt(frameT); b.putInt(frameR); b.putInt(frameB)
            b.putInt(0x464D4520) // " EMF"
            b.putInt(0x00010000) // version
            b.putInt(0) // nBytes (filled not strictly checked)
            b.putInt(5) // nRecords
            b.putShort(16); b.putShort(0) // nHandles, sReserved
            b.putInt(0); b.putInt(0) // nDescription, offDescription
            b.putInt(0) // nPalEntries
            b.putInt(960); b.putInt(540) // szlDevice
            b.putInt(254); b.putInt(143) // szlMillimeters
        }, 88, 1)

        // EMR_SETWINDOWEXTEX (9)
        writeRec({ b -> b.putInt(winExtX); b.putInt(winExtY) }, 16, 9)
        // EMR_SETVIEWPORTEXTEX (11)
        writeRec({ b -> b.putInt(vpExtX); b.putInt(vpExtY) }, 16, 11)
        // EMR_SETBKMODE (18) = TRANSPARENT (1)
        writeRec({ b -> b.putInt(1) }, 12, 18)
        // EMR_SETTEXTCOLOR (24) = BLACK
        writeRec({ b -> b.putInt(0x00000000) }, 12, 24)
        // EMR_EXTCREATEFONTINDIRECTW (82), ihFont=1
        writeRec({ b ->
            b.putInt(1) // ihFont at p+0
            b.putInt(lfHeight) // lfHeight at p+4
            b.putInt(0); b.putInt(0); b.putInt(0) // width, esc, orient
            b.putInt(400) // weight at p+20
            b.put(0); b.put(0); b.put(0); b.put(0) // italic, underline, strike, charset
            b.put(0); b.put(0); b.put(0); b.put(0) // outPrec, clip, qual, pitch
            val faceUtf16 = "Arial\u0000".toByteArray(Charsets.UTF_16LE)
            b.put(faceUtf16) // at p+32
        }, 104, 82)
        // EMR_SELECTOBJECT (37), ihObject=1
        writeRec({ b -> b.putInt(1) }, 12, 37)

        // EMR_EXTTEXTOUTW (84)
        val txtBytes = text.toByteArray(Charsets.UTF_16LE)
        val offString = 76 // 8 + 68
        val offDx = 76 + ((txtBytes.size + 3) and 3.inv())
        val recSize = offDx + dx.size * 4
        writeRec({ b ->
            b.putInt(0); b.putInt(0); b.putInt(0); b.putInt(0) // rclBounds (16)
            b.putInt(1) // iGraphicsMode (4)
            b.putFloat(1f); b.putFloat(1f) // exScale, eyScale (8) -> total 28
            b.putInt(400); b.putInt(400) // ptlReference (p+28, p+32)
            b.putInt(text.length) // nChars (p+36)
            b.putInt(offString) // offString (p+40)
            b.putInt(0) // fOptions (p+44)
            b.putInt(0); b.putInt(0); b.putInt(0); b.putInt(0) // rcl (p+48..63)
            b.putInt(offDx) // offDx (p+64)
            b.put(txtBytes)
            while (b.position() < offDx) b.put(0)
            dx.forEach { b.putInt(it) }
        }, recSize, 84)

        // EMR_EOF (14)
        writeRec({ b -> b.putInt(0); b.putInt(0); b.putInt(20) }, 20, 14)
        return out.toByteArray()
    }

    private fun buildEmfWithWorldTransformAndSmallTextOut(): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeRec(fn: (ByteBuffer) -> Unit, size: Int, iType: Int) {
            val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(iType)
            buf.putInt(size)
            fn(buf)
            out.write(buf.array())
        }

        writeRec({ b ->
            b.putInt(0); b.putInt(0); b.putInt(120); b.putInt(60)
            b.putInt(0); b.putInt(0); b.putInt(3000); b.putInt(1500)
            b.putInt(0x464D4520); b.putInt(0x00010000); b.putInt(0); b.putInt(5)
            b.putShort(16); b.putShort(0)
            b.putInt(0); b.putInt(0); b.putInt(0)
            b.putInt(960); b.putInt(540); b.putInt(254); b.putInt(143)
        }, 88, 1)

        // EMR_SETWORLDTRANSFORM (35): 0.05x scale
        writeRec({ b ->
            b.putFloat(0.05f); b.putFloat(0f)
            b.putFloat(0f); b.putFloat(0.05f)
            b.putFloat(0f); b.putFloat(0f)
        }, 32, 35)

        // Font ih=1, lfHeight=-320 -> scaled by 0.05 * 2 = 0.1 -> ~33px on 240x120 bitmap
        writeRec({ b ->
            b.putInt(1); b.putInt(-320); b.putInt(0); b.putInt(0); b.putInt(0); b.putInt(700)
            b.put(0); b.put(0); b.put(0); b.put(0)
            b.put(0); b.put(0); b.put(0); b.put(0)
            b.put("Arial\u0000".toByteArray(Charsets.UTF_16LE))
        }, 104, 82)
        writeRec({ b -> b.putInt(1) }, 12, 37)

        // EMR_SMALLTEXTOUT (108): ETO_NO_RECT (0x0100) | ETO_SMALL_CHARS (0x0200) -> payload at p+28
        val txt = "xy".toByteArray(Charsets.ISO_8859_1)
        val total = 8 + 28 + 4
        writeRec({ b ->
            b.putInt(400) // refX (p+0)
            b.putInt(300) // refY (p+4)
            b.putInt(txt.size) // nChars (p+8)
            b.putInt(0x0300) // fuOptions (p+12)
            b.putInt(1) // iGraphicsMode (p+16)
            b.putFloat(1f); b.putFloat(1f) // exScale, eyScale (p+20, p+24)
            b.put(txt) // at p+28
        }, total, 108)

        writeRec({ b -> b.putInt(0); b.putInt(0); b.putInt(20) }, 20, 14)
        return out.toByteArray()
    }

    private fun buildPlaceableWmfWithPatternBrushAndSymbolText(): ByteArray {
        val records = ByteArrayOutputStream()
        fun writeWmfRec(func: Int, payloadWords: Int, fn: (ByteBuffer) -> Unit) {
            val totalWords = 3 + payloadWords
            val buf = ByteBuffer.allocate(totalWords * 2).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(totalWords)
            buf.putShort(func.toShort())
            fn(buf)
            records.write(buf.array())
        }

        // META_CREATEPATTERNBRUSH (0x01F9) -> occupies slot 0
        writeWmfRec(0x01F9, 4) { b ->
            b.putShort(0); b.putShort(0); b.putShort(0); b.putShort(0)
        }
        // META_CREATEFONTINDIRECT (0x02FB) -> occupies slot 1
        val face = "Symbol\u0000".toByteArray(Charsets.ISO_8859_1)
        writeWmfRec(0x02FB, 14) { b ->
            b.putShort((-24).toShort()) // lfHeight
            b.putShort(0); b.putShort(0); b.putShort(0) // width, esc, orient
            b.putShort(400) // weight
            b.put(0); b.put(0); b.put(0); b.put(2) // italic, underline, strike, SYMBOL_CHARSET(2)
            b.put(0); b.put(0); b.put(0); b.put(0) // outPrec, clip, qual, pitch
            b.put(face) // at p+18
        }
        // META_SELECTOBJECT (0x012D) idx = 1 (the font, NOT slot 0!)
        writeWmfRec(0x012D, 1) { b -> b.putShort(1) }
        // META_SETBKMODE (0x0102) TRANSPARENT(1)
        writeWmfRec(0x0102, 1) { b -> b.putShort(1) }
        // META_SETTEXTCOLOR (0x0209) BLACK
        writeWmfRec(0x0209, 2) { b -> b.putInt(0) }
        // META_EXTTEXTOUT (0x0A32): y=20, x=40, count=1, fwOpts=0, "p" -> π
        writeWmfRec(0x0A32, 5) { b ->
            b.putShort(20); b.putShort(40)
            b.putShort(1); b.putShort(0)
            b.put('p'.code.toByte()); b.put(0)
        }
        // META_EOF (0x0000)
        writeWmfRec(0x0000, 0) {}

        val recBytes = records.toByteArray()
        val stdHeader = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1) // mtType
            putShort(9) // mtHeaderSize (words)
            putShort(0x0300.toShort()) // mtVersion
            putInt((18 + recBytes.size) / 2) // mtSize (words)
            putShort(4) // mtNoObjects
            putInt(64) // mtMaxRecord
            putShort(0) // mtNoParameters
        }.array()

        val placeable = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x9AC6CDD7.toInt())
            putShort(0) // hmf
            putShort(0); putShort(0); putShort(200); putShort(100) // bbox
            putShort(1440) // inch
            putInt(0) // reserved
            putShort(0) // checksum
        }.array()

        return placeable + stdHeader + recBytes
    }
}

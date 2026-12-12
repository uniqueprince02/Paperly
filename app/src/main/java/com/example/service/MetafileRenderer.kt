package com.example.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin WMF & EMF vector metafile decoder and Android Canvas renderer.
 * Converts Microsoft PowerPoint (.ppt / .pptx) embedded WMF & EMF clipart and OfficeArt
 * metafile BLIPs into transparent ARGB bitmaps at exact target dimensions.
 */
object MetafileRenderer {

    private const val WMF_PLACEABLE_MAGIC = 0x9AC6CDD7.toInt()
    private const val EMF_SIGNATURE = 0x464D4520 // " EMF" in little-endian

    fun isMetafile(bytes: ByteArray): Boolean {
        return isEmf(bytes) || isWmf(bytes)
    }

    fun isEmf(bytes: ByteArray): Boolean {
        if (bytes.size < 48) return false
        val recType = s32(bytes, 0)
        val recSize = s32(bytes, 4)
        val sig = s32(bytes, 40)
        return recType == 1 && recSize >= 88 && sig == EMF_SIGNATURE
    }

    fun isWmf(bytes: ByteArray): Boolean {
        if (bytes.size < 18) return false
        val first4 = s32(bytes, 0)
        if (first4 == WMF_PLACEABLE_MAGIC && bytes.size >= 40) {
            val stdStart = 22
            val type = u16(bytes, stdStart)
            val hdrSize = u16(bytes, stdStart + 2)
            return (type == 1 || type == 2) && hdrSize == 9
        }
        val type = u16(bytes, 0)
        val hdrSize = u16(bytes, 2)
        val version = u16(bytes, 4)
        return (type == 1 || type == 2) && hdrSize == 9 && (version == 0x0300 || version == 0x0100)
    }

    /**
     * Decompresses an OfficeArt Metafile BLIP body (`OA_BLIP_EMF`, `OA_BLIP_WMF`, `OA_BLIP_PICT`)
     * starting right after its 8-byte RecordHeader.
     */
    fun extractOfficeArtMetafile(
        stream: ByteArray,
        bodyStart: Int,
        bodyEnd: Int,
        hasTwoUids: Boolean
    ): ByteArray? {
        val uidBytes = if (hasTwoUids) 32 else 16
        val metaHdrPos = bodyStart + uidBytes
        // MetafileHeader = cbSave(4) + rcBounds(16) + ptSize(8) + cbUncompressed(4) + fCompression(1) + fFilter(1) = 34 bytes
        if (metaHdrPos + 34 > bodyEnd) return null

        val cbSave = s32(stream, metaHdrPos + 28)
        val compressionFlag = stream[metaHdrPos + 32].toInt() and 0xFF
        val dataStart = metaHdrPos + 34
        val dataEnd = if (cbSave > 0) min(bodyEnd, dataStart + cbSave) else bodyEnd
        if (dataStart >= dataEnd) return null

        val rawPayload = stream.copyOfRange(dataStart, dataEnd)
        return if (compressionFlag == 0x00) {
            // DEFLATE (zlib stream)
            inflateZlib(rawPayload)
        } else {
            rawPayload
        }
    }

    fun inflateZlib(compressed: ByteArray): ByteArray? {
        if (compressed.isEmpty()) return null
        return runCatching {
            val inflater = Inflater()
            try {
                inflater.setInput(compressed)
                val out = ByteArrayOutputStream(compressed.size * 3)
                val buf = ByteArray(4096)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        out.write(buf, 0, count)
                    }
                    if (out.size() > 24 * 1024 * 1024) break
                }
                out.toByteArray().takeIf { it.isNotEmpty() }
            } finally {
                inflater.end()
            }
        }.getOrNull()
    }

    /** Optional host hook to resolve bundled Typeface assets (e.g. Tinos, Noto Sans Math). */
    @Volatile
    var typefaceProvider: ((faceName: String, bold: Boolean, italic: Boolean, isSymbolOrMath: Boolean) -> Typeface?)? = null

    /**
     * Returns intrinsic (widthPt, heightPt) of an EMF or Placeable WMF if encoded in its header.
     */
    fun extractIntrinsicDimensionsPt(bytes: ByteArray): Pair<Float, Float>? {
        if (isEmf(bytes) && bytes.size >= 40) {
            val frameL = s32(bytes, 24)
            val frameT = s32(bytes, 28)
            val frameR = s32(bytes, 32)
            val frameB = s32(bytes, 36)
            val fw = (frameR - frameL) * 72f / 2540f
            val fh = (frameB - frameT) * 72f / 2540f
            if (fw in 1f..2000f && fh in 1f..2000f) return fw to fh
            val bw = (s32(bytes, 16) - s32(bytes, 8)) * 72f / 96f
            val bh = (s32(bytes, 20) - s32(bytes, 12)) * 72f / 96f
            if (bw in 1f..2000f && bh in 1f..2000f) return bw to bh
        }
        if (bytes.size >= 22 && s32(bytes, 0) == WMF_PLACEABLE_MAGIC) {
            val left = s16(bytes, 6)
            val top = s16(bytes, 8)
            val right = s16(bytes, 10)
            val bottom = s16(bytes, 12)
            val inch = u16(bytes, 14).takeIf { it > 0 } ?: 1440
            val wPt = abs(right - left).toFloat() / inch.toFloat() * 72f
            val hPt = abs(bottom - top).toFloat() / inch.toFloat() * 72f
            if (wPt in 1f..2000f && hPt in 1f..2000f) return wPt to hPt
        }
        return null
    }

    fun render(bytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
        val w = reqWidth.coerceIn(16, 2400)
        val h = reqHeight.coerceIn(16, 2400)
        return when {
            isEmf(bytes) -> renderEmf(bytes, w, h)
            isWmf(bytes) -> renderWmf(bytes, w, h)
            else -> null
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Common GDI Objects & Graphics State
    // ---------------------------------------------------------------------------------------------

    private sealed interface GdiObject {
        data class Pen(
            val style: Int, // 0=solid,1=dash,2=dot,3=dashdot,4=dashdotdot,5=null/invisible
            val width: Float,
            val color: Int
        ) : GdiObject

        data class Brush(
            val style: Int, // 0=solid,1=null/hollow,2=hatched,3+=pattern
            val color: Int
        ) : GdiObject

        data class FontObj(
            val height: Float,
            val weight: Int,
            val italic: Boolean,
            val underline: Boolean,
            val strikeOut: Boolean,
            val faceName: String,
            val charSet: Int = 0,
            val isEmHeight: Boolean = false
        ) : GdiObject

        data object Other : GdiObject
    }

    private data class DcState(
        var winOrgX: Float = 0f,
        var winOrgY: Float = 0f,
        var winExtX: Float = 1f,
        var winExtY: Float = 1f,
        var vpOrgX: Float = 0f,
        var vpOrgY: Float = 0f,
        var vpExtX: Float = 1f,
        var vpExtY: Float = 1f,
        var mapMode: Int = 8,
        var polyFillMode: Int = 1, // 1=ALTERNATE(EVEN_ODD), 2=WINDING
        var bkMode: Int = 1, // 1=TRANSPARENT, 2=OPAQUE
        var bkColor: Int = Color.WHITE,
        var textColor: Int = Color.BLACK,
        var textAlign: Int = 0,
        var curX: Float = 0f,
        var curY: Float = 0f,
        var pen: GdiObject.Pen = GdiObject.Pen(0, 1f, Color.BLACK),
        var brush: GdiObject.Brush = GdiObject.Brush(0, Color.WHITE),
        var font: GdiObject.FontObj = GdiObject.FontObj(14f, 400, false, false, false, "sans-serif"),
        var worldMatrix: Matrix = Matrix()
    ) {
        fun copyState(): DcState = copy(worldMatrix = Matrix(worldMatrix))
    }

    private fun colorRefToArgb(colorRef: Int): Int {
        val r = colorRef and 0xFF
        val g = (colorRef ushr 8) and 0xFF
        val b = (colorRef ushr 16) and 0xFF
        return Color.argb(255, r, g, b)
    }

    private fun stockObject(idx: Int): GdiObject {
        val s = idx and 0x7FFFFFFF
        return when (s) {
            0 -> GdiObject.Brush(0, Color.WHITE)
            1 -> GdiObject.Brush(0, Color.LTGRAY)
            2 -> GdiObject.Brush(0, Color.GRAY)
            3 -> GdiObject.Brush(0, Color.DKGRAY)
            4 -> GdiObject.Brush(0, Color.BLACK)
            5 -> GdiObject.Brush(1, Color.TRANSPARENT) // NULL_BRUSH / HOLLOW_BRUSH
            6 -> GdiObject.Pen(0, 1f, Color.WHITE)
            7 -> GdiObject.Pen(0, 1f, Color.BLACK)
            8 -> GdiObject.Pen(5, 0f, Color.TRANSPARENT) // NULL_PEN
            10, 11, 15 -> GdiObject.FontObj(12f, 400, false, false, false, "Courier New")
            12, 13, 14, 16, 17 -> GdiObject.FontObj(12f, 400, false, false, false, "Arial")
            else -> GdiObject.Other
        }
    }

    private fun buildFillPaint(brush: GdiObject.Brush): Paint? {
        if (brush.style == 1) return null
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = brush.color
        }
    }

    private fun buildStrokePaint(pen: GdiObject.Pen, pxScale: Float): Paint? {
        if (pen.style == 5) return null
        val strokePx = if (pen.width <= 0f) {
            1f
        } else {
            (pen.width * pxScale).coerceAtLeast(1f)
        }
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = pen.color
            strokeWidth = strokePx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            when (pen.style and 0x0F) {
                1 -> pathEffect = DashPathEffect(floatArrayOf(strokePx * 4f, strokePx * 2f), 0f)
                2 -> pathEffect = DashPathEffect(floatArrayOf(strokePx * 1.2f, strokePx * 2f), 0f)
                3 -> pathEffect = DashPathEffect(floatArrayOf(strokePx * 4f, strokePx * 2f, strokePx * 1.2f, strokePx * 2f), 0f)
                4 -> pathEffect = DashPathEffect(floatArrayOf(strokePx * 4f, strokePx * 2f, strokePx * 1.2f, strokePx * 2f, strokePx * 1.2f, strokePx * 2f), 0f)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // WMF (Windows Metafile) Renderer
    // ---------------------------------------------------------------------------------------------

    private fun renderWmf(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        var offset = 0
        var boundsLeft = 0f
        var boundsTop = 0f
        var boundsRight = 0f
        var boundsBottom = 0f
        var hasPlaceableBounds = false

        if (s32(bytes, 0) == WMF_PLACEABLE_MAGIC && bytes.size >= 40) {
            boundsLeft = s16(bytes, 6).toFloat()
            boundsTop = s16(bytes, 8).toFloat()
            boundsRight = s16(bytes, 10).toFloat()
            boundsBottom = s16(bytes, 12).toFloat()
            hasPlaceableBounds = abs(boundsRight - boundsLeft) > 0f && abs(boundsBottom - boundsTop) > 0f
            offset = 22
        }

        if (offset + 18 > bytes.size) return null
        val hdrSizeWords = u16(bytes, offset + 2)
        val numObjects = u16(bytes, offset + 10).coerceIn(16, 4096)
        val recordsStart = offset + hdrSizeWords * 2
        if (recordsStart >= bytes.size) return null

        // Scan once if no placeable bounds or to check initial SETWINDOWORG/EXT
        var minLogicalX = Float.POSITIVE_INFINITY
        var minLogicalY = Float.POSITIVE_INFINITY
        var maxLogicalX = Float.NEGATIVE_INFINITY
        var maxLogicalY = Float.NEGATIVE_INFINITY
        var firstWinOrgX = 0f
        var firstWinOrgY = 0f
        var firstWinExtX = 0f
        var firstWinExtY = 0f
        var sawWinExt = false

        run {
            var pos = recordsStart
            while (pos + 6 <= bytes.size) {
                val rdSizeWords = s32(bytes, pos)
                val rdFunc = u16(bytes, pos + 4)
                val recBytes = rdSizeWords * 2
                if (rdSizeWords < 3 || pos + recBytes > bytes.size) break
                if (rdFunc == 0x0000) break
                val pStart = pos + 6
                when (rdFunc) {
                    0x020B -> if (recBytes >= 10) {
                        if (!sawWinExt) {
                            firstWinOrgY = s16(bytes, pStart).toFloat()
                            firstWinOrgX = s16(bytes, pStart + 2).toFloat()
                        }
                    }
                    0x020C -> if (recBytes >= 10) {
                        val ey = s16(bytes, pStart).toFloat()
                        val ex = s16(bytes, pStart + 2).toFloat()
                        if (!sawWinExt && ex != 0f && ey != 0f) {
                            firstWinExtX = ex
                            firstWinExtY = ey
                            sawWinExt = true
                        }
                    }
                    0x0324, 0x0325 -> if (recBytes >= 8) {
                        val cnt = u16(bytes, pStart).coerceAtMost((recBytes - 8) / 4)
                        for (i in 0 until cnt) {
                            val px = s16(bytes, pStart + 2 + i * 4).toFloat()
                            val py = s16(bytes, pStart + 4 + i * 4).toFloat()
                            minLogicalX = min(minLogicalX, px)
                            minLogicalY = min(minLogicalY, py)
                            maxLogicalX = max(maxLogicalX, px)
                            maxLogicalY = max(maxLogicalY, py)
                        }
                    }
                    0x0538 -> if (recBytes >= 10) {
                        val nPolys = u16(bytes, pStart)
                        var ptPos = pStart + 2 + nPolys * 2
                        while (ptPos + 4 <= pos + recBytes) {
                            val px = s16(bytes, ptPos).toFloat()
                            val py = s16(bytes, ptPos + 2).toFloat()
                            minLogicalX = min(minLogicalX, px)
                            minLogicalY = min(minLogicalY, py)
                            maxLogicalX = max(maxLogicalX, px)
                            maxLogicalY = max(maxLogicalY, py)
                            ptPos += 4
                        }
                    }
                    0x041B, 0x0418 -> if (recBytes >= 14) {
                        val b = s16(bytes, pStart).toFloat()
                        val r = s16(bytes, pStart + 2).toFloat()
                        val t = s16(bytes, pStart + 4).toFloat()
                        val l = s16(bytes, pStart + 6).toFloat()
                        minLogicalX = min(minLogicalX, min(l, r))
                        maxLogicalX = max(maxLogicalX, max(l, r))
                        minLogicalY = min(minLogicalY, min(t, b))
                        maxLogicalY = max(maxLogicalY, max(t, b))
                    }
                }
                pos += recBytes
            }
        }

        val rootWinOrgX: Float
        val rootWinOrgY: Float
        val rootWinExtX: Float
        val rootWinExtY: Float
        when {
            hasPlaceableBounds -> {
                rootWinOrgX = boundsLeft
                rootWinOrgY = boundsTop
                rootWinExtX = boundsRight - boundsLeft
                rootWinExtY = boundsBottom - boundsTop
            }
            sawWinExt && firstWinExtX != 0f && firstWinExtY != 0f -> {
                rootWinOrgX = firstWinOrgX
                rootWinOrgY = firstWinOrgY
                rootWinExtX = firstWinExtX
                rootWinExtY = firstWinExtY
            }
            minLogicalX.isFinite() && maxLogicalX > minLogicalX && maxLogicalY > minLogicalY -> {
                rootWinOrgX = minLogicalX
                rootWinOrgY = minLogicalY
                rootWinExtX = maxLogicalX - minLogicalX
                rootWinExtY = maxLogicalY - minLogicalY
            }
            else -> return null
        }

        val bmp = Bitmap.createBitmap(reqW, reqH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dcStack = ArrayList<DcState>()
        var dc = DcState(
            winOrgX = rootWinOrgX,
            winOrgY = rootWinOrgY,
            winExtX = rootWinExtX,
            winExtY = rootWinExtY,
            vpOrgX = 0f,
            vpOrgY = 0f,
            vpExtX = reqW.toFloat(),
            vpExtY = reqH.toFloat()
        )
        val objects = arrayOfNulls<GdiObject>(numObjects)
        var hasCustomViewport = false

        fun addObject(obj: GdiObject) {
            val slot = objects.indexOfFirst { it == null }
            if (slot >= 0) objects[slot] = obj
        }

        fun mapX(lx: Float): Float {
            val extX = dc.winExtX.takeIf { abs(it) > 1e-4f } ?: 1f
            val vpX = if (hasCustomViewport) dc.vpExtX else reqW.toFloat()
            val oX = if (hasCustomViewport) dc.vpOrgX else 0f
            return oX + (lx - dc.winOrgX) * (vpX / extX)
        }

        fun mapY(ly: Float): Float {
            val extY = dc.winExtY.takeIf { abs(it) > 1e-4f } ?: 1f
            val vpY = if (hasCustomViewport) dc.vpExtY else reqH.toFloat()
            val oY = if (hasCustomViewport) dc.vpOrgY else 0f
            return oY + (ly - dc.winOrgY) * (vpY / extY)
        }

        fun logicalScaleX(): Float {
            val sx = abs(mapX(1000f) - mapX(0f)) / 1000f
            return sx.takeIf { it.isFinite() && it > 1e-5f } ?: abs(reqW / (dc.winExtX.takeIf { abs(it) > 1e-4f } ?: 1f))
        }

        fun logicalScaleY(): Float {
            val sy = abs(mapY(1000f) - mapY(0f)) / 1000f
            return sy.takeIf { it.isFinite() && it > 1e-5f } ?: abs(reqH / (dc.winExtY.takeIf { abs(it) > 1e-4f } ?: 1f))
        }

        fun avgPxScale(): Float {
            return ((logicalScaleX() + logicalScaleY()) * 0.5f).coerceIn(0.002f, 100f)
        }

        fun drawPathWithBrushAndPen(path: Path) {
            path.fillType = if (dc.polyFillMode == 2) Path.FillType.WINDING else Path.FillType.EVEN_ODD
            buildFillPaint(dc.brush)?.let { canvas.drawPath(path, it) }
            buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawPath(path, it) }
        }

        var pos = recordsStart
        while (pos + 6 <= bytes.size) {
            val rdSizeWords = s32(bytes, pos)
            val rdFunc = u16(bytes, pos + 4)
            val recBytes = rdSizeWords * 2
            if (rdSizeWords < 3 || pos + recBytes > bytes.size) break
            if (rdFunc == 0x0000) break
            val p = pos + 6

            when (rdFunc) {
                0x001E -> { // META_SAVEDC
                    dcStack.add(dc.copyState())
                    canvas.save()
                }
                0x0127 -> { // META_RESTOREDC
                    val n = if (recBytes >= 8) s16(bytes, p) else -1
                    val targetIdx = if (n < 0) dcStack.size + n else n - 1
                    if (targetIdx in dcStack.indices) {
                        while (dcStack.size > targetIdx) {
                            dc = dcStack.removeAt(dcStack.lastIndex)
                            canvas.restore()
                        }
                    } else if (dcStack.isNotEmpty()) {
                        dc = dcStack.removeAt(dcStack.lastIndex)
                        canvas.restore()
                    }
                }
                0x0103 -> if (recBytes >= 8) dc.mapMode = u16(bytes, p)
                0x0102 -> if (recBytes >= 8) dc.bkMode = u16(bytes, p)
                0x0201 -> if (recBytes >= 10) dc.bkColor = colorRefToArgb(s32(bytes, p))
                0x0209 -> if (recBytes >= 10) dc.textColor = colorRefToArgb(s32(bytes, p))
                0x0106 -> if (recBytes >= 8) dc.polyFillMode = u16(bytes, p)
                0x012E -> if (recBytes >= 8) dc.textAlign = u16(bytes, p)
                0x020B -> if (recBytes >= 10) { // SETWINDOWORG
                    dc.winOrgY = s16(bytes, p).toFloat()
                    dc.winOrgX = s16(bytes, p + 2).toFloat()
                }
                0x020C -> if (recBytes >= 10) { // SETWINDOWEXT
                    val ey = s16(bytes, p).toFloat()
                    val ex = s16(bytes, p + 2).toFloat()
                    if (ex != 0f) dc.winExtX = ex
                    if (ey != 0f) dc.winExtY = ey
                }
                0x020F -> if (recBytes >= 10) { // OFFSETWINDOWORG
                    dc.winOrgY += s16(bytes, p).toFloat()
                    dc.winOrgX += s16(bytes, p + 2).toFloat()
                }
                0x0410 -> if (recBytes >= 14) { // SCALEWINDOWEXT
                    val yDen = s16(bytes, p).toFloat().takeIf { it != 0f } ?: 1f
                    val yNum = s16(bytes, p + 2).toFloat()
                    val xDen = s16(bytes, p + 4).toFloat().takeIf { it != 0f } ?: 1f
                    val xNum = s16(bytes, p + 6).toFloat()
                    dc.winExtX = dc.winExtX * xNum / xDen
                    dc.winExtY = dc.winExtY * yNum / yDen
                }
                0x020D -> if (recBytes >= 10) { // SETVIEWPORTORG
                    dc.vpOrgY = s16(bytes, p).toFloat()
                    dc.vpOrgX = s16(bytes, p + 2).toFloat()
                }
                0x020E -> if (recBytes >= 10) { // SETVIEWPORTEXT
                    val ey = s16(bytes, p).toFloat()
                    val ex = s16(bytes, p + 2).toFloat()
                    if (ex != 0f && ey != 0f) {
                        // Normalize viewport into reqW x reqH if it was set proportionally
                        if (!hasCustomViewport && !hasPlaceableBounds) {
                            dc.vpExtX = reqW.toFloat()
                            dc.vpExtY = reqH.toFloat()
                        } else {
                            dc.vpExtX = ex
                            dc.vpExtY = ey
                        }
                    }
                }
                0x02FA -> if (recBytes >= 16) { // CREATEPENINDIRECT
                    val style = u16(bytes, p)
                    val width = abs(s16(bytes, p + 2)).toFloat()
                    val col = colorRefToArgb(s32(bytes, p + 6))
                    addObject(GdiObject.Pen(style, width, col))
                }
                0x02FC -> if (recBytes >= 14) { // CREATEBRUSHINDIRECT
                    val style = u16(bytes, p)
                    val col = colorRefToArgb(s32(bytes, p + 2))
                    addObject(GdiObject.Brush(style, col))
                }
                0x02FB -> if (recBytes >= 24) { // CREATEFONTINDIRECT
                    val rawH = s16(bytes, p)
                    val lfH = if (rawH == 0) {
                        (abs(dc.winExtY) * 0.10f).coerceAtLeast(10f)
                    } else {
                        abs(rawH).toFloat().coerceAtLeast(2f)
                    }
                    val lfWeight = s16(bytes, p + 8)
                    val lfItalic = (bytes[p + 10].toInt() and 0xFF) != 0
                    val lfUnderline = (bytes[p + 11].toInt() and 0xFF) != 0
                    val lfStrike = (bytes[p + 12].toInt() and 0xFF) != 0
                    val lfCharSet = bytes[p + 13].toInt() and 0xFF
                    val faceEnd = (p + 18 until min(pos + recBytes, p + 50)).firstOrNull { bytes[it] == 0.toByte() }
                        ?: min(pos + recBytes, p + 50)
                    val face = String(bytes, p + 18, (faceEnd - (p + 18)).coerceAtLeast(0), Charsets.ISO_8859_1)
                    addObject(GdiObject.FontObj(lfH, lfWeight, lfItalic, lfUnderline, lfStrike, face, lfCharSet, isEmHeight = rawH < 0))
                }
                0x00F7, 0x0142, 0x01F9, 0x06FF -> addObject(GdiObject.Other)
                0x012D -> if (recBytes >= 8) { // SELECTOBJECT
                    val idx = u16(bytes, p)
                    val obj = objects.getOrNull(idx)
                    when (obj) {
                        is GdiObject.Pen -> dc.pen = obj
                        is GdiObject.Brush -> dc.brush = obj
                        is GdiObject.FontObj -> dc.font = obj
                        else -> Unit
                    }
                }
                0x01F0 -> if (recBytes >= 8) { // DELETEOBJECT
                    val idx = u16(bytes, p)
                    if (idx in objects.indices) objects[idx] = null
                }
                0x0214 -> if (recBytes >= 10) { // MOVETO
                    dc.curY = s16(bytes, p).toFloat()
                    dc.curX = s16(bytes, p + 2).toFloat()
                }
                0x0213 -> if (recBytes >= 10) { // LINETO
                    val ny = s16(bytes, p).toFloat()
                    val nx = s16(bytes, p + 2).toFloat()
                    buildStrokePaint(dc.pen, avgPxScale())?.let { paint ->
                        canvas.drawLine(mapX(dc.curX), mapY(dc.curY), mapX(nx), mapY(ny), paint)
                    }
                    dc.curX = nx
                    dc.curY = ny
                }
                0x0325 -> if (recBytes >= 8) { // POLYLINE
                    val cnt = u16(bytes, p).coerceAtMost((recBytes - 8) / 4)
                    if (cnt >= 2) {
                        val path = Path()
                        for (i in 0 until cnt) {
                            val px = mapX(s16(bytes, p + 2 + i * 4).toFloat())
                            val py = mapY(s16(bytes, p + 4 + i * 4).toFloat())
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawPath(path, it) }
                    }
                }
                0x0324 -> if (recBytes >= 8) { // POLYGON
                    val cnt = u16(bytes, p).coerceAtMost((recBytes - 8) / 4)
                    if (cnt >= 2) {
                        val path = Path()
                        for (i in 0 until cnt) {
                            val px = mapX(s16(bytes, p + 2 + i * 4).toFloat())
                            val py = mapY(s16(bytes, p + 4 + i * 4).toFloat())
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        path.close()
                        drawPathWithBrushAndPen(path)
                    }
                }
                0x0538 -> if (recBytes >= 10) { // POLYPOLYGON
                    val nPolys = u16(bytes, p)
                    var ptPos = p + 2 + nPolys * 2
                    if (ptPos <= pos + recBytes) {
                        val path = Path()
                        for (k in 0 until nPolys) {
                            val cnt = u16(bytes, p + 2 + k * 2)
                            var first = true
                            for (i in 0 until cnt) {
                                if (ptPos + 4 > pos + recBytes) break
                                val px = mapX(s16(bytes, ptPos).toFloat())
                                val py = mapY(s16(bytes, ptPos + 2).toFloat())
                                ptPos += 4
                                if (first) {
                                    path.moveTo(px, py)
                                    first = false
                                } else {
                                    path.lineTo(px, py)
                                }
                            }
                            if (!first) path.close()
                        }
                        drawPathWithBrushAndPen(path)
                    }
                }
                0x041B -> if (recBytes >= 14) { // RECTANGLE
                    val b = mapY(s16(bytes, p).toFloat())
                    val r = mapX(s16(bytes, p + 2).toFloat())
                    val t = mapY(s16(bytes, p + 4).toFloat())
                    val l = mapX(s16(bytes, p + 6).toFloat())
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    buildFillPaint(dc.brush)?.let { canvas.drawRect(rect, it) }
                    buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawRect(rect, it) }
                }
                0x0418 -> if (recBytes >= 14) { // ELLIPSE
                    val b = mapY(s16(bytes, p).toFloat())
                    val r = mapX(s16(bytes, p + 2).toFloat())
                    val t = mapY(s16(bytes, p + 4).toFloat())
                    val l = mapX(s16(bytes, p + 6).toFloat())
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    buildFillPaint(dc.brush)?.let { canvas.drawOval(rect, it) }
                    buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawOval(rect, it) }
                }
                0x061C -> if (recBytes >= 18) { // ROUNDRECT
                    val eh = abs(s16(bytes, p).toFloat()) * avgPxScale()
                    val ew = abs(s16(bytes, p + 2).toFloat()) * avgPxScale()
                    val b = mapY(s16(bytes, p + 4).toFloat())
                    val r = mapX(s16(bytes, p + 6).toFloat())
                    val t = mapY(s16(bytes, p + 8).toFloat())
                    val l = mapX(s16(bytes, p + 10).toFloat())
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    buildFillPaint(dc.brush)?.let { canvas.drawRoundRect(rect, ew / 2f, eh / 2f, it) }
                    buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawRoundRect(rect, ew / 2f, eh / 2f, it) }
                }
                0x0817, 0x081A, 0x0830 -> if (recBytes >= 22) { // ARC / PIE / CHORD
                    val yEnd = mapY(s16(bytes, p).toFloat())
                    val xEnd = mapX(s16(bytes, p + 2).toFloat())
                    val yStart = mapY(s16(bytes, p + 4).toFloat())
                    val xStart = mapX(s16(bytes, p + 6).toFloat())
                    val b = mapY(s16(bytes, p + 8).toFloat())
                    val r = mapX(s16(bytes, p + 10).toFloat())
                    val t = mapY(s16(bytes, p + 12).toFloat())
                    val l = mapX(s16(bytes, p + 14).toFloat())
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    val startAng = Math.toDegrees(atan2((yStart - rect.centerY()).toDouble(), (xStart - rect.centerX()).toDouble())).toFloat()
                    val endAng = Math.toDegrees(atan2((yEnd - rect.centerY()).toDouble(), (xEnd - rect.centerX()).toDouble())).toFloat()
                    var sweep = startAng - endAng
                    if (sweep <= 0f) sweep += 360f
                    if (rdFunc == 0x0817) {
                        buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawArc(rect, endAng, sweep, false, it) }
                    } else if (rdFunc == 0x081A) {
                        buildFillPaint(dc.brush)?.let { canvas.drawArc(rect, endAng, sweep, true, it) }
                        buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawArc(rect, endAng, sweep, true, it) }
                    } else {
                        val path = Path().apply {
                            arcTo(rect, endAng, sweep)
                            close()
                        }
                        drawPathWithBrushAndPen(path)
                    }
                }
                0x0416 -> if (recBytes >= 14) { // INTERSECTCLIPRECT
                    val b = mapY(s16(bytes, p).toFloat())
                    val r = mapX(s16(bytes, p + 2).toFloat())
                    val t = mapY(s16(bytes, p + 4).toFloat())
                    val l = mapX(s16(bytes, p + 6).toFloat())
                    val cl = min(l, r); val ct = min(t, b); val cr = max(l, r); val cb = max(t, b)
                    if (cr - cl >= 1f && cb - ct >= 1f) {
                        canvas.clipRect(cl, ct, cr, cb)
                    }
                }
                0x0415 -> if (recBytes >= 14) { // EXCLUDECLIPRECT
                    val b = mapY(s16(bytes, p).toFloat())
                    val r = mapX(s16(bytes, p + 2).toFloat())
                    val t = mapY(s16(bytes, p + 4).toFloat())
                    val l = mapX(s16(bytes, p + 6).toFloat())
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        canvas.clipOutRect(min(l, r), min(t, b), max(l, r), max(t, b))
                    } else {
                        @Suppress("DEPRECATION")
                        canvas.clipRect(min(l, r), min(t, b), max(l, r), max(t, b), Region.Op.DIFFERENCE)
                    }
                }
                0x0F43 -> if (recBytes >= 30) { // META_STRETCHDIB
                    // Params: dwRop(4), wUsage(2), srcH(2), srcW(2), srcY(2), srcX(2), dstH(2), dstW(2), dstY(2), dstX(2), DIB...
                    val dstH = mapY(s16(bytes, p + 14).toFloat()) - mapY(0f)
                    val dstW = mapX(s16(bytes, p + 16).toFloat()) - mapX(0f)
                    val dstY = mapY(s16(bytes, p + 18).toFloat())
                    val dstX = mapX(s16(bytes, p + 20).toFloat())
                    val dibStart = p + 22
                    drawEmbeddedDib(canvas, bytes, dibStart, pos + recBytes, dstX, dstY, dstW, dstH)
                }
                0x0B41 -> if (recBytes >= 26) { // META_DIBSTRETCHBLT
                    val dstH = mapY(s16(bytes, p + 12).toFloat()) - mapY(0f)
                    val dstW = mapX(s16(bytes, p + 14).toFloat()) - mapX(0f)
                    val dstY = mapY(s16(bytes, p + 16).toFloat())
                    val dstX = mapX(s16(bytes, p + 18).toFloat())
                    val dibStart = p + 20
                    drawEmbeddedDib(canvas, bytes, dibStart, pos + recBytes, dstX, dstY, dstW, dstH)
                }
                0x0A32 -> if (recBytes >= 14) { // META_EXTTEXTOUT
                    val useCur = (dc.textAlign and 0x01) != 0
                    val rawY = if (useCur) dc.curY else s16(bytes, p).toFloat()
                    val rawX = if (useCur) dc.curX else s16(bytes, p + 2).toFloat()
                    val ty = mapY(rawY)
                    val tx = mapX(rawX)
                    val charCount = u16(bytes, p + 4)
                    val fwOpts = u16(bytes, p + 6)
                    var strPos = p + 8
                    if ((fwOpts and 0x06) != 0 && strPos + 8 <= pos + recBytes) {
                        val cl = mapX(s16(bytes, strPos).toFloat())
                        val ct = mapY(s16(bytes, strPos + 2).toFloat())
                        val cr = mapX(s16(bytes, strPos + 4).toFloat())
                        val cb = mapY(s16(bytes, strPos + 6).toFloat())
                        if ((fwOpts and 0x02) != 0 && dc.bkMode == 2) {
                            val bgPaint = Paint().apply { style = Paint.Style.FILL; color = dc.bkColor }
                            canvas.drawRect(min(cl, cr), min(ct, cb), max(cl, cr), max(ct, cb), bgPaint)
                        }
                        strPos += 8
                    }
                    if (charCount > 0 && strPos + charCount <= pos + recBytes) {
                        val rawTxt = String(bytes, strPos, charCount, Charsets.ISO_8859_1)
                        val txt = decodeSymbolString(rawTxt, dc.font)
                        val paddedLen = charCount + (charCount and 1)
                        val dxStart = strPos + paddedLen
                        val sx = logicalScaleX()
                        val isPdy = (fwOpts and 0x2000) != 0
                        val isGlyphIdx = (fwOpts and 0x0010) != 0
                        val dxOffsets = when {
                            isGlyphIdx -> null
                            isPdy && dxStart + charCount * 4 <= pos + recBytes ->
                                FloatArray(charCount) { i -> s16(bytes, dxStart + i * 4) * sx }
                            !isPdy && dxStart + charCount * 2 <= pos + recBytes ->
                                FloatArray(charCount) { i -> s16(bytes, dxStart + i * 2) * sx }
                            else -> null
                        }
                        val advPx = drawGdiText(canvas, txt, tx, ty, dc, logicalScaleY(), dxOffsets)
                        if (useCur) dc.curX += advPx / sx
                    }
                }
                0x0521 -> if (recBytes >= 10) { // META_TEXTOUT
                    val charCount = u16(bytes, p)
                    val strPos = p + 2
                    val paddedLen = charCount + (charCount % 2)
                    if (charCount > 0 && strPos + paddedLen + 4 <= pos + recBytes) {
                        val rawTxt = String(bytes, strPos, charCount, Charsets.ISO_8859_1)
                        val txt = decodeSymbolString(rawTxt, dc.font)
                        val useCur = (dc.textAlign and 0x01) != 0
                        val ty = mapY(if (useCur) dc.curY else s16(bytes, strPos + paddedLen).toFloat())
                        val tx = mapX(if (useCur) dc.curX else s16(bytes, strPos + paddedLen + 2).toFloat())
                        val advPx = drawGdiText(canvas, txt, tx, ty, dc, logicalScaleY(), null)
                        if (useCur) dc.curX += advPx / logicalScaleX()
                    }
                }
            }

            pos += recBytes
        }

        return bmp
    }

    // ---------------------------------------------------------------------------------------------
    // EMF (Enhanced Metafile) Renderer
    // ---------------------------------------------------------------------------------------------

    private fun renderEmf(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        val boundsL = s32(bytes, 8).toFloat()
        val boundsT = s32(bytes, 12).toFloat()
        val boundsR = s32(bytes, 16).toFloat()
        val boundsB = s32(bytes, 20).toFloat()
        val boundsW = (boundsR - boundsL).takeIf { it > 0f }
        val boundsH = (boundsB - boundsT).takeIf { it > 0f }

        val frameL = s32(bytes, 24).toFloat()
        val frameT = s32(bytes, 28).toFloat()
        val frameR = s32(bytes, 32).toFloat()
        val frameB = s32(bytes, 36).toFloat()

        val nHandles = s32(bytes, 56).coerceIn(16, 8192)
        val szlDevX = if (bytes.size >= 88) s32(bytes, 72).toFloat() else 0f
        val szlDevY = if (bytes.size >= 88) s32(bytes, 76).toFloat() else 0f
        val szlMmX = if (bytes.size >= 88) s32(bytes, 80).toFloat() else 0f
        val szlMmY = if (bytes.size >= 88) s32(bytes, 84).toFloat() else 0f
        val hasDevRatio = szlDevX > 0f && szlDevY > 0f && szlMmX > 0f && szlMmY > 0f
        val pxPer01MmX = if (hasDevRatio) szlDevX / (szlMmX * 100f) else 1f
        val pxPer01MmY = if (hasDevRatio) szlDevY / (szlMmY * 100f) else 1f

        val originX = boundsL.takeIf { boundsW != null } ?: (frameL * pxPer01MmX)
        val originY = boundsT.takeIf { boundsH != null } ?: (frameT * pxPer01MmY)
        val spanX = boundsW ?: ((frameR - frameL) * pxPer01MmX).takeIf { it > 1f } ?: 1000f
        val spanY = boundsH ?: ((frameB - frameT) * pxPer01MmY).takeIf { it > 1f } ?: 1000f

        val bmp = Bitmap.createBitmap(reqW, reqH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val dcStack = ArrayList<DcState>()
        var dc = DcState(
            winOrgX = originX,
            winOrgY = originY,
            winExtX = spanX,
            winExtY = spanY,
            vpOrgX = originX,
            vpOrgY = originY,
            vpExtX = spanX,
            vpExtY = spanY
        )
        val objects = HashMap<Int, GdiObject>(nHandles)
        var inPath = false
        var activePath = Path()
        var hasCustomWinVp = false

        // Base mapping from logical bounds [originX..originX+spanX] to canvas [0..reqW]
        val baseScaleX = reqW.toFloat() / spanX
        val baseScaleY = reqH.toFloat() / spanY

        fun mapPoint(lx: Float, ly: Float): Pair<Float, Float> {
            val pts = floatArrayOf(lx, ly)
            dc.worldMatrix.mapPoints(pts)
            val wx = pts[0]
            val wy = pts[1]
            return if (hasCustomWinVp) {
                val wExtX = dc.winExtX.takeIf { abs(it) > 1e-4f } ?: spanX
                val wExtY = dc.winExtY.takeIf { abs(it) > 1e-4f } ?: spanY
                val devX = dc.vpOrgX + (wx - dc.winOrgX) * (dc.vpExtX / wExtX)
                val devY = dc.vpOrgY + (wy - dc.winOrgY) * (dc.vpExtY / wExtY)
                ((devX - originX) * baseScaleX) to ((devY - originY) * baseScaleY)
            } else {
                ((wx - originX) * baseScaleX) to ((wy - originY) * baseScaleY)
            }
        }

        fun logicalScaleX(): Float {
            val (x0, y0) = mapPoint(0f, 0f)
            val (x1, y1) = mapPoint(1000f, 0f)
            val s = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat() / 1000f
            return s.takeIf { it.isFinite() && it > 1e-5f } ?: abs(baseScaleX)
        }

        fun logicalScaleY(): Float {
            val (x0, y0) = mapPoint(0f, 0f)
            val (x1, y1) = mapPoint(0f, 1000f)
            val s = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat() / 1000f
            return s.takeIf { it.isFinite() && it > 1e-5f } ?: abs(baseScaleY)
        }

        fun avgPxScale(): Float {
            return ((logicalScaleX() + logicalScaleY()) * 0.5f).coerceIn(0.002f, 100f)
        }

        fun resolveObject(ihObject: Int): GdiObject? {
            return if ((ihObject and 0x80000000.toInt()) != 0) stockObject(ihObject) else objects[ihObject]
        }

        fun drawVectorPath(path: Path, closeAndFill: Boolean) {
            path.fillType = if (dc.polyFillMode == 2) Path.FillType.WINDING else Path.FillType.EVEN_ODD
            if (closeAndFill) {
                buildFillPaint(dc.brush)?.let { canvas.drawPath(path, it) }
            }
            buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawPath(path, it) }
        }

        var pos = 0
        while (pos + 8 <= bytes.size) {
            val iType = s32(bytes, pos)
            val nSize = s32(bytes, pos + 4)
            if (nSize < 8 || pos + nSize > bytes.size) break
            if (iType == 14) break // EMR_EOF
            val p = pos + 8
            val pEnd = pos + nSize

            when (iType) {
                33 -> { // EMR_SAVEDC
                    dcStack.add(dc.copyState())
                    canvas.save()
                }
                34 -> { // EMR_RESTOREDC
                    val rel = if (nSize >= 12) s32(bytes, p) else -1
                    val targetIdx = if (rel < 0) dcStack.size + rel else rel - 1
                    if (targetIdx in dcStack.indices) {
                        while (dcStack.size > targetIdx) {
                            dc = dcStack.removeAt(dcStack.lastIndex)
                            canvas.restore()
                        }
                    } else if (dcStack.isNotEmpty()) {
                        dc = dcStack.removeAt(dcStack.lastIndex)
                        canvas.restore()
                    }
                }
                17 -> if (nSize >= 12) dc.mapMode = s32(bytes, p)
                18 -> if (nSize >= 12) dc.bkMode = s32(bytes, p)
                19 -> if (nSize >= 12) dc.polyFillMode = s32(bytes, p)
                22 -> if (nSize >= 12) dc.textAlign = s32(bytes, p) // EMR_SETTEXTALIGN
                25 -> if (nSize >= 12) dc.bkColor = colorRefToArgb(s32(bytes, p))
                24 -> if (nSize >= 12) dc.textColor = colorRefToArgb(s32(bytes, p))
                9 -> if (nSize >= 16) { // EMR_SETWINDOWEXTEX
                    val ex = s32(bytes, p).toFloat()
                    val ey = s32(bytes, p + 4).toFloat()
                    if (ex != 0f && ey != 0f) {
                        dc.winExtX = ex; dc.winExtY = ey
                        hasCustomWinVp = true
                    }
                }
                10 -> if (nSize >= 16) { // EMR_SETWINDOWORGEX
                    dc.winOrgX = s32(bytes, p).toFloat()
                    dc.winOrgY = s32(bytes, p + 4).toFloat()
                    hasCustomWinVp = true
                }
                11 -> if (nSize >= 16) { // EMR_SETVIEWPORTEXTEX
                    val ex = s32(bytes, p).toFloat()
                    val ey = s32(bytes, p + 4).toFloat()
                    if (ex != 0f && ey != 0f) {
                        dc.vpExtX = ex; dc.vpExtY = ey
                        hasCustomWinVp = true
                    }
                }
                12 -> if (nSize >= 16) { // EMR_SETVIEWPORTORGEX
                    dc.vpOrgX = s32(bytes, p).toFloat()
                    dc.vpOrgY = s32(bytes, p + 4).toFloat()
                    hasCustomWinVp = true
                }
                31 -> if (nSize >= 24) { // EMR_SCALEVIEWPORTEXTEX
                    val xNum = s32(bytes, p).toFloat()
                    val xDen = s32(bytes, p + 4).toFloat().takeIf { it != 0f } ?: 1f
                    val yNum = s32(bytes, p + 8).toFloat()
                    val yDen = s32(bytes, p + 12).toFloat().takeIf { it != 0f } ?: 1f
                    if (xNum != 0f && yNum != 0f) {
                        dc.vpExtX = dc.vpExtX * xNum / xDen
                        dc.vpExtY = dc.vpExtY * yNum / yDen
                        hasCustomWinVp = true
                    }
                }
                32 -> if (nSize >= 24) { // EMR_SCALEWINDOWEXTEX
                    val xNum = s32(bytes, p).toFloat()
                    val xDen = s32(bytes, p + 4).toFloat().takeIf { it != 0f } ?: 1f
                    val yNum = s32(bytes, p + 8).toFloat()
                    val yDen = s32(bytes, p + 12).toFloat().takeIf { it != 0f } ?: 1f
                    if (xNum != 0f && yNum != 0f) {
                        dc.winExtX = dc.winExtX * xNum / xDen
                        dc.winExtY = dc.winExtY * yNum / yDen
                        hasCustomWinVp = true
                    }
                }
                35 -> if (nSize >= 32) { // EMR_SETWORLDTRANSFORM
                    dc.worldMatrix = readXformMatrix(bytes, p)
                }
                36 -> if (nSize >= 36) { // EMR_MODIFYWORLDTRANSFORM
                    val xform = readXformMatrix(bytes, p)
                    when (s32(bytes, p + 24)) {
                        1 -> dc.worldMatrix.reset() // MWT_IDENTITY
                        2 -> dc.worldMatrix.preConcat(xform) // MWT_LEFTMULTIPLY
                        3 -> dc.worldMatrix.postConcat(xform) // MWT_RIGHTMULTIPLY
                        4 -> dc.worldMatrix.set(xform) // MWT_SET
                    }
                }
                38 -> if (nSize >= 28) { // EMR_CREATEPEN
                    val ihPen = s32(bytes, p)
                    val style = s32(bytes, p + 4)
                    val width = abs(s32(bytes, p + 8)).toFloat()
                    val col = colorRefToArgb(s32(bytes, p + 16))
                    objects[ihPen] = GdiObject.Pen(style, width, col)
                }
                95 -> if (nSize >= 48) { // EMR_EXTCREATEPEN
                    val ihPen = s32(bytes, p)
                    val style = s32(bytes, p + 20) and 0x0F
                    val width = abs(s32(bytes, p + 24)).toFloat()
                    val col = colorRefToArgb(s32(bytes, p + 32))
                    objects[ihPen] = GdiObject.Pen(style, width, col)
                }
                39 -> if (nSize >= 24) { // EMR_CREATEBRUSHINDIRECT
                    val ihBrush = s32(bytes, p)
                    val style = s32(bytes, p + 4)
                    val col = colorRefToArgb(s32(bytes, p + 8))
                    objects[ihBrush] = GdiObject.Brush(style, col)
                }
                82 -> if (nSize >= 76) { // EMR_EXTCREATEFONTINDIRECTW
                    val ihFont = s32(bytes, p)
                    val rawH = s32(bytes, p + 4)
                    val lfH = if (rawH == 0) {
                        (abs(dc.winExtY) * 0.10f).coerceAtLeast(10f)
                    } else {
                        abs(rawH).toFloat().coerceAtLeast(2f)
                    }
                    val lfWeight = s32(bytes, p + 20)
                    val lfItalic = (bytes[p + 24].toInt() and 0xFF) != 0
                    val lfUnderline = (bytes[p + 25].toInt() and 0xFF) != 0
                    val lfStrike = (bytes[p + 26].toInt() and 0xFF) != 0
                    val lfCharSet = bytes[p + 27].toInt() and 0xFF
                    val rawFace = String(bytes, p + 32, min(64, pEnd - (p + 32)), Charsets.UTF_16LE)
                    objects[ihFont] = GdiObject.FontObj(lfH, lfWeight, lfItalic, lfUnderline, lfStrike, rawFace.substringBefore('\u0000'), lfCharSet, isEmHeight = rawH < 0)
                }
                37 -> if (nSize >= 12) { // EMR_SELECTOBJECT
                    val ihObj = s32(bytes, p)
                    when (val obj = resolveObject(ihObj)) {
                        is GdiObject.Pen -> dc.pen = obj
                        is GdiObject.Brush -> dc.brush = obj
                        is GdiObject.FontObj -> dc.font = obj
                        else -> Unit
                    }
                }
                40 -> if (nSize >= 12) { // EMR_DELETEOBJECT
                    objects.remove(s32(bytes, p))
                }
                59 -> { // EMR_BEGINPATH
                    inPath = true
                    activePath = Path()
                }
                60 -> { // EMR_ENDPATH
                    inPath = false
                }
                61 -> { // EMR_CLOSEFIGURE
                    activePath.close()
                }
                62 -> { // EMR_FILLPATH
                    activePath.fillType = if (dc.polyFillMode == 2) Path.FillType.WINDING else Path.FillType.EVEN_ODD
                    buildFillPaint(dc.brush)?.let { canvas.drawPath(activePath, it) }
                }
                63 -> { // EMR_STROKEANDFILLPATH
                    drawVectorPath(activePath, closeAndFill = true)
                }
                64 -> { // EMR_STROKEPATH
                    drawVectorPath(activePath, closeAndFill = false)
                }
                67 -> { // EMR_SELECTCLIPPATH
                    canvas.clipPath(activePath)
                }
                27 -> if (nSize >= 16) { // EMR_MOVETOEX
                    dc.curX = s32(bytes, p).toFloat()
                    dc.curY = s32(bytes, p + 4).toFloat()
                    if (inPath) {
                        val (mx, my) = mapPoint(dc.curX, dc.curY)
                        activePath.moveTo(mx, my)
                    }
                }
                54 -> if (nSize >= 16) { // EMR_LINETO
                    val nx = s32(bytes, p).toFloat()
                    val ny = s32(bytes, p + 4).toFloat()
                    val (sx, sy) = mapPoint(dc.curX, dc.curY)
                    val (ex, ey) = mapPoint(nx, ny)
                    if (inPath) {
                        activePath.lineTo(ex, ey)
                    } else {
                        buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawLine(sx, sy, ex, ey, it) }
                    }
                    dc.curX = nx; dc.curY = ny
                }
                // Poly* 32-bit records (bounds 16 + count 4 + pts)
                2, 3, 4, 5, 6 -> if (nSize >= 28) {
                    val cnt = s32(bytes, p + 16).coerceAtMost((pEnd - (p + 20)) / 8)
                    val target = if (inPath) activePath else Path()
                    var ptsOff = p + 20
                    when (iType) {
                        3, 4 -> { // POLYGON / POLYLINE
                            for (i in 0 until cnt) {
                                val (mx, my) = mapPoint(s32(bytes, ptsOff).toFloat(), s32(bytes, ptsOff + 4).toFloat())
                                ptsOff += 8
                                if (i == 0) target.moveTo(mx, my) else target.lineTo(mx, my)
                            }
                            if (iType == 3) target.close()
                            if (!inPath) drawVectorPath(target, closeAndFill = (iType == 3))
                        }
                        6 -> { // POLYLINETO
                            if (!inPath) {
                                val (sx, sy) = mapPoint(dc.curX, dc.curY)
                                target.moveTo(sx, sy)
                            }
                            for (i in 0 until cnt) {
                                val lx = s32(bytes, ptsOff).toFloat()
                                val ly = s32(bytes, ptsOff + 4).toFloat()
                                ptsOff += 8
                                val (mx, my) = mapPoint(lx, ly)
                                target.lineTo(mx, my)
                                dc.curX = lx; dc.curY = ly
                            }
                            if (!inPath) drawVectorPath(target, closeAndFill = false)
                        }
                        2 -> if (cnt >= 4) { // POLYBEZIER
                            val (x0, y0) = mapPoint(s32(bytes, ptsOff).toFloat(), s32(bytes, ptsOff + 4).toFloat())
                            target.moveTo(x0, y0)
                            ptsOff += 8
                            var rem = cnt - 1
                            while (rem >= 3) {
                                val (c1x, c1y) = mapPoint(s32(bytes, ptsOff).toFloat(), s32(bytes, ptsOff + 4).toFloat())
                                val (c2x, c2y) = mapPoint(s32(bytes, ptsOff + 8).toFloat(), s32(bytes, ptsOff + 12).toFloat())
                                val (ex, ey) = mapPoint(s32(bytes, ptsOff + 16).toFloat(), s32(bytes, ptsOff + 20).toFloat())
                                target.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
                                ptsOff += 24; rem -= 3
                            }
                            if (!inPath) drawVectorPath(target, closeAndFill = false)
                        }
                        5 -> if (cnt >= 3) { // POLYBEZIERTO
                            if (!inPath) {
                                val (sx, sy) = mapPoint(dc.curX, dc.curY)
                                target.moveTo(sx, sy)
                            }
                            var rem = cnt
                            while (rem >= 3) {
                                val (c1x, c1y) = mapPoint(s32(bytes, ptsOff).toFloat(), s32(bytes, ptsOff + 4).toFloat())
                                val (c2x, c2y) = mapPoint(s32(bytes, ptsOff + 8).toFloat(), s32(bytes, ptsOff + 12).toFloat())
                                val lx = s32(bytes, ptsOff + 16).toFloat()
                                val ly = s32(bytes, ptsOff + 20).toFloat()
                                val (ex, ey) = mapPoint(lx, ly)
                                target.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
                                dc.curX = lx; dc.curY = ly
                                ptsOff += 24; rem -= 3
                            }
                            if (!inPath) drawVectorPath(target, closeAndFill = false)
                        }
                    }
                }
                // Poly* 16-bit records (bounds 16 + count 4 + pts(s16, s16))
                85, 86, 87, 88, 89 -> if (nSize >= 28) {
                    val cnt = s32(bytes, p + 16).coerceAtMost((pEnd - (p + 20)) / 4)
                    val target = if (inPath) activePath else Path()
                    var ptsOff = p + 20
                    when (iType) {
                        86, 87 -> { // POLYGON16 / POLYLINE16
                            for (i in 0 until cnt) {
                                val (mx, my) = mapPoint(s16(bytes, ptsOff).toFloat(), s16(bytes, ptsOff + 2).toFloat())
                                ptsOff += 4
                                if (i == 0) target.moveTo(mx, my) else target.lineTo(mx, my)
                            }
                            if (iType == 86) target.close()
                            if (!inPath) drawVectorPath(target, closeAndFill = (iType == 86))
                        }
                        89 -> { // POLYLINETO16
                            if (!inPath) {
                                val (sx, sy) = mapPoint(dc.curX, dc.curY)
                                target.moveTo(sx, sy)
                            }
                            for (i in 0 until cnt) {
                                val lx = s16(bytes, ptsOff).toFloat()
                                val ly = s16(bytes, ptsOff + 2).toFloat()
                                ptsOff += 4
                                val (mx, my) = mapPoint(lx, ly)
                                target.lineTo(mx, my)
                                dc.curX = lx; dc.curY = ly
                            }
                            if (!inPath) drawVectorPath(target, closeAndFill = false)
                        }
                        85 -> if (cnt >= 4) { // POLYBEZIER16
                            val (x0, y0) = mapPoint(s16(bytes, ptsOff).toFloat(), s16(bytes, ptsOff + 2).toFloat())
                            target.moveTo(x0, y0)
                            ptsOff += 4
                            var rem = cnt - 1
                            while (rem >= 3) {
                                val (c1x, c1y) = mapPoint(s16(bytes, ptsOff).toFloat(), s16(bytes, ptsOff + 2).toFloat())
                                val (c2x, c2y) = mapPoint(s16(bytes, ptsOff + 4).toFloat(), s16(bytes, ptsOff + 6).toFloat())
                                val (ex, ey) = mapPoint(s16(bytes, ptsOff + 8).toFloat(), s16(bytes, ptsOff + 10).toFloat())
                                target.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
                                ptsOff += 12; rem -= 3
                            }
                            if (!inPath) drawVectorPath(target, closeAndFill = false)
                        }
                        88 -> if (cnt >= 3) { // POLYBEZIERTO16
                            if (!inPath) {
                                val (sx, sy) = mapPoint(dc.curX, dc.curY)
                                target.moveTo(sx, sy)
                            }
                            var rem = cnt
                            while (rem >= 3) {
                                val (c1x, c1y) = mapPoint(s16(bytes, ptsOff).toFloat(), s16(bytes, ptsOff + 2).toFloat())
                                val (c2x, c2y) = mapPoint(s16(bytes, ptsOff + 4).toFloat(), s16(bytes, ptsOff + 6).toFloat())
                                val lx = s16(bytes, ptsOff + 8).toFloat()
                                val ly = s16(bytes, ptsOff + 10).toFloat()
                                val (ex, ey) = mapPoint(lx, ly)
                                target.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
                                dc.curX = lx; dc.curY = ly
                                ptsOff += 12; rem -= 3
                            }
                            if (!inPath) drawVectorPath(target, closeAndFill = false)
                        }
                    }
                }
                7, 8 -> if (nSize >= 32) { // POLYPOLYLINE / POLYPOLYGON (32-bit)
                    val nPolys = s32(bytes, p + 16).coerceAtLeast(0)
                    val countsStart = p + 24
                    var ptsOff = countsStart + nPolys * 4
                    if (ptsOff <= pEnd) {
                        val target = if (inPath) activePath else Path()
                        for (k in 0 until nPolys) {
                            val cnt = s32(bytes, countsStart + k * 4)
                            var first = true
                            for (i in 0 until cnt) {
                                if (ptsOff + 8 > pEnd) break
                                val (mx, my) = mapPoint(s32(bytes, ptsOff).toFloat(), s32(bytes, ptsOff + 4).toFloat())
                                ptsOff += 8
                                if (first) { target.moveTo(mx, my); first = false } else target.lineTo(mx, my)
                            }
                            if (iType == 8 && !first) target.close()
                        }
                        if (!inPath) drawVectorPath(target, closeAndFill = (iType == 8))
                    }
                }
                90, 91 -> if (nSize >= 32) { // POLYPOLYLINE16 / POLYPOLYGON16
                    val nPolys = s32(bytes, p + 16).coerceAtLeast(0)
                    val countsStart = p + 24
                    var ptsOff = countsStart + nPolys * 4
                    if (ptsOff <= pEnd) {
                        val target = if (inPath) activePath else Path()
                        for (k in 0 until nPolys) {
                            val cnt = s32(bytes, countsStart + k * 4)
                            var first = true
                            for (i in 0 until cnt) {
                                if (ptsOff + 4 > pEnd) break
                                val (mx, my) = mapPoint(s16(bytes, ptsOff).toFloat(), s16(bytes, ptsOff + 2).toFloat())
                                ptsOff += 4
                                if (first) { target.moveTo(mx, my); first = false } else target.lineTo(mx, my)
                            }
                            if (iType == 91 && !first) target.close()
                        }
                        if (!inPath) drawVectorPath(target, closeAndFill = (iType == 91))
                    }
                }
                42, 43 -> if (nSize >= 24) { // ELLIPSE / RECTANGLE
                    val (l, t) = mapPoint(s32(bytes, p).toFloat(), s32(bytes, p + 4).toFloat())
                    val (r, b) = mapPoint(s32(bytes, p + 8).toFloat(), s32(bytes, p + 12).toFloat())
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    if (inPath) {
                        if (iType == 42) activePath.addOval(rect, Path.Direction.CW)
                        else activePath.addRect(rect, Path.Direction.CW)
                    } else {
                        val fillPaint = buildFillPaint(dc.brush)
                        val strokePaint = buildStrokePaint(dc.pen, avgPxScale())
                        if (iType == 42) {
                            fillPaint?.let { canvas.drawOval(rect, it) }
                            strokePaint?.let { canvas.drawOval(rect, it) }
                        } else {
                            fillPaint?.let { canvas.drawRect(rect, it) }
                            strokePaint?.let { canvas.drawRect(rect, it) }
                        }
                    }
                }
                44 -> if (nSize >= 32) { // ROUNDRECT
                    val (l, t) = mapPoint(s32(bytes, p).toFloat(), s32(bytes, p + 4).toFloat())
                    val (r, b) = mapPoint(s32(bytes, p + 8).toFloat(), s32(bytes, p + 12).toFloat())
                    val ew = abs(s32(bytes, p + 16) * logicalScaleX()) / 2f
                    val eh = abs(s32(bytes, p + 20) * logicalScaleY()) / 2f
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    if (inPath) {
                        activePath.addRoundRect(rect, ew, eh, Path.Direction.CW)
                    } else {
                        buildFillPaint(dc.brush)?.let { canvas.drawRoundRect(rect, ew, eh, it) }
                        buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawRoundRect(rect, ew, eh, it) }
                    }
                }
                45, 46, 47 -> if (nSize >= 40) { // ARC / CHORD / PIE
                    val (l, t) = mapPoint(s32(bytes, p).toFloat(), s32(bytes, p + 4).toFloat())
                    val (r, b) = mapPoint(s32(bytes, p + 8).toFloat(), s32(bytes, p + 12).toFloat())
                    val (xs, ys) = mapPoint(s32(bytes, p + 16).toFloat(), s32(bytes, p + 20).toFloat())
                    val (xe, ye) = mapPoint(s32(bytes, p + 24).toFloat(), s32(bytes, p + 28).toFloat())
                    val rect = RectF(min(l, r), min(t, b), max(l, r), max(t, b))
                    val startAng = Math.toDegrees(atan2((ys - rect.centerY()).toDouble(), (xs - rect.centerX()).toDouble())).toFloat()
                    val endAng = Math.toDegrees(atan2((ye - rect.centerY()).toDouble(), (xe - rect.centerX()).toDouble())).toFloat()
                    var sweep = startAng - endAng
                    if (sweep <= 0f) sweep += 360f
                    when (iType) {
                        45 -> buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawArc(rect, endAng, sweep, false, it) }
                        47 -> {
                            buildFillPaint(dc.brush)?.let { canvas.drawArc(rect, endAng, sweep, true, it) }
                            buildStrokePaint(dc.pen, avgPxScale())?.let { canvas.drawArc(rect, endAng, sweep, true, it) }
                        }
                        46 -> {
                            val path = Path().apply { arcTo(rect, endAng, sweep); close() }
                            drawVectorPath(path, closeAndFill = true)
                        }
                    }
                }
                30 -> if (nSize >= 24) { // INTERSECTCLIPRECT
                    val (l, t) = mapPoint(s32(bytes, p).toFloat(), s32(bytes, p + 4).toFloat())
                    val (r, b) = mapPoint(s32(bytes, p + 8).toFloat(), s32(bytes, p + 12).toFloat())
                    val cl = min(l, r); val ct = min(t, b); val cr = max(l, r); val cb = max(t, b)
                    if (cr - cl >= 1f && cb - ct >= 1f) {
                        canvas.clipRect(cl, ct, cr, cb)
                    }
                }
                29 -> if (nSize >= 24) { // EXCLUDECLIPRECT
                    val (l, t) = mapPoint(s32(bytes, p).toFloat(), s32(bytes, p + 4).toFloat())
                    val (r, b) = mapPoint(s32(bytes, p + 8).toFloat(), s32(bytes, p + 12).toFloat())
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        canvas.clipOutRect(min(l, r), min(t, b), max(l, r), max(t, b))
                    } else {
                        @Suppress("DEPRECATION")
                        canvas.clipRect(min(l, r), min(t, b), max(l, r), max(t, b), Region.Op.DIFFERENCE)
                    }
                }
                76, 77 -> if (nSize >= 100) { // EMR_BITBLT / EMR_STRETCHBLT
                    val (dx, dy) = mapPoint(s32(bytes, p + 16).toFloat(), s32(bytes, p + 20).toFloat())
                    val (dx2, dy2) = mapPoint(
                        (s32(bytes, p + 16) + s32(bytes, p + 24)).toFloat(),
                        (s32(bytes, p + 20) + s32(bytes, p + 28)).toFloat()
                    )
                    val offBmiSrc = s32(bytes, p + 76)
                    val cbBmiSrc = s32(bytes, p + 80)
                    val offBitsSrc = s32(bytes, p + 84)
                    val cbBitsSrc = s32(bytes, p + 88)
                    if (offBmiSrc >= 8 && cbBmiSrc >= 40 && offBitsSrc >= offBmiSrc &&
                        pos + offBitsSrc + cbBitsSrc <= pEnd
                    ) {
                        val dib = ByteArray(cbBmiSrc + cbBitsSrc)
                        System.arraycopy(bytes, pos + offBmiSrc, dib, 0, cbBmiSrc)
                        System.arraycopy(bytes, pos + offBitsSrc, dib, cbBmiSrc, cbBitsSrc)
                        drawEmbeddedDib(canvas, dib, 0, dib.size, min(dx, dx2), min(dy, dy2), abs(dx2 - dx), abs(dy2 - dy))
                    }
                }
                80 -> if (nSize >= 76) { // EMR_SETDIBITSTODEVICE
                    val (dx, dy) = mapPoint(s32(bytes, p + 16).toFloat(), s32(bytes, p + 20).toFloat())
                    val (dx2, dy2) = mapPoint(
                        (s32(bytes, p + 16) + s32(bytes, p + 32)).toFloat(),
                        (s32(bytes, p + 20) + s32(bytes, p + 36)).toFloat()
                    )
                    val offBmiSrc = s32(bytes, p + 40)
                    val cbBmiSrc = s32(bytes, p + 44)
                    val offBitsSrc = s32(bytes, p + 48)
                    val cbBitsSrc = s32(bytes, p + 52)
                    if (offBmiSrc >= 8 && cbBmiSrc >= 40 && offBitsSrc >= offBmiSrc &&
                        pos + offBitsSrc + cbBitsSrc <= pEnd
                    ) {
                        val dib = ByteArray(cbBmiSrc + cbBitsSrc)
                        System.arraycopy(bytes, pos + offBmiSrc, dib, 0, cbBmiSrc)
                        System.arraycopy(bytes, pos + offBitsSrc, dib, cbBmiSrc, cbBitsSrc)
                        drawEmbeddedDib(canvas, dib, 0, dib.size, min(dx, dx2), min(dy, dy2), abs(dx2 - dx), abs(dy2 - dy))
                    }
                }
                81 -> if (nSize >= 80) { // EMR_STRETCHDIBITS
                    val (dx, dy) = mapPoint(s32(bytes, p + 16).toFloat(), s32(bytes, p + 20).toFloat())
                    val (dx2, dy2) = mapPoint(
                        (s32(bytes, p + 16) + s32(bytes, p + 68)).toFloat(),
                        (s32(bytes, p + 20) + s32(bytes, p + 72)).toFloat()
                    )
                    val offBmiSrc = s32(bytes, p + 40)
                    val cbBmiSrc = s32(bytes, p + 44)
                    val offBitsSrc = s32(bytes, p + 48)
                    val cbBitsSrc = s32(bytes, p + 52)
                    if (offBmiSrc >= 8 && cbBmiSrc >= 40 && offBitsSrc >= offBmiSrc &&
                        pos + offBitsSrc + cbBitsSrc <= pEnd
                    ) {
                        val dib = ByteArray(cbBmiSrc + cbBitsSrc)
                        System.arraycopy(bytes, pos + offBmiSrc, dib, 0, cbBmiSrc)
                        System.arraycopy(bytes, pos + offBitsSrc, dib, cbBmiSrc, cbBitsSrc)
                        drawEmbeddedDib(canvas, dib, 0, dib.size, min(dx, dx2), min(dy, dy2), abs(dx2 - dx), abs(dy2 - dy))
                    }
                }
                83, 84 -> if (nSize >= 76) { // EMR_EXTTEXTOUTA / EMR_EXTTEXTOUTW
                    val useCur = (dc.textAlign and 0x01) != 0
                    val refX = if (useCur) dc.curX else s32(bytes, p + 28).toFloat()
                    val refY = if (useCur) dc.curY else s32(bytes, p + 32).toFloat()
                    val nChars = s32(bytes, p + 36)
                    val offString = s32(bytes, p + 40)
                    val options = s32(bytes, p + 44)
                    val offDx = s32(bytes, p + 64)
                    val (tx, ty) = mapPoint(refX, refY)
                    if (nChars > 0 && offString >= 8) {
                        val strStart = pos + offString
                        val byteLen = if (iType == 84) nChars * 2 else nChars
                        if (strStart + byteLen <= pEnd) {
                            val rawTxt = String(
                                bytes,
                                strStart,
                                byteLen,
                                if (iType == 84) Charsets.UTF_16LE else Charsets.ISO_8859_1
                            )
                            val txt = decodeSymbolString(rawTxt, dc.font)
                            val sx = logicalScaleX()
                            val isPdy = (options and 0x2000) != 0
                            val isGlyphIdx = (options and 0x10) != 0
                            val dxOffsets = when {
                                offDx < 8 || isGlyphIdx -> null
                                isPdy && pos + offDx + nChars * 8 <= pEnd ->
                                    FloatArray(nChars) { i -> s32(bytes, pos + offDx + i * 8) * sx }
                                !isPdy && pos + offDx + nChars * 4 <= pEnd ->
                                    FloatArray(nChars) { i -> s32(bytes, pos + offDx + i * 4) * sx }
                                else -> null
                            }
                            val advPx = drawGdiText(canvas, txt, tx, ty, dc, logicalScaleY(), dxOffsets)
                            if (useCur) dc.curX += advPx / sx
                        }
                    }
                }
                96, 97 -> if (nSize >= 40) { // EMR_POLYTEXTOUTA / EMR_POLYTEXTOUTW
                    val cStrings = s32(bytes, p + 28).coerceIn(0, 1024)
                    val isWide = iType == 97
                    val sx = logicalScaleX()
                    val sy = logicalScaleY()
                    for (idx in 0 until cStrings) {
                        val tOff = p + 32 + idx * 40
                        if (tOff + 40 > pEnd) break
                        val refX = s32(bytes, tOff).toFloat()
                        val refY = s32(bytes, tOff + 4).toFloat()
                        val nChars = s32(bytes, tOff + 8)
                        val offString = s32(bytes, tOff + 12)
                        val options = s32(bytes, tOff + 16)
                        val offDx = s32(bytes, tOff + 36)
                        if (nChars > 0 && offString >= 8) {
                            val strStart = pos + offString
                            val byteLen = if (isWide) nChars * 2 else nChars
                            if (strStart + byteLen <= pEnd) {
                                val rawTxt = String(bytes, strStart, byteLen, if (isWide) Charsets.UTF_16LE else Charsets.ISO_8859_1)
                                val txt = decodeSymbolString(rawTxt, dc.font)
                                val (tx, ty) = mapPoint(refX, refY)
                                val isPdy = (options and 0x2000) != 0
                                val isGlyphIdx = (options and 0x10) != 0
                                val dxOffsets = when {
                                    offDx < 8 || isGlyphIdx -> null
                                    isPdy && pos + offDx + nChars * 8 <= pEnd ->
                                        FloatArray(nChars) { i -> s32(bytes, pos + offDx + i * 8) * sx }
                                    !isPdy && pos + offDx + nChars * 4 <= pEnd ->
                                        FloatArray(nChars) { i -> s32(bytes, pos + offDx + i * 4) * sx }
                                    else -> null
                                }
                                drawGdiText(canvas, txt, tx, ty, dc, sy, dxOffsets)
                            }
                        }
                    }
                }
                108 -> if (nSize >= 36) { // EMR_SMALLTEXTOUT
                    val useCur = (dc.textAlign and 0x01) != 0
                    val refX = if (useCur) dc.curX else s32(bytes, p).toFloat()
                    val refY = if (useCur) dc.curY else s32(bytes, p + 4).toFloat()
                    val nChars = s32(bytes, p + 8)
                    val fuOptions = s32(bytes, p + 12)
                    val noRect = (fuOptions and 0x0100) != 0
                    val smallChars = (fuOptions and 0x0200) != 0
                    val strStart = p + (if (noRect) 28 else 44)
                    val byteLen = if (smallChars) nChars else nChars * 2
                    val (tx, ty) = mapPoint(refX, refY)
                    if (nChars > 0 && strStart + byteLen <= pEnd) {
                        val rawTxt = String(
                            bytes,
                            strStart,
                            byteLen,
                            if (smallChars) Charsets.ISO_8859_1 else Charsets.UTF_16LE
                        )
                        val advPx = drawGdiText(canvas, decodeSymbolString(rawTxt, dc.font), tx, ty, dc, logicalScaleY(), null)
                        if (useCur) dc.curX += advPx / logicalScaleX()
                    }
                }
            }
            pos += nSize
        }

        return bmp
    }

    private fun readXformMatrix(bytes: ByteArray, pos: Int): Matrix {
        val m11 = java.lang.Float.intBitsToFloat(s32(bytes, pos))
        val m12 = java.lang.Float.intBitsToFloat(s32(bytes, pos + 4))
        val m21 = java.lang.Float.intBitsToFloat(s32(bytes, pos + 8))
        val m22 = java.lang.Float.intBitsToFloat(s32(bytes, pos + 12))
        val dx = java.lang.Float.intBitsToFloat(s32(bytes, pos + 16))
        val dy = java.lang.Float.intBitsToFloat(s32(bytes, pos + 20))
        return Matrix().apply {
            setValues(floatArrayOf(m11, m21, dx, m12, m22, dy, 0f, 0f, 1f))
        }
    }

    internal fun decodeSymbolString(raw: String, faceName: String, charSet: Int): String {
        val face = faceName.lowercase(java.util.Locale.US)
        val isSymbol = "symbol" in face || "euclid symbol" in face || (charSet == 2 && ("mt extra" !in face && "wingdings" !in face && "webdings" !in face))
        val isMtExtra = "mt extra" in face || "euclid extra" in face
        val isWingdings = "wingdings" in face || "webdings" in face
        if (!isSymbol && !isMtExtra && !isWingdings) {
            if (raw.none { it.code in 0x80..0x9F }) return raw
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                sb.append(CP1252_C1_MAP[ch.code] ?: ch)
            }
            return sb.toString()
        }
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val code = ch.code and 0xFF
            val mapped = when {
                isSymbol -> SYMBOL_MAP[code] ?: ch
                isMtExtra -> MT_EXTRA_MAP[code] ?: ch
                isWingdings -> WINGDINGS_MAP[code] ?: ch
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    private fun decodeSymbolString(raw: String, font: GdiObject.FontObj): String =
        decodeSymbolString(raw, font.faceName, font.charSet)

    private fun drawGdiText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        dc: DcState,
        pxScale: Float,
        dxOffsets: FloatArray? = null
    ): Float {
        if (text.isEmpty() || (text.isBlank() && dxOffsets == null)) return 0f
        val isBold = dc.font.weight >= 700
        val style = when {
            isBold && dc.font.italic -> Typeface.BOLD_ITALIC
            isBold -> Typeface.BOLD
            dc.font.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val face = dc.font.faceName.lowercase(java.util.Locale.US)
        val isSymbolOrMath = dc.font.charSet == 2 || "symbol" in face || "mt extra" in face ||
            "cambria" in face || "math" in face || text.any { it.code > 0x2000 }
        val providedTypeface = typefaceProvider?.invoke(dc.font.faceName, isBold, dc.font.italic, isSymbolOrMath)
        val fam = when {
            "serif" in face && "sans" !in face -> Typeface.SERIF
            "times" in face || "georgia" in face || "cambria" in face -> Typeface.SERIF
            "courier" in face || "mono" in face -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        val heightFactor = if (dc.font.isEmHeight) 1.04f else 0.90f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dc.textColor
            textSize = (dc.font.height * pxScale * heightFactor).coerceAtLeast(5f)
            typeface = providedTypeface ?: Typeface.create(fam, style)
            isUnderlineText = dc.font.underline
            isStrikeThruText = dc.font.strikeOut
        }
        val hasValidDx = dxOffsets != null && dxOffsets.size == text.length && text.length > 1 &&
            dxOffsets.all { it.isFinite() && it >= -paint.textSize * 2f && it <= paint.textSize * 6f }
        paint.textAlign = if (hasValidDx) Paint.Align.LEFT else when (dc.textAlign and 0x06) {
            0x06 -> Paint.Align.CENTER
            0x02 -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        val baselineY = when (dc.textAlign and 0x18) {
            0x18 -> y // TA_BASELINE
            0x08 -> y - paint.descent() // TA_BOTTOM
            else -> y - paint.ascent() // TA_TOP
        }
        return if (hasValidDx && dxOffsets != null) {
            val totalDx = dxOffsets.sum()
            var curX = when (dc.textAlign and 0x06) {
                0x06 -> x - totalDx * 0.5f
                0x02 -> x - totalDx
                else -> x
            }
            for (i in text.indices) {
                val chStr = text[i].toString()
                if (!chStr.isBlank()) {
                    canvas.drawText(chStr, curX, baselineY, paint)
                }
                curX += dxOffsets[i]
            }
            totalDx
        } else {
            canvas.drawText(text, x, baselineY, paint)
            paint.measureText(text)
        }
    }

    private fun drawEmbeddedDib(
        canvas: Canvas,
        stream: ByteArray,
        start: Int,
        end: Int,
        dstX: Float,
        dstY: Float,
        dstW: Float,
        dstH: Float
    ) {
        val dibSize = end - start
        if (dibSize < 40) return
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
        val pixelOffset = (14 + biSize + paletteBytes).coerceIn(54, totalSize)
        val bmpBytes = ByteArray(totalSize)
        val buf = ByteBuffer.wrap(bmpBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('B'.code.toByte())
        buf.put('M'.code.toByte())
        buf.putInt(totalSize)
        buf.putShort(0)
        buf.putShort(0)
        buf.putInt(pixelOffset)
        System.arraycopy(stream, start, bmpBytes, 14, dibSize)

        val decoded = runCatching { BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size) }.getOrNull() ?: return
        try {
            val l = min(dstX, dstX + dstW)
            val t = min(dstY, dstY + dstH)
            val r = max(dstX, dstX + dstW)
            val b = max(dstY, dstY + dstH)
            val dst = RectF(l, t, r.coerceAtLeast(l + 1f), b.coerceAtLeast(t + 1f))
            canvas.drawBitmap(decoded, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } finally {
            decoded.recycle()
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

    private val CP1252_C1_MAP: Map<Int, Char> = hashMapOf(
        0x80 to '€', 0x82 to '‚', 0x83 to 'ƒ', 0x84 to '„', 0x85 to '…',
        0x86 to '†', 0x87 to '‡', 0x88 to 'ˆ', 0x89 to '‰', 0x8A to 'Š',
        0x8B to '‹', 0x8C to 'Œ', 0x8E to 'Ž',
        0x91 to '‘', 0x92 to '’', 0x93 to '“', 0x94 to '”', 0x95 to '•',
        0x96 to '–', 0x97 to '—', 0x98 to '˜', 0x99 to '™', 0x9A to 'š',
        0x9B to '›', 0x9C to 'œ', 0x9E to 'ž', 0x9F to 'Ÿ'
    )

    private val SYMBOL_MAP: Map<Int, Char> = hashMapOf(
        0x22 to '∀', 0x24 to '∃', 0x27 to '∋', 0x2A to '∗', 0x2D to '−',
        0x40 to '≅', 0x41 to 'Α', 0x42 to 'Β', 0x43 to 'Χ', 0x44 to 'Δ',
        0x45 to 'Ε', 0x46 to 'Φ', 0x47 to 'Γ', 0x48 to 'Η', 0x49 to 'Ι',
        0x4A to 'ϑ', 0x4B to 'Κ', 0x4C to 'Λ', 0x4D to 'Μ', 0x4E to 'Ν',
        0x4F to 'Ο', 0x50 to 'Π', 0x51 to 'Θ', 0x52 to 'Ρ', 0x53 to 'Σ',
        0x54 to 'Τ', 0x55 to 'Υ', 0x56 to 'ς', 0x57 to 'Ω', 0x58 to 'Ξ',
        0x59 to 'Ψ', 0x5A to 'Ζ', 0x5C to '∴', 0x5E to '⊥', 0x60 to '‾',
        0x61 to 'α', 0x62 to 'β', 0x63 to 'χ', 0x64 to 'δ', 0x65 to 'ε',
        0x66 to 'φ', 0x67 to 'γ', 0x68 to 'η', 0x69 to 'ι', 0x6A to 'ϕ',
        0x6B to 'κ', 0x6C to 'λ', 0x6D to 'μ', 0x6E to 'ν', 0x6F to 'ο',
        0x70 to 'π', 0x71 to 'θ', 0x72 to 'ρ', 0x73 to 'σ', 0x74 to 'τ',
        0x75 to 'υ', 0x76 to 'ϖ', 0x77 to 'ω', 0x78 to 'ξ', 0x79 to 'ψ',
        0x7A to 'ζ', 0x7E to '∼',
        0xA1 to 'ϒ', 0xA2 to '′', 0xA3 to '≤', 0xA4 to '⁄', 0xA5 to '∞',
        0xA6 to 'ƒ', 0xA7 to '♣', 0xA8 to '♦', 0xA9 to '♥', 0xAA to '♠',
        0xAB to '↔', 0xAC to '←', 0xAD to '↑', 0xAE to '→', 0xAF to '↓',
        0xB0 to '°', 0xB1 to '±', 0xB2 to '″', 0xB3 to '≥', 0xB4 to '×',
        0xB5 to '∝', 0xB6 to '∂', 0xB7 to '•', 0xB8 to '÷', 0xB9 to '≠',
        0xBA to '≡', 0xBB to '≈', 0xBC to '…', 0xBD to '│', 0xBE to '─',
        0xBF to '↵', 0xC0 to 'ℵ', 0xC1 to 'ℑ', 0xC2 to 'ℜ', 0xC3 to '℘',
        0xC4 to '⊗', 0xC5 to '⊕', 0xC6 to '∅', 0xC7 to '∩', 0xC8 to '∪',
        0xC9 to '⊃', 0xCA to '⊇', 0xCB to '⊄', 0xCC to '⊂', 0xCD to '⊆',
        0xCE to '∈', 0xCF to '∉', 0xD0 to '∠', 0xD1 to '∇', 0xD5 to '∏',
        0xD6 to '√', 0xD7 to '⋅', 0xD8 to '¬', 0xD9 to '∧', 0xDA to '∨',
        0xDB to '⇔', 0xDC to '⇐', 0xDD to '⇑', 0xDE to '⇒', 0xDF to '⇓',
        0xE0 to '◊', 0xE1 to '⟨', 0xE5 to '∑',
        0xE6 to '⎛', 0xE7 to '⎜', 0xE8 to '⎝',
        0xE9 to '⎡', 0xEA to '⎢', 0xEB to '⎣',
        0xEC to '⎧', 0xED to '⎨', 0xEE to '⎩', 0xEF to '⎪',
        0xF1 to '⟩', 0xF2 to '∫', 0xF3 to '⌠', 0xF4 to '⎮', 0xF5 to '⌡',
        0xF6 to '⎞', 0xF7 to '⎟', 0xF8 to '⎠',
        0xF9 to '⎤', 0xFA to '⎥', 0xFB to '⎦',
        0xFC to '⎫', 0xFD to '⎬', 0xFE to '⎭'
    )

    private val MT_EXTRA_MAP: Map<Int, Char> = hashMapOf(
        0x21 to '\u2002', 0x22 to '\u2004', 0x23 to '\u2009', 0x24 to '\u200A',
        0x26 to '\u2038', 0x27 to '\u2032', 0x28 to '\u2033', 0x29 to '\u2034',
        0x2C to '⟨', 0x2F to '⟩', 0x3C to '⟨', 0x3E to '⟩',
        0x4B to '⋯', 0x4C to '⋮', 0x4D to '⋱', 0x4E to '⋰',
        0x61 to '⌒', 0x62 to '⌢', 0x63 to '⌣', 0x66 to '≻',
        0x68 to 'ℏ', 0x6A to 'ℓ', 0x6B to '∘', 0x6C to '⋯',
        0x6D to '⋮', 0x6E to '⋱', 0x6F to '⋰', 0x70 to '≺',
        0x72 to '→', 0x73 to '←', 0x74 to '↔'
    )

    private val WINGDINGS_MAP: Map<Int, Char> = hashMapOf(
        0x27 to '✂', 0x2B to '✉', 0x2C to '✍', 0x31 to '❐', 0x32 to '❑',
        0x6C to '●', 0x6D to '○', 0x6E to '■', 0x6F to '□',
        0x70 to '▪', 0x71 to '❑', 0x72 to '❒', 0x73 to '◆', 0x74 to '◇',
        0x75 to '❖', 0x76 to '✦', 0x77 to '◈',
        0xD8 to '➢', 0xE0 to '➡', 0xE8 to '➔', 0xFC to '✔', 0xFB to '✘',
        0xFD to '☑', 0xFE to '☒'
    )
}

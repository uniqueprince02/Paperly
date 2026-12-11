package com.example.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.MetricAffectingSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TabStopSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.example.model.PptxSlide
import com.example.model.SlideBulletKind
import com.example.model.SlideFill
import com.example.model.SlideParagraph
import com.example.model.SlidePathCmd
import com.example.model.SlideShapeKind
import com.example.model.SlideStroke
import com.example.model.SlideTextAlign
import com.example.model.SlideTextBody
import com.example.model.SlideVerticalAlign
import com.example.model.SlideVisualElement
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders a [PptxSlide] onto an Android [Bitmap] or vector [Canvas] (e.g., [android.graphics.pdf.PdfDocument])
 * preserving exact slide aspect ratio, master/layout chrome, backgrounds, gradients, vector/ink shapes,
 * embedded images + crops, tables, and rich text spans (bullets, numbered lists, highlight, strike, sub/sup).
 */
object SlideBitmapRenderer {

    fun targetHeightForWidth(slide: PptxSlide, width: Int): Int {
        val ratio = if (slide.slideWidthPt > 1f && slide.slideHeightPt > 1f) {
            slide.slideHeightPt / slide.slideWidthPt
        } else {
            9f / 16f
        }
        return (width * ratio).roundToInt().coerceAtLeast(120)
    }

    fun render(slide: PptxSlide, width: Int = 1280, height: Int = 0): Bitmap {
        val outW = width.coerceAtLeast(120)
        val outH = if (height > 0) height else targetHeightForWidth(slide, outW)
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawSlideToCanvas(slide = slide, canvas = canvas, outW = outW.toFloat(), outH = outH.toFloat())
        return bmp
    }

    fun drawSlideToCanvas(
        slide: PptxSlide,
        canvas: Canvas,
        outW: Float,
        outH: Float,
        hiddenElementIds: Set<String> = emptySet()
    ) {
        val slideW = slide.slideWidthPt.takeIf { it > 1f } ?: 720f
        val slideH = slide.slideHeightPt.takeIf { it > 1f } ?: 540f
        val scaleX = outW / slideW
        val scaleY = outH / slideH
        val scale = min(scaleX, scaleY)

        // 1. Background
        val bg = slide.background
        if (bg != null) {
            drawFillInRect(canvas, bg, RectF(0f, 0f, outW, outH), null)
        } else {
            canvas.drawColor(Color.WHITE)
        }

        // 2. Render master/layout elements underneath (non-editable chrome)
        if (slide.showMasterShapes && slide.masterElements.isNotEmpty()) {
            renderElementList(canvas, slide.masterElements, outW, outH, scale, emptySet())
        }

        // 3. Fall back to plain summary text if neither master nor slide elements exist
        if (slide.elements.isEmpty() && slide.masterElements.isEmpty()) {
            if (slide.title.isNotBlank() || slide.bodyLines.isNotEmpty()) {
                drawFallbackPlainSlide(canvas, slide, outW.roundToInt(), outH.roundToInt(), scale)
            }
            return
        }

        // 4. Render slide elements in z-order
        renderElementList(canvas, slide.elements, outW, outH, scale, hiddenElementIds)
    }

    private fun renderElementList(
        canvas: Canvas,
        elements: List<SlideVisualElement>,
        outW: Float,
        outH: Float,
        scale: Float,
        hiddenElementIds: Set<String>
    ) {
        for (el in elements) {
            if (el.id in hiddenElementIds || el.opacity <= 0.005f) continue
            val left = el.xFrac * outW
            val top = el.yFrac * outH
            val right = left + el.wFrac * outW
            val bottom = top + el.hFrac * outH
            val rect = RectF(
                min(left, right),
                min(top, bottom),
                max(left, right),
                max(top, bottom)
            )
            if (rect.width() < 0.5f && rect.height() < 0.5f) continue

            val layerCount = if (el.opacity < 0.995f) {
                val alphaInt = (el.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
                canvas.saveLayerAlpha(0f, 0f, outW, outH, alphaInt)
            } else -1

            when (el) {
                is SlideVisualElement.PictureElement -> drawPicture(canvas, el, rect, scale)
                is SlideVisualElement.ShapeElement -> drawShape(canvas, el, rect, left, top, right, bottom, scale)
                is SlideVisualElement.TableElement -> drawTable(canvas, el, rect, scale)
            }

            if (layerCount >= 0) {
                canvas.restoreToCount(layerCount)
            }
        }
    }

    private fun drawPicture(
        canvas: Canvas,
        el: SlideVisualElement.PictureElement,
        rect: RectF,
        scale: Float
    ) {
        val decoded = decodeSampledBitmap(
            el.imageBytes,
            rect.width().roundToInt().coerceAtLeast(64),
            rect.height().roundToInt().coerceAtLeast(64)
        )
        canvas.save()
        val cx = rect.centerX()
        val cy = rect.centerY()
        if (el.rotationDeg != 0f) canvas.rotate(el.rotationDeg, cx, cy)
        if (el.flipH || el.flipV) {
            canvas.scale(if (el.flipH) -1f else 1f, if (el.flipV) -1f else 1f, cx, cy)
        }
        if (decoded != null) {
            val bitmapToDraw = if (el.transparentColorArgb != null) {
                applyChromaKey(decoded, el.transparentColorArgb).also { processed ->
                    if (processed !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            try {
                val srcL = (el.cropLeftFrac.coerceIn(0f, 0.9f) * bitmapToDraw.width).roundToInt()
                val srcT = (el.cropTopFrac.coerceIn(0f, 0.9f) * bitmapToDraw.height).roundToInt()
                val srcR = ((1f - el.cropRightFrac.coerceIn(0f, 0.9f)) * bitmapToDraw.width).roundToInt()
                    .coerceAtLeast(srcL + 1)
                val srcB = ((1f - el.cropBottomFrac.coerceIn(0f, 0.9f)) * bitmapToDraw.height).roundToInt()
                    .coerceAtLeast(srcT + 1)
                val srcRect = Rect(srcL, srcT, srcR, srcB)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bitmapToDraw, srcRect, rect, paint)
            } finally {
                bitmapToDraw.recycle()
            }
        }
        el.stroke?.let { st ->
            canvas.drawRect(rect, buildStrokePaint(st, scale))
        }
        canvas.restore()
    }

    internal fun applyChromaKey(src: Bitmap, transparentColorArgb: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val tr = Color.red(transparentColorArgb)
        val tg = Color.green(transparentColorArgb)
        val tb = Color.blue(transparentColorArgb)
        val out = if (src.config == Bitmap.Config.ARGB_8888 && src.isMutable) {
            src
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true) ?: return src
        }
        val pixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)
        var changed = false
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a == 0) continue
            val dist = abs(Color.red(px) - tr) + abs(Color.green(px) - tg) + abs(Color.blue(px) - tb)
            if (dist <= 42) {
                pixels[i] = 0x00000000
                changed = true
            } else if (dist <= 78) {
                val factor = (dist - 42) / 36f
                val newA = (a * factor).roundToInt().coerceIn(0, a)
                pixels[i] = Color.argb(newA, Color.red(px), Color.green(px), Color.blue(px))
                changed = true
            }
        }
        if (changed) {
            out.setPixels(pixels, 0, w, 0, 0, w, h)
        }
        return out
    }

    private fun drawShape(
        canvas: Canvas,
        el: SlideVisualElement.ShapeElement,
        rect: RectF,
        rawLeft: Float,
        rawTop: Float,
        rawRight: Float,
        rawBottom: Float,
        scale: Float
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()

        // Geometry pass (with flip + rotation)
        if (el.fill != null || el.stroke != null) {
            canvas.save()
            if (el.rotationDeg != 0f) canvas.rotate(el.rotationDeg, cx, cy)
            if (el.flipH || el.flipV) {
                canvas.scale(if (el.flipH) -1f else 1f, if (el.flipV) -1f else 1f, cx, cy)
            }

            if (el.kind == SlideShapeKind.LINE) {
                el.stroke?.let { st ->
                    val paint = buildStrokePaint(st, scale)
                    canvas.drawLine(rawLeft, rawTop, rawRight, rawBottom, paint)
                }
            } else {
                val path = buildShapePath(el, rect)
                el.fill?.let { fill ->
                    drawFillInRect(canvas, fill, rect, path)
                }
                el.stroke?.let { st ->
                    canvas.drawPath(path, buildStrokePaint(st, scale))
                }
            }
            canvas.restore()
        }

        // Text pass (rotation only; text itself is never mirrored by flipH/flipV)
        val textBody = el.textBody
        if (textBody != null && textBody.paragraphs.isNotEmpty() && el.kind != SlideShapeKind.LINE) {
            canvas.save()
            if (el.rotationDeg != 0f) canvas.rotate(el.rotationDeg, cx, cy)
            drawTextBody(canvas, textBody, rect, scale)
            canvas.restore()
        }
    }

    private fun buildShapePath(el: SlideVisualElement.ShapeElement, rect: RectF): Path {
        val path = Path()
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val w = rect.width()
        val h = rect.height()
        val cx = rect.centerX()
        val cy = rect.centerY()

        when (el.kind) {
            SlideShapeKind.RECTANGLE, SlideShapeKind.FLOWCHART_PROCESS -> path.addRect(rect, Path.Direction.CW)
            SlideShapeKind.ROUND_RECT -> {
                val rad = min(w, h) * el.roundRadiusFrac.coerceIn(0f, 0.5f)
                path.addRoundRect(rect, rad, rad, Path.Direction.CW)
            }
            SlideShapeKind.FLOWCHART_TERMINATOR -> {
                val rad = min(w, h) * 0.48f
                path.addRoundRect(rect, rad, rad, Path.Direction.CW)
            }
            SlideShapeKind.ELLIPSE -> path.addOval(rect, Path.Direction.CW)
            SlideShapeKind.TRIANGLE -> {
                path.moveTo(cx, t); path.lineTo(r, b); path.lineTo(l, b); path.close()
            }
            SlideShapeKind.RIGHT_TRIANGLE -> {
                path.moveTo(l, t); path.lineTo(r, b); path.lineTo(l, b); path.close()
            }
            SlideShapeKind.DIAMOND, SlideShapeKind.FLOWCHART_DECISION -> {
                path.moveTo(cx, t); path.lineTo(r, cy); path.lineTo(cx, b); path.lineTo(l, cy); path.close()
            }
            SlideShapeKind.PARALLELOGRAM -> {
                val skew = w * 0.18f
                path.moveTo(l + skew, t); path.lineTo(r, t); path.lineTo(r - skew, b); path.lineTo(l, b); path.close()
            }
            SlideShapeKind.TRAPEZOID -> {
                val inset = w * 0.18f
                path.moveTo(l + inset, t); path.lineTo(r - inset, t); path.lineTo(r, b); path.lineTo(l, b); path.close()
            }
            SlideShapeKind.ARROW_RIGHT -> {
                val headW = (w * 0.34f).coerceAtMost(h * 0.85f)
                val bodyTop = t + h * 0.25f
                val bodyBot = b - h * 0.25f
                path.moveTo(l, bodyTop); path.lineTo(r - headW, bodyTop); path.lineTo(r - headW, t)
                path.lineTo(r, cy); path.lineTo(r - headW, b); path.lineTo(r - headW, bodyBot)
                path.lineTo(l, bodyBot); path.close()
            }
            SlideShapeKind.ARROW_LEFT -> {
                val headW = (w * 0.34f).coerceAtMost(h * 0.85f)
                val bodyTop = t + h * 0.25f
                val bodyBot = b - h * 0.25f
                path.moveTo(l, cy); path.lineTo(l + headW, t); path.lineTo(l + headW, bodyTop)
                path.lineTo(r, bodyTop); path.lineTo(r, bodyBot); path.lineTo(l + headW, bodyBot)
                path.lineTo(l + headW, b); path.close()
            }
            SlideShapeKind.ARROW_UP -> {
                val headH = (h * 0.34f).coerceAtMost(w * 0.85f)
                val bodyL = l + w * 0.25f
                val bodyR = r - w * 0.25f
                path.moveTo(cx, t); path.lineTo(r, t + headH); path.lineTo(bodyR, t + headH)
                path.lineTo(bodyR, b); path.lineTo(bodyL, b); path.lineTo(bodyL, t + headH)
                path.lineTo(l, t + headH); path.close()
            }
            SlideShapeKind.ARROW_DOWN -> {
                val headH = (h * 0.34f).coerceAtMost(w * 0.85f)
                val bodyL = l + w * 0.25f
                val bodyR = r - w * 0.25f
                path.moveTo(bodyL, t); path.lineTo(bodyR, t); path.lineTo(bodyR, b - headH)
                path.lineTo(r, b - headH); path.lineTo(cx, b); path.lineTo(l, b - headH)
                path.lineTo(bodyL, b - headH); path.close()
            }
            SlideShapeKind.DOUBLE_ARROW_H -> {
                val headW = (w * 0.24f).coerceAtMost(h * 0.7f)
                val bodyTop = t + h * 0.28f
                val bodyBot = b - h * 0.28f
                path.moveTo(l, cy); path.lineTo(l + headW, t); path.lineTo(l + headW, bodyTop)
                path.lineTo(r - headW, bodyTop); path.lineTo(r - headW, t); path.lineTo(r, cy)
                path.lineTo(r - headW, b); path.lineTo(r - headW, bodyBot); path.lineTo(l + headW, bodyBot)
                path.lineTo(l + headW, b); path.close()
            }
            SlideShapeKind.PENTAGON -> addRegularPolygon(path, cx, cy, w / 2f, h / 2f, 5, -90f)
            SlideShapeKind.HEXAGON -> addRegularPolygon(path, cx, cy, w / 2f, h / 2f, 6, 0f)
            SlideShapeKind.STAR -> addStarPolygon(path, cx, cy, w / 2f, h / 2f, 5)
            SlideShapeKind.STAR_8 -> addStarPolygon(path, cx, cy, w / 2f, h / 2f, 8)
            SlideShapeKind.CLOUD -> {
                path.addOval(l + w * 0.12f, t + h * 0.25f, l + w * 0.56f, t + h * 0.75f, Path.Direction.CW)
                path.addOval(l + w * 0.32f, t + h * 0.12f, l + w * 0.74f, t + h * 0.65f, Path.Direction.CW)
                path.addOval(l + w * 0.52f, t + h * 0.28f, r - w * 0.04f, b - h * 0.16f, Path.Direction.CW)
                path.addRoundRect(RectF(l + w * 0.06f, t + h * 0.42f, r - w * 0.06f, b - h * 0.08f), h * 0.22f, h * 0.22f, Path.Direction.CW)
            }
            SlideShapeKind.CALLOUT_RECT -> {
                val boxBot = b - h * 0.22f
                val rad = min(w, boxBot - t) * 0.1f
                path.addRoundRect(RectF(l, t, r, boxBot), rad, rad, Path.Direction.CW)
                path.moveTo(l + w * 0.26f, boxBot)
                path.lineTo(l + w * 0.14f, b)
                path.lineTo(l + w * 0.42f, boxBot)
                path.close()
            }
            SlideShapeKind.CALLOUT_OVAL -> {
                val boxBot = b - h * 0.22f
                path.addOval(RectF(l, t, r, boxBot), Path.Direction.CW)
                path.moveTo(l + w * 0.30f, boxBot - h * 0.05f)
                path.lineTo(l + w * 0.15f, b)
                path.lineTo(l + w * 0.44f, boxBot - h * 0.02f)
                path.close()
            }
            SlideShapeKind.BRACE_LEFT -> {
                path.moveTo(r, t)
                path.quadTo(cx, t, cx, t + h * 0.2f)
                path.lineTo(cx, cy - h * 0.06f)
                path.lineTo(l, cy)
                path.lineTo(cx, cy + h * 0.06f)
                path.lineTo(cx, b - h * 0.2f)
                path.quadTo(cx, b, r, b)
            }
            SlideShapeKind.BRACE_RIGHT -> {
                path.moveTo(l, t)
                path.quadTo(cx, t, cx, t + h * 0.2f)
                path.lineTo(cx, cy - h * 0.06f)
                path.lineTo(r, cy)
                path.lineTo(cx, cy + h * 0.06f)
                path.lineTo(cx, b - h * 0.2f)
                path.quadTo(cx, b, l, b)
            }
            SlideShapeKind.LINE -> {
                path.moveTo(l, t); path.lineTo(r, b)
            }
            SlideShapeKind.CUSTOM_PATH -> {
                if (el.customPaths.isEmpty()) {
                    path.addRect(rect, Path.Direction.CW)
                } else {
                    for (sub in el.customPaths) {
                        for (cmd in sub) {
                            when (cmd) {
                                is SlidePathCmd.MoveTo -> path.moveTo(l + cmd.xNorm * w, t + cmd.yNorm * h)
                                is SlidePathCmd.LineTo -> path.lineTo(l + cmd.xNorm * w, t + cmd.yNorm * h)
                                is SlidePathCmd.QuadTo -> path.quadTo(
                                    l + cmd.cxNorm * w, t + cmd.cyNorm * h,
                                    l + cmd.xNorm * w, t + cmd.yNorm * h
                                )
                                is SlidePathCmd.CubicTo -> path.cubicTo(
                                    l + cmd.c1xNorm * w, t + cmd.c1yNorm * h,
                                    l + cmd.c2xNorm * w, t + cmd.c2yNorm * h,
                                    l + cmd.xNorm * w, t + cmd.yNorm * h
                                )
                                SlidePathCmd.Close -> path.close()
                            }
                        }
                    }
                }
            }
        }
        return path
    }

    private fun addRegularPolygon(
        path: Path,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        sides: Int,
        startDeg: Float
    ) {
        for (i in 0 until sides) {
            val rad = Math.toRadians((startDeg + i * (360f / sides)).toDouble())
            val x = cx + (rx * cos(rad)).toFloat()
            val y = cy + (ry * sin(rad)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun addStarPolygon(path: Path, cx: Float, cy: Float, rx: Float, ry: Float, points: Int) {
        val total = points * 2
        for (i in 0 until total) {
            val factor = if (i % 2 == 0) 1f else 0.42f
            val rad = Math.toRadians((-90f + i * (360f / total)).toDouble())
            val x = cx + (rx * factor * cos(rad)).toFloat()
            val y = cy + (ry * factor * sin(rad)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun drawFillInRect(canvas: Canvas, fill: SlideFill, rect: RectF, path: Path?) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        when (fill) {
            is SlideFill.Solid -> {
                paint.color = fill.colorArgb
                if (path != null) canvas.drawPath(path, paint) else canvas.drawRect(rect, paint)
            }
            is SlideFill.LinearGradient -> {
                if (fill.colors.isEmpty()) return
                if (fill.colors.size == 1) {
                    paint.color = fill.colors.first()
                } else {
                    val rad = Math.toRadians(fill.angleDeg.toDouble())
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val halfW = rect.width() / 2f
                    val halfH = rect.height() / 2f
                    val x0 = rect.centerX() - dx * halfW
                    val y0 = rect.centerY() - dy * halfH
                    val x1 = rect.centerX() + dx * halfW
                    val y1 = rect.centerY() + dy * halfH
                    val posArray = if (fill.stops.size == fill.colors.size) {
                        fill.stops.toFloatArray()
                    } else null
                    paint.shader = LinearGradient(
                        x0, y0, x1, y1,
                        fill.colors.toIntArray(),
                        posArray,
                        Shader.TileMode.CLAMP
                    )
                }
                if (path != null) canvas.drawPath(path, paint) else canvas.drawRect(rect, paint)
            }
            is SlideFill.ImageFill -> {
                val bmp = decodeSampledBitmap(
                    fill.imageBytes,
                    rect.width().roundToInt().coerceAtLeast(64),
                    rect.height().roundToInt().coerceAtLeast(64)
                ) ?: return
                try {
                    canvas.save()
                    if (path != null) canvas.clipPath(path) else canvas.clipRect(rect)
                    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(bmp, null, rect, imgPaint)
                    canvas.restore()
                } finally {
                    bmp.recycle()
                }
            }
        }
    }

    private fun buildStrokePaint(stroke: SlideStroke, scale: Float): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = stroke.colorArgb
            strokeWidth = (stroke.widthPt * scale).coerceAtLeast(1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (stroke.dashed) {
                val dash = (strokeWidth * 3.5f).coerceAtLeast(6f)
                pathEffect = DashPathEffect(floatArrayOf(dash, dash * 0.7f), 0f)
            }
        }
    }

    private data class BuiltParagraphLayout(
        val paragraph: SlideParagraph,
        val layout: StaticLayout,
        val strokeLayout: StaticLayout?,
        val leftIndentPx: Float,
        val spaceBeforePx: Float,
        val spaceAfterPx: Float
    )

    private fun drawTextBody(canvas: Canvas, body: SlideTextBody, rect: RectF, scale: Float) {
        val padL = body.marginLeftPt * scale
        val padT = body.marginTopPt * scale
        val padR = body.marginRightPt * scale
        val padB = body.marginBottomPt * scale
        val contentLeft = rect.left + padL
        val contentTop = rect.top + padT
        val contentW = (rect.width() - padL - padR).coerceAtLeast(24f)
        val contentH = (rect.height() - padT - padB).coerceAtLeast(12f)

        val basePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f * scale
        }

        val builtLayouts = ArrayList<BuiltParagraphLayout>(body.paragraphs.size)
        var totalHeight = 0f
        var numberedSeq = 0

        for (p in body.paragraphs) {
            val ssb = SpannableStringBuilder()
            val hasVisibleText = p.runs.any { it.text.isNotEmpty() }

            val resolvedPrefix: String? = when {
                !hasVisibleText -> null
                p.bulletKind == SlideBulletKind.NUMBERED -> {
                    numberedSeq = if (numberedSeq == 0) p.bulletNumberStart.coerceAtLeast(1) else numberedSeq + 1
                    "$numberedSeq.  "
                }
                p.bulletKind == SlideBulletKind.BULLET || p.bullet != null -> {
                    numberedSeq = 0
                    "${p.bullet ?: "•"}  "
                }
                else -> {
                    numberedSeq = 0
                    null
                }
            }

            val hasAnyStroke = p.runs.any { it.textOutlineColorArgb != null && it.textOutlineWidthPt > 0f }
            val strokeSsb = if (hasAnyStroke) SpannableStringBuilder() else null

            if (resolvedPrefix != null) {
                val start = ssb.length
                ssb.append(resolvedPrefix)
                val firstRun = p.runs.firstOrNull()
                val bulletSizePx = ((firstRun?.fontSizePt ?: 18f) * scale).coerceAtLeast(6f).roundToInt()
                val bulletColor = p.bulletColorArgb ?: firstRun?.colorArgb ?: Color.DKGRAY
                ssb.setSpan(AbsoluteSizeSpan(bulletSizePx, false), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                ssb.setSpan(ForegroundColorSpan(bulletColor), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (strokeSsb != null) {
                    val sStart = strokeSsb.length
                    strokeSsb.append(resolvedPrefix)
                    strokeSsb.setSpan(AbsoluteSizeSpan(bulletSizePx, false), sStart, strokeSsb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    strokeSsb.setSpan(ForegroundColorSpan(Color.TRANSPARENT), sStart, strokeSsb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }

            for (run in p.runs) {
                if (run.text.isEmpty()) continue
                val start = ssb.length
                ssb.append(run.text)
                val end = ssb.length
                val sizePx = (run.fontSizePt * scale).coerceAtLeast(6f).roundToInt()
                ssb.setSpan(AbsoluteSizeSpan(sizePx, false), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                ssb.setSpan(ForegroundColorSpan(run.colorArgb), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (run.highlightColorArgb != null) {
                    ssb.setSpan(BackgroundColorSpan(run.highlightColorArgb), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                val resolvedTf = SlideFontRegistry.resolveTypeface(run.fontFamily, run.bold, run.italic)
                ssb.setSpan(CustomTypefaceSpan(resolvedTf), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (run.underline) {
                    ssb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (run.strikethrough) {
                    ssb.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (run.baselineOffset > 0) {
                    ssb.setSpan(SuperscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (run.baselineOffset < 0) {
                    ssb.setSpan(SubscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val hasRunStroke = run.textOutlineColorArgb != null && run.textOutlineWidthPt > 0f
                if (run.shadow && !hasRunStroke) {
                    val shColor = run.shadowColorArgb ?: Color.argb(150, 0, 0, 0)
                    val shRadius = (run.shadowRadiusPt.coerceIn(0.6f, 10f) * scale).coerceAtLeast(1.2f)
                    val shOffset = (shRadius * 0.7f).coerceAtLeast(1f)
                    ssb.setSpan(TextShadowSpan(shRadius, shOffset, shOffset, shColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                if (strokeSsb != null) {
                    val sStart = strokeSsb.length
                    strokeSsb.append(run.text)
                    val sEnd = strokeSsb.length
                    strokeSsb.setSpan(AbsoluteSizeSpan(sizePx, false), sStart, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    strokeSsb.setSpan(CustomTypefaceSpan(resolvedTf), sStart, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (run.baselineOffset > 0) {
                        strokeSsb.setSpan(SuperscriptSpan(), sStart, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    } else if (run.baselineOffset < 0) {
                        strokeSsb.setSpan(SubscriptSpan(), sStart, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (hasRunStroke) {
                        val strokePx = (run.textOutlineWidthPt * scale * 2.1f).coerceAtLeast(1.5f)
                        strokeSsb.setSpan(
                            TextStrokeSpan(run.textOutlineColorArgb!!, strokePx),
                            sStart,
                            sEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        if (run.shadow) {
                            val shColor = run.shadowColorArgb ?: Color.argb(150, 0, 0, 0)
                            val shRadius = (run.shadowRadiusPt.coerceIn(0.6f, 10f) * scale).coerceAtLeast(1.2f)
                            val shOffset = (shRadius * 0.7f).coerceAtLeast(1f)
                            strokeSsb.setSpan(TextShadowSpan(shRadius, shOffset, shOffset, shColor), sStart, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    } else {
                        strokeSsb.setSpan(ForegroundColorSpan(Color.TRANSPARENT), sStart, sEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }

            if (ssb.isEmpty()) {
                val emptySizePx = ((p.runs.firstOrNull()?.fontSizePt ?: 14f) * scale * 0.7f)
                totalHeight += emptySizePx
                continue
            }

            val marginPx = (p.marginLeftPt * scale).coerceIn(0f, contentW * 0.4f)
            val indentPx = (p.indentPt * scale)
            val useLeadingSpan = p.align == SlideTextAlign.LEFT && indentPx != 0f
            val leftTranslatePx = if (useLeadingSpan) 0f else marginPx
            val availW = (contentW - leftTranslatePx).roundToInt().coerceAtLeast(16)
            if (useLeadingSpan) {
                val firstPx = (marginPx + indentPx).roundToInt().coerceIn(0, (availW * 0.6f).roundToInt())
                val restPx = marginPx.roundToInt().coerceIn(0, (availW * 0.6f).roundToInt())
                ssb.setSpan(LeadingMarginSpan.Standard(firstPx, restPx), 0, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                strokeSsb?.setSpan(LeadingMarginSpan.Standard(firstPx, restPx), 0, strokeSsb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (ssb.contains('\t')) {
                val stepPx = (36f * scale).roundToInt().coerceAtLeast(24)
                for (t in 1..6) {
                    ssb.setSpan(TabStopSpan.Standard(stepPx * t), 0, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    strokeSsb?.setSpan(TabStopSpan.Standard(stepPx * t), 0, strokeSsb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            val layoutAlign = when (p.align) {
                SlideTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                SlideTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_NORMAL
            }
            val builder = StaticLayout.Builder.obtain(ssb, 0, ssb.length, basePaint, availW)
                .setAlignment(layoutAlign)
                .setLineSpacing(0f, p.lineSpacingMult.coerceIn(0.8f, 2.5f))
                .setIncludePad(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && p.align == SlideTextAlign.JUSTIFY) {
                builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
            }
            val layout = builder.build()

            val strokeLayout = if (strokeSsb != null && strokeSsb.isNotEmpty()) {
                val strokeBuilder = StaticLayout.Builder.obtain(strokeSsb, 0, strokeSsb.length, basePaint, availW)
                    .setAlignment(layoutAlign)
                    .setLineSpacing(0f, p.lineSpacingMult.coerceIn(0.8f, 2.5f))
                    .setIncludePad(false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && p.align == SlideTextAlign.JUSTIFY) {
                    strokeBuilder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
                }
                strokeBuilder.build()
            } else null

            val beforePx = p.spaceBeforePt * scale
            val afterPx = p.spaceAfterPt * scale
            totalHeight += beforePx + layout.height + afterPx
            builtLayouts.add(
                BuiltParagraphLayout(
                    paragraph = p,
                    layout = layout,
                    strokeLayout = strokeLayout,
                    leftIndentPx = leftTranslatePx,
                    spaceBeforePx = beforePx,
                    spaceAfterPx = afterPx
                )
            )
        }

        var cursorY = when (body.verticalAlign) {
            SlideVerticalAlign.TOP -> contentTop
            SlideVerticalAlign.MIDDLE -> contentTop + (contentH - totalHeight) / 2f
            SlideVerticalAlign.BOTTOM -> (contentTop + contentH - totalHeight).coerceAtLeast(contentTop)
        }

        for (item in builtLayouts) {
            cursorY += item.spaceBeforePx
            canvas.save()
            canvas.translate(contentLeft + item.leftIndentPx, cursorY)
            item.strokeLayout?.draw(canvas)
            item.layout.draw(canvas)
            canvas.restore()
            cursorY += item.layout.height + item.spaceAfterPx
        }
    }

    private fun drawTable(canvas: Canvas, table: SlideVisualElement.TableElement, rect: RectF, scale: Float) {
        if (table.rows.isEmpty()) return
        val rowCount = table.rows.size
        val colCount = table.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: return

        val colWidths = if (table.colWidthsFrac.size == colCount) {
            val sum = table.colWidthsFrac.sum().coerceAtLeast(0.01f)
            table.colWidthsFrac.map { (it / sum) * rect.width() }
        } else {
            List(colCount) { rect.width() / colCount }
        }
        val rowHeights = if (table.rowHeightsFrac.size == rowCount) {
            val sum = table.rowHeightsFrac.sum().coerceAtLeast(0.01f)
            table.rowHeightsFrac.map { (it / sum) * rect.height() }
        } else {
            List(rowCount) { rect.height() / rowCount }
        }

        var curY = rect.top
        table.rows.forEachIndexed { rIdx, row ->
            val rowH = rowHeights.getOrElse(rIdx) { rect.height() / rowCount }
            var curX = rect.left
            for (cIdx in 0 until colCount) {
                val colW = colWidths.getOrElse(cIdx) { rect.width() / colCount }
                val cellRect = RectF(curX, curY, curX + colW, curY + rowH)
                val cell = row.getOrNull(cIdx)
                if (cell?.fillColorArgb != null) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = cell.fillColorArgb
                        style = Paint.Style.FILL
                    }
                    canvas.drawRect(cellRect, fillPaint)
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = cell?.borderColorArgb ?: 0xFFB8C0CC.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = max(1f, scale * (cell?.borderWidthPt ?: 0.75f))
                }
                canvas.drawRect(cellRect, borderPaint)
                if (cell != null && cell.paragraphs.isNotEmpty()) {
                    drawTextBody(
                        canvas,
                        SlideTextBody(
                            paragraphs = cell.paragraphs,
                            verticalAlign = cell.verticalAlign,
                            marginLeftPt = 4f,
                            marginTopPt = 3f,
                            marginRightPt = 4f,
                            marginBottomPt = 3f
                        ),
                        cellRect,
                        scale
                    )
                }
                curX += colW
            }
            curY += rowH
        }
    }

    private fun drawFallbackPlainSlide(
        canvas: Canvas,
        slide: PptxSlide,
        width: Int,
        height: Int,
        scale: Float
    ) {
        val marginX = 56f * scale
        val marginY = 48f * scale
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F1A17")
            textSize = 32f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder.obtain(
            slide.title, 0, slide.title.length, titlePaint, (width - marginX * 2).roundToInt().coerceAtLeast(64)
        ).build()
        canvas.save()
        canvas.translate(marginX, marginY)
        titleLayout.draw(canvas)
        canvas.restore()

        val bodyText = slide.bodyLines.joinToString("\n\n") { "•  $it" }
        if (bodyText.isNotBlank()) {
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2E2722")
                textSize = 18f * scale
            }
            val bodyLayout = StaticLayout.Builder.obtain(
                bodyText, 0, bodyText.length, bodyPaint, (width - marginX * 2).roundToInt().coerceAtLeast(64)
            )
                .setLineSpacing(4f, 1.15f)
                .build()
            canvas.save()
            canvas.translate(marginX, marginY + titleLayout.height + 24f * scale)
            bodyLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        if (MetafileRenderer.isMetafile(bytes)) {
            return runCatching { MetafileRenderer.render(bytes, reqW, reqH) }.getOrNull()
        }
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                while ((opts.outWidth / (sample * 2)) >= reqW && (opts.outHeight / (sample * 2)) >= reqH) {
                    sample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }.getOrNull()
    }

    private class TextShadowSpan(
        private val radius: Float,
        private val dx: Float,
        private val dy: Float,
        private val shadowColor: Int
    ) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            tp.setShadowLayer(radius, dx, dy, shadowColor)
        }
    }

    private class TextStrokeSpan(
        private val strokeColor: Int,
        private val strokeWidthPx: Float
    ) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            tp.style = Paint.Style.STROKE
            tp.strokeWidth = strokeWidthPx
            tp.strokeJoin = Paint.Join.ROUND
            tp.strokeCap = Paint.Cap.ROUND
            tp.color = strokeColor
        }
    }

    private class CustomTypefaceSpan(private val customTypeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(tp: TextPaint) {
            tp.typeface = customTypeface
        }

        override fun updateMeasureState(tp: TextPaint) {
            tp.typeface = customTypeface
        }
    }
}

package com.example.watermark

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.util.BrandConstants
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import kotlin.math.abs

/**
 * Shared renderer for the bottom-right "Made in Paperly" watermark pill:
 * - Translucent white pill (~70% opacity) with hairline warm border
 * - Burnt-orange (#C4501B) folded-corner page + sparkle mark matching PaperlyLogo
 * - Bold sans-serif "Made in Paperly" text (#1F1A17)
 */
object PaperlyWatermarkRenderer {

    private val orangeColor = Color.parseColor(BrandConstants.WATERMARK_ORANGE_HEX)
    private val inkColor = Color.parseColor(BrandConstants.WATERMARK_INK_HEX)

    fun drawOnAndroidCanvas(
        canvas: Canvas,
        canvasWidth: Float,
        canvasHeight: Float,
        physicalWidthMm: Float? = null,
        dpi: Float? = null,
        alphaMultiplier: Float = 1f
    ) {
        if (canvasWidth <= 20f || canvasHeight <= 20f) return
        val box = WatermarkGeometry.computeTopLeftCanvasBox(
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            physicalWidthMm = physicalWidthMm,
            dpi = dpi
        )

        val pillRect = RectF(box.left, box.top, box.right, box.bottom)
        val alphaScale = alphaMultiplier.coerceIn(0f, 1f)

        // 1. Soft subtle elevation halo
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb((22 * alphaScale).toInt(), 31, 26, 23)
        }
        val shadowRect = RectF(
            pillRect.left,
            pillRect.top + (box.height * 0.04f),
            pillRect.right,
            pillRect.bottom + (box.height * 0.06f)
        )
        canvas.drawRoundRect(shadowRect, box.cornerRadius, box.cornerRadius, shadowPaint)

        // 2. 70% opacity translucent white frosted pill
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb((179 * alphaScale).toInt(), 255, 255, 255) // 0.70 * 255 = 178.5
        }
        canvas.drawRoundRect(pillRect, box.cornerRadius, box.cornerRadius, pillBgPaint)

        // 3. Subtle hairline border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (box.height * 0.032f).coerceAtLeast(0.8f)
            color = Color.argb((95 * alphaScale).toInt(), 31, 26, 23)
        }
        canvas.drawRoundRect(pillRect, box.cornerRadius, box.cornerRadius, borderPaint)

        // Compute centered icon + text group inside pill
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((235 * alphaScale).toInt(), Color.red(inkColor), Color.green(inkColor), Color.blue(inkColor))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = box.textSize
        }

        val maxTextWidth = (box.width - box.paddingX * 2f - box.logoSize - box.gap).coerceAtLeast(box.width * 0.45f)
        val measuredTextW = textPaint.measureText(BrandConstants.WATERMARK_TEXT)
        if (measuredTextW > maxTextWidth && measuredTextW > 1f) {
            textPaint.textSize = box.textSize * (maxTextWidth / measuredTextW)
        }
        val finalTextW = textPaint.measureText(BrandConstants.WATERMARK_TEXT)

        val contentW = box.logoSize + box.gap + finalTextW
        val startX = box.left + ((box.width - contentW) / 2f).coerceAtLeast(box.paddingX * 0.7f)
        val centerY = box.top + box.height / 2f
        val logoTop = centerY - box.logoSize / 2f

        // 4. Draw Paperly burnt-orange rounded-square + white folded-corner page + sparkle
        drawPaperlyMiniMarkCanvas(
            canvas = canvas,
            left = startX,
            top = logoTop,
            size = box.logoSize,
            alphaScale = alphaScale
        )

        // 5. Draw "Made in Paperly" vertically centered
        val textX = startX + box.logoSize + box.gap
        val fm = textPaint.fontMetrics
        val textBaselineY = centerY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(BrandConstants.WATERMARK_TEXT, textX, textBaselineY, textPaint)
    }

    private fun drawPaperlyMiniMarkCanvas(
        canvas: Canvas,
        left: Float,
        top: Float,
        size: Float,
        alphaScale: Float
    ) {
        val alphaInt = (242 * alphaScale).toInt().coerceIn(0, 255)
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(alphaInt, Color.red(orangeColor), Color.green(orangeColor), Color.blue(orangeColor))
        }
        val tileRadius = size * 0.26f
        canvas.drawRoundRect(RectF(left, top, left + size, top + size), tileRadius, tileRadius, tilePaint)

        // White folded-corner page inside
        val pL = left + size * 0.25f
        val pT = top + size * 0.20f
        val pR = left + size * 0.76f
        val pB = top + size * 0.80f
        val fold = size * 0.16f

        val pagePath = Path().apply {
            moveTo(pL, pT)
            lineTo(pR - fold, pT)
            lineTo(pR, pT + fold)
            lineTo(pR, pB)
            lineTo(pL, pB)
            close()
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(alphaInt, 255, 255, 255)
        }
        canvas.drawPath(pagePath, whitePaint)

        val foldPath = Path().apply {
            moveTo(pR - fold, pT)
            lineTo(pR, pT + fold)
            lineTo(pR - fold, pT + fold)
            close()
        }
        val foldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(alphaInt, 242, 207, 192)
        }
        canvas.drawPath(foldPath, foldPaint)

        // Document lines
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(alphaInt, Color.red(orangeColor), Color.green(orangeColor), Color.blue(orangeColor))
        }
        val lineH = (size * 0.055f).coerceAtLeast(0.8f)
        canvas.drawRoundRect(RectF(pL + size * 0.08f, pT + size * 0.25f, pR - size * 0.08f, pT + size * 0.25f + lineH), lineH / 2f, lineH / 2f, linePaint)
        canvas.drawRoundRect(RectF(pL + size * 0.08f, pT + size * 0.36f, pR - size * 0.16f, pT + size * 0.36f + lineH), lineH / 2f, lineH / 2f, linePaint)

        // White 4-point sparkle top-right
        val sx = left + size * 0.78f
        val sy = top + size * 0.24f
        val sr = size * 0.12f
        val sparkle = Path().apply {
            moveTo(sx, sy - sr)
            lineTo(sx + sr * 0.28f, sy - sr * 0.28f)
            lineTo(sx + sr, sy)
            lineTo(sx + sr * 0.28f, sy + sr * 0.28f)
            lineTo(sx, sy + sr)
            lineTo(sx - sr * 0.28f, sy + sr * 0.28f)
            lineTo(sx - sr, sy)
            lineTo(sx - sr * 0.28f, sy - sr * 0.28f)
            close()
        }
        canvas.drawPath(sparkle, whitePaint)
    }

    /**
     * Draws vector "Made in Paperly" watermark pill on top of an existing PDFBox [PDPage],
     * staying upright in the visual bottom-right corner regardless of page MediaBox/CropBox.
     */
    fun drawOnPdfPage(
        document: PDDocument,
        page: PDPage,
        alphaMultiplier: Float = 1f
    ) {
        val boxRect = page.cropBox ?: page.mediaBox
        val originX = boxRect.lowerLeftX
        val originY = boxRect.lowerLeftY
        val pageW = boxRect.width
        val pageH = boxRect.height
        if (pageW <= 10f || pageH <= 10f) return

        val wm = WatermarkGeometry.computePdfBottomLeftBox(pageW, pageH)
        val x = originX + wm.left
        val y = originY + wm.insetY // PDF bottom-left Y
        val w = wm.width
        val h = wm.height
        val radius = wm.cornerRadius.coerceAtMost(h / 2f)
        val alphaScale = alphaMultiplier.coerceIn(0f, 1f)

        PDPageContentStream(
            document,
            page,
            PDPageContentStream.AppendMode.APPEND,
            true,
            true
        ).use { cs ->
            // Pill background (~70% white fill)
            val fillState = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = 0.70f * alphaScale
                strokingAlphaConstant = 0.35f * alphaScale
            }
            cs.setGraphicsStateParameters(fillState)
            cs.setNonStrokingColor(255, 255, 255)
            appendRoundedRectPath(cs, x, y, w, h, radius)
            cs.fill()

            // Subtle hairline border
            cs.setStrokingColor(31, 26, 23)
            cs.setLineWidth((h * 0.03f).coerceAtLeast(0.45f))
            appendRoundedRectPath(cs, x, y, w, h, radius)
            cs.stroke()

            // Foreground opaque elements (92% crisp)
            val fgState = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = 0.94f * alphaScale
            }
            cs.setGraphicsStateParameters(fgState)

            val font = PDType1Font.HELVETICA_BOLD
            var fontSize = wm.textSize
            val maxTextW = (w - wm.paddingX * 2f - wm.logoSize - wm.gap).coerceAtLeast(w * 0.45f)
            val rawTextW = (font.getStringWidth(BrandConstants.WATERMARK_TEXT) / 1000f) * fontSize
            if (rawTextW > maxTextW && rawTextW > 0.1f) {
                fontSize *= (maxTextW / rawTextW)
            }
            val finalTextW = (font.getStringWidth(BrandConstants.WATERMARK_TEXT) / 1000f) * fontSize
            val contentW = wm.logoSize + wm.gap + finalTextW
            val startX = x + ((w - contentW) / 2f).coerceAtLeast(wm.paddingX * 0.65f)
            val centerY = y + h / 2f

            // Burnt-orange Paperly rounded square icon (PDF bottom-left coordinates)
            val logoSize = wm.logoSize
            val logoBottom = centerY - logoSize / 2f
            cs.setNonStrokingColor(196, 80, 27) // #C4501B
            appendRoundedRectPath(cs, startX, logoBottom, logoSize, logoSize, logoSize * 0.24f)
            cs.fill()

            // White folded-corner page inside tile
            val pL = startX + logoSize * 0.25f
            val pR = startX + logoSize * 0.76f
            val pB = logoBottom + logoSize * 0.20f
            val pT = logoBottom + logoSize * 0.80f
            val fold = logoSize * 0.16f
            cs.setNonStrokingColor(255, 255, 255)
            cs.moveTo(pL, pB)
            cs.lineTo(pR, pB)
            cs.lineTo(pR, pT - fold)
            cs.lineTo(pR - fold, pT)
            cs.lineTo(pL, pT)
            cs.closePath()
            cs.fill()

            // Folded corner triangle tint
            cs.setNonStrokingColor(242, 207, 192)
            cs.moveTo(pR - fold, pT)
            cs.lineTo(pR, pT - fold)
            cs.lineTo(pR - fold, pT - fold)
            cs.closePath()
            cs.fill()

            // Mini lines inside page
            cs.setNonStrokingColor(196, 80, 27)
            val barH = (logoSize * 0.06f).coerceAtLeast(0.4f)
            cs.addRect(pL + logoSize * 0.08f, pT - logoSize * 0.30f, (pR - pL) - logoSize * 0.16f, barH)
            cs.fill()
            cs.addRect(pL + logoSize * 0.08f, pT - logoSize * 0.42f, (pR - pL) - logoSize * 0.25f, barH)
            cs.fill()

            // Sparkle top-right in white
            cs.setNonStrokingColor(255, 255, 255)
            val sx = startX + logoSize * 0.78f
            val sy = logoBottom + logoSize * 0.76f
            val sr = logoSize * 0.12f
            cs.moveTo(sx, sy + sr)
            cs.lineTo(sx + sr * 0.28f, sy + sr * 0.28f)
            cs.lineTo(sx + sr, sy)
            cs.lineTo(sx + sr * 0.28f, sy - sr * 0.28f)
            cs.lineTo(sx, sy - sr)
            cs.lineTo(sx - sr * 0.28f, sy - sr * 0.28f)
            cs.lineTo(sx - sr, sy)
            cs.lineTo(sx - sr * 0.28f, sy + sr * 0.28f)
            cs.closePath()
            cs.fill()

            // Text "Made in Paperly"
            cs.setNonStrokingColor(31, 26, 23) // #1F1A17
            val textX = startX + logoSize + wm.gap
            val textBaselineY = centerY - (fontSize * 0.34f)
            cs.beginText()
            cs.setFont(font, fontSize)
            cs.newLineAtOffset(textX, textBaselineY)
            cs.showText(BrandConstants.WATERMARK_TEXT)
            cs.endText()
        }
    }

    private fun appendRoundedRectPath(
        cs: PDPageContentStream,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        radius: Float
    ) {
        val r = radius.coerceIn(0f, minOf(abs(width), abs(height)) / 2f)
        val k = 0.5522847498f * r
        cs.moveTo(x + r, y)
        cs.lineTo(x + width - r, y)
        cs.curveTo(x + width - r + k, y, x + width, y + r - k, x + width, y + r)
        cs.lineTo(x + width, y + height - r)
        cs.curveTo(x + width, y + height - r + k, x + width - r + k, y + height, x + width - r, y + height)
        cs.lineTo(x + r, y + height)
        cs.curveTo(x + r - k, y + height, x, y + height - r + k, x, y + height - r)
        cs.lineTo(x, y + r)
        cs.curveTo(x, y + r - k, x + r - k, y, x + r, y)
        cs.closePath()
    }
}

/**
 * Live WYSIWYG overlay matching the exact exported bottom-right "Made in Paperly" watermark pill.
 */
@Composable
fun PaperlyWatermarkPreviewOverlay(
    visible: Boolean,
    physicalWidthMm: Float? = null,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    Box(modifier = modifier) {
        ComposeCanvas(modifier = Modifier.fillMaxSize()) {
            drawIntoCanvas { canvas ->
                PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                    canvas = canvas.nativeCanvas,
                    canvasWidth = size.width,
                    canvasHeight = size.height,
                    physicalWidthMm = physicalWidthMm,
                    dpi = null
                )
            }
        }
    }
}

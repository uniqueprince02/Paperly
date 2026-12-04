package com.example.composer.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import com.example.R
import com.example.composer.engine.PageComposerEngine
import com.example.composer.model.ComposerFitMode
import com.example.composer.model.ComposerImageObject
import com.example.composer.model.ComposerLayerType
import com.example.composer.model.ComposerPage
import com.example.composer.model.ComposerStrokeStyle
import com.example.composer.model.ComposerTextAlign
import com.example.composer.model.ComposerTextBorderStyle
import com.example.composer.model.ComposerTextFont
import com.example.composer.model.PageComposerConstants
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

data class ComposerExportResult(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int
)

object PageComposerExportEngine {

    fun readImageDimensions(file: File): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var w = opts.outWidth.coerceAtLeast(100)
        var h = opts.outHeight.coerceAtLeast(100)
        val exifOrientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        if (exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE
        ) {
            val tmp = w
            w = h
            h = tmp
        }
        return w to h
    }

    fun decodeBitmapWithExif(file: File, maxDimension: Int): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        var sampleSize = 1
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Could not decode ${file.name}")

        val exifOrientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        return if (matrix.isIdentity) {
            raw
        } else {
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed !== raw) raw.recycle()
            transformed
        }
    }

    fun resolveComposerTypeface(
        context: Context?,
        font: ComposerTextFont,
        isBold: Boolean,
        isItalic: Boolean
    ): Typeface {
        val style = when {
            isBold && isItalic -> Typeface.BOLD_ITALIC
            isBold -> Typeface.BOLD
            isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val base = when (font) {
            ComposerTextFont.PLUS_JAKARTA -> context?.let {
                runCatching { ResourcesCompat.getFont(it, R.font.plus_jakarta_sans) }.getOrNull()
            } ?: Typeface.SANS_SERIF
            ComposerTextFont.FRAUNCES -> context?.let {
                runCatching { ResourcesCompat.getFont(it, R.font.fraunces) }.getOrNull()
            } ?: Typeface.SERIF
            ComposerTextFont.JETBRAINS_MONO -> context?.let {
                runCatching { ResourcesCompat.getFont(it, R.font.jetbrains_mono) }.getOrNull()
            } ?: Typeface.MONOSPACE
            ComposerTextFont.SYSTEM_SANS -> Typeface.SANS_SERIF
            ComposerTextFont.SYSTEM_SERIF -> Typeface.SERIF
            ComposerTextFont.CURSIVE -> Typeface.create("cursive", style)
        }
        return Typeface.create(base, style)
    }

    fun drawTextObjectToCanvas(
        canvas: Canvas,
        obj: ComposerImageObject,
        pxPerMm: Float,
        dpi: Float,
        context: Context? = null,
        suppressShadow: Boolean = false
    ) {
        if (!obj.isVisible) return
        val td = obj.textData ?: return

        val xPx = obj.xMm * pxPerMm
        val yPx = obj.yMm * pxPerMm
        val wPx = obj.widthMm * pxPerMm
        val hPx = obj.heightMm * pxPerMm
        val cx = xPx + wPx / 2f
        val cy = yPx + hPx / 2f
        val halfW = wPx / 2f
        val halfH = hPx / 2f

        val localRect = RectF(-halfW, -halfH, halfW, halfH)
        val cornerPx = (td.cornerRadiusMm * pxPerMm).coerceAtMost(min(wPx, hPx) / 2f)
        val boxPath = Path().apply {
            if (cornerPx > 0.5f) {
                addRoundRect(localRect, cornerPx, cornerPx, Path.Direction.CW)
            } else {
                addRect(localRect, Path.Direction.CW)
            }
        }
        val ptToPx = dpi / 72f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(obj.rotationDegrees)
        if (obj.flipHorizontal || obj.flipVertical) {
            canvas.scale(if (obj.flipHorizontal) -1f else 1f, if (obj.flipVertical) -1f else 1f)
        }

        // 1. Optional drop shadow
        if (!suppressShadow && obj.stroke.shadowEnabled) {
            val shadowBlurPx = (obj.stroke.shadowBlurPt * ptToPx).coerceAtLeast(1f)
            val offX = obj.stroke.shadowOffsetXPt * ptToPx
            val offY = obj.stroke.shadowOffsetYPt * ptToPx
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = obj.stroke.shadowColorArgb.toInt()
                maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.save()
            canvas.translate(offX, offY)
            canvas.drawPath(boxPath, shadowPaint)
            canvas.restore()
        }

        // 2. Optional card fill background + clipped typography
        canvas.save()
        canvas.clipPath(boxPath)

        td.backgroundColorArgb?.let { bgArgb ->
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = bgArgb.toInt()
            }
            canvas.drawPath(boxPath, bgPaint)
        }

        val padPx = (td.paddingMm * pxPerMm).coerceIn(2f, min(halfW, halfH) * 0.45f)
        val availW = (wPx - padPx * 2f).roundToInt().coerceAtLeast(8)
        val availH = (hPx - padPx * 2f).coerceAtLeast(8f)
        val displayText = td.text.ifBlank { " " }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = td.textColorArgb.toInt()
            textSize = (td.fontSizePt * ptToPx).coerceAtLeast(4f)
            typeface = resolveComposerTypeface(context, td.font, td.isBold, td.isItalic)
        }
        val alignment = when (td.align) {
            ComposerTextAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            ComposerTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            ComposerTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val layout = StaticLayout.Builder
            .obtain(displayText, 0, displayText.length, textPaint, availW)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .build()

        val offsetY = -availH / 2f + ((availH - layout.height) / 2f).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(-availW / 2f, offsetY)
        layout.draw(canvas)
        canvas.restore()
        canvas.restore() // end clip

        // 3. Crisp Text Border (Solid / Dashed / Dotted / Double)
        if (td.borderStyle != ComposerTextBorderStyle.NONE && td.borderWidthPt > 0.05f) {
            val strokePx = (td.borderWidthPt * ptToPx).coerceAtLeast(1f)
            val borderColorInt = td.borderColorArgb.toInt()

            if (td.borderStyle == ComposerTextBorderStyle.DOUBLE) {
                val linePx = (strokePx * 0.44f).coerceAtLeast(1f)
                val gapPx = (strokePx * 0.85f).coerceAtLeast(2f)
                val doublePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = linePx
                    color = borderColorInt
                    strokeJoin = Paint.Join.ROUND
                }
                val outerInset = linePx / 2f
                val outerRect = RectF(
                    localRect.left + outerInset,
                    localRect.top + outerInset,
                    localRect.right - outerInset,
                    localRect.bottom - outerInset
                )
                val outerR = (cornerPx - outerInset).coerceAtLeast(0f)
                canvas.drawRoundRect(outerRect, outerR, outerR, doublePaint)

                val innerInset = outerInset + linePx + gapPx
                if (wPx > innerInset * 2f + 4f && hPx > innerInset * 2f + 4f) {
                    val innerRect = RectF(
                        localRect.left + innerInset,
                        localRect.top + innerInset,
                        localRect.right - innerInset,
                        localRect.bottom - innerInset
                    )
                    val innerR = (cornerPx - innerInset).coerceAtLeast(0f)
                    canvas.drawRoundRect(innerRect, innerR, innerR, doublePaint)
                }
            } else {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    color = borderColorInt
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = when (td.borderStyle) {
                        ComposerTextBorderStyle.DOTTED -> Paint.Cap.ROUND
                        ComposerTextBorderStyle.DASHED -> Paint.Cap.BUTT
                        else -> Paint.Cap.SQUARE
                    }
                    pathEffect = when (td.borderStyle) {
                        ComposerTextBorderStyle.DASHED -> DashPathEffect(
                            floatArrayOf(strokePx * 2.6f, strokePx * 1.5f),
                            0f
                        )
                        ComposerTextBorderStyle.DOTTED -> DashPathEffect(
                            floatArrayOf(strokePx * 0.25f, strokePx * 2.1f),
                            0f
                        )
                        else -> null
                    }
                }
                val inset = strokePx / 2f
                val rRect = RectF(
                    localRect.left + inset,
                    localRect.top + inset,
                    localRect.right - inset,
                    localRect.bottom - inset
                )
                val adjR = (cornerPx - inset).coerceAtLeast(0f)
                if (adjR > 0.5f) {
                    canvas.drawRoundRect(rRect, adjR, adjR, borderPaint)
                } else {
                    canvas.drawRect(rRect, borderPaint)
                }
            }
        }

        canvas.restore()
    }

    fun drawObjectToCanvas(
        canvas: Canvas,
        obj: ComposerImageObject,
        bitmap: Bitmap?,
        pxPerMm: Float,
        dpi: Float,
        suppressShadow: Boolean = false,
        context: Context? = null
    ) {
        if (!obj.isVisible) return
        if (obj.layerType == ComposerLayerType.TEXT) {
            drawTextObjectToCanvas(
                canvas = canvas,
                obj = obj,
                pxPerMm = pxPerMm,
                dpi = dpi,
                context = context,
                suppressShadow = suppressShadow
            )
            return
        }
        if (bitmap == null || bitmap.isRecycled) return

        val xPx = obj.xMm * pxPerMm
        val yPx = obj.yMm * pxPerMm
        val wPx = obj.widthMm * pxPerMm
        val hPx = obj.heightMm * pxPerMm
        val cx = xPx + wPx / 2f
        val cy = yPx + hPx / 2f
        val halfW = wPx / 2f
        val halfH = hPx / 2f

        val localRect = RectF(-halfW, -halfH, halfW, halfH)
        val radiusMm = maxOf(obj.crop.cornerRadiusMm, obj.stroke.cornerRadiusMm)
        val cornerPx = (radiusMm * pxPerMm).coerceAtMost(min(wPx, hPx) / 2f)
        val isCircle = obj.crop.circleCrop

        val clipPath = Path().apply {
            if (isCircle) {
                val r = min(halfW, halfH)
                addCircle(0f, 0f, r, Path.Direction.CW)
            } else if (cornerPx > 0.5f) {
                addRoundRect(localRect, cornerPx, cornerPx, Path.Direction.CW)
            } else {
                addRect(localRect, Path.Direction.CW)
            }
        }

        val ptToPx = dpi / 72f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(obj.rotationDegrees)

        // 1. Optional drop shadow under the clipped silhouette (skipped during active pointer drag for 60fps fluidity)
        if (!suppressShadow && obj.stroke.shadowEnabled) {
            val shadowBlurPx = (obj.stroke.shadowBlurPt * ptToPx).coerceAtLeast(1f)
            val offX = obj.stroke.shadowOffsetXPt * ptToPx
            val offY = obj.stroke.shadowOffsetYPt * ptToPx
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = obj.stroke.shadowColorArgb.toInt()
                maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.save()
            canvas.translate(offX, offY)
            canvas.drawPath(clipPath, shadowPaint)
            canvas.restore()
        }

        // 2. Clipped & cropped image content (with flip H/V and FIT/FILL)
        canvas.save()
        canvas.clipPath(clipPath)

        val srcLeft = (obj.crop.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
        val srcTop = (obj.crop.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
        val srcRight = (obj.crop.right * bitmap.width).roundToInt().coerceIn(srcLeft + 1, bitmap.width)
        val srcBottom = (obj.crop.bottom * bitmap.height).roundToInt().coerceIn(srcTop + 1, bitmap.height)
        val srcRect = Rect(srcLeft, srcTop, srcRight, srcBottom)

        val cropW = (srcRight - srcLeft).toFloat().coerceAtLeast(1f)
        val cropH = (srcBottom - srcTop).toFloat().coerceAtLeast(1f)
        val cropAspect = cropW / cropH
        val dstAspect = wPx / hPx.coerceAtLeast(1f)

        val dstRect = when (obj.fitMode) {
            ComposerFitMode.FILL -> {
                if (cropAspect > dstAspect) {
                    val drawnW = hPx * cropAspect
                    RectF(-drawnW / 2f, -halfH, drawnW / 2f, halfH)
                } else {
                    val drawnH = wPx / cropAspect
                    RectF(-halfW, -drawnH / 2f, halfW, drawnH / 2f)
                }
            }
            ComposerFitMode.FIT -> {
                if (cropAspect > dstAspect) {
                    val drawnH = wPx / cropAspect
                    RectF(-halfW, -drawnH / 2f, halfW, drawnH / 2f)
                } else {
                    val drawnW = hPx * cropAspect
                    RectF(-drawnW / 2f, -halfH, drawnW / 2f, halfH)
                }
            }
        }

        canvas.save()
        canvas.scale(
            if (obj.flipHorizontal) -1f else 1f,
            if (obj.flipVertical) -1f else 1f
        )
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, srcRect, dstRect, imgPaint)
        canvas.restore()
        canvas.restore() // end clip

        // 3. Optional crisp stroke border on top
        if (obj.stroke.enabled && obj.stroke.widthPt > 0.05f && obj.stroke.opacity > 0.01f) {
            val strokePx = (obj.stroke.widthPt * ptToPx).coerceAtLeast(1f)
            val baseColor = obj.stroke.colorArgb.toInt()
            val finalAlpha = ((Color.alpha(baseColor) / 255f) * obj.stroke.opacity.coerceIn(0f, 1f) * 255f)
                .roundToInt()
                .coerceIn(0, 255)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = Color.argb(finalAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                strokeCap = when (obj.stroke.style) {
                    ComposerStrokeStyle.DOTTED -> Paint.Cap.ROUND
                    ComposerStrokeStyle.DASHED -> Paint.Cap.BUTT
                    ComposerStrokeStyle.SOLID -> Paint.Cap.SQUARE
                }
                strokeJoin = Paint.Join.ROUND
                pathEffect = when (obj.stroke.style) {
                    ComposerStrokeStyle.SOLID -> null
                    ComposerStrokeStyle.DASHED -> DashPathEffect(
                        floatArrayOf(strokePx * 2.6f, strokePx * 1.5f),
                        0f
                    )
                    ComposerStrokeStyle.DOTTED -> DashPathEffect(
                        floatArrayOf(strokePx * 0.25f, strokePx * 2.1f),
                        0f
                    )
                }
            }
            val inset = strokePx / 2f
            val borderPath = Path().apply {
                if (isCircle) {
                    addCircle(0f, 0f, (min(halfW, halfH) - inset).coerceAtLeast(1f), Path.Direction.CW)
                } else {
                    val rRect = RectF(
                        localRect.left + inset,
                        localRect.top + inset,
                        localRect.right - inset,
                        localRect.bottom - inset
                    )
                    val adjRadius = (cornerPx - inset).coerceAtLeast(0f)
                    if (adjRadius > 0.5f) {
                        addRoundRect(rRect, adjRadius, adjRadius, Path.Direction.CW)
                    } else {
                        addRect(rRect, Path.Direction.CW)
                    }
                }
            }
            canvas.drawPath(borderPath, strokePaint)
        }

        canvas.restore()
    }

    suspend fun renderPageBitmap(
        page: ComposerPage,
        landscape: Boolean,
        dpi: Float = PageComposerConstants.EXPORT_DPI,
        applyWatermark: Boolean = true,
        bitmapCache: MutableMap<String, Bitmap> = mutableMapOf(),
        context: Context? = null
    ): Bitmap = withContext(Dispatchers.IO) {
        val (pageWMm, pageHMm) = PageComposerEngine.pageDimensionsMm(landscape)
        val outW = PageComposerEngine.mmToPx(pageWMm, dpi)
        val outH = PageComposerEngine.mmToPx(pageHMm, dpi)
        val pxPerMm = dpi / PageComposerConstants.MM_PER_INCH

        val canvasBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(Color.WHITE)

        val ordered = page.images.sortedBy { it.zIndex }
        for (obj in ordered) {
            coroutineContext.ensureActive()
            if (!obj.isVisible) continue
            if (obj.layerType == ComposerLayerType.TEXT) {
                drawTextObjectToCanvas(canvas, obj, pxPerMm, dpi, context = context)
            } else if (obj.sourcePath.isNotBlank()) {
                val bmp = bitmapCache.getOrPut(obj.sourcePath) {
                    decodeBitmapWithExif(File(obj.sourcePath), maxDimension = 3200)
                }
                drawObjectToCanvas(canvas, obj, bmp, pxPerMm, dpi, context = context)
            }
        }
        if (applyWatermark) {
            com.example.watermark.PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                canvas = canvas,
                canvasWidth = outW.toFloat(),
                canvasHeight = outH.toFloat(),
                physicalWidthMm = pageWMm,
                dpi = dpi
            )
        }
        canvasBitmap
    }

    suspend fun exportPagesToPdf(
        pages: List<ComposerPage>,
        landscape: Boolean,
        outputFile: File,
        applyWatermark: Boolean = true,
        context: Context? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ComposerExportResult = withContext(Dispatchers.IO) {
        val bitmapCache = mutableMapOf<String, Bitmap>()
        val (pageWMm, pageHMm) = PageComposerEngine.pageDimensionsMm(landscape)
        val pageWPt = (pageWMm / PageComposerConstants.MM_PER_INCH) * 72f
        val pageHPt = (pageHMm / PageComposerConstants.MM_PER_INCH) * 72f

        try {
            PDDocument().use { doc ->
                pages.forEachIndexed { idx, page ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, pages.size)

                    val rendered = renderPageBitmap(
                        page = page,
                        landscape = landscape,
                        dpi = PageComposerConstants.EXPORT_DPI,
                        applyWatermark = applyWatermark,
                        bitmapCache = bitmapCache,
                        context = context
                    )
                    val pdPage = PDPage(PDRectangle(pageWPt, pageHPt))
                    doc.addPage(pdPage)

                    val jpegBytes = ByteArrayOutputStream().use { bos ->
                        rendered.compress(Bitmap.CompressFormat.JPEG, 92, bos)
                        bos.toByteArray()
                    }
                    val pdImage = if (jpegBytes.isNotEmpty()) {
                        JPEGFactory.createFromByteArray(doc, jpegBytes)
                    } else {
                        LosslessFactory.createFromImage(doc, rendered)
                    }
                    rendered.recycle()

                    PDPageContentStream(doc, pdPage).use { cs ->
                        cs.drawImage(pdImage, 0f, 0f, pageWPt, pageHPt)
                    }
                }
                doc.save(outputFile)
            }
        } finally {
            bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }
            bitmapCache.clear()
        }

        ComposerExportResult(
            file = outputFile,
            fileName = outputFile.name,
            mimeType = "application/pdf",
            pageCount = pages.size
        )
    }

    suspend fun exportPagesAsImages(
        pages: List<ComposerPage>,
        landscape: Boolean,
        asPng: Boolean,
        outputDir: File,
        baseName: String,
        applyWatermark: Boolean = true,
        context: Context? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ComposerExportResult = withContext(Dispatchers.IO) {
        val bitmapCache = mutableMapOf<String, Bitmap>()
        val ext = if (asPng) "png" else "jpg"
        val compressFormat = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (asPng) 100 else 94

        try {
            if (pages.size <= 1) {
                onProgress(1, 1)
                val outFile = File(outputDir, "$baseName.$ext")
                val rendered = renderPageBitmap(
                    page = pages.firstOrNull() ?: ComposerPage(),
                    landscape = landscape,
                    dpi = PageComposerConstants.EXPORT_DPI,
                    applyWatermark = applyWatermark,
                    bitmapCache = bitmapCache,
                    context = context
                )
                FileOutputStream(outFile).use { fos ->
                    rendered.compress(compressFormat, quality, fos)
                }
                rendered.recycle()
                return@withContext ComposerExportResult(
                    file = outFile,
                    fileName = outFile.name,
                    mimeType = if (asPng) "image/png" else "image/jpeg",
                    pageCount = 1
                )
            } else {
                val zipFile = File(outputDir, "$baseName.zip")
                ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                    pages.forEachIndexed { idx, page ->
                        coroutineContext.ensureActive()
                        onProgress(idx + 1, pages.size)
                        val rendered = renderPageBitmap(
                            page = page,
                            landscape = landscape,
                            dpi = PageComposerConstants.EXPORT_DPI,
                            applyWatermark = applyWatermark,
                            bitmapCache = bitmapCache,
                            context = context
                        )
                        val bytes = ByteArrayOutputStream().use { bos ->
                            rendered.compress(compressFormat, quality, bos)
                            bos.toByteArray()
                        }
                        rendered.recycle()
                        zos.putNextEntry(ZipEntry(com.example.service.FileNamingEngine.childEntryName(baseName, idx + 1, ext)))
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
                return@withContext ComposerExportResult(
                    file = zipFile,
                    fileName = zipFile.name,
                    mimeType = "application/zip",
                    pageCount = pages.size
                )
            }
        } finally {
            bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }
            bitmapCache.clear()
        }
    }
}

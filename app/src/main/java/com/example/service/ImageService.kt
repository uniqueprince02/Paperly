package com.example.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.example.model.CropPreset
import com.example.model.ImageEditConfig
import com.example.model.ImageFormatOption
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

data class ProcessedImageResult(
    val outputFile: File,
    val previewBitmap: Bitmap,
    val originalBytes: Long,
    val outputBytes: Long,
    val width: Int,
    val height: Int
) {
    val savedPercent: Int
        get() = if (originalBytes <= 0L) 0 else (((originalBytes - outputBytes).toDouble() / originalBytes) * 100.0).roundToInt()
}

class ImageService {

    suspend fun loadBitmapSafely(file: File, maxDimension: Int = 2048): Bitmap = withContext(Dispatchers.IO) {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        var sampleSize = 1
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Could not decode image file. The file may be corrupted.")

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
        }
        if (matrix.isIdentity) raw else {
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated !== raw) raw.recycle()
            rotated
        }
    }

    suspend fun processImage(
        sourceFile: File,
        config: ImageEditConfig,
        outputFile: File
    ): ProcessedImageResult = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val originalBytes = sourceFile.length()
        var current = loadBitmapSafely(sourceFile, maxDimension = 3072)

        // 1. Rotate / Flip
        if (config.rotationDegrees % 360 != 0 || config.flipHorizontal || config.flipVertical) {
            val m = Matrix()
            if (config.rotationDegrees % 360 != 0) m.postRotate(config.rotationDegrees.toFloat())
            m.postScale(if (config.flipHorizontal) -1f else 1f, if (config.flipVertical) -1f else 1f)
            val transformed = Bitmap.createBitmap(current, 0, 0, current.width, current.height, m, true)
            if (transformed !== current) current.recycle()
            current = transformed
        }

        // 2. Crop preset
        val targetRatio = config.cropPreset.ratio
        if (targetRatio != null && config.cropPreset != CropPreset.ORIGINAL) {
            val w = current.width
            val h = current.height
            val currentRatio = w.toFloat() / h.toFloat()
            val (cropW, cropH) = if (currentRatio > targetRatio) {
                (h * targetRatio).roundToInt().coerceAtLeast(1) to h
            } else {
                w to (w / targetRatio).roundToInt().coerceAtLeast(1)
            }
            val startX = ((w - cropW) / 2).coerceAtLeast(0)
            val startY = ((h - cropH) / 2).coerceAtLeast(0)
            val cropped = Bitmap.createBitmap(current, startX, startY, cropW, cropH)
            if (cropped !== current) current.recycle()
            current = cropped
        }

        // 3. Resize maxWidth / maxHeight
        val maxW = if (config.maxWidth > 0) config.maxWidth else Int.MAX_VALUE
        val maxH = if (config.maxHeight > 0) config.maxHeight else Int.MAX_VALUE
        if (current.width > maxW || current.height > maxH) {
            val scale = min(maxW.toFloat() / current.width, maxH.toFloat() / current.height)
            val newW = (current.width * scale).roundToInt().coerceAtLeast(1)
            val newH = (current.height * scale).roundToInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(current, newW, newH, true)
            if (resized !== current) current.recycle()
            current = resized
        }

        // 4. Grayscale
        if (config.grayscale) {
            val gray = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(gray)
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            canvas.drawBitmap(current, 0f, 0f, paint)
            current.recycle()
            current = gray
        }

        coroutineContext.ensureActive()

        // 5. Compress with optional target size auto-tuning
        val compressFormat = when (config.format) {
            ImageFormatOption.JPEG -> Bitmap.CompressFormat.JPEG
            ImageFormatOption.PNG -> Bitmap.CompressFormat.PNG
            ImageFormatOption.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }

        val encodedBytes = if (config.targetSizeKb > 0 && config.format != ImageFormatOption.PNG) {
            encodeToTargetSize(current, compressFormat, config.targetSizeKb * 1024, config.quality)
        } else {
            ByteArrayOutputStream().use { bos ->
                current.compress(compressFormat, config.quality.coerceIn(5, 100), bos)
                bos.toByteArray()
            }
        }

        FileOutputStream(outputFile).use { fos ->
            fos.write(encodedBytes)
        }

        if (!config.stripExif && config.format == ImageFormatOption.JPEG) {
            runCatching {
                val srcExif = ExifInterface(sourceFile.absolutePath)
                val dstExif = ExifInterface(outputFile.absolutePath)
                listOf(
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL
                ).forEach { tag ->
                    srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
                }
                dstExif.saveAttributes()
            }
        }

        val preview = BitmapFactory.decodeByteArray(encodedBytes, 0, encodedBytes.size) ?: current
        if (preview !== current) current.recycle()

        ProcessedImageResult(
            outputFile = outputFile,
            previewBitmap = preview,
            originalBytes = originalBytes,
            outputBytes = outputFile.length(),
            width = preview.width,
            height = preview.height
        )
    }

    private fun encodeToTargetSize(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        targetBytes: Int,
        startQuality: Int
    ): ByteArray {
        var low = 10
        var high = startQuality.coerceIn(15, 98)
        var bestBytes: ByteArray? = null
        while (low <= high) {
            val mid = (low + high) / 2
            val attempt = ByteArrayOutputStream().use { bos ->
                bitmap.compress(format, mid, bos)
                bos.toByteArray()
            }
            if (attempt.size <= targetBytes) {
                bestBytes = attempt
                low = mid + 5
            } else {
                high = mid - 5
            }
        }
        return bestBytes ?: ByteArrayOutputStream().use { bos ->
            bitmap.compress(format, 10, bos)
            bos.toByteArray()
        }
    }

    suspend fun batchCompressToZip(
        items: List<Pair<String, File>>,
        config: ImageEditConfig,
        outputZip: File,
        entryBaseName: String? = null,
        onItemProgress: (index: Int, name: String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            val usedNames = mutableSetOf<String>()
            items.forEachIndexed { idx, (name, srcFile) ->
                coroutineContext.ensureActive()
                onItemProgress(idx, name)
                val tmpOut = File.createTempFile("batch_img_", ".${config.format.ext}")
                try {
                    processImage(srcFile, config, tmpOut)
                    var entryName = if (!entryBaseName.isNullOrBlank()) {
                        FileNamingEngine.childEntryName(entryBaseName, idx + 1, config.format.ext)
                    } else {
                        FileHelperService.suggestOutputName(name, "compressed", config.format.ext)
                    }
                    if (!usedNames.add(entryName)) {
                        entryName = "${idx + 1}_$entryName"
                    }
                    zos.putNextEntry(ZipEntry(entryName))
                    tmpOut.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                } finally {
                    tmpOut.delete()
                }
            }
        }
        outputZip
    }
}

package com.example.scanner.perspective

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanQuad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PerspectiveTransformEngine {

    /**
     * Loads a raw captured/picked image, corrects EXIF orientation, applies manual rotation,
     * and caps the long side at maxDimension (default 4000px) to avoid OOM.
     */
    suspend fun loadOrientedBitmap(
        file: File,
        userRotationDegrees: Int = 0,
        maxDimension: Int = 4000
    ): Bitmap = withContext(Dispatchers.IO) {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val rawMax = max(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (rawMax / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: throw IllegalStateException("Could not decode captured image.")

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
        val extraRot = ((userRotationDegrees % 360) + 360) % 360
        if (extraRot != 0) {
            matrix.postRotate(extraRot.toFloat())
        }

        var oriented = if (matrix.isIdentity) {
            decoded
        } else {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        }

        val longSide = max(oriented.width, oriented.height)
        if (longSide > maxDimension) {
            val scale = maxDimension.toFloat() / longSide
            val nw = (oriented.width * scale).roundToInt().coerceAtLeast(1)
            val nh = (oriented.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, nw, nh, true)
            if (scaled !== oriented) oriented.recycle()
            oriented = scaled
        }
        oriented
    }

    /**
     * Rotates a normalized ScanQuad clockwise by 90 degrees so corners stay aligned when user rotates preview.
     */
    fun rotateQuad90Cw(quad: ScanQuad): ScanQuad {
        fun rot(c: ScanCorner): ScanCorner = ScanCorner(x = 1f - c.y, y = c.x)
        return ScanQuad.fromUnordered(quad.asList().map(::rot))
    }

    /**
     * Runs perspective warp from normalized quad onto a flat rectangle with aspect ratio computed from
     * real edge lengths or forced aspect preset.
     */
    suspend fun warpPerspective(
        sourceBitmap: Bitmap,
        quad: ScanQuad,
        aspectPreset: AspectPreset = AspectPreset.AUTO,
        maxOutputLongSide: Int = 3600
    ): Bitmap = withContext(Dispatchers.Default) {
        val sw = sourceBitmap.width
        val sh = sourceBitmap.height

        val tlX = quad.topLeft.x * (sw - 1)
        val tlY = quad.topLeft.y * (sh - 1)
        val trX = quad.topRight.x * (sw - 1)
        val trY = quad.topRight.y * (sh - 1)
        val brX = quad.bottomRight.x * (sw - 1)
        val brY = quad.bottomRight.y * (sh - 1)
        val blX = quad.bottomLeft.x * (sw - 1)
        val blY = quad.bottomLeft.y * (sh - 1)

        val topWidth = hypot(trX - tlX, trY - tlY)
        val bottomWidth = hypot(brX - blX, brY - blY)
        val leftHeight = hypot(blX - tlX, blY - tlY)
        val rightHeight = hypot(brX - trX, brY - trY)

        var dstW = max(topWidth, bottomWidth).roundToInt().coerceAtLeast(64)
        var dstH = max(leftHeight, rightHeight).roundToInt().coerceAtLeast(64)

        val presetRatio = aspectPreset.ratioWidthOverHeight
        if (presetRatio != null) {
            // Preserve landscape vs portrait orientation of the scanned quad if appropriate
            val effectiveRatio = if (dstW > dstH && presetRatio < 1f) {
                1f / presetRatio
            } else if (dstH > dstW && presetRatio > 1f) {
                1f / presetRatio
            } else {
                presetRatio
            }
            val area = dstW.toDouble() * dstH.toDouble()
            dstW = kotlin.math.sqrt(area * effectiveRatio).roundToInt().coerceAtLeast(64)
            dstH = (dstW / effectiveRatio).roundToInt().coerceAtLeast(64)
        }

        val longSide = max(dstW, dstH)
        if (longSide > maxOutputLongSide) {
            val scale = maxOutputLongSide.toFloat() / longSide
            dstW = (dstW * scale).roundToInt().coerceAtLeast(64)
            dstH = (dstH * scale).roundToInt().coerceAtLeast(64)
        }

        // Compute homography H mapping destination rect (0..dstW-1, 0..dstH-1) -> source quad
        val dstPts = arrayOf(
            doubleArrayOf(0.0, 0.0),
            doubleArrayOf((dstW - 1).toDouble(), 0.0),
            doubleArrayOf((dstW - 1).toDouble(), (dstH - 1).toDouble()),
            doubleArrayOf(0.0, (dstH - 1).toDouble())
        )
        val srcPts = arrayOf(
            doubleArrayOf(tlX.toDouble(), tlY.toDouble()),
            doubleArrayOf(trX.toDouble(), trY.toDouble()),
            doubleArrayOf(brX.toDouble(), brY.toDouble()),
            doubleArrayOf(blX.toDouble(), blY.toDouble())
        )

        val h = solveHomography(dstPts, srcPts)
        val h0 = h[0]; val h1 = h[1]; val h2 = h[2]
        val h3 = h[3]; val h4 = h[4]; val h5 = h[5]
        val h6 = h[6]; val h7 = h[7]

        val srcPixels = IntArray(sw * sh)
        sourceBitmap.getPixels(srcPixels, 0, sw, 0, 0, sw, sh)
        val dstPixels = IntArray(dstW * dstH)

        val maxSx = sw - 1.001
        val maxSy = sh - 1.001

        for (y in 0 until dstH) {
            if ((y and 63) == 0) coroutineContext.ensureActive()
            val rowOffset = y * dstW
            val hy1 = h1 * y + h2
            val hy4 = h4 * y + h5
            val hy7 = h7 * y + 1.0

            for (x in 0 until dstW) {
                val denom = h6 * x + hy7
                val invD = if (abs(denom) < 1e-8) 1.0 else 1.0 / denom
                val sx = ((h0 * x + hy1) * invD).coerceIn(0.0, maxSx)
                val sy = ((h3 * x + hy4) * invD).coerceIn(0.0, maxSy)

                val x0 = sx.toInt()
                val y0 = sy.toInt()
                val fx = (sx - x0).toFloat()
                val fy = (sy - y0).toFloat()
                val invFx = 1f - fx
                val invFy = 1f - fy

                val i00 = y0 * sw + x0
                val p00 = srcPixels[i00]
                val p10 = srcPixels[i00 + 1]
                val p01 = srcPixels[i00 + sw]
                val p11 = srcPixels[i00 + sw + 1]

                val w00 = invFx * invFy
                val w10 = fx * invFy
                val w01 = invFx * fy
                val w11 = fx * fy

                val r = (Color.red(p00) * w00 + Color.red(p10) * w10 + Color.red(p01) * w01 + Color.red(p11) * w11).toInt()
                val g = (Color.green(p00) * w00 + Color.green(p10) * w10 + Color.green(p01) * w01 + Color.green(p11) * w11).toInt()
                val b = (Color.blue(p00) * w00 + Color.blue(p10) * w10 + Color.blue(p01) * w01 + Color.blue(p11) * w11).toInt()

                dstPixels[rowOffset + x] = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
            }
        }

        Bitmap.createBitmap(dstPixels, dstW, dstH, Bitmap.Config.ARGB_8888)
    }

    /**
     * Detects and corrects small document tilt angles (-7 deg .. +7 deg) using horizontal line projection variance.
     */
    suspend fun deskewSmallAngle(bitmap: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val longSide = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scale = min(1f, 280f / longSide)
        val sw = (bitmap.width * scale).roundToInt().coerceAtLeast(32)
        val sh = (bitmap.height * scale).roundToInt().coerceAtLeast(32)
        val small = Bitmap.createScaledBitmap(bitmap, sw, sh, true)
        val pixels = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        small.recycle()

        // Binary text ink mask (darker than local average)
        val dark = BooleanArray(sw * sh)
        for (i in pixels.indices) {
            val c = pixels[i]
            val luma = (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8
            dark[i] = luma < 145
        }

        var bestAngle = 0f
        var bestVariance = -1.0
        val angles = listOf(-6f, -4.5f, -3f, -2f, -1f, 0f, 1f, 2f, 3f, 4.5f, 6f)
        val cx = sw / 2f
        val cy = sh / 2f

        for (deg in angles) {
            coroutineContext.ensureActive()
            val rad = Math.toRadians(deg.toDouble())
            val sinA = kotlin.math.sin(rad)
            val cosA = kotlin.math.cos(rad)
            val rowCounts = IntArray(sh)
            for (y in 2 until sh - 2) {
                for (x in 2 until sw - 2) {
                    if (dark[y * sw + x]) {
                        val ny = ((x - cx) * sinA + (y - cy) * cosA + cy).roundToInt()
                        if (ny in 0 until sh) rowCounts[ny]++
                    }
                }
            }
            val mean = rowCounts.average()
            var varSum = 0.0
            for (cnt in rowCounts) {
                val d = cnt - mean
                varSum += d * d
            }
            if (varSum > bestVariance) {
                bestVariance = varSum
                bestAngle = deg
            }
        }

        if (abs(bestAngle) < 0.8f) return@withContext bitmap

        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val m = Matrix().apply {
            postRotate(bestAngle, bitmap.width / 2f, bitmap.height / 2f)
        }
        canvas.drawBitmap(bitmap, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        out
    }

    private fun solveHomography(
        fromPts: Array<DoubleArray>,
        toPts: Array<DoubleArray>
    ): DoubleArray {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val sx = fromPts[i][0]
            val sy = fromPts[i][1]
            val dx = toPts[i][0]
            val dy = toPts[i][1]

            val r1 = 2 * i
            a[r1][0] = sx; a[r1][1] = sy; a[r1][2] = 1.0
            a[r1][3] = 0.0; a[r1][4] = 0.0; a[r1][5] = 0.0
            a[r1][6] = -dx * sx; a[r1][7] = -dx * sy; a[r1][8] = dx

            val r2 = 2 * i + 1
            a[r2][0] = 0.0; a[r2][1] = 0.0; a[r2][2] = 0.0
            a[r2][3] = sx; a[r2][4] = sy; a[r2][5] = 1.0
            a[r2][6] = -dy * sx; a[r2][7] = -dy * sy; a[r2][8] = dy
        }

        // Gaussian elimination with partial pivoting
        for (col in 0 until 8) {
            var pivotRow = col
            var maxVal = abs(a[col][col])
            for (r in col + 1 until 8) {
                val v = abs(a[r][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = r
                }
            }
            if (pivotRow != col) {
                val tmp = a[col]
                a[col] = a[pivotRow]
                a[pivotRow] = tmp
            }
            val pivot = a[col][col]
            if (abs(pivot) < 1e-12) continue
            for (k in col..8) a[col][k] /= pivot
            for (r in 0 until 8) {
                if (r != col) {
                    val factor = a[r][col]
                    for (k in col..8) {
                        a[r][k] -= factor * a[col][k]
                    }
                }
            }
        }
        return DoubleArray(8) { i -> a[i][8] }
    }
}

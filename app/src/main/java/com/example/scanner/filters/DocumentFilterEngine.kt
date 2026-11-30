package com.example.scanner.filters

import android.graphics.Bitmap
import android.graphics.Color
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class DocumentFilterEngine {

    /**
     * Applies preset filter + manual adjustments (brightness, contrast, sharpness, shadow removal, denoise).
     * Runs on preview-size (~960px) during editing for responsiveness, or full-res during final export.
     */
    suspend fun applyFilters(
        source: Bitmap,
        params: ScanFilterParams
    ): Bitmap = withContext(Dispatchers.Default) {
        if (params.filterType == ScanFilterType.ORIGINAL &&
            params.brightness == 0f &&
            params.contrast == 1f &&
            params.sharpness == 0f &&
            !params.denoise
        ) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val w = source.width
        val h = source.height
        val n = w * h
        val pixels = IntArray(n)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var workPixels = pixels

        // Optional light denoise (3x3 edge-aware smoothing)
        if (params.denoise || params.filterType == ScanFilterType.SOFT) {
            workPixels = edgeSafeDenoise3x3(workPixels, w, h)
        }

        // Split RGB channels
        val rArr = IntArray(n)
        val gArr = IntArray(n)
        val bArr = IntArray(n)
        val luma = IntArray(n)
        for (i in 0 until n) {
            val c = workPixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            rArr[i] = r
            gArr[i] = g
            bArr[i] = b
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        // Shadow removal strength depending on preset + slider
        val effectiveShadowStrength = when (params.filterType) {
            ScanFilterType.ORIGINAL, ScanFilterType.PHOTO -> 0f
            ScanFilterType.AUTO_ENHANCE -> params.shadowRemoval.coerceIn(0f, 1f)
            ScanFilterType.MAGIC_COLOR -> max(0.55f, params.shadowRemoval)
            ScanFilterType.BW_DOCUMENT -> max(0.75f, params.shadowRemoval)
            ScanFilterType.GRAYSCALE -> params.shadowRemoval * 0.6f
            ScanFilterType.LIGHTEN -> params.shadowRemoval * 0.5f
            ScanFilterType.SOFT -> params.shadowRemoval * 0.4f
        }

        if (effectiveShadowStrength > 0.02f) {
            coroutineContext.ensureActive()
            val radius = (max(w, h) / 24).coerceIn(12, 56)
            val bgLuma = integralBoxBlur(luma, w, h, radius)
            val bgR = integralBoxBlur(rArr, w, h, radius)
            val bgG = integralBoxBlur(gArr, w, h, radius)
            val bgB = integralBoxBlur(bArr, w, h, radius)

            for (i in 0 until n) {
                if ((i and 65535) == 0) coroutineContext.ensureActive()
                val br = bgR[i].coerceAtLeast(40)
                val bg = bgG[i].coerceAtLeast(40)
                val bb = bgB[i].coerceAtLeast(40)
                val bl = bgLuma[i].coerceAtLeast(40)

                // Normalize illumination toward crisp white paper (246)
                val normR = ((rArr[i] * 246f) / br).coerceIn(0f, 255f)
                val normG = ((gArr[i] * 246f) / bg).coerceIn(0f, 255f)
                val normB = ((bArr[i] * 246f) / bb).coerceIn(0f, 255f)

                rArr[i] = (rArr[i] + (normR - rArr[i]) * effectiveShadowStrength).roundToInt().coerceIn(0, 255)
                gArr[i] = (gArr[i] + (normG - gArr[i]) * effectiveShadowStrength).roundToInt().coerceIn(0, 255)
                bArr[i] = (bArr[i] + (normB - bArr[i]) * effectiveShadowStrength).roundToInt().coerceIn(0, 255)
                luma[i] = ((luma[i] + ((luma[i] * 246f / bl).coerceIn(0f, 255f) - luma[i]) * effectiveShadowStrength))
                    .roundToInt().coerceIn(0, 255)
            }
        }

        // Preset-specific color/tone pass
        when (params.filterType) {
            ScanFilterType.BW_DOCUMENT -> {
                coroutineContext.ensureActive()
                val radius = (max(w, h) / 36).coerceIn(10, 32)
                val localMean = integralBoxBlur(luma, w, h, radius)
                // Clean adaptive document binarization + soft anti-aliased transition
                val cOffset = 14f + (1f - params.contrast) * 12f
                for (i in 0 until n) {
                    val threshold = localMean[i] - cOffset
                    val diff = luma[i] - threshold
                    val v = when {
                        diff >= 10f -> 255
                        diff <= -10f -> 18
                        else -> (18 + ((diff + 10f) / 20f) * 237f).roundToInt().coerceIn(0, 255)
                    }
                    rArr[i] = v
                    gArr[i] = v
                    bArr[i] = v
                }
            }
            ScanFilterType.GRAYSCALE -> {
                val (low, high) = findPercentiles(luma, 0.02f, 0.96f)
                val span = (high - low).coerceAtLeast(20).toFloat()
                for (i in 0 until n) {
                    val stretched = (((luma[i] - low) / span) * 255f).roundToInt().coerceIn(0, 255)
                    rArr[i] = stretched
                    gArr[i] = stretched
                    bArr[i] = stretched
                }
            }
            ScanFilterType.AUTO_ENHANCE -> {
                val (low, high) = findPercentiles(luma, 0.02f, 0.94f)
                val span = (high - low).coerceAtLeast(30).toFloat()
                for (i in 0 until n) {
                    rArr[i] = (((rArr[i] - low) / span) * 255f).roundToInt().coerceIn(0, 255)
                    gArr[i] = (((gArr[i] - low) / span) * 255f).roundToInt().coerceIn(0, 255)
                    bArr[i] = (((bArr[i] - low) / span) * 255f).roundToInt().coerceIn(0, 255)
                }
            }
            ScanFilterType.MAGIC_COLOR -> {
                val (low, high) = findPercentiles(luma, 0.03f, 0.91f)
                val span = (high - low).coerceAtLeast(30).toFloat()
                for (i in 0 until n) {
                    var r = ((rArr[i] - low) / span) * 255f
                    var g = ((gArr[i] - low) / span) * 255f
                    var b = ((bArr[i] - low) / span) * 255f
                    val avg = (r + g + b) / 3f
                    // Boost color saturation on colored ink/stamps while keeping near-white paper crisp
                    val satBoost = if (avg > 215f) 1.0f else 1.45f
                    r = avg + (r - avg) * satBoost
                    g = avg + (g - avg) * satBoost
                    b = avg + (b - avg) * satBoost
                    rArr[i] = r.roundToInt().coerceIn(0, 255)
                    gArr[i] = g.roundToInt().coerceIn(0, 255)
                    bArr[i] = b.roundToInt().coerceIn(0, 255)
                }
            }
            ScanFilterType.LIGHTEN -> {
                val gamma = 0.72f
                val lut = IntArray(256) { v ->
                    ((v / 255f).pow(gamma) * 255f).roundToInt().coerceIn(0, 255)
                }
                for (i in 0 until n) {
                    rArr[i] = lut[rArr[i]]
                    gArr[i] = lut[gArr[i]]
                    bArr[i] = lut[bArr[i]]
                }
            }
            ScanFilterType.SOFT -> {
                for (i in 0 until n) {
                    // Gently lift shadows and soften harsh highlights
                    rArr[i] = (14 + rArr[i] * 0.94f).roundToInt().coerceIn(0, 255)
                    gArr[i] = (14 + gArr[i] * 0.94f).roundToInt().coerceIn(0, 255)
                    bArr[i] = (14 + bArr[i] * 0.94f).roundToInt().coerceIn(0, 255)
                }
            }
            ScanFilterType.PHOTO, ScanFilterType.ORIGINAL -> Unit
        }

        // Manual Brightness & Contrast adjustment
        val brightOffset = params.brightness * 255f
        val contrastMul = if (params.filterType == ScanFilterType.BW_DOCUMENT) 1f else params.contrast
        if (brightOffset != 0f || contrastMul != 1f) {
            val lut = IntArray(256) { v ->
                (((v - 128f) * contrastMul + 128f) + brightOffset).roundToInt().coerceIn(0, 255)
            }
            for (i in 0 until n) {
                rArr[i] = lut[rArr[i]]
                gArr[i] = lut[gArr[i]]
                bArr[i] = lut[bArr[i]]
            }
        }

        // Reassemble pixels
        val outPixels = IntArray(n)
        for (i in 0 until n) {
            outPixels[i] = (0xFF shl 24) or (rArr[i] shl 16) or (gArr[i] shl 8) or bArr[i]
        }

        // Subtle sharpening / manual sharpness (3x3 unsharp mask)
        val effectiveSharp = when (params.filterType) {
            ScanFilterType.ORIGINAL -> params.sharpness * 0.5f
            ScanFilterType.BW_DOCUMENT -> 0f
            else -> params.sharpness
        }
        val finalPixels = if (effectiveSharp > 0.03f) {
            coroutineContext.ensureActive()
            unsharpMask3x3(outPixels, w, h, amount = effectiveSharp * 1.15f)
        } else {
            outPixels
        }

        Bitmap.createBitmap(finalPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * O(1)-per-pixel box blur using summed-area integral table for shadow estimation & adaptive thresholding.
     */
    private fun integralBoxBlur(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val sat = LongArray((w + 1) * (h + 1))
        val stride = w + 1
        for (y in 0 until h) {
            var rowSum = 0L
            val sRow = y * w
            val dRow = (y + 1) * stride
            val pRow = y * stride
            for (x in 0 until w) {
                rowSum += src[sRow + x]
                sat[dRow + x + 1] = sat[pRow + x + 1] + rowSum
            }
        }
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = (y - radius).coerceAtLeast(0)
            val y2 = (y + radius).coerceAtMost(h - 1)
            val dRow = y * w
            val topOff = y1 * stride
            val botOff = (y2 + 1) * stride
            for (x in 0 until w) {
                val x1 = (x - radius).coerceAtLeast(0)
                val x2 = (x + radius).coerceAtMost(w - 1)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = sat[botOff + x2 + 1] - sat[topOff + x2 + 1] - sat[botOff + x1] + sat[topOff + x1]
                dst[dRow + x] = (sum / count).toInt()
            }
        }
        return dst
    }

    private fun findPercentiles(values: IntArray, lowPct: Float, highPct: Float): Pair<Int, Int> {
        val hist = IntArray(256)
        for (v in values) hist[v.coerceIn(0, 255)]++
        val total = values.size
        val lowTarget = (total * lowPct).toInt()
        val highTarget = (total * highPct).toInt()
        var acc = 0
        var lowVal = 0
        var highVal = 255
        var foundLow = false
        for (i in 0..255) {
            acc += hist[i]
            if (!foundLow && acc >= lowTarget) {
                lowVal = i
                foundLow = true
            }
            if (acc >= highTarget) {
                highVal = i
                break
            }
        }
        return lowVal to highVal.coerceAtLeast(lowVal + 16)
    }

    private fun edgeSafeDenoise3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = src[row + x]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                var sumR = cr * 2
                var sumG = cg * 2
                var sumB = cb * 2
                var wSum = 2

                val neighbors = intArrayOf(
                    src[row - w + x], src[row + w + x],
                    src[row + x - 1], src[row + x + 1]
                )
                for (n in neighbors) {
                    val nr = (n shr 16) and 0xFF
                    val ng = (n shr 8) and 0xFF
                    val nb = n and 0xFF
                    // Preserve sharp text edges (only smooth close pixel intensities)
                    if (kotlin.math.abs(nr - cr) + kotlin.math.abs(ng - cg) + kotlin.math.abs(nb - cb) < 42) {
                        sumR += nr
                        sumG += ng
                        sumB += nb
                        wSum += 1
                    }
                }
                dst[row + x] = (0xFF shl 24) or
                    ((sumR / wSum) shl 16) or
                    ((sumG / wSum) shl 8) or
                    (sumB / wSum)
            }
        }
        return dst
    }

    private fun unsharpMask3x3(src: IntArray, w: Int, h: Int, amount: Float): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = src[row + x]
                val top = src[row - w + x]
                val bot = src[row + w + x]
                val left = src[row + x - 1]
                val right = src[row + x + 1]

                val r = ((c shr 16) and 0xFF)
                val g = ((c shr 8) and 0xFF)
                val b = (c and 0xFF)

                val avgR = (((top shr 16) and 0xFF) + ((bot shr 16) and 0xFF) + ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) * 0.25f
                val avgG = (((top shr 8) and 0xFF) + ((bot shr 8) and 0xFF) + ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) * 0.25f
                val avgB = ((top and 0xFF) + (bot and 0xFF) + (left and 0xFF) + (right and 0xFF)) * 0.25f

                val outR = (r + (r - avgR) * amount).roundToInt().coerceIn(0, 255)
                val outG = (g + (g - avgG) * amount).roundToInt().coerceIn(0, 255)
                val outB = (b + (b - avgB) * amount).roundToInt().coerceIn(0, 255)

                dst[row + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        return dst
    }
}

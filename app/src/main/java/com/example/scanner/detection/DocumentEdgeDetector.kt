package com.example.scanner.detection

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageProxy
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class EdgeDetectionResult(
    val quad: ScanQuad?,
    val areaFraction: Float,
    val isLowLight: Boolean,
    val objectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val objectConfidence: Float = 0f,
    val analysisAspectRatio: Float? = null
)

class DocumentEdgeDetector {

    private var smoothedQuad: ScanQuad? = null
    private var stableFrames = 0

    fun resetTracking() {
        smoothedQuad = null
        stableFrames = 0
    }

    /**
     * Extracts downscaled upright grayscale buffer directly from CameraX YUV_420_888 Y-plane
     * and runs multi-cue edge detection + object identification.
     */
    fun detectFromImageProxy(
        imageProxy: ImageProxy,
        isFrontCamera: Boolean = false,
        forcedType: ScanObjectType? = null
    ): EdgeDetectionResult {
        val plane = imageProxy.planes.firstOrNull()
            ?: return EdgeDetectionResult(null, 0f, false)
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val srcW = imageProxy.width
        val srcH = imageProxy.height
        val rotation = imageProxy.imageInfo.rotationDegrees

        val targetLong = 260
        val scale = targetLong.toFloat() / max(srcW, srcH).coerceAtLeast(1)
        val rawScaledW = (srcW * scale).roundToInt().coerceIn(72, 420)
        val rawScaledH = (srcH * scale).roundToInt().coerceIn(72, 420)

        val outW = if (rotation == 90 || rotation == 270) rawScaledH else rawScaledW
        val outH = if (rotation == 90 || rotation == 270) rawScaledW else rawScaledH
        val gray = IntArray(outW * outH)

        for (oy in 0 until outH) {
            val rowOff = oy * outW
            for (ox in 0 until outW) {
                val (sxNorm, syNorm) = when (rotation) {
                    90 -> oy.toFloat() / outH to 1f - (ox.toFloat() / outW)
                    180 -> 1f - (ox.toFloat() / outW) to 1f - (oy.toFloat() / outH)
                    270 -> 1f - (oy.toFloat() / outH) to ox.toFloat() / outW
                    else -> ox.toFloat() / outW to oy.toFloat() / outH
                }
                val finalXNorm = if (isFrontCamera) 1f - sxNorm else sxNorm
                val srcX = (finalXNorm * (srcW - 1)).roundToInt().coerceIn(0, srcW - 1)
                val srcY = (syNorm * (srcH - 1)).roundToInt().coerceIn(0, srcH - 1)
                val idx = srcY * rowStride + srcX * pixelStride
                val luma = if (idx in 0 until buffer.limit()) (buffer.get(idx).toInt() and 0xFF) else 128
                gray[rowOff + ox] = luma
            }
        }

        val aspect = outW.toFloat() / outH.coerceAtLeast(1)
        return detectFromGrayBuffer(
            gray = gray,
            w = outW,
            h = outH,
            rgbPixels = null,
            forcedType = forcedType
        ).copy(analysisAspectRatio = aspect)
    }

    suspend fun detectFromBitmap(
        bitmap: Bitmap,
        forcedType: ScanObjectType? = null
    ): EdgeDetectionResult = withContext(Dispatchers.Default) {
        val longSide = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val targetLong = 340
        val scale = min(1f, targetLong.toFloat() / longSide)
        val w = (bitmap.width * scale).roundToInt().coerceIn(64, 420)
        val h = (bitmap.height * scale).roundToInt().coerceIn(64, 420)

        val scaled = if (bitmap.width != w || bitmap.height != h) {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        } else bitmap

        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            gray[i] = (r * 77 + g * 150 + b * 29) shr 8
        }
        detectFromGrayBuffer(
            gray = gray,
            w = w,
            h = h,
            rgbPixels = pixels,
            forcedType = forcedType
        ).copy(analysisAspectRatio = w.toFloat() / h.coerceAtLeast(1))
    }

    /**
     * Smooths live detected quad across frames to eliminate jitter and tracks stability for auto-capture.
     * Returns (smoothedQuad, stabilityFramesCount).
     */
    fun updateSmoothedQuad(detected: ScanQuad?): Pair<ScanQuad?, Int> {
        if (detected == null) {
            stableFrames = (stableFrames - 2).coerceAtLeast(0)
            if (stableFrames == 0) smoothedQuad = null
            return smoothedQuad to stableFrames
        }
        val prev = smoothedQuad
        if (prev == null) {
            smoothedQuad = detected
            stableFrames = 1
            return detected to stableFrames
        }

        val delta = maxOf(
            dist(prev.topLeft, detected.topLeft),
            dist(prev.topRight, detected.topRight),
            dist(prev.bottomRight, detected.bottomRight),
            dist(prev.bottomLeft, detected.bottomLeft)
        )

        if (delta > 0.28f) {
            smoothedQuad = detected
            stableFrames = 1
            return detected to stableFrames
        }

        val alpha = 0.36f
        val next = ScanQuad(
            topLeft = lerp(prev.topLeft, detected.topLeft, alpha),
            topRight = lerp(prev.topRight, detected.topRight, alpha),
            bottomRight = lerp(prev.bottomRight, detected.bottomRight, alpha),
            bottomLeft = lerp(prev.bottomLeft, detected.bottomLeft, alpha)
        )
        smoothedQuad = next
        if (delta < 0.032f) {
            stableFrames += 1
        } else {
            stableFrames = (stableFrames - 1).coerceAtLeast(1)
        }
        return next to stableFrames
    }

    /**
     * Snap-to-edge magnetic refinement for Crop Review corner dragging.
     */
    suspend fun snapCornerToStrongestEdge(
        bitmap: Bitmap,
        normX: Float,
        normY: Float
    ): ScanCorner = withContext(Dispatchers.Default) {
        val longSide = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scale = min(1f, 480f / longSide)
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(32)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(32)
        val small = if (bitmap.width != w || bitmap.height != h) {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        } else bitmap

        val cx = (normX * (w - 1)).roundToInt().coerceIn(2, w - 3)
        val cy = (normY * (h - 1)).roundToInt().coerceIn(2, h - 3)
        val radius = max(6, (min(w, h) * 0.035f).roundToInt())

        var bestX = cx
        var bestY = cy
        var bestScore = 0

        val minX = (cx - radius).coerceIn(2, w - 3)
        val maxX = (cx + radius).coerceIn(2, w - 3)
        val minY = (cy - radius).coerceIn(2, h - 3)
        val maxY = (cy + radius).coerceIn(2, h - 3)

        fun lumaAt(px: Int, py: Int): Int {
            val c = small.getPixel(px, py)
            return (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8
        }

        for (y in minY..maxY) {
            for (x in minX..maxX) {
                val gx = abs(lumaAt(x + 1, y) - lumaAt(x - 1, y))
                val gy = abs(lumaAt(x, y + 1) - lumaAt(x, y - 1))
                val cornerScore = min(gx, gy) * 2 + gx + gy
                if (cornerScore > bestScore) {
                    bestScore = cornerScore
                    bestX = x
                    bestY = y
                }
            }
        }
        if (small !== bitmap) small.recycle()

        if (bestScore > 95) {
            ScanCorner(bestX.toFloat() / (w - 1), bestY.toFloat() / (h - 1))
        } else {
            ScanCorner(normX.coerceIn(0f, 1f), normY.coerceIn(0f, 1f))
        }
    }

    /**
     * Multi-cue document/book/ID-card edge detector & classifier on upright gray/RGB buffers.
     * Public so JVM tests can validate behavior directly without Android camera hardware.
     */
    fun detectFromGrayBuffer(
        gray: IntArray,
        w: Int,
        h: Int,
        rgbPixels: IntArray? = null,
        forcedType: ScanObjectType? = null
    ): EdgeDetectionResult {
        if (w < 32 || h < 32 || gray.size < w * h) {
            return EdgeDetectionResult(null, 0f, false)
        }

        // Average brightness for low-light guidance
        var lumaSum = 0L
        var lumaCount = 0
        for (i in gray.indices step 4) {
            lumaSum += gray[i]
            lumaCount++
        }
        val avgLuma = lumaSum.toFloat() / lumaCount.coerceAtLeast(1)
        val isLowLight = avgLuma < 52f

        // 1. Separable 5x5 Gaussian blur suppresses glare texture, halftone dots, and interior micro-print
        val blurred = gaussianBlur5x5(gray, w, h)

        // 2. Directional Sobel gradients (gx, gy, mag)
        val n = w * h
        val gxArr = IntArray(n)
        val gyArr = IntArray(n)
        val mag = IntArray(n)
        val magHist = IntArray(1024)
        var interiorCount = 0

        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val tl = blurred[row - w + x - 1]
                val tc = blurred[row - w + x]
                val tr = blurred[row - w + x + 1]
                val ml = blurred[row + x - 1]
                val mr = blurred[row + x + 1]
                val bl = blurred[row + w + x - 1]
                val bc = blurred[row + w + x]
                val br = blurred[row + w + x + 1]

                val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
                val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                val g = abs(gx) + abs(gy)
                val idx = row + x
                gxArr[idx] = gx
                gyArr[idx] = gy
                mag[idx] = g
                magHist[g.coerceIn(0, 1023)]++
                interiorCount++
            }
        }

        val softThresh = max(32, percentileFromHist(magHist, interiorCount, 0.72f))
        val strongThresh = max(54, percentileFromHist(magHist, interiorCount, 0.85f))

        val candidates = ArrayList<ScanQuad>(24)

        // Cue A1: Soft edge mask -> top 4 components
        val softMask = BooleanArray(n)
        val strongMask = BooleanArray(n)
        for (y in 3 until h - 3) {
            val row = y * w
            for (x in 3 until w - 3) {
                val m = mag[row + x]
                if (m >= softThresh) softMask[row + x] = true
                if (m >= strongThresh) strongMask[row + x] = true
            }
        }
        collectQuadsFromMask(morphClose3x3(softMask, w, h), w, h, 0.055f, 4, candidates)
        collectQuadsFromMask(morphClose5x5(strongMask, w, h), w, h, 0.055f, 4, candidates)

        // Cue B: Rim-contrast foreground mask (both crisp Otsu & soft Otsu/2 so darker ID headers / book bands stay whole)
        val fgDiff = computeRimContrastDiff(blurred, rgbPixels, w, h)
        val fgThresh = max(18, computeOtsuThreshold(fgDiff))
        val softFgThresh = max(20, (fgThresh * 0.48f).roundToInt())
        val fgMask = BooleanArray(n)
        val softFgMask = BooleanArray(n)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val d = fgDiff[row + x]
                if (d >= fgThresh) fgMask[row + x] = true
                if (d >= softFgThresh) softFgMask[row + x] = true
            }
        }
        collectQuadsFromMask(morphClose5x5(fgMask, w, h), w, h, 0.055f, 3, candidates)
        collectQuadsFromMask(morphClose5x5(softFgMask, w, h), w, h, 0.055f, 3, candidates)

        // Cue C: Dual-polarity Otsu luminance segmentation (light paper OR dark book/ID on desk)
        val otsu = computeOtsuThreshold(blurred)
        val brightMask = BooleanArray(n)
        val darkMask = BooleanArray(n)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val v = blurred[row + x]
                brightMask[row + x] = v >= otsu
                darkMask[row + x] = v <= otsu
            }
        }
        collectQuadsFromMask(morphClose3x3(brightMask, w, h), w, h, 0.06f, 3, candidates)
        collectQuadsFromMask(morphClose3x3(darkMask, w, h), w, h, 0.06f, 3, candidates)

        // Cue D: Outer-first edge projection rectangle & fitted border lines (immune to broken edges & inner graphics)
        extractProjectionCandidates(gxArr, gyArr, w, h, candidates)

        // Deduplicate & score all candidates
        val unique = deduplicateQuads(candidates)
        var bestQuad: ScanQuad? = null
        var bestScore = Float.NEGATIVE_INFINITY

        for (q in unique) {
            val score = scoreQuad(q, blurred, gxArr, gyArr, mag, fgDiff, w, h)
            if (score > bestScore) {
                bestScore = score
                bestQuad = q
            }
        }

        if (bestQuad == null || bestScore < 0.34f) {
            return EdgeDetectionResult(
                quad = null,
                areaFraction = 0f,
                isLowLight = isLowLight,
                objectType = forcedType ?: ScanObjectType.UNKNOWN,
                objectConfidence = 0f
            )
        }

        val areaFrac = quadAreaNormalized(bestQuad)
        val (objType, confidence) = if (forcedType != null) {
            forcedType to 1f
        } else {
            classifyDetectedObject(
                quad = bestQuad,
                areaFrac = areaFrac,
                gray = gray,
                mag = mag,
                rgbPixels = rgbPixels,
                w = w,
                h = h
            )
        }

        return EdgeDetectionResult(
            quad = bestQuad,
            areaFraction = areaFrac,
            isLowLight = isLowLight,
            objectType = objType,
            objectConfidence = confidence
        )
    }

    private fun computeRimContrastDiff(
        blurredGray: IntArray,
        rgbPixels: IntArray?,
        w: Int,
        h: Int
    ): IntArray {
        val marginX = max(3, (w * 0.055f).roundToInt())
        val marginY = max(3, (h * 0.055f).roundToInt())
        val rimLuma = IntArray(w * h)
        var count = 0
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L

        for (y in 0 until h) {
            val row = y * w
            val inY = y < marginY || y >= h - marginY
            for (x in 0 until w) {
                if (inY || x < marginX || x >= w - marginX) {
                    val idx = row + x
                    rimLuma[count++] = blurredGray[idx]
                    if (rgbPixels != null) {
                        val c = rgbPixels[idx]
                        rSum += (c shr 16) and 0xFF
                        gSum += (c shr 8) and 0xFF
                        bSum += c and 0xFF
                    }
                }
            }
        }
        val sampleCount = count.coerceAtLeast(1)
        val bgLuma = medianSample(rimLuma, sampleCount)
        val bgR = (rSum / sampleCount).toInt()
        val bgG = (gSum / sampleCount).toInt()
        val bgB = (bSum / sampleCount).toInt()

        val diff = IntArray(w * h)
        if (rgbPixels != null) {
            for (i in diff.indices) {
                val c = rgbPixels[i]
                val dr = abs(((c shr 16) and 0xFF) - bgR)
                val dg = abs(((c shr 8) and 0xFF) - bgG)
                val db = abs((c and 0xFF) - bgB)
                val dl = abs(blurredGray[i] - bgLuma)
                diff[i] = max(dl, (dr + dg + db) / 3).coerceIn(0, 255)
            }
        } else {
            for (i in diff.indices) {
                diff[i] = abs(blurredGray[i] - bgLuma).coerceIn(0, 255)
            }
        }
        return diff
    }

    private fun medianSample(arr: IntArray, len: Int): Int {
        if (len <= 0) return 128
        val hist = IntArray(256)
        for (i in 0 until len) hist[arr[i].coerceIn(0, 255)]++
        val target = len / 2
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return 128
    }

    private fun extractProjectionCandidates(
        gxArr: IntArray,
        gyArr: IntArray,
        w: Int,
        h: Int,
        out: MutableList<ScanQuad>
    ) {
        val colEnergy = FloatArray(w)
        val rowEnergy = FloatArray(h)
        val xPad = max(3, (w * 0.03f).roundToInt())
        val yPad = max(3, (h * 0.03f).roundToInt())

        for (y in yPad until h - yPad) {
            val row = y * w
            var rSum = 0f
            for (x in xPad until w - xPad) {
                val ax = abs(gxArr[row + x]).toFloat()
                val ay = abs(gyArr[row + x]).toFloat()
                colEnergy[x] += ax
                rSum += ay
            }
            rowEnergy[y] = rSum
        }

        val colSmooth = boxSmooth1D(colEnergy, 2)
        val rowSmooth = boxSmooth1D(rowEnergy, 2)

        val lx = findOuterPeak(colSmooth, 2, (w * 0.44f).roundToInt(), fromStart = true) ?: return
        val rx = findOuterPeak(colSmooth, (w * 0.56f).roundToInt(), w - 3, fromStart = false) ?: return
        val ty = findOuterPeak(rowSmooth, 2, (h * 0.44f).roundToInt(), fromStart = true) ?: return
        val by = findOuterPeak(rowSmooth, (h * 0.56f).roundToInt(), h - 3, fromStart = false) ?: return

        if (rx - lx < w * 0.14f || by - ty < h * 0.14f) return

        // Axis-aligned projection box
        val rectQuad = ScanQuad(
            topLeft = ScanCorner(lx.toFloat() / (w - 1), ty.toFloat() / (h - 1)),
            topRight = ScanCorner(rx.toFloat() / (w - 1), ty.toFloat() / (h - 1)),
            bottomRight = ScanCorner(rx.toFloat() / (w - 1), by.toFloat() / (h - 1)),
            bottomLeft = ScanCorner(lx.toFloat() / (w - 1), by.toFloat() / (h - 1))
        )
        if (isValidConvexQuad(rectQuad)) out.add(rectQuad)

        // Tilted line-intersection refinement within +-4% bands around each projected edge
        val bandX = max(4, (w * 0.045f).roundToInt())
        val bandY = max(4, (h * 0.045f).roundToInt())

        val topLine = fitHorizontalEdgeLine(gyArr, w, h, lx, rx, ty, bandY)
        val botLine = fitHorizontalEdgeLine(gyArr, w, h, lx, rx, by, bandY)
        val leftLine = fitVerticalEdgeLine(gxArr, w, h, ty, by, lx, bandX)
        val rightLine = fitVerticalEdgeLine(gxArr, w, h, ty, by, rx, bandX)

        if (topLine != null && botLine != null && leftLine != null && rightLine != null) {
            val tl = intersectHV(topLine, leftLine, w, h)
            val tr = intersectHV(topLine, rightLine, w, h)
            val br = intersectHV(botLine, rightLine, w, h)
            val bl = intersectHV(botLine, leftLine, w, h)
            if (tl != null && tr != null && br != null && bl != null) {
                val fitted = ScanQuad.fromUnordered(listOf(tl, tr, br, bl))
                if (isValidConvexQuad(fitted)) out.add(fitted)
            }
        }
    }

    private fun boxSmooth1D(arr: FloatArray, radius: Int): FloatArray {
        val out = FloatArray(arr.size)
        for (i in arr.indices) {
            var s = 0f
            var c = 0
            val a = (i - radius).coerceAtLeast(0)
            val b = (i + radius).coerceAtMost(arr.lastIndex)
            for (k in a..b) {
                s += arr[k]
                c++
            }
            out[i] = s / c.coerceAtLeast(1)
        }
        return out
    }

    private fun findOuterPeak(
        energy: FloatArray,
        startIdx: Int,
        endIdx: Int,
        fromStart: Boolean
    ): Int? {
        if (endIdx <= startIdx + 2) return null
        var globalMax = 0f
        var maxPos = startIdx
        for (i in startIdx..endIdx) {
            if (energy[i] > globalMax) {
                globalMax = energy[i]
                maxPos = i
            }
        }
        if (globalMax <= 1f) return null

        // Scan inward from outer perimeter so a strong exterior border beats taller interior clutter
        val threshold = globalMax * 0.36f
        val range = if (fromStart) (startIdx + 1 until endIdx) else (endIdx - 1 downTo startIdx + 1)
        for (i in range) {
            val cur = energy[i]
            if (cur >= threshold && cur >= energy[i - 1] && cur >= energy[i + 1]) {
                // Step up within +-3 bins to hit the crisp local center of the border
                var best = i
                var bestVal = cur
                val lo = max(startIdx, i - 3)
                val hi = min(endIdx, i + 3)
                for (k in lo..hi) {
                    if (energy[k] > bestVal) {
                        bestVal = energy[k]
                        best = k
                    }
                }
                return best
            }
        }
        return maxPos
    }

    // Line: y = slope * x + intercept
    private fun fitHorizontalEdgeLine(
        gyArr: IntArray,
        w: Int,
        h: Int,
        xStart: Int,
        xEnd: Int,
        approxY: Int,
        band: Int
    ): Pair<Float, Float>? {
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        val xA = (xStart + (xEnd - xStart) * 0.1f).roundToInt().coerceIn(2, w - 3)
        val xB = (xEnd - (xEnd - xStart) * 0.1f).roundToInt().coerceIn(xA + 2, w - 3)
        val step = max(1, (xB - xA) / 24)
        for (x in xA..xB step step) {
            var bestY = approxY
            var bestG = 0
            val yLo = (approxY - band).coerceIn(2, h - 3)
            val yHi = (approxY + band).coerceIn(2, h - 3)
            for (y in yLo..yHi) {
                val g = abs(gyArr[y * w + x])
                if (g > bestG) {
                    bestG = g
                    bestY = y
                }
            }
            if (bestG >= 28) {
                xs.add(x.toFloat())
                ys.add(bestY.toFloat())
            }
        }
        if (xs.size < 4) return null
        return fitRobustLine(xs, ys)
    }

    // Line: x = slope * y + intercept
    private fun fitVerticalEdgeLine(
        gxArr: IntArray,
        w: Int,
        h: Int,
        yStart: Int,
        yEnd: Int,
        approxX: Int,
        band: Int
    ): Pair<Float, Float>? {
        val ys = ArrayList<Float>()
        val xs = ArrayList<Float>()
        val yA = (yStart + (yEnd - yStart) * 0.1f).roundToInt().coerceIn(2, h - 3)
        val yB = (yEnd - (yEnd - yStart) * 0.1f).roundToInt().coerceIn(yA + 2, h - 3)
        val step = max(1, (yB - yA) / 24)
        for (y in yA..yB step step) {
            var bestX = approxX
            var bestG = 0
            val xLo = (approxX - band).coerceIn(2, w - 3)
            val xHi = (approxX + band).coerceIn(2, w - 3)
            for (x in xLo..xHi) {
                val g = abs(gxArr[y * w + x])
                if (g > bestG) {
                    bestG = g
                    bestX = x
                }
            }
            if (bestG >= 28) {
                ys.add(y.toFloat())
                xs.add(bestX.toFloat())
            }
        }
        if (ys.size < 4) return null
        return fitRobustLine(ys, xs)
    }

    private fun fitRobustLine(indep: List<Float>, dep: List<Float>): Pair<Float, Float> {
        fun ols(mask: BooleanArray?): Pair<Float, Float> {
            var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0; var cnt = 0
            for (i in indep.indices) {
                if (mask != null && !mask[i]) continue
                val x = indep[i].toDouble()
                val y = dep[i].toDouble()
                sx += x; sy += y; sxx += x * x; sxy += x * y; cnt++
            }
            if (cnt < 2) return 0f to (dep.average().toFloat())
            val mx = sx / cnt
            val my = sy / cnt
            val denom = sxx - sx * mx
            val slope = if (abs(denom) < 1e-6) 0.0 else (sxy - sx * my) / denom
            val clampedSlope = slope.coerceIn(-0.45, 0.45)
            val intercept = my - clampedSlope * mx
            return clampedSlope.toFloat() to intercept.toFloat()
        }

        val (s1, b1) = ols(null)
        val res = FloatArray(indep.size) { i -> abs(dep[i] - (s1 * indep[i] + b1)) }
        val sortedRes = res.sorted()
        val cut = max(2.2f, sortedRes[(sortedRes.size * 0.72f).toInt().coerceIn(0, sortedRes.lastIndex)])
        val inliers = BooleanArray(indep.size) { i -> res[i] <= cut }
        return ols(inliers)
    }

    private fun intersectHV(
        hLine: Pair<Float, Float>, // y = a*x + b
        vLine: Pair<Float, Float>, // x = c*y + d
        w: Int,
        h: Int
    ): ScanCorner? {
        val (a, b) = hLine
        val (c, d) = vLine
        val denom = 1f - a * c
        if (abs(denom) < 0.1f) return null
        val y = (a * d + b) / denom
        val x = c * y + d
        if (x < -w * 0.08f || x > w * 1.08f || y < -h * 0.08f || y > h * 1.08f) return null
        return ScanCorner(
            x = (x / (w - 1)).coerceIn(0f, 1f),
            y = (y / (h - 1)).coerceIn(0f, 1f)
        )
    }

    private fun collectQuadsFromMask(
        mask: BooleanArray,
        w: Int,
        h: Int,
        minBboxFraction: Float,
        maxComponents: Int,
        out: MutableList<ScanQuad>
    ) {
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val totalPixels = (w * h).toFloat()

        data class Comp(val bboxArea: Float, val boundary: List<Pair<Int, Int>>)
        val topComps = ArrayList<Comp>(maxComponents + 2)

        for (y in 2 until h - 2) {
            for (x in 2 until w - 2) {
                val startIdx = y * w + x
                if (!mask[startIdx] || visited[startIdx]) continue

                var head = 0
                var tail = 0
                queue[tail++] = startIdx
                visited[startIdx] = true

                var minX = x; var maxX = x
                var minY = y; var maxY = y
                val boundary = ArrayList<Pair<Int, Int>>(192)

                while (head < tail) {
                    val idx = queue[head++]
                    val cx = idx % w
                    val cy = idx / w
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    var isBorder = false
                    if (cx > 1 && cx < w - 2 && cy > 1 && cy < h - 2) {
                        val n1 = idx - 1; val n2 = idx + 1; val n3 = idx - w; val n4 = idx + w
                        if (!mask[n1] || !mask[n2] || !mask[n3] || !mask[n4]) isBorder = true
                        if (mask[n1] && !visited[n1]) { visited[n1] = true; queue[tail++] = n1 }
                        if (mask[n2] && !visited[n2]) { visited[n2] = true; queue[tail++] = n2 }
                        if (mask[n3] && !visited[n3]) { visited[n3] = true; queue[tail++] = n3 }
                        if (mask[n4] && !visited[n4]) { visited[n4] = true; queue[tail++] = n4 }
                    } else {
                        isBorder = true
                    }
                    if (isBorder) boundary.add(cx to cy)
                }

                val bboxArea = ((maxX - minX) * (maxY - minY)).toFloat()
                val bboxFrac = bboxArea / totalPixels
                if (bboxFrac >= minBboxFraction && boundary.size >= 14) {
                    topComps.add(Comp(bboxArea, boundary))
                }
            }
        }

        topComps.sortByDescending { it.bboxArea }
        val limit = min(maxComponents, topComps.size)
        for (i in 0 until limit) {
            val hull = convexHull(topComps[i].boundary)
            if (hull.size < 4) continue

            val simplified = simplifyPolygonToQuad(hull, max(w, h).toFloat())
            if (simplified.size == 4) {
                val quad = ScanQuad.fromUnordered(
                    simplified.map { (px, py) ->
                        ScanCorner(
                            x = (px.toFloat() / (w - 1)).coerceIn(0f, 1f),
                            y = (py.toFloat() / (h - 1)).coerceIn(0f, 1f)
                        )
                    }
                )
                if (isValidConvexQuad(quad)) out.add(quad)
            }

            // Also include diagonal-extreme corners of the hull when edges are slightly rounded/noisy
            val extQuad = ScanQuad.fromUnordered(
                extremeHullCorners(hull).map { (px, py) ->
                    ScanCorner(
                        x = (px.toFloat() / (w - 1)).coerceIn(0f, 1f),
                        y = (py.toFloat() / (h - 1)).coerceIn(0f, 1f)
                    )
                }
            )
            if (isValidConvexQuad(extQuad)) out.add(extQuad)
        }
    }

    private fun scoreQuad(
        q: ScanQuad,
        blurred: IntArray,
        gxArr: IntArray,
        gyArr: IntArray,
        mag: IntArray,
        fgDiff: IntArray,
        w: Int,
        h: Int
    ): Float {
        if (!isValidConvexQuad(q)) return Float.NEGATIVE_INFINITY
        val areaFrac = quadAreaNormalized(q)
        if (areaFrac < 0.06f || areaFrac > 0.94f) return Float.NEGATIVE_INFINITY

        val pts = q.asList()
        val sideSupports = FloatArray(4)
        var totalStepContrast = 0f
        var edgeHits = 0

        for (s in 0 until 4) {
            val a = pts[s]
            val b = pts[(s + 1) % 4]
            val dx = (b.x - a.x) * (w - 1)
            val dy = (b.y - a.y) * (h - 1)
            val len = hypot(dx, dy).coerceAtLeast(1f)
            // Outward/inward unit normal
            val nx = -dy / len
            val ny = dx / len

            val samples = 18
            var hitCount = 0
            var gradSum = 0f
            var contrastSum = 0f

            for (i in 1 until samples) {
                val t = i.toFloat() / samples
                val px = a.x * (w - 1) + dx * t
                val py = a.y * (h - 1) + dy * t

                // Check strongest normal-aligned gradient within +-3px perpendicular strip
                var bestNormalG = 0f
                for (off in -3..3) {
                    val sx = (px + nx * off).roundToInt().coerceIn(2, w - 3)
                    val sy = (py + ny * off).roundToInt().coerceIn(2, h - 3)
                    val idx = sy * w + sx
                    val directional = abs(gxArr[idx] * nx + gyArr[idx] * ny)
                    if (directional > bestNormalG) bestNormalG = directional
                }
                if (bestNormalG >= 24f) hitCount++
                gradSum += (bestNormalG / 140f).coerceIn(0f, 1.2f)

                // Luma + foreground step across the edge (+-5px inside vs outside)
                val ix1 = (px - nx * 5f).roundToInt().coerceIn(0, w - 1)
                val iy1 = (py - ny * 5f).roundToInt().coerceIn(0, h - 1)
                val ix2 = (px + nx * 5f).roundToInt().coerceIn(0, w - 1)
                val iy2 = (py + ny * 5f).roundToInt().coerceIn(0, h - 1)
                val stepDiff = abs(blurred[iy1 * w + ix1] - blurred[iy2 * w + ix2]) / 85f
                val fgStep = abs(fgDiff[iy1 * w + ix1] - fgDiff[iy2 * w + ix2]) / 70f
                contrastSum += max(stepDiff, fgStep).coerceIn(0f, 1.2f)
            }

            val hitFrac = hitCount.toFloat() / (samples - 1)
            val avgG = gradSum / (samples - 1)
            sideSupports[s] = hitFrac * 0.65f + avgG * 0.35f
            if (hitFrac >= 0.25f) edgeHits++
            totalStepContrast += contrastSum / (samples - 1)
        }

        val minSideSupport = sideSupports.min()
        val meanSideSupport = sideSupports.average().toFloat()
        if (edgeHits < 3 || minSideSupport < 0.12f || meanSideSupport < 0.24f) {
            return Float.NEGATIVE_INFINITY
        }

        val borderStep = (totalStepContrast / 4f).coerceIn(0f, 1f)

        // Penalize pinning multiple corners blindly to the exact image border (x=0 or x=1) unless full-bleed
        var pinnedCorners = 0
        for (c in pts) {
            if (c.x <= 0.012f || c.x >= 0.988f || c.y <= 0.012f || c.y >= 0.988f) pinnedCorners++
        }
        val framePinPenalty = if (pinnedCorners >= 2 && areaFrac < 0.72f) 0.14f else 0f

        // Penalize inner horizon / internal graphic crops when a strong parallel edge exists OUTSIDE top/bottom
        // AND the band between that outer edge and the candidate edge belongs to the foreground object.
        var outerHorizonPenalty = 0f
        val topMinY = min(q.topLeft.y, q.topRight.y)
        val botMaxY = max(q.bottomLeft.y, q.bottomRight.y)
        val midXLo = (max(q.topLeft.x, q.bottomLeft.x) * (w - 1)).roundToInt().coerceIn(2, w - 3)
        val midXHi = (min(q.topRight.x, q.bottomRight.x) * (w - 1)).roundToInt().coerceIn(midXLo + 1, w - 2)
        if (topMinY > 0.14f) {
            val topEdgeY = (topMinY * (h - 1)).roundToInt().coerceIn(4, h - 4)
            val yLimit = ((topMinY - 0.04f) * (h - 1)).roundToInt().coerceIn(3, h - 4)
            var maxOutGy = 0
            var outerY = -1
            for (y in 3 until yLimit) {
                var rowGy = 0
                for (x in midXLo..midXHi step 3) rowGy += abs(gyArr[y * w + x])
                if (rowGy > maxOutGy) {
                    maxOutGy = rowGy
                    outerY = y
                }
            }
            val span = ((midXHi - midXLo) / 3).coerceAtLeast(1)
            if (outerY >= 3 && maxOutGy.toFloat() / span > 45f) {
                val betweenY = ((outerY + topEdgeY) / 2).coerceIn(2, h - 3)
                if (fgDiffAtBand(fgDiff, w, midXLo, midXHi, betweenY) > 22) {
                    outerHorizonPenalty += 0.28f
                }
            }
        }
        if (botMaxY < 0.86f) {
            val botEdgeY = (botMaxY * (h - 1)).roundToInt().coerceIn(3, h - 5)
            val yStart = ((botMaxY + 0.04f) * (h - 1)).roundToInt().coerceIn(3, h - 4)
            var maxOutGy = 0
            var outerY = -1
            for (y in yStart until h - 3) {
                var rowGy = 0
                for (x in midXLo..midXHi step 3) rowGy += abs(gyArr[y * w + x])
                if (rowGy > maxOutGy) {
                    maxOutGy = rowGy
                    outerY = y
                }
            }
            val span = ((midXHi - midXLo) / 3).coerceAtLeast(1)
            if (outerY >= 3 && maxOutGy.toFloat() / span > 45f) {
                val betweenY = ((outerY + botEdgeY) / 2).coerceIn(2, h - 3)
                if (fgDiffAtBand(fgDiff, w, midXLo, midXHi, betweenY) > 22) {
                    outerHorizonPenalty += 0.28f
                }
            }
        }

        // Orthogonality score (rectangularity)
        val orthoScore = rectangularityScore(q)
        val areaReward = sqrt(areaFrac).coerceIn(0.24f, 0.94f)

        return meanSideSupport * 0.44f +
            minSideSupport * 0.20f +
            borderStep * 0.24f +
            orthoScore * 0.14f +
            areaReward * 0.16f -
            framePinPenalty -
            outerHorizonPenalty
    }

    private fun fgDiffAtBand(fgDiff: IntArray, w: Int, x0: Int, x1: Int, y: Int): Int {
        var sum = 0
        var cnt = 0
        val row = y * w
        for (x in x0..x1 step 3) {
            sum += fgDiff[row + x]
            cnt++
        }
        return sum / cnt.coerceAtLeast(1)
    }

    private fun rectangularityScore(q: ScanQuad): Float {
        val pts = q.asList()
        var angleErr = 0f
        for (i in 0 until 4) {
            val prev = pts[(i + 3) % 4]
            val cur = pts[i]
            val next = pts[(i + 1) % 4]
            val v1x = prev.x - cur.x; val v1y = prev.y - cur.y
            val v2x = next.x - cur.x; val v2y = next.y - cur.y
            val d1 = hypot(v1x, v1y).coerceAtLeast(1e-4f)
            val d2 = hypot(v2x, v2y).coerceAtLeast(1e-4f)
            val cosA = ((v1x * v2x + v1y * v2y) / (d1 * d2)).coerceIn(-1f, 1f)
            val deg = Math.toDegrees(acos(cosA.toDouble())).toFloat()
            angleErr += abs(deg - 90f)
        }
        return (1f - angleErr / 140f).coerceIn(0f, 1f)
    }

    private fun deduplicateQuads(candidates: List<ScanQuad>): List<ScanQuad> {
        val unique = ArrayList<ScanQuad>(candidates.size)
        for (cand in candidates) {
            val isDup = unique.any { existing ->
                maxOf(
                    dist(existing.topLeft, cand.topLeft),
                    dist(existing.topRight, cand.topRight),
                    dist(existing.bottomRight, cand.bottomRight),
                    dist(existing.bottomLeft, cand.bottomLeft)
                ) < 0.025f
            }
            if (!isDup) unique.add(cand)
        }
        return unique
    }

    /**
     * Classifies detected object into Book, ID Card, Receipt, Business Card, or Document
     * using perspective-corrected geometry plus interior texture/spine/color cues.
     */
    private fun classifyDetectedObject(
        quad: ScanQuad,
        areaFrac: Float,
        gray: IntArray,
        mag: IntArray,
        rgbPixels: IntArray?,
        w: Int,
        h: Int
    ): Pair<ScanObjectType, Float> {
        val estW = max(
            hypot((quad.topRight.x - quad.topLeft.x) * w, (quad.topRight.y - quad.topLeft.y) * h),
            hypot((quad.bottomRight.x - quad.bottomLeft.x) * w, (quad.bottomRight.y - quad.bottomLeft.y) * h)
        ).coerceAtLeast(1f)
        val estH = max(
            hypot((quad.bottomLeft.x - quad.topLeft.x) * w, (quad.bottomLeft.y - quad.topLeft.y) * h),
            hypot((quad.bottomRight.x - quad.topRight.x) * w, (quad.bottomRight.y - quad.topRight.y) * h)
        ).coerceAtLeast(1f)

        val shortOverLong = min(estW, estH) / max(estW, estH)
        val isLandscape = estW > estH * 1.12f

        // Sample interior 20x20 grid inside the quad via bilinear interpolation
        val grid = 20
        val lumas = IntArray(grid * grid)
        var denseEdges = 0
        var chromaSum = 0f
        var spineLumaSum = 0L; var spineCount = 0
        var pageWingLumaSum = 0L; var pageWingCount = 0
        var spineEdgeSum = 0L

        for (gy in 0 until grid) {
            val v = (gy + 0.5f) / grid
            val lx = quad.topLeft.x + (quad.bottomLeft.x - quad.topLeft.x) * v
            val ly = quad.topLeft.y + (quad.bottomLeft.y - quad.topLeft.y) * v
            val rx = quad.topRight.x + (quad.bottomRight.x - quad.topRight.x) * v
            val ry = quad.topRight.y + (quad.bottomRight.y - quad.topRight.y) * v

            for (gx in 0 until grid) {
                val u = (gx + 0.5f) / grid
                val nx = lx + (rx - lx) * u
                val ny = ly + (ry - ly) * u
                val px = (nx * (w - 1)).roundToInt().coerceIn(0, w - 1)
                val py = (ny * (h - 1)).roundToInt().coerceIn(0, h - 1)
                val idx = py * w + px
                val luma = gray[idx]
                lumas[gy * grid + gx] = luma
                if (mag[idx] >= 48) denseEdges++

                if (rgbPixels != null) {
                    val c = rgbPixels[idx]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    chromaSum += (maxOf(r, g, b) - minOf(r, g, b)).toFloat()
                }

                // Vertical spine check in center 44%..56% vs wings 18%..36% & 64%..82%
                if (u in 0.44f..0.56f && v in 0.12f..0.88f) {
                    spineLumaSum += luma
                    spineEdgeSum += mag[idx]
                    spineCount++
                } else if ((u in 0.18f..0.36f || u in 0.64f..0.82f) && v in 0.12f..0.88f) {
                    pageWingLumaSum += luma
                    pageWingCount++
                }
            }
        }

        val meanLuma = lumas.average().toFloat()
        val p90 = lumas.sorted()[(lumas.size * 0.90f).toInt().coerceIn(0, lumas.lastIndex)]
        val paperCut = max(132f, p90 * 0.78f)
        val brightFrac = lumas.count { it >= paperCut }.toFloat() / lumas.size
        val interiorEdgeDensity = denseEdges.toFloat() / lumas.size
        val avgChroma = chromaSum / lumas.size

        var varSum = 0f
        for (v in lumas) {
            val d = v - meanLuma
            varSum += d * d
        }
        val lumaStd = sqrt(varSum / lumas.size)

        val spineAvgLuma = if (spineCount > 0) spineLumaSum.toFloat() / spineCount else meanLuma
        val wingAvgLuma = if (pageWingCount > 0) pageWingLumaSum.toFloat() / pageWingCount else meanLuma
        val spineValley = (wingAvgLuma - spineAvgLuma) / max(40f, wingAvgLuma)
        val spineAvgEdge = if (spineCount > 0) spineEdgeSum.toFloat() / spineCount else 0f

        // 1. Elongated vertical thermal/paper receipts (must be taller than wide)
        if (!isLandscape && estH > estW * 1.35f && shortOverLong < 0.54f) {
            return ScanObjectType.RECEIPT to 0.86f
        }

        // 2. Open 2-page Book spread in landscape (distinct center gutter shadow / spine seam)
        if (isLandscape && areaFrac >= 0.30f && shortOverLong in 0.58f..0.92f &&
            (spineValley > 0.12f || (spineAvgEdge > 52f && interiorEdgeDensity > 0.16f))
        ) {
            return ScanObjectType.BOOK to 0.88f
        }

        // 3. Compact ID Card / Business Card (~1.58:1 ISO ID-1 = 0.631)
        val looksLikeIdRatio = shortOverLong in 0.49f..0.68f
        val compactFrame = areaFrac < 0.58f || (isLandscape && areaFrac < 0.66f)
        if (looksLikeIdRatio && compactFrame) {
            return if (shortOverLong < 0.56f && brightFrac > 0.86f && avgChroma < 14f && interiorEdgeDensity < 0.14f) {
                ScanObjectType.BUSINESS_CARD to 0.76f
            } else {
                ScanObjectType.ID_CARD to 0.86f
            }
        }

        // 4. Closed Book / Notebook Cover (printed/colored cover or non-white graphic cover with A5/book proportions)
        val bookProportion = shortOverLong in 0.60f..0.88f
        val isGraphicOrColoredCover = brightFrac < 0.56f || avgChroma > 18f || (lumaStd > 38f && interiorEdgeDensity > 0.24f && brightFrac < 0.68f)
        if (bookProportion && isGraphicOrColoredCover && areaFrac >= 0.18f) {
            return ScanObjectType.BOOK to 0.82f
        }

        // 5. Standard sheet / Document
        return ScanObjectType.DOCUMENT to 0.85f
    }

    private fun extremeHullCorners(hull: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val tl = hull.minBy { it.first + it.second }
        val br = hull.maxBy { it.first + it.second }
        val tr = hull.maxBy { it.first - it.second }
        val bl = hull.minBy { it.first - it.second }
        return listOf(tl, tr, br, bl).distinct()
    }

    private fun convexHull(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val sorted = points.distinct().sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        if (sorted.size <= 3) return sorted

        fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>): Long {
            return (a.first - o.first).toLong() * (b.second - o.second) -
                (a.second - o.second).toLong() * (b.first - o.first)
        }

        val lower = ArrayList<Pair<Int, Int>>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0L) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }
        val upper = ArrayList<Pair<Int, Int>>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0L) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    private fun simplifyPolygonToQuad(
        hull: List<Pair<Int, Int>>,
        diagRef: Float
    ): List<Pair<Int, Int>> {
        if (hull.size == 4) return hull
        val closed = hull + hull.first()
        var eps = diagRef * 0.015f
        for (step in 0 until 12) {
            val reduced = rdp(closed, eps).dropLast(1)
            if (reduced.size == 4) return reduced
            if (reduced.size < 4) break
            eps *= 1.35f
        }
        return extremeHullCorners(hull)
    }

    private fun rdp(points: List<Pair<Int, Int>>, epsilon: Float): List<Pair<Int, Int>> {
        if (points.size < 3) return points
        val start = points.first()
        val end = points.last()
        var maxDist = 0f
        var index = 0
        for (i in 1 until points.size - 1) {
            val d = pointToSegmentDist(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdp(points.subList(0, index + 1), epsilon)
            val right = rdp(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun pointToSegmentDist(p: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>): Float {
        val dx = (b.first - a.first).toFloat()
        val dy = (b.second - a.second).toFloat()
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-4f) return hypot((p.first - a.first).toFloat(), (p.second - a.second).toFloat())
        val t = (((p.first - a.first) * dx + (p.second - a.second) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.first + t * dx
        val projY = a.second + t * dy
        return hypot(p.first - projX, p.second - projY)
    }

    private fun isValidConvexQuad(q: ScanQuad): Boolean {
        val pts = q.asList()
        var sign = 0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            val curSign = if (cross > 1e-5f) 1 else if (cross < -1e-5f) -1 else 0
            if (curSign == 0) return false
            if (sign == 0) sign = curSign else if (sign != curSign) return false
        }
        val topW = dist(q.topLeft, q.topRight)
        val botW = dist(q.bottomLeft, q.bottomRight)
        val leftH = dist(q.topLeft, q.bottomLeft)
        val rightH = dist(q.topRight, q.bottomRight)
        val minSide = min(min(topW, botW), min(leftH, rightH))
        val maxSide = max(max(topW, botW), max(leftH, rightH)).coerceAtLeast(1e-4f)
        if (minSide < 0.105f || minSide / maxSide < 0.24f) return false

        // Reject wildly skewed non-planar corners
        for (i in 0 until 4) {
            val prev = pts[(i + 3) % 4]
            val cur = pts[i]
            val next = pts[(i + 1) % 4]
            val v1x = prev.x - cur.x; val v1y = prev.y - cur.y
            val v2x = next.x - cur.x; val v2y = next.y - cur.y
            val d1 = hypot(v1x, v1y).coerceAtLeast(1e-4f)
            val d2 = hypot(v2x, v2y).coerceAtLeast(1e-4f)
            val cosA = ((v1x * v2x + v1y * v2y) / (d1 * d2)).coerceIn(-1f, 1f)
            val deg = Math.toDegrees(acos(cosA.toDouble())).toFloat()
            if (deg < 44f || deg > 136f) return false
        }
        return true
    }

    private fun quadAreaNormalized(q: ScanQuad): Float {
        val p = q.asList()
        var sum = 0f
        for (i in 0 until 4) {
            val a = p[i]
            val b = p[(i + 1) % 4]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) * 0.5f
    }

    private fun gaussianBlur5x5(src: IntArray, w: Int, h: Int): IntArray {
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        // [1, 4, 6, 4, 1] / 16 separable pass
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val x0 = (x - 2).coerceAtLeast(0)
                val x1 = (x - 1).coerceAtLeast(0)
                val x3 = (x + 1).coerceAtMost(w - 1)
                val x4 = (x + 2).coerceAtMost(w - 1)
                tmp[row + x] = (
                    src[row + x0] +
                        4 * src[row + x1] +
                        6 * src[row + x] +
                        4 * src[row + x3] +
                        src[row + x4]
                    ) shr 4
            }
        }
        for (y in 0 until h) {
            val y0 = (y - 2).coerceAtLeast(0) * w
            val y1 = (y - 1).coerceAtLeast(0) * w
            val y2 = y * w
            val y3 = (y + 1).coerceAtMost(h - 1) * w
            val y4 = (y + 2).coerceAtMost(h - 1) * w
            for (x in 0 until w) {
                dst[y2 + x] = (
                    tmp[y0 + x] +
                        4 * tmp[y1 + x] +
                        6 * tmp[y2 + x] +
                        4 * tmp[y3 + x] +
                        tmp[y4 + x]
                    ) shr 4
            }
        }
        return dst
    }

    private fun morphClose3x3(src: BooleanArray, w: Int, h: Int): BooleanArray {
        val dilated = BooleanArray(w * h)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                if (src[row + x]) {
                    dilated[row - w + x - 1] = true; dilated[row - w + x] = true; dilated[row - w + x + 1] = true
                    dilated[row + x - 1] = true; dilated[row + x] = true; dilated[row + x + 1] = true
                    dilated[row + w + x - 1] = true; dilated[row + w + x] = true; dilated[row + w + x + 1] = true
                }
            }
        }
        val eroded = BooleanArray(w * h)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                eroded[row + x] =
                    dilated[row - w + x - 1] && dilated[row - w + x] && dilated[row - w + x + 1] &&
                    dilated[row + x - 1] && dilated[row + x] && dilated[row + x + 1] &&
                    dilated[row + w + x - 1] && dilated[row + w + x] && dilated[row + w + x + 1]
            }
        }
        return eroded
    }

    private fun morphClose5x5(src: BooleanArray, w: Int, h: Int): BooleanArray {
        val dilH = BooleanArray(w * h)
        val dil = BooleanArray(w * h)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                if (src[row + x - 2] || src[row + x - 1] || src[row + x] || src[row + x + 1] || src[row + x + 2]) {
                    dilH[row + x] = true
                }
            }
        }
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                if (dilH[row - 2 * w + x] || dilH[row - w + x] || dilH[row + x] || dilH[row + w + x] || dilH[row + 2 * w + x]) {
                    dil[row + x] = true
                }
            }
        }
        val eroH = BooleanArray(w * h)
        val eroded = BooleanArray(w * h)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                eroH[row + x] = dil[row + x - 2] && dil[row + x - 1] && dil[row + x] && dil[row + x + 1] && dil[row + x + 2]
            }
        }
        for (y in 3 until h - 3) {
            val row = y * w
            for (x in 3 until w - 3) {
                eroded[row + x] = eroH[row - 2 * w + x] && eroH[row - w + x] && eroH[row + x] && eroH[row + w + x] && eroH[row + 2 * w + x]
            }
        }
        return eroded
    }

    private fun percentileFromHist(hist: IntArray, total: Int, fraction: Float): Int {
        val target = (total * fraction).roundToInt().coerceAtLeast(1)
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return hist.lastIndex
    }

    private fun computeOtsuThreshold(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v.coerceIn(0, 255)]++
        val total = gray.size
        var sum = 0.0
        for (i in 0..255) sum += i * hist[i].toDouble()

        var sumB = 0.0
        var wB = 0
        var maxVar = 0.0
        var threshold = 135
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * hist[t].toDouble()
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > maxVar) {
                maxVar = between
                threshold = t
            }
        }
        return threshold
    }

    private fun dist(a: ScanCorner, b: ScanCorner): Float = hypot(a.x - b.x, a.y - b.y)

    private fun lerp(a: ScanCorner, b: ScanCorner, t: Float): ScanCorner = ScanCorner(
        x = (a.x + (b.x - a.x) * t).coerceIn(0f, 1f),
        y = (a.y + (b.y - a.y) * t).coerceIn(0f, 1f)
    )

    companion object {
        /**
         * Refines detected object type when recognized OCR text strongly identifies
         * an ID card, book/notebook, or receipt.
         */
        fun refineTypeWithOcrText(baseType: ScanObjectType, ocrText: String): ScanObjectType {
            val upper = ocrText.uppercase(Locale.US)
            if (upper.isBlank()) return baseType

            val idKeywords = listOf(
                "PASSPORT", "IDENTITY CARD", "ID CARD", "DRIVING LICENCE", "DRIVER'S LICENSE",
                "AADHAAR", "GOVERNMENT OF INDIA", "DATE OF BIRTH", "DOB",
                "STUDENT ID", "ROLL NO", "ELECTION", "INCOME TAX DEPARTMENT"
            )
            val bookKeywords = listOf(
                "ISBN", "CHAPTER", "EDITION", "PUBLICATIONS", "ACADEMY", "NOTEBOOK",
                "TEXTBOOK", "INSTITUTE", "UNIVERSITY", "AUTONOMOUS", "FACULTY", "AFFILIATED",
                "VOLUME ", "SYLLABUS", "PREFACE"
            )
            val receiptKeywords = listOf(
                "SUBTOTAL", "GRAND TOTAL", "GSTIN", "TAX INVOICE", "CASHIER",
                "AMOUNT DUE", "CHANGE DUE", "RECEIPT NO"
            )

            val idHits = idKeywords.count { upper.contains(it) }
            val bookHits = bookKeywords.count { upper.contains(it) }
            val receiptHits = receiptKeywords.count { upper.contains(it) }

            return when {
                receiptHits >= 2 -> ScanObjectType.RECEIPT
                bookHits >= 2 && bookHits >= idHits -> ScanObjectType.BOOK
                idHits >= 2 || (idHits >= 1 && bookHits == 0 && upper.length < 280) -> ScanObjectType.ID_CARD
                bookHits >= 1 && baseType == ScanObjectType.BOOK -> ScanObjectType.BOOK
                else -> baseType
            }
        }
    }
}

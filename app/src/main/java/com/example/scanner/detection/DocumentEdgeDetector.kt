package com.example.scanner.detection

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageProxy
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanQuad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class EdgeDetectionResult(
    val quad: ScanQuad?,
    val areaFraction: Float,
    val isLowLight: Boolean
)

class DocumentEdgeDetector {

    private var smoothedQuad: ScanQuad? = null
    private var stableFrames = 0

    fun resetTracking() {
        smoothedQuad = null
        stableFrames = 0
    }

    /**
     * Extracts downscaled upright grayscale buffer directly from CameraX YUV_420_888 Y-plane.
     * Avoids slow YUV->RGB conversion for 60fps UI + 8-10fps analysis.
     */
    fun detectFromImageProxy(
        imageProxy: ImageProxy,
        isFrontCamera: Boolean = false
    ): EdgeDetectionResult {
        val plane = imageProxy.planes.firstOrNull() ?: return EdgeDetectionResult(null, 0f, false)
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val srcW = imageProxy.width
        val srcH = imageProxy.height
        val rotation = imageProxy.imageInfo.rotationDegrees

        val targetLong = 320
        val scale = targetLong.toFloat() / max(srcW, srcH).coerceAtLeast(1)
        val rawScaledW = (srcW * scale).roundToInt().coerceIn(80, 480)
        val rawScaledH = (srcH * scale).roundToInt().coerceIn(80, 480)

        val outW = if (rotation == 90 || rotation == 270) rawScaledH else rawScaledW
        val outH = if (rotation == 90 || rotation == 270) rawScaledW else rawScaledH
        val gray = IntArray(outW * outH)

        for (oy in 0 until outH) {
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
                gray[oy * outW + ox] = luma
            }
        }

        return detectFromGray(gray, outW, outH)
    }

    suspend fun detectFromBitmap(bitmap: Bitmap): EdgeDetectionResult = withContext(Dispatchers.Default) {
        val longSide = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val targetLong = 360
        val scale = min(1f, targetLong.toFloat() / longSide)
        val w = (bitmap.width * scale).roundToInt().coerceIn(64, 480)
        val h = (bitmap.height * scale).roundToInt().coerceIn(64, 480)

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
        detectFromGray(gray, w, h)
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
            // Sudden scene change: reset
            smoothedQuad = detected
            stableFrames = 1
            return detected to stableFrames
        }

        val alpha = 0.35f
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

    private fun detectFromGray(gray: IntArray, w: Int, h: Int): EdgeDetectionResult {
        if (w < 32 || h < 32) return EdgeDetectionResult(null, 0f, false)

        // Check average brightness for low-light guidance
        var lumaSum = 0L
        var lumaCount = 0
        for (i in gray.indices step 4) {
            lumaSum += gray[i]
            lumaCount++
        }
        val avgLuma = lumaSum.toFloat() / lumaCount.coerceAtLeast(1)
        val isLowLight = avgLuma < 54f

        // 1. Separable 3x3 Gaussian blur
        val blurred = gaussianBlur3x3(gray, w, h)

        // 2. Sobel gradient magnitude
        val mag = IntArray(w * h)
        var magSum = 0L
        var magCount = 0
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
                mag[row + x] = g
                magSum += g
                magCount++
            }
        }
        val meanMag = magSum.toDouble() / magCount.coerceAtLeast(1)
        var varSum = 0.0
        for (y in 2 until h - 2 step 2) {
            val row = y * w
            for (x in 2 until w - 2 step 2) {
                val d = mag[row + x] - meanMag
                varSum += d * d
            }
        }
        val stdMag = sqrt(varSum / ((magCount / 4).coerceAtLeast(1)))
        val edgeThreshold = max(56.0, meanMag + 1.35 * stdMag).toInt()

        val edgeMask = BooleanArray(w * h)
        for (y in 3 until h - 3) {
            val row = y * w
            for (x in 3 until w - 3) {
                if (mag[row + x] >= edgeThreshold) {
                    edgeMask[row + x] = true
                }
            }
        }

        // 3. Morphological close (dilate then erode) to bridge edge gaps
        val closed = morphClose3x3(edgeMask, w, h)

        // 4. Find largest edge connected component with sufficient bounding area
        val edgeQuad = extractBestQuadFromMask(closed, w, h, requireBboxFraction = 0.18f)
        if (edgeQuad != null) {
            val areaFrac = quadAreaNormalized(edgeQuad)
            if (areaFrac >= 0.20f && areaFrac <= 0.96f) {
                return EdgeDetectionResult(edgeQuad, areaFrac, isLowLight)
            }
        }

        // 5. Fallback: Otsu bright document segmentation (e.g. light paper on dark desk)
        val otsuThresh = computeOtsuThreshold(blurred)
        val brightMask = BooleanArray(w * h)
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                brightMask[row + x] = blurred[row + x] >= otsuThresh
            }
        }
        val closedBright = morphClose3x3(brightMask, w, h)
        val brightQuad = extractBestQuadFromMask(closedBright, w, h, requireBboxFraction = 0.20f)
        if (brightQuad != null) {
            val areaFrac = quadAreaNormalized(brightQuad)
            if (areaFrac >= 0.20f && areaFrac <= 0.94f) {
                return EdgeDetectionResult(brightQuad, areaFrac, isLowLight)
            }
        }

        return EdgeDetectionResult(null, 0f, isLowLight)
    }

    private fun extractBestQuadFromMask(
        mask: BooleanArray,
        w: Int,
        h: Int,
        requireBboxFraction: Float
    ): ScanQuad? {
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val totalPixels = (w * h).toFloat()

        var bestPoints: List<Pair<Int, Int>>? = null
        var bestBboxArea = 0f

        for (y in 2 until h - 2) {
            for (x in 2 until w - 2) {
                val startIdx = y * w + x
                if (!mask[startIdx] || visited[startIdx]) continue

                var head = 0
                var tail = 0
                queue[tail++] = startIdx
                visited[startIdx] = true

                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                val boundary = ArrayList<Pair<Int, Int>>(256)

                while (head < tail) {
                    val idx = queue[head++]
                    val cx = idx % w
                    val cy = idx / w
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    // Collect boundary points only to keep convex hull super fast
                    var isBorder = false
                    if (cx > 1 && cx < w - 2 && cy > 1 && cy < h - 2) {
                        val n1 = idx - 1
                        val n2 = idx + 1
                        val n3 = idx - w
                        val n4 = idx + w
                        if (!mask[n1] || !mask[n2] || !mask[n3] || !mask[n4]) {
                            isBorder = true
                        }
                        if (mask[n1] && !visited[n1]) { visited[n1] = true; queue[tail++] = n1 }
                        if (mask[n2] && !visited[n2]) { visited[n2] = true; queue[tail++] = n2 }
                        if (mask[n3] && !visited[n3]) { visited[n3] = true; queue[tail++] = n3 }
                        if (mask[n4] && !visited[n4]) { visited[n4] = true; queue[tail++] = n4 }
                    } else {
                        isBorder = true
                    }
                    if (isBorder) {
                        boundary.add(cx to cy)
                    }
                }

                val bboxArea = ((maxX - minX) * (maxY - minY)).toFloat()
                val bboxFrac = bboxArea / totalPixels
                if (bboxFrac >= requireBboxFraction && bboxArea > bestBboxArea && boundary.size >= 16) {
                    bestBboxArea = bboxArea
                    bestPoints = boundary
                }
            }
        }

        val pts = bestPoints ?: return null
        val hull = convexHull(pts)
        if (hull.size < 4) return null

        val simplified = simplifyPolygonToQuad(hull, max(w, h).toFloat())
        if (simplified.size != 4) return null

        val corners = simplified.map { (px, py) ->
            ScanCorner(
                x = (px.toFloat() / (w - 1)).coerceIn(0f, 1f),
                y = (py.toFloat() / (h - 1)).coerceIn(0f, 1f)
            )
        }
        val quad = ScanQuad.fromUnordered(corners)
        return if (isValidConvexQuad(quad)) quad else null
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
        // Run Ramer-Douglas-Peucker with increasing epsilon until <= 4 vertices
        val closed = hull + hull.first()
        var eps = diagRef * 0.015f
        for (step in 0 until 12) {
            val reduced = rdp(closed, eps).dropLast(1)
            if (reduced.size == 4) return reduced
            if (reduced.size < 4) break
            eps *= 1.35f
        }
        // Fallback: pick 4 extreme points on hull along the 4 diagonal quadrants
        val tl = hull.minBy { it.first + it.second }
        val br = hull.maxBy { it.first + it.second }
        val tr = hull.maxBy { it.first - it.second }
        val bl = hull.minBy { it.first - it.second }
        return listOf(tl, tr, br, bl).distinct()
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
        return min(min(topW, botW), min(leftH, rightH)) >= 0.14f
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

    private fun gaussianBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            tmp[row] = src[row]
            tmp[row + w - 1] = src[row + w - 1]
            for (x in 1 until w - 1) {
                tmp[row + x] = (src[row + x - 1] + 2 * src[row + x] + src[row + x + 1]) shr 2
            }
        }
        for (x in 0 until w) {
            dst[x] = tmp[x]
            dst[(h - 1) * w + x] = tmp[(h - 1) * w + x]
        }
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 0 until w) {
                dst[row + x] = (tmp[row - w + x] + 2 * tmp[row + x] + tmp[row + w + x]) shr 2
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
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                eroded[row + x] =
                    dilated[row - w + x - 1] && dilated[row - w + x] && dilated[row - w + x + 1] &&
                    dilated[row + x - 1] && dilated[row + x] && dilated[row + x + 1] &&
                    dilated[row + w + x - 1] && dilated[row + w + x] && dilated[row + w + x + 1]
            }
        }
        return eroded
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
}

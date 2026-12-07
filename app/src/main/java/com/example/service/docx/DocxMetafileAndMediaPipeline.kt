package com.example.service.docx

import android.graphics.Bitmap
import com.example.service.MetafileRenderer
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt

internal data class MediaArtifact(
    val relativeUrl: String,
    val widthPt: Float? = null,
    val heightPt: Float? = null,
    val isDecodedImage: Boolean = true
)

internal class DocxMetafileAndMediaPipeline(private val mediaDir: File) {

    private val mediaMap = ConcurrentHashMap<String, MediaArtifact>()

    fun prepareAllMedia(entries: Map<String, ByteArray>) {
        mediaDir.mkdirs()
        for ((name, bytes) in entries) {
            val clean = name.removePrefix("/")
            if (!clean.startsWith("word/media/", ignoreCase = true)) continue
            val relTarget = clean.removePrefix("word/").removePrefix("WORD/")
            val keyLower = relTarget.lowercase(Locale.US)
            val isWmfOrEmf = keyLower.endsWith(".wmf") || keyLower.endsWith(".emf") || MetafileRenderer.isMetafile(bytes)

            if (isWmfOrEmf) {
                val intrinsic = MetafileRenderer.extractIntrinsicDimensionsPt(bytes)
                val targetW = ((intrinsic?.first ?: 140f) * 4f).roundToInt().coerceIn(96, 1600)
                val targetH = ((intrinsic?.second ?: 48f) * 4f).roundToInt().coerceIn(64, 1600)
                val sha = sha256Short(bytes)
                val pngRelPath = "media/${relTarget.substringAfterLast('/').substringBeforeLast('.')}_$sha.png"
                val outFile = File(mediaDir, pngRelPath).apply { parentFile?.mkdirs() }
                var decodedOk = outFile.exists() && outFile.length() > 0L
                if (!decodedOk) {
                    val bmp = runCatching { MetafileRenderer.render(bytes, targetW, targetH) }.getOrNull()
                    if (bmp != null) {
                        val bos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                        bmp.recycle()
                        outFile.writeBytes(bos.toByteArray())
                        decodedOk = outFile.length() > 0L
                    } else {
                        // Still write raw file to preserve path predictability in non-Android unit test environments
                        val rawOut = File(mediaDir, relTarget).apply { parentFile?.mkdirs() }
                        rawOut.writeBytes(bytes)
                    }
                }
                mediaMap[keyLower] = MediaArtifact(
                    relativeUrl = if (decodedOk) pngRelPath else relTarget,
                    widthPt = intrinsic?.first,
                    heightPt = intrinsic?.second,
                    isDecodedImage = decodedOk
                )
            } else {
                val outFile = File(mediaDir, relTarget).apply { parentFile?.mkdirs() }
                if (!outFile.exists() || outFile.length() != bytes.size.toLong()) {
                    outFile.writeBytes(bytes)
                }
                mediaMap[keyLower] = MediaArtifact(
                    relativeUrl = relTarget,
                    isDecodedImage = true
                )
            }
        }
    }

    fun resolveTarget(relTarget: String): MediaArtifact? {
        val norm = relTarget.removePrefix("/").removePrefix("../").removePrefix("word/").lowercase(Locale.US)
        return mediaMap[norm] ?: mediaMap.entries.firstOrNull { it.key.endsWith("/$norm") || it.key == norm }?.value
    }

    companion object {
        private fun sha256Short(bytes: ByteArray): String {
            val md = MessageDigest.getInstance("SHA-256").digest(bytes)
            return md.take(8).joinToString("") { "%02x".format(it) }
        }

        fun neutralImagePlaceholderHtml(widthPt: Float?, heightPt: Float?): String {
            val w = (widthPt ?: 48f).coerceIn(18f, 320f)
            val h = (heightPt ?: 24f).coerceIn(14f, 180f)
            return """<span style="display:inline-flex;align-items:center;justify-content:center;width:${"%.1f".format(Locale.US, w)}pt;height:${"%.1f".format(Locale.US, h)}pt;border:1px dashed #BDBDBD;border-radius:3pt;background:#FAFAFA;vertical-align:middle;" title="Picture"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#9E9E9E" stroke-width="1.8"><rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8.5" cy="8.5" r="1.5"/><path d="M21 15l-5-5L5 21"/></svg></span>"""
        }

        /**
         * Extracts the "Equation Native" stream from an OLE2 Compound Binary File (`oleObject*.bin`)
         * and attempts a lightweight Equation Editor 3.0 MTEF v2/v3 text/fraction recovery when no image preview rendered.
         */
        fun tryRenderOleEquationFallbackHtml(oleBytes: ByteArray): String? {
            val eqStream = extractOleStream(oleBytes, "Equation Native") ?: return null
            if (eqStream.size < 32) return null
            val hdrSize = eqStream[0].toInt() and 0xFF
            if (hdrSize < 4 || hdrSize >= eqStream.size) return null
            val mtefOffset = hdrSize
            val parsed = parseMtefToHtml(eqStream, mtefOffset) ?: return null
            val plain = parsed.replace(Regex("<[^>]*>"), "").trim()
            return if (plain.isEmpty()) null else "<span class=\"omml-math\">$parsed</span>"
        }

        private fun extractOleStream(bytes: ByteArray, targetName: String): ByteArray? {
            if (bytes.size < 512) return null
            val sig = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long
            if (sig != -2226271756974174256L) return null // D0CF11E0A1B11AE1
            val sectorShift = u16(bytes, 30).coerceIn(7, 12)
            val sectorSize = 1 shl sectorShift
            val dirStartSec = s32(bytes, 48)
            val difatSec0 = ByteArray(109 * 4)
            System.arraycopy(bytes, 76, difatSec0, 0, min(difatSec0.size, bytes.size - 76))
            val fatSectors = mutableListOf<Int>()
            for (i in 0 until 109) {
                val sec = s32(difatSec0, i * 4)
                if (sec >= 0) fatSectors.add(sec)
            }
            val fat = mutableListOf<Int>()
            for (sec in fatSectors) {
                val off = (sec + 1) * sectorSize
                if (off + sectorSize > bytes.size) break
                for (j in 0 until sectorSize / 4) fat.add(s32(bytes, off + j * 4))
            }
            fun readChain(startSec: Int, maxLen: Int): ByteArray {
                val out = ByteArrayOutputStream()
                var cur = startSec
                var steps = 0
                while (cur >= 0 && steps++ < 4096) {
                    val off = (cur + 1) * sectorSize
                    if (off + sectorSize > bytes.size) break
                    out.write(bytes, off, sectorSize)
                    if (out.size() >= maxLen) break
                    cur = fat.getOrElse(cur) { -2 }
                }
                val arr = out.toByteArray()
                return if (arr.size > maxLen) arr.copyOf(maxLen) else arr
            }

            val dirBytes = readChain(dirStartSec, 64 * 1024)
            var rootStart = -1
            var rootSize = 0
            var targetStart = -1
            var targetSize = 0
            var pos = 0
            while (pos + 128 <= dirBytes.size) {
                val nameLen = u16(dirBytes, pos + 64).coerceIn(0, 64)
                val name = if (nameLen >= 2) {
                    String(dirBytes, pos, nameLen - 2, Charsets.UTF_16LE)
                } else ""
                val objType = dirBytes[pos + 66].toInt() and 0xFF
                val startSec = s32(dirBytes, pos + 116)
                val streamSz = s32(dirBytes, pos + 120)
                if (objType == 5) {
                    rootStart = startSec; rootSize = streamSz
                } else if (name.equals(targetName, ignoreCase = true) && objType == 2) {
                    targetStart = startSec; targetSize = streamSz
                }
                pos += 128
            }
            if (targetStart < 0 || targetSize <= 0) return null
            if (targetSize < 4096 && rootStart >= 0) {
                val miniFatSec = s32(bytes, 60)
                val miniFat = if (miniFatSec >= 0) {
                    val mfBytes = readChain(miniFatSec, 32 * 1024)
                    IntArray(mfBytes.size / 4) { s32(mfBytes, it * 4) }
                } else intArrayOf()
                val miniStream = readChain(rootStart, rootSize.coerceAtLeast(targetSize))
                val out = ByteArrayOutputStream()
                var cur = targetStart
                var steps = 0
                while (cur >= 0 && steps++ < 1024 && out.size() < targetSize) {
                    val off = cur * 64
                    if (off + 64 > miniStream.size) break
                    out.write(miniStream, off, 64)
                    cur = miniFat.getOrElse(cur) { -2 }
                }
                val arr = out.toByteArray()
                return if (arr.size > targetSize) arr.copyOf(targetSize) else arr
            }
            return readChain(targetStart, targetSize)
        }

        private fun parseMtefToHtml(data: ByteArray, start: Int): String? {
            if (start + 5 > data.size) return null
            // Basic printable ASCII + math token extraction from MTEF v2/v3 records cleanly without mis-parsing unknown versions
            val version = data[start].toInt() and 0xFF
            if (version !in 1..5) return null
            val sb = StringBuilder()
            var p = start + 5
            while (p < data.size) {
                val tag = data[p].toInt() and 0xFF
                val recType = tag and 0x0F
                p++
                when (recType) {
                    0 -> break // END
                    2 -> { // CHAR
                        val opt = tag and 0xF0
                        if ((opt and 0x08) != 0) p += 2 // nudge dx, dy
                        if (p + 3 > data.size) break
                        val typeface = data[p].toInt() and 0xFF
                        val chCode = u16(data, p + 1)
                        p += 3
                        val ch = if (typeface == 6 || typeface == 7) {
                            // Symbol / MT Extra
                            MetafileRenderer.decodeSymbolString((chCode and 0xFF).toChar().toString(), "Symbol", 2)
                        } else {
                            chCode.toChar().toString()
                        }
                        if (chCode in 32..0xFFFD) sb.append(DocxDomUtils.escapeHtml(ch))
                    }
                    else -> {
                        // Other MTEF records exist; if full template layout isn't trivial, rely on WMF/EMF vector render first
                        continue
                    }
                }
            }
            return sb.toString().takeIf { it.isNotBlank() }
        }

        private fun u16(d: ByteArray, pos: Int): Int =
            (d[pos].toInt() and 0xFF) or ((d[pos + 1].toInt() and 0xFF) shl 8)

        private fun s32(d: ByteArray, pos: Int): Int =
            (d[pos].toInt() and 0xFF) or
                ((d[pos + 1].toInt() and 0xFF) shl 8) or
                ((d[pos + 2].toInt() and 0xFF) shl 16) or
                ((d[pos + 3].toInt() and 0xFF) shl 24)
    }
}

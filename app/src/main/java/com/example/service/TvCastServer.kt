package com.example.service

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

enum class CastNetworkKind {
    WIFI,
    HOTSPOT,
    ETHERNET,
    OTHER
}

data class CastNetworkEndpoint(
    val url: String,
    val hostAddress: String,
    val interfaceName: String,
    val kind: CastNetworkKind,
    val label: String
)

data class TvCastStatus(
    val isRunning: Boolean = false,
    val port: Int = 8088,
    val endpoints: List<CastNetworkEndpoint> = emptyList(),
    val documentTitle: String = "",
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val isBlankScreen: Boolean = false,
    val activeExternalDisplayName: String? = null,
    val errorMessage: String? = null
)

object TvCastNetworkHelper {

    fun classifyInterface(interfaceName: String, ipv4: String): CastNetworkKind {
        val name = interfaceName.lowercase()
        val isHotspotSubnet = ipv4.startsWith("192.168.43.") ||
            ipv4.startsWith("192.168.49.") ||
            ipv4.startsWith("192.168.137.") ||
            ipv4.startsWith("192.168.229.")
        return when {
            name.startsWith("ap") ||
                name.startsWith("swlan") ||
                name.startsWith("softap") ||
                name.contains("tether") ||
                name.startsWith("rndis") ||
                isHotspotSubnet -> CastNetworkKind.HOTSPOT
            name.startsWith("wlan") || name.startsWith("wifi") -> CastNetworkKind.WIFI
            name.startsWith("eth") -> CastNetworkKind.ETHERNET
            else -> CastNetworkKind.OTHER
        }
    }

    fun labelForKind(kind: CastNetworkKind, interfaceName: String): String = when (kind) {
        CastNetworkKind.HOTSPOT -> "Phone Hotspot ($interfaceName)"
        CastNetworkKind.WIFI -> "Wi-Fi ($interfaceName)"
        CastNetworkKind.ETHERNET -> "Ethernet ($interfaceName)"
        CastNetworkKind.OTHER -> "Local Network ($interfaceName)"
    }

    fun listReachableEndpoints(
        port: Int,
        interfacesOverride: Sequence<Pair<String, List<InetAddress>>>? = null
    ): List<CastNetworkEndpoint> {
        val sources: Sequence<Pair<String, List<InetAddress>>> = interfacesOverride ?: runCatching {
            val list = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            list.asSequence()
                .filter { iface ->
                    runCatching { iface.isUp && !iface.isLoopback }.getOrDefault(false)
                }
                .map { iface -> iface.name to iface.inetAddresses.toList() }
        }.getOrElse { emptySequence() }

        val collected = mutableListOf<CastNetworkEndpoint>()
        val seenHosts = HashSet<String>()

        for ((ifaceName, addresses) in sources) {
            val lower = ifaceName.lowercase()
            if (lower.startsWith("lo") ||
                lower.startsWith("dummy") ||
                lower.startsWith("rmnet") ||
                lower.startsWith("ccmni") ||
                lower.startsWith("tun") ||
                lower.startsWith("ppp")
            ) {
                continue
            }
            for (addr in addresses) {
                if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                val host = addr.hostAddress ?: continue
                if (host.startsWith("127.") || host.startsWith("169.254.") || host.startsWith("10.0.2.")) {
                    // Note: keep non-emulator addresses; also include 192.168.*, 172.16-31.*, 10.* on real Wi-Fi/hotspot
                    if (host.startsWith("127.") || host.startsWith("169.254.")) continue
                }
                if (!seenHosts.add(host)) continue
                val kind = classifyInterface(ifaceName, host)
                collected += CastNetworkEndpoint(
                    url = "http://$host:$port",
                    hostAddress = host,
                    interfaceName = ifaceName,
                    kind = kind,
                    label = labelForKind(kind, ifaceName)
                )
            }
        }

        return collected.sortedBy {
            when (it.kind) {
                CastNetworkKind.HOTSPOT -> 0
                CastNetworkKind.WIFI -> 1
                CastNetworkKind.ETHERNET -> 2
                CastNetworkKind.OTHER -> 3
            }
        }
    }

    fun listPresentationDisplays(context: Context): List<Display> {
        return runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return emptyList()
            dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).toList()
        }.getOrDefault(emptyList())
    }
}

object TvCastManager {

    private const val TAG = "PaperlyTvCast"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(TvCastStatus())
    val status: StateFlow<TvCastStatus> = _status.asStateFlow()

    private val revisionCounter = AtomicInteger(1)
    private var sessionToken = 1
    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var pageRenderer: (suspend (Int) -> ByteArray?)? = null
    private var onRemotePageChange: ((Int) -> Unit)? = null

    private val cacheLock = Any()
    private val pageCache = object : LinkedHashMap<String, ByteArray>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean {
            return size > 4
        }
    }

    private var activePresentation: ExternalDisplayCastPresentation? = null

    fun bitmapToPngBytes(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    fun startCasting(
        context: Context? = null,
        title: String,
        totalPages: Int,
        initialPage: Int = 0,
        preferredPorts: List<Int> = listOf(8088, 8089, 8090, 8091, 8092, 0),
        onRemotePageStep: ((Int) -> Unit)? = null,
        renderPagePng: suspend (Int) -> ByteArray?
    ) {
        stopCasting()
        sessionToken++
        val activeToken = sessionToken
        pageRenderer = renderPagePng
        onRemotePageChange = onRemotePageStep

        val safeTotal = totalPages.coerceAtLeast(1)
        val safePage = initialPage.coerceIn(0, safeTotal - 1)

        val openedSocket = openServerSocket(preferredPorts)
        if (openedSocket == null) {
            _status.value = TvCastStatus(
                isRunning = false,
                documentTitle = title,
                currentPage = safePage,
                totalPages = safeTotal,
                errorMessage = "Unable to open a local network port for TV Cast."
            )
            return
        }

        serverSocket = openedSocket
        val boundPort = openedSocket.localPort
        val endpoints = TvCastNetworkHelper.listReachableEndpoints(boundPort)
        revisionCounter.incrementAndGet()

        _status.value = TvCastStatus(
            isRunning = true,
            port = boundPort,
            endpoints = endpoints,
            documentTitle = title,
            currentPage = safePage,
            totalPages = safeTotal,
            isBlankScreen = false,
            activeExternalDisplayName = null,
            errorMessage = null
        )

        serverJob = scope.launch {
            while (isActive && !openedSocket.isClosed) {
                val client = runCatching { openedSocket.accept() }.getOrNull() ?: break
                launch {
                    handleHttpClient(client, activeToken)
                }
            }
        }

        // If an HDMI / Miracast presentation display is already attached, mirror automatically
        if (context != null && TvCastNetworkHelper.listPresentationDisplays(context).isNotEmpty()) {
            scope.launch(Dispatchers.Main) {
                attachFirstExternalDisplay(context)
            }
        }
    }

    fun refreshEndpoints() {
        val current = _status.value
        if (!current.isRunning) return
        _status.value = current.copy(
            endpoints = TvCastNetworkHelper.listReachableEndpoints(current.port)
        )
    }

    fun updateDocumentOrPage(
        title: String? = null,
        currentPage: Int? = null,
        totalPages: Int? = null,
        invalidateCache: Boolean = false
    ) {
        val cur = _status.value
        if (!cur.isRunning) return
        if (invalidateCache) {
            synchronized(cacheLock) {
                pageCache.clear()
            }
            sessionToken++
        }
        val nextTotal = (totalPages ?: cur.totalPages).coerceAtLeast(1)
        val nextPage = (currentPage ?: cur.currentPage).coerceIn(0, nextTotal - 1)
        val nextTitle = title ?: cur.documentTitle
        if (invalidateCache || nextPage != cur.currentPage || nextTotal != cur.totalPages || nextTitle != cur.documentTitle) {
            revisionCounter.incrementAndGet()
        }
        _status.value = cur.copy(
            documentTitle = nextTitle,
            currentPage = nextPage,
            totalPages = nextTotal
        )
        refreshExternalDisplayFrame()
    }

    fun stepPage(delta: Int) {
        val cur = _status.value
        if (!cur.isRunning || cur.totalPages <= 0) return
        val next = (cur.currentPage + delta).coerceIn(0, cur.totalPages - 1)
        if (next != cur.currentPage) {
            updateDocumentOrPage(currentPage = next)
            val callback = onRemotePageChange
            if (callback != null) {
                scope.launch(Dispatchers.Main) {
                    callback(next)
                }
            }
        }
    }

    fun toggleBlankScreen() {
        val cur = _status.value
        if (!cur.isRunning) return
        revisionCounter.incrementAndGet()
        _status.value = cur.copy(isBlankScreen = !cur.isBlankScreen)
        refreshExternalDisplayFrame()
    }

    fun toggleExternalDisplayMirror(context: Context): Boolean {
        val cur = _status.value
        if (!cur.isRunning) return false
        if (activePresentation != null) {
            dismissExternalPresentation()
            return false
        }
        return attachFirstExternalDisplay(context)
    }

    private fun attachFirstExternalDisplay(context: Context): Boolean {
        val displays = TvCastNetworkHelper.listPresentationDisplays(context)
        val target = displays.firstOrNull() ?: return false
        return runCatching {
            activePresentation?.dismiss()
            val pres = ExternalDisplayCastPresentation(context, target)
            pres.show()
            activePresentation = pres
            _status.value = _status.value.copy(activeExternalDisplayName = target.name ?: "External TV")
            refreshExternalDisplayFrame()
            true
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach Presentation display", err)
        }.getOrDefault(false)
    }

    private fun dismissExternalPresentation() {
        runCatching { activePresentation?.dismiss() }
        activePresentation = null
        _status.value = _status.value.copy(activeExternalDisplayName = null)
    }

    private fun refreshExternalDisplayFrame() {
        val pres = activePresentation ?: return
        val cur = _status.value
        if (!cur.isRunning) return
        if (cur.isBlankScreen) {
            scope.launch(Dispatchers.Main) {
                pres.showBlank("Screen paused on phone")
            }
            return
        }
        val targetPage = cur.currentPage
        scope.launch(Dispatchers.Default) {
            val pngBytes = getOrRenderPagePng(targetPage, sessionToken) ?: return@launch
            val bmp = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size) ?: return@launch
            withContext(Dispatchers.Main) {
                if (activePresentation === pres && !_status.value.isBlankScreen) {
                    pres.showBitmap(bmp)
                } else {
                    bmp.recycle()
                }
            }
        }
    }

    fun stopCasting() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        pageRenderer = null
        onRemotePageChange = null
        dismissExternalPresentation()
        synchronized(cacheLock) {
            pageCache.clear()
        }
        _status.value = TvCastStatus()
    }

    private fun openServerSocket(ports: List<Int>): ServerSocket? {
        for (port in ports) {
            val sock = runCatching {
                ServerSocket(port).apply {
                    reuseAddress = true
                }
            }.getOrNull()
            if (sock != null) return sock
        }
        return null
    }

    private suspend fun getOrRenderPagePng(pageIndex: Int, expectedToken: Int): ByteArray? {
        val key = "$expectedToken:$pageIndex"
        synchronized(cacheLock) {
            pageCache[key]?.let { return it }
        }
        val renderer = pageRenderer ?: return null
        val rendered = runCatching { renderer(pageIndex) }.getOrNull() ?: return null
        if (sessionToken == expectedToken) {
            synchronized(cacheLock) {
                pageCache[key] = rendered
            }
        }
        return rendered
    }

    private fun handleHttpClient(socket: Socket, expectedToken: Int) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 10_000
                val input = BufferedInputStream(client.getInputStream())
                val requestLine = readHttpLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawTarget = parts[1]

                // Drain remaining request headers until blank line
                var headerLine = readHttpLine(input)
                while (!headerLine.isNullOrEmpty()) {
                    headerLine = readHttpLine(input)
                }

                val pathOnly = rawTarget.substringBefore('?')
                val queryPart = rawTarget.substringAfter('?', "")
                val out = client.getOutputStream()

                when {
                    (method == "GET" || method == "HEAD") && pathOnly == "/" -> {
                        val html = buildTvViewerHtml(_status.value.documentTitle).toByteArray(StandardCharsets.UTF_8)
                        writeHttpResponse(
                            out = out,
                            statusCode = 200,
                            statusText = "OK",
                            contentType = "text/html; charset=utf-8",
                            body = if (method == "HEAD") ByteArray(0) else html,
                            contentLengthOverride = html.size
                        )
                    }

                    (method == "GET" || method == "HEAD") && pathOnly == "/api/state" -> {
                        val jsonBytes = buildStateJson().toByteArray(StandardCharsets.UTF_8)
                        writeHttpResponse(
                            out = out,
                            statusCode = 200,
                            statusText = "OK",
                            contentType = "application/json; charset=utf-8",
                            body = if (method == "HEAD") ByteArray(0) else jsonBytes,
                            contentLengthOverride = jsonBytes.size
                        )
                    }

                    (method == "POST" || method == "GET") && pathOnly == "/api/nav" -> {
                        val dir = parseQueryParam(queryPart, "dir")
                        when (dir) {
                            "next" -> stepPage(1)
                            "prev" -> stepPage(-1)
                            "blank" -> toggleBlankScreen()
                        }
                        val jsonBytes = buildStateJson().toByteArray(StandardCharsets.UTF_8)
                        writeHttpResponse(
                            out = out,
                            statusCode = 200,
                            statusText = "OK",
                            contentType = "application/json; charset=utf-8",
                            body = jsonBytes,
                            contentLengthOverride = jsonBytes.size
                        )
                    }

                    (method == "GET" || method == "HEAD") && pathOnly.startsWith("/page/") && pathOnly.endsWith(".png") -> {
                        val numStr = pathOnly.removePrefix("/page/").removeSuffix(".png")
                        val pageIdx = numStr.toIntOrNull()
                        val cur = _status.value
                        if (pageIdx == null || pageIdx !in 0 until cur.totalPages.coerceAtLeast(1)) {
                            writeSimpleStatus(out, 404, "Not Found", "Page out of range")
                        } else {
                            val png = runBlocking(Dispatchers.Default) {
                                getOrRenderPagePng(pageIdx, expectedToken)
                            }
                            if (png == null) {
                                writeSimpleStatus(out, 500, "Internal Server Error", "Render failed")
                            } else {
                                writeHttpResponse(
                                    out = out,
                                    statusCode = 200,
                                    statusText = "OK",
                                    contentType = "image/png",
                                    body = if (method == "HEAD") ByteArray(0) else png,
                                    contentLengthOverride = png.size
                                )
                            }
                        }
                    }

                    else -> writeSimpleStatus(out, 404, "Not Found", "Not Found")
                }
            }
        }
    }

    private fun buildStateJson(): String {
        val cur = _status.value
        return buildJsonObject {
            put("version", revisionCounter.get())
            put("title", cur.documentTitle)
            put("page", cur.currentPage)
            put("total", cur.totalPages)
            put("blank", cur.isBlankScreen)
        }.toString()
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream()
        var b: Int
        while (true) {
            try {
                b = input.read()
            } catch (_: EOFException) {
                b = -1
            }
            if (b == -1) {
                return if (buf.size() == 0) null else buf.toString(StandardCharsets.US_ASCII.name())
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) buf.write(b)
            if (buf.size() > 8192) break
        }
        return buf.toString(StandardCharsets.US_ASCII.name())
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split('&').firstNotNullOfOrNull { pair ->
            val eq = pair.indexOf('=')
            val k = if (eq >= 0) pair.substring(0, eq) else pair
            if (k == key) {
                val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
                runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            } else {
                null
            }
        }
    }

    private fun writeSimpleStatus(out: OutputStream, code: Int, reason: String, message: String) {
        val bytes = message.toByteArray(StandardCharsets.UTF_8)
        writeHttpResponse(out, code, reason, "text/plain; charset=utf-8", bytes, bytes.size)
    }

    private fun writeHttpResponse(
        out: OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String,
        body: ByteArray,
        contentLengthOverride: Int
    ) {
        val headers = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(contentLengthOverride).append("\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        out.write(headers)
        if (body.isNotEmpty()) {
            out.write(body)
        }
        out.flush()
    }

    private fun escapeHtml(raw: String): String = buildString(raw.length) {
        raw.forEach { ch ->
            when (ch) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    internal fun buildTvViewerHtml(documentTitle: String): String {
        val safeTitle = escapeHtml(documentTitle.ifBlank { "Paperly Screen Cast" })
        return """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
              <title>$safeTitle — Paperly Screen Cast</title>
              <style>
                * { box-sizing: border-box; margin: 0; padding: 0; }
                html, body {
                  width: 100%; height: 100%;
                  background: #0b0c0e; color: #f5f5f5;
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                  overflow: hidden;
                }
                #stage {
                  position: fixed; inset: 0;
                  display: flex; align-items: center; justify-content: center;
                  background: #0b0c0e;
                  transition: background 200ms ease;
                }
                #stage.lightBg {
                  background: #eef1f5;
                }
                #slideImg {
                  max-width: 100vw; max-height: 100vh;
                  width: auto; height: auto;
                  object-fit: contain;
                  box-shadow: 0 18px 48px rgba(0,0,0,0.55);
                  transition: opacity 160ms ease;
                }
                #slideImg.fillMode {
                  width: 100vw; height: 100vh;
                  object-fit: cover;
                }
                #blankOverlay {
                  position: fixed; inset: 0;
                  display: none; flex-direction: column;
                  align-items: center; justify-content: center;
                  background: #07080a; color: #b7bcc4;
                  gap: 10px; text-align: center; padding: 24px;
                }
                #hud {
                  position: fixed; left: 20px; right: 20px; bottom: 20px;
                  display: flex; align-items: center; justify-content: space-between;
                  flex-wrap: wrap;
                  background: rgba(20, 22, 26, 0.84);
                  backdrop-filter: blur(12px);
                  border: 1px solid rgba(255,255,255,0.12);
                  border-radius: 16px;
                  padding: 10px 16px;
                  gap: 10px;
                  transition: opacity 250ms ease;
                }
                #hud.hidden { opacity: 0; pointer-events: none; }
                .title { font-size: 15px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 42vw; }
                .controls { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; flex-shrink: 0; }
                button {
                  background: rgba(255,255,255,0.12); color: #fff;
                  border: 1px solid rgba(255,255,255,0.18);
                  border-radius: 10px; padding: 8px 12px;
                  font-size: 13px; font-weight: 600; cursor: pointer;
                }
                button:focus, button:hover { background: #c4501b; border-color: #c4501b; }
                .badge { font-size: 13px; font-variant-numeric: tabular-nums; color: #e2e4e8; }
              </style>
            </head>
            <body>
              <div id="stage">
                <img id="slideImg" alt="Cast document page" />
              </div>
              <div id="blankOverlay">
                <div style="font-size:22px;font-weight:700;color:#fff;">Display Paused</div>
                <div style="font-size:15px;">Resume from Paperly on your phone whenever ready.</div>
              </div>
              <div id="hud">
                <div id="docTitle" class="title">$safeTitle</div>
                <div class="controls">
                  <button onclick="sendNav('prev')">&#9664; Prev</button>
                  <span id="pageLabel" class="badge">1 / 1</span>
                  <button onclick="sendNav('next')">Next &#9654;</button>
                  <button id="fitBtn" onclick="toggleFit()">Fill</button>
                  <button id="bgBtn" onclick="toggleBackdrop()">Light Bg</button>
                  <button onclick="toggleFullscreen()">Fullscreen</button>
                </div>
              </div>
              <script>
                let lastKey = '';
                let hudTimer = null;
                let fillScreen = false;
                let lightBg = false;
                const stageEl = document.getElementById('stage');
                const imgEl = document.getElementById('slideImg');
                const blankEl = document.getElementById('blankOverlay');
                const pageEl = document.getElementById('pageLabel');
                const titleEl = document.getElementById('docTitle');
                const hudEl = document.getElementById('hud');
                const fitBtn = document.getElementById('fitBtn');
                const bgBtn = document.getElementById('bgBtn');

                function showHudTemporarily() {
                  hudEl.classList.remove('hidden');
                  clearTimeout(hudTimer);
                  hudTimer = setTimeout(() => hudEl.classList.add('hidden'), 3500);
                }

                function toggleFit() {
                  fillScreen = !fillScreen;
                  imgEl.classList.toggle('fillMode', fillScreen);
                  fitBtn.textContent = fillScreen ? 'Fit' : 'Fill';
                  showHudTemporarily();
                }

                function toggleBackdrop() {
                  lightBg = !lightBg;
                  stageEl.classList.toggle('lightBg', lightBg);
                  bgBtn.textContent = lightBg ? 'Dark Bg' : 'Light Bg';
                  showHudTemporarily();
                }

                async function sendNav(dir) {
                  showHudTemporarily();
                  try {
                    const res = await fetch('/api/nav?dir=' + encodeURIComponent(dir), { method: 'POST' });
                    if (res.ok) applyState(await res.json());
                  } catch (e) {}
                }

                function toggleFullscreen() {
                  if (!document.fullscreenElement) {
                    document.documentElement.requestFullscreen?.().catch(() => {});
                  } else {
                    document.exitFullscreen?.().catch(() => {});
                  }
                }

                function applyState(st) {
                  if (!st) return;
                  if (st.title) titleEl.textContent = st.title;
                  const total = Math.max(1, st.total || 1);
                  const page = Math.max(0, Math.min(total - 1, st.page || 0));
                  pageEl.textContent = (page + 1) + ' / ' + total;
                  if (st.blank) {
                    blankEl.style.display = 'flex';
                    imgEl.style.opacity = '0';
                    lastKey = 'blank:' + st.version;
                    return;
                  }
                  blankEl.style.display = 'none';
                  const key = st.version + ':' + page;
                  if (key !== lastKey) {
                    lastKey = key;
                    const loader = new Image();
                    loader.onload = () => {
                      imgEl.src = loader.src;
                      imgEl.style.opacity = '1';
                    };
                    loader.src = '/page/' + page + '.png?rev=' + encodeURIComponent(st.version);
                  }
                }

                async function pollState() {
                  try {
                    const res = await fetch('/api/state', { cache: 'no-store' });
                    if (res.ok) applyState(await res.json());
                  } catch (e) {}
                }

                document.addEventListener('mousemove', showHudTemporarily);
                document.addEventListener('touchstart', showHudTemporarily);
                document.addEventListener('keydown', (e) => {
                  if (e.key === 'ArrowRight' || e.key === 'PageDown' || e.key === ' ') sendNav('next');
                  else if (e.key === 'ArrowLeft' || e.key === 'PageUp') sendNav('prev');
                  else if (e.key === 'b' || e.key === 'B') sendNav('blank');
                  else if (e.key === 'f' || e.key === 'F') toggleFullscreen();
                  else showHudTemporarily();
                });

                showHudTemporarily();
                pollState();
                setInterval(pollState, 450);
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}

private class ExternalDisplayCastPresentation(
    outerContext: Context,
    display: Display
) : Presentation(outerContext, display) {

    private var imageView: ImageView? = null
    private var blankLabel: TextView? = null
    private var lastBitmap: Bitmap? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#0B0C0E"))
        }
        val iv = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val tv = TextView(context).apply {
            setTextColor(Color.LTGRAY)
            textSize = 20f
            gravity = Gravity.CENTER
            visibility = android.view.View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(iv)
        root.addView(tv)
        imageView = iv
        blankLabel = tv
        setContentView(root)
    }

    fun showBitmap(bitmap: Bitmap) {
        blankLabel?.visibility = android.view.View.GONE
        imageView?.visibility = android.view.View.VISIBLE
        imageView?.setImageBitmap(bitmap)
        if (lastBitmap != null && lastBitmap !== bitmap) {
            lastBitmap?.recycle()
        }
        lastBitmap = bitmap
    }

    fun showBlank(message: String) {
        imageView?.visibility = android.view.View.GONE
        blankLabel?.text = message
        blankLabel?.visibility = android.view.View.VISIBLE
    }

    override fun onStop() {
        super.onStop()
        lastBitmap?.recycle()
        lastBitmap = null
    }
}

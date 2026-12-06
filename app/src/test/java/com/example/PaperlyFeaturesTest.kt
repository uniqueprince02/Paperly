package com.example

import com.example.model.DocType
import com.example.service.CastNetworkKind
import com.example.service.FileOptionAction
import com.example.service.FileOptionsConfig
import com.example.service.OoxmlPptxParser
import com.example.service.ReleaseChangelogCatalog
import com.example.service.ReleaseChangelogEntry
import com.example.service.TvCastManager
import com.example.service.TvCastNetworkHelper
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.model.SlideVisualElement
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

class PaperlyFeaturesTest {

    @After
    fun tearDown() {
        TvCastManager.stopCasting()
    }

    @Test
    fun releaseChangelogCatalog_tracksV1182PlusAndMergesNewReleases() {
        assertTrue(ReleaseChangelogCatalog.isAtLeastMinVersion("v1.18.2"))
        assertTrue(ReleaseChangelogCatalog.isAtLeastMinVersion("Paperly-v1.19.0"))
        assertFalse(ReleaseChangelogCatalog.isAtLeastMinVersion("1.18.1"))

        val sampleGithubReleases = """
            [
              {
                "tag_name": "Paperly-v1.19.0",
                "name": "Paperly v1.19.0",
                "published_at": "2026-12-08T10:15:00Z",
                "html_url": "https://github.com/uniqueprince02/Paperly/releases/tag/Paperly-v1.19.0",
                "draft": false,
                "body": "## Highlights\n- **PPTX Clipart**: Fixed missing illustrations.\n- TV Cast on Wi-Fi and Hotspot.\nsha256: abcdef"
              },
              {
                "tag_name": "v1.18.1",
                "name": "Paperly v1.18.1",
                "published_at": "2026-12-01T10:00:00Z",
                "draft": false,
                "body": "- Older release"
              }
            ]
        """.trimIndent()

        val parsed = ReleaseChangelogCatalog.parseGithubReleasesArrayJson(sampleGithubReleases)
        assertEquals(1, parsed.size)
        assertEquals("1.19.0", parsed[0].versionName)
        assertEquals("2026-12-08", parsed[0].releaseDate)
        assertEquals(
            listOf("Highlights", "PPTX Clipart: Fixed missing illustrations.", "TV Cast on Wi-Fi and Hotspot."),
            parsed[0].highlights
        )

        val merged = ReleaseChangelogCatalog.mergeWithBuiltIn(
            remoteEntries = parsed,
            installedVersionName = "1.18.2",
            availableUpdate = ReleaseChangelogEntry(
                versionName = "1.19.0",
                highlights = parsed[0].highlights
            )
        )
        assertEquals(listOf("1.19.0", "1.18.2"), merged.map { it.versionName })
        assertTrue(merged[0].isAvailableUpdate)
        assertFalse(merged[1].isAvailableUpdate)
    }

    @Test
    fun tvCastNetworkHelper_classifiesWifiAndHotspotEndpoints() {
        val fakeInterfaces = sequenceOf(
            "lo" to listOf(InetAddress.getByName("127.0.0.1")),
            "wlan0" to listOf(InetAddress.getByName("192.168.1.44")),
            "ap0" to listOf(InetAddress.getByName("192.168.43.1"))
        )
        val endpoints = TvCastNetworkHelper.listReachableEndpoints(8088, fakeInterfaces)
        assertEquals(2, endpoints.size)
        // Hotspot is prioritized first, Wi-Fi second
        assertEquals(CastNetworkKind.HOTSPOT, endpoints[0].kind)
        assertEquals("http://192.168.43.1:8088", endpoints[0].url)
        assertEquals(CastNetworkKind.WIFI, endpoints[1].kind)
        assertEquals("http://192.168.1.44:8088", endpoints[1].url)
    }

    @Test
    fun tvCastManager_servesViewerHtmlStateAndRenderedPagePngOverHttp() {
        val samplePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        TvCastManager.startCasting(
            context = null,
            title = "Global-Warming-PPT.ppt",
            totalPages = 3,
            initialPage = 1,
            preferredPorts = listOf(0)
        ) { idx ->
            byteArrayOf(*samplePng, idx.toByte())
        }
        val status = TvCastManager.status.value
        assertTrue(status.isRunning)
        assertTrue(status.port > 0)

        val stateConn = (URL("http://127.0.0.1:${status.port}/api/state").openConnection() as HttpURLConnection)
        assertEquals(200, stateConn.responseCode)
        val stateJson = stateConn.inputStream.bufferedReader().readText()
        assertTrue(stateJson.contains("\"total\":3"))
        assertTrue(stateJson.contains("\"page\":1"))
        stateConn.disconnect()

        val pageConn = (URL("http://127.0.0.1:${status.port}/page/1.png").openConnection() as HttpURLConnection)
        assertEquals(200, pageConn.responseCode)
        assertEquals("image/png", pageConn.contentType)
        val bytes = pageConn.inputStream.readBytes()
        assertArrayEquals(byteArrayOf(*samplePng, 1), bytes)
        pageConn.disconnect()

        val navConn = (URL("http://127.0.0.1:${status.port}/api/nav?dir=next").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
        }
        assertEquals(200, navConn.responseCode)
        val updatedState = navConn.inputStream.bufferedReader().readText()
        assertTrue(updatedState.contains("\"page\":2"))
        navConn.disconnect()
    }

    @Test
    fun fileOptionsConfig_exposesOpenWithOtherAppOnHomeThreeDotsForDocuments() {
        listOf(
            DocType.PDF,
            DocType.DOCX,
            DocType.XLSX,
            DocType.CSV,
            DocType.PPTX,
            DocType.IMAGE,
            DocType.TXT
        ).forEach { type ->
            val spec = FileOptionsConfig.buildMenuSpec(
                docType = type,
                isStarred = false,
                canStar = true,
                canDelete = true
            )
            val openOther = spec.group2.firstOrNull { it.action == FileOptionAction.OPEN_WITH_OTHER_APP }
            assertNotNull("Expected OPEN_WITH_OTHER_APP for $type", openOther)
            assertEquals("Open with other app", openOther!!.label)
            assertTrue(openOther.enabled)
        }
    }

    @Test
    fun ooxmlPptxParser_parsesChromaKeyTransparencyAndTextShadow() {
        val entries = linkedMapOf<String, ByteArray>()
        fun add(name: String, xml: String) {
            entries[name] = xml.toByteArray(Charsets.UTF_8)
        }
        add("[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"/>")
        add(
            "ppt/presentation.xml",
            """
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:sldSz cx="9144000" cy="6858000"/>
              <p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst>
            </p:presentation>
            """.trimIndent()
        )
        add(
            "ppt/_rels/presentation.xml.rels",
            """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="slides/slide1.xml"/>
            </Relationships>
            """.trimIndent()
        )
        add(
            "ppt/slides/_rels/slide1.xml.rels",
            """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rImg1" Target="../media/image1.png"/>
            </Relationships>
            """.trimIndent()
        )
        add(
            "ppt/slides/slide1.xml",
            """
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                   xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:cSld>
                <p:spTree>
                  <p:sp>
                    <p:spPr>
                      <a:xfrm><a:off x="457200" y="300000"/><a:ext cx="6000000" cy="900000"/></a:xfrm>
                    </p:spPr>
                    <p:txBody>
                      <a:p>
                        <a:r>
                          <a:rPr sz="3600" b="1">
                            <a:effectLst><a:outerShdw><a:srgbClr val="333333"/></a:outerShdw></a:effectLst>
                          </a:rPr>
                          <a:t>We can stop global warming!</a:t>
                        </a:r>
                      </a:p>
                    </p:txBody>
                  </p:sp>
                  <p:pic>
                    <p:blipFill>
                      <a:blip r:embed="rImg1">
                        <a:clrChange>
                          <a:clrFrom><a:srgbClr val="B3DB47"/></a:clrFrom>
                          <a:clrTo><a:srgbClr val="B3DB47"><a:alpha val="0"/></a:srgbClr></a:clrTo>
                        </a:clrChange>
                      </a:blip>
                    </p:blipFill>
                    <p:spPr>
                      <a:xfrm><a:off x="914400" y="1828800"/><a:ext cx="2743200" cy="2743200"/></a:xfrm>
                    </p:spPr>
                  </p:pic>
                </p:spTree>
              </p:cSld>
            </p:sld>
            """.trimIndent()
        )
        entries["ppt/media/image1.png"] = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

        val slides = OoxmlPptxParser.parse(entries)
        assertEquals(1, slides.size)
        val slide = slides[0]
        assertEquals("We can stop global warming!", slide.title)
        val shapeEl = slide.elements.filterIsInstance<SlideVisualElement.ShapeElement>().first()
        val run = shapeEl.textBody!!.paragraphs.first().runs.first()
        assertTrue(run.shadow)
        assertEquals(0xFF333333.toInt(), run.shadowColorArgb)

        val picEl = slide.elements.filterIsInstance<SlideVisualElement.PictureElement>().first()
        assertEquals(0xFFB3DB47.toInt(), picEl.transparentColorArgb)
    }
}

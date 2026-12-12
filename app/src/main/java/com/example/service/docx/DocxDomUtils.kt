package com.example.service.docx

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

internal object DocxDomUtils {

    fun parseDom(xmlBytes: ByteArray): Document {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        return dbf.newDocumentBuilder().parse(xmlBytes.inputStream())
    }

    fun findEntry(entries: Map<String, ByteArray>, path: String): ByteArray? {
        val clean = path.removePrefix("/")
        entries[clean]?.let { return it }
        return entries.entries.firstOrNull { it.key.removePrefix("/").equals(clean, ignoreCase = true) }?.value
    }

    fun findFirstChild(parent: Element, tagName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) return n
        }
        return null
    }

    fun findLastChild(parent: Element, tagName: String): Element? {
        var found: Element? = null
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) found = n
        }
        return found
    }

    fun findDirectChildren(parent: Element, tagName: String): List<Element> {
        val out = mutableListOf<Element>()
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) out.add(n)
        }
        return out
    }

    fun findFirstDescendant(parent: Element, tagName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName == tagName) return el
                val deeper = findFirstDescendant(el, tagName)
                if (deeper != null) return deeper
            }
        }
        return null
    }

    fun findDescendants(parent: Element, tagName: String): List<Element> {
        val out = mutableListOf<Element>()
        fun walk(el: Element) {
            val list = el.childNodes
            for (i in 0 until list.length) {
                val c = list.item(i) as? Element ?: continue
                if (c.tagName == tagName) out.add(c)
                walk(c)
            }
        }
        walk(parent)
        return out
    }

    fun localName(el: Element): String = el.tagName.substringAfter(':')

    fun findFirstChildByLocal(parent: Element, localName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (localName(el) == localName) return el
            }
        }
        return null
    }

    fun findDirectChildrenByLocal(parent: Element, localName: String): List<Element> {
        val out = mutableListOf<Element>()
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (localName(el) == localName) out.add(el)
            }
        }
        return out
    }

    fun attrLocal(el: Element?, vararg names: String): String {
        if (el == null) return ""
        for (name in names) {
            val v = el.getAttribute(name)
            if (v.isNotEmpty()) return v
        }
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i) ?: continue
            val local = a.nodeName.substringAfter(':')
            if (local in names && a.nodeValue.isNotEmpty()) return a.nodeValue
        }
        return ""
    }

    fun escapeXml(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(c)
            }
        }
    }

    fun escapeHtml(s: String): String = escapeXml(s)

    fun attrBool(el: Element?, attrName: String = "w:val"): Boolean? {
        if (el == null) return null
        val v = el.getAttribute(attrName).trim()
        return v != "0" && !v.equals("false", ignoreCase = true)
    }

    fun normalizeHexColor(raw: String?): String? {
        val v = raw?.trim().orEmpty()
        if (v.isBlank() || v.equals("auto", true) || v.equals("none", true) || v.equals("transparent", true)) return null
        val clean = v.removePrefix("#")
        return if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            "#${clean.uppercase(Locale.US)}"
        } else null
    }

    fun highlightNameToHex(name: String?): String? = when (name?.lowercase(Locale.US)) {
        "yellow" -> "#FFFF00"
        "green" -> "#00FF00"
        "cyan" -> "#00FFFF"
        "magenta" -> "#FF00FF"
        "blue" -> "#0000FF"
        "red" -> "#FF0000"
        "darkblue" -> "#000080"
        "darkcyan" -> "#008080"
        "darkgreen" -> "#008000"
        "darkmagenta" -> "#800080"
        "darkred" -> "#800000"
        "darkyellow" -> "#808000"
        "black" -> "#000000"
        "white" -> "#FFFFFF"
        "lightgray", "lightGray" -> "#D3D3D3"
        "darkgray", "darkGray" -> "#A9A9A9"
        else -> null
    }

    fun mapAlignment(jc: String?): String = when (jc?.lowercase(Locale.US)) {
        "center" -> "center"
        "right", "end" -> "right"
        "both", "distribute" -> "justify"
        else -> "left"
    }

    fun fmtPt(v: Float): String = "%.2fpt".format(Locale.US, v)
    fun fmtPx(v: Float): String = "%.1fpx".format(Locale.US, v)
}

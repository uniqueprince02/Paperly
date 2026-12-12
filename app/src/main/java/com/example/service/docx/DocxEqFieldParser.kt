package com.example.service.docx

import com.example.service.docx.DocxDomUtils.escapeHtml

/**
 * Parses Word legacy `{ EQ ... }` math field instructions (`w:fldSimple` / `w:fldChar` + `w:instrText`)
 * into structured `.omml-math` HTML and readable plain text when cached results are absent or incomplete.
 */
internal object DocxEqFieldParser {

    fun isEqField(rawInstr: String): Boolean {
        val trimmed = rawInstr.trimStart()
        if (trimmed.length < 2) return false
        if (!trimmed.startsWith("EQ", ignoreCase = true)) return false
        return trimmed.length == 2 || trimmed[2].isWhitespace() || trimmed[2] == '\\'
    }

    fun parseEqFieldToHtml(rawInstr: String): String? {
        if (!isEqField(rawInstr)) return null
        val body = rawInstr.trimStart().drop(2).trim()
        if (body.isEmpty()) return null
        val parser = Parser(body)
        val rendered = parser.parseSequence(stopOnParens = false).trim()
        if (rendered.isBlank()) return null
        return "<span class=\"omml-math\">$rendered</span>"
    }

    fun parseEqFieldToPlainText(rawInstr: String): String? {
        val html = parseEqFieldToHtml(rawInstr) ?: return null
        return html
            .replace(Regex("<[^>]*>"), " ")
            .replace("&thinsp;", "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseSequence(stopOnParens: Boolean, stopOnComma: Boolean = false): String {
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos]
                when {
                    stopOnParens && c == ')' -> break
                    stopOnComma && c == ',' -> break
                    c == '\\' -> {
                        if (pos + 1 < src.length) {
                            val next = src[pos + 1]
                            if (next == '*' || next == '!') {
                                // Field formatting switch like \* MERGEFORMAT -> skip remainder of token
                                skipMergeSwitch()
                            } else if (next.isLetter()) {
                                sb.append(parseSwitchCommand())
                            } else {
                                pos += 2
                                sb.append(escapeHtml(next.toString()))
                            }
                        } else {
                            pos++
                        }
                    }
                    else -> {
                        val start = pos
                        while (pos < src.length) {
                            val ch = src[pos]
                            if (ch == '\\' || (stopOnParens && ch == ')') || (stopOnComma && ch == ',')) break
                            pos++
                        }
                        sb.append(escapeHtml(src.substring(start, pos)))
                    }
                }
            }
            return sb.toString()
        }

        private fun skipMergeSwitch() {
            pos += 2
            while (pos < src.length && src[pos].isWhitespace()) pos++
            while (pos < src.length && !src[pos].isWhitespace() && src[pos] != ')' && src[pos] != '\\') pos++
        }

        private fun parseArgs(): List<String> {
            skipWs()
            if (pos >= src.length || src[pos] != '(') return emptyList()
            pos++ // consume '('
            val args = mutableListOf<String>()
            while (pos < src.length) {
                val arg = parseSequence(stopOnParens = true, stopOnComma = true).trim()
                args.add(arg)
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == ')') {
                    pos++
                }
                break
            }
            return args
        }

        private fun parseSwitchCommand(): String {
            pos++ // consume '\'
            val cmdStart = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(cmdStart, pos).lowercase()

            // Collect chained sub-switches such as \s\up5, \i\su, \b\lc\{\rc\}, \a\ac\co2
            val subSwitches = mutableListOf<String>()
            while (true) {
                skipWs()
                if (pos + 1 < src.length && src[pos] == '\\' && src[pos + 1].isLetter()) {
                    pos++ // consume '\'
                    val sStart = pos
                    while (pos < src.length && (src[pos].isLetterOrDigit())) pos++
                    val sub = src.substring(sStart, pos)
                    // Consume optional delimited argument right after \lc or \rc if any
                    if (sub.startsWith("lc", true) || sub.startsWith("rc", true)) {
                        if (pos < src.length && src[pos] == '\\' && pos + 1 < src.length) {
                            val esc = src[pos + 1]
                            pos += 2
                            subSwitches.add("$sub:$esc")
                            continue
                        } else if (pos < src.length && !src[pos].isWhitespace() && src[pos] != '(') {
                            val ch = src[pos]
                            pos++
                            subSwitches.add("$sub:$ch")
                            continue
                        }
                    }
                    subSwitches.add(sub.lowercase())
                } else {
                    break
                }
            }

            val args = parseArgs()
            return when (cmd) {
                "f" -> {
                    val num = args.getOrElse(0) { "" }
                    val den = args.getOrElse(1) { "" }
                    "<span class=\"omml-frac\"><span class=\"omml-num\">$num</span><span class=\"omml-den\">$den</span></span>"
                }
                "r" -> {
                    val (deg, body) = if (args.size >= 2) {
                        args[0] to args[1]
                    } else {
                        "" to args.getOrElse(0) { "" }
                    }
                    val degHtml = if (deg.isNotBlank()) "<span class=\"omml-rad-deg\">$deg</span>" else ""
                    val radSvg = """<span class="omml-rad-sign"><svg viewBox="0 0 12 24" preserveAspectRatio="none" style="width:100%;height:100%;display:block;overflow:visible;"><polyline points="0.5,14 2.8,13 5.2,22.5 11.2,0.8 12,0.8" fill="none" stroke="currentColor" stroke-width="1.35" vector-effect="non-scaling-stroke" stroke-linejoin="round"/></svg></span>"""
                    "<span class=\"omml-rad\">$degHtml$radSvg<span class=\"omml-rad-body\">$body</span></span>"
                }
                "s" -> {
                    val isUp = subSwitches.any { it.startsWith("up") }
                    val isDo = subSwitches.any { it.startsWith("do") }
                    when {
                        isUp -> "<sup>${args.joinToString(", ")}</sup>"
                        isDo -> "<sub>${args.joinToString(", ")}</sub>"
                        args.size >= 2 -> "<span class=\"omml-subsup\"><span>${args[0]}</span><span>${args[1]}</span></span>"
                        else -> "<sup>${args.getOrElse(0) { "" }}</sup>"
                    }
                }
                "i" -> {
                    val op = when {
                        subSwitches.any { it == "su" } -> "∑"
                        subSwitches.any { it == "pr" } -> "∏"
                        else -> "∫"
                    }
                    val low = args.getOrElse(0) { "" }
                    val upp = args.getOrElse(1) { "" }
                    val integrand = args.getOrElse(2) { "" }
                    val lim = if (low.isNotBlank() || upp.isNotBlank()) {
                        "<span class=\"omml-subsup\"><span>$upp</span><span>$low</span></span>"
                    } else ""
                    "<span class=\"omml-nary\"><span class=\"omml-nary-op\">$op</span>$lim<span>$integrand</span></span>"
                }
                "b" -> {
                    val leftChr = subSwitches.firstOrNull { it.startsWith("lc:") }?.substringAfter(':') ?: "("
                    val rightChr = subSwitches.firstOrNull { it.startsWith("rc:") }?.substringAfter(':') ?: ")"
                    val inner = args.joinToString(", ")
                    "<span class=\"omml-delim\"><span style=\"padding:0 0.5pt;font-size:1.12em;\">${escapeHtml(leftChr)}</span><span class=\"omml-delim-mid\">$inner</span><span style=\"padding:0 0.5pt;font-size:1.12em;\">${escapeHtml(rightChr)}</span></span>"
                }
                "o" -> {
                    val base = args.getOrElse(0) { "" }
                    if (args.size <= 1) "<span class=\"omml-bar-top\">$base</span>"
                    else args.joinToString("")
                }
                "x" -> "<span class=\"omml-box\">${args.joinToString(", ")}</span>"
                "a" -> {
                    val cols = subSwitches.firstOrNull { it.startsWith("co") }?.drop(2)?.toIntOrNull()?.coerceIn(1, 8) ?: 1
                    buildString {
                        append("<table class=\"omml-matrix\">")
                        args.chunked(cols).forEach { row ->
                            append("<tr>")
                            row.forEach { cell -> append("<td>$cell</td>") }
                            append("</tr>")
                        }
                        append("</table>")
                    }
                }
                "l" -> args.joinToString(", ")
                else -> args.joinToString("")
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}

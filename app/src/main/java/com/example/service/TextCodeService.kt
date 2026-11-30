package com.example.service

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.model.DiffKind
import com.example.model.DiffLine
import com.example.model.DocType
import org.json.JSONArray
import org.json.JSONObject

class TextCodeService {

    data class JsonValidationResult(
        val isValid: Boolean,
        val message: String,
        val formatted: String? = null
    )

    fun validateAndFormatJson(raw: String, minify: Boolean = false): JsonValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return JsonValidationResult(false, "JSON content is empty.")
        }
        return try {
            val formatted = when {
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    if (minify) obj.toString() else obj.toString(2)
                }
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    if (minify) arr.toString() else arr.toString(2)
                }
                else -> return JsonValidationResult(false, "JSON must start with '{' or '['.")
            }
            JsonValidationResult(
                isValid = true,
                message = if (minify) "Valid JSON (minified)" else "Valid JSON (prettified)",
                formatted = formatted
            )
        } catch (e: Exception) {
            JsonValidationResult(
                isValid = false,
                message = e.message ?: "Invalid JSON syntax"
            )
        }
    }

    fun findAndReplace(
        text: String,
        query: String,
        replacement: String,
        caseSensitive: Boolean
    ): Pair<String, Int> {
        if (query.isEmpty()) return text to 0
        val regex = Regex(Regex.escape(query), if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
        val matches = regex.findAll(text).count()
        val replaced = regex.replace(text, Regex.escapeReplacement(replacement))
        return replaced to matches
    }

    fun countOccurrences(text: String, query: String, caseSensitive: Boolean): Int {
        if (query.isEmpty()) return 0
        val regex = Regex(Regex.escape(query), if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
        return regex.findAll(text).count()
    }

    fun highlightSyntax(
        text: String,
        docType: DocType,
        isDark: Boolean
    ): AnnotatedString {
        val keyColor = if (isDark) Color(0xFFF07C47) else Color(0xFFC4501B)
        val stringColor = if (isDark) Color(0xFF98C379) else Color(0xFF2E7D52)
        val numberColor = if (isDark) Color(0xFF61AFEF) else Color(0xFF2B5B84)
        val tagColor = if (isDark) Color(0xFFE06C75) else Color(0xFFB33232)
        val commentColor = if (isDark) Color(0xFF8A8078) else Color(0xFF7D726A)

        return buildAnnotatedString {
            append(text)
            when (docType) {
                DocType.JSON -> {
                    Regex("\"([^\"\\\\]|\\\\.)*\"\\s*:").findAll(text).forEach { m ->
                        addStyle(SpanStyle(color = keyColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
                    }
                    Regex(":\\s*\"([^\"\\\\]|\\\\.)*\"").findAll(text).forEach { m ->
                        val qIdx = text.indexOf('"', m.range.first)
                        if (qIdx >= 0) {
                            addStyle(SpanStyle(color = stringColor), qIdx, m.range.last + 1)
                        }
                    }
                    Regex("\\b(true|false|null|-?\\d+(\\.\\d+)?)\\b").findAll(text).forEach { m ->
                        addStyle(SpanStyle(color = numberColor, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
                    }
                }
                DocType.HTML -> {
                    Regex("</?[A-Za-z0-9-]+[^>]*>").findAll(text).forEach { m ->
                        addStyle(SpanStyle(color = tagColor), m.range.first, m.range.last + 1)
                    }
                    Regex("<!--([\\s\\S]*?)-->").findAll(text).forEach { m ->
                        addStyle(SpanStyle(color = commentColor), m.range.first, m.range.last + 1)
                    }
                }
                DocType.MD -> {
                    Regex("(?m)^#{1,6}.*$").findAll(text).forEach { m ->
                        addStyle(SpanStyle(color = keyColor, fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
                    }
                    Regex("`[^`]+`").findAll(text).forEach { m ->
                        addStyle(SpanStyle(color = stringColor), m.range.first, m.range.last + 1)
                    }
                    Regex("\\*\\*[^*]+\\*\\*").findAll(text).forEach { m ->
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
                    }
                }
                else -> Unit
            }
        }
    }

    fun computeDiff(leftText: String, rightText: String): List<DiffLine> {
        val left = leftText.lines()
        val right = rightText.lines()
        val n = left.size
        val m = right.size
        if (n * m > 250_000) {
            // Fast line-by-line fallback for huge files
            val maxLen = maxOf(n, m)
            val result = mutableListOf<DiffLine>()
            for (i in 0 until maxLen) {
                val l = left.getOrNull(i)
                val r = right.getOrNull(i)
                when {
                    l != null && r != null && l == r -> result.add(DiffLine(i + 1, i + 1, l, DiffKind.SAME))
                    l != null && r != null -> {
                        result.add(DiffLine(i + 1, null, l, DiffKind.REMOVED))
                        result.add(DiffLine(null, i + 1, r, DiffKind.ADDED))
                    }
                    l != null -> result.add(DiffLine(i + 1, null, l, DiffKind.REMOVED))
                    r != null -> result.add(DiffLine(null, i + 1, r, DiffKind.ADDED))
                }
            }
            return result
        }

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (left[i] == right[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                left[i] == right[j] -> {
                    result.add(DiffLine(i + 1, j + 1, left[i], DiffKind.SAME))
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(i + 1, null, left[i], DiffKind.REMOVED))
                    i++
                }
                else -> {
                    result.add(DiffLine(null, j + 1, right[j], DiffKind.ADDED))
                    j++
                }
            }
        }
        while (i < n) {
            result.add(DiffLine(i + 1, null, left[i], DiffKind.REMOVED))
            i++
        }
        while (j < m) {
            result.add(DiffLine(null, j + 1, right[j], DiffKind.ADDED))
            j++
        }
        return result
    }
}

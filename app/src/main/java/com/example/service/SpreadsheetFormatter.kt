package com.example.service

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure-Kotlin Excel DataFormatter + Smart Input detector + 1900/1904 Serial Date engine.
 */
object SpreadsheetFormatter {

    private val BUILTIN_FORMATS: Map<Int, String> = mapOf(
        0 to "General",
        1 to "0",
        2 to "0.00",
        3 to "#,##0",
        4 to "#,##0.00",
        5 to "$#,##0;($#,##0)",
        6 to "$#,##0;[Red]($#,##0)",
        7 to "$#,##0.00;($#,##0.00)",
        8 to "$#,##0.00;[Red]($#,##0.00)",
        9 to "0%",
        10 to "0.00%",
        11 to "0.00E+00",
        12 to "# ?/?",
        13 to "# ??/??",
        14 to "dd/mm/yyyy",
        15 to "d-mmm-yy",
        16 to "d-mmm",
        17 to "mmm-yy",
        18 to "h:mm AM/PM",
        19 to "h:mm:ss AM/PM",
        20 to "h:mm",
        21 to "h:mm:ss",
        22 to "dd/mm/yyyy h:mm",
        37 to "#,##0;(#,##0)",
        38 to "#,##0;[Red](#,##0)",
        39 to "#,##0.00;(#,##0.00)",
        40 to "#,##0.00;[Red](#,##0.00)",
        44 to "_($* #,##0.00_);_($* (#,##0.00);_($* \"-\"??_);_(@_)",
        45 to "mm:ss",
        46 to "[h]:mm:ss",
        47 to "mm:ss.0",
        48 to "##0.0E+0",
        49 to "@"
    )

    private val MONTHS_SHORT = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val MONTHS_FULL = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val DAYS_SHORT = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val DAYS_FULL = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

    fun resolveBuiltinFormat(numFmtId: Int): String? = BUILTIN_FORMATS[numFmtId]

    fun effectiveFormat(numberFormat: String?, numFmtId: Int): String {
        if (!numberFormat.isNullOrBlank()) return numberFormat
        return BUILTIN_FORMATS[numFmtId] ?: "General"
    }

    fun isDateFormat(formatCode: String?): Boolean {
        if (formatCode.isNullOrBlank()) return false
        val cleaned = stripLiteralsAndColors(formatCode).lowercase(Locale.US)
        if (cleaned == "general" || cleaned == "@") return false
        if ("%" in cleaned || "e+" in cleaned || "e-" in cleaned) return false
        // Elapsed time [h] / [m] / [s]
        if (Regex("\\[(h|m|s)+]").containsMatchIn(cleaned)) return true
        // Must contain date/time tokens outside numeric symbols
        val hasDateToken = Regex("(^|[^a-z])(y{2,4}|m{1,5}|d{1,4})([^a-z]|$)").containsMatchIn(cleaned)
        val hasTimeToken = Regex("(^|[^a-z])(h{1,2}|s{1,2}|am/pm|a/p)([^a-z]|$)").containsMatchIn(cleaned)
        if (!hasDateToken && !hasTimeToken) return false
        // Avoid false positives like "0.00" or "$#,##0"
        return cleaned.any { it == 'y' || it == 'd' || it == 'h' || it == 's' } ||
            (cleaned.contains("m") && !cleaned.contains("#") && !cleaned.contains("0."))
    }

    fun formatValue(
        rawValue: String,
        numberFormat: String? = null,
        numFmtId: Int = 0,
        date1904: Boolean = false
    ): String {
        if (rawValue.isEmpty()) return ""
        if (rawValue.startsWith("#")) return rawValue // Error literal (#DIV/0!, etc.)
        val fmt = effectiveFormat(numberFormat, numFmtId)
        if (fmt == "@" || fmt.equals("Text", ignoreCase = true)) {
            return rawValue
        }

        val num = rawValue.toDoubleOrNull() ?: return rawValue

        if (fmt.equals("General", ignoreCase = true)) {
            return formatGeneralNumber(num)
        }

        val sections = splitFormatSections(fmt)
        val chosenSection = when {
            num > 0 -> sections.getOrNull(0) ?: fmt
            num < 0 -> sections.getOrNull(1) ?: sections.getOrNull(0) ?: fmt
            else -> sections.getOrNull(2) ?: sections.getOrNull(0) ?: fmt
        }

        val isNegativeSectionExplicit = num < 0 && sections.size >= 2 && sections[1].isNotBlank()
        val effectiveNum = if (isNegativeSectionExplicit) abs(num) else num

        if (isDateFormat(chosenSection)) {
            return formatExcelSerialDate(effectiveNum, chosenSection, date1904)
        }

        val stripped = stripFormatConditionsAndColors(chosenSection)
        if (stripped == "@" || stripped.isBlank()) return formatGeneralNumber(num)

        return formatNumericSection(effectiveNum, stripped, negativePrefixNeeded = (num < 0 && !isNegativeSectionExplicit))
    }

    fun formatCell(
        rawValue: String,
        numberFormat: String? = null,
        numFmtId: Int = 0,
        date1904: Boolean = false
    ): String = formatValue(rawValue, numberFormat, numFmtId, date1904)

    fun adjustDecimals(currentFormat: String?, delta: Int): String {
        val fmt = currentFormat?.takeIf { it.isNotBlank() && !it.equals("General", ignoreCase = true) }
            ?: return if (delta > 0) "0.0" else "0"
        if (isDateFormat(fmt) || fmt == "@") return fmt
        val firstSection = splitFormatSections(fmt).firstOrNull() ?: fmt
        val dotIdx = firstSection.indexOf('.')
        val suffixStart = firstSection.indexOfFirst { it == '%' || it == ';' }.let {
            if (it >= 0) it else firstSection.length
        }
        val currentDec = if (dotIdx in 0 until suffixStart) {
            firstSection.substring(dotIdx + 1, suffixStart).count { it == '0' || it == '#' }
        } else 0
        val nextDec = (currentDec + delta).coerceIn(0, 6)
        val hasPercent = '%' in firstSection
        val currencyPrefix = Regex("^([₹$€£¥])").find(firstSection.trimStart())?.groupValues?.get(1) ?: ""
        val useGrouping = ',' in firstSection
        val core = if (useGrouping) "#,##0" else "0"
        val frac = if (nextDec > 0) "." + "0".repeat(nextDec) else ""
        val pct = if (hasPercent) "%" else ""
        return "$currencyPrefix$core$frac$pct"
    }

    fun formatGeneralNumber(num: Double): String {
        if (num.isNaN() || num.isInfinite()) return "#NUM!"
        if (abs(num) >= 1e11 || (abs(num) > 0 && abs(num) < 1e-9)) {
            return DecimalFormat("0.#####E+00", DecimalFormatSymbols(Locale.US)).format(num)
        }
        val roundedLong = num.roundToLong()
        if (abs(num - roundedLong.toDouble()) < 1e-10 && abs(num) < 1e15) {
            return roundedLong.toString()
        }
        val df = DecimalFormat("0.##########", DecimalFormatSymbols(Locale.US))
        return df.format(num)
    }

    fun serialToCalendar(serial: Double, date1904: Boolean = false): Calendar {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US)
        cal.clear()
        if (date1904) {
            cal.set(1904, Calendar.JANUARY, 1, 0, 0, 0)
        } else {
            // Excel 1900 system has a deliberate leap-year bug at serial 60 (1900-02-29)
            cal.set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
        }
        val wholeDays = floor(serial).toInt()
        val adjustedDays = if (!date1904 && wholeDays in 1..59) wholeDays + 1 else wholeDays
        cal.add(Calendar.DAY_OF_YEAR, adjustedDays)

        val fracDay = (serial - floor(serial)).coerceIn(0.0, 0.999999)
        val totalSeconds = (fracDay * 86400.0).roundToInt()
        val hours = (totalSeconds / 3600) % 24
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        cal.set(Calendar.HOUR_OF_DAY, hours)
        cal.set(Calendar.MINUTE, mins)
        cal.set(Calendar.SECOND, secs)
        return cal
    }

    fun calendarToSerial(year: Int, month1Based: Int, day: Int, hour: Int = 0, minute: Int = 0, second: Int = 0, date1904: Boolean = false): Double {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(year, month1Based - 1, day, 0, 0, 0)
        }
        val epoch = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            if (date1904) set(1904, Calendar.JANUARY, 1, 0, 0, 0)
            else set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
        }
        val diffDays = ((cal.timeInMillis - epoch.timeInMillis) / 86_400_000L).toDouble()
        val timeFrac = (hour * 3600 + minute * 60 + second) / 86400.0
        val adjusted = if (!date1904 && diffDays <= 59.0 && diffDays >= 1.0) diffDays - 1.0 else diffDays
        return adjusted + timeFrac
    }

    private fun formatExcelSerialDate(serial: Double, section: String, date1904: Boolean): String {
        if (serial < 0) return "###"
        val cleaned = stripFormatConditionsAndColors(section)
        val cal = serialToCalendar(serial, date1904)
        val year = cal.get(Calendar.YEAR)
        val month0 = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)

        val lower = cleaned.lowercase(Locale.US)
        val useAmPm = lower.contains("am/pm") || lower.contains("a/p")

        // Handle elapsed hours [h]:mm:ss
        if (lower.contains("[h]")) {
            val totalSec = (serial * 86400.0).roundToLong()
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        }

        val out = StringBuilder()
        var i = 0
        var seenHourRecently = false
        while (i < cleaned.length) {
            val ch = cleaned[i]
            when {
                ch == '"' -> {
                    val endQ = cleaned.indexOf('"', i + 1)
                    if (endQ > i) {
                        out.append(cleaned.substring(i + 1, endQ))
                        i = endQ + 1
                    } else {
                        i++
                    }
                }
                ch == '\\' && i + 1 < cleaned.length -> {
                    out.append(cleaned[i + 1])
                    i += 2
                }
                ch == '[' -> {
                    val endB = cleaned.indexOf(']', i + 1)
                    i = if (endB > i) endB + 1 else i + 1
                }
                ch.lowercaseChar() == 'y' -> {
                    val count = countRun(cleaned, i, 'y')
                    out.append(if (count <= 2) "%02d".format(Locale.US, year % 100) else "%04d".format(Locale.US, year))
                    seenHourRecently = false
                    i += count
                }
                ch.lowercaseChar() == 'd' -> {
                    val count = countRun(cleaned, i, 'd')
                    when (count) {
                        1 -> out.append(day)
                        2 -> out.append("%02d".format(Locale.US, day))
                        3 -> out.append(DAYS_SHORT.getOrElse(dow) { "" })
                        else -> out.append(DAYS_FULL.getOrElse(dow) { "" })
                    }
                    seenHourRecently = false
                    i += count
                }
                ch.lowercaseChar() == 'h' -> {
                    val count = countRun(cleaned, i, 'h')
                    val dispHour = if (useAmPm) {
                        val h12 = hour24 % 12
                        if (h12 == 0) 12 else h12
                    } else hour24
                    out.append(if (count >= 2) "%02d".format(Locale.US, dispHour) else dispHour.toString())
                    seenHourRecently = true
                    i += count
                }
                ch.lowercaseChar() == 's' -> {
                    val count = countRun(cleaned, i, 's')
                    out.append(if (count >= 2) "%02d".format(Locale.US, second) else second.toString())
                    seenHourRecently = false
                    i += count
                }
                ch.lowercaseChar() == 'm' -> {
                    val count = countRun(cleaned, i, 'm')
                    // Check if 's' follows closely (e.g. h:mm or m:ss)
                    val nextLower = cleaned.substring((i + count).coerceAtMost(cleaned.length)).trimStart()
                    val isMinute = seenHourRecently || nextLower.startsWith(":s", ignoreCase = true)
                    if (isMinute) {
                        out.append(if (count >= 2) "%02d".format(Locale.US, minute) else minute.toString())
                    } else {
                        when (count) {
                            1 -> out.append(month0 + 1)
                            2 -> out.append("%02d".format(Locale.US, month0 + 1))
                            3 -> out.append(MONTHS_SHORT.getOrElse(month0) { "" })
                            4 -> out.append(MONTHS_FULL.getOrElse(month0) { "" })
                            else -> out.append(MONTHS_SHORT.getOrElse(month0) { " " }.first())
                        }
                    }
                    seenHourRecently = false
                    i += count
                }
                cleaned.regionMatches(i, "AM/PM", 0, 5, ignoreCase = true) -> {
                    out.append(if (hour24 >= 12) "PM" else "AM")
                    i += 5
                }
                cleaned.regionMatches(i, "A/P", 0, 3, ignoreCase = true) -> {
                    out.append(if (hour24 >= 12) "P" else "A")
                    i += 3
                }
                ch == ';' -> break
                ch == '_' || ch == '*' -> i += 2
                else -> {
                    out.append(ch)
                    if (ch != ':' && ch != ' ') seenHourRecently = false
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun formatNumericSection(num: Double, section: String, negativePrefixNeeded: Boolean): String {
        val percentCount = section.count { it == '%' }
        val scaled = if (percentCount > 0) num * 100.0.pow(percentCount) else num

        if (section.contains("E+", ignoreCase = true) || section.contains("E-", ignoreCase = true)) {
            val dotIdx = section.indexOf('.')
            val eIdx = section.indexOf('E', ignoreCase = true)
            val decimals = if (dotIdx in 0 until eIdx) {
                section.substring(dotIdx + 1, eIdx).count { it == '0' || it == '#' }
            } else 2
            val pattern = buildString {
                append("0")
                if (decimals > 0) {
                    append('.')
                    repeat(decimals) { append('0') }
                }
                append("E00")
            }
            var formatted = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(abs(scaled))
            val ePos = formatted.indexOf('E')
            if (ePos >= 0 && ePos + 1 < formatted.length) {
                val expPart = formatted.substring(ePos + 1)
                if (expPart.startsWith("-")) {
                    val digits = expPart.drop(1).padStart(2, '0')
                    formatted = formatted.substring(0, ePos) + "E-" + digits
                } else {
                    val digits = expPart.padStart(2, '0')
                    val signChar = if (section.contains("E+", ignoreCase = true)) "+" else ""
                    formatted = formatted.substring(0, ePos) + "E$signChar" + digits
                }
            }
            return if (num < 0 && negativePrefixNeeded) "-$formatted" else formatted
        }

        // Extract literal prefix (like $, ₹, €, (, space) and suffix (like %, ))
        val clean = section
            .replace(Regex("_."), "")
            .replace(Regex("\\*."), "")
            .replace("\"", "")
            .replace("\\", "")
        val firstDigitIdx = clean.indexOfFirst { it == '0' || it == '#' || it == '?' || it == '.' }
        if (firstDigitIdx < 0) return clean.ifBlank { formatGeneralNumber(num) }
        val lastDigitIdx = clean.indexOfLast { it == '0' || it == '#' || it == '?' || it == '.' || it == ',' }

        val prefix = clean.substring(0, firstDigitIdx).trimStart()
        val numSpec = clean.substring(firstDigitIdx, lastDigitIdx + 1)
        val suffix = clean.substring(lastDigitIdx + 1)

        val useGrouping = ',' in numSpec
        val dotPos = numSpec.indexOf('.')
        val fracPart = if (dotPos >= 0) numSpec.substring(dotPos + 1) else ""
        val minFrac = fracPart.count { it == '0' }
        val maxFrac = fracPart.count { it == '0' || it == '#' || it == '?' }

        val pattern = buildString {
            append(if (useGrouping) "#,##0" else "0")
            if (maxFrac > 0) {
                append('.')
                repeat(minFrac) { append('0') }
                repeat((maxFrac - minFrac).coerceAtLeast(0)) { append('#') }
            }
        }
        val df = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        val formattedAbs = df.format(abs(scaled))
        val sign = if (num < 0 && negativePrefixNeeded) "-" else ""
        return "$sign$prefix$formattedAbs$suffix"
    }

    private fun countRun(text: String, start: Int, target: Char): Int {
        var i = start
        while (i < text.length && text[i].lowercaseChar() == target.lowercaseChar()) i++
        return i - start
    }

    private fun splitFormatSections(fmt: String): List<String> {
        val sections = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in fmt) {
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    cur.append(ch)
                }
                ch == ';' && !inQuotes -> {
                    sections.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        sections.add(cur.toString())
        return sections
    }

    private fun stripLiteralsAndColors(fmt: String): String =
        fmt.replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("\\[[^]]*]"), "")

    private fun stripFormatConditionsAndColors(fmt: String): String {
        // Keep [h], [m], [s], strip [Red], [Color...], [>=100], [$-409], etc.
        return fmt.replace(Regex("\\[(?!(h|m|s)+])[^]]*]"), "")
    }

    data class SmartInputResult(
        val storedValue: String,
        val suggestedFormat: String? = null
    )

    /**
     * Detects dates (e.g. 01/01/2024, 2024-01-15), percentages (78%), currencies ($12.50 / ₹500),
     * booleans, and numbers while preserving leading zeros if already Text ("@").
     */
    fun parseSmartInput(input: String, date1904: Boolean): SmartInputResult =
        parseSmartInput(input, currentFormat = null)

    fun parseSmartInput(input: String, currentFormat: String? = null): SmartInputResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return SmartInputResult("", null)
        if (trimmed.startsWith("=")) return SmartInputResult(trimmed, null)
        if (currentFormat == "@") return SmartInputResult(input, "@")

        // Preserve leading zero identifiers like "00123" unless user entered decimal like "0.78"
        if (trimmed.length > 1 && trimmed.startsWith("0") && trimmed[1].isDigit() && !trimmed.contains('.')) {
            return SmartInputResult(trimmed, "@")
        }

        // Percentage e.g. 78% or 12.5%
        if (trimmed.endsWith("%")) {
            val num = trimmed.dropLast(1).replace(",", "").trim().toDoubleOrNull()
            if (num != null) {
                val hasDec = "." in trimmed
                return SmartInputResult(
                    storedValue = formatGeneralNumber(num / 100.0),
                    suggestedFormat = if (hasDec) "0.00%" else "0%"
                )
            }
        }

        // Currency e.g. $1,250.50 or ₹500 or €99.00
        val currencyMatch = Regex("^([₹$€£¥])\\s*([+-]?[\\d,]+(?:\\.\\d+)?)$").matchEntire(trimmed)
        if (currencyMatch != null) {
            val sym = currencyMatch.groupValues[1]
            val num = currencyMatch.groupValues[2].replace(",", "").toDoubleOrNull()
            if (num != null) {
                val hasDec = "." in currencyMatch.groupValues[2]
                return SmartInputResult(
                    storedValue = formatGeneralNumber(num),
                    suggestedFormat = if (hasDec) "$sym#,##0.00" else "$sym#,##0"
                )
            }
        }

        // Date dd/mm/yyyy or dd-mm-yyyy or yyyy-mm-dd
        val dmyMatch = Regex("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})$").matchEntire(trimmed)
        if (dmyMatch != null) {
            val p1 = dmyMatch.groupValues[1].toIntOrNull() ?: 0
            val p2 = dmyMatch.groupValues[2].toIntOrNull() ?: 0
            val yr = dmyMatch.groupValues[3].toIntOrNull() ?: 0
            val (day, month) = if (p2 > 12 && p1 in 1..12) p2 to p1 else p1 to p2
            if (month in 1..12 && day in 1..31 && yr in 1900..2200) {
                val serial = calendarToSerial(yr, month, day)
                return SmartInputResult(
                    storedValue = serial.roundToLong().toString(),
                    suggestedFormat = "dd/mm/yyyy"
                )
            }
        }
        val ymdMatch = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").matchEntire(trimmed)
        if (ymdMatch != null) {
            val yr = ymdMatch.groupValues[1].toIntOrNull() ?: 0
            val month = ymdMatch.groupValues[2].toIntOrNull() ?: 0
            val day = ymdMatch.groupValues[3].toIntOrNull() ?: 0
            if (month in 1..12 && day in 1..31 && yr in 1900..2200) {
                val serial = calendarToSerial(yr, month, day)
                return SmartInputResult(
                    storedValue = serial.roundToLong().toString(),
                    suggestedFormat = "yyyy-mm-dd"
                )
            }
        }

        // Grouped numbers like 1,234.56
        if (Regex("^[+-]?\\d{1,3}(,\\d{3})+(\\.\\d+)?$").matches(trimmed)) {
            val num = trimmed.replace(",", "").toDoubleOrNull()
            if (num != null) {
                val hasDec = "." in trimmed
                return SmartInputResult(
                    storedValue = formatGeneralNumber(num),
                    suggestedFormat = if (hasDec) "#,##0.00" else "#,##0"
                )
            }
        }

        return SmartInputResult(input, null)
    }

    fun formatDateNowSerial(includeDate: Boolean, includeTime: Boolean): SmartInputResult {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hr = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val sec = cal.get(Calendar.SECOND)
        return when {
            includeDate && !includeTime -> SmartInputResult(
                calendarToSerial(year, month, day).roundToLong().toString(),
                "dd/mm/yyyy"
            )
            !includeDate && includeTime -> {
                val frac = (hr * 3600 + min * 60 + sec) / 86400.0
                SmartInputResult(String.format(Locale.US, "%.6f", frac), "h:mm AM/PM")
            }
            else -> {
                val serial = calendarToSerial(year, month, day, hr, min, sec)
                SmartInputResult(String.format(Locale.US, "%.6f", serial), "dd/mm/yyyy h:mm")
            }
        }
    }

    @Suppress("unused")
    private fun unusedSimpleDateHelper(millis: Long): String {
        return SimpleDateFormat("dd/MM/yyyy", Locale.US).format(millis)
    }
}

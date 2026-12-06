package com.example.service

import com.example.model.CellRange
import com.example.model.SheetCellKey
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class FormulaCategory(val label: String) {
    SUM("SUM"),
    DATE_TIME("DATE/TIME"),
    ENGINEERING("ENGINEERING"),
    FINANCIAL("FINANCIAL"),
    INFORMATION("INFORMATION"),
    LOGICAL("LOGICAL"),
    LOOKUP("LOOKUP"),
    MATH("MATH"),
    STATISTICAL("STATISTICAL"),
    TEXT("TEXT")
}

data class FormulaDocEntry(
    val name: String,
    val signature: String,
    val description: String,
    val category: FormulaCategory
)

data class FormulaRefHighlight(
    val range: CellRange,
    val colorIndex: Int
)

/**
 * Pure-Kotlin Excel formula tokenizer, AST evaluator, circular reference detector,
 * reference color-highlighter, and 10-category function library.
 */
object SpreadsheetFormulaEngine {

    val FUNCTION_CATALOG: List<FormulaDocEntry> = listOf(
        // SUM
        FormulaDocEntry("SUM", "SUM(number1, [number2], ...)", "Adds all numbers in cells or ranges.", FormulaCategory.SUM),
        FormulaDocEntry("SUMIF", "SUMIF(range, criteria, [sum_range])", "Sums cells that match a single condition.", FormulaCategory.SUM),
        FormulaDocEntry("SUMIFS", "SUMIFS(sum_range, criteria_range1, criteria1, ...)", "Sums cells that satisfy multiple conditions.", FormulaCategory.SUM),
        FormulaDocEntry("SUMPRODUCT", "SUMPRODUCT(array1, [array2], ...)", "Multiplies corresponding components and sums the products.", FormulaCategory.SUM),
        FormulaDocEntry("SUMSQ", "SUMSQ(number1, [number2], ...)", "Returns the sum of the squares of the arguments.", FormulaCategory.SUM),
        FormulaDocEntry("SUBTOTAL", "SUBTOTAL(function_num, ref1, ...)", "Returns a subtotal using a chosen aggregation code (9=SUM, 1=AVG).", FormulaCategory.SUM),

        // DATE/TIME
        FormulaDocEntry("DATE", "DATE(year, month, day)", "Returns the serial number of a particular date.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("DATEVALUE", "DATEVALUE(date_text)", "Converts a date in the form of text to a serial number.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("DAY", "DAY(serial_number)", "Converts a serial number to a day of the month.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("HOUR", "HOUR(serial_number)", "Converts a serial number to an hour.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("MINUTE", "MINUTE(serial_number)", "Converts a serial number to a minute.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("MONTH", "MONTH(serial_number)", "Converts a serial number to a month.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("NOW", "NOW()", "Returns the serial number of the current date and time.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("SECOND", "SECOND(serial_number)", "Converts a serial number to a second.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("TIME", "TIME(hour, minute, second)", "Returns the serial number of a particular time.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("TODAY", "TODAY()", "Returns the serial number of today's date.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("WEEKDAY", "WEEKDAY(serial_number, [return_type])", "Returns the day of the week corresponding to a date.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("YEAR", "YEAR(serial_number)", "Converts a serial number to a year.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("DATEDIF", "DATEDIF(start_date, end_date, unit)", "Calculates days, months (\"M\"), or years (\"Y\") between two dates.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("EDATE", "EDATE(start_date, months)", "Returns the date serial number N months before or after start_date.", FormulaCategory.DATE_TIME),
        FormulaDocEntry("EOMONTH", "EOMONTH(start_date, months)", "Returns the last day of the month N months away.", FormulaCategory.DATE_TIME),

        // ENGINEERING
        FormulaDocEntry("BIN2DEC", "BIN2DEC(number)", "Converts a binary number to decimal.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("BIN2HEX", "BIN2HEX(number, [places])", "Converts a binary number to hexadecimal.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("DEC2BIN", "DEC2BIN(number, [places])", "Converts a decimal number to binary.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("DEC2HEX", "DEC2HEX(number, [places])", "Converts a decimal number to hexadecimal.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("DEC2OCT", "DEC2OCT(number, [places])", "Converts a decimal number to octal.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("HEX2DEC", "HEX2DEC(number)", "Converts a hexadecimal number to decimal.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("HEX2BIN", "HEX2BIN(number, [places])", "Converts a hexadecimal number to binary.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("OCT2DEC", "OCT2DEC(number)", "Converts an octal number to decimal.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("DELTA", "DELTA(number1, [number2])", "Tests whether two values are equal (returns 1 or 0).", FormulaCategory.ENGINEERING),
        FormulaDocEntry("GESTEP", "GESTEP(number, [step])", "Returns 1 if number >= step, else 0.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("BITAND", "BITAND(number1, number2)", "Returns a bitwise 'AND' of two numbers.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("BITOR", "BITOR(number1, number2)", "Returns a bitwise 'OR' of two numbers.", FormulaCategory.ENGINEERING),
        FormulaDocEntry("BITXOR", "BITXOR(number1, number2)", "Returns a bitwise 'XOR' of two numbers.", FormulaCategory.ENGINEERING),

        // FINANCIAL
        FormulaDocEntry("PMT", "PMT(rate, nper, pv, [fv], [type])", "Calculates the payment for a loan based on constant payments and rate.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("FV", "FV(rate, nper, pmt, [pv], [type])", "Returns the future value of an investment.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("PV", "PV(rate, nper, pmt, [fv], [type])", "Returns the present value of an investment.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("NPER", "NPER(rate, pmt, pv, [fv], [type])", "Returns the number of periods for an investment.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("NPV", "NPV(rate, value1, [value2], ...)", "Calculates net present value using a discount rate and cash flows.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("SLN", "SLN(cost, salvage, life)", "Returns straight-line depreciation for one period.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("EFFECT", "EFFECT(nominal_rate, npery)", "Returns the effective annual interest rate.", FormulaCategory.FINANCIAL),
        FormulaDocEntry("NOMINAL", "NOMINAL(effect_rate, npery)", "Returns the annual nominal interest rate.", FormulaCategory.FINANCIAL),

        // INFORMATION
        FormulaDocEntry("ISBLANK", "ISBLANK(value)", "Returns TRUE if the referenced cell is empty.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISERR", "ISERR(value)", "Returns TRUE if value is any error except #N/A.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISERROR", "ISERROR(value)", "Returns TRUE if value is any error value.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISEVEN", "ISEVEN(number)", "Returns TRUE if the number is even.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISLOGICAL", "ISLOGICAL(value)", "Returns TRUE if the value is TRUE or FALSE.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISNA", "ISNA(value)", "Returns TRUE if the value is the #N/A error.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISNUMBER", "ISNUMBER(value)", "Returns TRUE if the value is a number.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISODD", "ISODD(number)", "Returns TRUE if the number is odd.", FormulaCategory.INFORMATION),
        FormulaDocEntry("ISTEXT", "ISTEXT(value)", "Returns TRUE if the value is text.", FormulaCategory.INFORMATION),
        FormulaDocEntry("NA", "NA()", "Returns the #N/A error value.", FormulaCategory.INFORMATION),
        FormulaDocEntry("TYPE", "TYPE(value)", "Returns a number code indicating the data type of value.", FormulaCategory.INFORMATION),

        // LOGICAL
        FormulaDocEntry("AND", "AND(logical1, [logical2], ...)", "Returns TRUE if all of its arguments are TRUE.", FormulaCategory.LOGICAL),
        FormulaDocEntry("FALSE", "FALSE()", "Returns the logical value FALSE.", FormulaCategory.LOGICAL),
        FormulaDocEntry("IF", "IF(logical_test, value_if_true, [value_if_false])", "Specifies a logical test to perform.", FormulaCategory.LOGICAL),
        FormulaDocEntry("IFERROR", "IFERROR(value, value_if_error)", "Returns value_if_error if formula evaluates to an error.", FormulaCategory.LOGICAL),
        FormulaDocEntry("IFNA", "IFNA(value, value_if_na)", "Returns value_if_na if expression evaluates to #N/A.", FormulaCategory.LOGICAL),
        FormulaDocEntry("IFS", "IFS(test1, val1, [test2, val2], ...)", "Checks one or more conditions and returns the first TRUE result.", FormulaCategory.LOGICAL),
        FormulaDocEntry("NOT", "NOT(logical)", "Reverses the logic of its argument.", FormulaCategory.LOGICAL),
        FormulaDocEntry("OR", "OR(logical1, [logical2], ...)", "Returns TRUE if any argument is TRUE.", FormulaCategory.LOGICAL),
        FormulaDocEntry("SWITCH", "SWITCH(expression, val1, res1, ..., [default])", "Evaluates expression against a list of values.", FormulaCategory.LOGICAL),
        FormulaDocEntry("TRUE", "TRUE()", "Returns the logical value TRUE.", FormulaCategory.LOGICAL),
        FormulaDocEntry("XOR", "XOR(logical1, [logical2], ...)", "Returns logical Exclusive OR of all arguments.", FormulaCategory.LOGICAL),

        // LOOKUP
        FormulaDocEntry("ADDRESS", "ADDRESS(row_num, column_num, [abs_num])", "Returns a cell reference as text.", FormulaCategory.LOOKUP),
        FormulaDocEntry("CHOOSE", "CHOOSE(index_num, value1, [value2], ...)", "Chooses a value from a list based on an index.", FormulaCategory.LOOKUP),
        FormulaDocEntry("COLUMN", "COLUMN([reference])", "Returns the column number of a reference.", FormulaCategory.LOOKUP),
        FormulaDocEntry("COLUMNS", "COLUMNS(array)", "Returns the number of columns in a reference.", FormulaCategory.LOOKUP),
        FormulaDocEntry("HLOOKUP", "HLOOKUP(lookup_value, table_array, row_index_num, [range_lookup])", "Looks in the top row of a range and returns a cell below.", FormulaCategory.LOOKUP),
        FormulaDocEntry("INDEX", "INDEX(array, row_num, [column_num])", "Returns a value at a row and column inside a range.", FormulaCategory.LOOKUP),
        FormulaDocEntry("MATCH", "MATCH(lookup_value, lookup_array, [match_type])", "Searches for an item in a range and returns its relative position.", FormulaCategory.LOOKUP),
        FormulaDocEntry("ROW", "ROW([reference])", "Returns the row number of a reference.", FormulaCategory.LOOKUP),
        FormulaDocEntry("ROWS", "ROWS(array)", "Returns the number of rows in a reference.", FormulaCategory.LOOKUP),
        FormulaDocEntry("VLOOKUP", "VLOOKUP(lookup_value, table_array, col_index_num, [range_lookup])", "Looks in the first column and returns a value across the row.", FormulaCategory.LOOKUP),

        // MATH
        FormulaDocEntry("ABS", "ABS(number)", "Returns the absolute value of a number.", FormulaCategory.MATH),
        FormulaDocEntry("CEILING", "CEILING(number, significance)", "Rounds a number up to the nearest multiple of significance.", FormulaCategory.MATH),
        FormulaDocEntry("COS", "COS(number)", "Returns the cosine of an angle in radians.", FormulaCategory.MATH),
        FormulaDocEntry("EXP", "EXP(number)", "Returns e raised to the power of number.", FormulaCategory.MATH),
        FormulaDocEntry("FLOOR", "FLOOR(number, significance)", "Rounds a number down toward zero to a multiple of significance.", FormulaCategory.MATH),
        FormulaDocEntry("INT", "INT(number)", "Rounds a number down to the nearest integer.", FormulaCategory.MATH),
        FormulaDocEntry("LN", "LN(number)", "Returns the natural logarithm of a number.", FormulaCategory.MATH),
        FormulaDocEntry("LOG", "LOG(number, [base])", "Returns the logarithm of a number to a specified base.", FormulaCategory.MATH),
        FormulaDocEntry("LOG10", "LOG10(number)", "Returns the base-10 logarithm of a number.", FormulaCategory.MATH),
        FormulaDocEntry("MOD", "MOD(number, divisor)", "Returns the remainder after number is divided by divisor.", FormulaCategory.MATH),
        FormulaDocEntry("PI", "PI()", "Returns the mathematical constant pi (3.14159...).", FormulaCategory.MATH),
        FormulaDocEntry("POWER", "POWER(number, power)", "Returns the result of a number raised to a power.", FormulaCategory.MATH),
        FormulaDocEntry("PRODUCT", "PRODUCT(number1, [number2], ...)", "Multiplies all numbers given as arguments.", FormulaCategory.MATH),
        FormulaDocEntry("RAND", "RAND()", "Returns a random number between 0 and 1.", FormulaCategory.MATH),
        FormulaDocEntry("RANDBETWEEN", "RANDBETWEEN(bottom, top)", "Returns a random integer between bottom and top.", FormulaCategory.MATH),
        FormulaDocEntry("ROUND", "ROUND(number, num_digits)", "Rounds a number to a specified number of digits.", FormulaCategory.MATH),
        FormulaDocEntry("ROUNDDOWN", "ROUNDDOWN(number, num_digits)", "Rounds a number down toward zero.", FormulaCategory.MATH),
        FormulaDocEntry("ROUNDUP", "ROUNDUP(number, num_digits)", "Rounds a number up away from zero.", FormulaCategory.MATH),
        FormulaDocEntry("SIGN", "SIGN(number)", "Returns the sign of a number (-1, 0, or 1).", FormulaCategory.MATH),
        FormulaDocEntry("SIN", "SIN(number)", "Returns the sine of an angle in radians.", FormulaCategory.MATH),
        FormulaDocEntry("SQRT", "SQRT(number)", "Returns a positive square root.", FormulaCategory.MATH),
        FormulaDocEntry("TAN", "TAN(number)", "Returns the tangent of an angle in radians.", FormulaCategory.MATH),
        FormulaDocEntry("TRUNC", "TRUNC(number, [num_digits])", "Truncates a number to an integer.", FormulaCategory.MATH),

        // STATISTICAL
        FormulaDocEntry("AVERAGE", "AVERAGE(number1, [number2], ...)", "Returns the arithmetic mean of its arguments.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("AVERAGEIF", "AVERAGEIF(range, criteria, [average_range])", "Returns the average of cells that meet a criterion.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("COUNT", "COUNT(value1, [value2], ...)", "Counts how many numbers are in the arguments.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("COUNTA", "COUNTA(value1, [value2], ...)", "Counts how many non-empty cells are in the range.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("COUNTBLANK", "COUNTBLANK(range)", "Counts empty cells in a specified range.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("COUNTIF", "COUNTIF(range, criteria)", "Counts cells matching a given criterion.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("COUNTIFS", "COUNTIFS(criteria_range1, criteria1, ...)", "Counts cells matching multiple criteria.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("LARGE", "LARGE(array, k)", "Returns the k-th largest value in a data set.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("MAX", "MAX(number1, [number2], ...)", "Returns the largest value in a set of numbers.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("MEDIAN", "MEDIAN(number1, [number2], ...)", "Returns the median of the given numbers.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("MIN", "MIN(number1, [number2], ...)", "Returns the smallest value in a set of numbers.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("RANK", "RANK(number, ref, [order])", "Returns the rank of a number in a list of numbers.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("SMALL", "SMALL(array, k)", "Returns the k-th smallest value in a data set.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("STDEV", "STDEV(number1, [number2], ...)", "Estimates sample standard deviation.", FormulaCategory.STATISTICAL),
        FormulaDocEntry("VAR", "VAR(number1, [number2], ...)", "Estimates sample variance.", FormulaCategory.STATISTICAL),

        // TEXT
        FormulaDocEntry("CLEAN", "CLEAN(text)", "Removes all nonprintable characters from text.", FormulaCategory.TEXT),
        FormulaDocEntry("CONCAT", "CONCAT(text1, [text2], ...)", "Combines text from multiple ranges and strings.", FormulaCategory.TEXT),
        FormulaDocEntry("CONCATENATE", "CONCATENATE(text1, [text2], ...)", "Joins several text items into one text item.", FormulaCategory.TEXT),
        FormulaDocEntry("EXACT", "EXACT(text1, text2)", "Checks to see if two text values are identical (case-sensitive).", FormulaCategory.TEXT),
        FormulaDocEntry("FIND", "FIND(find_text, within_text, [start_num])", "Finds one text value within another (case-sensitive).", FormulaCategory.TEXT),
        FormulaDocEntry("LEFT", "LEFT(text, [num_chars])", "Returns the first characters in a text string.", FormulaCategory.TEXT),
        FormulaDocEntry("LEN", "LEN(text)", "Returns the number of characters in a text string.", FormulaCategory.TEXT),
        FormulaDocEntry("LOWER", "LOWER(text)", "Converts all uppercase letters in text to lowercase.", FormulaCategory.TEXT),
        FormulaDocEntry("MID", "MID(text, start_num, num_chars)", "Returns a specific number of characters from a text string.", FormulaCategory.TEXT),
        FormulaDocEntry("PROPER", "PROPER(text)", "Capitalizes the first letter in each word of a text string.", FormulaCategory.TEXT),
        FormulaDocEntry("REPLACE", "REPLACE(old_text, start_num, num_chars, new_text)", "Replaces characters within text by position.", FormulaCategory.TEXT),
        FormulaDocEntry("REPT", "REPT(text, number_times)", "Repeats text a given number of times.", FormulaCategory.TEXT),
        FormulaDocEntry("RIGHT", "RIGHT(text, [num_chars])", "Returns the last characters in a text string.", FormulaCategory.TEXT),
        FormulaDocEntry("SEARCH", "SEARCH(find_text, within_text, [start_num])", "Finds one text value within another (case-insensitive).", FormulaCategory.TEXT),
        FormulaDocEntry("SUBSTITUTE", "SUBSTITUTE(text, old_text, new_text, [instance_num])", "Substitutes new_text for old_text in a text string.", FormulaCategory.TEXT),
        FormulaDocEntry("TEXT", "TEXT(value, format_text)", "Formats a number and converts it to text.", FormulaCategory.TEXT),
        FormulaDocEntry("TEXTJOIN", "TEXTJOIN(delimiter, ignore_empty, text1, ...)", "Combines text with a delimiter between values.", FormulaCategory.TEXT),
        FormulaDocEntry("TRIM", "TRIM(text)", "Removes extra spaces from text.", FormulaCategory.TEXT),
        FormulaDocEntry("UPPER", "UPPER(text)", "Converts text to uppercase.", FormulaCategory.TEXT),
        FormulaDocEntry("VALUE", "VALUE(text)", "Converts a text string that represents a number to a number.", FormulaCategory.TEXT)
    )

    private sealed interface EvalVal {
        data class Num(val v: Double) : EvalVal
        data class Str(val v: String) : EvalVal
        data class Bool(val v: Boolean) : EvalVal
        data object Blank : EvalVal
        data class Err(val code: String) : EvalVal
        data class RangeRef(val sheetIdx: Int, val range: CellRange) : EvalVal
    }

    private sealed interface Tok {
        data class Num(val v: Double) : Tok
        data class Str(val v: String) : Tok
        data class Bool(val v: Boolean) : Tok
        data class Err(val code: String) : Tok
        data class Ref(val sheetName: String?, val startCol: Int, val startRow: Int, val endCol: Int?, val endRow: Int?) : Tok
        data class Ident(val name: String) : Tok
        data class Op(val op: String) : Tok
        data object LParen : Tok
        data object RParen : Tok
        data object Comma : Tok
        data object Percent : Tok
    }

    fun colLetterToIndex(letters: String): Int? {
        val clean = letters.trim().uppercase(Locale.US)
        if (clean.isEmpty() || !clean.all { it in 'A'..'Z' }) return null
        var idx = 0
        for (ch in clean) idx = idx * 26 + (ch - 'A' + 1)
        return idx - 1
    }

    fun colLettersToIndex(letters: String): Int? = colLetterToIndex(letters)

    fun colIndexToLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    fun parseCellRef(token: String): Pair<Int, Int>? {
        val clean = token.replace("$", "").trim()
        val letters = clean.takeWhile { it.isLetter() }
        val digits = clean.drop(letters.length)
        val col = colLetterToIndex(letters) ?: return null
        val row = digits.toIntOrNull()?.minus(1) ?: return null
        return if (row >= 0 && col >= 0) row to col else null
    }

    /**
     * Extracts highlighted reference ranges from a formula string (for live editing highlight boxes).
     */
    fun extractFormulaHighlights(formula: String, activeSheetName: String? = null): List<FormulaRefHighlight> {
        if (!formula.startsWith("=")) return emptyList()
        val tokens = tokenize(formula.drop(1))
        val out = mutableListOf<FormulaRefHighlight>()
        var colorIdx = 0
        for (tok in tokens) {
            if (tok is Tok.Ref) {
                val matchesSheet = tok.sheetName == null ||
                    activeSheetName == null ||
                    tok.sheetName.equals(activeSheetName, ignoreCase = true)
                if (matchesSheet) {
                    val r = CellRange(
                        startRow = tok.startRow,
                        startCol = tok.startCol,
                        endRow = tok.endRow ?: tok.startRow,
                        endCol = tok.endCol ?: tok.startCol
                    ).normalized()
                    out += FormulaRefHighlight(r, colorIdx++)
                }
            }
        }
        return out
    }

    /**
     * Toggles `$` absolute/relative prefix on the last cell reference in [formula].
     */
    fun toggleLastReferenceAbsolute(formula: String): String {
        val refRegex = Regex("(\\$?)([A-Za-z]{1,3})(\\$?)(\\d{1,6})(?!\\w)")
        val matches = refRegex.findAll(formula).toList()
        val last = matches.lastOrNull() ?: return formula
        val colDollar = last.groupValues[1].isNotEmpty()
        val colLetters = last.groupValues[2]
        val rowDollar = last.groupValues[3].isNotEmpty()
        val rowDigits = last.groupValues[4]
        val replacement = when {
            !colDollar && !rowDollar -> "\$$colLetters\$$rowDigits"
            colDollar && rowDollar -> "$colLetters\$$rowDigits"
            !colDollar && rowDollar -> "\$$colLetters$rowDigits"
            else -> "$colLetters$rowDigits"
        }
        return formula.replaceRange(last.range, replacement)
    }

    fun toggleAbsoluteRefAtCursor(formula: String, cursorPos: Int = formula.length): String {
        val refRegex = Regex("(\\$?)([A-Za-z]{1,3})(\\$?)(\\d{1,6})(?!\\w)")
        val matches = refRegex.findAll(formula).toList()
        val target = matches.firstOrNull { cursorPos in it.range.first..(it.range.last + 1) }
            ?: matches.lastOrNull()
            ?: return formula
        val colDollar = target.groupValues[1].isNotEmpty()
        val colLetters = target.groupValues[2]
        val rowDollar = target.groupValues[3].isNotEmpty()
        val rowDigits = target.groupValues[4]
        val replacement = when {
            !colDollar && !rowDollar -> "\$$colLetters\$$rowDigits"
            colDollar && rowDollar -> "$colLetters\$$rowDigits"
            !colDollar && rowDollar -> "\$$colLetters$rowDigits"
            else -> "$colLetters$rowDigits"
        }
        return formula.replaceRange(target.range, replacement)
    }

    /**
     * Evaluates a single cell and returns raw evaluated string (unformatted number/string/boolean/error).
     */
    fun evaluateRaw(
        workbook: SpreadsheetWorkbook?,
        sheet: SpreadsheetSheet,
        sheetIdx: Int,
        row: Int,
        col: Int,
        cache: MutableMap<Long, String>? = null,
        visited: Set<Triple<Int, Int, Int>> = emptySet()
    ): String {
        val key = (sheetIdx.toLong() shl 40) or SheetCellKey.of(row, col)
        cache?.get(key)?.let { return it }

        val raw = sheet.rows.getOrNull(row)?.getOrNull(col) ?: return ""
        if (!raw.startsWith("=")) return raw

        val coord = Triple(sheetIdx, row, col)
        if (coord in visited) return "#CYCLE!"
        val nextVisited = visited + coord

        val wb = workbook ?: SpreadsheetWorkbook(sheets = listOf(sheet), activeSheetIndex = 0)
        val resultVal = evaluateFormulaExpression(
            expr = raw.drop(1),
            wb = wb,
            currentSheetIdx = sheetIdx,
            currentRow = row,
            currentCol = col,
            cache = cache,
            visited = nextVisited
        )
        val asText = when (resultVal) {
            is EvalVal.Err -> resultVal.code
            is EvalVal.Blank -> "0"
            is EvalVal.Bool -> if (resultVal.v) "TRUE" else "FALSE"
            is EvalVal.Str -> resultVal.v
            is EvalVal.Num -> {
                val style = sheet.cellStyles[SheetCellKey.of(row, col)]
                val hasExplicitFmt = !style?.numberFormat.isNullOrBlank() &&
                    !style?.numberFormat.equals("General", ignoreCase = true)
                if (hasExplicitFmt || (style?.numFmtId ?: 0) > 0) {
                    SpreadsheetFormatter.formatGeneralNumber(resultVal.v)
                } else {
                    formatLegacyGeneral(resultVal.v)
                }
            }
            is EvalVal.RangeRef -> "#VALUE!"
        }
        cache?.put(key, asText)
        return asText
    }

    private fun formatLegacyGeneral(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "#NUM!"
        return if (abs(value - value.roundToLong().toDouble()) < 1e-9 && abs(value) < Long.MAX_VALUE / 2) {
            value.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    fun evaluateDisplay(
        workbook: SpreadsheetWorkbook?,
        sheet: SpreadsheetSheet,
        sheetIdx: Int,
        row: Int,
        col: Int,
        cache: MutableMap<Long, String>? = null
    ): String {
        val rawText = sheet.rows.getOrNull(row)?.getOrNull(col) ?: return ""
        val style = sheet.cellStyles[SheetCellKey.of(row, col)]
        val evaluated = if (rawText.startsWith("=")) {
            evaluateRaw(workbook, sheet, sheetIdx, row, col, cache)
        } else {
            rawText
        }
        if (evaluated.startsWith("#")) return evaluated
        val fmt = style?.numberFormat
        val fmtId = style?.numFmtId ?: 0
        if (fmt.isNullOrBlank() && fmtId == 0) {
            return evaluated
        }
        return SpreadsheetFormatter.formatValue(
            rawValue = evaluated,
            numberFormat = fmt,
            numFmtId = fmtId,
            date1904 = workbook?.date1904 == true
        )
    }

    fun evaluateRaw(
        workbook: SpreadsheetWorkbook,
        sheetIndex: Int,
        row: Int,
        col: Int
    ): String {
        val sIdx = sheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0))
        val sheet = workbook.sheets.getOrNull(sIdx) ?: return ""
        return evaluateRaw(workbook = workbook, sheet = sheet, sheetIdx = sIdx, row = row, col = col)
    }

    fun evaluateDisplay(
        workbook: SpreadsheetWorkbook,
        sheetIndex: Int,
        row: Int,
        col: Int
    ): String {
        val sIdx = sheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0))
        val sheet = workbook.sheets.getOrNull(sIdx) ?: return ""
        return evaluateDisplay(workbook = workbook, sheet = sheet, sheetIdx = sIdx, row = row, col = col)
    }

    fun evaluateDisplay(
        sheet: SpreadsheetSheet,
        row: Int,
        col: Int,
        visited: Set<Pair<Int, Int>> = emptySet()
    ): String {
        if ((row to col) in visited) return "#CYCLE!"
        return evaluateDisplay(workbook = null, sheet = sheet, sheetIdx = 0, row = row, col = col)
    }

    private fun evaluateFormulaExpression(
        expr: String,
        wb: SpreadsheetWorkbook,
        currentSheetIdx: Int,
        currentRow: Int,
        currentCol: Int,
        cache: MutableMap<Long, String>?,
        visited: Set<Triple<Int, Int, Int>>
    ): EvalVal {
        val tokens = tokenize(expr)
        if (tokens.isEmpty()) return EvalVal.Str("")
        val parser = ExprParser(
            tokens = tokens,
            wb = wb,
            currentSheetIdx = currentSheetIdx,
            currentRow = currentRow,
            currentCol = currentCol,
            cache = cache,
            visited = visited
        )
        return runCatching { parser.parseTop() }.getOrElse { EvalVal.Err("#VALUE!") }
    }

    private fun tokenize(input: String): List<Tok> {
        val tokens = mutableListOf<Tok>()
        var i = 0
        val n = input.length
        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { tokens += Tok.LParen; i++ }
                ch == ')' -> { tokens += Tok.RParen; i++ }
                ch == ',' || ch == ';' -> { tokens += Tok.Comma; i++ }
                ch == '%' -> { tokens += Tok.Percent; i++ }
                ch == '+' || ch == '-' || ch == '*' || ch == '/' || ch == '^' || ch == '&' || ch == '=' -> {
                    tokens += Tok.Op(ch.toString())
                    i++
                }
                ch == '<' -> {
                    if (i + 1 < n && (input[i + 1] == '=' || input[i + 1] == '>')) {
                        tokens += Tok.Op(input.substring(i, i + 2))
                        i += 2
                    } else {
                        tokens += Tok.Op("<")
                        i++
                    }
                }
                ch == '>' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        tokens += Tok.Op(">=")
                        i += 2
                    } else {
                        tokens += Tok.Op(">")
                        i++
                    }
                }
                ch == '"' -> {
                    val sb = StringBuilder()
                    i++
                    while (i < n) {
                        if (input[i] == '"') {
                            if (i + 1 < n && input[i + 1] == '"') {
                                sb.append('"')
                                i += 2
                            } else {
                                i++
                                break
                            }
                        } else {
                            sb.append(input[i])
                            i++
                        }
                    }
                    tokens += Tok.Str(sb.toString())
                }
                ch == '#' -> {
                    val start = i
                    i++
                    while (i < n && (input[i].isLetterOrDigit() || input[i] in "/!")) i++
                    tokens += Tok.Err(input.substring(start, i).uppercase(Locale.US))
                }
                ch.isDigit() || (ch == '.' && i + 1 < n && input[i + 1].isDigit()) -> {
                    val start = i
                    while (i < n && (input[i].isDigit() || input[i] == '.')) i++
                    if (i < n && (input[i] == 'E' || input[i] == 'e')) {
                        val ePos = i
                        i++
                        if (i < n && (input[i] == '+' || input[i] == '-')) i++
                        if (i < n && input[i].isDigit()) {
                            while (i < n && input[i].isDigit()) i++
                        } else {
                            i = ePos
                        }
                    }
                    val num = input.substring(start, i).toDoubleOrNull()
                    if (num != null) tokens += Tok.Num(num) else tokens += Tok.Err("#NUM!")
                }
                ch == '\'' -> {
                    // Quoted sheet name 'Sheet 1'!A1:B2
                    val closeQ = input.indexOf('\'', i + 1)
                    if (closeQ > i && closeQ + 1 < n && input[closeQ + 1] == '!') {
                        val sheetName = input.substring(i + 1, closeQ).replace("''", "'")
                        i = closeQ + 2
                        val refMatch = Regex("^(\\$?[A-Za-z]{1,3}\\$?\\d+)(?::(\\$?[A-Za-z]{1,3}\\$?\\d+))?")
                            .find(input.substring(i))
                        if (refMatch != null) {
                            val p1 = parseCellRef(refMatch.groupValues[1])
                            val p2 = if (refMatch.groupValues[2].isNotBlank()) parseCellRef(refMatch.groupValues[2]) else null
                            if (p1 != null) {
                                tokens += Tok.Ref(sheetName, p1.second, p1.first, p2?.second, p2?.first)
                                i += refMatch.value.length
                                continue
                            }
                        }
                    }
                    i++
                }
                ch.isLetter() || ch == '$' || ch == '_' -> {
                    // Sheet!A1:B2 or A1:B2 or A1 or FunctionName
                    val sub = input.substring(i)
                    val sheetRefMatch = Regex("^([A-Za-z0-9_.]+)!(\\$?[A-Za-z]{1,3}\\$?\\d+)(?::(\\$?[A-Za-z]{1,3}\\$?\\d+))?").find(sub)
                    if (sheetRefMatch != null) {
                        val sName = sheetRefMatch.groupValues[1]
                        val p1 = parseCellRef(sheetRefMatch.groupValues[2])
                        val p2 = if (sheetRefMatch.groupValues[3].isNotBlank()) parseCellRef(sheetRefMatch.groupValues[3]) else null
                        if (p1 != null) {
                            tokens += Tok.Ref(sName, p1.second, p1.first, p2?.second, p2?.first)
                            i += sheetRefMatch.value.length
                            continue
                        }
                    }
                    val rangeRefMatch = Regex("^(\\$?[A-Za-z]{1,3}\\$?\\d+):(\\$?[A-Za-z]{1,3}\\$?\\d+)").find(sub)
                    if (rangeRefMatch != null) {
                        val p1 = parseCellRef(rangeRefMatch.groupValues[1])
                        val p2 = parseCellRef(rangeRefMatch.groupValues[2])
                        if (p1 != null && p2 != null) {
                            tokens += Tok.Ref(null, p1.second, p1.first, p2.second, p2.first)
                            i += rangeRefMatch.value.length
                            continue
                        }
                    }
                    val start = i
                    while (i < n && (input[i].isLetterOrDigit() || input[i] == '.' || input[i] == '$' || input[i] == '_')) i++
                    val word = input.substring(start, i)
                    val upper = word.uppercase(Locale.US)
                    val nextChar = if (i < n) input[i] else '\u0000'
                    when {
                        nextChar == '(' -> tokens += Tok.Ident(upper)
                        upper == "TRUE" -> tokens += Tok.Bool(true)
                        upper == "FALSE" -> tokens += Tok.Bool(false)
                        else -> {
                            val cell = parseCellRef(word)
                            if (cell != null) {
                                tokens += Tok.Ref(null, cell.second, cell.first, null, null)
                            } else {
                                tokens += Tok.Ident(upper)
                            }
                        }
                    }
                }
                else -> i++
            }
        }
        return tokens
    }

    private class ExprParser(
        private val tokens: List<Tok>,
        private val wb: SpreadsheetWorkbook,
        private val currentSheetIdx: Int,
        private val currentRow: Int,
        private val currentCol: Int,
        private val cache: MutableMap<Long, String>?,
        private val visited: Set<Triple<Int, Int, Int>>
    ) {
        private var pos = 0

        private fun peek(): Tok? = tokens.getOrNull(pos)
        private fun consume(): Tok? = tokens.getOrNull(pos++)

        fun parseTop(): EvalVal = parseComparison()

        private fun parseComparison(): EvalVal {
            var left = parseConcat()
            while (true) {
                val op = (peek() as? Tok.Op)?.op ?: break
                if (op !in setOf("=", "<>", "<", "<=", ">", ">=")) break
                consume()
                val right = parseConcat()
                left = evalComparison(deref(left), op, deref(right))
            }
            return left
        }

        private fun parseConcat(): EvalVal {
            var left = parseAddSub()
            while ((peek() as? Tok.Op)?.op == "&") {
                consume()
                val right = parseAddSub()
                val l = deref(left)
                val r = deref(right)
                if (l is EvalVal.Err) { left = l; continue }
                if (r is EvalVal.Err) { left = r; continue }
                left = EvalVal.Str(toText(l) + toText(r))
            }
            return left
        }

        private fun parseAddSub(): EvalVal {
            var left = parseMulDiv()
            while (true) {
                val op = (peek() as? Tok.Op)?.op ?: break
                if (op != "+" && op != "-") break
                consume()
                val right = parseMulDiv()
                left = evalBinaryMath(deref(left), op, deref(right))
            }
            return left
        }

        private fun parseMulDiv(): EvalVal {
            var left = parsePower()
            while (true) {
                val op = (peek() as? Tok.Op)?.op ?: break
                if (op != "*" && op != "/") break
                consume()
                val right = parsePower()
                left = evalBinaryMath(deref(left), op, deref(right))
            }
            return left
        }

        private fun parsePower(): EvalVal {
            var left = parseUnary()
            while ((peek() as? Tok.Op)?.op == "^") {
                consume()
                val right = parseUnary()
                left = evalBinaryMath(deref(left), "^", deref(right))
            }
            return left
        }

        private fun parseUnary(): EvalVal {
            val tok = peek()
            if (tok is Tok.Op && (tok.op == "+" || tok.op == "-")) {
                consume()
                val operand = deref(parseUnary())
                if (operand is EvalVal.Err) return operand
                val num = toNum(operand) ?: return EvalVal.Err("#VALUE!")
                return EvalVal.Num(if (tok.op == "-") -num else num)
            }
            var v = parsePrimary()
            while (peek() is Tok.Percent) {
                consume()
                val d = deref(v)
                if (d is EvalVal.Err) return d
                val n = toNum(d) ?: return EvalVal.Err("#VALUE!")
                v = EvalVal.Num(n / 100.0)
            }
            return v
        }

        private fun parsePrimary(): EvalVal {
            val tok = consume() ?: return EvalVal.Err("#VALUE!")
            return when (tok) {
                is Tok.Num -> EvalVal.Num(tok.v)
                is Tok.Str -> EvalVal.Str(tok.v)
                is Tok.Bool -> EvalVal.Bool(tok.v)
                is Tok.Err -> EvalVal.Err(tok.code)
                is Tok.Ref -> {
                    val sIdx = if (tok.sheetName != null) {
                        wb.sheets.indexOfFirst { it.name.equals(tok.sheetName, ignoreCase = true) }
                            .takeIf { it >= 0 } ?: return EvalVal.Err("#REF!")
                    } else currentSheetIdx
                    if (tok.endCol != null && tok.endRow != null) {
                        EvalVal.RangeRef(
                            sheetIdx = sIdx,
                            range = CellRange(tok.startRow, tok.startCol, tok.endRow, tok.endCol).normalized()
                        )
                    } else {
                        EvalVal.RangeRef(
                            sheetIdx = sIdx,
                            range = CellRange(tok.startRow, tok.startCol, tok.startRow, tok.startCol)
                        )
                    }
                }
                is Tok.Ident -> {
                    if (peek() is Tok.LParen) {
                        consume() // '('
                        val args = mutableListOf<EvalVal>()
                        if (peek() !is Tok.RParen) {
                            while (true) {
                                args += parseTop()
                                if (peek() is Tok.Comma) {
                                    consume()
                                } else {
                                    break
                                }
                            }
                        }
                        if (peek() is Tok.RParen) consume()
                        evalFunction(tok.name, args)
                    } else {
                        EvalVal.Err("#NAME?")
                    }
                }
                is Tok.LParen -> {
                    val inner = parseTop()
                    if (peek() is Tok.RParen) consume()
                    inner
                }
                else -> EvalVal.Err("#VALUE!")
            }
        }

        private fun deref(v: EvalVal): EvalVal {
            if (v !is EvalVal.RangeRef) return v
            if (v.range.minRow == v.range.maxRow && v.range.minCol == v.range.maxCol) {
                return readCellEvalVal(v.sheetIdx, v.range.minRow, v.range.minCol)
            }
            return v
        }

        private fun readCellEvalVal(sheetIdx: Int, row: Int, col: Int): EvalVal {
            val sheet = wb.sheets.getOrNull(sheetIdx) ?: return EvalVal.Err("#REF!")
            val raw = sheet.rows.getOrNull(row)?.getOrNull(col) ?: return EvalVal.Blank
            if (raw.isEmpty()) return EvalVal.Blank
            if (raw.startsWith("=")) {
                val res = evaluateRaw(wb, sheet, sheetIdx, row, col, cache, visited)
                return parseRawStringToEvalVal(res)
            }
            return parseRawStringToEvalVal(raw)
        }

        private fun parseRawStringToEvalVal(raw: String): EvalVal {
            if (raw.isEmpty()) return EvalVal.Blank
            if (raw.startsWith("#")) return EvalVal.Err(raw)
            if (raw.equals("TRUE", ignoreCase = true)) return EvalVal.Bool(true)
            if (raw.equals("FALSE", ignoreCase = true)) return EvalVal.Bool(false)
            raw.toDoubleOrNull()?.let { return EvalVal.Num(it) }
            return EvalVal.Str(raw)
        }

        private fun collectCellVals(arg: EvalVal): List<EvalVal> {
            return when (arg) {
                is EvalVal.RangeRef -> {
                    val sheet = wb.sheets.getOrNull(arg.sheetIdx) ?: return listOf(EvalVal.Err("#REF!"))
                    val rMax = arg.range.maxRow.coerceAtMost((sheet.rows.size - 1).coerceAtLeast(0))
                    val cMax = arg.range.maxCol.coerceAtMost(((sheet.rows.maxOfOrNull { it.size } ?: 1) - 1).coerceAtLeast(0))
                    val list = mutableListOf<EvalVal>()
                    for (r in arg.range.minRow.coerceAtLeast(0)..rMax) {
                        for (c in arg.range.minCol.coerceAtLeast(0)..cMax) {
                            list += readCellEvalVal(arg.sheetIdx, r, c)
                        }
                    }
                    list
                }
                else -> listOf(arg)
            }
        }

        private fun collectNumbers(args: List<EvalVal>, includeBoolsInScalars: Boolean = true): Pair<List<Double>, EvalVal.Err?> {
            val out = mutableListOf<Double>()
            for (arg in args) {
                if (arg is EvalVal.RangeRef) {
                    for (cell in collectCellVals(arg)) {
                        when (cell) {
                            is EvalVal.Err -> return emptyList<Double>() to cell
                            is EvalVal.Num -> out += cell.v
                            else -> Unit
                        }
                    }
                } else {
                    when (arg) {
                        is EvalVal.Err -> return emptyList<Double>() to arg
                        is EvalVal.Num -> out += arg.v
                        is EvalVal.Bool -> if (includeBoolsInScalars) out += if (arg.v) 1.0 else 0.0
                        is EvalVal.Str -> arg.v.toDoubleOrNull()?.let { out += it }
                        else -> Unit
                    }
                }
            }
            return out to null
        }

        private fun toNum(v: EvalVal): Double? = when (val d = deref(v)) {
            is EvalVal.Num -> d.v
            is EvalVal.Bool -> if (d.v) 1.0 else 0.0
            is EvalVal.Blank -> 0.0
            is EvalVal.Str -> if (d.v.isBlank()) 0.0 else d.v.trim().toDoubleOrNull()
            else -> null
        }

        private fun toBool(v: EvalVal): Boolean? = when (val d = deref(v)) {
            is EvalVal.Bool -> d.v
            is EvalVal.Num -> d.v != 0.0
            is EvalVal.Blank -> false
            is EvalVal.Str -> when {
                d.v.equals("TRUE", true) -> true
                d.v.equals("FALSE", true) -> false
                else -> null
            }
            else -> null
        }

        private fun toText(v: EvalVal): String = when (val d = deref(v)) {
            is EvalVal.Str -> d.v
            is EvalVal.Num -> SpreadsheetFormatter.formatGeneralNumber(d.v)
            is EvalVal.Bool -> if (d.v) "TRUE" else "FALSE"
            is EvalVal.Blank -> ""
            is EvalVal.Err -> d.code
            is EvalVal.RangeRef -> "#VALUE!"
        }

        private fun evalBinaryMath(l: EvalVal, op: String, r: EvalVal): EvalVal {
            if (l is EvalVal.Err) return l
            if (r is EvalVal.Err) return r
            val ln = toNum(l) ?: return EvalVal.Err("#VALUE!")
            val rn = toNum(r) ?: return EvalVal.Err("#VALUE!")
            val res = when (op) {
                "+" -> ln + rn
                "-" -> ln - rn
                "*" -> ln * rn
                "/" -> if (abs(rn) < 1e-12) return EvalVal.Err("#DIV/0!") else ln / rn
                "^" -> ln.pow(rn)
                else -> return EvalVal.Err("#VALUE!")
            }
            return if (res.isNaN() || res.isInfinite()) EvalVal.Err("#NUM!") else EvalVal.Num(res)
        }

        private fun evalComparison(l: EvalVal, op: String, r: EvalVal): EvalVal {
            if (l is EvalVal.Err) return l
            if (r is EvalVal.Err) return r
            val cmp = when {
                l is EvalVal.Num && r is EvalVal.Num -> l.v.compareTo(r.v)
                l is EvalVal.Blank && r is EvalVal.Num -> 0.0.compareTo(r.v)
                l is EvalVal.Num && r is EvalVal.Blank -> l.v.compareTo(0.0)
                l is EvalVal.Bool && r is EvalVal.Bool -> l.v.compareTo(r.v)
                else -> toText(l).compareTo(toText(r), ignoreCase = true)
            }
            val result = when (op) {
                "=" -> cmp == 0
                "<>" -> cmp != 0
                "<" -> cmp < 0
                "<=" -> cmp <= 0
                ">" -> cmp > 0
                ">=" -> cmp >= 0
                else -> false
            }
            return EvalVal.Bool(result)
        }

        private fun matchesCriteria(cell: EvalVal, criteria: EvalVal): Boolean {
            val cStr = toText(criteria)
            if (cStr.isEmpty()) return cell is EvalVal.Blank || toText(cell).isEmpty()
            val ops = listOf(">=", "<=", "<>", ">", "<", "=")
            val foundOp = ops.firstOrNull { cStr.startsWith(it) }
            if (foundOp != null) {
                val rhsText = cStr.drop(foundOp.length)
                val rhsVal = rhsText.toDoubleOrNull()?.let { EvalVal.Num(it) } ?: EvalVal.Str(rhsText)
                val res = evalComparison(cell, foundOp, rhsVal)
                return (res as? EvalVal.Bool)?.v == true
            }
            val cNum = (criteria as? EvalVal.Num)?.v ?: cStr.toDoubleOrNull()
            if (cNum != null && cell is EvalVal.Num) {
                return abs(cell.v - cNum) < 1e-9
            }
            // Wildcard * and ?
            if ('*' in cStr || '?' in cStr) {
                val regex = Regex(
                    "^" + Regex.escape(cStr).replace("\\*", ".*").replace("\\?", ".") + "$",
                    RegexOption.IGNORE_CASE
                )
                return regex.matches(toText(cell))
            }
            return toText(cell).equals(cStr, ignoreCase = true)
        }

        private fun evalFunction(name: String, args: List<EvalVal>): EvalVal {
            return when (name) {
                // --- SUM / AGGREGATE ---
                "SUM" -> {
                    val (nums, err) = collectNumbers(args)
                    err ?: EvalVal.Num(nums.sum())
                }
                "SUMSQ" -> {
                    val (nums, err) = collectNumbers(args)
                    err ?: EvalVal.Num(nums.sumOf { it * it })
                }
                "PRODUCT" -> {
                    val (nums, err) = collectNumbers(args)
                    if (err != null) return err
                    EvalVal.Num(if (nums.isEmpty()) 0.0 else nums.fold(1.0) { acc, v -> acc * v })
                }
                "SUBTOTAL" -> {
                    val code = toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!"))?.toInt()
                        ?: return EvalVal.Err("#VALUE!")
                    val rest = args.drop(1)
                    when (code % 100) {
                        1 -> evalFunction("AVERAGE", rest)
                        2 -> evalFunction("COUNT", rest)
                        3 -> evalFunction("COUNTA", rest)
                        4 -> evalFunction("MAX", rest)
                        5 -> evalFunction("MIN", rest)
                        6 -> evalFunction("PRODUCT", rest)
                        7, 8 -> evalFunction("STDEV", rest)
                        9 -> evalFunction("SUM", rest)
                        else -> EvalVal.Err("#VALUE!")
                    }
                }
                "SUMIF" -> {
                    val range = args.getOrNull(0) as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val crit = deref(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))
                    val sumRange = (args.getOrNull(2) as? EvalVal.RangeRef) ?: range
                    var total = 0.0
                    val rows = range.range.maxRow - range.range.minRow + 1
                    val cols = range.range.maxCol - range.range.minCol + 1
                    for (dr in 0 until rows) {
                        for (dc in 0 until cols) {
                            val cell = readCellEvalVal(range.sheetIdx, range.range.minRow + dr, range.range.minCol + dc)
                            if (matchesCriteria(cell, crit)) {
                                val target = readCellEvalVal(sumRange.sheetIdx, sumRange.range.minRow + dr, sumRange.range.minCol + dc)
                                (target as? EvalVal.Num)?.let { total += it.v }
                            }
                        }
                    }
                    EvalVal.Num(total)
                }
                "SUMIFS" -> {
                    if (args.size < 3 || args.size % 2 == 0) return EvalVal.Err("#VALUE!")
                    val sumRange = args[0] as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val pairs = mutableListOf<Pair<EvalVal.RangeRef, EvalVal>>()
                    var idx = 1
                    while (idx + 1 < args.size) {
                        val cr = args[idx] as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                        pairs += cr to deref(args[idx + 1])
                        idx += 2
                    }
                    var total = 0.0
                    val rows = sumRange.range.maxRow - sumRange.range.minRow + 1
                    val cols = sumRange.range.maxCol - sumRange.range.minCol + 1
                    for (dr in 0 until rows) {
                        for (dc in 0 until cols) {
                            val ok = pairs.all { (cr, crit) ->
                                matchesCriteria(
                                    readCellEvalVal(cr.sheetIdx, cr.range.minRow + dr, cr.range.minCol + dc),
                                    crit
                                )
                            }
                            if (ok) {
                                val target = readCellEvalVal(sumRange.sheetIdx, sumRange.range.minRow + dr, sumRange.range.minCol + dc)
                                (target as? EvalVal.Num)?.let { total += it.v }
                            }
                        }
                    }
                    EvalVal.Num(total)
                }
                "SUMPRODUCT" -> {
                    val matrices = args.map { collectCellVals(it).map { v -> toNum(v) ?: 0.0 } }
                    if (matrices.isEmpty()) return EvalVal.Err("#VALUE!")
                    val len = matrices.first().size
                    if (matrices.any { it.size != len }) return EvalVal.Err("#VALUE!")
                    var sum = 0.0
                    for (i in 0 until len) {
                        var prod = 1.0
                        for (m in matrices) prod *= m[i]
                        sum += prod
                    }
                    EvalVal.Num(sum)
                }

                // --- STATISTICAL ---
                "AVERAGE" -> {
                    val (nums, err) = collectNumbers(args)
                    if (err != null) return err
                    if (nums.isEmpty()) EvalVal.Err("#DIV/0!") else EvalVal.Num(nums.average())
                }
                "AVERAGEIF" -> {
                    val range = args.getOrNull(0) as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val crit = deref(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))
                    val avgRange = (args.getOrNull(2) as? EvalVal.RangeRef) ?: range
                    var total = 0.0
                    var count = 0
                    val rows = range.range.maxRow - range.range.minRow + 1
                    val cols = range.range.maxCol - range.range.minCol + 1
                    for (dr in 0 until rows) {
                        for (dc in 0 until cols) {
                            if (matchesCriteria(readCellEvalVal(range.sheetIdx, range.range.minRow + dr, range.range.minCol + dc), crit)) {
                                val v = readCellEvalVal(avgRange.sheetIdx, avgRange.range.minRow + dr, avgRange.range.minCol + dc)
                                if (v is EvalVal.Num) { total += v.v; count++ }
                            }
                        }
                    }
                    if (count == 0) EvalVal.Err("#DIV/0!") else EvalVal.Num(total / count)
                }
                "COUNT" -> {
                    val (nums, err) = collectNumbers(args, includeBoolsInScalars = false)
                    err ?: EvalVal.Num(nums.size.toDouble())
                }
                "COUNTA" -> {
                    var cnt = 0
                    for (arg in args) {
                        for (v in collectCellVals(arg)) {
                            if (v !is EvalVal.Blank && !(v is EvalVal.Str && v.v.isEmpty())) cnt++
                        }
                    }
                    EvalVal.Num(cnt.toDouble())
                }
                "COUNTBLANK" -> {
                    val range = args.firstOrNull() ?: return EvalVal.Err("#VALUE!")
                    val cnt = collectCellVals(range).count { it is EvalVal.Blank || (it is EvalVal.Str && it.v.isEmpty()) }
                    EvalVal.Num(cnt.toDouble())
                }
                "COUNTIF" -> {
                    val range = args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")
                    val crit = deref(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))
                    val cnt = collectCellVals(range).count { matchesCriteria(it, crit) }
                    EvalVal.Num(cnt.toDouble())
                }
                "COUNTIFS" -> {
                    if (args.size < 2 || args.size % 2 != 0) return EvalVal.Err("#VALUE!")
                    val first = args[0] as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val pairs = mutableListOf<Pair<EvalVal.RangeRef, EvalVal>>()
                    var idx = 0
                    while (idx + 1 < args.size) {
                        val r = args[idx] as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                        pairs += r to deref(args[idx + 1])
                        idx += 2
                    }
                    var cnt = 0
                    val rows = first.range.maxRow - first.range.minRow + 1
                    val cols = first.range.maxCol - first.range.minCol + 1
                    for (dr in 0 until rows) {
                        for (dc in 0 until cols) {
                            if (pairs.all { (r, c) -> matchesCriteria(readCellEvalVal(r.sheetIdx, r.range.minRow + dr, r.range.minCol + dc), c) }) {
                                cnt++
                            }
                        }
                    }
                    EvalVal.Num(cnt.toDouble())
                }
                "MIN" -> {
                    val (nums, err) = collectNumbers(args)
                    err ?: EvalVal.Num(nums.minOrNull() ?: 0.0)
                }
                "MAX" -> {
                    val (nums, err) = collectNumbers(args)
                    err ?: EvalVal.Num(nums.maxOrNull() ?: 0.0)
                }
                "MEDIAN" -> {
                    val (nums, err) = collectNumbers(args)
                    if (err != null) return err
                    if (nums.isEmpty()) return EvalVal.Err("#NUM!")
                    val sorted = nums.sorted()
                    val mid = sorted.size / 2
                    EvalVal.Num(if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0)
                }
                "LARGE", "SMALL" -> {
                    val (nums, err) = collectNumbers(listOf(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")))
                    if (err != null) return err
                    val k = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (k !in 1..nums.size) return EvalVal.Err("#NUM!")
                    val sorted = if (name == "LARGE") nums.sortedDescending() else nums.sorted()
                    EvalVal.Num(sorted[k - 1])
                }
                "STDEV", "STDEV.S", "VAR", "VAR.S" -> {
                    val (nums, err) = collectNumbers(args)
                    if (err != null) return err
                    if (nums.size < 2) return EvalVal.Err("#DIV/0!")
                    val mean = nums.average()
                    val variance = nums.sumOf { (it - mean) * (it - mean) } / (nums.size - 1)
                    EvalVal.Num(if (name.startsWith("STDEV")) sqrt(variance) else variance)
                }
                "RANK" -> {
                    val target = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val (nums, err) = collectNumbers(listOf(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")))
                    if (err != null) return err
                    val asc = (toNum(args.getOrNull(2) ?: EvalVal.Num(0.0)) ?: 0.0) != 0.0
                    val sorted = if (asc) nums.sorted() else nums.sortedDescending()
                    val idx = sorted.indexOfFirst { abs(it - target) < 1e-9 }
                    if (idx < 0) EvalVal.Err("#N/A") else EvalVal.Num((idx + 1).toDouble())
                }

                // --- LOGICAL ---
                "TRUE" -> EvalVal.Bool(true)
                "FALSE" -> EvalVal.Bool(false)
                "NOT" -> {
                    val b = toBool(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    EvalVal.Bool(!b)
                }
                "AND" -> {
                    val vals = args.flatMap { collectCellVals(it) }.mapNotNull { toBool(it) }
                    if (vals.isEmpty()) EvalVal.Err("#VALUE!") else EvalVal.Bool(vals.all { it })
                }
                "OR" -> {
                    val vals = args.flatMap { collectCellVals(it) }.mapNotNull { toBool(it) }
                    if (vals.isEmpty()) EvalVal.Err("#VALUE!") else EvalVal.Bool(vals.any { it })
                }
                "XOR" -> {
                    val vals = args.flatMap { collectCellVals(it) }.mapNotNull { toBool(it) }
                    if (vals.isEmpty()) EvalVal.Err("#VALUE!") else EvalVal.Bool(vals.count { it } % 2 == 1)
                }
                "IF" -> {
                    val cond = toBool(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (cond) deref(args.getOrNull(1) ?: EvalVal.Bool(true))
                    else deref(args.getOrNull(2) ?: EvalVal.Bool(false))
                }
                "IFS" -> {
                    var i = 0
                    while (i + 1 < args.size) {
                        val cond = toBool(args[i]) ?: return EvalVal.Err("#VALUE!")
                        if (cond) return deref(args[i + 1])
                        i += 2
                    }
                    EvalVal.Err("#N/A")
                }
                "IFERROR" -> {
                    val first = deref(args.getOrNull(0) ?: EvalVal.Blank)
                    if (first is EvalVal.Err) deref(args.getOrNull(1) ?: EvalVal.Blank) else first
                }
                "IFNA" -> {
                    val first = deref(args.getOrNull(0) ?: EvalVal.Blank)
                    if (first is EvalVal.Err && first.code == "#N/A") deref(args.getOrNull(1) ?: EvalVal.Blank) else first
                }
                "SWITCH" -> {
                    if (args.size < 3) return EvalVal.Err("#VALUE!")
                    val target = toText(args[0])
                    var i = 1
                    while (i + 1 < args.size) {
                        if (toText(args[i]).equals(target, ignoreCase = true)) return deref(args[i + 1])
                        i += 2
                    }
                    if (args.size % 2 == 0) deref(args.last()) else EvalVal.Err("#N/A")
                }

                // --- INFORMATION ---
                "NA" -> EvalVal.Err("#N/A")
                "ISBLANK" -> {
                    val d = deref(args.firstOrNull() ?: EvalVal.Blank)
                    EvalVal.Bool(d is EvalVal.Blank)
                }
                "ISERR" -> {
                    val d = deref(args.firstOrNull() ?: EvalVal.Blank)
                    EvalVal.Bool(d is EvalVal.Err && d.code != "#N/A")
                }
                "ISERROR" -> EvalVal.Bool(deref(args.firstOrNull() ?: EvalVal.Blank) is EvalVal.Err)
                "ISNA" -> {
                    val d = deref(args.firstOrNull() ?: EvalVal.Blank)
                    EvalVal.Bool(d is EvalVal.Err && d.code == "#N/A")
                }
                "ISLOGICAL" -> EvalVal.Bool(deref(args.firstOrNull() ?: EvalVal.Blank) is EvalVal.Bool)
                "ISNUMBER" -> EvalVal.Bool(deref(args.firstOrNull() ?: EvalVal.Blank) is EvalVal.Num)
                "ISTEXT" -> EvalVal.Bool(deref(args.firstOrNull() ?: EvalVal.Blank) is EvalVal.Str)
                "ISEVEN", "ISODD" -> {
                    val n = toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!"))?.toLong() ?: return EvalVal.Err("#VALUE!")
                    EvalVal.Bool(if (name == "ISEVEN") (n % 2L == 0L) else (abs(n % 2L) == 1L))
                }
                "TYPE" -> when (deref(args.firstOrNull() ?: EvalVal.Blank)) {
                    is EvalVal.Num, is EvalVal.Blank -> EvalVal.Num(1.0)
                    is EvalVal.Str -> EvalVal.Num(2.0)
                    is EvalVal.Bool -> EvalVal.Num(4.0)
                    is EvalVal.Err -> EvalVal.Num(16.0)
                    is EvalVal.RangeRef -> EvalVal.Num(64.0)
                }

                // --- MATH ---
                "PI" -> EvalVal.Num(PI)
                "ABS" -> EvalVal.Num(abs(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "SQRT" -> {
                    val x = toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (x < 0) EvalVal.Err("#NUM!") else EvalVal.Num(sqrt(x))
                }
                "POWER" -> {
                    val b = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val e = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    EvalVal.Num(b.pow(e))
                }
                "MOD" -> {
                    val n = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val d = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (abs(d) < 1e-12) EvalVal.Err("#DIV/0!") else EvalVal.Num(n - d * floor(n / d))
                }
                "INT" -> EvalVal.Num(floor(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "TRUNC" -> {
                    val x = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val d = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    val f = 10.0.pow(d)
                    EvalVal.Num((if (x >= 0) floor(x * f) else ceil(x * f)) / f)
                }
                "ROUND", "ROUNDUP", "ROUNDDOWN" -> {
                    val x = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val d = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val f = 10.0.pow(d)
                    val res = when (name) {
                        "ROUND" -> (x * f).roundToLong() / f
                        "ROUNDUP" -> (if (x >= 0) ceil(x * f) else floor(x * f)) / f
                        else -> (if (x >= 0) floor(x * f) else ceil(x * f)) / f
                    }
                    EvalVal.Num(res)
                }
                "CEILING" -> {
                    val x = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val s = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (s == 0.0) EvalVal.Num(0.0) else EvalVal.Num(ceil(x / s) * s)
                }
                "FLOOR" -> {
                    val x = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val s = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (s == 0.0) EvalVal.Err("#DIV/0!") else EvalVal.Num(floor(x / s) * s)
                }
                "EXP" -> EvalVal.Num(exp(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "LN" -> {
                    val x = toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (x <= 0) EvalVal.Err("#NUM!") else EvalVal.Num(ln(x))
                }
                "LOG10" -> {
                    val x = toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (x <= 0) EvalVal.Err("#NUM!") else EvalVal.Num(log10(x))
                }
                "LOG" -> {
                    val x = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val b = toNum(args.getOrNull(1) ?: EvalVal.Num(10.0)) ?: return EvalVal.Err("#VALUE!")
                    if (x <= 0 || b <= 0 || b == 1.0) EvalVal.Err("#NUM!") else EvalVal.Num(ln(x) / ln(b))
                }
                "SIGN" -> EvalVal.Num(sign(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "SIN" -> EvalVal.Num(sin(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "COS" -> EvalVal.Num(cos(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "TAN" -> EvalVal.Num(tan(toNum(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")))
                "RAND" -> EvalVal.Num(Math.random())
                "RANDBETWEEN" -> {
                    val lo = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.roundToInt() ?: return EvalVal.Err("#VALUE!")
                    val hi = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.roundToInt() ?: return EvalVal.Err("#VALUE!")
                    if (lo > hi) EvalVal.Err("#NUM!") else EvalVal.Num((lo..hi).random().toDouble())
                }

                // --- DATE/TIME ---
                "TODAY" -> {
                    val cal = Calendar.getInstance()
                    EvalVal.Num(
                        SpreadsheetFormatter.calendarToSerial(
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH) + 1,
                            cal.get(Calendar.DAY_OF_MONTH),
                            date1904 = wb.date1904
                        )
                    )
                }
                "NOW" -> {
                    val cal = Calendar.getInstance()
                    EvalVal.Num(
                        SpreadsheetFormatter.calendarToSerial(
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH) + 1,
                            cal.get(Calendar.DAY_OF_MONTH),
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            cal.get(Calendar.SECOND),
                            date1904 = wb.date1904
                        )
                    )
                }
                "DATE" -> {
                    val y = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val m = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val d = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val adjY = if (y in 0..1899) y + 1900 else y
                    EvalVal.Num(SpreadsheetFormatter.calendarToSerial(adjY, m, d, date1904 = wb.date1904))
                }
                "TIME" -> {
                    val h = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: 0
                    val m = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: 0
                    val s = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: 0
                    EvalVal.Num(((h * 3600 + m * 60 + s) % 86400) / 86400.0)
                }
                "DATEVALUE" -> {
                    val txt = toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!"))
                    val parsed = SpreadsheetFormatter.parseSmartInput(txt)
                    val serial = parsed.storedValue.toDoubleOrNull()
                    if (serial != null && parsed.suggestedFormat != null) EvalVal.Num(serial) else EvalVal.Err("#VALUE!")
                }
                "YEAR", "MONTH", "DAY", "HOUR", "MINUTE", "SECOND", "WEEKDAY" -> {
                    val serial = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val cal = SpreadsheetFormatter.serialToCalendar(serial, wb.date1904)
                    when (name) {
                        "YEAR" -> EvalVal.Num(cal.get(Calendar.YEAR).toDouble())
                        "MONTH" -> EvalVal.Num((cal.get(Calendar.MONTH) + 1).toDouble())
                        "DAY" -> EvalVal.Num(cal.get(Calendar.DAY_OF_MONTH).toDouble())
                        "HOUR" -> EvalVal.Num(cal.get(Calendar.HOUR_OF_DAY).toDouble())
                        "MINUTE" -> EvalVal.Num(cal.get(Calendar.MINUTE).toDouble())
                        "SECOND" -> EvalVal.Num(cal.get(Calendar.SECOND).toDouble())
                        else -> {
                            val rType = toNum(args.getOrNull(1) ?: EvalVal.Num(1.0))?.toInt() ?: 1
                            val sun1 = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun..7=Sat
                            val res = when (rType) {
                                2 -> if (sun1 == 1) 7 else sun1 - 1
                                3 -> if (sun1 == 1) 6 else sun1 - 2
                                else -> sun1
                            }
                            EvalVal.Num(res.toDouble())
                        }
                    }
                }
                "DATEDIF" -> {
                    val s1 = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val s2 = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val unit = toText(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!")).uppercase(Locale.US)
                    if (s1 > s2) return EvalVal.Err("#NUM!")
                    val c1 = SpreadsheetFormatter.serialToCalendar(s1, wb.date1904)
                    val c2 = SpreadsheetFormatter.serialToCalendar(s2, wb.date1904)
                    when (unit) {
                        "D" -> EvalVal.Num(floor(s2 - s1))
                        "Y" -> {
                            var years = c2.get(Calendar.YEAR) - c1.get(Calendar.YEAR)
                            if (c2.get(Calendar.DAY_OF_YEAR) < c1.get(Calendar.DAY_OF_YEAR)) years--
                            EvalVal.Num(years.toDouble())
                        }
                        "M" -> {
                            var months = (c2.get(Calendar.YEAR) - c1.get(Calendar.YEAR)) * 12 +
                                (c2.get(Calendar.MONTH) - c1.get(Calendar.MONTH))
                            if (c2.get(Calendar.DAY_OF_MONTH) < c1.get(Calendar.DAY_OF_MONTH)) months--
                            EvalVal.Num(months.toDouble())
                        }
                        else -> EvalVal.Err("#NUM!")
                    }
                }
                "EDATE", "EOMONTH" -> {
                    val s = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val m = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val cal = SpreadsheetFormatter.serialToCalendar(s, wb.date1904)
                    cal.add(Calendar.MONTH, m)
                    if (name == "EOMONTH") {
                        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                    }
                    EvalVal.Num(
                        SpreadsheetFormatter.calendarToSerial(
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH) + 1,
                            cal.get(Calendar.DAY_OF_MONTH),
                            date1904 = wb.date1904
                        )
                    )
                }

                // --- TEXT ---
                "CONCAT", "CONCATENATE" -> {
                    val sb = StringBuilder()
                    for (arg in args) collectCellVals(arg).forEach { sb.append(toText(it)) }
                    EvalVal.Str(sb.toString())
                }
                "TEXTJOIN" -> {
                    if (args.size < 3) return EvalVal.Err("#VALUE!")
                    val delim = toText(args[0])
                    val ignoreEmpty = toBool(args[1]) ?: true
                    val items = args.drop(2).flatMap { collectCellVals(it) }.map { toText(it) }
                        .filter { !ignoreEmpty || it.isNotEmpty() }
                    EvalVal.Str(items.joinToString(delim))
                }
                "LEN" -> EvalVal.Num(toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).length.toDouble())
                "LOWER" -> EvalVal.Str(toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).lowercase(Locale.US))
                "UPPER" -> EvalVal.Str(toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).uppercase(Locale.US))
                "TRIM" -> EvalVal.Str(toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).trim().replace(Regex(" {2,}"), " "))
                "CLEAN" -> EvalVal.Str(toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).filter { it.code >= 32 })
                "PROPER" -> {
                    val s = toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!"))
                    val out = StringBuilder()
                    var capNext = true
                    for (ch in s) {
                        out.append(if (capNext && ch.isLetter()) ch.uppercaseChar() else ch.lowercaseChar())
                        capNext = !ch.isLetterOrDigit()
                    }
                    EvalVal.Str(out.toString())
                }
                "LEFT" -> {
                    val t = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val c = toNum(args.getOrNull(1) ?: EvalVal.Num(1.0))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (c < 0) EvalVal.Err("#VALUE!") else EvalVal.Str(t.take(c))
                }
                "RIGHT" -> {
                    val t = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val c = toNum(args.getOrNull(1) ?: EvalVal.Num(1.0))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (c < 0) EvalVal.Err("#VALUE!") else EvalVal.Str(t.takeLast(c))
                }
                "MID" -> {
                    val t = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val start1 = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val len = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (start1 < 1 || len < 0) return EvalVal.Err("#VALUE!")
                    val s0 = (start1 - 1).coerceAtMost(t.length)
                    EvalVal.Str(t.substring(s0, (s0 + len).coerceAtMost(t.length)))
                }
                "FIND", "SEARCH" -> {
                    val findText = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val within = toText(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))
                    val start1 = toNum(args.getOrNull(2) ?: EvalVal.Num(1.0))?.toInt() ?: 1
                    val idx = within.indexOf(findText, (start1 - 1).coerceAtLeast(0), ignoreCase = (name == "SEARCH"))
                    if (idx < 0) EvalVal.Err("#VALUE!") else EvalVal.Num((idx + 1).toDouble())
                }
                "SUBSTITUTE" -> {
                    val text = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val oldT = toText(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))
                    val newT = toText(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))
                    EvalVal.Str(if (oldT.isEmpty()) text else text.replace(oldT, newT))
                }
                "REPLACE" -> {
                    val oldText = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val start1 = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val chars = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val newText = toText(args.getOrNull(3) ?: return EvalVal.Err("#VALUE!"))
                    if (start1 < 1 || chars < 0) return EvalVal.Err("#VALUE!")
                    val s0 = (start1 - 1).coerceAtMost(oldText.length)
                    val e0 = (s0 + chars).coerceAtMost(oldText.length)
                    EvalVal.Str(oldText.substring(0, s0) + newText + oldText.substring(e0))
                }
                "REPT" -> {
                    val t = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val times = (toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: 0).coerceIn(0, 500)
                    EvalVal.Str(t.repeat(times))
                }
                "EXACT" -> EvalVal.Bool(
                    toText(args.getOrNull(0) ?: EvalVal.Blank) == toText(args.getOrNull(1) ?: EvalVal.Blank)
                )
                "TEXT" -> {
                    val v = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val fmt = toText(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))
                    EvalVal.Str(SpreadsheetFormatter.formatValue(v, fmt, 0, wb.date1904))
                }
                "VALUE" -> {
                    val txt = toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).trim().replace(",", "")
                    val parsed = SpreadsheetFormatter.parseSmartInput(txt)
                    val num = parsed.storedValue.toDoubleOrNull()
                    if (num != null) EvalVal.Num(num) else EvalVal.Err("#VALUE!")
                }

                // --- LOOKUP ---
                "ROW" -> {
                    val ref = args.firstOrNull() as? EvalVal.RangeRef
                    EvalVal.Num(((ref?.range?.minRow ?: currentRow) + 1).toDouble())
                }
                "COLUMN" -> {
                    val ref = args.firstOrNull() as? EvalVal.RangeRef
                    EvalVal.Num(((ref?.range?.minCol ?: currentCol) + 1).toDouble())
                }
                "ROWS" -> {
                    val ref = args.firstOrNull() as? EvalVal.RangeRef ?: return EvalVal.Num(1.0)
                    EvalVal.Num((ref.range.maxRow - ref.range.minRow + 1).toDouble())
                }
                "COLUMNS" -> {
                    val ref = args.firstOrNull() as? EvalVal.RangeRef ?: return EvalVal.Num(1.0)
                    EvalVal.Num((ref.range.maxCol - ref.range.minCol + 1).toDouble())
                }
                "ADDRESS" -> {
                    val r = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val c = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val absNum = toNum(args.getOrNull(2) ?: EvalVal.Num(1.0))?.toInt() ?: 1
                    if (r < 1 || c < 1) return EvalVal.Err("#VALUE!")
                    val colL = colIndexToLetter(c - 1)
                    EvalVal.Str(
                        when (absNum) {
                            2 -> "$colL\$$r"
                            3 -> "\$$colL$r"
                            4 -> "$colL$r"
                            else -> "\$$colL\$$r"
                        }
                    )
                }
                "CHOOSE" -> {
                    val idx = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (idx !in 1 until args.size) EvalVal.Err("#VALUE!") else deref(args[idx])
                }
                "INDEX" -> {
                    val ref = args.getOrNull(0) as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val r1 = toNum(args.getOrNull(1) ?: EvalVal.Num(1.0))?.toInt() ?: 1
                    val c1 = toNum(args.getOrNull(2) ?: EvalVal.Num(1.0))?.toInt() ?: 1
                    val tr = ref.range.minRow + r1 - 1
                    val tc = ref.range.minCol + c1 - 1
                    if (tr !in ref.range.minRow..ref.range.maxRow || tc !in ref.range.minCol..ref.range.maxCol) {
                        EvalVal.Err("#REF!")
                    } else {
                        readCellEvalVal(ref.sheetIdx, tr, tc)
                    }
                }
                "MATCH" -> {
                    val key = deref(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val ref = args.getOrNull(1) as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val vals = collectCellVals(ref)
                    val keyText = toText(key)
                    val idx = vals.indexOfFirst { toText(it).equals(keyText, ignoreCase = true) }
                    if (idx < 0) EvalVal.Err("#N/A") else EvalVal.Num((idx + 1).toDouble())
                }
                "VLOOKUP" -> {
                    val key = deref(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val table = args.getOrNull(1) as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val colIdx = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val approx = toBool(args.getOrNull(3) ?: EvalVal.Bool(true)) ?: true
                    val tableCols = table.range.maxCol - table.range.minCol + 1
                    if (colIdx < 1 || colIdx > tableCols) return EvalVal.Err("#REF!")
                    val keyText = toText(key)
                    val keyNum = toNum(key)
                    var bestMatchRow = -1
                    for (r in table.range.minRow..table.range.maxRow) {
                        val firstCell = readCellEvalVal(table.sheetIdx, r, table.range.minCol)
                        if (toText(firstCell).equals(keyText, ignoreCase = true)) {
                            bestMatchRow = r
                            break
                        }
                        if (approx && keyNum != null) {
                            val cellNum = toNum(firstCell)
                            if (cellNum != null && cellNum <= keyNum) bestMatchRow = r
                        }
                    }
                    if (bestMatchRow < 0) EvalVal.Err("#N/A")
                    else readCellEvalVal(table.sheetIdx, bestMatchRow, table.range.minCol + colIdx - 1)
                }
                "HLOOKUP" -> {
                    val key = deref(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))
                    val table = args.getOrNull(1) as? EvalVal.RangeRef ?: return EvalVal.Err("#VALUE!")
                    val rowIdx = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    val tableRows = table.range.maxRow - table.range.minRow + 1
                    if (rowIdx < 1 || rowIdx > tableRows) return EvalVal.Err("#REF!")
                    val keyText = toText(key)
                    for (c in table.range.minCol..table.range.maxCol) {
                        val firstCell = readCellEvalVal(table.sheetIdx, table.range.minRow, c)
                        if (toText(firstCell).equals(keyText, ignoreCase = true)) {
                            return readCellEvalVal(table.sheetIdx, table.range.minRow + rowIdx - 1, c)
                        }
                    }
                    EvalVal.Err("#N/A")
                }

                // --- FINANCIAL ---
                "PMT" -> {
                    val rate = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val nper = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val pv = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val fv = toNum(args.getOrNull(3) ?: EvalVal.Num(0.0)) ?: 0.0
                    val type = toNum(args.getOrNull(4) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    if (nper == 0.0) return EvalVal.Err("#NUM!")
                    if (abs(rate) < 1e-12) return EvalVal.Num(-(pv + fv) / nper)
                    val pvif = (1.0 + rate).pow(nper)
                    var pmt = rate / (pvif - 1.0) * -(pv * pvif + fv)
                    if (type == 1) pmt /= (1.0 + rate)
                    EvalVal.Num(pmt)
                }
                "FV" -> {
                    val rate = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val nper = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val pmt = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val pv = toNum(args.getOrNull(3) ?: EvalVal.Num(0.0)) ?: 0.0
                    val type = toNum(args.getOrNull(4) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    if (abs(rate) < 1e-12) return EvalVal.Num(-(pv + pmt * nper))
                    val factor = (1.0 + rate).pow(nper)
                    EvalVal.Num(-pv * factor - pmt * (1.0 + rate * type) * (factor - 1.0) / rate)
                }
                "PV" -> {
                    val rate = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val nper = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val pmt = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val fv = toNum(args.getOrNull(3) ?: EvalVal.Num(0.0)) ?: 0.0
                    val type = toNum(args.getOrNull(4) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    if (abs(rate) < 1e-12) return EvalVal.Num(-(fv + pmt * nper))
                    val factor = (1.0 + rate).pow(nper)
                    EvalVal.Num((-fv - pmt * (1.0 + rate * type) * (factor - 1.0) / rate) / factor)
                }
                "NPV" -> {
                    val rate = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val (cfs, err) = collectNumbers(args.drop(1))
                    if (err != null) return err
                    var npv = 0.0
                    cfs.forEachIndexed { idx, cf -> npv += cf / (1.0 + rate).pow(idx + 1) }
                    EvalVal.Num(npv)
                }
                "SLN" -> {
                    val cost = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val salv = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val life = toNum(args.getOrNull(2) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    if (life == 0.0) EvalVal.Err("#DIV/0!") else EvalVal.Num((cost - salv) / life)
                }
                "EFFECT" -> {
                    val nom = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val n = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (n < 1 || nom <= 0) EvalVal.Err("#NUM!") else EvalVal.Num((1.0 + nom / n).pow(n) - 1.0)
                }
                "NOMINAL" -> {
                    val eff = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val n = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toInt() ?: return EvalVal.Err("#VALUE!")
                    if (n < 1 || eff <= 0) EvalVal.Err("#NUM!") else EvalVal.Num(n * ((1.0 + eff).pow(1.0 / n) - 1.0))
                }

                // --- ENGINEERING ---
                "BIN2DEC" -> {
                    val s = toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).trim()
                    val v = s.toLongOrNull(2) ?: return EvalVal.Err("#NUM!")
                    EvalVal.Num(v.toDouble())
                }
                "DEC2BIN" -> {
                    val n = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toLong() ?: return EvalVal.Err("#VALUE!")
                    val places = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    val bin = java.lang.Long.toBinaryString(n)
                    EvalVal.Str(if (places > bin.length) bin.padStart(places, '0') else bin)
                }
                "DEC2HEX" -> {
                    val n = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toLong() ?: return EvalVal.Err("#VALUE!")
                    val places = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    val hex = java.lang.Long.toHexString(n).uppercase(Locale.US)
                    EvalVal.Str(if (places > hex.length) hex.padStart(places, '0') else hex)
                }
                "DEC2OCT" -> {
                    val n = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toLong() ?: return EvalVal.Err("#VALUE!")
                    val places = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    val oct = java.lang.Long.toOctalString(n)
                    EvalVal.Str(if (places > oct.length) oct.padStart(places, '0') else oct)
                }
                "HEX2DEC" -> {
                    val s = toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).trim()
                    val v = s.toLongOrNull(16) ?: return EvalVal.Err("#NUM!")
                    EvalVal.Num(v.toDouble())
                }
                "OCT2DEC" -> {
                    val s = toText(args.firstOrNull() ?: return EvalVal.Err("#VALUE!")).trim()
                    val v = s.toLongOrNull(8) ?: return EvalVal.Err("#NUM!")
                    EvalVal.Num(v.toDouble())
                }
                "BIN2HEX" -> {
                    val s = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")).trim()
                    val v = s.toLongOrNull(2) ?: return EvalVal.Err("#NUM!")
                    val places = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    val hex = java.lang.Long.toHexString(v).uppercase(Locale.US)
                    EvalVal.Str(if (places > hex.length) hex.padStart(places, '0') else hex)
                }
                "HEX2BIN" -> {
                    val s = toText(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")).trim()
                    val v = s.toLongOrNull(16) ?: return EvalVal.Err("#NUM!")
                    val places = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0))?.toInt() ?: 0
                    val bin = java.lang.Long.toBinaryString(v)
                    EvalVal.Str(if (places > bin.length) bin.padStart(places, '0') else bin)
                }
                "DELTA" -> {
                    val a = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val b = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0)) ?: return EvalVal.Err("#VALUE!")
                    EvalVal.Num(if (abs(a - b) < 1e-12) 1.0 else 0.0)
                }
                "GESTEP" -> {
                    val a = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!")) ?: return EvalVal.Err("#VALUE!")
                    val step = toNum(args.getOrNull(1) ?: EvalVal.Num(0.0)) ?: return EvalVal.Err("#VALUE!")
                    EvalVal.Num(if (a >= step) 1.0 else 0.0)
                }
                "BITAND", "BITOR", "BITXOR" -> {
                    val a = toNum(args.getOrNull(0) ?: return EvalVal.Err("#VALUE!"))?.toLong() ?: return EvalVal.Err("#VALUE!")
                    val b = toNum(args.getOrNull(1) ?: return EvalVal.Err("#VALUE!"))?.toLong() ?: return EvalVal.Err("#VALUE!")
                    if (a < 0 || b < 0) return EvalVal.Err("#NUM!")
                    val res = when (name) {
                        "BITAND" -> a and b
                        "BITOR" -> a or b
                        else -> a xor b
                    }
                    EvalVal.Num(res.toDouble())
                }

                else -> EvalVal.Err("#NAME?")
            }
        }
    }
}

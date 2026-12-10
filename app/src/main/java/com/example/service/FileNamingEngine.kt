package com.example.service

data class FileNameValidationResult(
    val isValid: Boolean,
    val sanitized: String,
    val errorMessage: String? = null
)

data class ReservedPaperlyName(
    val number: Int,
    val baseName: String,
    val extension: String,
    val fullFileName: String
)

/**
 * Pure-Kotlin monotonic file naming, validation, and multi-file entry formatting for Paperly exports.
 * Zero Android dependencies so all rules run directly under fast JVM unit tests.
 */
object FileNamingEngine {

    const val PREFIX = "Paperly"
    const val MAX_BASE_NAME_LENGTH = 100
    private val ILLEGAL_CHARS = setOf('\\', '/', ':', '*', '?', '"', '<', '>', '|')
    private val PAPERLY_NUMBER_REGEX = Regex("^Paperly(\\d+)(?:_\\d+)?(?:\\.[^.]+)?$", RegexOption.IGNORE_CASE)

    fun extractPaperlyNumber(fileNameOrBase: String): Int? {
        val trimmed = fileNameOrBase.trim()
        val match = PAPERLY_NUMBER_REGEX.matchEntire(trimmed) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()
    }

    fun inferHighestUsedNumber(existingFileNames: Iterable<String>): Int {
        var maxNum = 0
        for (name in existingFileNames) {
            val num = extractPaperlyNumber(name)
            if (num != null && num > maxNum) {
                maxNum = num
            }
        }
        return maxNum
    }

    fun nextAvailableNumber(
        persistedCounter: Int,
        existingFileNames: Iterable<String>
    ): Int {
        val existingSet = existingFileNames.map { it.trim().lowercase() }.toSet()
        val existingBases = existingSet.map { name ->
            val dot = name.lastIndexOf('.')
            if (dot > 0) name.substring(0, dot) else name
        }.toSet()

        var candidate = maxOf(persistedCounter, inferHighestUsedNumber(existingFileNames)) + 1
        while (candidate < Int.MAX_VALUE) {
            val baseLower = "${PREFIX.lowercase()}$candidate"
            if (baseLower !in existingBases && existingBases.none { it.startsWith("${baseLower}_") }) {
                return candidate
            }
            candidate++
        }
        return candidate
    }

    fun buildReservedName(
        persistedCounter: Int,
        existingFileNames: Iterable<String>,
        extension: String
    ): ReservedPaperlyName {
        val cleanExt = extension.trim().trimStart('.').ifBlank { "pdf" }
        val num = nextAvailableNumber(persistedCounter, existingFileNames)
        val base = "$PREFIX$num"
        return ReservedPaperlyName(
            number = num,
            baseName = base,
            extension = cleanExt,
            fullFileName = "$base.$cleanExt"
        )
    }

    fun childEntryName(baseName: String, oneBasedIndex: Int, extension: String): String {
        val cleanBase = baseName.substringBeforeLast('.').ifBlank { PREFIX }
        val cleanExt = extension.trim().trimStart('.').ifBlank { "jpg" }
        return "${cleanBase}_${oneBasedIndex.coerceAtLeast(1)}.$cleanExt"
    }

    fun validateFileBaseName(rawInput: String): FileNameValidationResult {
        if (rawInput.isEmpty() || rawInput.isBlank()) {
            return FileNameValidationResult(
                isValid = false,
                sanitized = rawInput,
                errorMessage = "File name cannot be empty."
            )
        }
        if (rawInput.length > MAX_BASE_NAME_LENGTH) {
            return FileNameValidationResult(
                isValid = false,
                sanitized = rawInput,
                errorMessage = "Keep file name at $MAX_BASE_NAME_LENGTH characters or fewer."
            )
        }
        val badChar = rawInput.firstOrNull { it in ILLEGAL_CHARS || it.code < 32 }
        if (badChar != null) {
            return FileNameValidationResult(
                isValid = false,
                sanitized = rawInput,
                errorMessage = "Cannot contain \\ / : * ? \" < > | characters."
            )
        }
        if (rawInput.endsWith('.') || rawInput.endsWith(' ')) {
            return FileNameValidationResult(
                isValid = false,
                sanitized = rawInput,
                errorMessage = "File name cannot end with a dot or space."
            )
        }
        if (rawInput.startsWith('.')) {
            return FileNameValidationResult(
                isValid = false,
                sanitized = rawInput,
                errorMessage = "File name cannot start with a dot."
            )
        }
        return FileNameValidationResult(
            isValid = true,
            sanitized = rawInput.trimStart(),
            errorMessage = null
        )
    }

    fun fullNameWithExtension(baseName: String, extension: String): String {
        val cleanExt = extension.trim().trimStart('.').ifBlank { "pdf" }
        val baseOnly = if (baseName.endsWith(".$cleanExt", ignoreCase = true)) {
            baseName.dropLast(cleanExt.length + 1)
        } else {
            baseName
        }
        return "$baseOnly.$cleanExt"
    }

    fun validateRenameWithClash(
        rawBaseInput: String,
        extension: String,
        existingNamesInFolder: Iterable<String>,
        currentFullName: String
    ): FileNameValidationResult {
        val baseCheck = validateFileBaseName(rawBaseInput)
        if (!baseCheck.isValid) return baseCheck
        val cleanExt = extension.trim().trimStart('.')
        val proposedFull = if (cleanExt.isNotBlank()) {
            fullNameWithExtension(baseCheck.sanitized, cleanExt)
        } else {
            baseCheck.sanitized
        }
        if (proposedFull.equals(currentFullName.trim(), ignoreCase = true)) {
            return baseCheck
        }
        val clashes = existingNamesInFolder.any { existing ->
            existing.trim().equals(proposedFull, ignoreCase = true)
        }
        return if (clashes) {
            FileNameValidationResult(
                isValid = false,
                sanitized = baseCheck.sanitized,
                errorMessage = "A file named \"$proposedFull\" already exists in this folder."
            )
        } else {
            baseCheck
        }
    }

    /**
     * Generates a non-clashing "Keep both" copy filename preserving the original base name,
     * e.g., "report.pdf" -> "report (1).pdf", or "report (2).pdf" if (1) already exists.
     */
    fun keepBothVariantName(
        originalFileName: String,
        existingFileNames: Iterable<String> = emptyList(),
        fallbackExt: String = "pdf"
    ): String {
        val trimmed = originalFileName.trim().ifBlank { "document.$fallbackExt" }
        val dot = trimmed.lastIndexOf('.')
        val rawBase = if (dot > 0) trimmed.substring(0, dot) else trimmed
        val ext = (if (dot > 0 && dot < trimmed.lastIndex) trimmed.substring(dot + 1) else fallbackExt)
            .trim()
            .trimStart('.')
            .ifBlank { fallbackExt }
        val cleanBase = rawBase.trim().ifBlank { "document" }
        val existingLower = existingFileNames.map { it.trim().lowercase() }.toSet()

        var index = 1
        while (index < 10_000) {
            val candidate = "$cleanBase ($index).$ext"
            if (candidate.lowercase() !in existingLower) {
                return candidate
            }
            index++
        }
        return "$cleanBase (${System.currentTimeMillis()}).$ext"
    }
}

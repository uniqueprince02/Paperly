package com.example.service

import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import java.io.IOException

enum class PdfEncryptionCipher(val displayLabel: String) {
    NONE("None"),
    RC4_40("RC4-40"),
    RC4_128("RC4-128"),
    AES_128("AES-128"),
    AES_256("AES-256"),
    UNKNOWN_ENCRYPTED("Encrypted")
}

data class PdfPermissionConfig(
    val allowPrinting: Boolean = true,
    val allowCopying: Boolean = true,
    val allowEditing: Boolean = true,
    val allowAnnotating: Boolean = true
)

data class PdfSecurityInspection(
    val isEncrypted: Boolean = false,
    val cipher: PdfEncryptionCipher = PdfEncryptionCipher.NONE,
    val requiresOpenPassword: Boolean = false,
    val hasRestrictions: Boolean = false,
    val isOwnerUnlocked: Boolean = true,
    val canPrint: Boolean = true,
    val canCopy: Boolean = true,
    val canEdit: Boolean = true,
    val canAnnotate: Boolean = true,
    val isCorrupt: Boolean = false,
    val isUnsupportedEncryption: Boolean = false,
    val errorMessage: String? = null
) {
    val encryptedSummaryLabel: String
        get() = when {
            isUnsupportedEncryption -> "Yes (Unsupported)"
            !isEncrypted -> "No"
            cipher == PdfEncryptionCipher.NONE || cipher == PdfEncryptionCipher.UNKNOWN_ENCRYPTED -> "Yes"
            else -> "Yes (${cipher.displayLabel})"
        }
}

enum class PdfUnlockStatus {
    SUCCESS,
    WRONG_PASSWORD,
    NOT_OWNER_PASSWORD,
    CORRUPT_OR_UNSUPPORTED
}

data class PdfUnlockResult(
    val status: PdfUnlockStatus,
    val outputFile: File? = null,
    val pageCount: Int = 0,
    val cipher: PdfEncryptionCipher = PdfEncryptionCipher.NONE,
    val isOwnerUnlocked: Boolean = false,
    val errorMessage: String? = null
)

data class PasswordStrengthEvaluation(
    val score: Int, // 0..4
    val label: String,
    val hint: String
)

/**
 * Pure-JVM / PDFBox-Android PDF security engine.
 * Supports inspecting, unlocking (RC4-40/128, AES-128, AES-256), and AES-256 protecting PDFs.
 *
 * Security & privacy invariants:
 * - Accepts CharArray credentials and wipes sensitive buffers in finally blocks when requested.
 * - Never performs password guessing, dictionary attacks, or owner-password bypasses.
 */
object PdfSecurityEngine {

    private const val MAX_TRAILER_SCAN_BYTES = 160 * 1024

    fun wipeChars(chars: CharArray?) {
        chars?.fill('\u0000')
    }

    fun evaluatePasswordStrength(chars: CharArray): PasswordStrengthEvaluation {
        if (chars.isEmpty()) {
            return PasswordStrengthEvaluation(0, "Enter password", "Use at least 8 characters with letters and numbers")
        }
        var hasLower = false
        var hasUpper = false
        var hasDigit = false
        var hasSymbol = false
        for (c in chars) {
            when {
                c.isLowerCase() -> hasLower = true
                c.isUpperCase() -> hasUpper = true
                c.isDigit() -> hasDigit = true
                else -> hasSymbol = true
            }
        }
        val variety = listOf(hasLower, hasUpper, hasDigit, hasSymbol).count { it }
        val len = chars.size
        val score = when {
            len < 6 -> 1
            len < 8 -> if (variety >= 2) 2 else 1
            len < 12 -> if (variety >= 3) 3 else 2
            else -> if (variety >= 3) 4 else 3
        }
        return when (score) {
            1 -> PasswordStrengthEvaluation(1, "Weak", "Use 8+ characters for stronger protection")
            2 -> PasswordStrengthEvaluation(2, "Fair", "Add uppercase letters, numbers, or symbols")
            3 -> PasswordStrengthEvaluation(3, "Good", "Strong enough for everyday documents")
            else -> PasswordStrengthEvaluation(4, "Strong", "High-entropy password")
        }
    }

    fun inspectPdf(
        file: File,
        password: CharArray? = null,
        wipePassword: Boolean = false
    ): PdfSecurityInspection {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            if (wipePassword) wipeChars(password)
            return PdfSecurityInspection(
                isCorrupt = true,
                errorMessage = "File not found or empty."
            )
        }
        val pwdString = if (password != null) String(password) else ""
        return try {
            val doc = if (password != null) {
                PDDocument.load(file, pwdString)
            } else {
                PDDocument.load(file)
            }
            doc.use { pd ->
                val isEncrypted = pd.isEncrypted
                val cipher = if (isEncrypted) detectCipher(pd) else PdfEncryptionCipher.NONE
                val ap = pd.currentAccessPermission
                val canPrint = !isEncrypted || (ap?.canPrint() ?: true)
                val canCopy = !isEncrypted || (ap?.canExtractContent() ?: true)
                val canEdit = !isEncrypted || ((ap?.canModify() ?: true) && (ap?.canAssembleDocument() ?: true))
                val canAnnotate = !isEncrypted || (ap?.canModifyAnnotations() ?: true)
                val ownerUnlocked = !isEncrypted || (ap?.isOwnerPermission ?: false)
                val restricted = isEncrypted && !ownerUnlocked && (!canPrint || !canCopy || !canEdit || !canAnnotate)

                PdfSecurityInspection(
                    isEncrypted = isEncrypted,
                    cipher = cipher,
                    requiresOpenPassword = false,
                    hasRestrictions = restricted,
                    isOwnerUnlocked = ownerUnlocked,
                    canPrint = canPrint,
                    canCopy = canCopy,
                    canEdit = canEdit,
                    canAnnotate = canAnnotate,
                    isCorrupt = false,
                    isUnsupportedEncryption = false
                )
            }
        } catch (_: InvalidPasswordException) {
            val inferredCipher = inferCipherFromRawPdf(file)
            PdfSecurityInspection(
                isEncrypted = true,
                cipher = inferredCipher,
                requiresOpenPassword = true,
                hasRestrictions = true,
                isOwnerUnlocked = false,
                canPrint = false,
                canCopy = false,
                canEdit = false,
                canAnnotate = false
            )
        } catch (t: Throwable) {
            val unsupported = isUnsupportedCryptoError(t)
            val inferredCipher = if (unsupported) inferCipherFromRawPdf(file) else PdfEncryptionCipher.NONE
            PdfSecurityInspection(
                isEncrypted = unsupported || inferredCipher != PdfEncryptionCipher.NONE,
                cipher = if (unsupported) PdfEncryptionCipher.UNKNOWN_ENCRYPTED else inferredCipher,
                requiresOpenPassword = false,
                isOwnerUnlocked = false,
                isCorrupt = !unsupported,
                isUnsupportedEncryption = unsupported,
                errorMessage = if (unsupported) {
                    "This PDF uses an unsupported security handler or encryption mode."
                } else {
                    "Unable to inspect PDF. The file appears corrupted or invalid."
                }
            )
        } finally {
            if (wipePassword) wipeChars(password)
        }
    }

    /**
     * Removes PDF encryption ONLY when the caller supplies the valid password matching user/owner rules.
     * Preserves pages, bookmarks (document outline), AcroForms, annotations, and metadata.
     */
    fun unlockPdf(
        sourceFile: File,
        password: CharArray,
        outputFile: File,
        requireOwnerPermission: Boolean = false,
        wipePassword: Boolean = true
    ): PdfUnlockResult {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            if (wipePassword) wipeChars(password)
            return PdfUnlockResult(
                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                errorMessage = "Source PDF file is missing or empty."
            )
        }
        val pwdString = String(password)
        return try {
            PDDocument.load(sourceFile, pwdString).use { doc ->
                val cipher = if (doc.isEncrypted) detectCipher(doc) else PdfEncryptionCipher.NONE
                val ap = doc.currentAccessPermission
                val isOwner = !doc.isEncrypted || (ap?.isOwnerPermission ?: false)

                if (requireOwnerPermission && !isOwner) {
                    return PdfUnlockResult(
                        status = PdfUnlockStatus.NOT_OWNER_PASSWORD,
                        cipher = cipher,
                        isOwnerUnlocked = false,
                        errorMessage = "Enter the permissions (owner) password to remove restrictions."
                    )
                }

                // Preserve structure (pages, outline/bookmarks, AcroForm, annotations, documentInformation)
                doc.isAllSecurityToBeRemoved = true
                outputFile.parentFile?.mkdirs()
                doc.save(outputFile)

                PdfUnlockResult(
                    status = PdfUnlockStatus.SUCCESS,
                    outputFile = outputFile,
                    pageCount = doc.numberOfPages,
                    cipher = cipher,
                    isOwnerUnlocked = isOwner
                )
            }
        } catch (_: InvalidPasswordException) {
            PdfUnlockResult(
                status = PdfUnlockStatus.WRONG_PASSWORD,
                errorMessage = "Incorrect password"
            )
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            val unsupported = isUnsupportedCryptoError(t)
            PdfUnlockResult(
                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                errorMessage = if (unsupported) {
                    "Unsupported encryption algorithm or custom security handler."
                } else {
                    t.message?.takeIf { it.isNotBlank() } ?: "Could not unlock PDF. File may be corrupted."
                }
            )
        } finally {
            if (wipePassword) wipeChars(password)
        }
    }

    /**
     * Protects a PDF with AES-256 encryption, distinct optional owner password, and granular permissions.
     */
    fun protectPdf(
        sourceFile: File,
        outputFile: File,
        openPassword: CharArray,
        ownerPassword: CharArray? = null,
        permissions: PdfPermissionConfig = PdfPermissionConfig(),
        wipePasswords: Boolean = true
    ): Int {
        val openStr = String(openPassword)
        val ownerStr = if (ownerPassword != null && ownerPassword.isNotEmpty()) String(ownerPassword) else openStr
        return try {
            if (openStr.isEmpty() && ownerStr.isEmpty()) {
                throw IllegalArgumentException("Enter a password to protect this PDF.")
            }
            PDDocument.load(sourceFile).use { doc ->
                val ap = AccessPermission().apply {
                    setCanPrint(permissions.allowPrinting)
                    setCanPrintDegraded(permissions.allowPrinting)
                    setCanExtractContent(permissions.allowCopying)
                    setCanExtractForAccessibility(permissions.allowCopying)
                    setCanModify(permissions.allowEditing)
                    setCanAssembleDocument(permissions.allowEditing)
                    setCanFillInForm(permissions.allowEditing || permissions.allowAnnotating)
                    setCanModifyAnnotations(permissions.allowAnnotating)
                }
                val policy = StandardProtectionPolicy(ownerStr, openStr, ap).apply {
                    encryptionKeyLength = 256
                    isPreferAES = true
                    this.permissions = ap
                }
                doc.protect(policy)
                outputFile.parentFile?.mkdirs()
                doc.save(outputFile)
                doc.numberOfPages
            }
        } finally {
            if (wipePasswords) {
                wipeChars(openPassword)
                wipeChars(ownerPassword)
            }
        }
    }

    private fun detectCipher(doc: PDDocument): PdfEncryptionCipher {
        val enc = doc.encryption ?: return PdfEncryptionCipher.NONE
        val cos = enc.cosObject
        val filterName = cos.getNameAsString(COSName.FILTER)
        if (!filterName.isNullOrBlank() && filterName != "Standard") {
            return PdfEncryptionCipher.UNKNOWN_ENCRYPTED
        }
        val version = enc.version
        val keyBits = enc.length
        val cfm = extractCryptFilterMethod(cos)

        return when {
            version >= 5 || cfm == "AESV3" || keyBits >= 256 -> PdfEncryptionCipher.AES_256
            cfm == "AESV2" || (version == 4 && enc.isPreferAES()) -> PdfEncryptionCipher.AES_128
            keyBits >= 128 || version >= 2 -> PdfEncryptionCipher.RC4_128
            keyBits > 0 -> PdfEncryptionCipher.RC4_40
            else -> PdfEncryptionCipher.UNKNOWN_ENCRYPTED
        }
    }

    private fun com.tom_roush.pdfbox.pdmodel.encryption.PDEncryption.isPreferAES(): Boolean {
        val cfm = extractCryptFilterMethod(this.cosObject)
        return cfm == "AESV2" || cfm == "AESV3"
    }

    private fun extractCryptFilterMethod(encryptDict: COSDictionary?): String? {
        if (encryptDict == null) return null
        val cfBase: COSBase? = encryptDict.getDictionaryObject(COSName.getPDFName("CF"))
        val cfDict = cfBase as? COSDictionary ?: return null
        val cfmName = COSName.getPDFName("CFM")
        val stdCf = cfDict.getDictionaryObject(COSName.getPDFName("StdCF")) as? COSDictionary
        stdCf?.getNameAsString(cfmName)?.let { return it }
        for (key in cfDict.keySet()) {
            val child = cfDict.getDictionaryObject(key) as? COSDictionary
            val method = child?.getNameAsString(cfmName)
            if (!method.isNullOrBlank()) return method
        }
        return null
    }

    /**
     * Lightweight byte-level inspection used only when PDDocument.load rejects an open-password PDF
     * before returning a PDDocument instance, so File Info can still show e.g. "Yes (AES-256)".
     */
    fun inferCipherFromRawPdf(file: File): PdfEncryptionCipher {
        return runCatching {
            val len = file.length()
            if (len <= 0L) return PdfEncryptionCipher.NONE
            val text = file.inputStream().use { inp ->
                val headBytes = ByteArray(minOf(len, MAX_TRAILER_SCAN_BYTES.toLong()).toInt())
                val headRead = inp.read(headBytes)
                val headStr = if (headRead > 0) String(headBytes, 0, headRead, Charsets.ISO_8859_1) else ""
                if (len <= MAX_TRAILER_SCAN_BYTES) {
                    headStr
                } else {
                    val tailBytes = ByteArray(MAX_TRAILER_SCAN_BYTES)
                    file.inputStream().use { tailInp ->
                        val skip = (len - MAX_TRAILER_SCAN_BYTES).coerceAtLeast(0L)
                        tailInp.skip(skip)
                        val tailRead = tailInp.read(tailBytes)
                        headStr + "\n" + if (tailRead > 0) String(tailBytes, 0, tailRead, Charsets.ISO_8859_1) else ""
                    }
                }
            }
            if (!text.contains("/Encrypt")) return PdfEncryptionCipher.NONE
            when {
                text.contains("/CFM/AESV3") || text.contains("/CFM /AESV3") ||
                    Regex("""/V\s+5\b""").containsMatchIn(text) ||
                    Regex("""/Length\s+256\b""").containsMatchIn(text) -> PdfEncryptionCipher.AES_256
                text.contains("/CFM/AESV2") || text.contains("/CFM /AESV2") -> PdfEncryptionCipher.AES_128
                Regex("""/Length\s+128\b""").containsMatchIn(text) ||
                    Regex("""/V\s+4\b""").containsMatchIn(text) ||
                    Regex("""/V\s+2\b""").containsMatchIn(text) -> PdfEncryptionCipher.RC4_128
                Regex("""/V\s+1\b""").containsMatchIn(text) -> PdfEncryptionCipher.RC4_40
                else -> PdfEncryptionCipher.UNKNOWN_ENCRYPTED
            }
        }.getOrDefault(PdfEncryptionCipher.UNKNOWN_ENCRYPTED)
    }

    private fun isUnsupportedCryptoError(t: Throwable): Boolean {
        val msg = t.message.orEmpty()
        return msg.contains("Filter", ignoreCase = true) ||
            msg.contains("security handler", ignoreCase = true) ||
            msg.contains("public key", ignoreCase = true) ||
            msg.contains("algorithm", ignoreCase = true) ||
            (t is IOException && msg.contains("Unsupported", ignoreCase = true))
    }
}

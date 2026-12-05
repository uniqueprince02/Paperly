package com.example.scanner.model

import android.graphics.Bitmap
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.service.OcrWordBox
import java.io.File
import java.util.UUID

data class ScanCorner(
    val x: Float,
    val y: Float
)

data class ScanQuad(
    val topLeft: ScanCorner,
    val topRight: ScanCorner,
    val bottomRight: ScanCorner,
    val bottomLeft: ScanCorner
) {
    fun asList(): List<ScanCorner> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    companion object {
        val FULL = ScanQuad(
            topLeft = ScanCorner(0f, 0f),
            topRight = ScanCorner(1f, 0f),
            bottomRight = ScanCorner(1f, 1f),
            bottomLeft = ScanCorner(0f, 1f)
        )

        val DEFAULT_INSET = ScanQuad(
            topLeft = ScanCorner(0.08f, 0.08f),
            topRight = ScanCorner(0.92f, 0.08f),
            bottomRight = ScanCorner(0.92f, 0.92f),
            bottomLeft = ScanCorner(0.08f, 0.92f)
        )

        fun fromUnordered(points: List<ScanCorner>): ScanQuad {
            if (points.size < 4) return FULL
            val tl = points.minBy { it.x + it.y }
            val br = points.maxBy { it.x + it.y }
            val tr = points.maxBy { it.x - it.y }
            val bl = points.minBy { it.x - it.y }
            return ScanQuad(
                topLeft = tl.coerceUnit(),
                topRight = tr.coerceUnit(),
                bottomRight = br.coerceUnit(),
                bottomLeft = bl.coerceUnit()
            )
        }
    }
}

private fun ScanCorner.coerceUnit(): ScanCorner = ScanCorner(
    x = x.coerceIn(0f, 1f),
    y = y.coerceIn(0f, 1f)
)

enum class AspectPreset(val label: String, val ratioWidthOverHeight: Float?) {
    AUTO("Auto", null),
    A4("A4", 210f / 297f),
    BOOK("Book", 155f / 235f),
    LETTER("Letter", 8.5f / 11f),
    RECEIPT("Receipt", 1f / 2.5f),
    ID_CARD("ID Card", 85.6f / 53.98f),
    BUSINESS_CARD("Business Card", 3.5f / 2.0f)
}

enum class ScanFilterType(val label: String) {
    ORIGINAL("Original"),
    AUTO_ENHANCE("Auto Enhance"),
    BW_DOCUMENT("B&W Doc"),
    GRAYSCALE("Grayscale"),
    MAGIC_COLOR("Magic Color"),
    LIGHTEN("Lighten"),
    SOFT("Soft"),
    PHOTO("Photo")
}

enum class ScanObjectType(
    val label: String,
    val detectedMessage: String,
    val defaultAspectPreset: AspectPreset,
    val recommendedFilter: ScanFilterType
) {
    DOCUMENT("Document", "Document detected", AspectPreset.A4, ScanFilterType.AUTO_ENHANCE),
    BOOK("Book", "Book detected", AspectPreset.BOOK, ScanFilterType.AUTO_ENHANCE),
    ID_CARD("ID Card", "ID Card detected", AspectPreset.ID_CARD, ScanFilterType.MAGIC_COLOR),
    RECEIPT("Receipt", "Receipt detected", AspectPreset.RECEIPT, ScanFilterType.BW_DOCUMENT),
    BUSINESS_CARD("Business Card", "Business Card detected", AspectPreset.BUSINESS_CARD, ScanFilterType.MAGIC_COLOR),
    UNKNOWN("Document", "Document detected", AspectPreset.AUTO, ScanFilterType.AUTO_ENHANCE)
}

enum class ScanCategoryMode(
    val label: String,
    val forcedType: ScanObjectType?
) {
    AUTO("Auto ID", null),
    DOCUMENT("Document", ScanObjectType.DOCUMENT),
    BOOK("Book", ScanObjectType.BOOK),
    ID_CARD("ID Card", ScanObjectType.ID_CARD),
    RECEIPT("Receipt", ScanObjectType.RECEIPT),
    BUSINESS_CARD("Card", ScanObjectType.BUSINESS_CARD)
}

data class ScanFilterParams(
    val filterType: ScanFilterType = ScanFilterType.AUTO_ENHANCE,
    val brightness: Float = 0f,        // -0.45f .. +0.45f
    val contrast: Float = 1f,          // 0.6f .. 1.8f
    val sharpness: Float = 0.25f,      // 0f .. 1f
    val shadowRemoval: Float = 0.65f,  // 0f .. 1f
    val denoise: Boolean = false,
    val deskew: Boolean = false
)

enum class ScannerStep {
    PRE_PERMISSION,
    CAMERA,
    CROP_REVIEW,
    ENHANCE,
    EXPORT
}

enum class CameraAccessState {
    CHECKING,
    PRE_PERMISSION,
    READY,
    DENIED,
    PERMANENTLY_DENIED,
    NO_CAMERA,
    CAMERA_BUSY,
    ERROR
}

enum class CameraGuidance(val message: String) {
    PRO_SCAN_OFF("Pro Scan Off • Manual capture"),
    PLACE_DOC("Align document, book or ID"),
    MOVE_CLOSER("Move closer to fill frame"),
    HOLD_STEADY("Hold steady..."),
    DOC_DETECTED("Document detected"),
    LOW_LIGHT("Low light — try Flash")
}

enum class ScanExportFormat(val label: String, val ext: String) {
    PDF("PDF Document", "pdf"),
    JPG("JPG Images", "jpg"),
    PNG("PNG Images", "png"),
    TXT("Plain Text (OCR)", "txt")
}

data class ScannedPage(
    val id: String = UUID.randomUUID().toString(),
    val rawFile: File,
    val quad: ScanQuad = ScanQuad.DEFAULT_INSET,
    val lastAutoOrFullQuad: ScanQuad? = null,
    val aspectPreset: AspectPreset = AspectPreset.AUTO,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val rotationDegrees: Int = 0,
    val filterParams: ScanFilterParams = ScanFilterParams(),
    val croppedPreviewFile: File? = null,
    val enhancedPreviewFile: File? = null,
    val fullEnhancedFile: File? = null,
    val ocrText: String = "",
    val ocrBoxes: List<OcrWordBox> = emptyList(),
    val widthPx: Int = 0,
    val heightPx: Int = 0
)

data class ScanExportOptions(
    val fileName: String,
    val format: ScanExportFormat = ScanExportFormat.PDF,
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val marginPt: Float = 18f,
    val quality: Int = 85,
    val targetSizeKb: Int = 0,
    val searchablePdf: Boolean = true,
    val ocrLanguage: OcrLanguage = OcrLanguage.ENGLISH,
    val applyWatermark: Boolean = true
)

data class ExportedScanResult(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val format: ScanExportFormat,
    val ocrTextCombined: String = ""
)

data class PreviewCropDraft(
    val rawFile: File,
    val previewBitmap: Bitmap?,
    val quad: ScanQuad,
    val cropState: CropState? = null,
    val lastAutoOrFullQuad: ScanQuad = quad,
    val rotationDegrees: Int = 0,
    val aspectPreset: AspectPreset = AspectPreset.AUTO,
    val aspectLocked: Boolean = false,
    val userEdited: Boolean = false,
    val cropResetRevision: Int = 0,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val objectConfidence: Float = 0f,
    val editingPageId: String? = null
)

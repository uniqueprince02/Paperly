package com.example.model

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

@Serializable
enum class DocType(val label: String, val badge: String) {
    PDF("PDF Document", "PDF"),
    DOCX("Word Document", "DOCX"),
    XLSX("Excel Workbook", "XLSX"),
    CSV("CSV Sheet", "CSV"),
    PPTX("Presentation", "PPTX"),
    TXT("Plain Text", "TXT"),
    MD("Markdown", "MD"),
    JSON("JSON Data", "JSON"),
    HTML("HTML Page", "HTML"),
    IMAGE("Image", "IMG"),
    UNSUPPORTED("Unsupported", "FILE")
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Serializable
enum class CompressionMode(val label: String, val description: String) {
    LIGHT("Light", "Lossless stream optimization; keeps text crisp"),
    BALANCED("Balanced", "Moderate image compression at 150 DPI"),
    STRONG("Strong", "Maximum size reduction at 96 DPI (rasterized)")
}

@Serializable
enum class OcrLanguage(val label: String, val code: String) {
    ENGLISH("English", "en"),
    SPANISH("Spanish", "es"),
    FRENCH("French", "fr"),
    GERMAN("German", "de"),
    ITALIAN("Italian", "it"),
    PORTUGUESE("Portuguese", "pt")
}

@Serializable
enum class PdfPageSize(val label: String, val widthPt: Float, val heightPt: Float) {
    A4("A4", 595f, 842f),
    LETTER("Letter", 612f, 792f),
    FIT_IMAGE("Fit to Image", 0f, 0f)
}

@Serializable
enum class HomeDocViewMode(val label: String) {
    LIST("List"),
    GRID("Grid")
}

@Serializable
enum class HomeSortField(val label: String) {
    DATE_MODIFIED("Date modified"),
    NAME("Name"),
    SIZE("Size"),
    TYPE("Type")
}

@Serializable
data class AppSettings(
    val schemaVersion: Int = 5,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val matchWallpaperUpdateColors: Boolean = true,
    val defaultCompression: CompressionMode = CompressionMode.BALANCED,
    val defaultOcrLanguage: OcrLanguage = OcrLanguage.ENGLISH,
    val defaultPageSize: PdfPageSize = PdfPageSize.A4,
    val homeDocViewMode: HomeDocViewMode = HomeDocViewMode.LIST,
    val homeSortField: HomeSortField = HomeSortField.DATE_MODIFIED,
    val homeSortAscending: Boolean = false,
    val askFileNameBeforeSaving: Boolean = true,
    val watermarkScansAndCollages: Boolean = true,
    val composerPositionStepPx: Int = 5,
    val hasSeenPdfEditCoachMark: Boolean = false,
    val lastHomeFilterCategory: DocumentFilterCategory = DocumentFilterCategory.ALL,
    val autoCheckUpdatesOnLaunch: Boolean = false,
    val downloadUpdatesOnWifiOnly: Boolean = true,
    val showUpdateBubbleOnHome: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val lastSeenChangelogVersionCode: Int = 0,
    val hideProtectedPdfsInRecentsAndScreenshots: Boolean = true
)

@Serializable
data class RecentFileItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sizeBytes: Long,
    val docType: DocType,
    val uriString: String = "",
    val lastOpenedMs: Long = System.currentTimeMillis()
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data class Loading(val message: String = "Loading...") : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val hint: String? = null) : UiState<Nothing>
}

data class OperationProgress(
    val title: String,
    val detail: String = "",
    val progress: Float? = null,
    val isCancellable: Boolean = true
)

data class ActiveDocumentSession(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val workingFile: File,
    val docType: DocType,
    val sizeBytes: Long,
    val sourceUri: Uri? = null,
    val isDirty: Boolean = false,
    val originalFile: File = workingFile,
    val isExternalTempCopy: Boolean = false,
    val isProtectedPdf: Boolean = false
)

// --- PDF Models ---

enum class PdfWorkspaceTab(val label: String) {
    VIEW("View"),
    PAGES("Pages"),
    EDIT("Edit"),
    ANNOTATE("Annotate"),
    FORMS("Forms"),
    TEXT("Text & OCR"),
    COMPRESS("Compress"),
    PROTECT("Protect"),
    CONVERT("Convert")
}

enum class PdfEditTool(val label: String) {
    NONE("Select"),
    TEXT("Text"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKE("Strike"),
    DRAW("Draw"),
    RECT("Rectangle"),
    ELLIPSE("Ellipse"),
    ARROW("Arrow"),
    LINE("Line"),
    IMAGE("Image"),
    SIGNATURE("Sign"),
    WHITEOUT("Whiteout")
}

sealed interface PdfAnnotation {
    val id: String
    val pageIndex: Int
    val colorArgb: Int

    data class TextBox(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val normX: Float,
        val normY: Float,
        val text: String,
        val fontSizePt: Float = 14f,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val rotationDeg: Float = 0f,
        val opacity: Float = 1f,
        override val colorArgb: Int = 0xFF1F1A17.toInt()
    ) : PdfAnnotation

    data class MarkupRect(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val normLeft: Float,
        val normTop: Float,
        val normRight: Float,
        val normBottom: Float,
        val kind: MarkupKind,
        val strokeWidthPt: Float = 2f,
        val opacity: Float = 1f,
        override val colorArgb: Int
    ) : PdfAnnotation

    data class FreehandPath(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val points: List<Pair<Float, Float>>, // normalized 0..1
        val strokeWidthPt: Float = 2.5f,
        val opacity: Float = 1f,
        override val colorArgb: Int = 0xFFC4501B.toInt()
    ) : PdfAnnotation

    data class Shape(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val kind: ShapeKind,
        val normStartX: Float,
        val normStartY: Float,
        val normEndX: Float,
        val normEndY: Float,
        val strokeWidthPt: Float = 2f,
        val opacity: Float = 1f,
        override val colorArgb: Int = 0xFFC4501B.toInt()
    ) : PdfAnnotation

    data class BitmapStamp(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val normX: Float,
        val normY: Float,
        val normWidth: Float,
        val normHeight: Float,
        val bitmap: Bitmap,
        val isSignature: Boolean = false,
        val rotationDeg: Float = 0f,
        val opacity: Float = 1f,
        override val colorArgb: Int = 0xFF000000.toInt()
    ) : PdfAnnotation
}

enum class MarkupKind { HIGHLIGHT, UNDERLINE, STRIKE, WHITEOUT }
enum class ShapeKind { RECTANGLE, ELLIPSE, LINE, ARROW }

data class WatermarkConfig(
    val text: String = "",
    val opacity: Float = 0.25f,
    val angleDegrees: Float = 45f,
    val fontSizePt: Float = 42f
)

data class HeaderFooterConfig(
    val headerText: String = "",
    val footerText: String = "",
    val includePageNumbers: Boolean = false
)

data class CropConfig(
    val leftPercent: Float = 0f,
    val topPercent: Float = 0f,
    val rightPercent: Float = 0f,
    val bottomPercent: Float = 0f
)

data class AcroFormFieldItem(
    val fullyQualifiedName: String,
    val fieldType: String,
    val value: String,
    val isChecked: Boolean = false,
    val options: List<String> = emptyList()
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val matchCountOnPage: Int
)

data class PdfCompressionReport(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val savedPercent: Int,
    val warning: String? = null
)

data class PdfMetadataInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val creator: String = ""
)

// --- DOCX / Rich Text Models ---

enum class BlockAlignment { START, CENTER, END }
enum class RichBlockType { PARAGRAPH, HEADING_1, HEADING_2, HEADING_3, BULLET_ITEM, NUMBERED_ITEM, BLOCKQUOTE, HORIZONTAL_RULE, TABLE, IMAGE }

data class RichBlock(
    val id: String = UUID.randomUUID().toString(),
    val type: RichBlockType = RichBlockType.PARAGRAPH,
    val text: String = "",
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isStrikethrough: Boolean = false,
    val fontSizeSp: Int = 16,
    val fontFamilyName: String = "Sans",
    val textColorHex: String = "#1F1A17",
    val highlightColorHex: String? = null,
    val alignment: BlockAlignment = BlockAlignment.START,
    val linkUrl: String? = null,
    val tableRows: List<List<String>> = emptyList(),
    val imagePath: String? = null,
    val imageWidthPercent: Int = 85,
    val imageRotationDeg: Int = 0,
    val isSignature: Boolean = false
)

// --- Spreadsheet Models ---

enum class CsvDelimiter(val label: String, val char: Char) {
    COMMA("Comma (,)", ','),
    SEMICOLON("Semicolon (;)", ';'),
    TAB("Tab (\\t)", '\t')
}

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<String>>,
    val cellStyles: Map<Long, SheetCellStyle> = emptyMap(),
    val cachedFormulas: Map<Long, String> = emptyMap(),
    val merges: List<CellRange> = emptyList(),
    val colWidthsPt: Map<Int, Float> = emptyMap(),
    val rowHeightsPt: Map<Int, Float> = emptyMap(),
    val defaultColWidthPt: Float = 64f,
    val defaultRowHeightPt: Float = 20f,
    val hiddenRows: Set<Int> = emptySet(),
    val hiddenCols: Set<Int> = emptySet(),
    val frozenRows: Int = 0,
    val frozenCols: Int = 0,
    val tabColorArgb: Int? = null,
    val isHidden: Boolean = false,
    val comments: Map<Long, String> = emptyMap(),
    val hyperlinks: Map<Long, String> = emptyMap(),
    val conditionalRules: List<ConditionalFormatRule> = emptyList(),
    val images: List<SheetEmbeddedImage> = emptyList(),
    val pageSetup: SheetPageSetup = SheetPageSetup(),
    val sourceSheetPath: String? = null
)

data class SpreadsheetWorkbook(
    val sheets: List<SpreadsheetSheet>,
    val activeSheetIndex: Int = 0,
    val freezeHeaderRow: Boolean = true,
    val delimiter: CsvDelimiter = CsvDelimiter.COMMA,
    val date1904: Boolean = false,
    val originalEntries: Map<String, ByteArray> = emptyMap(),
    val sourceFormat: String = "xlsx"
)


// --- Presentation Models ---

data class PptxSlide(
    val index: Int,
    val title: String,
    val bodyLines: List<String>,
    val notes: String,
    val slideWidthPt: Float = 720f,
    val slideHeightPt: Float = 540f,
    val background: SlideFill? = null,
    val elements: List<SlideVisualElement> = emptyList(),
    val id: String = UUID.randomUUID().toString(),
    val masterElements: List<SlideVisualElement> = emptyList(),
    val layoutType: SlideLayoutType = SlideLayoutType.BLANK,
    val isHidden: Boolean = false,
    val transition: SlideTransitionSpec = SlideTransitionSpec(),
    val comments: List<SlideComment> = emptyList(),
    val sourceSlidePath: String? = null,
    val preservedUnsupportedNodes: List<String> = emptyList(),
    val rawTimingXml: String? = null,
    val showMasterShapes: Boolean = true
)

// --- Image Editor Models ---

enum class ImageFormatOption(val label: String, val ext: String, val mimeType: String) {
    JPEG("JPG", "jpg", "image/jpeg"),
    WEBP("WebP", "webp", "image/webp"),
    PNG("PNG", "png", "image/png")
}

data class ImageEditConfig(
    val format: ImageFormatOption = ImageFormatOption.JPEG,
    val quality: Int = 82,
    val maxWidth: Int = 0,
    val maxHeight: Int = 0,
    val targetSizeKb: Int = 0,
    val stripExif: Boolean = true,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val grayscale: Boolean = false,
    val cropPreset: CropPreset = CropPreset.ORIGINAL
)

enum class CropPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    THREE_FOUR("3:4", 3f / 4f)
}

// --- Batch & Diff Models ---

enum class BatchOperationType(val label: String) {
    COMPRESS_IMAGES("Compress Images -> ZIP"),
    IMAGES_TO_PDF("Images -> Single PDF"),
    MERGE_PDFS("Merge PDFs"),
    OCR_IMAGES("OCR Images -> TXT")
}

enum class BatchItemStatus { PENDING, RUNNING, DONE, ERROR, CANCELLED }

data class BatchQueueItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sizeBytes: Long,
    val uri: Uri,
    val status: BatchItemStatus = BatchItemStatus.PENDING,
    val detail: String = ""
)

enum class DiffKind { SAME, ADDED, REMOVED }

data class DiffLine(
    val leftLineNum: Int?,
    val rightLineNum: Int?,
    val text: String,
    val kind: DiffKind
)

@Serializable
enum class DocumentFilterCategory(val label: String) {
    ALL("All"),
    STARRED("Starred"),
    PDF("PDF"),
    DOCX("DOCX"),
    SHEETS("Sheets"),
    SLIDES("Slides"),
    TEXT("Text"),
    JSON("JSON"),
    HTML("HTML"),
    OTHER("Other")
}

data class DeviceDocumentItem(
    val id: String,
    val name: String,
    val path: String,
    val folderName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val docType: DocType
)

data class DocumentPageCountState(
    val pageCount: Int? = null,
    val isLocked: Boolean = false,
    val isEncrypted: Boolean = false
)


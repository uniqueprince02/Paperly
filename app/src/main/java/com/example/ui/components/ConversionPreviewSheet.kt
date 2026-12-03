package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DocType
import com.example.model.PdfPageSize
import com.example.service.FileHelperService
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ConversionPreviewMode {
    PDF_TO_WORD,
    TO_PDF
}

data class ConversionOutputResult(
    val file: File,
    val suggestedName: String,
    val mimeType: String,
    val docType: DocType
)

/**
 * Preview + conversion bottom sheet for:
 * - PDF to Word (.docx)
 * - Word / Excel / CSV / PPTX / Text / Image to PDF (.pdf)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversionPreviewSheet(
    sourceFile: File,
    sourceFileName: String,
    sourceDocType: DocType,
    mode: ConversionPreviewMode,
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenGenerated: (File, String, DocType) -> Unit,
    onRunOcrFirst: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var previewBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var textSnippet by remember { mutableStateOf("") }
    var pageCount by remember { mutableStateOf(0) }
    var hasTextLayer by remember { mutableStateOf(true) }
    var isInspecting by remember { mutableStateOf(true) }

    var isConverting by remember { mutableStateOf(false) }
    var progressValue by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var outputResult by remember { mutableStateOf<ConversionOutputResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceFile.absolutePath, sourceDocType, mode) {
        isInspecting = true
        runCatching {
            withContext(Dispatchers.IO) {
                when (sourceDocType) {
                    DocType.PDF -> {
                        val total = runCatching { mainVm.pdfService.getPageCount(sourceFile) }.getOrDefault(0)
                        val previews = mutableListOf<Bitmap>()
                        val maxPreview = minOf(total, 3)
                        for (i in 0 until maxPreview) {
                            runCatching {
                                mainVm.pdfService.renderPageBitmap(sourceFile, i, targetWidthPx = 420)
                            }.getOrNull()?.let { previews.add(it) }
                        }
                        val firstText = runCatching {
                            mainVm.pdfService.extractTextPerPage(sourceFile).take(2).any { it.isNotBlank() }
                        }.getOrDefault(true)
                        Triple(previews, "", Pair(total, firstText))
                    }
                    DocType.IMAGE -> {
                        val bmp = runCatching {
                            mainVm.imageService.loadBitmapSafely(sourceFile, maxDimension = 720)
                        }.getOrNull()
                        Triple(listOfNotNull(bmp), "", Pair(1, true))
                    }
                    DocType.DOCX -> {
                        val blocks = runCatching { mainVm.docxService.readDocx(sourceFile) }.getOrDefault(emptyList())
                        val summary = blocks.filter { it.text.isNotBlank() }.take(5).joinToString("\n") { it.text }
                        Triple(emptyList(), summary, Pair(blocks.size.coerceAtLeast(1), true))
                    }
                    DocType.PPTX -> {
                        val slides = runCatching { mainVm.pptxService.readPptx(sourceFile) }.getOrDefault(emptyList())
                        val previews = slides.take(3).map { mainVm.pptxService.renderSlideToBitmap(it, width = 640, height = 360) }
                        Triple(previews, "", Pair(slides.size, true))
                    }
                    DocType.XLSX, DocType.CSV -> {
                        val wb = runCatching {
                            if (sourceDocType == DocType.CSV) mainVm.spreadsheetService.readCsv(sourceFile)
                            else mainVm.spreadsheetService.readXlsx(sourceFile)
                        }.getOrNull()
                        val firstSheet = wb?.sheets?.firstOrNull()
                        val previewText = firstSheet?.rows?.take(5)?.joinToString("\n") { row ->
                            row.take(4).joinToString(" | ")
                        }.orEmpty()
                        Triple(emptyList(), previewText, Pair(wb?.sheets?.size ?: 1, true))
                    }
                    else -> {
                        val raw = runCatching { sourceFile.readText().take(500) }.getOrDefault("")
                        Triple(emptyList(), raw, Pair(1, true))
                    }
                }
            }
        }.onSuccess { (bmps, snippet, meta) ->
            previewBitmaps = bmps
            textSnippet = snippet
            pageCount = meta.first
            hasTextLayer = meta.second
        }
        isInspecting = false
    }

    val titleText = when {
        mode == ConversionPreviewMode.PDF_TO_WORD -> "PDF to Word (.docx)"
        sourceDocType == DocType.DOCX -> "Word to PDF"
        sourceDocType == DocType.IMAGE -> "Image to PDF"
        else -> "Convert to PDF"
    }
    val ctaLabel = when {
        mode == ConversionPreviewMode.PDF_TO_WORD -> "Convert to Word"
        else -> "Convert to PDF"
    }

    ModalBottomSheet(
        onDismissRequest = {
            activeJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (reduceTransparency) {
            MaterialTheme.colorScheme.surface
        } else if (isDark) {
            Color(0xEE1E1916)
        } else {
            Color(0xF5FCF7F2)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("conversion_preview_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = sourceFileName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Preview Area
            if (isInspecting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (previewBitmaps.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(previewBitmaps) { idx, bmp ->
                        val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(140.dp)
                                    .aspectRatio(aspect.coerceIn(0.55f, 1.85f))
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Preview page ${idx + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = "Page ${idx + 1}" + if (pageCount > previewBitmaps.size && idx == previewBitmaps.lastIndex) " of $pageCount" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (textSnippet.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 150.dp)
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 16.dp,
                            elevation = 2.dp
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = textSnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 7,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (mode == ConversionPreviewMode.PDF_TO_WORD) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = BurntOrange, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Extracts headings, lists, paragraphs, and embedded images. Complex multi-column layouts may differ slightly in Word.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isInspecting && !hasTextLayer) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BurntOrange.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, BurntOrange.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = BurntOrange)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No selectable text layer detected",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "This looks like a scanned PDF. Run OCR first to recognize editable text.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (onRunOcrFirst != null) {
                                TextButton(onClick = {
                                    onDismiss()
                                    onRunOcrFirst()
                                }) {
                                    Text("Run OCR")
                                }
                            }
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (isConverting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progressValue.coerceIn(0.05f, 1f) },
                        color = BurntOrange,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(progressLabel, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            activeJob?.cancel()
                            isConverting = false
                            progressLabel = ""
                        }) {
                            Text("Cancel")
                        }
                    }
                }
            }

            outputResult?.let { res ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 18.dp,
                            tintColor = BurntOrange.copy(alpha = 0.10f),
                            elevation = 4.dp
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D52))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(res.suggestedName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(FileHelperService.formatBytes(res.file.length()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenGenerated(res.file, res.suggestedName, res.docType)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("conversion_result_open_button")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open")
                        }
                        OutlinedButton(
                            onClick = {
                                mainVm.shareFile(
                                    file = res.file,
                                    ext = res.suggestedName.substringAfterLast('.', "pdf"),
                                    exactFileName = res.suggestedName
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("conversion_result_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = {
                                mainVm.requestSaveAs(res.file, res.suggestedName, res.mimeType)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Save copy", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (outputResult == null && !isConverting) {
                Button(
                    onClick = {
                        errorMessage = null
                        isConverting = true
                        progressValue = 0.08f
                        progressLabel = "Starting conversion..."
                        activeJob = scope.launch {
                            runCatching {
                                when (mode) {
                                    ConversionPreviewMode.PDF_TO_WORD -> {
                                        val mediaDir = File(mainVm.fileHelper.workspaceDir(), "pdf_word_media_${System.currentTimeMillis()}").apply { mkdirs() }
                                        val blocks = mainVm.pdfService.extractPdfToRichBlocks(
                                            pdfFile = sourceFile,
                                            imageOutputDir = mediaDir
                                        ) { p, total ->
                                            progressValue = (p.toFloat() / total.coerceAtLeast(1)) * 0.8f
                                            progressLabel = "Extracting page $p of $total..."
                                        }
                                        progressValue = 0.9f
                                        progressLabel = "Building Word (.docx)..."
                                        val out = mainVm.fileHelper.createTempFile("pdf_word", "docx")
                                        mainVm.docxService.writeDocx(blocks, out)
                                        val outName = mainVm.reservePaperlyName("docx").fullFileName
                                        ConversionOutputResult(
                                            file = out,
                                            suggestedName = outName,
                                            mimeType = FileHelperService.mimeForExtension("docx"),
                                            docType = DocType.DOCX
                                        )
                                    }
                                    ConversionPreviewMode.TO_PDF -> {
                                        val out = mainVm.fileHelper.createTempFile("converted_pdf", "pdf")
                                        when (sourceDocType) {
                                            DocType.DOCX -> {
                                                progressLabel = "Reading Word document..."
                                                progressValue = 0.4f
                                                val blocks = mainVm.docxService.readDocx(sourceFile)
                                                progressLabel = "Rendering PDF pages..."
                                                progressValue = 0.8f
                                                mainVm.docxService.exportToPdf(blocks, out)
                                            }
                                            DocType.XLSX -> {
                                                progressLabel = "Reading Excel sheets..."
                                                progressValue = 0.4f
                                                val wb = mainVm.spreadsheetService.readXlsx(sourceFile)
                                                progressLabel = "Rendering PDF..."
                                                progressValue = 0.8f
                                                mainVm.spreadsheetService.exportToPdf(wb, out)
                                            }
                                            DocType.CSV -> {
                                                progressLabel = "Reading CSV table..."
                                                progressValue = 0.4f
                                                val wb = mainVm.spreadsheetService.readCsv(sourceFile)
                                                progressLabel = "Rendering PDF..."
                                                progressValue = 0.8f
                                                mainVm.spreadsheetService.exportToPdf(wb, out)
                                            }
                                            DocType.PPTX -> {
                                                progressLabel = "Reading presentation slides..."
                                                progressValue = 0.4f
                                                val slides = mainVm.pptxService.readPptx(sourceFile)
                                                progressLabel = "Rendering ${slides.size} slides to PDF..."
                                                progressValue = 0.8f
                                                mainVm.pptxService.exportToPdf(slides, out)
                                            }
                                            DocType.IMAGE -> {
                                                progressLabel = "Embedding image in PDF..."
                                                progressValue = 0.55f
                                                mainVm.pdfService.imagesToPdf(
                                                    imageFiles = listOf(sourceFile),
                                                    outputFile = out,
                                                    pageSize = PdfPageSize.A4
                                                )
                                            }
                                            else -> {
                                                progressLabel = "Formatting text to PDF..."
                                                progressValue = 0.55f
                                                val text = withContext(Dispatchers.IO) { sourceFile.readText() }
                                                mainVm.pdfService.textToPdf(text, sourceFileName, out)
                                            }
                                        }
                                        val outName = mainVm.reservePaperlyName("pdf").fullFileName
                                        ConversionOutputResult(
                                            file = out,
                                            suggestedName = outName,
                                            mimeType = "application/pdf",
                                            docType = DocType.PDF
                                        )
                                    }
                                }
                            }.onSuccess { res ->
                                isConverting = false
                                progressValue = 1f
                                outputResult = res
                                mainVm.requestSaveAs(res.file, res.suggestedName, res.mimeType)
                            }.onFailure { err ->
                                isConverting = false
                                if (err !is CancellationException) {
                                    errorMessage = err.message ?: "Conversion failed."
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("conversion_preview_convert_button")
                ) {
                    Text(ctaLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

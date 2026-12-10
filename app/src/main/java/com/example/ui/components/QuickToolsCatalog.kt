package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

@Immutable
data class QuickToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

object QuickToolsCatalog {

    val viewerTools = listOf(
        QuickToolItem("OPEN_WORD", "Word Viewer", "Read & edit DOCX", Icons.Default.Description),
        QuickToolItem("OPEN_EXCEL", "Excel Editor", "View & edit XLSX/CSV", Icons.Default.TableChart),
        QuickToolItem("NEW_SHEET", "New Sheet", "Blank XLSX workbook", Icons.Default.AddCircleOutline),
        QuickToolItem("OPEN_PPT", "PPT Editor", "View & edit PPTX/PPT", Icons.Default.Slideshow),
        QuickToolItem("NEW_PPT", "PPT Creator", "Blank & starter templates", Icons.Default.AddCircleOutline),
        QuickToolItem("PPT_TEMPLATES", "PPT Templates", "Designer slide decks", Icons.Default.GridView)
    )

    val converterTools = listOf(
        QuickToolItem("CONVERT_PDF_XLSX", "PDF to Excel", "Extract tables (.xlsx)", Icons.Default.TableChart),
        QuickToolItem("CONVERT_XLSX_PDF", "Excel to PDF", "Sheets to PDF", Icons.Default.PictureAsPdf),
        QuickToolItem("CONVERT_PDF_DOCX", "PDF to Word", "PDF to editable DOCX", Icons.Default.Description),
        QuickToolItem("CONVERT_DOCX_PDF", "Word to PDF", "DOCX to clean PDF", Icons.Default.PictureAsPdf),
        QuickToolItem("IMAGES_TO_PDF", "Images to PDF", "Photos & scans", Icons.Default.Image),
        QuickToolItem("PAGE_COMPOSER", "Page Composer", "Collage & layout to A4", Icons.Default.GridView),
        QuickToolItem("CONVERT", "All Converters", "More formats", Icons.Default.SwapHoriz)
    )

    val pdfTools = listOf(
        QuickToolItem("UNLOCK_PDF", "Unlock PDF", "Remove PDF password", Icons.Default.LockOpen),
        QuickToolItem("PROTECT_PDF", "Protect PDF", "Encrypt with AES-256", Icons.Default.Lock),
        QuickToolItem("MERGE", "Merge", "Combine PDFs", Icons.Default.CallMerge),
        QuickToolItem("SPLIT", "Split", "Extract or divide", Icons.Default.CallSplit),
        QuickToolItem("COMPRESS", "Compress", "Shrink PDF/Image", Icons.Default.Compress),
        QuickToolItem("OCR", "OCR", "Scan text", Icons.Default.DocumentScanner),
        QuickToolItem("SIGN", "Sign", "Draw or stamp", Icons.Default.Draw),
        QuickToolItem("BATCH", "Batch", "Multi-file queue", Icons.Default.PlaylistPlay),
        QuickToolItem("DIFF", "Compare", "Diff two texts", Icons.AutoMirrored.Filled.CompareArrows)
    )

    val allTools: List<QuickToolItem> = viewerTools + converterTools + pdfTools

    private val byId: Map<String, QuickToolItem> = allTools.associateBy { it.id }

    fun findById(id: String): QuickToolItem? = byId[id]
}

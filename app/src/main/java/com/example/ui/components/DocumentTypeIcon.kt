package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DocType

private data class DocIconStyle(
    val accent: Color,
    val foldColor: Color,
    val sheetBg: Color,
    val badgeText: String
)

@Composable
fun DocumentTypeIcon(
    docType: DocType,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    fileName: String = ""
) {
    val style = when (docType) {
        DocType.PDF -> DocIconStyle(
            accent = Color(0xFFD93829),
            foldColor = Color(0xFFB3261E),
            sheetBg = if (isDark) Color(0xFF33201E) else Color(0xFFFFF1F0),
            badgeText = "PDF"
        )
        DocType.DOCX -> DocIconStyle(
            accent = Color(0xFF1F6FEB),
            foldColor = Color(0xFF1554B8),
            sheetBg = if (isDark) Color(0xFF1D2838) else Color(0xFFEDF4FF),
            badgeText = "DOCX"
        )
        DocType.XLSX -> DocIconStyle(
            accent = Color(0xFF1E8E4E),
            foldColor = Color(0xFF146838),
            sheetBg = if (isDark) Color(0xFF1A2E23) else Color(0xFFEAF8F0),
            badgeText = "XLSX"
        )
        DocType.CSV -> DocIconStyle(
            accent = Color(0xFF2B8A57),
            foldColor = Color(0xFF1C663F),
            sheetBg = if (isDark) Color(0xFF1B2B22) else Color(0xFFECF7F1),
            badgeText = "CSV"
        )
        DocType.PPTX -> DocIconStyle(
            accent = Color(0xFFD6561E),
            foldColor = Color(0xFFA83E10),
            sheetBg = if (isDark) Color(0xFF34231A) else Color(0xFFFFF2EB),
            badgeText = if (fileName.endsWith(".ppt", ignoreCase = true)) "PPT" else "PPTX"
        )
        DocType.TXT -> DocIconStyle(
            accent = Color(0xFF5A6877),
            foldColor = Color(0xFF424E5B),
            sheetBg = if (isDark) Color(0xFF262A2F) else Color(0xFFF1F4F8),
            badgeText = "TXT"
        )
        DocType.MD -> DocIconStyle(
            accent = Color(0xFF6B53B3),
            foldColor = Color(0xFF4E3A8B),
            sheetBg = if (isDark) Color(0xFF282238) else Color(0xFFF3EFFC),
            badgeText = "MD"
        )
        DocType.JSON -> DocIconStyle(
            accent = Color(0xFF0E8A8A),
            foldColor = Color(0xFF096666),
            sheetBg = if (isDark) Color(0xFF1A2F30) else Color(0xFFE9F8F8),
            badgeText = "JSON"
        )
        DocType.HTML -> DocIconStyle(
            accent = Color(0xFF9C42B8),
            foldColor = Color(0xFF772D8F),
            sheetBg = if (isDark) Color(0xFF302036) else Color(0xFFF8EEFC),
            badgeText = "HTML"
        )
        DocType.IMAGE -> DocIconStyle(
            accent = Color(0xFFC23B75),
            foldColor = Color(0xFF962857),
            sheetBg = if (isDark) Color(0xFF341E29) else Color(0xFFFCEEF4),
            badgeText = "IMG"
        )
        DocType.UNSUPPORTED -> DocIconStyle(
            accent = Color(0xFF75706B),
            foldColor = Color(0xFF57524E),
            sheetBg = if (isDark) Color(0xFF282624) else Color(0xFFF2F0EE),
            badgeText = "FILE"
        )
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val padX = w * 0.11f
            val padY = h * 0.06f
            val left = padX
            val right = w - padX
            val top = padY
            val bottom = h - padY
            val fold = (right - left) * 0.28f
            val corner = w * 0.09f

            // Folded-corner document silhouette
            val docPath = Path().apply {
                moveTo(left + corner, top)
                lineTo(right - fold, top)
                lineTo(right, top + fold)
                lineTo(right, bottom - corner)
                quadraticTo(right, bottom, right - corner, bottom)
                lineTo(left + corner, bottom)
                quadraticTo(left, bottom, left, bottom - corner)
                lineTo(left, top + corner)
                quadraticTo(left, top, left + corner, top)
                close()
            }
            drawPath(docPath, color = style.sheetBg)
            drawPath(
                docPath,
                color = style.accent.copy(alpha = 0.55f),
                style = Stroke(width = w * 0.038f)
            )

            // Dog-ear folded corner triangle
            val foldPath = Path().apply {
                moveTo(right - fold, top)
                lineTo(right - fold, top + fold)
                lineTo(right, top + fold)
                close()
            }
            drawPath(foldPath, color = style.foldColor.copy(alpha = 0.35f))

            // Type-specific motif inside upper half of the document page
            val motifLeft = left + (right - left) * 0.18f
            val motifRight = right - fold * 0.65f
            val motifTop = top + (bottom - top) * 0.20f
            val motifWidth = motifRight - motifLeft
            val lineStroke = (w * 0.045f).coerceAtLeast(1.4f)

            when (docType) {
                DocType.XLSX, DocType.CSV -> {
                    // Spreadsheet 3x2 grid icon
                    val gridW = motifWidth * 0.9f
                    val gridH = (bottom - top) * 0.25f
                    drawRoundRect(
                        color = style.accent.copy(alpha = 0.22f),
                        topLeft = Offset(motifLeft, motifTop),
                        size = Size(gridW, gridH),
                        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                    )
                    drawLine(
                        color = style.accent,
                        start = Offset(motifLeft + gridW * 0.48f, motifTop),
                        end = Offset(motifLeft + gridW * 0.48f, motifTop + gridH),
                        strokeWidth = lineStroke * 0.8f
                    )
                    drawLine(
                        color = style.accent,
                        start = Offset(motifLeft, motifTop + gridH * 0.5f),
                        end = Offset(motifLeft + gridW, motifTop + gridH * 0.5f),
                        strokeWidth = lineStroke * 0.8f
                    )
                }
                DocType.PPTX -> {
                    // Slide screen + bar chart motif
                    val slideW = motifWidth * 0.9f
                    val slideH = (bottom - top) * 0.25f
                    drawRoundRect(
                        color = style.accent.copy(alpha = 0.20f),
                        topLeft = Offset(motifLeft, motifTop),
                        size = Size(slideW, slideH),
                        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                    )
                    val barY = motifTop + slideH * 0.82f
                    drawLine(
                        color = style.accent,
                        start = Offset(motifLeft + slideW * 0.25f, barY),
                        end = Offset(motifLeft + slideW * 0.25f, motifTop + slideH * 0.42f),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = style.accent,
                        start = Offset(motifLeft + slideW * 0.5f, barY),
                        end = Offset(motifLeft + slideW * 0.5f, motifTop + slideH * 0.24f),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = style.accent,
                        start = Offset(motifLeft + slideW * 0.75f, barY),
                        end = Offset(motifLeft + slideW * 0.75f, motifTop + slideH * 0.52f),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                }
                DocType.PDF -> {
                    // Curved vector ribbon loop suggestive of PDF mark
                    val cy = motifTop + (bottom - top) * 0.13f
                    val ribbon = Path().apply {
                        moveTo(motifLeft + motifWidth * 0.1f, cy + h * 0.06f)
                        cubicTo(
                            motifLeft + motifWidth * 0.38f, cy - h * 0.11f,
                            motifLeft + motifWidth * 0.52f, cy + h * 0.08f,
                            motifLeft + motifWidth * 0.84f, cy - h * 0.02f
                        )
                    }
                    drawPath(
                        path = ribbon,
                        color = style.accent,
                        style = Stroke(width = lineStroke * 1.15f, cap = StrokeCap.Round)
                    )
                }
                DocType.IMAGE -> {
                    // Mountain peaks & sun inside frame
                    val frameW = motifWidth * 0.88f
                    val frameH = (bottom - top) * 0.25f
                    drawCircle(
                        color = style.accent,
                        radius = w * 0.045f,
                        center = Offset(motifLeft + frameW * 0.72f, motifTop + frameH * 0.30f)
                    )
                    val peaks = Path().apply {
                        moveTo(motifLeft + frameW * 0.08f, motifTop + frameH * 0.90f)
                        lineTo(motifLeft + frameW * 0.38f, motifTop + frameH * 0.32f)
                        lineTo(motifLeft + frameW * 0.62f, motifTop + frameH * 0.70f)
                        lineTo(motifLeft + frameW * 0.76f, motifTop + frameH * 0.52f)
                        lineTo(motifLeft + frameW * 0.92f, motifTop + frameH * 0.90f)
                        close()
                    }
                    drawPath(peaks, color = style.accent.copy(alpha = 0.75f))
                }
                else -> {
                    // Document text lines for DOCX, TXT, MD, JSON, HTML
                    val y1 = motifTop + h * 0.03f
                    val y2 = y1 + h * 0.10f
                    val y3 = y2 + h * 0.10f
                    drawLine(
                        color = style.accent.copy(alpha = 0.85f),
                        start = Offset(motifLeft, y1),
                        end = Offset(motifLeft + motifWidth * 0.65f, y1),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = style.accent.copy(alpha = 0.60f),
                        start = Offset(motifLeft, y2),
                        end = Offset(motifLeft + motifWidth * 0.92f, y2),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = style.accent.copy(alpha = 0.60f),
                        start = Offset(motifLeft, y3),
                        end = Offset(motifLeft + motifWidth * 0.78f, y3),
                        strokeWidth = lineStroke,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Bottom colored ribbon pill for file extension label
            val pillTop = bottom - (bottom - top) * 0.36f
            val pillLeft = left - w * 0.04f
            val pillRight = right + w * 0.04f
            val pillHeight = (bottom - top) * 0.28f
            drawRoundRect(
                color = style.accent,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillRight - pillLeft, pillHeight),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
            )
        }

        // Crisp extension label inside the bottom ribbon pill
        Text(
            text = style.badgeText,
            color = Color.White,
            fontSize = if (style.badgeText.length >= 4) 8.sp else 9.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
        )
    }
}

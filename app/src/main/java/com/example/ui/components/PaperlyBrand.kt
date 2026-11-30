package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.FrauncesFontFamily

@Composable
fun PaperlyLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Paperly logo" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.24f

        // Burnt orange rounded square
        drawRoundRect(
            color = BurntOrange,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )

        // White page silhouette with folded top-right corner
        val pLeft = w * 0.24f
        val pTop = h * 0.18f
        val pRight = w * 0.72f
        val pBottom = h * 0.82f
        val fold = w * 0.16f

        val pagePath = Path().apply {
            moveTo(pLeft, pTop)
            lineTo(pRight - fold, pTop)
            lineTo(pRight, pTop + fold)
            lineTo(pRight, pBottom)
            lineTo(pLeft, pBottom)
            close()
        }
        drawPath(pagePath, color = Color.White)

        // Folded corner triangle
        val foldPath = Path().apply {
            moveTo(pRight - fold, pTop)
            lineTo(pRight - fold, pTop + fold)
            lineTo(pRight, pTop + fold)
            close()
        }
        drawPath(foldPath, color = Color(0xFFFADCD0))

        // Subtle lines on page
        val lineColor = Color(0xFFEBD9CD)
        drawLine(
            color = lineColor,
            start = Offset(pLeft + w * 0.08f, pTop + h * 0.28f),
            end = Offset(pRight - w * 0.08f, pTop + h * 0.28f),
            strokeWidth = w * 0.045f
        )
        drawLine(
            color = lineColor,
            start = Offset(pLeft + w * 0.08f, pTop + h * 0.41f),
            end = Offset(pRight - w * 0.14f, pTop + h * 0.41f),
            strokeWidth = w * 0.045f
        )

        // Small 4-point sparkle beside top-right
        val sx = w * 0.80f
        val sy = h * 0.23f
        val sr = w * 0.11f
        val inner = sr * 0.28f
        val sparkle = Path().apply {
            moveTo(sx, sy - sr)
            lineTo(sx + inner, sy - inner)
            lineTo(sx + sr, sy)
            lineTo(sx + inner, sy + inner)
            lineTo(sx, sy + sr)
            lineTo(sx - inner, sy + inner)
            lineTo(sx - sr, sy)
            lineTo(sx - inner, sy - inner)
            close()
        }
        drawPath(sparkle, color = Color.White)
    }
}

@Composable
fun PaperlyWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 24.sp
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Stylized folded-corner "P"
        Box(contentAlignment = Alignment.Center) {
            val boxSize = (fontSize.value * 1.15f).dp
            Canvas(modifier = Modifier.size(boxSize)) {
                val w = size.width
                val h = size.height
                val fold = w * 0.28f
                val bg = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w - fold, 0f)
                    lineTo(w, fold)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(bg, color = BurntOrange)
                val corner = Path().apply {
                    moveTo(w - fold, 0f)
                    lineTo(w - fold, fold)
                    lineTo(w, fold)
                    close()
                }
                drawPath(corner, color = Color(0xFFFADCD0))
            }
            Text(
                text = "P",
                fontFamily = FrauncesFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                color = Color.White,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        Text(
            text = "aperly",
            fontFamily = FrauncesFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

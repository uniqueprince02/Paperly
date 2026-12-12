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

        // Rounded white page silhouette with folded top-right corner
        val pLeft = w * 0.255f
        val pTop = h * 0.185f
        val pRight = w * 0.745f
        val pBottom = h * 0.835f
        val pageW = pRight - pLeft
        val pageH = pBottom - pTop
        val fold = pageW * 0.36f
        val pageCorner = pageW * 0.14f
        val foldCorner = fold * 0.28f

        val pagePath = Path().apply {
            moveTo(pLeft + pageCorner, pTop)
            lineTo(pRight - fold, pTop)
            lineTo(pRight, pTop + fold)
            lineTo(pRight, pBottom - pageCorner)
            quadraticTo(pRight, pBottom, pRight - pageCorner, pBottom)
            lineTo(pLeft + pageCorner, pBottom)
            quadraticTo(pLeft, pBottom, pLeft, pBottom - pageCorner)
            lineTo(pLeft, pTop + pageCorner)
            quadraticTo(pLeft, pTop, pLeft + pageCorner, pTop)
            close()
        }
        drawPath(pagePath, color = Color.White)

        // Light-peach folded corner
        val foldPath = Path().apply {
            moveTo(pRight - fold, pTop)
            lineTo(pRight, pTop + fold)
            lineTo(pRight - fold + foldCorner, pTop + fold)
            quadraticTo(pRight - fold, pTop + fold, pRight - fold, pTop + fold - foldCorner)
            close()
        }
        drawPath(foldPath, color = Color(0xFFFFBC8F))

        // Two light-peach horizontal rectangles matching the app icon
        val rectColor = Color(0xFFFEDAC2)
        val barLeft = pLeft + pageW * 0.125f
        val barHeight = pageH * 0.068f
        val barCorner = CornerRadius(barHeight * 0.14f, barHeight * 0.14f)
        drawRoundRect(
            color = rectColor,
            topLeft = Offset(barLeft, pTop + pageH * 0.425f),
            size = Size(pageW * 0.725f, barHeight),
            cornerRadius = barCorner
        )
        drawRoundRect(
            color = rectColor,
            topLeft = Offset(barLeft, pTop + pageH * 0.625f),
            size = Size(pageW * 0.615f, barHeight),
            cornerRadius = barCorner
        )

        // Crisp 4-point sparkle beside top-right
        val sx = w * 0.785f
        val sy = h * 0.235f
        val sr = w * 0.105f
        val inner = sr * 0.27f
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

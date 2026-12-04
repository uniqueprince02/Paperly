package com.example.composer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BorderStyle
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.composer.engine.PageComposerEngine
import com.example.composer.export.ComposerExportResult
import com.example.composer.export.PageComposerExportEngine
import com.example.composer.model.AutoStackLayout
import com.example.composer.model.ComposerFitMode
import com.example.composer.model.ComposerImageObject
import com.example.composer.model.ComposerLayerType
import com.example.composer.model.ComposerStroke
import com.example.composer.model.ComposerStrokeStyle
import com.example.composer.model.ComposerTextAlign
import com.example.composer.model.ComposerTextBorderStyle
import com.example.composer.model.ComposerTextData
import com.example.composer.model.ComposerTextFont
import com.example.composer.model.PageComposerConstants
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import kotlin.math.roundToInt

private val STROKE_PRESET_COLORS = listOf(
    0xFFC4501BL, // Paperly Burnt Orange
    0xFF1F1A17L, // Ink Charcoal
    0xFFFFFFFFL, // Pure White
    0xFFBA2D2DL, // Crimson
    0xFF2E7D52L, // Forest Sage
    0xFF1D4ED8L, // Cobalt
    0xFFD97706L, // Amber
    0xFF7E22CEL  // Indigo Plum
)

private val SHADOW_PRESET_COLORS = listOf(
    0x55000000L,
    0x88000000L,
    0x55C4501BL,
    0x551E3A8AL
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SizePositionSheet(
    obj: ComposerImageObject,
    lockAspectRatio: Boolean,
    allowOverflow: Boolean,
    onToggleLockAspect: () -> Unit,
    onToggleAllowOverflow: () -> Unit,
    onApplyNumeric: (Float, Float, Float, Float) -> Unit,
    onFitTarget: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var xStr by remember(obj.id, obj.xMm) { mutableStateOf(String.format("%.1f", obj.xMm)) }
    var yStr by remember(obj.id, obj.yMm) { mutableStateOf(String.format("%.1f", obj.yMm)) }
    var wStr by remember(obj.id, obj.widthMm) { mutableStateOf(String.format("%.1f", obj.widthMm)) }
    var hStr by remember(obj.id, obj.heightMm) { mutableStateOf(String.format("%.1f", obj.heightMm)) }
    val dpi = remember(obj) { PageComposerEngine.computeEffectiveDpi(obj) }
    val aspect = (obj.widthMm / obj.heightMm.coerceAtLeast(1f)).coerceIn(0.1f, 10f)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Size & Position (mm)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (dpi < 150) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (dpi < 150) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                        }
                        Text(
                            text = if (dpi < 150) "Low Res ($dpi DPI)" else "$dpi DPI",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (dpi < 150) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = xStr,
                    onValueChange = { xStr = it },
                    label = { Text("X (mm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = yStr,
                    onValueChange = { yStr = it },
                    label = { Text("Y (mm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = wStr,
                    onValueChange = { input ->
                        wStr = input
                        if (lockAspectRatio) {
                            input.toFloatOrNull()?.let { w ->
                                hStr = String.format("%.1f", w / aspect)
                            }
                        }
                    },
                    label = { Text("Width (mm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = hStr,
                    onValueChange = { input ->
                        hStr = input
                        if (lockAspectRatio) {
                            input.toFloatOrNull()?.let { h ->
                                wStr = String.format("%.1f", h * aspect)
                            }
                        }
                    },
                    label = { Text("Height (mm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = lockAspectRatio, onCheckedChange = { onToggleLockAspect() })
                    Text("Lock aspect ratio", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = allowOverflow, onCheckedChange = { onToggleAllowOverflow() })
                    Text("Overflow", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Text("Quick Fit Shortcuts", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onFitTarget("FIT_WIDTH"); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Fit width", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onFitTarget("FIT_PAGE"); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Fit page", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onFitTarget("ORIGINAL_SIZE"); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Original", maxLines = 1)
                }
            }

            Button(
                onClick = {
                    val nx = xStr.toFloatOrNull() ?: obj.xMm
                    val ny = yStr.toFloatOrNull() ?: obj.yMm
                    val nw = wStr.toFloatOrNull() ?: obj.widthMm
                    val nh = hStr.toFloatOrNull() ?: obj.heightMm
                    onApplyNumeric(nx, ny, nw, nh)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Text("Apply Dimensions")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotateFlipSheet(
    currentDegrees: Float,
    flipH: Boolean,
    flipV: Boolean,
    onRotateDelta90: (Float) -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onSetExactDegrees: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var sliderDeg by remember(currentDegrees) { mutableFloatStateOf(currentDegrees) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Rotate & Flip", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = {
                    sliderDeg = 0f
                    onSetExactDegrees(0f)
                }) {
                    Text("Reset 0°")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onRotateDelta90(-90f) },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("90° L")
                }
                OutlinedButton(
                    onClick = { onRotateDelta90(90f) },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("90° R")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = flipH,
                    onClick = onFlipHorizontal,
                    leadingIcon = { Icon(Icons.Default.Flip, contentDescription = null) },
                    label = { Text("Flip Horizontal") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = flipV,
                    onClick = onFlipVertical,
                    leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                    label = { Text("Flip Vertical") },
                    modifier = Modifier.weight(1f)
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Fine Angle (-180° to 180°)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "${sliderDeg.roundToInt()}°",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = BurntOrange
                    )
                }
                Slider(
                    value = sliderDeg,
                    onValueChange = { sliderDeg = it },
                    onValueChangeFinished = { onSetExactDegrees(sliderDeg) },
                    valueRange = -180f..180f
                )
            }

            Button(
                onClick = {
                    onSetExactDegrees(sliderDeg)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
            ) {
                Text("Done")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrokeStyleSheet(
    initialStroke: ComposerStroke,
    previewBitmap: Bitmap?,
    recentColors: List<Long>,
    onApplySelected: (ComposerStroke) -> Unit,
    onApplyAll: (ComposerStroke) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialStroke) { mutableStateOf(initialStroke) }
    var hexInput by remember(initialStroke.colorArgb) {
        mutableStateOf(String.format("#%06X", (initialStroke.colorArgb and 0x00FFFFFFL)))
    }
    var eyedropperOpen by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Border Stroke & Shadow", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Live & 300 DPI export synchronized", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = draft.enabled,
                    onCheckedChange = { draft = draft.copy(enabled = it) }
                )
            }

            // Color swatches & Eyedropper & Hex
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stroke Color", style = MaterialTheme.typography.labelLarge)
                if (previewBitmap != null) {
                    FilterChip(
                        selected = eyedropperOpen,
                        onClick = { eyedropperOpen = !eyedropperOpen },
                        leadingIcon = { Icon(Icons.Default.Colorize, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (eyedropperOpen) "Tap image below" else "Pick from image") }
                    )
                }
            }

            if (eyedropperOpen && previewBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, BurntOrange, RoundedCornerShape(14.dp))
                        .pointerInput(previewBitmap) {
                            detectTapGestures { offset ->
                                val px = ((offset.x / size.width) * previewBitmap.width)
                                    .roundToInt()
                                    .coerceIn(0, previewBitmap.width - 1)
                                val py = ((offset.y / size.height) * previewBitmap.height)
                                    .roundToInt()
                                    .coerceIn(0, previewBitmap.height - 1)
                                val argbInt = previewBitmap.getPixel(px, py)
                                val opaqueArgb = (0xFF000000L or (argbInt.toLong() and 0x00FFFFFFL))
                                draft = draft.copy(enabled = true, colorArgb = opaqueArgb)
                                hexInput = String.format("#%06X", opaqueArgb and 0x00FFFFFFL)
                            }
                        }
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Tap pixel to sample stroke color",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allSwatches = (STROKE_PRESET_COLORS + recentColors).distinct()
                allSwatches.forEach { argb ->
                    val selected = (draft.colorArgb and 0x00FFFFFFL) == (argb and 0x00FFFFFFL)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) BurntOrange else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable {
                                draft = draft.copy(enabled = true, colorArgb = argb)
                                hexInput = String.format("#%06X", argb and 0x00FFFFFFL)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            val checkTint = if ((argb and 0x00FFFFFFL) == 0x00FFFFFFL) Color.Black else Color.White
                            Icon(Icons.Default.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val clean = raw.uppercase().take(7)
                    hexInput = clean
                    val hexDigits = clean.removePrefix("#")
                    if (hexDigits.length == 6) {
                        hexDigits.toLongOrNull(16)?.let { rgb ->
                            draft = draft.copy(enabled = true, colorArgb = 0xFF000000L or rgb)
                        }
                    }
                },
                label = { Text("Hex Color (#RRGGBB)") },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(draft.colorArgb))
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Width 0..20 pt
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Stroke Width", style = MaterialTheme.typography.labelLarge)
                    Text("${String.format("%.1f", draft.widthPt)} pt", fontWeight = FontWeight.SemiBold, color = BurntOrange)
                }
                Slider(
                    value = draft.widthPt,
                    onValueChange = { draft = draft.copy(enabled = it > 0.05f, widthPt = it) },
                    valueRange = 0f..20f
                )
            }

            // Style
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ComposerStrokeStyle.entries.forEach { st ->
                    FilterChip(
                        selected = draft.style == st,
                        onClick = { draft = draft.copy(enabled = true, style = st) },
                        label = { Text(st.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Corner radius & Opacity
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Corner Radius", style = MaterialTheme.typography.labelLarge)
                    Text("${String.format("%.1f", draft.cornerRadiusMm)} mm", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = draft.cornerRadiusMm,
                    onValueChange = { draft = draft.copy(cornerRadiusMm = it) },
                    valueRange = 0f..25f
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Stroke Opacity", style = MaterialTheme.typography.labelLarge)
                    Text("${(draft.opacity * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = draft.opacity,
                    onValueChange = { draft = draft.copy(opacity = it) },
                    valueRange = 0.1f..1f
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Drop Shadow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = draft.shadowEnabled,
                    onCheckedChange = { draft = draft.copy(shadowEnabled = it) }
                )
            }

            if (draft.shadowEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Shadow Blur", style = MaterialTheme.typography.labelMedium)
                        Text("${draft.shadowBlurPt.roundToInt()} pt")
                    }
                    Slider(
                        value = draft.shadowBlurPt,
                        onValueChange = { draft = draft.copy(shadowBlurPt = it) },
                        valueRange = 2f..24f
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Offset X / Y", style = MaterialTheme.typography.labelMedium)
                        Text("${draft.shadowOffsetXPt.roundToInt()} / ${draft.shadowOffsetYPt.roundToInt()} pt")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Slider(
                            value = draft.shadowOffsetXPt,
                            onValueChange = { draft = draft.copy(shadowOffsetXPt = it) },
                            valueRange = -12f..12f,
                            modifier = Modifier.weight(1f)
                        )
                        Slider(
                            value = draft.shadowOffsetYPt,
                            onValueChange = { draft = draft.copy(shadowOffsetYPt = it) },
                            valueRange = -12f..12f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Shadow tint:", style = MaterialTheme.typography.labelMedium)
                        SHADOW_PRESET_COLORS.forEach { sColor ->
                            val selected = draft.shadowColorArgb == sColor
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(sColor))
                                    .border(
                                        if (selected) 2.5.dp else 1.dp,
                                        if (selected) BurntOrange else MaterialTheme.colorScheme.outline,
                                        CircleShape
                                    )
                                    .clickable { draft = draft.copy(shadowColorArgb = sColor) }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        onApplyAll(draft)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Text("Apply to all")
                }
                Button(
                    onClick = {
                        onApplySelected(draft)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Text("Apply")
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplaceSourceSheet(
    currentFitMode: ComposerFitMode,
    onPickGallery: (ComposerFitMode) -> Unit,
    onOpenCameraScanner: (ComposerFitMode) -> Unit,
    onDismiss: () -> Unit
) {
    var fitMode by remember(currentFitMode) { mutableStateOf(currentFitMode) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Replace Image Source", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Preserves exact position, size, rotation, crop, and border style.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ComposerFitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = fitMode == mode,
                        onClick = { fitMode = mode },
                        label = { Text("${mode.label} frame") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    onPickGallery(fitMode)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Choose from Gallery")
            }

            OutlinedButton(
                onClick = {
                    onOpenCameraScanner(fitMode)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Capture with Camera")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersPanelSheet(
    objects: List<ComposerImageObject>,
    selectedIds: Set<String>,
    bitmaps: Map<String, Bitmap>,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onSelect: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveOrder: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    // Top-most layer first
    val orderedTopFirst = remember(objects) { objects.sortedByDescending { it.zIndex } }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Layers (${orderedTopFirst.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            if (orderedTopFirst.isEmpty()) {
                Text("No images on this page yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(orderedTopFirst, key = { _, item -> item.id }) { idx, item ->
                        val isSelected = item.id in selectedIds
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    cornerRadius = 14.dp,
                                    tintColor = if (isSelected) BurntOrange.copy(alpha = 0.14f) else null
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.dp,
                                    color = if (isSelected) BurntOrange else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelect(item.id) }
                                .padding(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val thumb = bitmaps[item.sourcePath]
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (item.layerType == ComposerLayerType.TEXT) {
                                                item.textData?.backgroundColorArgb?.let { Color(it) }
                                                    ?: MaterialTheme.colorScheme.surfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        )
                                        .then(
                                            if (item.layerType == ComposerLayerType.TEXT &&
                                                item.textData != null &&
                                                item.textData.borderStyle != ComposerTextBorderStyle.NONE
                                            ) {
                                                Modifier.border(
                                                    1.5.dp,
                                                    Color(item.textData.borderColorArgb),
                                                    RoundedCornerShape(8.dp)
                                                )
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.layerType == ComposerLayerType.TEXT) {
                                        Text(
                                            text = "T",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = composeFontForTextFont(item.textData?.font ?: ComposerTextFont.PLUS_JAKARTA),
                                            color = Color(item.textData?.textColorArgb ?: 0xFF1F1A17L)
                                        )
                                    } else if (thumb != null) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = item.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.Image, contentDescription = null)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${item.widthMm.roundToInt()}×${item.heightMm.roundToInt()} mm",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onToggleVisibility(item.id) }) {
                                    Icon(
                                        if (item.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Toggle layer visibility"
                                    )
                                }
                                IconButton(onClick = { onToggleLock(item.id) }) {
                                    Icon(
                                        if (item.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = "Toggle layer lock",
                                        tint = if (item.isLocked) BurntOrange else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onMoveOrder(item.id, true) }, enabled = idx > 0) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Bring forward")
                                }
                                IconButton(onClick = { onMoveOrder(item.id, false) }, enabled = idx < orderedTopFirst.lastIndex) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Send backward")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoStackSheet(
    landscape: Boolean,
    marginMm: Float,
    hasMultiplePagesOrClipboard: Boolean,
    onToggleLandscape: () -> Unit,
    onSelectMargin: (Float) -> Unit,
    onApplyLayout: (AutoStackLayout) -> Unit,
    onPasteClipboard: () -> Unit,
    onDuplicateToAllPages: () -> Unit,
    canDuplicateToAll: Boolean,
    canPaste: Boolean,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("A4 Auto-Stack Layouts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !landscape,
                    onClick = { if (landscape) onToggleLandscape() },
                    label = { Text("A4 Portrait") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = landscape,
                    onClick = { if (!landscape) onToggleLandscape() },
                    label = { Text("A4 Landscape") },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf(0f, 6f, 10f, 15f).forEach { m ->
                    FilterChip(
                        selected = marginMm == m,
                        onClick = { onSelectMargin(m) },
                        label = { Text(if (m == 0f) "Full Bleed (0 mm)" else "${m.roundToInt()} mm Margin") }
                    )
                }
            }

            if (canPaste || (hasMultiplePagesOrClipboard && canDuplicateToAll)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (canPaste) {
                        OutlinedButton(
                            onClick = { onPasteClipboard(); onDismiss() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Paste Here")
                        }
                    }
                    if (canDuplicateToAll) {
                        OutlinedButton(
                            onClick = { onDuplicateToAllPages(); onDismiss() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Copy to All Pages")
                        }
                    }
                }
            }

            AutoStackLayout.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { layout ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onApplyLayout(layout)
                                    onDismiss()
                                }
                                .padding(2.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.GridView, contentDescription = null, tint = BurntOrange, modifier = Modifier.size(18.dp))
                                    Text(layout.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                }
                                Text(layout.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerExportSheet(
    pageCount: Int,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    lastExportResult: ComposerExportResult?,
    onExportPdf: () -> Unit,
    onExportImages: (asPng: Boolean) -> Unit,
    onSaveAs: (ComposerExportResult) -> Unit,
    onShare: (ComposerExportResult) -> Unit,
    onOpenPdfInPaperly: (ComposerExportResult) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Export Composition (300 DPI)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "$pageCount A4 page(s) rendered cleanly at 2480×3508 px with your exact borders, shadows, and crops.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Made in Paperly Watermark", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Adds subtle pill badge on bottom-right corner",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = watermarkEnabled,
                        onCheckedChange = onToggleWatermark,
                        modifier = Modifier.testTag("composer_watermark_switch")
                    )
                }
            }

            Button(
                onClick = onExportPdf,
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("composer_export_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Export A4 PDF")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onExportImages(true) },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Text(if (pageCount > 1) "PNG ZIP" else "PNG Image")
                }
                OutlinedButton(
                    onClick = { onExportImages(false) },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Text(if (pageCount > 1) "JPEG ZIP" else "JPEG Image")
                }
            }

            lastExportResult?.let { result ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Ready: ${result.fileName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { onSaveAs(result) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save")
                            }
                            OutlinedButton(onClick = { onShare(result) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                        if (result.mimeType == "application/pdf") {
                            Button(
                                onClick = {
                                    onOpenPdfInPaperly(result)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open in Paperly Viewer")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

enum class ComposerTextEditorSection(val label: String) {
    FONT("Text & Font"),
    COLOR("Colors"),
    BORDER("Border")
}

private val TEXT_EDITOR_INK_COLORS = listOf(
    0xFF1F1A17L, // Ink Charcoal
    0xFFC4501BL, // Paperly Burnt Orange
    0xFFFFFFFFL, // Pure White
    0xFFBA2D2DL, // Crimson
    0xFF2E7D52L, // Forest Sage
    0xFF1D4ED8L, // Cobalt
    0xFFD97706L, // Amber
    0xFF7E22CEL, // Indigo Plum
    0xFF0F766EL, // Deep Teal
    0xFF334155L  // Slate
)

private val TEXT_EDITOR_FILL_COLORS: List<Pair<String, Long?>> = listOf(
    "None" to null,
    "White" to 0xFFFFFFFFL,
    "Cream" to 0xFFFAF6F0L,
    "Warm" to 0xFFFFF1E8L,
    "Sage" to 0xFFECFDF5L,
    "Sky" to 0xFFEFF6FFL,
    "Ink" to 0xFF1F1A17L
)

private fun composeFontForTextFont(font: ComposerTextFont): FontFamily {
    return when (font) {
        ComposerTextFont.PLUS_JAKARTA -> PlusJakartaFontFamily
        ComposerTextFont.FRAUNCES -> FrauncesFontFamily
        ComposerTextFont.JETBRAINS_MONO -> JetBrainsMonoFontFamily
        ComposerTextFont.SYSTEM_SANS -> FontFamily.SansSerif
        ComposerTextFont.SYSTEM_SERIF -> FontFamily.Serif
        ComposerTextFont.CURSIVE -> FontFamily.Cursive
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTextSheet(
    isEditing: Boolean,
    initialData: ComposerTextData,
    initialSection: ComposerTextEditorSection,
    recentColors: List<Long>,
    onConfirm: (ComposerTextData) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember(initialData) { mutableStateOf(initialData) }
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var textHexInput by remember(initialData.textColorArgb) {
        mutableStateOf(String.format("#%06X", initialData.textColorArgb and 0x00FFFFFFL))
    }
    var borderHexInput by remember(initialData.borderColorArgb) {
        mutableStateOf(String.format("#%06X", initialData.borderColorArgb and 0x00FFFFFFL))
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isEditing) "Edit Text Box" else "Add Text to Page",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Font, color & border render identically at 300 DPI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }

            // Live 1:1 Canvas Preview Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF6F2EC),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(108.dp)) {
                    val previewWidthMm = 140f
                    val pxPerMm = (size.width - 24f) / previewWidthMm
                    val previewHeightMm = ((size.height - 18f) / pxPerMm).coerceAtLeast(20f)
                    val previewDpi = pxPerMm * PageComposerConstants.MM_PER_INCH
                    val previewObj = ComposerImageObject(
                        xMm = 12f / pxPerMm,
                        yMm = 9f / pxPerMm,
                        widthMm = previewWidthMm,
                        heightMm = previewHeightMm,
                        layerType = ComposerLayerType.TEXT,
                        textData = draft.copy(text = draft.text.ifBlank { "Sample Text" })
                    )
                    drawIntoCanvas { canvas ->
                        PageComposerExportEngine.drawTextObjectToCanvas(
                            canvas = canvas.nativeCanvas,
                            obj = previewObj,
                            pxPerMm = pxPerMm,
                            dpi = previewDpi,
                            context = context
                        )
                    }
                }
            }

            OutlinedTextField(
                value = draft.text,
                onValueChange = { draft = draft.copy(text = it) },
                label = { Text("Text content") },
                placeholder = { Text("Type heading, note, label or caption...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_text_input")
            )

            // Section Selector Tabs (Text & Font / Colors / Border)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComposerTextEditorSection.entries.forEach { section ->
                    val icon = when (section) {
                        ComposerTextEditorSection.FONT -> Icons.Default.TextFields
                        ComposerTextEditorSection.COLOR -> Icons.Default.FormatColorText
                        ComposerTextEditorSection.BORDER -> Icons.Default.BorderStyle
                    }
                    FilterChip(
                        selected = activeSection == section,
                        onClick = { activeSection = section },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(section.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BurntOrange.copy(alpha = 0.16f),
                            selectedLabelColor = BurntOrange,
                            selectedLeadingIconColor = BurntOrange
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("composer_text_tab_${section.name.lowercase()}")
                    )
                }
            }

            when (activeSection) {
                ComposerTextEditorSection.FONT -> {
                    Text("Font Family", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComposerTextFont.entries.forEach { font ->
                            val selected = draft.font == font
                            FilterChip(
                                selected = selected,
                                onClick = { draft = draft.copy(font = font) },
                                label = {
                                    Text(
                                        text = font.label,
                                        fontFamily = composeFontForTextFont(font),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BurntOrange.copy(alpha = 0.16f),
                                    selectedLabelColor = BurntOrange
                                ),
                                modifier = Modifier.testTag("composer_font_chip_${font.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Font Size", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${draft.fontSizePt.roundToInt()} pt",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = BurntOrange
                        )
                    }
                    Slider(
                        value = draft.fontSizePt,
                        onValueChange = { draft = draft.copy(fontSizePt = it) },
                        valueRange = 10f..72f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = draft.isBold,
                            onClick = { draft = draft.copy(isBold = !draft.isBold) },
                            leadingIcon = { Icon(Icons.Default.FormatBold, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Bold") }
                        )
                        FilterChip(
                            selected = draft.isItalic,
                            onClick = { draft = draft.copy(isItalic = !draft.isItalic) },
                            leadingIcon = { Icon(Icons.Default.FormatItalic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Italic") }
                        )
                        Spacer(Modifier.weight(1f))
                        ComposerTextAlign.entries.forEach { align ->
                            val alignIcon = when (align) {
                                ComposerTextAlign.LEFT -> Icons.AutoMirrored.Filled.FormatAlignLeft
                                ComposerTextAlign.CENTER -> Icons.Default.FormatAlignCenter
                                ComposerTextAlign.RIGHT -> Icons.AutoMirrored.Filled.FormatAlignRight
                            }
                            val selected = draft.align == align
                            IconButton(
                                onClick = { draft = draft.copy(align = align) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(if (selected) BurntOrange.copy(alpha = 0.16f) else Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = alignIcon,
                                    contentDescription = "Align ${align.label}",
                                    tint = if (selected) BurntOrange else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                ComposerTextEditorSection.COLOR -> {
                    Text("Text Color", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val allTextSwatches = (TEXT_EDITOR_INK_COLORS + recentColors).distinct()
                        allTextSwatches.forEach { argb ->
                            val selected = (draft.textColorArgb and 0x00FFFFFFL) == (argb and 0x00FFFFFFL)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) BurntOrange else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        draft = draft.copy(textColorArgb = argb)
                                        textHexInput = String.format("#%06X", argb and 0x00FFFFFFL)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    val checkTint = if ((argb and 0x00FFFFFFL) == 0x00FFFFFFL) Color.Black else Color.White
                                    Icon(Icons.Default.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = textHexInput,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().take(7)
                            textHexInput = clean
                            val digits = clean.removePrefix("#")
                            if (digits.length == 6) {
                                digits.toLongOrNull(16)?.let { rgb ->
                                    draft = draft.copy(textColorArgb = 0xFF000000L or rgb)
                                }
                            }
                        },
                        label = { Text("Text Hex (#RRGGBB)") },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(draft.textColorArgb))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Card Fill Background", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TEXT_EDITOR_FILL_COLORS.forEach { (label, fillArgb) ->
                            val selected = draft.backgroundColorArgb == fillArgb
                            FilterChip(
                                selected = selected,
                                onClick = { draft = draft.copy(backgroundColorArgb = fillArgb) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(fillArgb?.let { Color(it) } ?: Color.Transparent)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                ComposerTextEditorSection.BORDER -> {
                    Text("Border Style", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComposerTextBorderStyle.entries.forEach { style ->
                            FilterChip(
                                selected = draft.borderStyle == style,
                                onClick = { draft = draft.copy(borderStyle = style) },
                                label = { Text(style.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BurntOrange.copy(alpha = 0.16f),
                                    selectedLabelColor = BurntOrange
                                ),
                                modifier = Modifier.testTag("composer_border_style_${style.name.lowercase()}")
                            )
                        }
                    }

                    if (draft.borderStyle != ComposerTextBorderStyle.NONE) {
                        Text("Border Color", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allBorderSwatches = (STROKE_PRESET_COLORS + recentColors).distinct()
                            allBorderSwatches.forEach { argb ->
                                val selected = (draft.borderColorArgb and 0x00FFFFFFL) == (argb and 0x00FFFFFFL)
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) BurntOrange else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            draft = draft.copy(borderColorArgb = argb)
                                            borderHexInput = String.format("#%06X", argb and 0x00FFFFFFL)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        val checkTint = if ((argb and 0x00FFFFFFL) == 0x00FFFFFFL) Color.Black else Color.White
                                        Icon(Icons.Default.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = borderHexInput,
                            onValueChange = { raw ->
                                val clean = raw.uppercase().take(7)
                                borderHexInput = clean
                                val digits = clean.removePrefix("#")
                                if (digits.length == 6) {
                                    digits.toLongOrNull(16)?.let { rgb ->
                                        draft = draft.copy(borderColorArgb = 0xFF000000L or rgb)
                                    }
                                }
                            },
                            label = { Text("Border Hex (#RRGGBB)") },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(draft.borderColorArgb))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Border Thickness", style = MaterialTheme.typography.labelLarge)
                            Text("${String.format("%.1f", draft.borderWidthPt)} pt", fontWeight = FontWeight.SemiBold, color = BurntOrange)
                        }
                        Slider(
                            value = draft.borderWidthPt,
                            onValueChange = { draft = draft.copy(borderWidthPt = it) },
                            valueRange = 0.5f..10f
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Corner Radius", style = MaterialTheme.typography.labelLarge)
                            Text("${String.format("%.1f", draft.cornerRadiusMm)} mm", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Slider(
                            value = draft.cornerRadiusMm,
                            onValueChange = { draft = draft.copy(cornerRadiusMm = it) },
                            valueRange = 0f..18f
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val sanitized = draft.copy(text = draft.text.ifBlank { "Text" })
                    onConfirm(sanitized)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("composer_apply_text_button")
            ) {
                Text(if (isEditing) "Apply Text Changes" else "Add Text to Page")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

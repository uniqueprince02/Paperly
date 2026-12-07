package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.OperationProgress
import com.example.service.FileHelperService
import com.example.service.ImageService
import com.example.ui.responsive.ResponsiveLayoutRules

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceTopBar(
    fileName: String,
    sizeBytes: Long,
    isDirty: Boolean,
    onBack: () -> Unit,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onRenameClick: (() -> Unit)? = null,
    isCasting: Boolean = false,
    onCastClick: (() -> Unit)? = null,
    onExportClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val a11y = rememberGlassAccessibilityPrefs()
    val glassBg = glassBarContainerColor(isDark = isDark, reduceTransparency = a11y.reduceTransparency)
    val hairline = glassBarHairlineColor(isDark = isDark)

    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().background(glassBg)) {
        val compactExport = ResponsiveLayoutRules.isCompactTopActions(maxWidth.value, fontScale)
        Column(modifier = Modifier.fillMaxWidth()) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("workspace_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isDirty) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        Text(
                            text = FileHelperService.formatBytes(sizeBytes) + if (isDirty) " • Unsaved changes" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (onUndo != null) {
                        IconButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("workspace_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                    }
                    if (onRedo != null) {
                        IconButton(
                            onClick = onRedo,
                            enabled = canRedo,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("workspace_redo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }
                    }
                    if (onRenameClick != null) {
                        IconButton(
                            onClick = onRenameClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_rename_button")
                        ) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename file")
                        }
                    }
                    if (onCastClick != null) {
                        IconButton(
                            onClick = onCastClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_cast_button")
                        ) {
                            Icon(
                                imageVector = if (isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                                contentDescription = "Cast to TV",
                                tint = if (isCasting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (compactExport) {
                        FilledTonalIconButton(
                            onClick = onExportClick,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_export_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Export")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onExportClick,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_export_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export", maxLines = 1, softWrap = false)
                        }
                    }
                }
            )
            HorizontalDivider(color = hairline)
        }
    }
}

@Composable
fun ProgressOverlayDialog(
    progress: OperationProgress,
    onCancel: () -> Unit
) {
    Dialog(onDismissRequest = {}) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(progress.title, style = MaterialTheme.typography.headlineSmall)
                if (progress.detail.isNotBlank()) {
                    Text(
                        progress.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                if (progress.progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    CircularProgressIndicator()
                }
                if (progress.isCancellable) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("progress_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun LoadingStateView(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("Unable to load file", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onBack != null) {
                OutlinedButton(onClick = onBack) { Text("Go Back") }
            }
            if (onRetry != null) {
                Button(onClick = onRetry) { Text("Try Again") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    fileName: String,
    onDismiss: () -> Unit,
    onSaveCopyAs: () -> Unit,
    onShare: () -> Unit,
    extraActions: List<Pair<String, () -> Unit>> = emptyList(),
    onOpenPaperlyHome: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val a11y = rememberGlassAccessibilityPrefs()
    val sheetContainer = glassBarContainerColor(isDark = isDark, reduceTransparency = a11y.reduceTransparency)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Save or Export", style = MaterialTheme.typography.headlineSmall)
            Text(
                fileName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            ListItem(
                headlineContent = { Text("Save As...") },
                supportingContent = { Text("Save to Downloads, Drive, or device folder") },
                leadingContent = { Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier
                    .liquidGlassSurface(isDark = isDark, reduceTransparency = a11y.reduceTransparency, cornerRadius = 16.dp, elevation = 2.dp)
                    .clickable { onDismiss(); onSaveCopyAs() }
            )
            ListItem(
                headlineContent = { Text("Share") },
                supportingContent = { Text("Send via Android Share Sheet") },
                leadingContent = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier
                    .liquidGlassSurface(isDark = isDark, reduceTransparency = a11y.reduceTransparency, cornerRadius = 16.dp, elevation = 2.dp)
                    .clickable { onDismiss(); onShare() }
            )
            extraActions.forEach { (label, action) ->
                ListItem(
                    headlineContent = { Text(label) },
                    leadingContent = { Icon(Icons.Default.Save, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier
                        .liquidGlassSurface(isDark = isDark, reduceTransparency = a11y.reduceTransparency, cornerRadius = 16.dp, elevation = 2.dp)
                        .clickable { onDismiss(); action() }
                )
            }
            if (onOpenPaperlyHome != null) {
                ListItem(
                    headlineContent = { Text("Open Paperly Home") },
                    supportingContent = { Text("Browse all documents and tools in Paperly") },
                    leadingContent = { Icon(Icons.Default.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier
                        .liquidGlassSurface(isDark = isDark, reduceTransparency = a11y.reduceTransparency, cornerRadius = 16.dp, elevation = 2.dp)
                        .testTag("export_sheet_open_home")
                        .clickable { onDismiss(); onOpenPaperlyHome() }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareUnsavedChoiceSheet(
    fileName: String,
    onDismiss: () -> Unit,
    onShareOriginal: () -> Unit,
    onShareEdited: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val a11y = rememberGlassAccessibilityPrefs()
    val sheetContainer = glassBarContainerColor(isDark = isDark, reduceTransparency = a11y.reduceTransparency)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Share \"$fileName\"", style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "You have unsaved edits in this document. Choose which version to share with its original filename:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            ListItem(
                headlineContent = { Text("Share original file") },
                supportingContent = { Text("Send untouched original ($fileName)") },
                leadingContent = { Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier
                    .liquidGlassSurface(isDark = isDark, reduceTransparency = a11y.reduceTransparency, cornerRadius = 16.dp, elevation = 2.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("share_choice_original")
                    .clickable { onDismiss(); onShareOriginal() }
            )
            ListItem(
                headlineContent = { Text("Share edited version") },
                supportingContent = { Text("Include your current edits ($fileName)") },
                leadingContent = { Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier
                    .liquidGlassSurface(isDark = isDark, reduceTransparency = a11y.reduceTransparency, cornerRadius = 16.dp, elevation = 2.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("share_choice_edited")
                    .clickable { onDismiss(); onShareEdited() }
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun UnsavedChangesDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text("Unsaved changes") },
        text = { Text("You have in-progress edits in this session. Leave without exporting?") },
        confirmButton = {
            Button(onClick = onDiscard) { Text("Leave") }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) { Text("Stay") }
        }
    )
}

@Composable
fun PdfPasswordDialog(
    errorText: String?,
    onUnlock: (String) -> Unit,
    onCancel: () -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Password-protected PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter the document password to unlock and view it locally.")
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorText.isNullOrBlank()) {
                    Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onUnlock(pwd) }, enabled = pwd.isNotBlank()) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

@Composable
fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onConfirmBitmap: (Bitmap) -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasWidth by remember { mutableIntStateOf(600) }
    var canvasHeight by remember { mutableIntStateOf(260) }
    var typedName by remember { mutableStateOf("") }
    val context = LocalContext.current

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val tmp = FileHelperService(context).workspaceDir().resolve("sig_upload.png")
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    tmp.outputStream().use { out -> inp.copyTo(out) }
                }
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                android.graphics.BitmapFactory.decodeFile(tmp.absolutePath, opts)
            }.getOrNull()?.let { bmp ->
                onConfirmBitmap(bmp)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Create Signature", style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                TabRow(selectedTabIndex = tabIndex) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Draw") })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Type") })
                    Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Upload") })
                }

                when (tabIndex) {
                    0 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                canvasWidth = size.width
                                                canvasHeight = size.height
                                                currentStroke = listOf(pos)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                currentStroke = currentStroke + change.position
                                            },
                                            onDragEnd = {
                                                if (currentStroke.isNotEmpty()) {
                                                    strokes.add(currentStroke)
                                                    currentStroke = emptyList()
                                                }
                                            }
                                        )
                                    }
                            ) {
                                val allStrokes = strokes + listOf(currentStroke)
                                for (stroke in allStrokes) {
                                    if (stroke.size >= 2) {
                                        val path = Path().apply {
                                            moveTo(stroke.first().x, stroke.first().y)
                                            stroke.drop(1).forEach { lineTo(it.x, it.y) }
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(0xFF1F1A17),
                                            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(onClick = { strokes.clear(); currentStroke = emptyList() }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Clear")
                            }
                            Button(
                                enabled = strokes.isNotEmpty(),
                                onClick = {
                                    val bmp = Bitmap.createBitmap(
                                        canvasWidth.coerceAtLeast(300),
                                        canvasHeight.coerceAtLeast(150),
                                        Bitmap.Config.ARGB_8888
                                    )
                                    val c = Canvas(bmp)
                                    val p = Paint().apply {
                                        color = android.graphics.Color.parseColor("#1F1A17")
                                        strokeWidth = 7f
                                        style = Paint.Style.STROKE
                                        strokeCap = Paint.Cap.ROUND
                                        strokeJoin = Paint.Join.ROUND
                                        isAntiAlias = true
                                    }
                                    for (s in strokes) {
                                        if (s.size >= 2) {
                                            val ap = AndroidPath()
                                            ap.moveTo(s.first().x, s.first().y)
                                            s.drop(1).forEach { ap.lineTo(it.x, it.y) }
                                            c.drawPath(ap, p)
                                        }
                                    }
                                    onConfirmBitmap(bmp)
                                }
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Insert")
                            }
                        }
                    }
                    1 -> {
                        OutlinedTextField(
                            value = typedName,
                            onValueChange = { typedName = it },
                            label = { Text("Type your signature") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            color = Color.White,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = typedName.ifBlank { "Signature Preview" },
                                    fontSize = 30.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1F1A17)
                                )
                            }
                        }
                        Button(
                            enabled = typedName.isNotBlank(),
                            modifier = Modifier.align(Alignment.End),
                            onClick = {
                                val bmp = Bitmap.createBitmap(560, 160, Bitmap.Config.ARGB_8888)
                                val c = Canvas(bmp)
                                val tp = TextPaint().apply {
                                    color = android.graphics.Color.parseColor("#1F1A17")
                                    textSize = 68f
                                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                                    isAntiAlias = true
                                }
                                c.drawText(typedName, 24f, 106f, tp)
                                onConfirmBitmap(bmp)
                            }
                        ) {
                            Text("Insert Signature")
                        }
                    }
                    2 -> {
                        Text(
                            "Choose a PNG/JPG signature image from your photos.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Choose Signature Image")
                        }
                    }
                }
            }
        }
    }
}

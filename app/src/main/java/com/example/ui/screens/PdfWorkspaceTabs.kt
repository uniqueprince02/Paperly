package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CompressionMode
import com.example.model.DocType
import com.example.model.OcrLanguage
import com.example.model.PdfMetadataInfo
import com.example.service.FileHelperService
import com.example.service.FileNamingEngine
import com.example.service.PdfPermissionConfig
import com.example.service.PdfSecurityEngine
import com.example.ui.components.DocumentPageIndicator
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MessageType
import com.example.ui.components.SecurePasswordOutlinedField
import com.example.ui.components.documentPageKeyShortcuts
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PdfUiState
import com.example.viewmodel.PdfWorkspaceViewModel
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun PdfPermissionRestrictedView(
    actionName: String,
    reason: String,
    onUnlockRestrictions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "$actionName restricted",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onUnlockRestrictions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_remove_restrictions_button")
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Remove restrictions")
                }
            }
        }
    }
}

@Composable
fun PdfPagesTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel
) {
    if (!state.canEdit) {
        PdfPermissionRestrictedView(
            actionName = "Page management",
            reason = "Modifying or reordering pages is restricted by this PDF's owner permissions.",
            onUnlockRestrictions = { pdfVm.openOwnerUnlockDialog() }
        )
        return
    }
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var showGoToDialog by remember { mutableStateOf(false) }

    var showSplitDialog by remember { mutableStateOf(false) }
    var splitEveryN by remember { mutableStateOf("2") }
    var splitRange by remember { mutableStateOf("") }
    var showOverwriteDialog by remember { mutableStateOf(false) }

    val itemBounds = remember { mutableStateMapOf<Int, Rect>() }
    var draggingPos by remember { mutableStateOf<Int?>(null) }
    var dragTranslation by remember { mutableStateOf(Offset.Zero) }

    val mergePdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val info = mainVm.fileHelper.inspectUri(uri)
                    mainVm.fileHelper.copyUriToTempFile(uri, info.name)
                }.onSuccess { otherFile ->
                    pdfVm.mergeAnotherPdf(
                        otherFile = otherFile,
                        onMerged = { merged ->
                            mainVm.updateActiveSessionFile(merged)
                            mainVm.showToast("Merged PDF appended!")
                        },
                        onError = { mainVm.showToast(it) }
                    )
                }.onFailure { err ->
                    mainVm.showToast(err.message ?: "Unable to read PDF to merge.")
                }
            }
        }
    }

    if (showOverwriteDialog) {
        val targetName = session?.fileName ?: state.fileName.ifBlank { "current file" }
        AlertDialog(
            onDismissRequest = { showOverwriteDialog = false },
            title = { Text("Overwrite $targetName?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This will save the reordered/edited pages directly over the original file on device storage.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverwriteDialog = false
                        pdfVm.commitPageChanges(
                            onCommitted = { committedFile ->
                                val srcUri = session?.sourceUri
                                val filePath = if (srcUri?.scheme == "file") srcUri.path else null
                                mainVm.overwriteLocalOrUriFile(
                                    updatedFile = committedFile,
                                    filePath = filePath,
                                    uriString = srcUri?.toString()
                                ) { ok ->
                                    if (ok) {
                                        mainVm.showToast("Overwrote $targetName")
                                    } else {
                                        mainVm.showToast("Read-only source — choose Save Copy instead")
                                        mainVm.requestSaveAs(
                                            committedFile,
                                            mainVm.reservePaperlyName("pdf").fullFileName,
                                            "application/pdf"
                                        )
                                    }
                                }
                            },
                            onError = { mainVm.showToast(it) }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Overwrite")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSplitDialog) {
        AlertDialog(
            onDismissRequest = { showSplitDialog = false },
            title = { Text("Split PDF to ZIP") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Provide a page range (e.g. 1-3, 5) OR split every N pages:")
                    OutlinedTextField(
                        value = splitRange,
                        onValueChange = { splitRange = it },
                        label = { Text("Page range (optional)") },
                        placeholder = { Text("e.g. 1-3, 5") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = splitEveryN,
                        onValueChange = { splitEveryN = it.filter { c -> c.isDigit() } },
                        label = { Text("Or split every N pages") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val src = state.currentFile ?: return@Button
                    showSplitDialog = false
                    mainVm.runTask("Splitting PDF", "Creating ZIP archive...") {
                        val reserved = mainVm.reservePaperlyName("zip")
                        val outZip = mainVm.fileHelper.createTempFile("split_pages", "zip")
                        mainVm.pdfService.splitPdfToZip(
                            src,
                            splitEveryN.toIntOrNull() ?: 1,
                            splitRange.ifBlank { null },
                            outZip,
                            entryBaseName = reserved.baseName
                        )
                        mainVm.requestSaveAs(
                            outZip,
                            reserved.fullFileName,
                            "application/zip"
                        )
                    }
                }) { Text("Split & Save ZIP") }
            },
            dismissButton = {
                TextButton(onClick = { showSplitDialog = false }) { Text("Cancel") }
            }
        )
    }

    val currentGridPageOneBased = (gridState.firstVisibleItemIndex + 1).coerceIn(1, state.pageOrder.size.coerceAtLeast(1))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .documentPageKeyShortcuts(
                currentZeroBased = currentGridPageOneBased - 1,
                totalPages = state.pageOrder.size,
                onSelectPageZeroBased = { targetIdx ->
                    val safeIdx = targetIdx.coerceIn(0, (state.pageOrder.size - 1).coerceAtLeast(0))
                    scope.launch { gridState.animateScrollToItem(safeIdx) }
                },
                onOpenGoToDialog = { showGoToDialog = true }
            )
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { mergePdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("manage_pages_merge_pdf")
                ) {
                    Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Merge PDF")
                }
                OutlinedButton(onClick = { pdfVm.rotateSelectedOrCurrent(90) }) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rotate")
                }
                OutlinedButton(
                    onClick = { pdfVm.deleteSelectedPages() },
                    enabled = state.selectedPages.isNotEmpty()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete (${state.selectedPages.size})")
                }
                OutlinedButton(
                    onClick = {
                        val src = state.currentFile ?: return@OutlinedButton
                        val sel = state.selectedPages.toList()
                        if (sel.isEmpty()) {
                            mainVm.showToast("Select pages first.", com.example.ui.components.MessageType.ERROR)
                            return@OutlinedButton
                        }
                        mainVm.runTask("Extracting Pages", "Building new PDF...") {
                            val out = mainVm.fileHelper.createTempFile("extracted", "pdf")
                            mainVm.pdfService.extractSelectedPages(src, sel, out)
                            mainVm.requestSaveAs(
                                out,
                                mainVm.reservePaperlyName("pdf").fullFileName,
                                "application/pdf"
                            )
                        }
                    },
                    enabled = state.selectedPages.isNotEmpty()
                ) {
                    Text("Extract")
                }
                OutlinedButton(onClick = { showSplitDialog = true }) {
                    Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Split ZIP")
                }
                OutlinedButton(onClick = {
                    pdfVm.commitPageChanges(
                        insertBlankAfter = state.pageOrder.lastOrNull(),
                        onCommitted = { f ->
                            mainVm.updateActiveSessionFile(f)
                        },
                        onError = { mainVm.showToast(it, com.example.ui.components.MessageType.ERROR) }
                    )
                }) {
                    Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("+ Blank")
                }
                Button(onClick = {
                    pdfVm.commitPageChanges(
                        onCommitted = { f ->
                            mainVm.updateActiveSessionFile(f)
                            mainVm.requestSaveAs(
                                f,
                                mainVm.reservePaperlyName("pdf").fullFileName,
                                "application/pdf"
                            )
                        },
                        onError = { mainVm.showToast(it, com.example.ui.components.MessageType.ERROR) }
                    )
                }) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Copy")
                }
                if (session?.sourceUri != null) {
                    OutlinedButton(
                        onClick = { showOverwriteDialog = true },
                        modifier = Modifier.testTag("manage_pages_overwrite_button")
                    ) {
                        Text("Overwrite")
                    }
                }
            }
        }

        Text(
            text = "Hold & drag any page card to reorder, or tap cards to select.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(140.dp),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
            itemsIndexed(state.pageOrder) { pos, origIndex ->
                val isSelected = origIndex in state.selectedPages
                val isDragging = draggingPos == pos
                val rot = state.pageRotations[origIndex] ?: 0
                val bmp by produceState<Bitmap?>(initialValue = null, origIndex, state.currentFile) {
                    value = pdfVm.getOrRenderPage(origIndex, 320, false)
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (isDragging || isSelected) 2.dp else 1.dp,
                        color = if (isDragging || isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .zIndex(if (isDragging) 10f else 0f)
                        .graphicsLayer {
                            if (isDragging) {
                                translationX = dragTranslation.x
                                translationY = dragTranslation.y
                                scaleX = 1.04f
                                scaleY = 1.04f
                            }
                        }
                        .onGloballyPositioned { coords ->
                            itemBounds[pos] = coords.boundsInParent()
                        }
                        .pointerInput(pos, state.pageOrder.size) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    draggingPos = pos
                                    dragTranslation = Offset.Zero
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragTranslation += dragAmount
                                    val cur = draggingPos ?: return@detectDragGesturesAfterLongPress
                                    val curRect = itemBounds[cur] ?: return@detectDragGesturesAfterLongPress
                                    val draggedCenter = curRect.center + dragTranslation
                                    val target = itemBounds.entries.firstOrNull { (idx, r) ->
                                        idx != cur && r.contains(draggedCenter)
                                    }?.key
                                    if (target != null && target in state.pageOrder.indices) {
                                        val targetRect = itemBounds[target]
                                        pdfVm.movePage(cur, target)
                                        draggingPos = target
                                        if (targetRect != null) {
                                            dragTranslation -= (targetRect.center - curRect.center)
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = {
                                    draggingPos = null
                                    dragTranslation = Offset.Zero
                                },
                                onDragCancel = {
                                    draggingPos = null
                                    dragTranslation = Offset.Zero
                                }
                            )
                        }
                        .clickable { pdfVm.toggleSelectPage(origIndex) }
                ) {
                    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(145.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (bmp != null && !bmp!!.isRecycled) {
                                Image(
                                    bitmap = bmp!!.asImageBitmap(),
                                    contentDescription = "Page ${origIndex + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = rot.toFloat() }
                                )
                            }
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { pdfVm.toggleSelectPage(origIndex) },
                                modifier = Modifier.align(Alignment.TopEnd)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Page ${pos + 1} (orig ${origIndex + 1})", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { pdfVm.movePage(pos, pos - 1) },
                                enabled = pos > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move left", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { pdfVm.duplicatePage(origIndex) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate page", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { pdfVm.movePage(pos, pos + 1) },
                                enabled = pos < state.pageOrder.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move right", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

            DocumentPageIndicator(
                currentPageOneBased = currentGridPageOneBased,
                totalPages = state.pageOrder.size,
                isDark = isDark,
                reduceMotion = a11y.reduceMotion,
                reduceTransparency = a11y.reduceTransparency,
                onSelectPageZeroBased = { targetIdx ->
                    val safeIdx = targetIdx.coerceIn(0, (state.pageOrder.size - 1).coerceAtLeast(0))
                    scope.launch { gridState.animateScrollToItem(safeIdx) }
                },
                thumbnailLoader = { idx ->
                    state.pageOrder.getOrNull(idx)?.let { pdfVm.getOrRenderPage(it, 180, false) }
                },
                externalGoToDialogOpen = showGoToDialog,
                onDismissExternalGoToDialog = { showGoToDialog = false }
            )
        }
    }
}

@Composable
fun PdfFormsTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel
) {
    if (!state.canEdit && !state.canAnnotate) {
        PdfPermissionRestrictedView(
            actionName = "Form editing",
            reason = "Editing PDF forms is restricted by this document's owner permissions.",
            onUnlockRestrictions = { pdfVm.openOwnerUnlockDialog() }
        )
        return
    }
    var flatten by remember { mutableStateOf(false) }

    if (state.acroFormFields.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.CheckBox,
            title = "No AcroForm fields detected",
            subtitle = "This PDF doesn't contain interactive form fields. You can still use the Edit tab to add text boxes or signatures anywhere."
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(state.acroFormFields) { _, field ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(field.fullyQualifiedName, style = MaterialTheme.typography.titleSmall)
                        Text(field.fieldType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (field.fieldType == "Checkbox") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = field.isChecked,
                                    onCheckedChange = { checked ->
                                        pdfVm.updateFormField(field.fullyQualifiedName, if (checked) "Yes" else "Off", checked)
                                    }
                                )
                                Text(if (field.isChecked) "Checked" else "Unchecked")
                            }
                        } else {
                            OutlinedTextField(
                                value = field.value,
                                onValueChange = { pdfVm.updateFormField(field.fullyQualifiedName, it, false) },
                                label = { Text("Field value") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = flatten, onCheckedChange = { flatten = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Flatten fields", style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = {
                    pdfVm.saveFormFields(
                        flatten = flatten,
                        onSaved = { f ->
                            mainVm.updateActiveSessionFile(f)
                        },
                        onError = { mainVm.showToast(it, com.example.ui.components.MessageType.ERROR) }
                    )
                }) {
                    Text("Save Form")
                }
            }
        }
    }
}

@Composable
fun PdfTextOcrTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel,
    defaultLanguage: OcrLanguage
) {
    if (!state.canCopy) {
        PdfPermissionRestrictedView(
            actionName = "Text extraction & copying",
            reason = "Copying or extracting text is restricted by this PDF's owner permissions.",
            onUnlockRestrictions = { pdfVm.openOwnerUnlockDialog() }
        )
        return
    }
    val context = LocalContext.current
    var selectedLang by remember { mutableStateOf(defaultLanguage) }
    var searchInText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // OCR Banner if no text layer or user wants OCR
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (!state.hasTextLayer) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (!state.hasTextLayer) "No selectable text layer detected (scanned PDF)"
                    else "On-Device OCR & Text Export",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OcrLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang },
                            label = { Text(lang.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pdfVm.runOcrOnPdf(selectedLang, makeSearchablePdf = false, mainVm = mainVm) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run OCR")
                    }
                    Button(
                        onClick = { pdfVm.runOcrOnPdf(selectedLang, makeSearchablePdf = true, mainVm = mainVm) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Make Searchable")
                    }
                }
            }
        }

        // Actions: Copy, Export TXT, Export MD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val allText = state.extractedPagesText.joinToString("\n\n")
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("PDF Text", allText))
                    mainVm.showToast("Copied extracted text to clipboard")
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy All")
            }
            OutlinedButton(
                onClick = {
                    val f = mainVm.fileHelper.createTempFile("extracted", "txt")
                    f.writeText(state.extractedPagesText.mapIndexed { i, t -> "--- Page ${i + 1} ---\n$t" }.joinToString("\n\n"))
                    mainVm.requestSaveAs(f, mainVm.reservePaperlyName("txt").fullFileName, "text/plain")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Export .TXT")
            }
            OutlinedButton(
                onClick = {
                    val f = mainVm.fileHelper.createTempFile("extracted", "md")
                    f.writeText(state.extractedPagesText.mapIndexed { i, t -> "## Page ${i + 1}\n\n$t" }.joinToString("\n\n"))
                    mainVm.requestSaveAs(f, mainVm.reservePaperlyName("md").fullFileName, "text/markdown")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Export .MD")
            }
        }

        OutlinedTextField(
            value = searchInText,
            onValueChange = { searchInText = it },
            placeholder = { Text("Filter extracted pages...") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            val filtered = state.extractedPagesText.mapIndexed { idx, txt -> idx to txt }
                .filter { searchInText.isBlank() || it.second.contains(searchInText, ignoreCase = true) }
            itemsIndexed(filtered) { _, (pageIdx, text) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Page ${pageIdx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Hold text to select & copy",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (text.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Page ${pageIdx + 1} Text", text))
                                        mainVm.showToast("Copied page ${pageIdx + 1} text")
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copy page ${pageIdx + 1}",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        SelectionContainer {
                            Text(
                                text.ifBlank { "(No text found on this page)" },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfCompressTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel,
    defaultMode: CompressionMode
) {
    var mode by remember { mutableStateOf(defaultMode) }
    var dpi by remember { mutableFloatStateOf(150f) }
    var quality by remember { mutableFloatStateOf(72f) }
    var useTargetSize by remember { mutableStateOf(false) }
    var targetMb by remember { mutableStateOf("1.0") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Compression Preset", style = MaterialTheme.typography.titleMedium)
        CompressionMode.entries.forEach { m ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (mode == m) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, if (mode == m) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        mode = m
                        when (m) {
                            CompressionMode.LIGHT -> { dpi = 160f; quality = 85f }
                            CompressionMode.BALANCED -> { dpi = 140f; quality = 70f }
                            CompressionMode.STRONG -> { dpi = 96f; quality = 48f }
                        }
                    }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(m.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(m.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (mode != CompressionMode.LIGHT || useTargetSize) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "Balanced/Strong modes rasterize pages to compressed JPEGs — text becomes non-selectable unless you run OCR afterward.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Column {
                Text("Resolution: ${dpi.roundToInt()} DPI", style = MaterialTheme.typography.labelLarge)
                Slider(value = dpi, onValueChange = { dpi = it }, valueRange = 72f..200f)
                Text("JPEG Quality: ${quality.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(value = quality, onValueChange = { quality = it }, valueRange = 20f..95f)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Switch(checked = useTargetSize, onCheckedChange = { useTargetSize = it })
            Text("Target max size (auto-tune)", style = MaterialTheme.typography.bodyMedium)
        }
        if (useTargetSize) {
            OutlinedTextField(
                value = targetMb,
                onValueChange = { targetMb = it },
                label = { Text("Target size (MB)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = {
                pdfVm.runCompression(
                    mode = mode,
                    dpi = dpi.roundToInt(),
                    jpegQuality = quality.roundToInt(),
                    targetSizeMb = if (useTargetSize) targetMb.toFloatOrNull() else null,
                    mainVm = mainVm
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Compress PDF Now")
        }

        state.compressionReport?.let { report ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Compression Complete", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Before", style = MaterialTheme.typography.labelSmall)
                            Text(FileHelperService.formatBytes(report.originalBytes), style = MaterialTheme.typography.titleMedium)
                        }
                        Column {
                            Text("After", style = MaterialTheme.typography.labelSmall)
                            Text(FileHelperService.formatBytes(report.compressedBytes), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Column {
                            Text("Saved", style = MaterialTheme.typography.labelSmall)
                            Text("${report.savedPercent}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pdfVm.applyCompressedPdf(mainVm) }, modifier = Modifier.weight(1f)) {
                            Text("Use in Editor")
                        }
                        Button(
                            onClick = {
                                mainVm.requestSaveAs(
                                    report.outputFile,
                                    mainVm.reservePaperlyName("pdf").fullFileName,
                                    "application/pdf"
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                        IconButton(onClick = {
                            val activeName = mainVm.activeSession.value?.fileName ?: "document.pdf"
                            val compressedShareName = FileHelperService.suggestOutputName(activeName, "compressed", "pdf")
                            mainVm.shareFile(report.outputFile, "pdf", exactFileName = compressedShareName)
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share compressed PDF")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfProtectTab(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel
) {
    val openChars = remember { mutableStateListOf<Char>() }
    val confirmOpenChars = remember { mutableStateListOf<Char>() }
    var useSeparateOwner by remember { mutableStateOf(false) }
    val ownerChars = remember { mutableStateListOf<Char>() }
    val confirmOwnerChars = remember { mutableStateListOf<Char>() }

    var pwdRevision by remember { mutableIntStateOf(0) }
    var allowPrinting by remember { mutableStateOf(true) }
    var allowCopying by remember { mutableStateOf(true) }
    var allowEditing by remember { mutableStateOf(true) }
    var allowAnnotating by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var savedResultFile by remember { mutableStateOf<File?>(null) }
    var savedResultName by remember { mutableStateOf<String?>(null) }

    var title by remember(state.metadata) { mutableStateOf(state.metadata.title) }
    var author by remember(state.metadata) { mutableStateOf(state.metadata.author) }
    var subject by remember(state.metadata) { mutableStateOf(state.metadata.subject) }
    var creator by remember(state.metadata) { mutableStateOf(state.metadata.creator) }

    DisposableEffect(Unit) {
        onDispose {
            openChars.fill('\u0000'); openChars.clear()
            confirmOpenChars.fill('\u0000'); confirmOpenChars.clear()
            ownerChars.fill('\u0000'); ownerChars.clear()
            confirmOwnerChars.fill('\u0000'); confirmOwnerChars.clear()
        }
    }

    val strength = remember(pwdRevision) {
        PdfSecurityEngine.evaluatePasswordStrength(openChars.toCharArray())
    }
    val strengthFraction = (strength.score / 4f).coerceIn(0f, 1f)
    val strengthColor = when (strength.score) {
        0, 1 -> Color(0xFFD32F2F)
        2 -> Color(0xFFF57C00)
        3 -> Color(0xFF2E7D32)
        else -> Color(0xFF1B5E20)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Protect PDF (AES-256)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Everything stays on your device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                SecurePasswordOutlinedField(
                    chars = openChars,
                    onCharsChanged = {
                        pwdRevision++
                        validationError = null
                    },
                    label = "Open password",
                    testTagPrefix = "pdf_protect_open",
                    modifier = Modifier.fillMaxWidth()
                )

                if (pwdRevision > 0 && openChars.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { strengthFraction },
                            color = strengthColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                        Text(
                            text = "${strength.label} • ${strength.hint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = strengthColor
                        )
                    }
                }

                SecurePasswordOutlinedField(
                    chars = confirmOpenChars,
                    onCharsChanged = {
                        pwdRevision++
                        validationError = null
                    },
                    label = "Confirm open password",
                    testTagPrefix = "pdf_protect_open_confirm",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Separate permissions (owner) password", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Recommended if you restrict printing, copying, or editing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = useSeparateOwner,
                        onCheckedChange = {
                            useSeparateOwner = it
                            validationError = null
                        },
                        modifier = Modifier.testTag("pdf_protect_separate_owner_switch")
                    )
                }

                if (useSeparateOwner) {
                    SecurePasswordOutlinedField(
                        chars = ownerChars,
                        onCharsChanged = { validationError = null },
                        label = "Owner password",
                        testTagPrefix = "pdf_protect_owner",
                        modifier = Modifier.fillMaxWidth()
                    )
                    SecurePasswordOutlinedField(
                        chars = confirmOwnerChars,
                        onCharsChanged = { validationError = null },
                        label = "Confirm owner password",
                        testTagPrefix = "pdf_protect_owner_confirm",
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()
                Text("Document permissions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                PermissionSwitchRow("Allow printing", allowPrinting, { allowPrinting = it }, "perm_print_switch")
                PermissionSwitchRow("Allow copying text", allowCopying, { allowCopying = it }, "perm_copy_switch")
                PermissionSwitchRow("Allow editing pages", allowEditing, { allowEditing = it }, "perm_edit_switch")
                PermissionSwitchRow("Allow annotating", allowAnnotating, { allowAnnotating = it }, "perm_annotate_switch")

                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Text(
                            text = "A forgotten password cannot be recovered.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        when {
                            openChars.isEmpty() -> validationError = "Enter an open password."
                            openChars != confirmOpenChars -> validationError = "Open passwords do not match."
                            useSeparateOwner && ownerChars.isEmpty() -> validationError = "Enter an owner password."
                            useSeparateOwner && ownerChars != confirmOwnerChars -> validationError = "Owner passwords do not match."
                            else -> {
                                validationError = null
                                val openCopy = openChars.toCharArray()
                                val ownerCopy = if (useSeparateOwner) ownerChars.toCharArray() else null
                                pdfVm.protectWithPassword(
                                    openPassword = openCopy,
                                    ownerPassword = ownerCopy,
                                    permissions = PdfPermissionConfig(
                                        allowPrinting = allowPrinting,
                                        allowCopying = allowCopying,
                                        allowEditing = allowEditing,
                                        allowAnnotating = allowAnnotating
                                    ),
                                    mainVm = mainVm
                                ) { encryptedFile ->
                                    val baseSource = state.fileName.ifBlank { "document.pdf" }
                                    val suggestedName = FileNamingEngine.keepBothVariantName(
                                        originalFileName = baseSource,
                                        existingFileNames = mainVm.knownExistingFileNames(),
                                        fallbackExt = "pdf"
                                    )
                                    savedResultFile = encryptedFile
                                    savedResultName = suggestedName
                                    mainVm.requestSaveCopyKeepingName(
                                        file = encryptedFile,
                                        exactFileName = suggestedName,
                                        mimeType = "application/pdf"
                                    ) { savedName, _ ->
                                        savedResultName = savedName
                                    }
                                }
                            }
                        }
                    },
                    enabled = openChars.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_protect_submit_button")
                ) {
                    Text("Protect & Save PDF")
                }

                savedResultFile?.let { resultFile ->
                    val outName = savedResultName ?: resultFile.name
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Protected PDF ready", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "$outName • ${FileHelperService.formatBytes(resultFile.length())} • ${state.pageCount} page(s)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { mainVm.openGeneratedPdfInWorkspace(resultFile, outName) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Open")
                                }
                                OutlinedButton(
                                    onClick = { mainVm.shareFile(resultFile, "pdf", exactFileName = outName) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Share")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.canEdit) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Document Metadata", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = creator, onValueChange = { creator = it }, label = { Text("Creator") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pdfVm.saveMetadata(clearAll = true, mainVm = mainVm) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Strip All")
                        }
                        Button(
                            onClick = {
                                pdfVm.updateMetadataFields(PdfMetadataInfo(title, author, subject, creator))
                                pdfVm.saveMetadata(clearAll = false, mainVm = mainVm)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save Metadata")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun PdfConvertTab(
    state: PdfUiState,
    mainVm: MainViewModel
) {
    var asPng by remember { mutableStateOf(true) }
    var pageRange by remember { mutableStateOf("") }
    var convertedOffice by remember { mutableStateOf<Pair<java.io.File, Triple<String, String, com.example.model.DocType>>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        convertedOffice?.let { (outFile, meta) ->
            val (outName, mimeType, targetDocType) = meta
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(outName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(FileHelperService.formatBytes(outFile.length()), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { mainVm.openGeneratedFileInWorkspace(outFile, outName, targetDocType) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open")
                        }
                        OutlinedButton(
                            onClick = { mainVm.requestSaveAs(outFile, outName, mimeType) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save As")
                        }
                        IconButton(onClick = {
                            mainVm.shareFile(outFile, outName.substringAfterLast('.'), exactFileName = outName)
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share converted file")
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PDF to Office Documents", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Extract structured tables into Excel (.xlsx) or formatted text into Word (.docx) on-device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val src = state.currentFile ?: return@Button
                            mainVm.runTask("PDF to Excel", "Extracting tables...") { update ->
                                val wb = mainVm.pdfService.extractPdfToWorkbook(src) { page, total ->
                                    update("Extracting page $page/$total...", (page.toFloat() / total.coerceAtLeast(1)) * 0.85f)
                                }
                                update("Writing XLSX workbook...", 0.92f)
                                val out = mainVm.fileHelper.createTempFile("pdf_excel", "xlsx")
                                mainVm.spreadsheetService.writeXlsx(wb, out)
                                val outName = mainVm.reservePaperlyName("xlsx").fullFileName
                                convertedOffice = out to Triple(
                                    outName,
                                    FileHelperService.mimeForExtension("xlsx"),
                                    com.example.model.DocType.XLSX
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("To Excel")
                    }
                    OutlinedButton(
                        onClick = {
                            val src = state.currentFile ?: return@OutlinedButton
                            mainVm.runTask("PDF to Word", "Extracting paragraphs...") { update ->
                                val blocks = mainVm.pdfService.extractPdfToRichBlocks(src) { page, total ->
                                    update("Extracting page $page/$total...", (page.toFloat() / total.coerceAtLeast(1)) * 0.85f)
                                }
                                update("Writing DOCX document...", 0.92f)
                                val out = mainVm.fileHelper.createTempFile("pdf_word", "docx")
                                mainVm.docxService.writeDocx(blocks, out)
                                val outName = mainVm.reservePaperlyName("docx").fullFileName
                                convertedOffice = out to Triple(
                                    outName,
                                    FileHelperService.mimeForExtension("docx"),
                                    com.example.model.DocType.DOCX
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("To Word")
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PDF to Images (ZIP)", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = asPng, onClick = { asPng = true }, label = { Text("PNG (Lossless)") })
                    FilterChip(selected = !asPng, onClick = { asPng = false }, label = { Text("JPG (Compact)") })
                }
                OutlinedTextField(
                    value = pageRange,
                    onValueChange = { pageRange = it },
                    label = { Text("Pages (blank = all, or e.g. 1-3, 5)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val src = state.currentFile ?: return@Button
                        val indices = if (pageRange.isBlank()) null else mainVm.pdfService.parsePageRanges(pageRange, state.pageCount)
                        mainVm.runTask("Rendering Pages", "Exporting images...") { update ->
                            val reserved = mainVm.reservePaperlyName("zip")
                            val zip = mainVm.fileHelper.createTempFile("pdf_images", "zip")
                            mainVm.pdfService.exportPagesToImagesZip(
                                sourceFile = src,
                                selectedIndices = indices,
                                asPng = asPng,
                                outputZip = zip,
                                entryBaseName = reserved.baseName
                            ) { cur, tot ->
                                update("Rendered $cur of $tot pages...", cur.toFloat() / tot.coerceAtLeast(1))
                            }
                            mainVm.requestSaveAs(
                                zip,
                                reserved.fullFileName,
                                "application/zip"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Pages as ZIP")
                }
            }
        }
    }
}

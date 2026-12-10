package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DocType
import com.example.service.FileDetailsInfo
import com.example.service.FileOptionAction
import com.example.service.FileOptionRowSpec
import com.example.service.FileOptionsConfig
import com.example.ui.responsive.ResponsiveLayoutRules
import com.example.ui.theme.BurntOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileOptionsSheet(
    fileName: String,
    fullPath: String,
    docType: DocType,
    isStarred: Boolean,
    canStar: Boolean,
    canDelete: Boolean,
    canRename: Boolean = true,
    supportsPrint: Boolean = true,
    supportsPinShortcut: Boolean = true,
    showOpenPaperlyHome: Boolean = false,
    isPasswordProtected: Boolean = false,
    hasRestrictions: Boolean = false,
    includeSecurityActions: Boolean = false,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    onAction: (FileOptionAction) -> Unit,
    onPathCopied: () -> Unit,
    onDisabledAction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val menuSpec = remember(
        docType,
        isStarred,
        canStar,
        canDelete,
        canRename,
        supportsPrint,
        supportsPinShortcut,
        showOpenPaperlyHome,
        isPasswordProtected,
        hasRestrictions,
        includeSecurityActions
    ) {
        FileOptionsConfig.buildMenuSpec(
            docType = docType,
            isStarred = isStarred,
            canStar = canStar,
            canDelete = canDelete,
            canRename = canRename,
            supportsPrint = supportsPrint,
            supportsPinShortcut = supportsPinShortcut,
            showOpenPaperlyHome = showOpenPaperlyHome,
            isPasswordProtected = isPasswordProtected,
            hasRestrictions = hasRestrictions,
            includeSecurityActions = includeSecurityActions
        )
    }

    var contentVisible by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        contentVisible = true
    }

    val pathAccentColor = if (isDark) Color(0xFFF09A6E) else BurntOrange.copy(alpha = 0.85f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (reduceTransparency) {
            MaterialTheme.colorScheme.surface
        } else if (isDark) {
            Color(0xEE1E1916)
        } else {
            Color(0xF5FCF7F2)
        },
        scrimColor = Color.Black.copy(alpha = if (isDark) 0.56f else 0.36f)
    ) {
        AnimatedVisibility(
            visible = contentVisible,
            enter = if (reduceMotion) {
                fadeIn(tween(1))
            } else {
                fadeIn(tween(240)) + slideInVertically(tween(250)) { it / 8 }
            },
            exit = if (reduceMotion) {
                fadeOut(tween(1))
            } else {
                fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 8 }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyUp && keyEvent.key == Key.Escape) {
                            onDismiss()
                            true
                        } else false
                    }
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .testTag("file_options_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Icon + Name (bold, max 2 lines) + Tappable storage path
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DocumentTypeIcon(
                        docType = docType,
                        isDark = isDark,
                        modifier = Modifier.size(48.dp),
                        fileName = fileName
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clickable(
                                    onClickLabel = "Copy storage path"
                                ) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("File path", fullPath))
                                    onPathCopied()
                                }
                                .padding(vertical = 2.dp)
                                .testTag("file_options_copy_path")
                        ) {
                            Text(
                                text = fullPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = pathAccentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy file path",
                                tint = pathAccentColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Group 1 Glass Card
                if (menuSpec.group1.isNotEmpty()) {
                    FileOptionsGlassGroupCard(
                        rows = menuSpec.group1,
                        isStarred = isStarred,
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        onRowClick = { row ->
                            if (!row.enabled) {
                                onDisabledAction(row.disabledReason ?: "Unavailable on this device")
                            } else {
                                onDismiss()
                                onAction(row.action)
                            }
                        }
                    )
                }

                // Group 2 Glass Card
                if (menuSpec.group2.isNotEmpty()) {
                    FileOptionsGlassGroupCard(
                        rows = menuSpec.group2,
                        isStarred = isStarred,
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        onRowClick = { row ->
                            if (!row.enabled) {
                                onDisabledAction(row.disabledReason ?: "Unavailable on this device")
                            } else {
                                onDismiss()
                                onAction(row.action)
                            }
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FileOptionsGlassGroupCard(
    rows: List<FileOptionRowSpec>,
    isStarred: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onRowClick: (FileOptionRowSpec) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                cornerRadius = 20.dp,
                elevation = 4.dp
            )
    ) {
        rows.forEachIndexed { idx, row ->
            val icon = iconForOptionAction(row.action, isStarred)
            val tint = when {
                row.isDestructive && row.enabled -> MaterialTheme.colorScheme.error
                !row.enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                row.action == FileOptionAction.TOGGLE_STAR && isStarred -> Color(0xFFE09112)
                else -> MaterialTheme.colorScheme.onSurface
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = row.label
                    ) { onRowClick(row) }
                    .alpha(if (row.enabled) 1f else 0.5f)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .semantics { contentDescription = row.label }
                    .testTag("file_option_${row.action.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (row.isDestructive || (row.action == FileOptionAction.TOGGLE_STAR && isStarred)) {
                        tint
                    } else {
                        BurntOrange
                    },
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = row.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = tint,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (idx < rows.lastIndex) {
                HorizontalDivider(
                    color = glassBarHairlineColor(isDark),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

private fun iconForOptionAction(action: FileOptionAction, isStarred: Boolean): ImageVector = when (action) {
    FileOptionAction.EDIT -> Icons.Outlined.Edit
    FileOptionAction.ANNOTATE -> Icons.Outlined.EditNote
    FileOptionAction.MANAGE_PAGES -> Icons.Outlined.Layers
    FileOptionAction.UNLOCK_PDF -> Icons.Outlined.LockOpen
    FileOptionAction.PROTECT_PDF -> Icons.Outlined.Lock
    FileOptionAction.PDF_TO_WORD -> Icons.Outlined.Description
    FileOptionAction.CONVERT_TO_PDF -> Icons.Outlined.PictureAsPdf
    FileOptionAction.OPEN_SLIDES -> Icons.Outlined.Slideshow
    FileOptionAction.COMPRESS -> Icons.Outlined.Compress
    FileOptionAction.ADD_TO_PAGE_COMPOSER -> Icons.Outlined.DashboardCustomize
    FileOptionAction.TOGGLE_STAR -> if (isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder
    FileOptionAction.CAST -> Icons.Outlined.Cast
    FileOptionAction.OPEN_WITH_OTHER_APP -> Icons.AutoMirrored.Outlined.OpenInNew
    FileOptionAction.SHARE -> Icons.Outlined.Share
    FileOptionAction.RENAME -> Icons.Outlined.DriveFileRenameOutline
    FileOptionAction.PRINT -> Icons.Outlined.Print
    FileOptionAction.ADD_TO_HOME_SCREEN -> Icons.Outlined.AddToHomeScreen
    FileOptionAction.INFO -> Icons.Outlined.Info
    FileOptionAction.DELETE -> Icons.Outlined.DeleteOutline
    FileOptionAction.OPEN_PAPERLY_HOME -> Icons.Outlined.Home
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileInfoDetailsSheet(
    info: FileDetailsInfo?,
    isLoading: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onCopyPath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .testTag("file_info_details_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "File info",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (isLoading || info == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Reading file metadata...")
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 18.dp,
                            elevation = 4.dp
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InfoDetailRow("Name", info.name)
                    InfoDetailRow("Type", "${info.docType.label} (${info.docType.badge})")
                    InfoDetailRow("Path", info.fullPath)
                    InfoDetailRow("Size", "${info.sizeHuman} (${info.exactBytes} bytes)")
                    InfoDetailRow("Created", info.createdFormatted)
                    InfoDetailRow("Modified", info.modifiedFormatted)
                    if (info.pageCount != null) {
                        InfoDetailRow("Page count", info.pageCount.toString())
                    }
                    if (info.imageWidthPx != null && info.imageHeightPx != null) {
                        val dimStr = "${info.imageWidthPx} × ${info.imageHeightPx} px" +
                            (info.imageDpi?.let { " • $it" } ?: "")
                        InfoDetailRow("Dimensions & DPI", dimStr)
                    }
                    if (info.docType == DocType.PDF) {
                        InfoDetailRow("Encrypted", info.encryptionSummary)
                        InfoDetailRow(
                            "Open password",
                            if (info.openPasswordRequired) "Required" else "Not required"
                        )
                        val permLabel = { allowed: Boolean ->
                            if (info.openPasswordRequired) "Locked" else if (allowed) "Allowed" else "Restricted"
                        }
                        InfoDetailRow(
                            "Restrictions",
                            "Print: ${permLabel(info.canPrint)} • Copy: ${permLabel(info.canCopy)}\n" +
                                "Edit: ${permLabel(info.canEdit)} • Annotate: ${permLabel(info.canAnnotate)}"
                        )
                    }
                }

                val densityFontScale = LocalDensity.current.fontScale
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackButtons = ResponsiveLayoutRules.shouldStackSideBySideButtons(
                        availableWidthDp = maxWidth.value,
                        fontScale = densityFontScale,
                        minLabelWidthAt1xDp = 96f,
                        extraChromePerButtonDp = 42f
                    )
                    if (stackButtons) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopyPath(info.fullPath) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("info_copy_path_button")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy path", maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                            ) {
                                Text("Done", maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopyPath(info.fullPath) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("info_copy_path_button")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy path", maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Text("Done", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun InfoDetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = BurntOrange,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun FileDeleteConfirmDialog(
    fileNames: List<String>,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val (title, body) = remember(fileNames) { FileOptionsConfig.deleteConfirmationCopy(fileNames) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_file_delete_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

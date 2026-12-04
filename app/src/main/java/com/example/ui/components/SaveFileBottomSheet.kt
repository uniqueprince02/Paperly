package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.service.DocumentPageCountService
import com.example.service.FileHelperService
import com.example.service.FileNamingEngine
import com.example.ui.responsive.ResponsiveLayoutRules
import com.example.ui.theme.BurntOrange
import java.io.File

/**
 * Liquid Glass "Save file" bottom sheet shown before saving/exporting when
 * AppSettings.askFileNameBeforeSaving is enabled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveFileBottomSheet(
    file: File,
    defaultBaseName: String,
    extension: String,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onConfirmSave: (finalFullFileName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cleanExt = remember(extension) { extension.trim().trimStart('.').ifBlank { "pdf" } }
    val sizeText = remember(file) { FileHelperService.formatBytes(file.length()) }
    var textFieldValue by remember(defaultBaseName) {
        mutableStateOf(
            TextFieldValue(
                text = defaultBaseName,
                selection = TextRange(defaultBaseName.length)
            )
        )
    }
    var hasEditedName by remember(defaultBaseName) { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = file.absolutePath) {
        value = DocumentPageCountService.renderFirstPageThumbnail(file, maxWidthPx = 220)
    }

    val validation = remember(textFieldValue.text) {
        FileNamingEngine.validateFileBaseName(textFieldValue.text)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (reduceTransparency) {
            MaterialTheme.colorScheme.surface
        } else if (isDark) {
            Color(0xF01F1A17)
        } else {
            Color(0xF5FBF6F0)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Save file",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // File preview thumbnail + size header inside Liquid Glass card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        cornerRadius = 18.dp,
                        elevation = 4.dp
                    )
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumbBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "First page preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = null,
                                tint = BurntOrange,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = cleanExt.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BurntOrange
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (validation.isValid) {
                            "${validation.sanitized}.$cleanExt"
                        } else {
                            "$defaultBaseName.$cleanExt"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "$sizeText  •  ${cleanExt.uppercase()} document",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Pre-filled base name field + fixed .ext label
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { incoming ->
                        textFieldValue = incoming
                        hasEditedName = incoming.text != defaultBaseName
                    },
                    label = { Text("File name") },
                    singleLine = true,
                    isError = !validation.isValid,
                    supportingText = {
                        val err = validation.errorMessage
                        if (err != null) {
                            Text(err, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text("${textFieldValue.text.length}/100 characters")
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (validation.isValid) {
                                keyboardController?.hide()
                                onConfirmSave(FileNamingEngine.fullNameWithExtension(validation.sanitized, cleanExt))
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("save_file_name_input")
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text(
                        text = ".$cleanExt",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
                    )
                }
            }

            // Quick Action Row: Cancel, Rename, Save (stacks cleanly on narrow/zoomed screens)
            AdaptiveSaveSheetActionRow(
                canConfirm = !hasEditedName || validation.isValid,
                onDismiss = onDismiss,
                onRenameClick = {
                    if (!hasEditedName) {
                        textFieldValue = textFieldValue.copy(
                            selection = TextRange(0, textFieldValue.text.length)
                        )
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    } else if (validation.isValid) {
                        onConfirmSave(FileNamingEngine.fullNameWithExtension(validation.sanitized, cleanExt))
                    }
                },
                onSaveClick = {
                    val finalBase = if (hasEditedName && validation.isValid) {
                        validation.sanitized
                    } else {
                        defaultBaseName
                    }
                    onConfirmSave(FileNamingEngine.fullNameWithExtension(finalBase, cleanExt))
                }
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
internal fun AdaptiveSaveSheetActionRow(
    canConfirm: Boolean,
    onDismiss: () -> Unit,
    onRenameClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackButtons = ResponsiveLayoutRules.shouldStackSaveSheetActions(maxWidth.value, fontScale)
        if (stackButtons) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSaveClick,
                    enabled = canConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("save_sheet_save_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_sheet_cancel_button")
                    ) {
                        Text("Cancel", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onRenameClick,
                        enabled = canConfirm,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("save_sheet_rename_button")
                    ) {
                        Icon(
                            Icons.Default.DriveFileRenameOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Rename", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_sheet_cancel_button")
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = onRenameClick,
                    enabled = canConfirm,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_sheet_rename_button")
                ) {
                    Icon(
                        Icons.Default.DriveFileRenameOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Rename", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onSaveClick,
                    enabled = canConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_sheet_save_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Reusable dialog for renaming an already-saved file or active document without changing the Paperly counter.
 */
@Composable
fun RenameDocumentDialog(
    currentFullName: String,
    title: String = "Rename file",
    existingNames: Set<String> = emptySet(),
    onConfirm: (newFullName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val dotIdx = currentFullName.lastIndexOf('.')
    val initialBase = if (dotIdx > 0) currentFullName.substring(0, dotIdx) else currentFullName
    val fixedExt = if (dotIdx > 0 && dotIdx < currentFullName.lastIndex) {
        currentFullName.substring(dotIdx + 1)
    } else {
        ""
    }

    var input by remember(currentFullName) { mutableStateOf(initialBase) }
    val validation = remember(input, existingNames, currentFullName) {
        FileNamingEngine.validateRenameWithClash(
            rawBaseInput = input,
            extension = fixedExt,
            existingNamesInFolder = existingNames,
            currentFullName = currentFullName
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("New name") },
                    singleLine = true,
                    isError = !validation.isValid,
                    supportingText = {
                        validation.errorMessage?.let { msg ->
                            Text(msg, color = MaterialTheme.colorScheme.error)
                        } ?: Text("${input.length}/100")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rename_dialog_input")
                )
                if (fixedExt.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = ".$fixedExt",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = if (fixedExt.isNotEmpty()) {
                        FileNamingEngine.fullNameWithExtension(validation.sanitized, fixedExt)
                    } else {
                        validation.sanitized
                    }
                    onConfirm(finalName)
                },
                enabled = validation.isValid,
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier.testTag("rename_dialog_confirm")
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

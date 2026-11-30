package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.PptxSlide
import com.example.service.FileHelperService
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.ExportBottomSheet
import com.example.ui.components.LoadingStateView
import com.example.ui.components.WorkspaceTopBar
import com.example.viewmodel.MainViewModel

@Composable
fun PptxWorkspaceScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val session by mainVm.activeSession.collectAsStateWithLifecycle()
    var slides by remember { mutableStateOf<List<PptxSlide>>(emptyList()) }
    var currentIdx by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }

    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(session?.id) {
        val file = session?.workingFile ?: return@LaunchedEffect
        isLoading = true
        loadError = null
        runCatching {
            mainVm.pptxService.readPptx(file)
        }.onSuccess {
            slides = it
            isLoading = false
        }.onFailure {
            loadError = it.message ?: "Unable to read PPTX presentation."
            isLoading = false
        }
    }

    if (showExportSheet && slides.isNotEmpty()) {
        val baseName = session?.fileName ?: "presentation.pptx"
        ExportBottomSheet(
            fileName = baseName,
            onDismiss = { showExportSheet = false },
            onSaveCopyAs = {
                val txt = mainVm.fileHelper.createTempFile("slides_text", "txt")
                txt.writeText(mainVm.pptxService.exportText(slides, asMarkdown = false))
                mainVm.requestSaveAs(txt, FileHelperService.suggestOutputName(baseName, "notes", "txt"), "text/plain")
            },
            onShare = {
                val md = mainVm.fileHelper.createTempFile("slides_text", "md")
                md.writeText(mainVm.pptxService.exportText(slides, asMarkdown = true))
                mainVm.shareFile(md, "md")
            },
            extraActions = listOf(
                "Export Text as Markdown (.md)" to {
                    val md = mainVm.fileHelper.createTempFile("slides_text", "md")
                    md.writeText(mainVm.pptxService.exportText(slides, asMarkdown = true))
                    mainVm.requestSaveAs(md, FileHelperService.suggestOutputName(baseName, "slides", "md"), "text/markdown")
                },
                "Export Slide Images (.zip)" to {
                    mainVm.runTask("Rendering Slides", "Exporting PNG slides to ZIP...") {
                        val zip = mainVm.fileHelper.createTempFile("slides_png", "zip")
                        mainVm.pptxService.exportSlidesAsZip(slides, zip)
                        mainVm.requestSaveAs(zip, FileHelperService.suggestOutputName(baseName, "slides", "zip"), "application/zip")
                    }
                }
            )
        )
    }

    Scaffold(
        topBar = {
            WorkspaceTopBar(
                fileName = session?.fileName ?: "Presentation.pptx",
                sizeBytes = session?.sizeBytes ?: 0L,
                isDirty = false,
                onBack = onNavigateBack,
                onExportClick = { showExportSheet = true }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            when {
                isLoading -> LoadingStateView("Reading presentation slides...")
                loadError != null -> ErrorStateView(loadError!!, onBack = onNavigateBack)
                slides.isEmpty() -> EmptyStateView(Icons.Default.Slideshow, "No slides found", "This presentation has no readable slides.")
                else -> {
                    val activeSlide = slides[currentIdx.coerceIn(slides.indices)]
                    val slideBmp = remember(activeSlide) {
                        mainVm.pptxService.renderSlideToBitmap(activeSlide)
                    }

                    // Thumbnail strip
                    LazyRow(
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        itemsIndexed(slides) { idx, s ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (idx == currentIdx) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (idx == currentIdx) 2.dp else 1.dp,
                                    color = if (idx == currentIdx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .width(110.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { currentIdx = idx }
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Slide ${s.index}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(s.title, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                            }
                        }
                    }

                    // Active Slide + Speaker Notes
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Card(
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        ) {
                            Image(
                                bitmap = slideBmp.asImageBitmap(),
                                contentDescription = "Slide ${activeSlide.index}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = { if (currentIdx > 0) currentIdx-- }, enabled = currentIdx > 0) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous slide")
                            }
                            Text("Slide ${currentIdx + 1} of ${slides.size}", style = MaterialTheme.typography.titleSmall)
                            OutlinedButton(onClick = { if (currentIdx < slides.lastIndex) currentIdx++ }, enabled = currentIdx < slides.lastIndex) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next slide")
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Extracted Text & Speaker Notes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(activeSlide.title, style = MaterialTheme.typography.titleMedium)
                                activeSlide.bodyLines.forEach { line ->
                                    Text("• $line", style = MaterialTheme.typography.bodyMedium)
                                }
                                if (activeSlide.notes.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Speaker Notes:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(activeSlide.notes, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

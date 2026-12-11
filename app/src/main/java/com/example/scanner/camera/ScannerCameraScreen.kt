package com.example.scanner.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.scanner.model.CameraAccessState
import com.example.scanner.model.CameraGuidance
import com.example.scanner.model.ScanCategoryMode
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScannerStep
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Composable
fun ScannerCameraStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scannerVm.onGalleryImagesPicked(uris)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scannerVm.setCameraAccessState(CameraAccessState.READY)
        } else {
            val activity = context.findActivity()
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            scannerVm.setCameraAccessState(
                if (shouldShowRationale) CameraAccessState.DENIED else CameraAccessState.PERMANENTLY_DENIED
            )
        }
    }

    // Initial check & resume re-check (after returning from Settings)
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            scannerVm.setCameraAccessState(CameraAccessState.READY)
        } else {
            scannerVm.setCameraAccessState(CameraAccessState.PRE_PERMISSION)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted && uiState.cameraAccessState != CameraAccessState.READY) {
                    scannerVm.setCameraAccessState(CameraAccessState.READY)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    when (uiState.cameraAccessState) {
        CameraAccessState.CHECKING,
        CameraAccessState.PRE_PERMISSION -> {
            PrePermissionScreen(
                onAllowCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onPickFromGallery = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClose = onClose
            )
        }

        CameraAccessState.DENIED,
        CameraAccessState.PERMANENTLY_DENIED,
        CameraAccessState.NO_CAMERA,
        CameraAccessState.CAMERA_BUSY,
        CameraAccessState.ERROR -> {
            CameraUnavailableFallbackScreen(
                state = uiState.cameraAccessState,
                detail = uiState.cameraErrorDetail,
                onRequestAgain = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenAppSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                onPickFromGallery = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClose = onClose
            )
        }

        CameraAccessState.READY -> {
            LiveCameraCaptureView(
                uiState = uiState,
                scannerVm = scannerVm,
                watermarkEnabled = watermarkEnabled,
                onToggleWatermark = onToggleWatermark,
                onPickFromGallery = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onShutterHaptic = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                },
                onClose = onClose
            )
        }
    }
}

@Composable
private fun PrePermissionScreen(
    onAllowCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close scanner")
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Text(
                    text = "Scan Documents Privately",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Paperly needs camera access to detect document edges, straighten pages, and enhance text clearly.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "100% on-device. Photos and scans stay on your phone and are never uploaded anywhere.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAllowCamera,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_allow_camera_button")
                ) {
                    Text("Allow Camera")
                }
                OutlinedButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_preperm_gallery_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload from Gallery")
                }
            }
        }
    }
}

@Composable
private fun CameraUnavailableFallbackScreen(
    state: CameraAccessState,
    detail: String?,
    onRequestAgain: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
    onClose: () -> Unit
) {
    val (title, body) = when (state) {
        CameraAccessState.DENIED -> "Camera Permission Needed" to
            "Camera access was declined. Allow camera access to scan documents live, or pick existing photos from your gallery."
        CameraAccessState.PERMANENTLY_DENIED -> "Enable Camera in Settings" to
            "Camera permission is turned off. Open Phone Settings -> Permissions -> Camera and set to Allow, then return to Paperly."
        CameraAccessState.NO_CAMERA -> "No Camera Detected" to
            "This device doesn't report an available camera. You can still scan and straighten photos imported from your gallery."
        CameraAccessState.CAMERA_BUSY -> "Camera Is Busy" to
            "Another app is currently using the camera. Close the other camera app and tap Retry, or pick photos from your gallery."
        else -> "Camera Unavailable" to
            (detail ?: "Unable to open the camera right now. You can retry or import document photos from your gallery.")
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state == CameraAccessState.PERMANENTLY_DENIED) {
                    Button(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open App Settings")
                    }
                } else if (state != CameraAccessState.NO_CAMERA) {
                    Button(
                        onClick = onRequestAgain,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (state == CameraAccessState.DENIED) "Allow Camera" else "Retry Camera")
                    }
                }
                OutlinedButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload from Gallery")
                }
            }
        }
    }
}

@Composable
private fun LiveCameraCaptureView(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    onPickFromGallery: () -> Unit,
    onShutterHaptic: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // FIT_CENTER ensures the entire sensor frame matches the normalized 0..1 overlay quad 1:1
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    val scope = rememberCoroutineScope()
    val shutterSoundPlayer = remember(context) { ScannerShutterSoundPlayer(context) }
    DisposableEffect(shutterSoundPlayer) {
        onDispose { shutterSoundPlayer.release() }
    }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var focusRingPos by remember { mutableStateOf<Offset?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var isPreviewStreaming by remember { mutableStateOf(false) }
    var showModePanel by remember { mutableStateOf(false) }
    var shutterSoundEnabled by rememberSaveable { mutableStateOf(true) }
    var shutterFlashTarget by remember { mutableFloatStateOf(0f) }
    var shutterPressedPulse by remember { mutableStateOf(false) }

    val shutterFlashAlpha by animateFloatAsState(
        targetValue = shutterFlashTarget,
        animationSpec = tween(durationMillis = if (shutterFlashTarget > 0f) 55 else 180),
        label = "cameraShutterFlash"
    )
    val shutterScale by animateFloatAsState(
        targetValue = if (shutterPressedPulse) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cameraShutterScale"
    )

    DisposableEffect(previewView, lifecycleOwner) {
        val streamObserver = Observer<PreviewView.StreamState> { st ->
            isPreviewStreaming = (st == PreviewView.StreamState.STREAMING)
        }
        previewView.previewStreamState.observe(lifecycleOwner, streamObserver)
        onDispose {
            previewView.previewStreamState.removeObserver(streamObserver)
        }
    }

    fun triggerCapture() {
        val cap = imageCapture ?: return
        if (isCapturing) return
        isCapturing = true
        onShutterHaptic()
        if (shutterSoundEnabled) {
            shutterSoundPlayer.play()
        }
        scope.launch {
            shutterPressedPulse = true
            shutterFlashTarget = 0.42f
            delay(85)
            shutterFlashTarget = 0f
            shutterPressedPulse = false
        }
        val destFile = scannerVm.createCaptureTempFile()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(destFile).build()
        cap.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    scannerVm.onPhotoCaptured(destFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    destFile.delete()
                }
            }
        )
    }

    // Auto-capture trigger from edge detector stability
    LaunchedEffect(Unit) {
        scannerVm.autoCaptureTrigger.collect {
            triggerCapture()
        }
    }

    // Clear focus ring after brief display
    LaunchedEffect(focusRingPos) {
        if (focusRingPos != null) {
            delay(950)
            focusRingPos = null
        }
    }

    // Bind / re-bind CameraX use cases cleanly after PreviewView attaches, and unbind on leave
    DisposableEffect(lifecycleOwner, uiState.isFrontCamera, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var providerRef: ProcessCameraProvider? = null
        var disposed = false

        val listener = Runnable {
            if (disposed) return@Runnable
            previewView.post {
                if (disposed) return@post
                runCatching {
                    val provider = cameraProviderFuture.get()
                    providerRef = provider
                    val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                    val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                    if (!hasBack && !hasFront) {
                        scannerVm.setCameraAccessState(CameraAccessState.NO_CAMERA)
                        return@post
                    }

                    val selector = if (uiState.isFrontCamera && hasFront) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else if (hasBack) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    val previewResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()

                    val captureResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1920, 1440),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                            )
                        )
                        .build()

                    val analysisResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(640, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                            )
                        )
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(previewResSelector)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setResolutionSelector(captureResSelector)
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(analysisResSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analyzerUseCase ->
                            analyzerUseCase.setAnalyzer(cameraExecutor) { proxy ->
                                scannerVm.analyzeCameraFrame(proxy)
                            }
                        }

                    provider.unbindAll()
                    val cam = try {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                    } catch (_: IllegalArgumentException) {
                        // Fallback for LIMITED/LEGACY devices that cannot run all 3 concurrent streams
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    }
                    boundCamera = cam
                    imageCapture = capture

                    val zoom = cam.cameraInfo.zoomState.value
                    scannerVm.updateHardwareCapabilities(
                        hasFlash = cam.cameraInfo.hasFlashUnit(),
                        hasFront = hasFront && hasBack,
                        minZoom = zoom?.minZoomRatio ?: 1f,
                        maxZoom = zoom?.maxZoomRatio ?: 4f
                    )
                }.onFailure { err ->
                    val msg = err.message.orEmpty()
                    if (msg.contains("in use", ignoreCase = true) || msg.contains("CAMERA_IN_USE", ignoreCase = true)) {
                        scannerVm.setCameraAccessState(CameraAccessState.CAMERA_BUSY, msg)
                    } else {
                        scannerVm.setCameraAccessState(CameraAccessState.ERROR, msg)
                    }
                }
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            runCatching { providerRef?.unbindAll() }
            boundCamera = null
            imageCapture = null
            isPreviewStreaming = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    // Sync flash & zoom reactively
    LaunchedEffect(uiState.flashEnabled, boundCamera) {
        boundCamera?.let { cam ->
            if (cam.cameraInfo.hasFlashUnit()) {
                cam.cameraControl.enableTorch(uiState.flashEnabled)
            }
        }
    }

    LaunchedEffect(uiState.zoomRatio, boundCamera) {
        boundCamera?.cameraControl?.setZoomRatio(uiState.zoomRatio)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Center camera viewfinder matching the 4:3 stream aspect so edge quad aligns 1:1
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val isPortraitViewport = maxHeight >= maxWidth
            val targetAspect = uiState.analysisAspectRatio?.takeIf { it in 0.45f..2.2f }
                ?: if (isPortraitViewport) 3f / 4f else 4f / 3f
            val viewfinderModifier = if (isPortraitViewport) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetAspect)
            } else {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetAspect)
            }

            // Camera Preview + Gestures (Pinch to zoom & Tap to focus)
            Box(
                modifier = viewfinderModifier
                    .pointerInput(boundCamera) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                scannerVm.setZoomRatio(uiState.zoomRatio * zoomChange)
                            }
                        }
                    }
                    .pointerInput(boundCamera) {
                        detectTapGestures { offset ->
                            focusRingPos = offset
                            val cam = boundCamera ?: return@detectTapGestures
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                if (!isPreviewStreaming) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = BurntOrange,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Live Grid + Detected Document Quadrilateral + Focus Ring Canvas
                val smoothAutoProgress by animateFloatAsState(
                    targetValue = uiState.autoCaptureProgress,
                    label = "autoCaptureRing"
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Rule-of-thirds grid overlay
                    if (uiState.showGrid) {
                        val gridColor = Color.White.copy(alpha = 0.25f)
                        val stroke = 1.dp.toPx()
                        drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                        drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
                        drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                        drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
                    }

                    // Live detected paper / book / ID quad (only when Pro Scan is ON)
                    val quad: ScanQuad? = if (uiState.smartScanEnabled) uiState.liveQuad else null
                    if (quad != null) {
                        val pts = quad.asList().map { Offset(it.x * w, it.y * h) }
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(
                            path = path,
                            color = BurntOrange.copy(alpha = 0.22f)
                        )
                        drawPath(
                            path = path,
                            color = BurntOrange,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        pts.forEach { corner ->
                            drawCircle(
                                color = Color.White,
                                radius = 7.dp.toPx(),
                                center = corner
                            )
                            drawCircle(
                                color = BurntOrange,
                                radius = 5.dp.toPx(),
                                center = corner
                            )
                        }
                    }

                    // Tap-to-focus indicator
                    focusRingPos?.let { pos ->
                        drawCircle(
                            color = Color.White,
                            radius = 28.dp.toPx(),
                            center = pos,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Avoid unused read warning
                    smoothAutoProgress.let {}
                }
            }
        }

        // Soft white flash feedback when capturing
        if (shutterFlashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = shutterFlashAlpha))
            )
        }

        // Top Bar: Liquid Glass Close, Guidance Pill, Front/Back Switch
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassCameraCircleButton(
                    onClick = onClose,
                    contentDescription = "Close scanner",
                    icon = Icons.Default.Close,
                    modifier = Modifier.testTag("camera_close_button")
                )

                val activeType = uiState.scanCategoryMode.forcedType ?: uiState.detectedObjectType
                val isDetectedLock = uiState.smartScanEnabled && uiState.liveQuad != null
                val pillIcon: ImageVector = when {
                    !uiState.smartScanEnabled -> Icons.Default.CenterFocusStrong
                    activeType == ScanObjectType.BOOK -> Icons.AutoMirrored.Filled.MenuBook
                    activeType == ScanObjectType.ID_CARD -> Icons.Default.Badge
                    activeType == ScanObjectType.RECEIPT -> Icons.AutoMirrored.Filled.ReceiptLong
                    activeType == ScanObjectType.BUSINESS_CARD -> Icons.Default.ContactPage
                    isDetectedLock -> Icons.Default.Description
                    else -> Icons.Default.DocumentScanner
                }
                val pillLabel = when {
                    !uiState.smartScanEnabled -> "Pro Scan Off • Manual"
                    isDetectedLock && uiState.guidance == CameraGuidance.DOC_DETECTED -> activeType.detectedMessage
                    uiState.scanCategoryMode != ScanCategoryMode.AUTO && uiState.guidance == CameraGuidance.PLACE_DOC ->
                        "${uiState.scanCategoryMode.label} mode • Align"
                    else -> uiState.guidance.message
                }

                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(99.dp),
                    accentHighlighted = isDetectedLock,
                    elevation = 10.dp,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { showModePanel = !showModePanel }
                        .minimumInteractiveComponentSize()
                        .testTag("camera_type_mode_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = pillIcon,
                            contentDescription = null,
                            tint = if (isDetectedLock) BurntOrange else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = pillLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (showModePanel) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Pro Scan options",
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (uiState.hasFrontCamera) {
                    LiquidGlassCameraCircleButton(
                        onClick = { scannerVm.toggleFrontBackCamera() },
                        contentDescription = "Switch camera",
                        icon = Icons.Default.Cameraswitch
                    )
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }

            // Expandable Liquid Glass Pro Scan Settings Panel
            AnimatedVisibility(
                visible = showModePanel,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(22.dp),
                    accentHighlighted = false,
                    elevation = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pro Scan (Edge & Object ID)",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (uiState.smartScanEnabled) {
                                        "Auto-frames & identifies Book, ID Card, Document"
                                    } else {
                                        "Off — capture full photo manually without edge lock"
                                    },
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Switch(
                                checked = uiState.smartScanEnabled,
                                onCheckedChange = { scannerVm.setSmartScanEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BurntOrange,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("camera_smart_scan_switch")
                            )
                        }

                        if (uiState.smartScanEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ScanCategoryMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = uiState.scanCategoryMode == mode,
                                        onClick = { scannerVm.setScanCategoryMode(mode) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color.White.copy(alpha = 0.10f),
                                            labelColor = Color.White,
                                            selectedContainerColor = BurntOrange,
                                            selectedLabelColor = Color.White
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = uiState.scanCategoryMode == mode,
                                            borderColor = Color.White.copy(alpha = 0.24f)
                                        ),
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Camera Shutter Sound",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Plays crisp shutter click when capturing a scan",
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Switch(
                                checked = shutterSoundEnabled,
                                onCheckedChange = { shutterSoundEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BurntOrange,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("camera_shutter_sound_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Made in Paperly Watermark",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Bottom-right badge on exported scans",
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Switch(
                                checked = watermarkEnabled,
                                onCheckedChange = onToggleWatermark,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BurntOrange,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("camera_watermark_switch")
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.showFirstTimeTip,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(18.dp),
                    accentHighlighted = false,
                    elevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tip: Pro Scan detects Documents, Books & ID Cards automatically. Tap the top pill to customize.",
                            color = Color.White.copy(alpha = 0.94f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { scannerVm.dismissFirstTimeTip() }) {
                            Text("Got it", color = BurntOrange, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Bottom Floating Liquid Glass Dock + Optional Zoom Pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = uiState.zoomRatio > 1.05f,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(99.dp),
                    accentHighlighted = false,
                    elevation = 6.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { scannerVm.setZoomRatio(1f) }
                        .testTag("camera_zoom_pill")
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx • Tap to reset", uiState.zoomRatio),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            LiquidGlassCameraSurface(
                shape = RoundedCornerShape(28.dp),
                accentHighlighted = false,
                elevation = 18.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Secondary toggles row reachable with one thumb (Pro Scan On/Off + Flash + Grid + Auto + Batch)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CameraToggleChip(
                            icon = Icons.Default.DocumentScanner,
                            label = if (uiState.smartScanEnabled) "Pro On" else "Pro Off",
                            active = uiState.smartScanEnabled,
                            enabled = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_smart_toggle_chip"),
                            onClick = { scannerVm.toggleSmartScan() }
                        )
                        CameraToggleChip(
                            icon = if (uiState.flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            label = if (uiState.flashEnabled) "Flash On" else "Flash",
                            active = uiState.flashEnabled,
                            enabled = uiState.hasFlashUnit,
                            modifier = Modifier.weight(1f),
                            onClick = { scannerVm.toggleFlash() }
                        )
                        CameraToggleChip(
                            icon = if (uiState.showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                            label = "Grid",
                            active = uiState.showGrid,
                            enabled = true,
                            modifier = Modifier.weight(1f),
                            onClick = { scannerVm.toggleGrid() }
                        )
                        CameraToggleChip(
                            icon = Icons.Default.AutoMode,
                            label = if (uiState.autoCaptureEnabled && uiState.smartScanEnabled) "Auto On" else "Auto",
                            active = uiState.autoCaptureEnabled && uiState.smartScanEnabled,
                            enabled = uiState.smartScanEnabled,
                            modifier = Modifier.weight(1f),
                            onClick = { scannerVm.toggleAutoCapture() }
                        )
                        CameraToggleChip(
                            icon = Icons.Default.Layers,
                            label = if (uiState.batchModeEnabled) "Batch On" else "Batch",
                            active = uiState.batchModeEnabled,
                            enabled = true,
                            modifier = Modifier.weight(1f),
                            onClick = { scannerVm.toggleBatchMode() }
                        )
                    }

                    // Primary Shutter Row: Liquid Glass Gallery | Luminous Shutter | Next Pages Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassCameraSurface(
                            shape = CircleShape,
                            accentHighlighted = false,
                            elevation = 8.dp,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onPickFromGallery)
                                .testTag("camera_gallery_button")
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = "Upload from gallery",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Large Liquid Glass circular shutter button with auto-capture progress arc & capture pulse
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(82.dp)
                                .scale(shutterScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.22f),
                                            Color.White.copy(alpha = 0.08f)
                                        )
                                    ),
                                    CircleShape
                                )
                                .border(
                                    width = 1.25.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.55f),
                                            Color.White.copy(alpha = 0.14f)
                                        )
                                    ),
                                    shape = CircleShape
                                )
                                .clickable(enabled = !isCapturing && !uiState.isBusy) { triggerCapture() }
                                .testTag("camera_shutter_button")
                        ) {
                            val progress = uiState.autoCaptureProgress
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.32f),
                                    style = Stroke(width = 3.5.dp.toPx())
                                )
                                if (progress > 0.01f) {
                                    drawArc(
                                        color = BurntOrange,
                                        startAngle = -90f,
                                        sweepAngle = progress * 360f,
                                        useCenter = false,
                                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .shadow(8.dp, CircleShape, ambientColor = BurntOrange.copy(alpha = 0.35f))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White,
                                                Color(0xFFF3EFEA)
                                            )
                                        ),
                                        CircleShape
                                    )
                                    .border(3.dp, BurntOrange, CircleShape)
                            )
                        }

                        if (uiState.pages.isNotEmpty()) {
                            Surface(
                                color = BurntOrange,
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.55f),
                                            Color.White.copy(alpha = 0.14f)
                                        )
                                    )
                                ),
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { scannerVm.navigateToStep(ScannerStep.ENHANCE) }
                                    .testTag("camera_review_pages_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BadgedBox(
                                        badge = {
                                            Badge(containerColor = Color.White, contentColor = BurntOrange) {
                                                Text("${uiState.pages.size}")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Review scanned pages",
                                            tint = Color.White
                                        )
                                    }
                                    Text("Next", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Spacer(Modifier.size(54.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassCameraSurface(
    shape: Shape,
    accentHighlighted: Boolean,
    elevation: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val fillBrush = remember(accentHighlighted) {
        if (accentHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xCC331B0E),
                    Color(0xDD1A0E08)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xA61D2433),
                    Color(0xCC0D111A)
                )
            )
        }
    }
    val rimBrush = remember(accentHighlighted) {
        if (accentHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    BurntOrange.copy(alpha = 0.92f),
                    BurntOrange.copy(alpha = 0.42f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.36f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.16f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = if (accentHighlighted) BurntOrange.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f),
                spotColor = if (accentHighlighted) BurntOrange.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(fillBrush, shape)
            .drawBehind {
                // Specular upper glass sheen
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (accentHighlighted) 0.14f else 0.12f),
                        0.45f to Color.White.copy(alpha = 0.03f),
                        1f to Color.Transparent
                    )
                )
            }
            .border(
                width = if (accentHighlighted) 1.5.dp else 1.dp,
                brush = rimBrush,
                shape = shape
            )
    ) {
        content()
    }
}

@Composable
private fun LiquidGlassCameraCircleButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    LiquidGlassCameraSurface(
        shape = CircleShape,
        accentHighlighted = false,
        elevation = 8.dp,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White)
        }
    }
}

@Composable
private fun CameraToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgBrush = when {
        !enabled -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.03f))
        )
        active -> Brush.verticalGradient(
            listOf(BurntOrange.copy(alpha = 0.96f), BurntOrange.copy(alpha = 0.78f))
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.08f))
        )
    }
    val borderBrush = when {
        !enabled -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))
        )
        active -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.50f), BurntOrange.copy(alpha = 0.45f))
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))
        )
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush, RoundedCornerShape(16.dp))
            .border(1.dp, borderBrush, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

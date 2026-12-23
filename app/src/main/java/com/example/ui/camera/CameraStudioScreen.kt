package com.example.ui.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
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
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Grid3x3
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.AnalysisMode
import com.example.domain.FlashOption
import com.example.domain.GridMode
import com.example.ml.LiveFrameAnalyzer
import com.example.ui.CameraStudioViewModel
import com.example.ui.StudioEvent
import com.example.ui.settings.CoachSettingsSheet
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.GlassPill
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.Obsidian
import com.example.ui.theme.OpticalIvory
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Composable
fun CameraStudioScreen(
    viewModel: CameraStudioViewModel,
    onOpenGallery: () -> Unit,
    onOpenShotDetail: (Long) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val analysis by viewModel.analysisState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val shots by viewModel.shots.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importAndAnalyzePhoto(uri, navigateToDetail = true)
        }
    }

    val shutterFlashAlpha = remember { Animatable(0f) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    val focusTapAlpha = remember { Animatable(0f) }
    var zoomRatio by remember { mutableStateOf(1f) }

    val latestMode by rememberUpdatedState(uiState.analysisMode)
    val latestGrid by rememberUpdatedState(uiState.gridMode)
    val latestFront by rememberUpdatedState(uiState.isFrontCamera)

    // Auto-dismiss transient toast banner
    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2600L)
            viewModel.clearToast()
        }
    }

    // Trigger flash pulse on capture
    LaunchedEffect(uiState.shutterPulseCount) {
        if (uiState.shutterPulseCount > 0) {
            shutterFlashAlpha.snapTo(0.82f)
            shutterFlashAlpha.animateTo(0f, animationSpec = tween(220))
        }
    }

    val takePhotoAction = {
        val capture = imageCapture
        if (capture != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            capturePhotoToMediaStore(
                context = context,
                imageCapture = capture,
                onSaved = { uri -> viewModel.onPhotoCaptured(uri) },
                onError = { viewModel.showToast(context.getString(R.string.capture_failed)) }
            )
        } else {
            viewModel.showToast(context.getString(R.string.camera_unavailable))
        }
    }

    // Listen to ViewModel one-shot events (Auto-Snap, haptic lock pulse, navigate to imported shot)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is StudioEvent.TriggerCapture -> takePhotoAction()
                is StudioEvent.OpenShotDetail -> onOpenShotDetail(event.shotId)
                is StudioEvent.HapticLockPulse -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    // Apply live exposure compensation changes to hardware camera
    LaunchedEffect(boundCamera, uiState.evIndex) {
        val cam = boundCamera ?: return@LaunchedEffect
        val state = cam.cameraInfo.exposureState
        if (state.isExposureCompensationSupported) {
            runCatching {
                cam.cameraControl.setExposureCompensationIndex(
                    uiState.evIndex.coerceIn(state.exposureCompensationRange.lower, state.exposureCompensationRange.upper)
                )
            }
        }
    }

    // Apply flash / torch option to ImageCapture & CameraControl
    LaunchedEffect(boundCamera, imageCapture, uiState.flashOption) {
        val capture = imageCapture
        val cam = boundCamera
        when (uiState.flashOption) {
            FlashOption.OFF -> {
                capture?.flashMode = ImageCapture.FLASH_MODE_OFF
                cam?.cameraControl?.enableTorch(false)
            }
            FlashOption.AUTO -> {
                capture?.flashMode = ImageCapture.FLASH_MODE_AUTO
                cam?.cameraControl?.enableTorch(false)
            }
            FlashOption.ON -> {
                capture?.flashMode = ImageCapture.FLASH_MODE_ON
                cam?.cameraControl?.enableTorch(false)
            }
            FlashOption.TORCH -> {
                capture?.flashMode = ImageCapture.FLASH_MODE_OFF
                cam?.cameraControl?.enableTorch(true)
            }
        }
    }

    if (!hasCameraPermission) {
        Box(modifier = Modifier.fillMaxSize()) {
            CameraPermissionHero(
                permanentlyDenied = permissionRequestedOnce,
                onRequestCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onOpenGallery = onOpenGallery
            )
            if (uiState.isAnalyzingImport) {
                AnalyzingScrim()
            }
        }
        return
    }

    // Live analyzer & single-thread executor cleaned up automatically
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val liveAnalyzer = remember {
        LiveFrameAnalyzer(
            getAnalysisMode = { latestMode },
            getGridMode = { latestGrid },
            isFrontCamera = { latestFront },
            onResult = { result -> viewModel.onLiveAnalysisUpdate(result) }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            liveAnalyzer.close()
            analysisExecutor.shutdown()
        }
    }

    // Bind CameraX whenever lensFacing changes
    val previewView = previewViewRef
    LaunchedEffect(previewView, uiState.isFrontCamera, lifecycleOwner) {
        if (previewView == null) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val analyzer = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                    .also { it.setAnalyzer(analysisExecutor, liveAnalyzer) }

                val desiredSelector = if (uiState.isFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val selector = when {
                    cameraProvider.hasCamera(desiredSelector) -> desiredSelector
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        viewModel.setCameraUnavailable(true)
                        return@runCatching
                    }
                }

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture,
                    analyzer
                )
                boundCamera = camera
                imageCapture = capture
                zoomRatio = 1f
                viewModel.setCameraUnavailable(false)

                val expState = camera.cameraInfo.exposureState
                if (expState.isExposureCompensationSupported) {
                    viewModel.updateExposureRange(
                        minIdx = expState.exposureCompensationRange.lower,
                        maxIdx = expState.exposureCompensationRange.upper,
                        step = expState.exposureCompensationStep.toFloat(),
                        currentIdx = expState.exposureCompensationIndex
                    )
                } else {
                    viewModel.updateExposureRange(0, 0, 0.33f, 0)
                }
            }.onFailure {
                viewModel.setCameraUnavailable(true)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Animate tap-to-focus ring fade
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            focusTapAlpha.snapTo(1f)
            delay(550L)
            focusTapAlpha.animateTo(0f, tween(350))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian)
    ) {
        // 1. Live CameraX PreviewView with pinch-zoom & tap-to-focus
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    previewViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boundCamera, previewViewRef) {
                    detectTapGestures { offset ->
                        focusTapOffset = offset
                        val pv = previewViewRef ?: return@detectTapGestures
                        val cam = boundCamera ?: return@detectTapGestures
                        val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(
                            point,
                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                        )
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cam.cameraControl.startFocusAndMetering(action)
                    }
                }
                .pointerInput(boundCamera) {
                    detectTransformGestures { _, _, zoom, _ ->
                        val cam = boundCamera ?: return@detectTransformGestures
                        val zState = cam.cameraInfo.zoomState.value ?: return@detectTransformGestures
                        val next = (zoomRatio * zoom).coerceIn(zState.minZoomRatio, zState.maxZoomRatio)
                        if (abs(next - zoomRatio) > 0.01f) {
                            zoomRatio = next
                            cam.cameraControl.setZoomRatio(next)
                        }
                    }
                }
        )

        // Subtle fallback notice if camera hardware unavailable (e.g. headless emulator)
        if (uiState.cameraUnavailable) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Obsidian.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.camera_unavailable),
                        style = MaterialTheme.typography.bodyLarge,
                        color = OpticalIvory
                    )
                    Spacer(Modifier.height(16.dp))
                    TextButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.background(AmberGold, RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = stringResource(R.string.permission_cta_pick_photo),
                            color = Obsidian,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 2. Real-time Rule of Thirds + ML Focal Point + Horizon Canvas Overlay
        CompositionOverlay(
            analysis = analysis,
            gridMode = uiState.gridMode,
            mlOverlayEnabled = settings.mlOverlayEnabled,
            showVectors = settings.showVectors,
            showHorizon = settings.showHorizon,
            focusTapOffset = focusTapOffset,
            focusTapAlpha = focusTapAlpha.value
        )

        // Top & bottom subtle gradient scrims so HUD stays razor-sharp in bright daylight
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Obsidian.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Obsidian.copy(alpha = 0.88f))
                    )
                )
        )

        // 3. Top HUD Bar + Framing Suggestion Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Shot Score Badge
                val scoreColor by animateColorAsState(
                    targetValue = when {
                        analysis.totalScore >= 82 -> EmeraldLock
                        analysis.totalScore >= 65 -> AmberGold
                        else -> CoralWarn
                    },
                    label = "score_color"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassPill,
                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("shot_score_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (analysis.isShotLocked) "LOCK" else "SCORE",
                            style = MaterialTheme.typography.labelSmall,
                            color = scoreColor
                        )
                        Text(
                            text = "${analysis.totalScore}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = OpticalIvory
                        )
                    }
                }

                // Horizon degree chip when available
                if (settings.showHorizon && analysis.horizon.isAvailable) {
                    val levelColor = if (analysis.horizon.isLevel) EmeraldLock else OpticalIvory
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassPill,
                        border = BorderStroke(1.dp, levelColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Straighten,
                                contentDescription = null,
                                tint = levelColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f°", analysis.horizon.rollDegrees),
                                style = MaterialTheme.typography.labelSmall,
                                color = levelColor
                            )
                        }
                    }
                }

                // Lighting Status toggle pill
                val lightAccent = statusAccentColor(analysis.lighting.status)
                Surface(
                    onClick = viewModel::toggleLightingPanel,
                    shape = RoundedCornerShape(14.dp),
                    color = if (uiState.isLightingPanelOpen) lightAccent.copy(alpha = 0.22f) else GlassPill,
                    border = BorderStroke(1.dp, lightAccent.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("lighting_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(lightAccent, CircleShape)
                        )
                        Text(
                            text = analysis.lighting.status.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = OpticalIvory
                        )
                    }
                }

                // Quick icon controls
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = viewModel::cycleGridMode,
                        modifier = Modifier.testTag("grid_mode_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.gridMode == GridMode.OFF) Icons.Rounded.GridOff else Icons.Rounded.Grid3x3,
                            contentDescription = stringResource(R.string.cd_grid_mode),
                            tint = if (uiState.gridMode == GridMode.OFF) MutedSilver else AmberGold,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = viewModel::toggleMlOverlay,
                        modifier = Modifier.testTag("toggle_ml_button")
                    ) {
                        Icon(
                            imageVector = if (settings.mlOverlayEnabled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = stringResource(R.string.cd_toggle_ml),
                            tint = if (settings.mlOverlayEnabled) OpticalIvory else MutedSilver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setSettingsSheetOpen(true) },
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = OpticalIvory,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Rule of Thirds live framing guidance pill
            val suggestion = analysis.framingSuggestion
            AnimatedVisibility(
                visible = settings.mlOverlayEnabled && suggestion != null && !uiState.isLightingPanelOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                if (suggestion != null) {
                    val accent = if (suggestion.isLocked) EmeraldLock else AmberGold
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = GlassPill,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("framing_suggestion_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = if (suggestion.isLocked) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = suggestion.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (suggestion.isLocked) EmeraldLock else OpticalIvory,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (uiState.gridMode != GridMode.OFF) {
                                Text(
                                    text = uiState.gridMode.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }
            }

            // Toast notification banner
            AnimatedVisibility(
                visible = uiState.toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.toastMessage?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldLock.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = Obsidian,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // 4. Bottom Studio Controls Stack
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Expandable Lighting Coach Panel
            LightingCoachPanel(
                visible = uiState.isLightingPanelOpen,
                lighting = analysis.lighting,
                evIndex = uiState.evIndex,
                evMinIndex = uiState.evMinIndex,
                evMaxIndex = uiState.evMaxIndex,
                evStep = uiState.evStep,
                supportsEv = uiState.supportsExposureCompensation,
                onEvIndexChange = viewModel::setEvIndex,
                onApplyEvDelta = viewModel::applySuggestedEvDelta,
                onResetEv = viewModel::resetEv,
                onDismiss = { viewModel.setLightingPanelOpen(false) },
                modifier = Modifier.padding(bottom = 10.dp)
            )

            // Compact live histogram + instant lighting recommendation row (when drawer is closed)
            if (!uiState.isLightingPanelOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactLightingRecommendationChip(
                        lighting = analysis.lighting,
                        supportsEv = uiState.supportsExposureCompensation,
                        onOpenDetails = { viewModel.setLightingPanelOpen(true) },
                        onApplyEv = { delta -> viewModel.applySuggestedEvDelta(delta) },
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.showHistogram) {
                        Surface(
                            onClick = { viewModel.setLightingPanelOpen(true) },
                            shape = RoundedCornerShape(12.dp),
                            color = GlassPill,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .width(88.dp)
                                .height(48.dp)
                                .testTag("mini_histogram")
                        ) {
                            LuminanceHistogram(
                                bins = analysis.lighting.histogramBins,
                                shadowCrushPct = analysis.lighting.shadowCrushPct,
                                highlightClipPct = analysis.lighting.highlightClipPct,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Lens / ML Mode Selector Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnalysisMode.entries.forEach { mode ->
                    val selected = uiState.analysisMode == mode
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) AmberGold.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { viewModel.setAnalysisMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("mode_tab_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) AmberGold else MutedSilver,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Primary Shutter & Hardware Controls Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Thumbnail Button
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassPill)
                        .border(1.5.dp, HairlineBorder, RoundedCornerShape(14.dp))
                        .clickable { onOpenGallery() }
                        .testTag("open_gallery_button")
                        .semantics { contentDescription = context.getString(R.string.cd_open_gallery) },
                    contentAlignment = Alignment.Center
                ) {
                    val latestShot = shots.firstOrNull()
                    if (latestShot != null) {
                        AsyncImage(
                            model = latestShot.uriString,
                            contentDescription = "Latest captured shot",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = OpticalIvory,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Flash Toggle
                IconButton(
                    onClick = viewModel::cycleFlashOption,
                    modifier = Modifier
                        .size(48.dp)
                        .background(GlassPill, CircleShape)
                        .testTag("flash_mode_button")
                ) {
                    val flashIcon = when (uiState.flashOption) {
                        FlashOption.OFF -> Icons.Rounded.FlashOff
                        FlashOption.AUTO -> Icons.Rounded.FlashAuto
                        FlashOption.ON -> Icons.Rounded.FlashOn
                        FlashOption.TORCH -> Icons.Rounded.FlashlightOn
                    }
                    Icon(
                        imageVector = flashIcon,
                        contentDescription = stringResource(R.string.cd_flash_mode),
                        tint = if (uiState.flashOption == FlashOption.OFF) OpticalIvory else AmberGold,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Pro Shutter Button with Animated Shot Score / Auto-Snap Ring
                ShutterButton(
                    score = analysis.totalScore,
                    isLocked = analysis.isShotLocked,
                    autoSnapProgress = uiState.autoCaptureProgress,
                    onClick = takePhotoAction
                )

                // Auto-Snap Quick Toggle
                IconButton(
                    onClick = {
                        viewModel.updateSettings { it.copy(autoCaptureEnabled = !it.autoCaptureEnabled) }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (settings.autoCaptureEnabled) EmeraldLock.copy(alpha = 0.24f) else GlassPill,
                            CircleShape
                        )
                        .border(
                            1.dp,
                            if (settings.autoCaptureEnabled) EmeraldLock else Color.Transparent,
                            CircleShape
                        )
                        .testTag("auto_snap_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = stringResource(R.string.cd_auto_capture),
                        tint = if (settings.autoCaptureEnabled) EmeraldLock else MutedSilver,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Camera Lens Flip
                IconButton(
                    onClick = viewModel::flipCamera,
                    modifier = Modifier
                        .size(52.dp)
                        .background(GlassPill, CircleShape)
                        .border(1.dp, HairlineBorder, CircleShape)
                        .testTag("flip_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_flip_camera),
                        tint = OpticalIvory,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // White shutter flash overlay
        if (shutterFlashAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OpticalIvory.copy(alpha = shutterFlashAlpha.value))
            )
        }

        // Analyzing static photo overlay
        if (uiState.isAnalyzingImport) {
            AnalyzingScrim()
        }

        // Settings & Composition Coach Modal Sheet
        if (uiState.isSettingsSheetOpen) {
            CoachSettingsSheet(
                settings = settings,
                gridMode = uiState.gridMode,
                onSelectGridMode = viewModel::setGridMode,
                onUpdateSettings = viewModel::updateSettings,
                onPickPhoto = {
                    viewModel.setSettingsSheetOpen(false)
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDismiss = { viewModel.setSettingsSheetOpen(false) }
            )
        }
    }
}

@Composable
private fun ShutterButton(
    score: Int,
    isLocked: Boolean,
    autoSnapProgress: Float,
    onClick: () -> Unit
) {
    val sweep by animateFloatAsState(
        targetValue = if (autoSnapProgress > 0f) autoSnapProgress * 360f else (score / 100f) * 360f,
        animationSpec = tween(durationMillis = 160),
        label = "shutter_sweep"
    )
    val ringColor by animateColorAsState(
        targetValue = when {
            autoSnapProgress > 0f || isLocked -> EmeraldLock
            score >= 65 -> AmberGold
            else -> OpticalIvory.copy(alpha = 0.65f)
        },
        label = "shutter_ring_color"
    )
    val desc = stringResource(R.string.cd_shutter)

    Box(
        modifier = Modifier
            .size(80.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("shutter_button")
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.dp.toPx()
            drawCircle(
                color = OpticalIvory.copy(alpha = 0.22f),
                style = Stroke(width = strokePx)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Box(
            modifier = Modifier
                .size(62.dp)
                .background(
                    if (isLocked) EmeraldLock else OpticalIvory,
                    CircleShape
                )
        )
    }
}

@Composable
fun AnalyzingScrim() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = GlassPill,
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = AmberGold, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.gallery_analyzing),
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalIvory
                )
            }
        }
    }
}

private fun capturePhotoToMediaStore(
    context: Context,
    imageCapture: ImageCapture,
    onSaved: (Uri) -> Unit,
    onError: () -> Unit
) {
    val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val contentValues = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "FrameLab_$name")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FrameLab")
        }
    }

    val outputOptions = ImageCapture.OutputFileOptions.Builder(
        context.contentResolver,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        contentValues
    ).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val savedUri = outputFileResults.savedUri
                if (savedUri != null) {
                    onSaved(savedUri)
                } else {
                    onError()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                onError()
            }
        }
    )
}

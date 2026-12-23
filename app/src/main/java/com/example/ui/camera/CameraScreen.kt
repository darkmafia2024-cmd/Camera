package com.example.ui.camera

import android.content.Context
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.compose.rememberAsyncImagePainter
import coil.decode.VideoFrameDecoder
import com.example.R
import com.example.camera.AiOperatingMode
import com.example.camera.AspectRatioOption
import com.example.camera.CameraMode
import com.example.camera.FlashMode
import com.example.camera.HdrMode
import com.example.camera.ProcessingStyle
import com.example.storage.MediaStorageManager
import com.example.ui.components.CameraGridOverlay
import com.example.ui.components.CompactEvSliderBar
import com.example.ui.components.FaceDetectionOverlay
import com.example.ui.components.FocusReticle
import com.example.ui.components.LuminanceHistogram
import com.example.ui.components.ModeSelectorCarousel
import com.example.ui.components.OnlineAiAnalysisSheet
import com.example.ui.components.ProControlsPanel
import com.example.ui.components.ShutterButton
import com.example.ui.components.ZoomPillBar
import com.example.ui.theme.CameraBlack
import com.example.ui.theme.CameraOnDark
import com.example.ui.theme.CameraOnDarkMuted
import com.example.ui.theme.GlassPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.PixelAmber
import com.example.ui.theme.PixelBlue
import com.example.ui.theme.RecordRed
import com.example.ui.theme.SuccessGreen
import com.example.utils.PermissionManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(PermissionManager.hasCameraPermission(context))
    }
    var hasAudioPermission by remember {
        mutableStateOf(PermissionManager.hasAudioPermission(context))
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        viewModel.startRecording(withAudio = granted)
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(PermissionManager.CAMERA_PERMISSION)
        }
    }

    // Refresh thumbnail and permission state on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = PermissionManager.hasCameraPermission(context)
                hasAudioPermission = PermissionManager.hasAudioPermission(context)
                viewModel.refreshLatestThumbnail()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onGrantClick = {
                cameraPermissionLauncher.launch(PermissionManager.CAMERA_PERMISSION)
            },
            onOpenSettingsClick = { PermissionManager.openAppSettings(context) }
        )
        return
    }

    val availableModes = remember(uiState.capabilities) {
        CameraMode.entries.filter { mode ->
            if (mode == CameraMode.SLOW_MO) uiState.capabilities.hasAnySlowMotion else true
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val videoImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CameraBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. TOP GLASS CONTROL BAR
            TopCameraBar(
                uiState = uiState,
                onCycleFlash = viewModel::cycleFlash,
                onToggleAspect = viewModel::toggleAspectRatio,
                onCycleTimer = viewModel::cycleTimer,
                onCycleGrid = viewModel::cycleGrid,
                onOpenStylePicker = { viewModel.toggleStylePicker(true) },
                onOpenSettings = onOpenSettings
            )

            // 2. LIVE VIEWFINDER CONTAINER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ObsidianBg)
                    .pointerInput(uiState.zoomRatio, uiState.minZoom, uiState.maxZoom) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                viewModel.setZoom(uiState.zoomRatio * zoomChange)
                            }
                        }
                    }
                    .pointerInput(previewViewRef) {
                        detectTapGestures { offset ->
                            previewViewRef?.let { pv ->
                                viewModel.tapToFocus(pv, offset.x, offset.y)
                            }
                        }
                    }
            ) {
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
                            viewModel.attachCamera(lifecycleOwner, this)
                        }
                    },
                    update = { pv ->
                        if (previewViewRef !== pv) {
                            previewViewRef = pv
                            viewModel.attachCamera(lifecycleOwner, pv)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Grid & Face overlays
                CameraGridOverlay(gridMode = uiState.settings.gridMode)
                FaceDetectionOverlay(faces = uiState.faceBoxes)

                // Tap-to-focus reticle
                uiState.focusPoint?.let { (fx, fy) ->
                    FocusReticle(x = fx, y = fy)
                }

                // Shutter flash pulse
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.showShutterFlash,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.65f))
                    )
                }

                // Top inside-viewfinder HUD badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (uiState.isRecording) {
                            RecordingTimerBadge(durationMs = uiState.recordingDurationMs)
                        } else {
                            // Live AI Scene Pill (tap for Online AI coach when enabled)
                            AiScenePill(
                                label = uiState.sceneAnalysis.sceneLabel,
                                isOnlineEnabled = uiState.settings.aiMode == AiOperatingMode.ONLINE &&
                                    uiState.settings.onlineAiConsentGiven,
                                onClick = viewModel::runOnlineAiSceneCoach
                            )
                        }
                        if (uiState.activeExtensionLabel != null) {
                            SmallHudBadge(
                                text = uiState.activeExtensionLabel!!,
                                accent = PixelBlue
                            )
                        }
                        if (uiState.cameraMode.isVideo) {
                            SmallHudBadge(
                                text = "${uiState.settings.videoQuality.shortLabel} · ${uiState.settings.videoFps} FPS",
                                accent = PixelAmber
                            )
                        }
                    }

                    // Live luminance histogram in Pro Mode
                    if (uiState.cameraMode == CameraMode.PRO && uiState.settings.showHistogramInPro) {
                        LuminanceHistogram(bins = uiState.sceneAnalysis.histogramBins)
                    }
                }

                // Timer Countdown
                if (uiState.timerCountdown > 0) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CameraBlack.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = uiState.timerCountdown.toString(),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 92.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PixelAmber
                        )
                    }
                }

                // Capture progress overlay (Night Sight / HDR+ / Stitching)
                uiState.captureProgressLabel?.let { label ->
                    Surface(
                        color = GlassPill,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .border(1.dp, PixelAmber.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = PixelAmber,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CameraOnDark
                            )
                        }
                    }
                }

                // Bottom inside-viewfinder controls (Zoom / EV / Panorama bar / Pro Panel)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, CameraBlack.copy(alpha = 0.58f))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Status toast / error banner
                    uiState.statusBanner?.let { banner ->
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(16.dp))
                        ) {
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.bodySmall,
                                color = PixelAmber,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    uiState.errorMessage?.let { err ->
                        Surface(
                            color = RecordRed.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.clickable { viewModel.clearError() }
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Panorama guided strip progress
                    if (uiState.cameraMode == CameraMode.PANORAMA && uiState.isPanoramaActive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(GlassPill)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "PANO ${uiState.panoramaFrameCount}/5",
                                style = MaterialTheme.typography.labelMedium,
                                color = PixelAmber
                            )
                            IconButton(onClick = viewModel::cancelPanorama) {
                                Icon(Icons.Outlined.Close, "Cancel panorama", tint = CameraOnDark)
                            }
                            IconButton(onClick = viewModel::finishPanorama) {
                                Icon(Icons.Outlined.Check, "Finish panorama", tint = SuccessGreen)
                            }
                        }
                    }

                    // Pro Mode manual deck OR compact EV slider + Zoom pill
                    if (uiState.cameraMode == CameraMode.PRO) {
                        ProControlsPanel(
                            lens = uiState.capabilities.activeLens,
                            proSettings = uiState.proSettings,
                            exposureIndex = uiState.exposureIndex,
                            exposureMin = uiState.exposureMin,
                            exposureMax = uiState.exposureMax,
                            exposureStep = uiState.exposureStep,
                            onUpdatePro = viewModel::updateProSettings,
                            onExposureChange = viewModel::setExposureIndex,
                            onReset = viewModel::resetProSettings
                        )
                    } else if (uiState.focusPoint != null) {
                        CompactEvSliderBar(
                            exposureIndex = uiState.exposureIndex,
                            exposureMin = uiState.exposureMin,
                            exposureMax = uiState.exposureMax,
                            exposureStep = uiState.exposureStep,
                            onExposureChange = viewModel::setExposureIndex,
                            modifier = Modifier.fillMaxWidth(0.78f)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZoomPillBar(
                            currentZoom = uiState.zoomRatio,
                            minZoom = uiState.minZoom,
                            maxZoom = uiState.maxZoom,
                            onSelectZoom = viewModel::setZoom
                        )

                        // Processing style chip
                        Surface(
                            color = GlassPill,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(24.dp))
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { viewModel.toggleStylePicker(true) }
                                .testTag("style_picker_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Processing style",
                                    tint = PixelAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = uiState.settings.processingStyle.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CameraOnDark
                                )
                            }
                        }
                    }
                }
            }

            // 3. BOTTOM MODE CAROUSEL + SHUTTER DECK
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CameraBlack)
                    .padding(top = 6.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ModeSelectorCarousel(
                    modes = availableModes,
                    selectedMode = uiState.cameraMode,
                    onSelectMode = viewModel::selectMode
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Latest Gallery Thumbnail
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(ObsidianSurfaceVariant)
                            .border(1.5.dp, CameraOnDark.copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onOpenGallery)
                            .testTag("gallery_thumbnail_button")
                    ) {
                        val thumb = uiState.latestThumbnailItem
                        if (thumb != null) {
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = thumb.uri,
                                    imageLoader = videoImageLoader
                                ),
                                contentDescription = stringResource(R.string.action_open_gallery),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = stringResource(R.string.action_open_gallery),
                                tint = CameraOnDarkMuted,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Primary Shutter Button
                    ShutterButton(
                        mode = uiState.cameraMode,
                        isRecording = uiState.isRecording,
                        isCapturing = uiState.isCapturing,
                        onClick = {
                            viewModel.onShutterPressed(
                                hasAudioPermission = hasAudioPermission,
                                requestAudioPermission = {
                                    audioPermissionLauncher.launch(PermissionManager.AUDIO_PERMISSION)
                                }
                            )
                        }
                    )

                    // Switch Camera Button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(ObsidianSurfaceVariant)
                            .border(1.dp, ObsidianOutlineSubtle, CircleShape)
                            .clickable(onClick = viewModel::switchCamera)
                            .testTag("switch_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cameraswitch,
                            contentDescription = stringResource(R.string.action_switch_camera),
                            tint = CameraOnDark,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }

    // Processing Style Bottom Sheet
    if (uiState.showStylePicker) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.toggleStylePicker(false) },
            containerColor = ObsidianSurface,
            contentColor = CameraOnDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Color Science & Processing",
                    style = MaterialTheme.typography.headlineSmall,
                    color = CameraOnDark
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pixel + iPhone hybrid tone pipeline applied to every capture",
                    style = MaterialTheme.typography.bodySmall,
                    color = CameraOnDarkMuted
                )
                Spacer(modifier = Modifier.height(14.dp))
                ProcessingStyle.entries.forEach { style ->
                    val selected = style == uiState.settings.processingStyle
                    Surface(
                        color = if (selected) PixelAmber.copy(alpha = 0.14f) else ObsidianSurfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .border(
                                1.dp,
                                if (selected) PixelAmber else ObsidianOutlineSubtle,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { viewModel.selectProcessingStyle(style) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) PixelAmber else CameraOnDark
                                )
                                Text(
                                    text = style.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CameraOnDarkMuted
                                )
                            }
                            if (selected) {
                                Icon(Icons.Outlined.Check, null, tint = PixelAmber)
                            }
                        }
                    }
                }
            }
        }
    }

    // Online AI Scene Coach Modal Sheet
    if (uiState.showOnlineAiSheet) {
        OnlineAiAnalysisSheet(
            state = uiState.onlineAiState,
            onDismiss = viewModel::dismissOnlineAiSheet,
            onRetry = viewModel::runOnlineAiSceneCoach
        )
    }
}

@Composable
private fun TopCameraBar(
    uiState: CameraUiState,
    onCycleFlash: () -> Unit,
    onToggleAspect: () -> Unit,
    onCycleTimer: () -> Unit,
    onCycleGrid: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onCycleFlash,
            modifier = Modifier.testTag("flash_button")
        ) {
            val icon = when (uiState.settings.flashMode) {
                FlashMode.OFF -> Icons.Outlined.FlashOff
                FlashMode.AUTO -> Icons.Outlined.FlashAuto
                FlashMode.ON -> Icons.Outlined.FlashOn
                FlashMode.TORCH -> Icons.Outlined.FlashlightOn
            }
            val tint = if (uiState.settings.flashMode == FlashMode.OFF) CameraOnDarkMuted else PixelAmber
            Icon(icon, "Flash ${uiState.settings.flashMode.label}", tint = tint)
        }

        // Aspect ratio chip
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianSurfaceVariant.copy(alpha = 0.7f))
                .clickable(onClick = onToggleAspect)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("aspect_button")
        ) {
            Text(
                text = uiState.settings.aspectRatio.label,
                style = MaterialTheme.typography.labelMedium,
                color = CameraOnDark
            )
        }

        // HDR Badge
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (uiState.settings.hdrMode == HdrMode.OFF) Color.Transparent
                    else PixelBlue.copy(alpha = 0.16f)
                )
                .clickable(onClick = onOpenStylePicker)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = when (uiState.settings.hdrMode) {
                    HdrMode.OFF -> "HDR OFF"
                    HdrMode.AUTO -> "HDR"
                    HdrMode.HDR_PLUS -> "HDR+"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (uiState.settings.hdrMode == HdrMode.OFF) CameraOnDarkMuted else PixelBlue
            )
        }

        IconButton(onClick = onCycleTimer, modifier = Modifier.testTag("timer_button")) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.Timer,
                    "Timer ${uiState.settings.timerSeconds}s",
                    tint = if (uiState.settings.timerSeconds > 0) PixelAmber else CameraOnDarkMuted
                )
                if (uiState.settings.timerSeconds > 0) {
                    Text(
                        text = "${uiState.settings.timerSeconds}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PixelAmber,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .background(CameraBlack, CircleShape)
                    )
                }
            }
        }

        IconButton(onClick = onCycleGrid, modifier = Modifier.testTag("grid_button")) {
            Icon(
                Icons.Outlined.GridOn,
                "Grid ${uiState.settings.gridMode.label}",
                tint = if (uiState.settings.gridMode == com.example.camera.GridMode.OFF) {
                    CameraOnDarkMuted
                } else PixelAmber
            )
        }

        IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("settings_button")) {
            Icon(
                Icons.Outlined.Settings,
                stringResource(R.string.action_open_settings),
                tint = CameraOnDark
            )
        }
    }
}

@Composable
private fun AiScenePill(
    label: String,
    isOnlineEnabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = GlassPill,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .border(
                1.dp,
                if (isOnlineEnabled) PixelBlue.copy(alpha = 0.65f) else ObsidianOutlineSubtle,
                RoundedCornerShape(20.dp)
            )
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("ai_scene_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = "AI Scene Analysis",
                tint = if (isOnlineEnabled) PixelBlue else PixelAmber,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isOnlineEnabled) "$label · AI" else label,
                style = MaterialTheme.typography.labelMedium,
                color = CameraOnDark
            )
        }
    }
}

@Composable
private fun RecordingTimerBadge(durationMs: Long) {
    Surface(
        color = RecordRed.copy(alpha = 0.9f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(Color.White, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = MediaStorageManager.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}

@Composable
private fun SmallHudBadge(text: String, accent: Color) {
    Surface(
        color = GlassPill,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CameraPermissionGate(
    onGrantClick: () -> Unit,
    onOpenSettingsClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = ObsidianSurfaceVariant,
            shape = CircleShape,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = null,
                    tint = PixelAmber,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.permission_camera_title),
            style = MaterialTheme.typography.headlineSmall,
            color = CameraOnDark,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_camera_body),
            style = MaterialTheme.typography.bodyMedium,
            color = CameraOnDarkMuted,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onGrantClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = PixelAmber,
                contentColor = CameraBlack
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("grant_camera_permission_button")
        ) {
            Text(stringResource(R.string.permission_grant), fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onOpenSettingsClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(stringResource(R.string.permission_open_settings), color = CameraOnDark)
        }
    }
}

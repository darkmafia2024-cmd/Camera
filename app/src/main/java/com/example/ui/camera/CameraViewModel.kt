package com.example.ui.camera

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.camera.extensions.ExtensionMode
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.ai.OfflineAiEngine
import com.example.ai.OnlineAiEngine
import com.example.camera.AiOperatingMode
import com.example.camera.AspectRatioOption
import com.example.camera.Camera2CapabilityDetector
import com.example.camera.CameraController
import com.example.camera.CameraMode
import com.example.camera.CameraSettings
import com.example.camera.DeviceCameraCapabilities
import com.example.camera.FaceOverlayBox
import com.example.camera.FlashMode
import com.example.camera.GridMode
import com.example.camera.HdrMode
import com.example.camera.LensCapability
import com.example.camera.NightModeSetting
import com.example.camera.OfflineSceneAnalysis
import com.example.camera.OnlineAiUiState
import com.example.camera.ProManualSettings
import com.example.camera.ProcessingStyle
import com.example.camera.VideoQualityOption
import com.example.processing.ImageProcessingEngine
import com.example.storage.GalleryMediaItem
import com.example.storage.MediaStorageManager
import com.example.storage.SettingsRepository
import com.example.utils.HapticAndSoundUtils
import com.example.utils.PermissionManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CameraUiState(
    val isCameraInitialized: Boolean = false,
    val isCameraReady: Boolean = false,
    val cameraMode: CameraMode = CameraMode.PHOTO,
    val isFrontCamera: Boolean = false,
    val activeLensId: String? = null,
    val capabilities: DeviceCameraCapabilities = DeviceCameraCapabilities(),
    val settings: CameraSettings = CameraSettings(),
    val proSettings: ProManualSettings = ProManualSettings(),
    val activeExtensionLabel: String? = null,
    val zoomRatio: Float = 1f,
    val minZoom: Float = 1f,
    val maxZoom: Float = 8f,
    val exposureIndex: Int = 0,
    val exposureMin: Int = -6,
    val exposureMax: Int = 6,
    val exposureStep: Float = 1f / 3f,
    val isCapturing: Boolean = false,
    val captureProgressLabel: String? = null,
    val showShutterFlash: Boolean = false,
    val timerCountdown: Int = 0,
    val isRecording: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val sceneAnalysis: OfflineSceneAnalysis = OfflineSceneAnalysis(),
    val faceBoxes: List<FaceOverlayBox> = emptyList(),
    val latestThumbnailItem: GalleryMediaItem? = null,
    val panoramaFrameCount: Int = 0,
    val isPanoramaActive: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val onlineAiState: OnlineAiUiState = OnlineAiUiState.Idle,
    val showOnlineAiSheet: Boolean = false,
    val showQuickSettingsSheet: Boolean = false,
    val showStylePicker: Boolean = false,
    val focusPoint: Pair<Float, Float>? = null
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val storageManager = MediaStorageManager(appContext)
    val settingsRepository = SettingsRepository(appContext)
    private val capabilityDetector = Camera2CapabilityDetector(appContext)
    private val offlineAiEngine = OfflineAiEngine()
    private val onlineAiEngine = OnlineAiEngine()
    private val imageProcessor = ImageProcessingEngine()
    private val hapticAndSound = HapticAndSoundUtils(appContext)
    private val cameraController = CameraController(appContext, storageManager, offlineAiEngine)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val panoramaFrames = mutableListOf<Bitmap>()
    private var timerJob: Job? = null
    private var timeLapseJob: Job? = null
    private var lastLifecycleOwner: LifecycleOwner? = null
    private var lastPreviewView: PreviewView? = null

    init {
        val detected = capabilityDetector.detectAll()
        _uiState.update {
            it.copy(
                capabilities = detected,
                activeLensId = detected.activeLens?.cameraId
            )
        }

        cameraController.onSceneAnalysis = { stats, boxes ->
            _uiState.update { it.copy(sceneAnalysis = stats, faceBoxes = boxes) }
        }
        cameraController.onZoomStateChanged = { ratio, min, max ->
            _uiState.update { it.copy(zoomRatio = ratio, minZoom = min, maxZoom = max) }
        }
        cameraController.onExposureRangeReady = { min, max, step ->
            _uiState.update {
                it.copy(exposureMin = min, exposureMax = max, exposureStep = step)
            }
        }

        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                val prev = _uiState.value.settings
                _uiState.update { it.copy(settings = s) }
                if (prev.flashMode != s.flashMode) {
                    cameraController.applyFlashAndTorch(s.flashMode, _uiState.value.cameraMode.isVideo)
                }
            }
        }

        refreshLatestThumbnail()

        viewModelScope.launch {
            val ok = cameraController.initialize()
            if (ok) {
                val (hdr, night, bokeh) = cameraController.checkHardwareExtensions(false)
                _uiState.update { state ->
                    val updatedActive = state.capabilities.activeLens?.copy(
                        supportsHardwareHdr = hdr,
                        supportsHardwareNight = night,
                        supportsHardwareBokeh = bokeh
                    )
                    state.copy(
                        isCameraInitialized = true,
                        capabilities = state.capabilities.copy(activeLens = updatedActive)
                    )
                }
                lastLifecycleOwner?.let { lo ->
                    lastPreviewView?.let { pv -> rebind(lo, pv) }
                }
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Could not initialize camera hardware.")
                }
            }
        }
    }

    fun attachCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        lastLifecycleOwner = lifecycleOwner
        lastPreviewView = previewView
        if (_uiState.value.isCameraInitialized) {
            rebind(lifecycleOwner, previewView)
        }
    }

    private fun rebind(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val state = _uiState.value
        val result = cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            mode = state.cameraMode,
            settings = state.settings,
            isFront = state.isFrontCamera,
            targetLensId = state.activeLensId,
            proSettings = state.proSettings
        )
        result.onSuccess { extMode ->
            val extLabel = when (extMode) {
                ExtensionMode.HDR -> "HW HDR"
                ExtensionMode.NIGHT -> "HW Night"
                ExtensionMode.BOKEH -> "HW Bokeh"
                else -> null
            }
            _uiState.update {
                it.copy(
                    isCameraReady = true,
                    activeExtensionLabel = extLabel,
                    errorMessage = null
                )
            }
        }.onFailure { err ->
            Log.e(TAG, "Bind failed", err)
            _uiState.update {
                it.copy(
                    isCameraReady = false,
                    errorMessage = err.localizedMessage ?: "Failed to open camera stream."
                )
            }
        }
    }

    fun selectMode(mode: CameraMode) {
        if (_uiState.value.isRecording || _uiState.value.isCapturing) return
        if (mode == CameraMode.SLOW_MO && !_uiState.value.capabilities.supportsMode(mode)) {
            showBanner("Slow Motion (120+ fps) is not supported by this sensor")
            return
        }
        cancelPanorama()
        hapticAndSound.vibrateClick(strong = false)
        _uiState.update { it.copy(cameraMode = mode, exposureIndex = 0) }
        lastLifecycleOwner?.let { lo -> lastPreviewView?.let { pv -> rebind(lo, pv) } }
    }

    fun switchCamera() {
        if (_uiState.value.isRecording || _uiState.value.isCapturing) return
        hapticAndSound.vibrateClick(strong = false)
        val nextFront = !_uiState.value.isFrontCamera
        val caps = _uiState.value.capabilities
        val nextLens = if (nextFront) caps.frontLenses.firstOrNull() else caps.backLenses.firstOrNull {
            it.zoomBadgeLabel == "1×"
        } ?: caps.backLenses.firstOrNull()
        val (hdr, night, bokeh) = cameraController.checkHardwareExtensions(nextFront)
        _uiState.update {
            it.copy(
                isFrontCamera = nextFront,
                activeLensId = nextLens?.cameraId,
                zoomRatio = 1f,
                exposureIndex = 0,
                proSettings = ProManualSettings(),
                capabilities = caps.copy(
                    activeLens = nextLens?.copy(
                        supportsHardwareHdr = hdr,
                        supportsHardwareNight = night,
                        supportsHardwareBokeh = bokeh
                    )
                )
            )
        }
        lastLifecycleOwner?.let { lo -> lastPreviewView?.let { pv -> rebind(lo, pv) } }
    }

    fun selectLens(lens: LensCapability) {
        if (_uiState.value.isRecording || _uiState.value.isCapturing) return
        hapticAndSound.vibrateClick(strong = false)
        _uiState.update {
            it.copy(
                isFrontCamera = lens.isFront,
                activeLensId = lens.cameraId,
                zoomRatio = 1f,
                capabilities = it.capabilities.copy(activeLens = lens)
            )
        }
        lastLifecycleOwner?.let { lo -> lastPreviewView?.let { pv -> rebind(lo, pv) } }
    }

    fun setZoom(ratio: Float) {
        cameraController.setZoomRatio(ratio)
    }

    fun setExposureIndex(index: Int) {
        _uiState.update { it.copy(exposureIndex = index) }
        cameraController.setExposureCompensationIndex(index)
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        _uiState.update { it.copy(focusPoint = x to y) }
        cameraController.tapToFocus(previewView, x, y)
        hapticAndSound.playFocusTick(_uiState.value.settings.shutterSoundEnabled)
        viewModelScope.launch {
            delay(1600L)
            _uiState.update {
                if (it.focusPoint == x to y) it.copy(focusPoint = null) else it
            }
        }
    }

    fun cycleFlash() {
        val next = when (_uiState.value.settings.flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.TORCH
            FlashMode.TORCH -> FlashMode.OFF
        }
        viewModelScope.launch {
            settingsRepository.update { it.copy(flashMode = next) }
        }
        showBanner("Flash: ${next.label}")
    }

    fun cycleTimer() {
        val next = when (_uiState.value.settings.timerSeconds) {
            0 -> 3
            3 -> 10
            else -> 0
        }
        viewModelScope.launch { settingsRepository.update { it.copy(timerSeconds = next) } }
        showBanner(if (next == 0) "Timer Off" else "Timer: ${next}s")
    }

    fun cycleGrid() {
        val next = when (_uiState.value.settings.gridMode) {
            GridMode.OFF -> GridMode.RULE_OF_THIRDS
            GridMode.RULE_OF_THIRDS -> GridMode.GOLDEN_RATIO
            GridMode.GOLDEN_RATIO -> GridMode.LEVEL
            GridMode.LEVEL -> GridMode.OFF
        }
        viewModelScope.launch { settingsRepository.update { it.copy(gridMode = next) } }
    }

    fun toggleAspectRatio() {
        val next = if (_uiState.value.settings.aspectRatio == AspectRatioOption.RATIO_4_3) {
            AspectRatioOption.RATIO_16_9
        } else {
            AspectRatioOption.RATIO_4_3
        }
        viewModelScope.launch { settingsRepository.update { it.copy(aspectRatio = next) } }
        lastLifecycleOwner?.let { lo -> lastPreviewView?.let { pv -> rebind(lo, pv) } }
    }

    fun selectProcessingStyle(style: ProcessingStyle) {
        viewModelScope.launch { settingsRepository.update { it.copy(processingStyle = style) } }
        _uiState.update { it.copy(showStylePicker = false) }
        showBanner("Style: ${style.label}")
    }

    fun toggleStylePicker(show: Boolean) {
        _uiState.update { it.copy(showStylePicker = show) }
    }

    fun toggleQuickSettings(show: Boolean) {
        _uiState.update { it.copy(showQuickSettingsSheet = show) }
    }

    fun updateProSettings(transform: (ProManualSettings) -> ProManualSettings) {
        val next = transform(_uiState.value.proSettings)
        _uiState.update { it.copy(proSettings = next) }
        cameraController.applyProManualSettings(next)
    }

    fun resetProSettings() {
        val defaults = ProManualSettings()
        _uiState.update { it.copy(proSettings = defaults, exposureIndex = 0) }
        cameraController.resetProManualSettings()
        cameraController.setExposureCompensationIndex(0)
        showBanner("Pro controls reset to Auto")
    }

    fun updateSettings(transform: (CameraSettings) -> CameraSettings) {
        viewModelScope.launch {
            settingsRepository.update(transform)
            lastLifecycleOwner?.let { lo ->
                lastPreviewView?.let { pv ->
                    val mode = _uiState.value.cameraMode
                    if (mode.isVideo) rebind(lo, pv)
                }
            }
        }
    }

    fun onShutterPressed(hasAudioPermission: Boolean, requestAudioPermission: () -> Unit) {
        val state = _uiState.value
        if (state.isCapturing && state.cameraMode != CameraMode.PANORAMA) return

        when {
            state.cameraMode == CameraMode.PANORAMA -> handlePanoramaShutter()
            state.cameraMode.isVideo -> {
                if (state.isRecording) {
                    stopRecording()
                } else {
                    val wantAudio = state.settings.recordAudio && state.cameraMode != CameraMode.TIME_LAPSE
                    if (wantAudio && !hasAudioPermission) {
                        requestAudioPermission()
                    } else {
                        startRecording(withAudio = wantAudio && hasAudioPermission)
                    }
                }
            }
            else -> {
                val timer = state.settings.timerSeconds
                if (timer > 0) {
                    startTimerCapture(timer)
                } else {
                    executePhotoCapture()
                }
            }
        }
    }

    private fun startTimerCapture(seconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (s in seconds downTo 1) {
                _uiState.update { it.copy(timerCountdown = s) }
                hapticAndSound.vibrateClick(strong = false)
                delay(1000L)
            }
            _uiState.update { it.copy(timerCountdown = 0) }
            executePhotoCapture()
        }
    }

    private fun executePhotoCapture() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCapturing = true,
                    captureProgressLabel = when (state.cameraMode) {
                        CameraMode.NIGHT -> "Hold steady — capturing multi-frame Night…"
                        CameraMode.PORTRAIT -> "Capturing Portrait depth…"
                        else -> if (state.settings.hdrMode == HdrMode.HDR_PLUS) "Capturing HDR+ burst…" else "Processing…"
                    }
                )
            }
            triggerShutterFlash()
            hapticAndSound.playShutter(state.settings.shutterSoundEnabled)

            val result = runCatching {
                val mode = state.cameraMode
                val settings = state.settings
                val shouldRunHdrBurst = mode == CameraMode.PHOTO &&
                    settings.hdrMode == HdrMode.HDR_PLUS &&
                    state.activeExtensionLabel == null
                val shouldRunNightBurst = mode == CameraMode.NIGHT &&
                    settings.nightModeSetting != NightModeSetting.OFF &&
                    state.activeExtensionLabel == null

                var sourceExifBytes: ByteArray? = null
                val baseBitmap: Bitmap

                if (shouldRunNightBurst) {
                    val burst = cameraController.captureBracketedBurst(
                        evOffsets = listOf(0, 1, 2, 0),
                        baseEvIndex = state.exposureIndex,
                        mirrorFront = settings.mirrorFrontCamera
                    ) { done, total ->
                        _uiState.update {
                            it.copy(captureProgressLabel = "Night Sight $done/$total — hold steady")
                        }
                    }.getOrThrow()
                    sourceExifBytes = burst.firstOrNull()?.rawJpegBytes
                    _uiState.update { it.copy(captureProgressLabel = "Aligning & denoising…") }
                    baseBitmap = imageProcessor.mergeHdrFrames(
                        frames = burst.map { it.bitmap },
                        isNightMode = true
                    )
                    burst.forEach { if (it.bitmap !== baseBitmap) it.bitmap.recycle() }
                } else if (shouldRunHdrBurst) {
                    val burst = cameraController.captureBracketedBurst(
                        evOffsets = listOf(-2, 0, 2),
                        baseEvIndex = state.exposureIndex,
                        mirrorFront = settings.mirrorFrontCamera
                    ) { done, total ->
                        _uiState.update {
                            it.copy(captureProgressLabel = "HDR+ frame $done/$total")
                        }
                    }.getOrThrow()
                    sourceExifBytes = burst.getOrNull(1)?.rawJpegBytes ?: burst.firstOrNull()?.rawJpegBytes
                    _uiState.update { it.copy(captureProgressLabel = "Fusing dynamic range…") }
                    baseBitmap = imageProcessor.mergeHdrFrames(
                        frames = burst.map { it.bitmap },
                        isNightMode = false
                    )
                    burst.forEach { if (it.bitmap !== baseBitmap) it.bitmap.recycle() }
                } else {
                    val single = cameraController.captureSingleFrame(
                        mirrorFront = settings.mirrorFrontCamera
                    ).getOrThrow()
                    sourceExifBytes = single.rawJpegBytes
                    baseBitmap = single.bitmap
                }

                // Aspect crop only if 16:9 was selected and sensor delivered 4:3
                val cropped = if (settings.aspectRatio == AspectRatioOption.RATIO_16_9) {
                    val isPortrait = baseBitmap.height > baseBitmap.width
                    val targetRatio = if (isPortrait) 9f / 16f else 16f / 9f
                    ImageProcessingEngine.cropToAspect(baseBitmap, targetRatio)
                } else baseBitmap
                if (cropped !== baseBitmap) baseBitmap.recycle()

                // Apply Pixel + iPhone hybrid processing pipeline
                val effectiveStyle = if (mode == CameraMode.PORTRAIT) {
                    ProcessingStyle.PORTRAIT_NATURAL
                } else {
                    settings.processingStyle
                }
                val isNightDenoise = mode == CameraMode.NIGHT || state.sceneAnalysis.isLowLight
                val shadowLift = if (mode == CameraMode.NIGHT) 0.14f else 0f
                val highlightComp = if (state.sceneAnalysis.isHighContrastHdr) 0.10f else 0f

                val processed = imageProcessor.applyHybridPipeline(
                    source = cropped,
                    style = effectiveStyle,
                    applyDenoise = isNightDenoise,
                    shadowLift = shadowLift,
                    highlightCompress = highlightComp
                )
                if (processed !== cropped) cropped.recycle()

                // Apply real ML Kit Portrait Bokeh when in Portrait mode (unless HW bokeh handled it)
                val finalBitmap = if (mode == CameraMode.PORTRAIT && state.activeExtensionLabel != "HW Bokeh") {
                    _uiState.update { it.copy(captureProgressLabel = "Refining portrait depth…") }
                    val (bokeh, applied) = imageProcessor.applyPortraitBokeh(processed, blurStrength = 0.65f)
                    if (applied && bokeh !== processed) processed.recycle()
                    bokeh
                } else processed

                val prefix = when (mode) {
                    CameraMode.NIGHT -> "NIGHT"
                    CameraMode.PORTRAIT -> "PORTRAIT"
                    CameraMode.PRO -> "PRO"
                    else -> "IMG"
                }
                val savedUri = storageManager.saveBitmapToGallery(
                    bitmap = finalBitmap,
                    prefix = prefix,
                    processingTag = effectiveStyle.name,
                    quality = 96,
                    exifSourceBytes = sourceExifBytes
                ).getOrThrow()
                finalBitmap.recycle()
                savedUri
            }

            result.onSuccess {
                refreshLatestThumbnail()
                showBanner("Saved to DCIM/PixelProAI/")
            }.onFailure { err ->
                Log.e(TAG, "Capture pipeline failed", err)
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Capture failed.")
                }
            }

            _uiState.update { it.copy(isCapturing = false, captureProgressLabel = null) }
        }
    }

    private fun handlePanoramaShutter() {
        viewModelScope.launch {
            if (!_uiState.value.isPanoramaActive) {
                panoramaFrames.forEach { it.recycle() }
                panoramaFrames.clear()
                _uiState.update { it.copy(isPanoramaActive = true, panoramaFrameCount = 0) }
            }
            if (panoramaFrames.size >= 5) {
                finishPanorama()
                return@launch
            }
            _uiState.update {
                it.copy(isCapturing = true, captureProgressLabel = "Capturing pano frame ${panoramaFrames.size + 1}/5")
            }
            triggerShutterFlash()
            hapticAndSound.playShutter(_uiState.value.settings.shutterSoundEnabled)

            cameraController.captureSingleFrame(
                mirrorFront = false,
                maxDecodeDimension = 1440
            ).onSuccess { frame ->
                panoramaFrames.add(frame.bitmap)
                _uiState.update {
                    it.copy(
                        panoramaFrameCount = panoramaFrames.size,
                        captureProgressLabel = null,
                        isCapturing = false
                    )
                }
                if (panoramaFrames.size >= 5) {
                    finishPanorama()
                } else {
                    showBanner("Pan right smoothly & tap shutter (${panoramaFrames.size}/5)")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isCapturing = false, captureProgressLabel = null, errorMessage = err.localizedMessage)
                }
            }
        }
    }

    fun finishPanorama() {
        if (panoramaFrames.isEmpty()) {
            cancelPanorama()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true, captureProgressLabel = "Stitching panorama…") }
            val result = runCatching {
                val stitched = imageProcessor.stitchPanorama(panoramaFrames.toList())
                val uri = storageManager.saveBitmapToGallery(
                    bitmap = stitched,
                    prefix = "PANO",
                    processingTag = "Stitched",
                    quality = 94
                ).getOrThrow()
                stitched.recycle()
                uri
            }
            panoramaFrames.forEach { it.recycle() }
            panoramaFrames.clear()
            _uiState.update {
                it.copy(
                    isCapturing = false,
                    isPanoramaActive = false,
                    panoramaFrameCount = 0,
                    captureProgressLabel = null
                )
            }
            result.onSuccess {
                refreshLatestThumbnail()
                showBanner("Panorama saved to DCIM/PixelProAI/")
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Panorama stitch failed") }
            }
        }
    }

    fun cancelPanorama() {
        panoramaFrames.forEach { it.recycle() }
        panoramaFrames.clear()
        _uiState.update { it.copy(isPanoramaActive = false, panoramaFrameCount = 0) }
    }

    fun startRecording(withAudio: Boolean) {
        val state = _uiState.value
        val prefix = when (state.cameraMode) {
            CameraMode.SLOW_MO -> "SLOMO"
            CameraMode.TIME_LAPSE -> "TIMELAPSE"
            else -> "VID"
        }
        hapticAndSound.playVideoStart(state.settings.shutterSoundEnabled)
        cameraController.startVideoRecording(
            enableAudio = withAudio,
            prefix = prefix,
            onStarted = {
                _uiState.update { it.copy(isRecording = true, recordingDurationMs = 0L) }
            },
            onDurationTickMs = { ms ->
                _uiState.update { it.copy(recordingDurationMs = ms) }
            },
            onSaved = {
                hapticAndSound.playVideoStop(state.settings.shutterSoundEnabled)
                _uiState.update { it.copy(isRecording = false, recordingDurationMs = 0L) }
                refreshLatestThumbnail()
                showBanner("Video saved to DCIM/PixelProAI/")
            },
            onError = { msg ->
                _uiState.update {
                    it.copy(isRecording = false, recordingDurationMs = 0L, errorMessage = msg)
                }
            }
        )
    }

    fun stopRecording() {
        cameraController.stopVideoRecording()
    }

    fun runOnlineAiSceneCoach() {
        val state = _uiState.value
        if (state.settings.aiMode != AiOperatingMode.ONLINE || !state.settings.onlineAiConsentGiven) {
            showBanner("Enable Online AI in Settings first")
            return
        }
        if (!PermissionManager.isNetworkAvailable(appContext)) {
            _uiState.update {
                it.copy(
                    showOnlineAiSheet = true,
                    onlineAiState = OnlineAiUiState.Error(
                        "No internet connection. Offline AI continues running locally."
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(showOnlineAiSheet = true, onlineAiState = OnlineAiUiState.Loading)
            }
            val frameResult = cameraController.captureSingleFrame(
                mirrorFront = state.settings.mirrorFrontCamera,
                maxDecodeDimension = 896
            )
            val frame = frameResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        onlineAiState = OnlineAiUiState.Error(
                            err.localizedMessage ?: "Failed to grab frame for AI analysis."
                        )
                    )
                }
                return@launch
            }
            val aiResult = onlineAiEngine.analyzePhotoForSuggestions(frame.bitmap)
            frame.bitmap.recycle()
            aiResult.onSuccess { suggestion ->
                _uiState.update { it.copy(onlineAiState = OnlineAiUiState.Success(suggestion)) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        onlineAiState = OnlineAiUiState.Error(
                            err.localizedMessage ?: "Online AI analysis failed."
                        )
                    )
                }
            }
        }
    }

    fun dismissOnlineAiSheet() {
        _uiState.update { it.copy(showOnlineAiSheet = false) }
    }

    fun refreshLatestThumbnail() {
        viewModelScope.launch {
            val latest = storageManager.loadGalleryMedia().firstOrNull()
            _uiState.update { it.copy(latestThumbnailItem = latest) }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun triggerShutterFlash() {
        viewModelScope.launch {
            _uiState.update { it.copy(showShutterFlash = true) }
            delay(90L)
            _uiState.update { it.copy(showShutterFlash = false) }
        }
    }

    private fun showBanner(message: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusBanner = message) }
            delay(2100L)
            _uiState.update { if (it.statusBanner == message) it.copy(statusBanner = null) else it }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        timeLapseJob?.cancel()
        panoramaFrames.forEach { it.recycle() }
        panoramaFrames.clear()
        cameraController.release()
        hapticAndSound.release()
    }

    companion object {
        private const val TAG = "CameraViewModel"
    }
}

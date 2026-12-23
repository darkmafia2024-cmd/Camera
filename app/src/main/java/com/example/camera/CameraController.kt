package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.util.Log
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import com.example.ai.OfflineAiEngine
import com.example.processing.ImageProcessingEngine
import com.example.storage.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CapturedFrame(
    val bitmap: Bitmap,
    val rawJpegBytes: ByteArray?
)

class CameraController(
    private val context: Context,
    private val storageManager: MediaStorageManager,
    private val offlineAiEngine: OfflineAiEngine
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private var currentIsFront: Boolean = false
    private var activeExtensionMode: Int = ExtensionMode.NONE
    private var currentTargetLensId: String? = null

    var onSceneAnalysis: ((OfflineSceneAnalysis, List<FaceOverlayBox>) -> Unit)? = null
    var onZoomStateChanged: ((zoomRatio: Float, minZoom: Float, maxZoom: Float) -> Unit)? = null
    var onExposureRangeReady: ((min: Int, max: Int, step: Float) -> Unit)? = null

    suspend fun initialize(): Boolean = withContext(Dispatchers.Main) {
        runCatching {
            val provider = awaitCameraProvider()
            cameraProvider = provider
            extensionsManager = runCatching { awaitExtensionsManager(provider) }.getOrNull()
            true
        }.onFailure {
            Log.e(TAG, "Failed to initialize CameraX provider", it)
        }.getOrDefault(false)
    }

    fun checkHardwareExtensions(isFront: Boolean): Triple<Boolean, Boolean, Boolean> {
        val ext = extensionsManager ?: return Triple(false, false, false)
        val base = if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val hdr = runCatching { ext.isExtensionAvailable(base, ExtensionMode.HDR) }.getOrDefault(false)
        val night = runCatching { ext.isExtensionAvailable(base, ExtensionMode.NIGHT) }.getOrDefault(false)
        val bokeh = runCatching { ext.isExtensionAvailable(base, ExtensionMode.BOKEH) }.getOrDefault(false)
        return Triple(hdr, night, bokeh)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        mode: CameraMode,
        settings: CameraSettings,
        isFront: Boolean,
        targetLensId: String?,
        proSettings: ProManualSettings
    ): Result<Int> {
        val provider = cameraProvider
            ?: return Result.failure(IllegalStateException("Camera provider not initialized"))

        currentIsFront = isFront
        currentTargetLensId = targetLensId

        return runCatching {
            provider.unbindAll()

            val baseSelector = buildCameraSelector(isFront, targetLensId)
            val extManager = extensionsManager
            var appliedExtension = ExtensionMode.NONE

            val finalSelector = if (!mode.isVideo && extManager != null) {
                val desiredExt = when {
                    mode == CameraMode.PORTRAIT &&
                        extManager.isExtensionAvailable(baseSelector, ExtensionMode.BOKEH) ->
                        ExtensionMode.BOKEH
                    mode == CameraMode.NIGHT &&
                        settings.nightModeSetting != NightModeSetting.OFF &&
                        extManager.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) ->
                        ExtensionMode.NIGHT
                    mode == CameraMode.PHOTO &&
                        settings.hdrMode == HdrMode.AUTO &&
                        extManager.isExtensionAvailable(baseSelector, ExtensionMode.HDR) ->
                        ExtensionMode.HDR
                    else -> ExtensionMode.NONE
                }
                if (desiredExt != ExtensionMode.NONE) {
                    appliedExtension = desiredExt
                    extManager.getExtensionEnabledCameraSelector(baseSelector, desiredExt)
                } else {
                    baseSelector
                }
            } else {
                baseSelector
            }
            activeExtensionMode = appliedExtension

            val aspectStrategy = if (settings.aspectRatio == AspectRatioOption.RATIO_16_9 || mode.isVideo) {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            }

            val previewResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectStrategy)
                .build()

            val previewBuilder = Preview.Builder()
                .setResolutionSelector(previewResSelector)

            // Apply video target FPS via Camera2Interop if supported in Video mode
            if (mode.isVideo && settings.videoFps >= 60) {
                Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(60, 60)
                )
            }

            val previewUseCase = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            preview = previewUseCase

            val boundCamera: Camera = if (mode.isVideo) {
                val recorder = Recorder.Builder()
                    .setQualitySelector(buildVideoQualitySelector(settings.videoQuality))
                    .build()
                val vcBuilder = VideoCapture.Builder(recorder)
                    .setVideoStabilizationEnabled(settings.videoStabilization)
                if (settings.videoFps >= 60) {
                    vcBuilder.setTargetFrameRate(Range(60, 60))
                }
                val vc = vcBuilder.build()
                videoCapture = vc
                imageCapture = null
                imageAnalysis = null
                provider.bindToLifecycle(lifecycleOwner, finalSelector, previewUseCase, vc)
            } else {
                val capResBuilder = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspectStrategy)
                when (settings.photoResolution) {
                    PhotoResolutionOption.MAX -> {
                        capResBuilder.setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    }
                    PhotoResolutionOption.HIGH_12MP -> {
                        capResBuilder.setResolutionStrategy(
                            ResolutionStrategy(
                                Size(4000, 3000),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                    }
                    PhotoResolutionOption.STANDARD_8MP -> {
                        capResBuilder.setResolutionStrategy(
                            ResolutionStrategy(
                                Size(3264, 2448),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                            )
                        )
                    }
                }

                val icBuilder = ImageCapture.Builder()
                    .setResolutionSelector(capResBuilder.build())
                    .setCaptureMode(
                        if (mode == CameraMode.NIGHT || mode == CameraMode.PRO) {
                            ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                        } else {
                            ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                        }
                    )
                    .setFlashMode(mapFlashMode(settings.flashMode))
                    .setJpegQuality(96)

                val ic = icBuilder.build()
                imageCapture = ic
                videoCapture = null

                val analysisSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()

                val ia = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            offlineAiEngine.analyzeFrame(proxy, isFront) { stats, boxes ->
                                onSceneAnalysis?.invoke(stats, boxes)
                            }
                        }
                    }
                imageAnalysis = ia

                // Graceful fallback: some MediaTek/Redmi camera HALs reject 3 simultaneous streams with Extensions
                try {
                    provider.bindToLifecycle(lifecycleOwner, finalSelector, previewUseCase, ic, ia)
                } catch (e: Exception) {
                    Log.w(TAG, "3-stream binding failed, falling back to Preview + ImageCapture", e)
                    imageAnalysis = null
                    provider.bindToLifecycle(lifecycleOwner, finalSelector, previewUseCase, ic)
                }
            }

            camera = boundCamera
            observeCameraStates(boundCamera)
            applyFlashAndTorch(settings.flashMode, mode.isVideo)

            if (mode == CameraMode.PRO) {
                applyProManualSettings(proSettings)
            } else {
                resetProManualSettings()
            }

            appliedExtension
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildCameraSelector(isFront: Boolean, targetLensId: String?): CameraSelector {
        val builder = CameraSelector.Builder()
            .requireLensFacing(
                if (isFront) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            )
        if (!targetLensId.isNullOrBlank()) {
            builder.addCameraFilter { cameras ->
                val matched = cameras.filter { camInfo ->
                    runCatching { Camera2CameraInfo.from(camInfo).cameraId == targetLensId }
                        .getOrDefault(false)
                }
                matched.ifEmpty { cameras }
            }
        }
        return builder.build()
    }

    private fun buildVideoQualitySelector(option: VideoQualityOption): QualitySelector {
        val desired = when (option) {
            VideoQualityOption.UHD_4K -> Quality.UHD
            VideoQualityOption.FHD_1080P -> Quality.FHD
            VideoQualityOption.HD_720P -> Quality.HD
        }
        return QualitySelector.from(
            desired,
            FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
        )
    }

    private fun observeCameraStates(boundCamera: Camera) {
        val exposureState = boundCamera.cameraInfo.exposureState
        if (exposureState.isExposureCompensationSupported) {
            onExposureRangeReady?.invoke(
                exposureState.exposureCompensationRange.lower,
                exposureState.exposureCompensationRange.upper,
                exposureState.exposureCompensationStep.toFloat()
            )
        }
        boundCamera.cameraInfo.zoomState.observeForever { zs ->
            if (camera === boundCamera) {
                onZoomStateChanged?.invoke(zs.zoomRatio, zs.minZoomRatio, zs.maxZoomRatio)
            }
        }
    }

    fun setZoomRatio(ratio: Float) {
        val cam = camera ?: return
        val zs = cam.cameraInfo.zoomState.value
        val clamped = if (zs != null) ratio.coerceIn(zs.minZoomRatio, zs.maxZoomRatio) else ratio
        cam.cameraControl.setZoomRatio(clamped)
    }

    fun setExposureCompensationIndex(index: Int) {
        val cam = camera ?: return
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return
        val clamped = index.coerceIn(
            state.exposureCompensationRange.lower,
            state.exposureCompensationRange.upper
        )
        cam.cameraControl.setExposureCompensationIndex(clamped)
    }

    fun applyFlashAndTorch(flashMode: FlashMode, isVideo: Boolean) {
        val cam = camera ?: return
        imageCapture?.flashMode = mapFlashMode(flashMode)
        if (cam.cameraInfo.hasFlashUnit()) {
            val enableTorch = flashMode == FlashMode.TORCH || (isVideo && flashMode == FlashMode.ON)
            cam.cameraControl.enableTorch(enableTorch)
        }
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProManualSettings(settings: ProManualSettings) {
        val cam = camera ?: return
        runCatching {
            val c2 = Camera2CameraControl.from(cam.cameraControl)
            val opts = CaptureRequestOptions.Builder().apply {
                if (settings.isoEnabled || settings.shutterEnabled) {
                    setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_OFF
                    )
                    if (settings.isoEnabled) {
                        setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, settings.isoValue)
                    }
                    if (settings.shutterEnabled) {
                        setCaptureRequestOption(
                            CaptureRequest.SENSOR_EXPOSURE_TIME,
                            settings.shutterSpeedNs
                        )
                    }
                } else {
                    setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_ON
                    )
                }

                if (settings.focusEnabled) {
                    setCaptureRequestOption(
                        CaptureRequest.CONTROL_AF_MODE,
                        CaptureRequest.CONTROL_AF_MODE_OFF
                    )
                    setCaptureRequestOption(
                        CaptureRequest.LENS_FOCUS_DISTANCE,
                        settings.focusDistanceDiopters.coerceAtLeast(0f)
                    )
                } else {
                    setCaptureRequestOption(
                        CaptureRequest.CONTROL_AF_MODE,
                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                    )
                }

                val awbMode = when (settings.whiteBalancePreset) {
                    WhiteBalancePreset.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
                    WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                    WhiteBalancePreset.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                    WhiteBalancePreset.TUNGSTEN -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
                    WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
                    WhiteBalancePreset.SHADE -> CaptureRequest.CONTROL_AWB_MODE_SHADE
                }
                setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbMode)
            }.build()
            c2.captureRequestOptions = opts
        }.onFailure { Log.w(TAG, "Failed to apply Camera2 Pro manual controls", it) }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun resetProManualSettings() {
        val cam = camera ?: return
        runCatching {
            val c2 = Camera2CameraControl.from(cam.cameraControl)
            c2.clearCaptureRequestOptions()
        }
    }

    /**
     * Captures a single real high-resolution frame from ImageCapture as Bitmap + raw JPEG bytes.
     */
    suspend fun captureSingleFrame(
        mirrorFront: Boolean,
        maxDecodeDimension: Int = 3200
    ): Result<CapturedFrame> = runCatching {
        val ic = imageCapture ?: error("ImageCapture is not bound")
        val proxy = takePictureProxy(ic)
        withContext(Dispatchers.Default) {
            try {
                val bytes = imageProxyToJpegBytes(proxy)
                val rotation = readRotationFromJpegOrProxy(bytes, proxy.imageInfo.rotationDegrees)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDecodeDimension * 1.35f) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?: error("Failed to decode captured JPEG frame")
                val normalized = ImageProcessingEngine.normalizeOrientation(
                    rawBmp,
                    rotation,
                    mirrorHorizontal = currentIsFront && mirrorFront
                )
                CapturedFrame(normalized, bytes)
            } finally {
                proxy.close()
            }
        }
    }

    /**
     * Captures a real exposure-bracketed burst (HDR+ or Night Sight multi-frame).
     * Restores original EV index cleanly after burst completes.
     */
    suspend fun captureBracketedBurst(
        evOffsets: List<Int>,
        baseEvIndex: Int,
        mirrorFront: Boolean,
        onFrameProgress: (captured: Int, total: Int) -> Unit
    ): Result<List<CapturedFrame>> = runCatching {
        val cam = camera ?: error("Camera not ready")
        val state = cam.cameraInfo.exposureState
        val frames = mutableListOf<CapturedFrame>()
        try {
            evOffsets.forEachIndexed { idx, offset ->
                if (state.isExposureCompensationSupported && offset != 0) {
                    val target = (baseEvIndex + offset).coerceIn(
                        state.exposureCompensationRange.lower,
                        state.exposureCompensationRange.upper
                    )
                    cam.cameraControl.setExposureCompensationIndex(target)
                }
                // Give AE brief settle window on bracket transitions
                if (idx > 0 && offset != 0) {
                    kotlinx.coroutines.delay(140L)
                }
                val frame = captureSingleFrame(
                    mirrorFront = mirrorFront,
                    maxDecodeDimension = 2200
                ).getOrThrow()
                frames.add(frame)
                onFrameProgress(idx + 1, evOffsets.size)
            }
        } finally {
            if (state.isExposureCompensationSupported) {
                cam.cameraControl.setExposureCompensationIndex(baseEvIndex)
            }
        }
        frames
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        enableAudio: Boolean,
        prefix: String = "VID",
        onStarted: () -> Unit,
        onDurationTickMs: (Long) -> Unit,
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val vc = videoCapture ?: run {
            onError("VideoCapture is not ready")
            return
        }
        if (activeRecording != null) return

        val contentValues = storageManager.buildVideoContentValues(prefix)
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
            .setContentValues(contentValues)
            .build()

        var pending = vc.output.prepareRecording(context, outputOptions)
        if (enableAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Status -> {
                    onDurationTickMs(event.recordingStats.recordedDurationNanos / 1_000_000L)
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onError("Recording failed (code ${event.error})")
                    } else {
                        onSaved(event.outputResults.outputUri)
                    }
                }
            }
        }
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    fun isRecording(): Boolean = activeRecording != null

    fun release() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
        runCatching { cameraProvider?.unbindAll() }
        runCatching { analysisExecutor.shutdown() }
        runCatching { captureExecutor.shutdown() }
        offlineAiEngine.close()
    }

    private fun mapFlashMode(mode: FlashMode): Int = when (mode) {
        FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashMode.ON, FlashMode.TORCH -> ImageCapture.FLASH_MODE_ON
    }

    private fun imageProxyToJpegBytes(proxy: ImageProxy): ByteArray {
        val buffer = proxy.planes[0].buffer
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return bytes
    }

    private fun readRotationFromJpegOrProxy(bytes: ByteArray, fallbackDeg: Int): Int {
        val exifDeg = runCatching {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            MediaStorageManager.readExifRotationDegrees(exif)
        }.getOrDefault(0)
        return if (exifDeg != 0) exifDeg else fallbackDeg
    }

    private suspend fun takePictureProxy(ic: ImageCapture): ImageProxy =
        suspendCancellableCoroutine { cont ->
            ic.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        if (cont.isActive) cont.resume(image) else image.close()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                }
            )
        }

    private suspend fun awaitCameraProvider(): ProcessCameraProvider =
        suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching { future.get() }
                    .onSuccess { if (cont.isActive) cont.resume(it) }
                    .onFailure { if (cont.isActive) cont.resumeWithException(it) }
            }, mainExecutor)
        }

    private suspend fun awaitExtensionsManager(provider: ProcessCameraProvider): ExtensionsManager =
        suspendCancellableCoroutine { cont ->
            val future = ExtensionsManager.getInstanceAsync(context, provider)
            future.addListener({
                runCatching { future.get() }
                    .onSuccess { if (cont.isActive) cont.resume(it) }
                    .onFailure { if (cont.isActive) cont.resumeWithException(it) }
            }, mainExecutor)
        }

    companion object {
        private const val TAG = "CameraController"
    }
}

package com.example.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.Build
import android.util.Log
import android.util.Size

class Camera2CapabilityDetector(context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    fun detectAll(): DeviceCameraCapabilities {
        val cm = cameraManager ?: return DeviceCameraCapabilities(
            deviceSummary = "CameraManager unavailable"
        )
        val lenses = mutableListOf<LensCapability>()
        val cameraIds = runCatching { cm.cameraIdList }.getOrDefault(emptyArray())

        for (id in cameraIds) {
            runCatching {
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: return@runCatching
                val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT
                if (!isFront && facing != CameraCharacteristics.LENS_FACING_BACK) return@runCatching

                val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val primaryFocal = focalLengths?.firstOrNull() ?: 4.0f
                val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                val primaryAperture = apertures?.firstOrNull() ?: 1.8f

                val hwLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                    ?: CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY
                val hwLevelLabel = when (hwLevel) {
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                    else -> "LEGACY"
                }

                val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                    ?: IntArray(0)
                val hasManualSensor =
                    caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
                val hasRaw =
                    caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
                val hasHighSpeedVideo =
                    caps.contains(
                        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO
                    )

                val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val exposureRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                val supportsIso = hasManualSensor && isoRange != null && isoRange.upper > isoRange.lower
                val supportsShutter =
                    hasManualSensor && exposureRange != null && exposureRange.upper > exposureRange.lower

                val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                val supportsManualFocus = !isFront && minFocus > 0f &&
                    caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING) ||
                    (!isFront && minFocus > 0f && hasManualSensor)

                val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
                    ?.toList().orEmpty()

                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val maxPhotoSize = map?.getOutputSizes(ImageFormat.JPEG)
                    ?.maxByOrNull { it.width.toLong() * it.height.toLong() }

                val supportsRawDng = hasRaw &&
                    (map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.isNotEmpty() == true)

                val videoSizes = map?.getOutputSizes(android.media.MediaRecorder::class.java).orEmpty()
                val supportedVideoQualities = buildList {
                    if (videoSizes.any { it.width >= 1280 && it.height >= 720 }) {
                        add(VideoQualityOption.HD_720P)
                    }
                    if (videoSizes.any { it.width >= 1920 && it.height >= 1080 }) {
                        add(VideoQualityOption.FHD_1080P)
                    }
                    if (videoSizes.any { it.width >= 3840 && it.height >= 2160 }) {
                        add(VideoQualityOption.UHD_4K)
                    }
                }.ifEmpty { listOf(VideoQualityOption.HD_720P) }

                val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                    .orEmpty()
                val supports60Fps = fpsRanges.any { it.upper >= 60 }

                val highSpeedRanges = if (hasHighSpeedVideo) {
                    runCatching { map?.highSpeedVideoFpsRanges?.toList().orEmpty() }
                        .getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val maxHighSpeedFps = highSpeedRanges.maxOfOrNull { it.upper } ?: 0
                val supportsSlowMotion = maxHighSpeedFps >= 120

                val flashAvailable =
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

                val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                    ?: IntArray(0)
                val supportsOis = oisModes.any {
                    it == CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
                }
                val eisModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
                    ?: IntArray(0)
                val supportsEis = eisModes.any {
                    it == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
                }

                val aeRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
                val aeStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat()
                    ?: (1f / 3f)

                val minZoom: Float
                val maxZoom: Float
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val zoomRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                    minZoom = zoomRange?.lower ?: 1f
                    maxZoom = zoomRange?.upper
                        ?: (chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4f)
                } else {
                    minZoom = 1f
                    maxZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4f
                }

                val maxFaces = chars.get(CameraCharacteristics.STATISTICS_INFO_MAX_FACE_COUNT) ?: 0

                val lensLabel = if (isFront) {
                    "Front"
                } else {
                    when {
                        primaryFocal < 2.6f -> "0.6×"
                        primaryFocal < 6.0f -> "1×"
                        else -> "2×"
                    }
                }

                lenses.add(
                    LensCapability(
                        cameraId = id,
                        isFront = isFront,
                        focalLengthMm = primaryFocal,
                        aperture = primaryAperture,
                        zoomBadgeLabel = lensLabel,
                        maxPhotoSize = maxPhotoSize,
                        hardwareLevelLabel = hwLevelLabel,
                        supportsManualSensor = hasManualSensor,
                        supportsIso = supportsIso,
                        isoMin = isoRange?.lower ?: 100,
                        isoMax = isoRange?.upper ?: 3200,
                        supportsShutterSpeed = supportsShutter,
                        exposureTimeMinNs = exposureRange?.lower ?: 1_000_000L,
                        exposureTimeMaxNs = exposureRange?.upper ?: 1_000_000_000L,
                        supportsManualFocus = supportsManualFocus,
                        minFocusDistance = minFocus,
                        supportedAwbModes = awbModes,
                        supportsRawDng = supportsRawDng,
                        supportsFlash = flashAvailable,
                        supportsOpticalStabilization = supportsOis,
                        supportsVideoStabilization = supportsEis,
                        supportedVideoQualities = supportedVideoQualities,
                        supports60Fps = supports60Fps,
                        supportsSlowMotion = supportsSlowMotion,
                        slowMotionMaxFps = maxHighSpeedFps,
                        exposureCompMin = aeRange?.lower ?: -6,
                        exposureCompMax = aeRange?.upper ?: 6,
                        exposureCompStep = aeStep,
                        minZoom = minZoom,
                        maxZoom = maxZoom.coerceAtLeast(1f),
                        maxFaceCount = maxFaces
                    )
                )
            }.onFailure {
                Log.w(TAG, "Skipping camera id $id due to characteristics error", it)
            }
        }

        // Deduplicate back lens labels cleanly (prefer main 1× first)
        val backLenses = lenses.filter { !it.isFront }
            .distinctBy { "${it.cameraId}_${it.zoomBadgeLabel}" }
            .sortedBy { it.focalLengthMm }
        val frontLenses = lenses.filter { it.isFront }

        val defaultBack = backLenses.firstOrNull { it.zoomBadgeLabel == "1×" }
            ?: backLenses.firstOrNull()
            ?: frontLenses.firstOrNull()

        val summary = buildString {
            append("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
            defaultBack?.let {
                append("\nMain: ${it.hardwareLevelLabel}")
                it.maxPhotoSize?.let { sz -> append(" · ${megapixelsLabel(sz)}") }
                if (it.supportsRawDng) append(" · RAW/DNG")
                if (it.supports60Fps) append(" · 60fps")
            }
        }

        return DeviceCameraCapabilities(
            lenses = lenses,
            backLenses = backLenses,
            frontLenses = frontLenses,
            activeLens = defaultBack,
            hasAnySlowMotion = lenses.any { it.supportsSlowMotion },
            deviceSummary = summary
        )
    }

    companion object {
        private const val TAG = "CapabilityDetector"

        fun megapixelsLabel(size: Size): String {
            val mp = (size.width.toLong() * size.height.toLong()) / 1_000_000.0
            return if (mp >= 10) "${mp.toInt()} MP" else String.format("%.1f MP", mp)
        }

        fun formatShutterSpeed(ns: Long): String {
            if (ns <= 0L) return "AUTO"
            val seconds = ns / 1_000_000_000.0
            return if (seconds >= 0.4) {
                String.format("%.1fs", seconds)
            } else {
                val denom = (1.0 / seconds).toInt().coerceAtLeast(1)
                "1/$denom"
            }
        }
    }
}

package com.example.camera

import android.util.Size

data class LensCapability(
    val cameraId: String,
    val isFront: Boolean,
    val focalLengthMm: Float,
    val aperture: Float,
    val zoomBadgeLabel: String, // e.g., "0.6×", "1×", "2×", "Front"
    val maxPhotoSize: Size?,
    val hardwareLevelLabel: String,
    val supportsManualSensor: Boolean,
    val supportsIso: Boolean,
    val isoMin: Int,
    val isoMax: Int,
    val supportsShutterSpeed: Boolean,
    val exposureTimeMinNs: Long,
    val exposureTimeMaxNs: Long,
    val supportsManualFocus: Boolean,
    val minFocusDistance: Float,
    val supportedAwbModes: List<Int>,
    val supportsRawDng: Boolean,
    val supportsFlash: Boolean,
    val supportsOpticalStabilization: Boolean,
    val supportsVideoStabilization: Boolean,
    val supportedVideoQualities: List<VideoQualityOption>,
    val supports60Fps: Boolean,
    val supportsSlowMotion: Boolean,
    val slowMotionMaxFps: Int,
    val supportsTimeLapse: Boolean = true,
    val exposureCompMin: Int,
    val exposureCompMax: Int,
    val exposureCompStep: Float,
    val minZoom: Float,
    val maxZoom: Float,
    val supportsHardwareHdr: Boolean = false,
    val supportsHardwareNight: Boolean = false,
    val supportsHardwareBokeh: Boolean = false,
    val maxFaceCount: Int = 0
)

data class DeviceCameraCapabilities(
    val lenses: List<LensCapability> = emptyList(),
    val backLenses: List<LensCapability> = emptyList(),
    val frontLenses: List<LensCapability> = emptyList(),
    val activeLens: LensCapability? = null,
    val hasAnySlowMotion: Boolean = false,
    val deviceSummary: String = ""
) {
    fun supportsMode(mode: CameraMode): Boolean {
        val lens = activeLens ?: return mode != CameraMode.SLOW_MO
        return when (mode) {
            CameraMode.SLOW_MO -> lens.supportsSlowMotion
            CameraMode.PRO -> lens.supportsIso || lens.supportsShutterSpeed ||
                lens.supportsManualFocus || lens.supportedAwbModes.size > 1 ||
                lens.exposureCompMax > lens.exposureCompMin
            CameraMode.TIME_LAPSE -> lens.supportsTimeLapse
            else -> true
        }
    }
}

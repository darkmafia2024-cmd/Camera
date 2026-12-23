package com.example.camera

import android.graphics.RectF

enum class CameraMode(val label: String, val isVideo: Boolean = false) {
    PANORAMA("PANO"),
    PORTRAIT("PORTRAIT"),
    NIGHT("NIGHT"),
    PHOTO("PHOTO"),
    VIDEO("VIDEO", isVideo = true),
    PRO("PRO"),
    SLOW_MO("SLO-MO", isVideo = true),
    TIME_LAPSE("TIMELAPSE", isVideo = true)
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

enum class GridMode(val label: String) {
    OFF("Off"),
    RULE_OF_THIRDS("3×3"),
    GOLDEN_RATIO("Golden"),
    LEVEL("Level")
}

enum class ProcessingStyle(
    val label: String,
    val subtitle: String
) {
    HYBRID_AUTO("Hybrid Auto", "Pixel HDR + iPhone natural tone"),
    PIXEL_NATURAL("Pixel Natural", "Cool crisp contrast & deep shadows"),
    IPHONE_NATURAL("iPhone Natural", "Warm balanced skin tones & highlights"),
    CINEMATIC("Cinematic", "Filmic contrast, subtle teal-amber grade"),
    VIBRANT("Vibrant", "Rich punchy colors with natural skies"),
    PORTRAIT_NATURAL("Portrait Natural", "Soft skin & gentle highlight roll-off")
}

enum class HdrMode(val label: String) {
    OFF("Off"),
    AUTO("Auto HDR"),
    HDR_PLUS("HDR+ Multi-Frame")
}

enum class NightModeSetting(val label: String) {
    AUTO("Auto"),
    ALWAYS_MULTI_FRAME("Multi-Frame"),
    OFF("Off")
}

enum class VideoQualityOption(val label: String, val shortLabel: String) {
    HD_720P("720p HD", "720p"),
    FHD_1080P("1080p Full HD", "1080p"),
    UHD_4K("4K Ultra HD", "4K")
}

enum class PhotoResolutionOption(val label: String) {
    MAX("Maximum Available"),
    HIGH_12MP("Balanced (12 MP)"),
    STANDARD_8MP("Fast Save (8 MP)")
}

enum class AiOperatingMode(val label: String) {
    OFFLINE("Offline On-Device AI"),
    ONLINE("Online AI + Offline")
}

enum class AspectRatioOption(val label: String, val ratioValue: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f)
}

enum class WhiteBalancePreset(val label: String, val awbModeName: String, val kelvinApprox: Int) {
    AUTO("AUTO", "AUTO", 0),
    DAYLIGHT("DAY", "DAYLIGHT", 5500),
    CLOUDY("CLD", "CLOUDY", 6500),
    TUNGSTEN("TNG", "INCANDESCENT", 3200),
    FLUORESCENT("FLR", "FLUORESCENT", 4200),
    SHADE("SHD", "SHADE", 7500)
}

data class ProManualSettings(
    val isoEnabled: Boolean = false,
    val isoValue: Int = 100,
    val shutterEnabled: Boolean = false,
    val shutterSpeedNs: Long = 16_666_667L, // 1/60s
    val focusEnabled: Boolean = false,
    val focusDistanceDiopters: Float = 0f,
    val whiteBalancePreset: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val captureRaw: Boolean = false
)

data class FaceOverlayBox(
    val normalizedRect: RectF,
    val trackingId: Int? = null
)

data class OfflineSceneAnalysis(
    val sceneLabel: String = "Auto Scene",
    val averageLuminance: Float = 0.5f,
    val dynamicRangeSpread: Float = 0.5f,
    val suggestedEvDelta: Int = 0,
    val isLowLight: Boolean = false,
    val isHighContrastHdr: Boolean = false,
    val faceCount: Int = 0,
    val histogramBins: List<Float> = emptyList(),
    val tip: String = ""
)

data class CameraSettings(
    val photoResolution: PhotoResolutionOption = PhotoResolutionOption.MAX,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val videoFps: Int = 30,
    val videoStabilization: Boolean = true,
    val aiMode: AiOperatingMode = AiOperatingMode.OFFLINE,
    val onlineAiConsentGiven: Boolean = false,
    val processingStyle: ProcessingStyle = ProcessingStyle.HYBRID_AUTO,
    val hdrMode: HdrMode = HdrMode.AUTO,
    val nightModeSetting: NightModeSetting = NightModeSetting.AUTO,
    val gridMode: GridMode = GridMode.RULE_OF_THIRDS,
    val shutterSoundEnabled: Boolean = true,
    val mirrorFrontCamera: Boolean = true,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val timerSeconds: Int = 0,
    val flashMode: FlashMode = FlashMode.AUTO,
    val showHistogramInPro: Boolean = true,
    val recordAudio: Boolean = true,
    val language: String = "English",
    val autoSaveToGallery: Boolean = true,
    val preserveOriginalOnEdit: Boolean = true
)

data class OnlineAiSuggestion(
    val sceneTitle: String,
    val lightingAssessment: String,
    val recommendedMode: String,
    val recommendedStyle: String,
    val compositionTips: List<String>,
    val proSettingsHint: String
)

sealed interface OnlineAiUiState {
    data object Idle : OnlineAiUiState
    data object Loading : OnlineAiUiState
    data class Success(val suggestion: OnlineAiSuggestion) : OnlineAiUiState
    data class Error(val message: String) : OnlineAiUiState
}

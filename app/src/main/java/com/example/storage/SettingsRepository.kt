package com.example.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.camera.AiOperatingMode
import com.example.camera.AspectRatioOption
import com.example.camera.CameraSettings
import com.example.camera.FlashMode
import com.example.camera.GridMode
import com.example.camera.HdrMode
import com.example.camera.NightModeSetting
import com.example.camera.PhotoResolutionOption
import com.example.camera.ProcessingStyle
import com.example.camera.VideoQualityOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cameraSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pixel_pro_camera_settings"
)

class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<CameraSettings> = context.cameraSettingsDataStore.data.map { prefs ->
        CameraSettings(
            photoResolution = enumOrDefault(prefs[KEY_PHOTO_RES], PhotoResolutionOption.MAX),
            videoQuality = enumOrDefault(prefs[KEY_VIDEO_QUALITY], VideoQualityOption.FHD_1080P),
            videoFps = prefs[KEY_VIDEO_FPS] ?: 30,
            videoStabilization = prefs[KEY_VIDEO_STAB] ?: true,
            aiMode = enumOrDefault(prefs[KEY_AI_MODE], AiOperatingMode.OFFLINE),
            onlineAiConsentGiven = prefs[KEY_ONLINE_AI_CONSENT] ?: false,
            processingStyle = enumOrDefault(prefs[KEY_PROCESSING_STYLE], ProcessingStyle.HYBRID_AUTO),
            hdrMode = enumOrDefault(prefs[KEY_HDR_MODE], HdrMode.AUTO),
            nightModeSetting = enumOrDefault(prefs[KEY_NIGHT_MODE], NightModeSetting.AUTO),
            gridMode = enumOrDefault(prefs[KEY_GRID_MODE], GridMode.RULE_OF_THIRDS),
            shutterSoundEnabled = prefs[KEY_SHUTTER_SOUND] ?: true,
            mirrorFrontCamera = prefs[KEY_MIRROR_FRONT] ?: true,
            aspectRatio = enumOrDefault(prefs[KEY_ASPECT_RATIO], AspectRatioOption.RATIO_4_3),
            timerSeconds = prefs[KEY_TIMER_SECONDS] ?: 0,
            flashMode = enumOrDefault(prefs[KEY_FLASH_MODE], FlashMode.AUTO),
            showHistogramInPro = prefs[KEY_SHOW_HISTOGRAM] ?: true,
            recordAudio = prefs[KEY_RECORD_AUDIO] ?: true,
            language = prefs[KEY_LANGUAGE] ?: "English",
            autoSaveToGallery = prefs[KEY_AUTO_SAVE] ?: true,
            preserveOriginalOnEdit = prefs[KEY_PRESERVE_ORIGINAL] ?: true
        )
    }

    suspend fun update(transform: (CameraSettings) -> CameraSettings) {
        context.cameraSettingsDataStore.edit { prefs ->
            val current = CameraSettings(
                photoResolution = enumOrDefault(prefs[KEY_PHOTO_RES], PhotoResolutionOption.MAX),
                videoQuality = enumOrDefault(prefs[KEY_VIDEO_QUALITY], VideoQualityOption.FHD_1080P),
                videoFps = prefs[KEY_VIDEO_FPS] ?: 30,
                videoStabilization = prefs[KEY_VIDEO_STAB] ?: true,
                aiMode = enumOrDefault(prefs[KEY_AI_MODE], AiOperatingMode.OFFLINE),
                onlineAiConsentGiven = prefs[KEY_ONLINE_AI_CONSENT] ?: false,
                processingStyle = enumOrDefault(prefs[KEY_PROCESSING_STYLE], ProcessingStyle.HYBRID_AUTO),
                hdrMode = enumOrDefault(prefs[KEY_HDR_MODE], HdrMode.AUTO),
                nightModeSetting = enumOrDefault(prefs[KEY_NIGHT_MODE], NightModeSetting.AUTO),
                gridMode = enumOrDefault(prefs[KEY_GRID_MODE], GridMode.RULE_OF_THIRDS),
                shutterSoundEnabled = prefs[KEY_SHUTTER_SOUND] ?: true,
                mirrorFrontCamera = prefs[KEY_MIRROR_FRONT] ?: true,
                aspectRatio = enumOrDefault(prefs[KEY_ASPECT_RATIO], AspectRatioOption.RATIO_4_3),
                timerSeconds = prefs[KEY_TIMER_SECONDS] ?: 0,
                flashMode = enumOrDefault(prefs[KEY_FLASH_MODE], FlashMode.AUTO),
                showHistogramInPro = prefs[KEY_SHOW_HISTOGRAM] ?: true,
                recordAudio = prefs[KEY_RECORD_AUDIO] ?: true,
                language = prefs[KEY_LANGUAGE] ?: "English",
                autoSaveToGallery = prefs[KEY_AUTO_SAVE] ?: true,
                preserveOriginalOnEdit = prefs[KEY_PRESERVE_ORIGINAL] ?: true
            )
            val next = transform(current)
            prefs[KEY_PHOTO_RES] = next.photoResolution.name
            prefs[KEY_VIDEO_QUALITY] = next.videoQuality.name
            prefs[KEY_VIDEO_FPS] = next.videoFps
            prefs[KEY_VIDEO_STAB] = next.videoStabilization
            prefs[KEY_AI_MODE] = next.aiMode.name
            prefs[KEY_ONLINE_AI_CONSENT] = next.onlineAiConsentGiven
            prefs[KEY_PROCESSING_STYLE] = next.processingStyle.name
            prefs[KEY_HDR_MODE] = next.hdrMode.name
            prefs[KEY_NIGHT_MODE] = next.nightModeSetting.name
            prefs[KEY_GRID_MODE] = next.gridMode.name
            prefs[KEY_SHUTTER_SOUND] = next.shutterSoundEnabled
            prefs[KEY_MIRROR_FRONT] = next.mirrorFrontCamera
            prefs[KEY_ASPECT_RATIO] = next.aspectRatio.name
            prefs[KEY_TIMER_SECONDS] = next.timerSeconds
            prefs[KEY_FLASH_MODE] = next.flashMode.name
            prefs[KEY_SHOW_HISTOGRAM] = next.showHistogramInPro
            prefs[KEY_RECORD_AUDIO] = next.recordAudio
            prefs[KEY_LANGUAGE] = next.language
            prefs[KEY_AUTO_SAVE] = next.autoSaveToGallery
            prefs[KEY_PRESERVE_ORIGINAL] = next.preserveOriginalOnEdit
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T {
        if (name == null) return default
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    companion object {
        private val KEY_PHOTO_RES = stringPreferencesKey("photo_res")
        private val KEY_VIDEO_QUALITY = stringPreferencesKey("video_quality")
        private val KEY_VIDEO_FPS = intPreferencesKey("video_fps")
        private val KEY_VIDEO_STAB = booleanPreferencesKey("video_stab")
        private val KEY_AI_MODE = stringPreferencesKey("ai_mode")
        private val KEY_ONLINE_AI_CONSENT = booleanPreferencesKey("online_ai_consent")
        private val KEY_PROCESSING_STYLE = stringPreferencesKey("processing_style")
        private val KEY_HDR_MODE = stringPreferencesKey("hdr_mode")
        private val KEY_NIGHT_MODE = stringPreferencesKey("night_mode")
        private val KEY_GRID_MODE = stringPreferencesKey("grid_mode")
        private val KEY_SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        private val KEY_MIRROR_FRONT = booleanPreferencesKey("mirror_front")
        private val KEY_ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        private val KEY_TIMER_SECONDS = intPreferencesKey("timer_seconds")
        private val KEY_FLASH_MODE = stringPreferencesKey("flash_mode")
        private val KEY_SHOW_HISTOGRAM = booleanPreferencesKey("show_histogram")
        private val KEY_RECORD_AUDIO = booleanPreferencesKey("record_audio")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_AUTO_SAVE = booleanPreferencesKey("auto_save")
        private val KEY_PRESERVE_ORIGINAL = booleanPreferencesKey("preserve_original")
    }
}

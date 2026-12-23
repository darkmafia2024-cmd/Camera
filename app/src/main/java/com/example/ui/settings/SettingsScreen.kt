package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.AiOperatingMode
import com.example.camera.Camera2CapabilityDetector
import com.example.camera.GridMode
import com.example.camera.HdrMode
import com.example.camera.NightModeSetting
import com.example.camera.PhotoResolutionOption
import com.example.camera.ProcessingStyle
import com.example.camera.VideoQualityOption
import com.example.ui.camera.CameraViewModel
import com.example.ui.theme.CameraBlack
import com.example.ui.theme.CameraOnDark
import com.example.ui.theme.CameraOnDarkMuted
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.PixelAmber
import com.example.ui.theme.PixelBlue
import com.example.ui.theme.SuccessGreen

@Composable
fun SettingsScreen(
    viewModel: CameraViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val s = uiState.settings
    val activeLens = uiState.capabilities.activeLens
    var showConsentDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    stringResource(R.string.action_back),
                    tint = CameraOnDark
                )
            }
            Text(
                text = "Camera Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = CameraOnDark
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // PHOTO & PROCESSING
            item {
                SettingsGroup(title = "Photo & Processing", icon = Icons.Outlined.CameraAlt) {
                    DropdownSettingRow(
                        label = "Photo Resolution",
                        currentValue = s.photoResolution.label,
                        options = PhotoResolutionOption.entries.map { it to it.label },
                        onSelect = { opt -> viewModel.updateSettings { it.copy(photoResolution = opt) } }
                    )
                    GroupDivider()
                    DropdownSettingRow(
                        label = "Image Processing Style",
                        currentValue = s.processingStyle.label,
                        options = ProcessingStyle.entries.map { it to it.label },
                        onSelect = { st -> viewModel.updateSettings { it.copy(processingStyle = st) } }
                    )
                    GroupDivider()
                    DropdownSettingRow(
                        label = "HDR Processing",
                        currentValue = s.hdrMode.label,
                        options = HdrMode.entries.map { it to it.label },
                        onSelect = { m -> viewModel.updateSettings { it.copy(hdrMode = m) } }
                    )
                    GroupDivider()
                    DropdownSettingRow(
                        label = "Night Sight Mode",
                        currentValue = s.nightModeSetting.label,
                        options = NightModeSetting.entries.map { it to it.label },
                        onSelect = { n -> viewModel.updateSettings { it.copy(nightModeSetting = n) } }
                    )
                    GroupDivider()
                    DropdownSettingRow(
                        label = "Composition Grid",
                        currentValue = s.gridMode.label,
                        options = GridMode.entries.map { it to it.label },
                        onSelect = { g -> viewModel.updateSettings { it.copy(gridMode = g) } }
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Mirror Front Camera",
                        subtitle = "Flip selfies horizontally to match preview",
                        checked = s.mirrorFrontCamera,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(mirrorFrontCamera = c) } }
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Shutter Sound",
                        subtitle = "Respects system silent & vibrate mode",
                        checked = s.shutterSoundEnabled,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(shutterSoundEnabled = c) } }
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Live Histogram in Pro Mode",
                        subtitle = "Real-time luminance exposure graph",
                        checked = s.showHistogramInPro,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(showHistogramInPro = c) } }
                    )
                }
            }

            // VIDEO
            item {
                val supportedQualities = activeLens?.supportedVideoQualities
                    ?: listOf(VideoQualityOption.HD_720P, VideoQualityOption.FHD_1080P)
                val fpsOptions = buildList {
                    add(30 to "30 FPS")
                    if (activeLens?.supports60Fps == true) add(60 to "60 FPS")
                }

                SettingsGroup(title = "Video Recording", icon = Icons.Outlined.Videocam) {
                    DropdownSettingRow(
                        label = "Video Resolution",
                        currentValue = s.videoQuality.label,
                        options = supportedQualities.map { it to it.label },
                        onSelect = { q -> viewModel.updateSettings { it.copy(videoQuality = q) } }
                    )
                    GroupDivider()
                    DropdownSettingRow(
                        label = "Frame Rate",
                        currentValue = "${s.videoFps} FPS",
                        options = fpsOptions,
                        onSelect = { f -> viewModel.updateSettings { it.copy(videoFps = f) } }
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Video Stabilization",
                        subtitle = if (activeLens?.supportsVideoStabilization == true) "Hardware EIS/OIS available" else "Software fallback where supported",
                        checked = s.videoStabilization,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(videoStabilization = c) } }
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Record Audio",
                        subtitle = "Synchronized microphone track",
                        checked = s.recordAudio,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(recordAudio = c) } }
                    )
                }
            }

            // AI ENGINE & PRIVACY
            item {
                SettingsGroup(title = "AI Camera Engine", icon = Icons.Outlined.AutoAwesome) {
                    SwitchSettingRow(
                        label = "Enable Online AI Coach",
                        subtitle = if (s.aiMode == AiOperatingMode.ONLINE && s.onlineAiConsentGiven) {
                            "Active · Offline ML Kit always runs locally"
                        } else {
                            "Off · 100% private on-device AI only"
                        },
                        checked = s.aiMode == AiOperatingMode.ONLINE && s.onlineAiConsentGiven,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                showConsentDialog = true
                            } else {
                                viewModel.updateSettings {
                                    it.copy(
                                        aiMode = AiOperatingMode.OFFLINE,
                                        onlineAiConsentGiven = false
                                    )
                                }
                            }
                        }
                    )
                    GroupDivider()
                    InfoSettingRow(
                        label = "On-Device AI Status",
                        value = "ML Kit Face & Depth Ready",
                        valueColor = SuccessGreen
                    )
                }
            }

            // STORAGE & GALLERY
            item {
                SettingsGroup(title = "Gallery & Storage", icon = Icons.Outlined.FolderOpen) {
                    InfoSettingRow(
                        label = "Save Location",
                        value = "DCIM/PixelProAI/"
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Auto-Save to Gallery",
                        subtitle = "Immediately index photos & videos in MediaStore",
                        checked = s.autoSaveToGallery,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(autoSaveToGallery = c) } }
                    )
                    GroupDivider()
                    SwitchSettingRow(
                        label = "Preserve Original on Edit",
                        subtitle = "Always save edits as a new copy",
                        checked = s.preserveOriginalOnEdit,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(preserveOriginalOnEdit = c) } }
                    )
                }
            }

            // HARDWARE DIAGNOSTICS
            item {
                SettingsGroup(title = "Hardware Capabilities", icon = Icons.Outlined.Memory) {
                    InfoSettingRow("Camera2 Level", activeLens?.hardwareLevelLabel ?: "Detecting…")
                    GroupDivider()
                    InfoSettingRow(
                        "Max Photo Sensor",
                        activeLens?.maxPhotoSize?.let { Camera2CapabilityDetector.megapixelsLabel(it) } ?: "Auto"
                    )
                    GroupDivider()
                    InfoSettingRow(
                        "Manual Controls",
                        buildList {
                            if (activeLens?.supportsIso == true) add("ISO")
                            if (activeLens?.supportsShutterSpeed == true) add("Shutter")
                            if (activeLens?.supportsManualFocus == true) add("MF")
                            if (activeLens?.supportsRawDng == true) add("RAW/DNG")
                        }.joinToString(" · ").ifBlank { "EV / WB Auto" }
                    )
                    GroupDivider()
                    InfoSettingRow(
                        "Video Support",
                        buildString {
                            append(activeLens?.supportedVideoQualities?.joinToString(", ") { it.shortLabel } ?: "720p, 1080p")
                            if (activeLens?.supports60Fps == true) append(" · 60fps")
                            if (activeLens?.supportsSlowMotion == true) append(" · Slo-Mo")
                        }
                    )
                }
            }

            // LANGUAGE, PRIVACY & ABOUT
            item {
                SettingsGroup(title = "General & About", icon = Icons.Outlined.Info) {
                    DropdownSettingRow(
                        label = "Language",
                        currentValue = s.language,
                        options = listOf("English" to "English", "System Default" to "System Default"),
                        onSelect = { lang -> viewModel.updateSettings { it.copy(language = lang) } }
                    )
                    GroupDivider()
                    InfoSettingRow(
                        label = "Privacy",
                        value = "Zero telemetry · Photos stay local"
                    )
                    GroupDivider()
                    InfoSettingRow(
                        label = "Version",
                        value = "Pixel Pro AI Camera 1.0"
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Explicit User Consent Dialog for Online AI
    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            containerColor = ObsidianSurface,
            titleContentColor = CameraOnDark,
            textContentColor = CameraOnDarkMuted,
            icon = { Icon(Icons.Outlined.PrivacyTip, null, tint = PixelBlue) },
            title = { Text("Enable Online AI Coach?") },
            text = {
                Text(
                    "Only when you explicitly tap the AI Scene Coach or Critique button, a downscaled preview image is sent securely via Firebase AI Logic for lighting and composition suggestions. Basic camera capture, HDR+, Night Sight, Portrait bokeh, and editing always run 100% offline on your device."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateSettings {
                            it.copy(
                                aiMode = AiOperatingMode.ONLINE,
                                onlineAiConsentGiven = true
                            )
                        }
                        showConsentDialog = false
                    }
                ) {
                    Text("Enable Online AI", color = PixelAmber, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) {
                    Text("Stay Offline", color = CameraOnDark)
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        ) {
            Icon(icon, null, tint = PixelAmber, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = PixelAmber
            )
        }
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        color = ObsidianOutlineSubtle,
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
private fun SwitchSettingRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = CameraOnDark)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CameraOnDarkMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CameraBlack,
                checkedTrackColor = PixelAmber,
                uncheckedThumbColor = CameraOnDarkMuted,
                uncheckedTrackColor = ObsidianSurfaceVariant
            )
        )
    }
}

@Composable
private fun <T> DropdownSettingRow(
    label: String,
    currentValue: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = CameraOnDark)
            Text(currentValue, style = MaterialTheme.typography.labelMedium, color = PixelAmber)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(ObsidianSurfaceVariant)
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text, color = CameraOnDark) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun InfoSettingRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = CameraOnDarkMuted
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = CameraOnDark)
        Text(value, style = MaterialTheme.typography.labelMedium, color = valueColor)
    }
}

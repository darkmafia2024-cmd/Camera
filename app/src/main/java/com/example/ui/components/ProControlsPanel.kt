package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.camera.Camera2CapabilityDetector
import com.example.camera.LensCapability
import com.example.camera.ProManualSettings
import com.example.camera.WhiteBalancePreset
import com.example.ui.theme.CameraOnDark
import com.example.ui.theme.CameraOnDarkMuted
import com.example.ui.theme.GlassPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.PixelAmber
import com.example.ui.theme.PixelBlue
import kotlin.math.roundToInt

private enum class ProControlTab(val label: String) {
    EV("EV"),
    ISO("ISO"),
    SHUTTER("S"),
    FOCUS("MF"),
    WB("WB")
}

@Composable
fun ProControlsPanel(
    lens: LensCapability?,
    proSettings: ProManualSettings,
    exposureIndex: Int,
    exposureMin: Int,
    exposureMax: Int,
    exposureStep: Float,
    onUpdatePro: ((ProManualSettings) -> ProManualSettings) -> Unit,
    onExposureChange: (Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val availableTabs = remember(lens) {
        buildList {
            if (exposureMax > exposureMin) add(ProControlTab.EV)
            if (lens?.supportsIso == true) add(ProControlTab.ISO)
            if (lens?.supportsShutterSpeed == true) add(ProControlTab.SHUTTER)
            if (lens?.supportsManualFocus == true) add(ProControlTab.FOCUS)
            if ((lens?.supportedAwbModes?.size ?: 0) > 1) add(ProControlTab.WB)
        }
    }
    if (availableTabs.isEmpty()) return

    var activeTab by remember(availableTabs) { mutableStateOf(availableTabs.first()) }

    Surface(
        color = GlassPill,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            // Parameter tabs showing real active values
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableTabs.forEach { tab ->
                    val selected = tab == activeTab
                    val valueLabel = when (tab) {
                        ProControlTab.EV -> String.format("%+.1f", exposureIndex * exposureStep)
                        ProControlTab.ISO -> if (proSettings.isoEnabled) "${proSettings.isoValue}" else "AUTO"
                        ProControlTab.SHUTTER -> if (proSettings.shutterEnabled) {
                            Camera2CapabilityDetector.formatShutterSpeed(proSettings.shutterSpeedNs)
                        } else "AUTO"
                        ProControlTab.FOCUS -> if (proSettings.focusEnabled) {
                            String.format("%.1fD", proSettings.focusDistanceDiopters)
                        } else "AF"
                        ProControlTab.WB -> proSettings.whiteBalancePreset.label
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) PixelAmber.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { activeTab = tab }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("pro_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) PixelAmber else CameraOnDarkMuted
                        )
                        Text(
                            text = valueLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) PixelAmber else CameraOnDark
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                if (lens?.supportsRawDng == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, PixelBlue.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "RAW OK",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelBlue
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onReset() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("pro_reset_button")
                ) {
                    Text(
                        text = "RESET",
                        style = MaterialTheme.typography.labelSmall,
                        color = CameraOnDarkMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Active slider / selector using hardware-verified bounds
            when (activeTab) {
                ProControlTab.EV -> {
                    Slider(
                        value = exposureIndex.toFloat(),
                        onValueChange = { onExposureChange(it.roundToInt()) },
                        valueRange = exposureMin.toFloat()..exposureMax.toFloat(),
                        steps = (exposureMax - exposureMin - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = PixelAmber,
                            activeTrackColor = PixelAmber
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ProControlTab.ISO -> {
                    val min = (lens?.isoMin ?: 100).toFloat()
                    val max = (lens?.isoMax ?: 3200).toFloat()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AutoChip(active = !proSettings.isoEnabled) {
                            onUpdatePro { it.copy(isoEnabled = false) }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Slider(
                            value = proSettings.isoValue.toFloat().coerceIn(min, max),
                            onValueChange = {
                                onUpdatePro { s ->
                                    s.copy(isoEnabled = true, isoValue = (it / 25f).roundToInt() * 25)
                                }
                            },
                            valueRange = min..max,
                            colors = SliderDefaults.colors(
                                thumbColor = PixelAmber,
                                activeTrackColor = PixelAmber
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                ProControlTab.SHUTTER -> {
                    val shutterStops = remember(lens) {
                        val minNs = lens?.exposureTimeMinNs ?: 1_000_000L
                        val maxNs = lens?.exposureTimeMaxNs ?: 500_000_000L
                        listOf(
                            250_000L, 500_000L, 1_000_000L, 2_000_000L, 4_000_000L,
                            8_000_000L, 16_666_667L, 33_333_333L, 66_666_667L,
                            125_000_000L, 250_000_000L, 500_000_000L, 1_000_000_000L
                        ).filter { it in minNs..maxNs }
                            .ifEmpty { listOf(minNs, maxNs) }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AutoChip(active = !proSettings.shutterEnabled) {
                            onUpdatePro { it.copy(shutterEnabled = false) }
                        }
                        shutterStops.forEach { ns ->
                            val selected = proSettings.shutterEnabled && proSettings.shutterSpeedNs == ns
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) PixelAmber else Color.White.copy(alpha = 0.08f))
                                    .clickable {
                                        onUpdatePro { it.copy(shutterEnabled = true, shutterSpeedNs = ns) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = Camera2CapabilityDetector.formatShutterSpeed(ns),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.Black else CameraOnDark
                                )
                            }
                        }
                    }
                }
                ProControlTab.FOCUS -> {
                    val maxDist = (lens?.minFocusDistance ?: 10f).coerceAtLeast(0.5f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AutoChip(active = !proSettings.focusEnabled) {
                            onUpdatePro { it.copy(focusEnabled = false) }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Slider(
                            value = proSettings.focusDistanceDiopters.coerceIn(0f, maxDist),
                            onValueChange = {
                                onUpdatePro { s -> s.copy(focusEnabled = true, focusDistanceDiopters = it) }
                            },
                            valueRange = 0f..maxDist,
                            colors = SliderDefaults.colors(
                                thumbColor = PixelAmber,
                                activeTrackColor = PixelAmber
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                ProControlTab.WB -> {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WhiteBalancePreset.entries.forEach { wb ->
                            val selected = proSettings.whiteBalancePreset == wb
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) PixelAmber else Color.White.copy(alpha = 0.08f))
                                    .clickable { onUpdatePro { it.copy(whiteBalancePreset = wb) } }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = wb.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.Black else CameraOnDark
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoChip(active: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PixelAmber else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = "AUTO",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (active) Color.Black else CameraOnDark
        )
    }
}

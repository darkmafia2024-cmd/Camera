package com.example.ui.editor

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.processing.CropAspect
import com.example.processing.EditorFilterPreset
import com.example.ui.theme.CameraBlack
import com.example.ui.theme.CameraOnDark
import com.example.ui.theme.CameraOnDarkMuted
import com.example.ui.theme.GlassPill
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.PixelAmber
import com.example.ui.theme.PixelBlue
import com.example.ui.theme.RecordRed
import kotlin.math.roundToInt

private val adjustmentNames = listOf(
    "Brightness", "Contrast", "Saturation", "Temp",
    "Tint", "Sharpness", "Highlights", "Shadows"
)

@Composable
fun PhotoEditorScreen(
    imageUri: Uri,
    viewModel: PhotoEditorViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(imageUri) {
        viewModel.loadImage(imageUri)
    }

    LaunchedEffect(uiState.savedUri) {
        if (uiState.savedUri != null) {
            onSaved()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Editor Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), tint = CameraOnDark)
            }
            Text(
                text = "Photo Editor",
                style = MaterialTheme.typography.titleMedium,
                color = CameraOnDark
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = viewModel::resetAll, modifier = Modifier.testTag("editor_reset_button")) {
                    Icon(Icons.Outlined.Refresh, "Reset edits", tint = CameraOnDarkMuted)
                }
                IconButton(
                    onClick = viewModel::applyAiAutoEnhance,
                    modifier = Modifier.testTag("editor_ai_enhance_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, "AI Auto Enhance", tint = PixelBlue)
                }
                Button(
                    onClick = viewModel::saveEditedCopy,
                    enabled = !uiState.isSaving && uiState.originalBitmap != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelAmber,
                        contentColor = CameraBlack
                    ),
                    modifier = Modifier
                        .padding(start = 4.dp, end = 4.dp)
                        .height(40.dp)
                        .testTag("editor_save_copy_button")
                ) {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(
                            color = CameraBlack,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Preview Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CameraBlack)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            viewModel.setComparingOriginal(true)
                            tryAwaitRelease()
                            viewModel.setComparingOriginal(false)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator(color = PixelAmber)
            } else {
                val bmp = if (uiState.showOriginalComparison) uiState.originalBitmap else uiState.previewBitmap
                bmp?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = "Edited photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp)
                    )
                }
            }

            if (uiState.isRendering) {
                CircularProgressIndicator(
                    color = PixelAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .size(20.dp)
                )
            }

            // Hold-to-compare badge
            Surface(
                color = GlassPill,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Compare, null, tint = PixelAmber, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (uiState.showOriginalComparison) "ORIGINAL" else "Hold to compare",
                        style = MaterialTheme.typography.labelSmall,
                        color = CameraOnDark
                    )
                }
            }

            uiState.statusMessage?.let { msg ->
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = PixelAmber,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    color = RecordRed.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clickable { viewModel.clearMessage() }
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Bottom Controls Panel
        Surface(color = ObsidianSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 10.dp)) {
                when (uiState.selectedTool) {
                    EditorTool.ADJUST -> {
                        val adjName = uiState.selectedAdjustment
                        val value = when (adjName) {
                            "Brightness" -> uiState.params.brightness
                            "Contrast" -> uiState.params.contrast
                            "Saturation" -> uiState.params.saturation
                            "Temp" -> uiState.params.temperature
                            "Tint" -> uiState.params.tint
                            "Sharpness" -> uiState.params.sharpness
                            "Highlights" -> uiState.params.highlights
                            else -> uiState.params.shadows
                        }
                        val range = if (adjName == "Sharpness") 0f..1f else -1f..1f

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = adjName,
                                style = MaterialTheme.typography.labelMedium,
                                color = CameraOnDarkMuted,
                                modifier = Modifier.width(80.dp)
                            )
                            Slider(
                                value = value,
                                onValueChange = { v ->
                                    viewModel.updateParams { p ->
                                        when (adjName) {
                                            "Brightness" -> p.copy(brightness = v)
                                            "Contrast" -> p.copy(contrast = v)
                                            "Saturation" -> p.copy(saturation = v)
                                            "Temp" -> p.copy(temperature = v)
                                            "Tint" -> p.copy(tint = v)
                                            "Sharpness" -> p.copy(sharpness = v)
                                            "Highlights" -> p.copy(highlights = v)
                                            else -> p.copy(shadows = v)
                                        }
                                    }
                                },
                                valueRange = range,
                                colors = SliderDefaults.colors(
                                    thumbColor = PixelAmber,
                                    activeTrackColor = PixelAmber
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(value * 100f).roundToInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = PixelAmber,
                                modifier = Modifier.width(36.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            adjustmentNames.forEach { name ->
                                val selected = name == adjName
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) PixelAmber.copy(alpha = 0.16f) else ObsidianSurfaceVariant)
                                        .clickable { viewModel.selectAdjustment(name) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) PixelAmber else CameraOnDark
                                    )
                                }
                            }
                        }
                    }

                    EditorTool.FILTERS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorFilterPreset.entries.forEach { preset ->
                                val selected = preset == uiState.params.filterPreset
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) PixelAmber else ObsidianSurfaceVariant)
                                        .border(
                                            1.dp,
                                            if (selected) PixelAmber else ObsidianOutlineSubtle,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { viewModel.setFilter(preset) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) CameraBlack else CameraOnDark
                                    )
                                }
                            }
                        }
                    }

                    EditorTool.CROP -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = ObsidianSurfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.rotate90() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.RotateRight, "Rotate 90°", tint = PixelAmber, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("90°", style = MaterialTheme.typography.labelMedium, color = CameraOnDark)
                                }
                            }

                            CropAspect.entries.forEach { aspect ->
                                val selected = aspect == uiState.params.cropAspect
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) PixelAmber else ObsidianSurfaceVariant)
                                        .clickable { viewModel.setCrop(aspect) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = aspect.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) CameraBlack else CameraOnDark
                                    )
                                }
                            }
                        }
                    }

                    EditorTool.PORTRAIT -> {
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Portrait Bokeh Blur (ML Kit Depth)", style = MaterialTheme.typography.labelMedium, color = CameraOnDark)
                                Text(
                                    text = "${(uiState.params.portraitBlur * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PixelAmber
                                )
                            }
                            Slider(
                                value = uiState.params.portraitBlur,
                                onValueChange = { v -> viewModel.updateParams { it.copy(portraitBlur = v) } },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = PixelAmber,
                                    activeTrackColor = PixelAmber
                                )
                            )
                            Text(
                                text = "Applies real on-device person segmentation blur when a subject is detected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CameraOnDarkMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Tool Switcher Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    EditorTool.entries.forEach { tool ->
                        val selected = tool == uiState.selectedTool
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) PixelAmber.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable { viewModel.selectTool(tool) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("editor_tool_${tool.name.lowercase()}")
                        ) {
                            Text(
                                text = tool.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) PixelAmber else CameraOnDarkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

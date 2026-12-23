package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.CameraMode
import com.example.camera.FaceOverlayBox
import com.example.camera.GridMode
import com.example.ui.theme.CameraBlack
import com.example.ui.theme.CameraOnDark
import com.example.ui.theme.CameraOnDarkMuted
import com.example.ui.theme.GlassPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.PixelAmber
import com.example.ui.theme.PixelBlue
import com.example.ui.theme.RecordRed
import kotlin.math.roundToInt

@Composable
fun ShutterButton(
    mode: CameraMode,
    isRecording: Boolean,
    isCapturing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 450f),
        label = "shutter_scale"
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            isRecording -> RecordRed
            mode.isVideo -> RecordRed
            mode == CameraMode.NIGHT -> PixelAmber
            mode == CameraMode.PRO -> PixelAmber
            else -> CameraOnDark
        },
        label = "shutter_color"
    )
    val innerSize by animateDpAsState(
        targetValue = when {
            isRecording -> 28.dp
            isCapturing -> 52.dp
            else -> 60.dp
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 360f),
        label = "shutter_inner_size"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 8.dp else 32.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 360f),
        label = "shutter_corner"
    )

    val cd = when {
        isRecording -> "Stop recording"
        mode.isVideo -> "Start recording"
        else -> "Capture photo"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(80.dp)
            .scale(scale)
            .clip(CircleShape)
            .border(3.5.dp, CameraOnDark.copy(alpha = 0.92f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                enabled = !isCapturing || mode == CameraMode.PANORAMA,
                onClick = onClick
            )
            .semantics { contentDescription = cd }
            .testTag("shutter_button")
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerColor)
        )
    }
}

@Composable
fun ModeSelectorCarousel(
    modes: List<CameraMode>,
    selectedMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        modes.forEach { mode ->
            val selected = mode == selectedMode
            val textColor by animateColorAsState(
                targetValue = if (selected) PixelAmber else CameraOnDarkMuted,
                label = "mode_color"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) PixelAmber.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onSelectMode(mode) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("mode_${mode.name.lowercase()}")
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 1.0.sp
                    ),
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ZoomPillBar(
    currentZoom: Float,
    minZoom: Float,
    maxZoom: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom < 0.85f) add(minZoom)
            add(1f)
            if (maxZoom >= 2f) add(2f)
            if (maxZoom >= 5f) add(5f)
        }
    }

    Surface(
        color = GlassPill,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(28.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { preset ->
                val isSelected = kotlin.math.abs(currentZoom - preset) < 0.25f ||
                    (preset == presets.last() && currentZoom > preset)
                val label = if (isSelected && kotlin.math.abs(currentZoom - preset) > 0.12f) {
                    String.format("%.1f×", currentZoom)
                } else {
                    if (preset < 1f) String.format("%.1f×", preset) else "${preset.roundToInt()}×"
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (isSelected) CameraOnDark.copy(alpha = 0.2f) else Color.Transparent)
                        .clickable { onSelectZoom(preset) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("zoom_${preset.toInt()}x")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) PixelAmber else CameraOnDark
                    )
                }
            }
        }
    }
}

@Composable
fun CameraGridOverlay(
    gridMode: GridMode,
    modifier: Modifier = Modifier
) {
    if (gridMode == GridMode.OFF) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.28f)
        val stroke = 1.dp.toPx()

        when (gridMode) {
            GridMode.RULE_OF_THIRDS -> {
                for (i in 1..2) {
                    val x = size.width * i / 3f
                    val y = size.height * i / 3f
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), stroke)
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), stroke)
                }
            }
            GridMode.GOLDEN_RATIO -> {
                val phi = 0.382f
                val phi2 = 0.618f
                drawLine(lineColor, Offset(size.width * phi, 0f), Offset(size.width * phi, size.height), stroke)
                drawLine(lineColor, Offset(size.width * phi2, 0f), Offset(size.width * phi2, size.height), stroke)
                drawLine(lineColor, Offset(0f, size.height * phi), Offset(size.width, size.height * phi), stroke)
                drawLine(lineColor, Offset(0f, size.height * phi2), Offset(size.width, size.height * phi2), stroke)
            }
            GridMode.LEVEL -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val span = size.width * 0.22f
                drawLine(PixelAmber.copy(alpha = 0.7f), Offset(cx - span, cy), Offset(cx - 18.dp.toPx(), cy), 2.dp.toPx())
                drawLine(PixelAmber.copy(alpha = 0.7f), Offset(cx + 18.dp.toPx(), cy), Offset(cx + span, cy), 2.dp.toPx())
                drawCircle(PixelAmber.copy(alpha = 0.7f), radius = 4.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
            }
            GridMode.OFF -> Unit
        }
    }
}

@Composable
fun FaceDetectionOverlay(
    faces: List<FaceOverlayBox>,
    modifier: Modifier = Modifier
) {
    if (faces.isEmpty()) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val cornerLen = 14.dp.toPx()
        val strokeW = 2.dp.toPx()
        val color = PixelAmber.copy(alpha = 0.9f)

        faces.forEach { box ->
            val r = box.normalizedRect
            val left = r.left * size.width
            val top = r.top * size.height
            val right = r.right * size.width
            val bottom = r.bottom * size.height

            // Top-left bracket
            drawLine(color, Offset(left, top), Offset(left + cornerLen, top), strokeW)
            drawLine(color, Offset(left, top), Offset(left, top + cornerLen), strokeW)
            // Top-right bracket
            drawLine(color, Offset(right, top), Offset(right - cornerLen, top), strokeW)
            drawLine(color, Offset(right, top), Offset(right, top + cornerLen), strokeW)
            // Bottom-left bracket
            drawLine(color, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW)
            drawLine(color, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeW)
            // Bottom-right bracket
            drawLine(color, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeW)
            drawLine(color, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeW)
        }
    }
}

@Composable
fun FocusReticle(
    x: Float,
    y: Float,
    modifier: Modifier = Modifier
) {
    val sizePx = with(LocalDensity.current) { 72.dp.toPx() }
    Canvas(
        modifier = modifier
            .offset {
                IntOffset((x - sizePx / 2f).roundToInt(), (y - sizePx / 2f).roundToInt())
            }
            .size(72.dp)
    ) {
        val s = size.width
        val stroke = 1.8.dp.toPx()
        drawRoundRect(
            color = PixelAmber,
            topLeft = Offset.Zero,
            size = Size(s, s),
            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
            style = Stroke(stroke)
        )
        // Crosshair ticks
        val tick = 7.dp.toPx()
        drawLine(PixelAmber, Offset(s / 2f, 0f), Offset(s / 2f, tick), stroke)
        drawLine(PixelAmber, Offset(s / 2f, s - tick), Offset(s / 2f, s), stroke)
        drawLine(PixelAmber, Offset(0f, s / 2f), Offset(tick, s / 2f), stroke)
        drawLine(PixelAmber, Offset(s - tick, s / 2f), Offset(s, s / 2f), stroke)
    }
}

@Composable
fun LuminanceHistogram(
    bins: List<Float>,
    modifier: Modifier = Modifier
) {
    if (bins.isEmpty()) return
    Surface(
        color = CameraBlack.copy(alpha = 0.55f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Canvas(
                modifier = Modifier
                    .width(96.dp)
                    .height(32.dp)
            ) {
                val path = Path()
                val stepX = size.width / (bins.size - 1).coerceAtLeast(1)
                path.moveTo(0f, size.height)
                bins.forEachIndexed { idx, value ->
                    val px = idx * stepX
                    val py = size.height * (1f - value.coerceIn(0f, 1f))
                    path.lineTo(px, py)
                }
                path.lineTo(size.width, size.height)
                path.close()

                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        listOf(
                            PixelBlue.copy(alpha = 0.85f),
                            PixelBlue.copy(alpha = 0.15f)
                        )
                    )
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "LUMA HIST",
                style = MaterialTheme.typography.labelSmall,
                color = CameraOnDarkMuted
            )
        }
    }
}

@Composable
fun CompactEvSliderBar(
    exposureIndex: Int,
    exposureMin: Int,
    exposureMax: Int,
    exposureStep: Float,
    onExposureChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (exposureMax <= exposureMin) return
    val evVal = exposureIndex * exposureStep
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(GlassPill)
            .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 2.dp)
    ) {
        androidx.compose.material3.Icon(
            imageVector = Icons.Outlined.WbSunny,
            contentDescription = "Exposure compensation",
            tint = PixelAmber,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = String.format("%+.1f", evVal),
            style = MaterialTheme.typography.labelMedium,
            color = CameraOnDark,
            modifier = Modifier.width(38.dp)
        )
        Slider(
            value = exposureIndex.toFloat(),
            onValueChange = { onExposureChange(it.roundToInt()) },
            valueRange = exposureMin.toFloat()..exposureMax.toFloat(),
            steps = (exposureMax - exposureMin - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = PixelAmber,
                activeTrackColor = PixelAmber,
                inactiveTrackColor = CameraOnDark.copy(alpha = 0.25f)
            ),
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .testTag("ev_slider")
        )
    }
}

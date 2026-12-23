package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.camera.OnlineAiUiState
import com.example.ui.theme.CameraOnDark
import com.example.ui.theme.CameraOnDarkMuted
import com.example.ui.theme.ObsidianOutlineSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.PixelAmber
import com.example.ui.theme.PixelBlue
import com.example.ui.theme.RecordRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineAiAnalysisSheet(
    state: OnlineAiUiState,
    onDismiss: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        contentColor = CameraOnDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = PixelBlue,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Online AI Scene Coach",
                    style = MaterialTheme.typography.headlineSmall,
                    color = CameraOnDark
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            when (state) {
                OnlineAiUiState.Idle -> Unit
                OnlineAiUiState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = PixelBlue,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Analyzing framing, light & dynamic range…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CameraOnDarkMuted
                        )
                    }
                }
                is OnlineAiUiState.Error -> {
                    Surface(
                        color = RecordRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, RecordRed.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = RecordRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Online AI Unavailable",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RecordRed
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CameraOnDark
                            )
                            if (onRetry != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(onClick = onRetry) {
                                    Text("Retry", color = PixelAmber)
                                }
                            }
                        }
                    }
                }
                is OnlineAiUiState.Success -> {
                    val s = state.suggestion
                    Text(
                        text = s.sceneTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = PixelAmber
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = s.lightingAssessment,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CameraOnDarkMuted
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecommendationBadge("MODE", s.recommendedMode, Modifier.weight(1f))
                        RecommendationBadge("STYLE", s.recommendedStyle, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    if (s.compositionTips.isNotEmpty()) {
                        Text(
                            text = "SMART SUGGESTIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = CameraOnDarkMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        s.compositionTips.forEachIndexed { idx, tip ->
                            Row(
                                modifier = Modifier.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(6.dp)
                                        .background(PixelBlue, RoundedCornerShape(3.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = tip,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CameraOnDark
                                )
                            }
                        }
                    }

                    if (s.proSettingsHint.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = ObsidianSurfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(12.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "EXPOSURE HINT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PixelAmber
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = s.proSettingsHint,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = CameraOnDark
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
private fun RecommendationBadge(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = CameraOnDarkMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = CameraOnDark
            )
        }
    }
}

package com.example.ui.gallery

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.compose.rememberAsyncImagePainter
import coil.decode.VideoFrameDecoder
import com.example.R
import com.example.storage.GalleryMediaItem
import com.example.storage.MediaExifInfo
import com.example.storage.MediaStorageManager
import com.example.ui.components.OnlineAiAnalysisSheet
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
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    onEditPhoto: (Uri) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDeleteItem by remember { mutableStateOf<GalleryMediaItem?>(null) }

    val videoImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }

    // Zero-permission Android Photo Picker for importing any photo into the Editor
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onEditPhoto(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    val selected = uiState.selectedItem
    if (selected != null) {
        BackHandler { viewModel.selectItem(null) }
        FullScreenMediaViewer(
            item = selected,
            onBack = { viewModel.selectItem(null) },
            onShare = {
                context.startActivity(
                    android.content.Intent.createChooser(
                        viewModel.createShareIntent(selected),
                        "Share media"
                    )
                )
            },
            onDelete = { pendingDeleteItem = selected },
            onEdit = { onEditPhoto(selected.uri) },
            onInfo = viewModel::loadExifForSelected,
            onAiAnalyze = viewModel::analyzeSelectedWithOnlineAi
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gallery_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = CameraOnDark
                        )
                    }
                    Column {
                        Text(
                            text = "DCIM / PixelProAI",
                            style = MaterialTheme.typography.titleMedium,
                            color = CameraOnDark
                        )
                        Text(
                            text = "${uiState.items.size} items saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = CameraOnDarkMuted
                        )
                    }
                }
                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("import_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = "Import photo to editor",
                        tint = PixelAmber
                    )
                }
            }

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PixelAmber)
                }
            } else if (uiState.items.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = ObsidianSurfaceVariant,
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = PixelAmber,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.gallery_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = CameraOnDark
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.gallery_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CameraOnDarkMuted,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.items, key = { "${it.isVideo}_${it.id}" }) { item ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianSurfaceVariant)
                                .clickable { viewModel.selectItem(item) }
                                .testTag("gallery_item_${item.id}")
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(
                                    model = item.uri,
                                    imageLoader = videoImageLoader
                                ),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.isVideo) {
                                Surface(
                                    color = CameraBlack.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Outlined.PlayArrow,
                                            contentDescription = "Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = MediaStorageManager.formatDuration(item.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            containerColor = ObsidianSurface,
            titleContentColor = CameraOnDark,
            textContentColor = CameraOnDarkMuted,
            title = { Text("Delete ${if (item.isVideo) "video" else "photo"}?") },
            text = { Text("${item.displayName} will be permanently removed from DCIM/PixelProAI/.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteItem(item)
                        pendingDeleteItem = null
                    }
                ) {
                    Text("Delete", color = RecordRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancel", color = CameraOnDark)
                }
            }
        )
    }

    // EXIF Info Sheet
    if (uiState.showInfoSheet && uiState.exifInfo != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissInfoSheet,
            containerColor = ObsidianSurface,
            contentColor = CameraOnDark
        ) {
            ExifInfoContent(uiState.exifInfo!!)
        }
    }

    // Online AI Photo Critique Sheet
    if (uiState.showAiSheet) {
        OnlineAiAnalysisSheet(
            state = uiState.onlineAiState,
            onDismiss = viewModel::dismissAiSheet,
            onRetry = viewModel::analyzeSelectedWithOnlineAi
        )
    }
}

@Composable
private fun FullScreenMediaViewer(
    item: GalleryMediaItem,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onInfo: () -> Unit,
    onAiAnalyze: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CameraBlack)
    ) {
        if (item.isVideo) {
            CinemaVideoPlayer(
                uri = item.uri,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
        } else {
            Image(
                painter = rememberAsyncImagePainter(item.uri),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
        }

        // Top viewer bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(CameraBlack.copy(alpha = 0.55f))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), tint = CameraOnDark)
            }
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = CameraOnDark,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            IconButton(onClick = onInfo, modifier = Modifier.testTag("viewer_info_button")) {
                Icon(Icons.Outlined.Info, stringResource(R.string.action_info), tint = CameraOnDark)
            }
        }

        // Bottom action deck
        Surface(
            color = GlassPill,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp, start = 16.dp, end = 16.dp)
                .border(1.dp, ObsidianOutlineSubtle, RoundedCornerShape(28.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShare, modifier = Modifier.testTag("viewer_share_button")) {
                    Icon(Icons.Outlined.Share, stringResource(R.string.action_share), tint = CameraOnDark)
                }
                if (!item.isVideo) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("viewer_edit_button")) {
                        Icon(Icons.Outlined.Edit, stringResource(R.string.action_edit), tint = PixelAmber)
                    }
                    IconButton(onClick = onAiAnalyze, modifier = Modifier.testTag("viewer_ai_button")) {
                        Icon(Icons.Outlined.AutoAwesome, stringResource(R.string.action_ai_analyze), tint = PixelBlue)
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("viewer_delete_button")) {
                    Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.action_delete), tint = RecordRed)
                }
            }
        }
    }
}

@Composable
private fun CinemaVideoPlayer(
    uri: Uri,
    modifier: Modifier = Modifier
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }

    LaunchedEffect(isPlaying, videoViewRef) {
        while (isPlaying) {
            videoViewRef?.let { vv ->
                runCatching {
                    positionMs = vv.currentPosition.toLong()
                    if (vv.duration > 0) durationMs = vv.duration.toLong()
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(uri)
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        durationMs = mp.duration.toLong().coerceAtLeast(1L)
                        start()
                        isPlaying = true
                    }
                    videoViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .clickable {
                    videoViewRef?.let { vv ->
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        } else {
                            vv.start()
                            isPlaying = true
                        }
                    }
                }
        )

        // Sleek floating playback scrubber above bottom deck
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 20.dp, end = 20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(GlassPill)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            IconButton(
                onClick = {
                    videoViewRef?.let { vv ->
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        } else {
                            vv.start()
                            isPlaying = true
                        }
                    }
                }
            ) {
                Icon(
                    if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = CameraOnDark
                )
            }
            Text(
                text = MediaStorageManager.formatDuration(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = CameraOnDark
            )
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { pos ->
                    positionMs = pos.toLong()
                    videoViewRef?.seekTo(pos.toInt())
                },
                valueRange = 0f..durationMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = PixelAmber,
                    activeTrackColor = PixelAmber
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            Text(
                text = MediaStorageManager.formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = CameraOnDarkMuted
            )
        }
    }
}

@Composable
private fun ExifInfoContent(info: MediaExifInfo) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Media Details",
            style = MaterialTheme.typography.headlineSmall,
            color = CameraOnDark
        )
        Text(
            text = info.fileName,
            style = MaterialTheme.typography.bodySmall,
            color = PixelAmber
        )
        Spacer(modifier = Modifier.height(6.dp))
        InfoRow("Resolution", info.resolution)
        InfoRow("File Size", info.fileSizeFormatted)
        InfoRow("Captured", info.dateTaken)
        InfoRow("Device", info.cameraModel)
        info.durationFormatted?.let { InfoRow("Duration", it) }
        InfoRow("Exposure", "${info.shutterSpeed}  ·  ${info.aperture}  ·  ${info.iso}")
        InfoRow("Focal Length", info.focalLength)
        InfoRow("Location", info.locationPath)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CameraOnDarkMuted)
        Text(value, style = MaterialTheme.typography.labelMedium, color = CameraOnDark)
    }
}

package com.example.ui.gallery

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.OnlineAiEngine
import com.example.camera.AiOperatingMode
import com.example.camera.OnlineAiUiState
import com.example.storage.GalleryMediaItem
import com.example.storage.MediaExifInfo
import com.example.storage.MediaStorageManager
import com.example.storage.SettingsRepository
import com.example.utils.PermissionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GalleryUiState(
    val isLoading: Boolean = true,
    val items: List<GalleryMediaItem> = emptyList(),
    val selectedItem: GalleryMediaItem? = null,
    val exifInfo: MediaExifInfo? = null,
    val showInfoSheet: Boolean = false,
    val onlineAiState: OnlineAiUiState = OnlineAiUiState.Idle,
    val showAiSheet: Boolean = false,
    val message: String? = null
)

class GalleryViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val storageManager = MediaStorageManager(appContext)
    private val settingsRepo = SettingsRepository(appContext)
    private val onlineAiEngine = OnlineAiEngine()

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val loaded = storageManager.loadGalleryMedia()
            _uiState.update {
                val updatedSelected = it.selectedItem?.let { sel ->
                    loaded.firstOrNull { item -> item.uri == sel.uri }
                }
                it.copy(isLoading = false, items = loaded, selectedItem = updatedSelected)
            }
        }
    }

    fun selectItem(item: GalleryMediaItem?) {
        _uiState.update { it.copy(selectedItem = item, exifInfo = null, showInfoSheet = false) }
    }

    fun loadExifForSelected() {
        val item = _uiState.value.selectedItem ?: return
        viewModelScope.launch {
            val info = storageManager.readExifInfo(item)
            _uiState.update { it.copy(exifInfo = info, showInfoSheet = true) }
        }
    }

    fun dismissInfoSheet() {
        _uiState.update { it.copy(showInfoSheet = false) }
    }

    fun deleteItem(item: GalleryMediaItem, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = storageManager.deleteMedia(item.uri)
            if (ok) {
                _uiState.update {
                    it.copy(
                        selectedItem = if (it.selectedItem?.uri == item.uri) null else it.selectedItem,
                        message = "Deleted ${item.displayName}"
                    )
                }
                refresh()
                onDone()
            } else {
                _uiState.update { it.copy(message = "Could not delete file.") }
            }
        }
    }

    fun createShareIntent(item: GalleryMediaItem): Intent =
        storageManager.buildShareIntent(item.uri, item.mimeType)

    fun analyzeSelectedWithOnlineAi() {
        val item = _uiState.value.selectedItem ?: return
        if (item.isVideo) return
        viewModelScope.launch {
            val settings = settingsRepo.settingsFlow.first()
            if (settings.aiMode != AiOperatingMode.ONLINE || !settings.onlineAiConsentGiven) {
                _uiState.update {
                    it.copy(
                        showAiSheet = true,
                        onlineAiState = OnlineAiUiState.Error(
                            "Online AI is disabled. Enable Online AI with consent in Settings to run cloud scene critique."
                        )
                    )
                }
                return@launch
            }
            if (!PermissionManager.isNetworkAvailable(appContext)) {
                _uiState.update {
                    it.copy(
                        showAiSheet = true,
                        onlineAiState = OnlineAiUiState.Error("No internet connection available.")
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(showAiSheet = true, onlineAiState = OnlineAiUiState.Loading) }
            val bmp = storageManager.decodeBitmapSafely(item.uri, 896)
            if (bmp == null) {
                _uiState.update {
                    it.copy(onlineAiState = OnlineAiUiState.Error("Could not decode image."))
                }
                return@launch
            }
            val result = onlineAiEngine.analyzePhotoForSuggestions(bmp)
            bmp.recycle()
            result.onSuccess { sug ->
                _uiState.update { it.copy(onlineAiState = OnlineAiUiState.Success(sug)) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(onlineAiState = OnlineAiUiState.Error(err.localizedMessage ?: "AI analysis failed."))
                }
            }
        }
    }

    fun dismissAiSheet() {
        _uiState.update { it.copy(showAiSheet = false) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }
}

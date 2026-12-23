package com.example.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.processing.CropAspect
import com.example.processing.EditorFilterPreset
import com.example.processing.PhotoEditParams
import com.example.processing.PhotoEditorEngine
import com.example.storage.MediaStorageManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EditorTool(val label: String) {
    ADJUST("Adjust"),
    FILTERS("Filters"),
    CROP("Crop"),
    PORTRAIT("Bokeh")
}

data class PhotoEditorUiState(
    val sourceUri: Uri? = null,
    val originalBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val params: PhotoEditParams = PhotoEditParams(),
    val selectedTool: EditorTool = EditorTool.ADJUST,
    val selectedAdjustment: String = "Brightness",
    val isLoading: Boolean = true,
    val isRendering: Boolean = false,
    val isSaving: Boolean = false,
    val showOriginalComparison: Boolean = false,
    val savedUri: Uri? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val storageManager = MediaStorageManager(application.applicationContext)
    private val editorEngine = PhotoEditorEngine()

    private val _uiState = MutableStateFlow(PhotoEditorUiState())
    val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

    private var renderJob: Job? = null

    fun loadImage(uri: Uri) {
        if (_uiState.value.sourceUri == uri && _uiState.value.originalBitmap != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, sourceUri = uri, errorMessage = null) }
            val decoded = storageManager.decodeBitmapSafely(uri, maxDimension = 1280)
            if (decoded == null) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Unable to open photo for editing.")
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        originalBitmap = decoded,
                        previewBitmap = decoded,
                        params = PhotoEditParams()
                    )
                }
            }
        }
    }

    fun selectTool(tool: EditorTool) {
        _uiState.update { it.copy(selectedTool = tool) }
    }

    fun selectAdjustment(name: String) {
        _uiState.update { it.copy(selectedAdjustment = name) }
    }

    fun updateParams(transform: (PhotoEditParams) -> PhotoEditParams) {
        val next = transform(_uiState.value.params)
        _uiState.update { it.copy(params = next) }
        scheduleRender(next)
    }

    fun rotate90() {
        updateParams { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    fun setCrop(aspect: CropAspect) {
        updateParams { it.copy(cropAspect = aspect) }
    }

    fun setFilter(preset: EditorFilterPreset) {
        updateParams { it.copy(filterPreset = preset) }
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(showOriginalComparison = comparing) }
    }

    fun resetAll() {
        val orig = _uiState.value.originalBitmap
        _uiState.update {
            it.copy(params = PhotoEditParams(), previewBitmap = orig, statusMessage = "Reset to original")
        }
    }

    fun applyAiAutoEnhance() {
        val orig = _uiState.value.originalBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true) }
            val enhanced = editorEngine.computeAutoEnhance(orig)
            _uiState.update {
                it.copy(params = enhanced, statusMessage = "AI Auto-Enhance applied")
            }
            scheduleRender(enhanced, immediate = true)
        }
    }

    fun saveEditedCopy() {
        val uri = _uiState.value.sourceUri ?: return
        val currentParams = _uiState.value.params
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = runCatching {
                val fullRes = storageManager.decodeBitmapSafely(uri, maxDimension = 3072)
                    ?: error("Could not decode original photo at high resolution")
                val rendered = editorEngine.render(fullRes, currentParams)
                val saved = storageManager.saveBitmapToGallery(
                    bitmap = rendered,
                    prefix = "EDIT",
                    processingTag = currentParams.filterPreset.name,
                    quality = 96
                ).getOrThrow()
                if (rendered !== fullRes) rendered.recycle()
                fullRes.recycle()
                saved
            }
            result.onSuccess { savedUri ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedUri = savedUri,
                        statusMessage = "Edited copy saved to DCIM/PixelProAI/"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Failed to save edited copy."
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun scheduleRender(params: PhotoEditParams, immediate: Boolean = false) {
        val orig = _uiState.value.originalBitmap ?: return
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(60L)
            if (params.isIdentity()) {
                _uiState.update { it.copy(previewBitmap = orig, isRendering = false) }
                return@launch
            }
            _uiState.update { it.copy(isRendering = true) }
            val rendered = editorEngine.render(orig, params)
            _uiState.update { it.copy(previewBitmap = rendered, isRendering = false) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        renderJob?.cancel()
    }
}

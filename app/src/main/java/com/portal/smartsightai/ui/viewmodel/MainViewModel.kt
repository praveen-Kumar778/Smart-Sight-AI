package com.portal.smartsightai.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.portal.smartsightai.ai.DetectionResult
import com.portal.smartsightai.ai.ModelManager
import com.portal.smartsightai.data.HistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    val modelManager: ModelManager,
    private val historyRepository: HistoryRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _history = MutableStateFlow<List<DetectionResult>>(emptyList())
    val history: StateFlow<List<DetectionResult>> = _history.asStateFlow()

    fun captureAndAnalyze(bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true) }

            try {
                val result = modelManager.analyzeImage(bitmap)

                // Save to history
                historyRepository.saveAnalysis(result)

                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        currentAnalysis = result,
                        error = null
                    )
                }

                // Refresh history
                loadHistory()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        error = e.message
                    )
                }
            }
        }
    }

    fun loadHistory() {
        viewModelScope.launch {
            historyRepository.getAllAnalyses().collect { entities ->
                val results = entities.map { entity ->
                    historyRepository.convertToDetectionResult(entity)
                }
                _history.value = results
                _uiState.update { it.copy(history = results) }
            }
        }
    }

    fun deleteAnalysis(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteAnalysis(id)
            loadHistory()
        }
    }

    fun deleteAllHistory() {
        viewModelScope.launch {
            historyRepository.deleteAllHistory()
            loadHistory()
        }
    }

    fun cleanOldEntries() {
        viewModelScope.launch {
            historyRepository.cleanOldEntries()
            loadHistory()
        }
    }


    data class MainUiState(
        val isAnalyzing: Boolean = false,
        val currentAnalysis: DetectionResult? = null,
        val history: List<DetectionResult> = emptyList(),
        val error: String? = null
    )
}
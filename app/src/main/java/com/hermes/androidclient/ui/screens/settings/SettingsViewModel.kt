package com.hermes.androidclient.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hermes.androidclient.data.model.ModelInfo
import com.hermes.androidclient.data.preferences.AppPreferences
import com.hermes.androidclient.data.repository.HermesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val baseUrl: String = "",
    val apiKey: String = "",
    val selectedModel: String = "",
    val availableModels: List<ModelInfo> = emptyList(),
    val isLoadingModels: Boolean = false,
    val saveSuccess: Boolean = false,
    val errorMessage: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val repository = HermesRepository()

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    init {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    baseUrl = prefs.baseUrl.first(),
                    apiKey = prefs.apiKey.first(),
                    selectedModel = prefs.selectedModel.first()
                )
            }
        }
    }

    fun onBaseUrlChange(url: String) = _uiState.update { it.copy(baseUrl = url, saveSuccess = false) }
    fun onApiKeyChange(key: String) = _uiState.update { it.copy(apiKey = key, saveSuccess = false) }
    fun onModelSelected(model: String) = _uiState.update { it.copy(selectedModel = model, saveSuccess = false) }

    fun loadModels() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingModels = true, errorMessage = null) }
            repository.getModels(state.baseUrl, state.apiKey)
                .onSuccess { models ->
                    _uiState.update {
                        it.copy(
                            availableModels = models,
                            isLoadingModels = false,
                            selectedModel = if (it.selectedModel.isEmpty() && models.isNotEmpty())
                                models.first().id else it.selectedModel
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoadingModels = false, errorMessage = e.message) }
                }
        }
    }

    fun saveSettings() {
        val state = _uiState.value
        viewModelScope.launch {
            prefs.setBaseUrl(state.baseUrl)
            prefs.setApiKey(state.apiKey)
            prefs.setSelectedModel(state.selectedModel)
            _uiState.update { it.copy(saveSuccess = true, errorMessage = null) }
        }
    }
}

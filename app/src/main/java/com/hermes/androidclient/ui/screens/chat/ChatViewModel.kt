package com.hermes.androidclient.ui.screens.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hermes.androidclient.data.model.ChatMessage
import com.hermes.androidclient.data.model.MessageRole
import com.hermes.androidclient.data.model.ModelInfo
import com.hermes.androidclient.data.model.toApiMessage
import com.hermes.androidclient.data.preferences.AppPreferences
import com.hermes.androidclient.data.repository.HermesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isStreaming: Boolean = false,
    val selectedModel: String = "",
    val availableModels: List<ModelInfo> = emptyList(),
    val baseUrl: String = "",
    val systemPrompt: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: Int? = null,
    val errorMessage: String? = null
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val repository = HermesRepository()

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState

    private var streamingJob: Job? = null

    init {
        refreshSettings()
    }

    fun onInputChange(text: String) = _uiState.update { it.copy(inputText = text) }

    fun onModelSelected(modelId: String) {
        _uiState.update { it.copy(selectedModel = modelId) }
        viewModelScope.launch { prefs.setSelectedModel(modelId) }
    }

    fun dismissError() = _uiState.update { it.copy(errorMessage = null) }

    fun clearChat() = _uiState.update { it.copy(messages = emptyList()) }

    fun stopStreaming() {
        streamingJob?.cancel()
        _uiState.update { s ->
            s.copy(
                isStreaming = false,
                messages = s.messages.map { if (it.isStreaming) it.copy(isStreaming = false) else it }
            )
        }
    }

    fun refreshSettings() {
        viewModelScope.launch {
            val baseUrl = prefs.baseUrl.first()
            val apiKey = prefs.apiKey.first()
            val savedModel = prefs.selectedModel.first()
            val systemPrompt = prefs.systemPrompt.first()
            val temperature = prefs.temperature.first()
            val maxTokens = prefs.maxTokens.first()
            _uiState.update {
                it.copy(
                    baseUrl = baseUrl,
                    selectedModel = savedModel,
                    systemPrompt = systemPrompt,
                    temperature = temperature,
                    maxTokens = maxTokens
                )
            }
            repository.getModels(baseUrl, apiKey).onSuccess { models ->
                _uiState.update { state ->
                    val active = when {
                        savedModel.isNotEmpty() && models.any { it.id == savedModel } -> savedModel
                        models.isNotEmpty() -> models.first().id
                        else -> state.selectedModel
                    }
                    state.copy(availableModels = models, selectedModel = active)
                }
            }
        }
    }

    fun sendMessage() {
        val state = _uiState.value
        val text = state.inputText.trim()
        if (text.isEmpty() || state.isStreaming) return

        val userMessage = ChatMessage(role = MessageRole.USER, content = text)
        val assistantId = UUID.randomUUID().toString()

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                inputText = "",
                isStreaming = true,
                errorMessage = null
            )
        }

        streamingJob = viewModelScope.launch {
            val apiKey = prefs.apiKey.first()
            val currentState = _uiState.value
            val model = currentState.selectedModel.ifEmpty {
                currentState.availableModels.firstOrNull()?.id ?: run {
                    _uiState.update { it.copy(isStreaming = false, errorMessage = "Kein Agent ausgewählt") }
                    return@launch
                }
            }

            val sysMessages = if (currentState.systemPrompt.isNotBlank())
                listOf(ChatMessage(role = MessageRole.SYSTEM, content = currentState.systemPrompt).toApiMessage())
            else emptyList()
            val apiMessages = sysMessages + currentState.messages.map { it.toApiMessage() }

            _uiState.update {
                it.copy(
                    messages = it.messages + ChatMessage(
                        id = assistantId,
                        role = MessageRole.ASSISTANT,
                        content = "",
                        isStreaming = true
                    )
                )
            }

            try {
                repository.streamChat(
                    baseUrl = currentState.baseUrl,
                    apiKey = apiKey,
                    model = model,
                    messages = apiMessages,
                    temperature = currentState.temperature,
                    maxTokens = currentState.maxTokens
                ).collect { token ->
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { msg ->
                            if (msg.id == assistantId) msg.copy(content = msg.content + token) else msg
                        })
                    }
                }
                _uiState.update { s ->
                    s.copy(
                        isStreaming = false,
                        messages = s.messages.map { msg ->
                            if (msg.id == assistantId) msg.copy(isStreaming = false) else msg
                        }
                    )
                }
            } catch (e: Exception) {
                _uiState.update { s ->
                    s.copy(
                        isStreaming = false,
                        errorMessage = e.message,
                        messages = s.messages.map { msg ->
                            if (msg.id == assistantId) msg.copy(
                                isStreaming = false,
                                content = msg.content.ifEmpty { "[Fehler: ${e.message}]" }
                            ) else msg
                        }
                    )
                }
            }
        }
    }
}

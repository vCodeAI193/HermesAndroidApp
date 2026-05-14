package com.hermes.androidclient.data.repository

import com.hermes.androidclient.data.api.HermesApiClient
import com.hermes.androidclient.data.model.ApiMessage
import com.hermes.androidclient.data.model.ChatCompletionRequest
import com.hermes.androidclient.data.model.ModelInfo
import kotlinx.coroutines.flow.Flow

class HermesRepository(private val api: HermesApiClient = HermesApiClient()) {

    suspend fun getModels(baseUrl: String, apiKey: String): Result<List<ModelInfo>> =
        api.getModels(baseUrl, apiKey).map { it.data }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ApiMessage>,
        temperature: Float? = null,
        maxTokens: Int? = null
    ): Flow<String> = api.streamChat(
        baseUrl = baseUrl,
        apiKey = apiKey,
        request = ChatCompletionRequest(
            model = model,
            messages = messages,
            temperature = temperature?.toDouble(),
            maxTokens = maxTokens
        )
    )
}

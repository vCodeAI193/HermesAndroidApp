package com.hermes.androidclient.data.api

import com.hermes.androidclient.data.model.ChatCompletionRequest
import com.hermes.androidclient.data.model.ChatCompletionResponse
import com.hermes.androidclient.data.model.ModelsResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class HermesApiClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun getModels(baseUrl: String, apiKey: String): Result<ModelsResponse> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/v1/models")
                    .get()
                    .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }
                val body = response.body?.string()
                    ?: return@withContext Result.failure(Exception("Empty response"))
                Result.success(json.decodeFromString<ModelsResponse>(body))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        request: ChatCompletionRequest
    ): Flow<String> = flow {
        val requestJson = json.encodeToString(ChatCompletionRequest.serializer(), request.copy(stream = true))
        val body = requestJson.toRequestBody("application/json".toMediaType())

        val httpRequest = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/chat/completions")
            .post(body)
            .addHeader("Accept", "text/event-stream")
            .addHeader("Cache-Control", "no-cache")
            .apply { if (apiKey.isNotBlank()) addHeader("Authorization", "Bearer $apiKey") }
            .build()

        val response = client.newCall(httpRequest).execute()
        if (!response.isSuccessful) {
            throw Exception("HTTP ${response.code}: ${response.message}")
        }

        response.body?.use { responseBody ->
            responseBody.source().use { source ->
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data: ")) {
                        val data = line.removePrefix("data: ").trim()
                        if (data == "[DONE]") break
                        try {
                            val chunk = json.decodeFromString<ChatCompletionResponse>(data)
                            val content = chunk.choices.firstOrNull()?.delta?.content
                            if (!content.isNullOrEmpty()) emit(content)
                        } catch (_: Exception) {
                            // Skip malformed SSE chunks
                        }
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)
}

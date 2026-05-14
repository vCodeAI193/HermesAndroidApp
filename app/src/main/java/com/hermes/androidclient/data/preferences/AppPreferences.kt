package com.hermes.androidclient.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hermes_prefs")

class AppPreferences(private val context: Context) {

    companion object {
        val KEY_BASE_URL = stringPreferencesKey("base_url")
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_SELECTED_MODEL = stringPreferencesKey("selected_model")
        val KEY_SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val KEY_TEMPERATURE = stringPreferencesKey("temperature")
        val KEY_MAX_TOKENS = stringPreferencesKey("max_tokens")
        const val DEFAULT_BASE_URL = "http://127.0.0.1:8000"
        const val DEFAULT_TEMPERATURE = 0.7f
    }

    val baseUrl: Flow<String> = context.dataStore.data.map { it[KEY_BASE_URL] ?: DEFAULT_BASE_URL }
    val apiKey: Flow<String> = context.dataStore.data.map { it[KEY_API_KEY] ?: "" }
    val selectedModel: Flow<String> = context.dataStore.data.map { it[KEY_SELECTED_MODEL] ?: "" }
    val systemPrompt: Flow<String> = context.dataStore.data.map { it[KEY_SYSTEM_PROMPT] ?: "" }
    val temperature: Flow<Float> = context.dataStore.data.map { it[KEY_TEMPERATURE]?.toFloatOrNull() ?: DEFAULT_TEMPERATURE }
    val maxTokens: Flow<Int?> = context.dataStore.data.map { it[KEY_MAX_TOKENS]?.toIntOrNull() }

    suspend fun setBaseUrl(url: String) = context.dataStore.edit { it[KEY_BASE_URL] = url }
    suspend fun setApiKey(key: String) = context.dataStore.edit { it[KEY_API_KEY] = key }
    suspend fun setSelectedModel(model: String) = context.dataStore.edit { it[KEY_SELECTED_MODEL] = model }
    suspend fun setSystemPrompt(text: String) = context.dataStore.edit { it[KEY_SYSTEM_PROMPT] = text }
    suspend fun setTemperature(value: Float) = context.dataStore.edit { it[KEY_TEMPERATURE] = value.toString() }
    suspend fun setMaxTokens(value: Int?) = context.dataStore.edit {
        if (value != null) it[KEY_MAX_TOKENS] = value.toString() else it.remove(KEY_MAX_TOKENS)
    }
}

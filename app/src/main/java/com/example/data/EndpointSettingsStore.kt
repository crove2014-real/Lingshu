package com.example.data

import android.content.Context
import com.example.model.ApiEndpointConfig
import com.example.model.ApiProviderType
import com.google.firebase.FirebaseApp

private const val PREFS_ENDPOINTS = "lingshu_endpoint_settings"
private const val KEY_PROVIDER = "provider"
private const val KEY_OPENAI_BASE_URL = "openai_base_url"
private const val KEY_OPENAI_API_KEY = "openai_api_key"
private const val KEY_OPENAI_MODEL_ID = "openai_model_id"
private const val KEY_GEMINI_API_KEY = "gemini_api_key"
private const val KEY_GEMINI_BASE_URL = "gemini_base_url"
private const val KEY_GEMINI_MODEL_ID = "gemini_model_id"

class EndpointSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_ENDPOINTS, Context.MODE_PRIVATE)

    fun isFirebaseAvailable(): Boolean = try {
        FirebaseApp.getApps(appContext).isNotEmpty()
    } catch (_: Exception) {
        false
    }

    fun load(): ApiEndpointConfig {
        val savedProviderRaw = prefs.getString(KEY_PROVIDER, null)
        val defaultProvider = if (savedProviderRaw != null) {
            ApiProviderType.fromWire(savedProviderRaw)
        } else if (isFirebaseAvailable()) {
            ApiProviderType.FIREBASE_AI
        } else {
            // Standalone APK built without google-services.json defaults to custom endpoint mode.
            ApiProviderType.OPENAI_COMPATIBLE
        }

        return ApiEndpointConfig(
            provider = defaultProvider,
            openAiBaseUrl = prefs.getString(KEY_OPENAI_BASE_URL, "https://api.deepseek.com/v1")
                ?: "https://api.deepseek.com/v1",
            openAiApiKey = prefs.getString(KEY_OPENAI_API_KEY, "") ?: "",
            openAiModelId = prefs.getString(KEY_OPENAI_MODEL_ID, "deepseek-chat")
                ?: "deepseek-chat",
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: "",
            geminiBaseUrl = prefs.getString(
                KEY_GEMINI_BASE_URL,
                "https://generativelanguage.googleapis.com"
            ) ?: "https://generativelanguage.googleapis.com",
            geminiModelId = prefs.getString(KEY_GEMINI_MODEL_ID, "gemini-2.5-flash")
                ?: "gemini-2.5-flash"
        )
    }

    fun save(config: ApiEndpointConfig) {
        prefs.edit()
            .putString(KEY_PROVIDER, config.provider.wireName)
            .putString(KEY_OPENAI_BASE_URL, config.openAiBaseUrl.trim())
            .putString(KEY_OPENAI_API_KEY, config.openAiApiKey.trim())
            .putString(KEY_OPENAI_MODEL_ID, config.openAiModelId.trim())
            .putString(KEY_GEMINI_API_KEY, config.geminiApiKey.trim())
            .putString(KEY_GEMINI_BASE_URL, config.geminiBaseUrl.trim())
            .putString(KEY_GEMINI_MODEL_ID, config.geminiModelId.trim())
            .apply()
    }
}

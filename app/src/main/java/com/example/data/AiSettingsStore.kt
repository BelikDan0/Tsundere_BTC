package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.model.AiProvider
import com.example.model.AutoAnalysisInterval
import org.json.JSONArray

/**
 * Local on-device persistence for multi-provider AI settings:
 * - Selected provider (Gemini, OpenAI, DeepSeek, Claude, GigaChat/Custom)
 * - Per-provider API key (with built-in default fallback via BuildConfig.GEMINI_API_KEY for Gemini)
 * - Per-provider selected model and available models list
 * - Custom Base URL for GigaChat / OpenRouter / LM Studio / Proxy
 * - Auto-analysis interval
 */
class AiSettingsStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "btc_pulse_ai_settings"
        private const val KEY_PROVIDER = "selected_ai_provider"
        private const val KEY_CUSTOM_BASE_URL = "custom_openai_base_url"
        private const val KEY_AUTO_INTERVAL = "gemini_auto_interval_min"

        // Legacy Gemini keys for seamless migration
        private const val LEGACY_KEY_API_KEY = "gemini_api_key"
        private const val LEGACY_KEY_SELECTED_MODEL = "gemini_selected_model"
        private const val LEGACY_KEY_MODELS_JSON = "gemini_available_models_json"

        fun getBuiltInDefaultGeminiKey(): String {
            val envKey = runCatching { BuildConfig.GEMINI_API_KEY.trim() }.getOrDefault("")
            return if (envKey.isNotEmpty() && envKey != "MY_GEMINI_API_KEY" && envKey != "null") {
                envKey
            } else {
                ""
            }
        }

        fun hasBuiltInDefaultGeminiKey(): Boolean = getBuiltInDefaultGeminiKey().isNotEmpty()
    }

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadProvider(): AiProvider {
        val raw = prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.id)
        return AiProvider.fromId(raw)
    }

    fun saveProvider(provider: AiProvider) {
        prefs.edit().putString(KEY_PROVIDER, provider.id).apply()
    }

    fun loadApiKey(provider: AiProvider = loadProvider()): String {
        val providerSpecificKey = "api_key_${provider.id}"
        val saved = prefs.getString(providerSpecificKey, null)
        if (saved != null) return saved
        if (provider == AiProvider.GEMINI) {
            return prefs.getString(LEGACY_KEY_API_KEY, "") ?: ""
        }
        return ""
    }

    fun saveApiKey(provider: AiProvider, apiKey: String) {
        val cleaned = apiKey.trim()
        val editor = prefs.edit().putString("api_key_${provider.id}", cleaned)
        if (provider == AiProvider.GEMINI) {
            editor.putString(LEGACY_KEY_API_KEY, cleaned)
        }
        editor.apply()
    }

    fun resolveEffectiveApiKey(provider: AiProvider, userKey: String): String {
        val trimmed = userKey.trim()
        if (trimmed.isNotEmpty()) return trimmed
        return if (provider == AiProvider.GEMINI) {
            getBuiltInDefaultGeminiKey()
        } else {
            ""
        }
    }

    fun loadSelectedModel(provider: AiProvider = loadProvider()): String {
        val key = "selected_model_${provider.id}"
        val saved = prefs.getString(key, null)?.takeIf { it.isNotBlank() }
        if (saved != null) return saved
        if (provider == AiProvider.GEMINI) {
            val legacy = prefs.getString(LEGACY_KEY_SELECTED_MODEL, null)?.takeIf { it.isNotBlank() }
            if (legacy != null) return legacy
        }
        return provider.defaultModels.first()
    }

    fun saveSelectedModel(provider: AiProvider, modelId: String) {
        val cleaned = modelId.trim()
        val editor = prefs.edit().putString("selected_model_${provider.id}", cleaned)
        if (provider == AiProvider.GEMINI) {
            editor.putString(LEGACY_KEY_SELECTED_MODEL, cleaned)
        }
        editor.apply()
    }

    fun loadAvailableModels(provider: AiProvider = loadProvider()): List<String> {
        val key = "available_models_${provider.id}"
        val raw = prefs.getString(key, null)
            ?: if (provider == AiProvider.GEMINI) prefs.getString(LEGACY_KEY_MODELS_JSON, null) else null
        if (raw == null) return provider.defaultModels
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) list.add(item)
            }
            list.ifEmpty { provider.defaultModels }
        }.getOrElse { provider.defaultModels }
    }

    fun saveAvailableModels(provider: AiProvider, models: List<String>) {
        val arr = JSONArray()
        models.forEach { arr.put(it) }
        val editor = prefs.edit().putString("available_models_${provider.id}", arr.toString())
        if (provider == AiProvider.GEMINI) {
            editor.putString(LEGACY_KEY_MODELS_JSON, arr.toString())
        }
        editor.apply()
    }

    fun loadCustomBaseUrl(): String {
        return prefs.getString(KEY_CUSTOM_BASE_URL, AiProvider.GIGACHAT_CUSTOM.defaultBaseUrl)
            ?.takeIf { it.isNotBlank() }
            ?: AiProvider.GIGACHAT_CUSTOM.defaultBaseUrl
    }

    fun saveCustomBaseUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_BASE_URL, url.trim()).apply()
    }

    fun loadAutoInterval(): AutoAnalysisInterval {
        val mins = prefs.getInt(KEY_AUTO_INTERVAL, 0)
        return AutoAnalysisInterval.entries.firstOrNull { it.minutes == mins }
            ?: AutoAnalysisInterval.OFF
    }

    fun saveAutoInterval(interval: AutoAnalysisInterval) {
        prefs.edit().putInt(KEY_AUTO_INTERVAL, interval.minutes).apply()
    }
}

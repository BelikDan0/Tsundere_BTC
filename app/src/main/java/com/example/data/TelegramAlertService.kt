package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class TelegramAlertService(context: Context) {

    companion object {
        private const val PREFS_NAME = "btc_pulse_telegram_prefs"
        private const val KEY_BOT_TOKEN = "tg_bot_token"
        private const val KEY_CHAT_ID = "tg_chat_id"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_wakelock"
        private const val KEY_BACKGROUND_SERVICE_24X7 = "background_service_24x7_fgs"
        private const val KEY_LARGE_UI_SCALE = "ui_scale_large_mode"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    fun getBotToken(): String = prefs.getString(KEY_BOT_TOKEN, "") ?: ""

    fun saveBotToken(token: String) {
        prefs.edit().putString(KEY_BOT_TOKEN, token.trim()).apply()
    }

    fun getChatId(): String = prefs.getString(KEY_CHAT_ID, "") ?: ""

    fun saveChatId(chatId: String) {
        prefs.edit().putString(KEY_CHAT_ID, chatId.trim()).apply()
    }

    fun getKeepScreenOn(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)

    fun saveKeepScreenOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
    }

    fun getBackgroundService24x7(): Boolean = prefs.getBoolean(KEY_BACKGROUND_SERVICE_24X7, true)

    fun saveBackgroundService24x7(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BACKGROUND_SERVICE_24X7, enabled).apply()
    }

    fun getLargeUiScale(): Boolean = prefs.getBoolean(KEY_LARGE_UI_SCALE, false)

    fun saveLargeUiScale(isLarge: Boolean) {
        prefs.edit().putBoolean(KEY_LARGE_UI_SCALE, isLarge).apply()
    }

    suspend fun sendAlertMessage(
        botToken: String,
        chatId: String,
        text: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanToken = botToken.trim()
        val cleanChatId = chatId.trim()
        if (cleanToken.isBlank() || cleanChatId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Укажите Bot Token и Chat ID"))
        }

        runCatching {
            val url = "https://api.telegram.org/bot$cleanToken/sendMessage"
            val payload = JSONObject().apply {
                put("chat_id", cleanChatId)
                put("text", text)
            }
            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val desc = runCatching {
                        JSONObject(bodyStr).optString("description")
                    }.getOrNull().orEmpty()
                    val msg = if (desc.isNotBlank()) {
                        "Ошибка Telegram (${response.code}): $desc"
                    } else {
                        "HTTP ${response.code}"
                    }
                    throw IllegalStateException(msg)
                }
                "Сообщение доставлено в Telegram (чат $cleanChatId)"
            }
        }
    }
}

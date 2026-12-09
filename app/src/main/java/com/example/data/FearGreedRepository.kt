package com.example.data

import com.example.model.FearGreedIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class FearGreedRepository {

    companion object {
        private const val FNG_URL = "https://api.alternative.me/fng/?limit=1"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchCurrentIndex(): FearGreedIndex? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(FNG_URL)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val data = JSONObject(body).optJSONArray("data") ?: return@use null
                if (data.length() == 0) return@use null
                val entry = data.getJSONObject(0)
                val value = entry.optString("value").toIntOrNull()?.coerceIn(0, 100) ?: return@use null
                FearGreedIndex(
                    value = value,
                    labelRu = classifyRussian(value)
                )
            }
        }.getOrNull()
    }

    private fun classifyRussian(value: Int): String = when {
        value <= 24 -> "Крайний страх"
        value <= 44 -> "Страх"
        value <= 54 -> "Нейтрально"
        value <= 74 -> "Жадность"
        else -> "Крайняя жадность"
    }
}

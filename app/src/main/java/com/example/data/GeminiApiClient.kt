package com.example.data

import android.os.SystemClock
import com.example.model.AiChatMessage
import com.example.model.AiMarketAnalysis
import com.example.model.AiProvider
import com.example.model.KeyNewsImpact
import com.example.model.MarketSentiment
import com.example.model.NewsArticle
import com.example.model.SpotFuturesVerdict
import com.example.model.TerminalUiState
import com.example.ui.util.TerminalFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface ModelsFetchResult {
    data class Success(val models: List<String>) : ModelsFetchResult
    data class Error(val message: String) : ModelsFetchResult
}

sealed interface ModelPingResult {
    data class Success(val latencyMs: Long) : ModelPingResult
    data class Error(val message: String) : ModelPingResult
}

sealed interface MarketAnalysisResult {
    data class Success(val analysis: AiMarketAnalysis) : MarketAnalysisResult
    data class Error(val message: String) : MarketAnalysisResult
}

sealed interface MarketChatResult {
    data class Success(val answerText: String) : MarketChatResult
    data class Error(val message: String) : MarketChatResult
}

/**
 * Unified Multi-Provider AI Client supporting:
 * 1. Google Gemini (default, with /v1beta/models loader and built-in default key support)
 * 2. OpenAI (ChatGPT) — POST https://api.openai.com/v1/chat/completions
 * 3. DeepSeek — POST https://api.deepseek.com/chat/completions
 * 4. Anthropic (Claude) — POST https://api.anthropic.com/v1/messages (x-api-key, anthropic-version: 2023-06-01, anthropic-dangerous-direct-browser-access: true)
 * 5. GigaChat / Custom OpenAI-compatible API (OpenRouter, LM Studio, GigaChat Proxy) — custom Base URL + model + Bearer token
 */
class GeminiApiClient {

    companion object {
        private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val OPENAI_CHAT_URL = "https://api.openai.com/v1/chat/completions"
        private const val OPENAI_MODELS_URL = "https://api.openai.com/v1/models"
        private const val DEEPSEEK_CHAT_URL = "https://api.deepseek.com/chat/completions"
        private const val DEEPSEEK_MODELS_URL = "https://api.deepseek.com/models"
        private const val ANTHROPIC_MESSAGES_URL = "https://api.anthropic.com/v1/messages"
        private const val ANTHROPIC_VERSION = "2023-06-01"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val VALID_MODEL_REGEX = Regex("^[a-zA-Z0-9._:/-]+$")
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchAvailableModels(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String = ""
    ): ModelsFetchResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ModelsFetchResult.Error(
                "Введите API-ключ для ${provider.shortLabel}"
            )
        }

        when (provider) {
            AiProvider.GEMINI -> fetchGeminiModels(cleanKey)
            AiProvider.OPENAI -> fetchOpenAiCompatibleModels(OPENAI_MODELS_URL, cleanKey, provider)
            AiProvider.DEEPSEEK -> fetchOpenAiCompatibleModels(DEEPSEEK_MODELS_URL, cleanKey, provider)
            AiProvider.ANTHROPIC -> {
                ModelsFetchResult.Success(AiProvider.ANTHROPIC.defaultModels)
            }
            AiProvider.GIGACHAT_CUSTOM -> {
                val base = normalizeOpenAiBaseUrl(customBaseUrl)
                if (base.isEmpty()) {
                    return@withContext ModelsFetchResult.Error("Укажите корректный Base URL (https://...)")
                }
                fetchOpenAiCompatibleModels("$base/models", cleanKey, provider)
            }
        }
    }

    private fun fetchGeminiModels(cleanKey: String): ModelsFetchResult {
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/models")
            .header("x-goog-api-key", cleanKey)
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return ModelsFetchResult.Error(
                        mapHttpErrorToRussian(AiProvider.GEMINI, response.code, rawBody)
                    )
                }

                val root = JSONObject(rawBody)
                val modelsArray = root.optJSONArray("models") ?: JSONArray()
                val validModels = mutableListOf<String>()

                for (i in 0 until modelsArray.length()) {
                    val item = modelsArray.getJSONObject(i)
                    val methods = item.optJSONArray("supportedGenerationMethods") ?: continue
                    var supportsGenerate = false
                    for (m in 0 until methods.length()) {
                        if (methods.optString(m) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                    if (!supportsGenerate) continue

                    val rawName = item.optString("name")
                    val stripped = rawName.removePrefix("models/").trim()
                    if (stripped.isNotEmpty() && VALID_MODEL_REGEX.matches(stripped)) {
                        validModels.add(stripped)
                    }
                }

                if (validModels.isEmpty()) {
                    return ModelsFetchResult.Error(
                        "Не найдено моделей с поддержкой generateContent"
                    )
                }

                val prioritized = validModels.distinct().sortedWith(
                    compareBy<String>(
                        { geminiModelSortPriority(it) },
                        { it }
                    )
                )
                ModelsFetchResult.Success(prioritized)
            }
        } catch (e: IOException) {
            ModelsFetchResult.Error("Нет связи с сервером Gemini. Проверьте интернет.")
        } catch (e: Exception) {
            ModelsFetchResult.Error("Ошибка обработки списка моделей Gemini")
        }
    }

    private fun fetchOpenAiCompatibleModels(
        modelsUrl: String,
        cleanKey: String,
        provider: AiProvider
    ): ModelsFetchResult {
        val request = Request.Builder()
            .url(modelsUrl)
            .header("Authorization", "Bearer $cleanKey")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return ModelsFetchResult.Error(
                        mapHttpErrorToRussian(provider, response.code, rawBody)
                    )
                }
                val root = JSONObject(rawBody)
                val dataArr = root.optJSONArray("data") ?: JSONArray()
                val fetched = mutableListOf<String>()
                for (i in 0 until dataArr.length()) {
                    val id = dataArr.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                    if (id.isNotEmpty() && VALID_MODEL_REGEX.matches(id)) {
                        fetched.add(id)
                    }
                }
                val combined = (provider.defaultModels + fetched).distinct()
                ModelsFetchResult.Success(combined)
            }
        } catch (e: Exception) {
            ModelsFetchResult.Success(provider.defaultModels)
        }
    }

    /**
     * Universal test for ANY selected AI provider: sends "Ответь одним словом: ОК"
     * and returns response latency in ms or a clear Russian error string.
     */
    suspend fun testModel(
        provider: AiProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String = ""
    ): ModelPingResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.removePrefix("models/").trim()
        if (cleanKey.isEmpty()) {
            return@withContext ModelPingResult.Error(
                "Введите API-ключ / токен для ${provider.shortLabel}"
            )
        }
        if (cleanModel.isEmpty() || !VALID_MODEL_REGEX.matches(cleanModel)) {
            return@withContext ModelPingResult.Error("Укажите корректное имя модели")
        }

        val startMs = SystemClock.elapsedRealtime()
        try {
            val res = executeProviderCompletion(
                provider = provider,
                apiKey = cleanKey,
                modelId = cleanModel,
                customBaseUrl = customBaseUrl,
                systemPrompt = "Ты — помощник крипто-терминала.",
                messages = listOf(true to "Ответь одним словом: ОК"),
                maxTokens = 24,
                temperature = 0.0,
                jsonMode = false
            )
            val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            res.fold(
                onSuccess = { text ->
                    if (text.isBlank()) {
                        ModelPingResult.Error("Провайдер ${provider.shortLabel} вернул пустой ответ")
                    } else {
                        ModelPingResult.Success(latencyMs = latency)
                    }
                },
                onFailure = { err ->
                    ModelPingResult.Error(err.message ?: "Ошибка при проверке ${provider.shortLabel}")
                }
            )
        } catch (e: IOException) {
            ModelPingResult.Error("Ошибка сети при проверке ${provider.shortLabel}")
        } catch (e: Exception) {
            ModelPingResult.Error("Не удалось проверить ${provider.shortLabel}: ${e.localizedMessage ?: "ошибка"}")
        }
    }

    suspend fun analyzeMarket(
        provider: AiProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String,
        news: List<NewsArticle>,
        manualNews: String,
        marketState: TerminalUiState,
        technicalReport: MultiTimeframeReport
    ): MarketAnalysisResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.removePrefix("models/").trim()
        if (cleanKey.isEmpty()) {
            return@withContext MarketAnalysisResult.Error(
                "Введите API-ключ для ${provider.shortLabel} в блоке настроек ИИ выше"
            )
        }
        if (cleanModel.isEmpty() || !VALID_MODEL_REGEX.matches(cleanModel)) {
            return@withContext MarketAnalysisResult.Error("Укажите корректное имя модели")
        }

        val systemInstructionText = """
Ты — опытный криптоаналитик и практикующий трейдер биткоина (BTCUSDT на Bybit).
Твоя задача — дать глубокий, конкретный и честный разбор рынка на понятном русском языке (если используешь индикаторы RSI, EMA, фандинг или открытый интерес — сразу в скобках объясняй простыми словами, что это значит для цены).
Не пиши водянистых общих фраз — называй ТОЧНЫЕ уровни цен ($), проценты и объемы из переданного тебе среза Bybit!
Опирайся строго на переданные данные Bybit (таймфреймы 5m/1h/4h, стены стакана, спот/фьючерсы, ликвидации 5м и 15м, индекс Страха и Жадности) и свежие новости.

Верни ответ СТРОГО в формате JSON без markdown-обертки со следующей схемой:
{
  "sentiment": "POSITIVE" | "NEGATIVE" | "NEUTRAL",
  "timeframePicture": "Развернутый разбор «Картина по таймфреймам»: куда смотрит рынок на 5 минутах, на 1 часе и на 4 часах, где цена относительно скользящих средних EMA(20) и EMA(50), какие значения RSI(14) (нет ли перекупленности или перепроданности) и есть ли всплески объема.",
  "wallsMoneyLiquidations": "Развернутый разбор «Стены, деньги и ликвидации»: на каких точных ценах ($) стоят крупнейшие стены покупок и продаж в стакане Bybit, куда цену тянет как магнитом, кого выбило по ликвидациям за 5 и 15 минут, и поддерживают ли движение реальные покупки на споте (CVD).",
  "keyNews": [
    { "headline": "Главная новость 1 (понятно и по сути)", "impact": "Почему она реально влияет на цену BTC прямо сейчас" },
    { "headline": "Главная новость 2 (понятно и по сути)", "impact": "Почему она реально влияет на цену BTC прямо сейчас" },
    { "headline": "Главная новость 3 (понятно и по сути)", "impact": "Почему она реально влияет на цену BTC прямо сейчас" }
  ],
  "newsNoiseSummary": "Какие остальные новости из ленты — просто информационный шум и почему на них не стоит дергаться.",
  "bullishScenario": "Сценарий вверх (план опытного трейдера): от какого точного уровня ($) искать вход в лонг, где ближайшая цель фиксации прибыли ($) и на каком уровне сценарий ломается (стоп-лосс).",
  "bearishScenario": "Сценарий вниз (план опытного трейдера): где зона риска или входа в шорт ($), до какого уровня ($) может провалиться цена и где сценарий ломается (стоп-лосс).",
  "leverageAndRiskAdvice": "Рекомендация по плечу и риску под текущую волатильность (какое плечо безопасно, какой % депозита рисковать, и честное предупреждение, если прямо сейчас лучше не заходить в сделку и подождать)."
}
        """.trimIndent()

        val userPrompt = buildFullMarketContextPrompt(
            news = news,
            manualNews = manualNews,
            state = marketState,
            techReport = technicalReport
        )

        try {
            val result = executeProviderCompletion(
                provider = provider,
                apiKey = cleanKey,
                modelId = cleanModel,
                customBaseUrl = customBaseUrl,
                systemPrompt = systemInstructionText,
                messages = listOf(true to userPrompt),
                maxTokens = 2400,
                temperature = 0.3,
                jsonMode = true
            )

            result.fold(
                onSuccess = { candidateText ->
                    if (candidateText.isBlank()) {
                        MarketAnalysisResult.Error("ИИ (${provider.shortLabel}) вернул пустой ответ. Попробуйте снова.")
                    } else {
                        val modelLabel = "${provider.shortLabel} · $cleanModel"
                        val parsed = parseAnalysisJson(candidateText, modelLabel)
                        MarketAnalysisResult.Success(parsed)
                    }
                },
                onFailure = { err ->
                    MarketAnalysisResult.Error(err.message ?: "Ошибка при запросе к ${provider.shortLabel}")
                }
            )
        } catch (e: IOException) {
            MarketAnalysisResult.Error("Нет подключения к серверу ${provider.shortLabel}")
        } catch (e: Exception) {
            MarketAnalysisResult.Error("Не удалось разобрать ответ ${provider.shortLabel}. Попробуйте другую модель.")
        }
    }

    suspend fun askMarketChat(
        provider: AiProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String,
        question: String,
        chatHistory: List<AiChatMessage>,
        news: List<NewsArticle>,
        manualNews: String,
        marketState: TerminalUiState,
        technicalReport: MultiTimeframeReport
    ): MarketChatResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.removePrefix("models/").trim()
        if (cleanKey.isEmpty()) {
            return@withContext MarketChatResult.Error("Введите API-ключ для ${provider.shortLabel} в настройках выше")
        }
        if (cleanModel.isEmpty() || !VALID_MODEL_REGEX.matches(cleanModel)) {
            return@withContext MarketChatResult.Error("Укажите корректное имя модели")
        }

        val systemInstructionText = """
Ты — опытный криптоаналитик и трейдер-наставник по биткоину (BTCUSDT на Bybit).
Пользователь задает тебе конкретный практический вопрос по текущему рынку.
К вопросу автоматически прикреплен самый свежий живой срез рынка Bybit на эту секунду (текущая цена, таймфреймы 5m/1h/4h, RSI(14), EMA(20/50), 24ч максимум/минимум, стены в стакане, баланс спот/фьючерсы, ликвидации за 5м и 15м, фандинг, Страх и Жадность) и свежие новости.
Отвечай строго по делу, на понятном русском языке, называя ТОЧНЫЕ цены ($), уровни стоп-лосса, тейк-профита и безопасного плеча из живых данных. Не пиши пустых отговорок — давай конкретный профессиональный разбор ситуации на эту секунду.
        """.trimIndent()

        val liveContext = buildFullMarketContextPrompt(
            news = news,
            manualNews = manualNews,
            state = marketState,
            techReport = technicalReport
        )

        val messagePairs = mutableListOf<Pair<Boolean, String>>()
        chatHistory.takeLast(6).forEach { msg ->
            messagePairs.add(msg.isUser to msg.text)
        }

        val fullQuestionPrompt = buildString {
            appendLine(liveContext)
            appendLine()
            appendLine("=== ВОПРОС ТРЕЙДЕРА ПРЯМО СЕЙЧАС ===")
            appendLine(question.trim())
        }
        messagePairs.add(true to fullQuestionPrompt)

        try {
            val result = executeProviderCompletion(
                provider = provider,
                apiKey = cleanKey,
                modelId = cleanModel,
                customBaseUrl = customBaseUrl,
                systemPrompt = systemInstructionText,
                messages = messagePairs,
                maxTokens = 1600,
                temperature = 0.35,
                jsonMode = false
            )
            result.fold(
                onSuccess = { answer ->
                    if (answer.isBlank()) {
                        MarketChatResult.Error("ИИ (${provider.shortLabel}) вернул пустой ответ.")
                    } else {
                        MarketChatResult.Success(answer)
                    }
                },
                onFailure = { err ->
                    MarketChatResult.Error(err.message ?: "Ошибка при получении ответа от ${provider.shortLabel}")
                }
            )
        } catch (e: IOException) {
            MarketChatResult.Error("Нет связи с сервером ${provider.shortLabel}")
        } catch (e: Exception) {
            MarketChatResult.Error("Ошибка при получении ответа от ${provider.shortLabel}")
        }
    }

    /**
     * Dispatches a completion request to the chosen provider:
     * - GEMINI: POST /v1beta/models/{model}:generateContent
     * - OPENAI: POST https://api.openai.com/v1/chat/completions
     * - DEEPSEEK: POST https://api.deepseek.com/chat/completions
     * - ANTHROPIC: POST https://api.anthropic.com/v1/messages (x-api-key, anthropic-version, anthropic-dangerous-direct-browser-access)
     * - GIGACHAT_CUSTOM: POST {customBaseUrl}/chat/completions (Authorization: Bearer KEY)
     */
    private fun executeProviderCompletion(
        provider: AiProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String,
        systemPrompt: String,
        messages: List<Pair<Boolean, String>>,
        maxTokens: Int,
        temperature: Double,
        jsonMode: Boolean
    ): Result<String> {
        return when (provider) {
            AiProvider.GEMINI -> executeGeminiCall(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                messages = messages,
                maxTokens = maxTokens,
                temperature = temperature,
                jsonMode = jsonMode
            )
            AiProvider.OPENAI -> executeOpenAiCompatibleCall(
                provider = provider,
                chatCompletionsUrl = OPENAI_CHAT_URL,
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                messages = messages,
                maxTokens = maxTokens,
                temperature = temperature,
                jsonMode = jsonMode
            )
            AiProvider.DEEPSEEK -> executeOpenAiCompatibleCall(
                provider = provider,
                chatCompletionsUrl = DEEPSEEK_CHAT_URL,
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                messages = messages,
                maxTokens = maxTokens,
                temperature = temperature,
                jsonMode = jsonMode
            )
            AiProvider.ANTHROPIC -> executeAnthropicCall(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                messages = messages,
                maxTokens = maxTokens,
                temperature = temperature
            )
            AiProvider.GIGACHAT_CUSTOM -> {
                val chatUrl = resolveCustomChatCompletionsUrl(customBaseUrl)
                    ?: return Result.failure(
                        IllegalArgumentException("Укажите корректный Base URL (начиная с https:// или http://)")
                    )
                executeOpenAiCompatibleCall(
                    provider = provider,
                    chatCompletionsUrl = chatUrl,
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    messages = messages,
                    maxTokens = maxTokens,
                    temperature = temperature,
                    jsonMode = false // Maximize compatibility with GigaChat & custom OpenAI proxies
                )
            }
        }
    }

    private fun executeGeminiCall(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<Pair<Boolean, String>>,
        maxTokens: Int,
        temperature: Double,
        jsonMode: Boolean
    ): Result<String> {
        val contentsArray = JSONArray()
        messages.forEach { (isUser, text) ->
            contentsArray.put(
                JSONObject().apply {
                    put("role", if (isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                }
            )
        }

        val payload = JSONObject().apply {
            if (systemPrompt.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
            }
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", temperature)
                    put("maxOutputTokens", maxTokens)
                    if (jsonMode) {
                        put("responseMimeType", "application/json")
                    }
                }
            )
        }

        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/models/$modelId:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return Result.failure(
                    IllegalStateException(mapHttpErrorToRussian(AiProvider.GEMINI, response.code, rawBody))
                )
            }
            val text = extractGeminiCandidateText(rawBody)
            return Result.success(text)
        }
    }

    private fun executeOpenAiCompatibleCall(
        provider: AiProvider,
        chatCompletionsUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<Pair<Boolean, String>>,
        maxTokens: Int,
        temperature: Double,
        jsonMode: Boolean
    ): Result<String> {
        val msgsArray = JSONArray()
        val isReasoningModel = modelId.startsWith("o1") || modelId.startsWith("o3")
        if (systemPrompt.isNotBlank()) {
            msgsArray.put(
                JSONObject().apply {
                    put("role", if (isReasoningModel) "developer" else "system")
                    put("content", systemPrompt)
                }
            )
        }
        messages.forEach { (isUser, text) ->
            msgsArray.put(
                JSONObject().apply {
                    put("role", if (isUser) "user" else "assistant")
                    put("content", text)
                }
            )
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", msgsArray)
            if (!isReasoningModel) {
                put("temperature", temperature)
                put("max_tokens", maxTokens)
            }
            if (jsonMode && !isReasoningModel && provider == AiProvider.OPENAI) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }

        val request = Request.Builder()
            .url(chatCompletionsUrl)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return Result.failure(
                    IllegalStateException(mapHttpErrorToRussian(provider, response.code, rawBody))
                )
            }
            val text = extractOpenAiChoiceText(rawBody)
            return Result.success(text)
        }
    }

    private fun executeAnthropicCall(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<Pair<Boolean, String>>,
        maxTokens: Int,
        temperature: Double
    ): Result<String> {
        val msgsArray = JSONArray()
        messages.forEach { (isUser, text) ->
            msgsArray.put(
                JSONObject().apply {
                    put("role", if (isUser) "user" else "assistant")
                    put("content", text)
                }
            )
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", maxTokens.coerceAtLeast(32))
            put("temperature", temperature)
            if (systemPrompt.isNotBlank()) {
                put("system", systemPrompt)
            }
            put("messages", msgsArray)
        }

        val request = Request.Builder()
            .url(ANTHROPIC_MESSAGES_URL)
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("anthropic-dangerous-direct-browser-access", "true")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return Result.failure(
                    IllegalStateException(mapHttpErrorToRussian(AiProvider.ANTHROPIC, response.code, rawBody))
                )
            }
            val text = extractAnthropicContentText(rawBody)
            return Result.success(text)
        }
    }

    private fun normalizeOpenAiBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().removeSuffix("/")
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return ""
        return trimmed.removeSuffix("/chat/completions")
    }

    private fun resolveCustomChatCompletionsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().removeSuffix("/")
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return null
        return if (trimmed.endsWith("/chat/completions")) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }

    private fun extractGeminiCandidateText(rawBody: String): String {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val partText = parts.getJSONObject(i).optString("text")
            if (partText.isNotEmpty()) sb.append(partText)
        }
        return sb.toString().trim()
    }

    private fun extractOpenAiChoiceText(rawBody: String): String {
        val root = JSONObject(rawBody)
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val firstChoice = choices.optJSONObject(0) ?: return ""
        val msgObj = firstChoice.optJSONObject("message")
        val content = msgObj?.optString("content")?.trim().orEmpty()
        if (content.isNotEmpty()) return content
        return firstChoice.optString("text").trim()
    }

    private fun extractAnthropicContentText(rawBody: String): String {
        val root = JSONObject(rawBody)
        val contentArr = root.optJSONArray("content") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until contentArr.length()) {
            val block = contentArr.optJSONObject(i) ?: continue
            val text = block.optString("text")
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString().trim()
    }

    private fun buildFullMarketContextPrompt(
        news: List<NewsArticle>,
        manualNews: String,
        state: TerminalUiState,
        techReport: MultiTimeframeReport
    ): String = buildString {
        appendLine("=== 1. ЖИВЫЕ ДАННЫЕ BYBIT (BTCUSDT) НА ЭТУ СЕКУНДУ ===")
        appendLine("Текущая цена BTC: ${TerminalFormatters.formatPrice(state.lastPrice)}")
        appendLine(
            "Изменение цены: за 1 мин = ${TerminalFormatters.formatPercentSigned(state.change1mPercent)}, " +
                "за 5 мин = ${TerminalFormatters.formatPercentSigned(state.change5mPercent)}, " +
                "за 15 мин = ${TerminalFormatters.formatPercentSigned(state.change15mPercent)}, " +
                "за 24 ч = ${TerminalFormatters.formatPercentSigned(state.price24hPercent)}"
        )
        state.fearGreed?.let { fng ->
            appendLine("Индекс Страха и Жадности: ${fng.value}/100 (${fng.labelRu})")
        }
        appendLine("Открытый интерес (Open Interest): ${TerminalFormatters.formatOpenInterestBillions(state.openInterestBillions)}")
        appendLine("Ставка финансирования (Funding Rate): ${TerminalFormatters.formatFundingRate(state.fundingRate)}")
        appendLine(
            "Баланс покупок/продаж на СПОТЕ (CVD 5 мин): чистый перевес ${TerminalFormatters.formatUsdCompact(state.spotNetDelta5mUsd, signed = true)} " +
                "(покупки ${TerminalFormatters.formatUsdCompact(state.spotBuyVolume5mUsd)}, продажи ${TerminalFormatters.formatUsdCompact(state.spotSellVolume5mUsd)})"
        )
        appendLine(
            "Баланс покупок/продаж на ФЬЮЧЕРСАХ (Perp CVD 5 мин): чистый перевес ${TerminalFormatters.formatUsdCompact(state.futuresNetDelta5mUsd, signed = true)} " +
                "(покупки ${TerminalFormatters.formatUsdCompact(state.futuresBuyVolume5mUsd)}, продажи ${TerminalFormatters.formatUsdCompact(state.futuresSellVolume5mUsd)})"
        )
        appendLine("Вердикт Спот против Фьючерсов: ${spotVerdictPlain(state.spotFuturesVerdict)}")
        appendLine(
            "Ликвидации за 5 минут: выбило лонгов = ${TerminalFormatters.formatUsdCompact(state.longLiq5mUsd)}, " +
                "выбило шортов = ${TerminalFormatters.formatUsdCompact(state.shortLiq5mUsd)}"
        )
        appendLine(
            "Ликвидации за 15 минут: выбило лонгов = ${TerminalFormatters.formatUsdCompact(state.longLiq15mUsd)}, " +
                "выбило шортов = ${TerminalFormatters.formatUsdCompact(state.shortLiq15mUsd)} " +
                "(всего за 15м: ${TerminalFormatters.formatUsdCompact(state.longLiq15mUsd + state.shortLiq15mUsd)})"
        )
        appendLine("Ликвидации за последнюю 1 минуту: ${TerminalFormatters.formatUsdCompact(state.liq1mTotalUsd)}")
        appendLine()

        appendLine("=== 2. СТЕНЫ В СТАКАНЕ BYBIT (orderbook.50.BTCUSDT) ===")
        val asks = state.orderBookWalls.topAskWalls
        val bids = state.orderBookWalls.topBidWalls
        if (asks.isEmpty() && bids.isEmpty()) {
            appendLine("Стакан ордеров в процессе обновления.")
        } else {
            appendLine("Топ-3 крупнейшие стены ПРОДАЖ сверху (сопротивление):")
            asks.forEachIndexed { idx, w ->
                appendLine(
                    "  ${idx + 1}) Цена ${TerminalFormatters.formatPrice(w.price)} — объем ${TerminalFormatters.formatUsdCompact(w.usdValue)} (${String.format(Locale.US, "%.2f BTC", w.sizeBtc)})"
                )
            }
            appendLine("Топ-3 крупнейшие стены ПОКУПОК снизу (поддержка):")
            bids.forEachIndexed { idx, w ->
                appendLine(
                    "  ${idx + 1}) Цена ${TerminalFormatters.formatPrice(w.price)} — объем ${TerminalFormatters.formatUsdCompact(w.usdValue)} (${String.format(Locale.US, "%.2f BTC", w.sizeBtc)})"
                )
            }
        }
        appendLine()

        appendLine(techReport.formatForPrompt(state.lastPrice))
        appendLine()

        val trimmedManual = manualNews.trim()
        if (trimmedManual.isNotEmpty()) {
            appendLine("=== СРОЧНАЯ НОВОСТЬ ОТ ПОЛЬЗОВАТЕЛЯ (ВЫСОКИЙ ПРИОРИТЕТ) ===")
            appendLine(trimmedManual.take(1500))
            appendLine()
        }

        val topNews = news.take(15)
        appendLine("=== СВЕЖИЕ НОВОСТИ КРИПТОРЫНКА (${topNews.size} шт. из CryptoCompare, CoinDesk, Cointelegraph, ForkLog) ===")
        if (topNews.isEmpty()) {
            appendLine("Свежие новости из лент не загружены. Опирайся на срочную новость (если есть) и живые цифры Bybit.")
        } else {
            topNews.forEachIndexed { idx, article ->
                appendLine(
                    "${idx + 1}. [${article.source} | ${TerminalFormatters.formatTimeHms(article.publishedAtMs)}] ${article.title}"
                )
                if (article.summary.isNotBlank()) {
                    appendLine("   Кратко: ${article.summary}")
                }
            }
        }
    }

    private fun spotVerdictPlain(verdict: SpotFuturesVerdict): String = when (verdict) {
        SpotFuturesVerdict.SPOT_ABSORBING_BOUNCE -> "на фьючерсах продают, но на споте активно выкупают просадку"
        SpotFuturesVerdict.FUTURES_PUMP_SPOT_SELL -> "на фьючерсах разгоняют вверх с плечом, но на споте фиксируют и продают"
        SpotFuturesVerdict.STRONG_SYNCED_BUY -> "синхронно покупают и на споте, и на фьючерсах"
        SpotFuturesVerdict.STRONG_SYNCED_SELL -> "синхронно продают и на споте, и на фьючерсах"
        SpotFuturesVerdict.NEUTRAL -> "покупки и продажи примерно в равновесии"
    }

    private fun parseAnalysisJson(rawText: String, modelId: String): AiMarketAnalysis {
        val cleaned = rawText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        val jsonSlice = if (jsonStart >= 0 && jsonEnd > jsonStart) {
            cleaned.substring(jsonStart, jsonEnd + 1)
        } else {
            cleaned
        }

        return runCatching {
            val obj = JSONObject(jsonSlice)
            val sentimentStr = obj.optString("sentiment", "NEUTRAL").uppercase()
            val sentiment = when {
                sentimentStr.contains("POS") || sentimentStr.contains("ПОЗ") -> MarketSentiment.POSITIVE
                sentimentStr.contains("NEG") || sentimentStr.contains("НЕГ") -> MarketSentiment.NEGATIVE
                else -> MarketSentiment.NEUTRAL
            }

            val keyNewsList = mutableListOf<KeyNewsImpact>()
            val arr = obj.optJSONArray("keyNews")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    when (item) {
                        is JSONObject -> {
                            val h = item.optString("headline").trim()
                            val imp = item.optString("impact").trim()
                            if (h.isNotEmpty() || imp.isNotEmpty()) {
                                keyNewsList.add(KeyNewsImpact(headline = h, impact = imp))
                            }
                        }
                        is String -> {
                            if (item.isNotBlank()) {
                                keyNewsList.add(KeyNewsImpact(headline = item.trim(), impact = ""))
                            }
                        }
                    }
                }
            }

            val tfPic = obj.optString("timeframePicture").trim()
                .ifBlank { obj.optString("overallBackground").trim() }
                .ifBlank { "Рынок торгуется в рабочем диапазоне; следите за реакцией цены на EMA(20) и EMA(50)." }

            val wallsMoney = obj.optString("wallsMoneyLiquidations").trim()
                .ifBlank { obj.optString("bybitAlignment").trim() }
                .ifBlank { "Крупные заявки в стакане формируют ближайшие ориентиры притяжения цены." }

            val noiseSummary = obj.optString("newsNoiseSummary").trim()
                .ifBlank { "Остальные заголовки в ленте носят фоновый характер и не требуют резких действий." }

            val leverageAdvice = obj.optString("leverageAndRiskAdvice").trim()
                .ifBlank { "При текущей волатильности используйте умеренное плечо (5x–10x) и обязательно ставьте стоп-лосс за ближайшую стену в стакане." }

            AiMarketAnalysis(
                sentiment = sentiment,
                timeframePicture = tfPic,
                wallsMoneyLiquidations = wallsMoney,
                keyNews = keyNewsList.take(3),
                newsNoiseSummary = noiseSummary,
                bullishScenario = obj.optString("bullishScenario").trim()
                    .ifBlank { "При закреплении выше ближайшего сопротивления вероятен импульс к верхней границе диапазона." },
                bearishScenario = obj.optString("bearishScenario").trim()
                    .ifBlank { "При потере ближайшей стены поддержки возможен быстрый сквиз вниз." },
                leverageAndRiskAdvice = leverageAdvice,
                generatedAtMs = System.currentTimeMillis(),
                modelUsed = modelId
            )
        }.getOrElse {
            AiMarketAnalysis(
                sentiment = MarketSentiment.NEUTRAL,
                timeframePicture = cleaned.take(500),
                wallsMoneyLiquidations = "Ответ получен в свободной текстовой форме.",
                keyNews = emptyList(),
                newsNoiseSummary = "",
                bullishScenario = "Следите за объёмами на споте при пробое сопротивления.",
                bearishScenario = "Контролируйте риск при тесте нижней границы диапазона.",
                leverageAndRiskAdvice = "Не превышайте комфортное плечо (5x–10x) при повышенной волатильности.",
                generatedAtMs = System.currentTimeMillis(),
                modelUsed = modelId
            )
        }
    }

    private fun mapHttpErrorToRussian(provider: AiProvider, code: Int, rawBody: String): String {
        val apiMessage = runCatching {
            val root = JSONObject(rawBody)
            root.optJSONObject("error")?.optString("message")
                ?: root.optString("message")
                ?: ""
        }.getOrDefault("")
        val lower = apiMessage.lowercase()

        return when {
            code == 400 && (lower.contains("api key") || lower.contains("invalid")) ->
                "Неверный ключ API (${provider.shortLabel})"
            code == 401 || code == 403 ->
                "Неверный ключ/токен или нет прав доступа (${provider.shortLabel}, код $code)"
            code == 402 || lower.contains("insufficient") || lower.contains("balance") ->
                "Недостаточно баланса на аккаунте ${provider.shortLabel} ($code)"
            code == 429 ->
                "Лимит запросов ${provider.shortLabel} исчерпан (429) — подождите или смените модель"
            code == 404 || lower.contains("not found") || lower.contains("not supported") ->
                "Модель или URL недоступны (${provider.shortLabel}, 404) — проверьте имя модели"
            code >= 500 ->
                "Временная ошибка сервера ${provider.shortLabel} ($code)"
            apiMessage.isNotBlank() ->
                "Ошибка ${provider.shortLabel} ($code): ${apiMessage.take(120)}"
            else ->
                "Ошибка ${provider.shortLabel} ($code) — проверьте ключ или выберите другую модель"
        }
    }

    private fun geminiModelSortPriority(name: String): Int = when {
        name == "gemini-2.5-flash" -> 0
        name.startsWith("gemini-2.5-flash") -> 1
        name.startsWith("gemini-2.5-pro") -> 2
        name.startsWith("gemini-2.5") -> 3
        name.startsWith("gemini-2.0-flash") -> 4
        name.startsWith("gemini-2.0") -> 5
        name.startsWith("gemini-1.5-flash") -> 6
        name.startsWith("gemini-") -> 7
        else -> 8
    }
}

package com.example.model

enum class AiProvider(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val defaultModels: List<String>,
    val defaultBaseUrl: String,
    val keyPlaceholder: String
) {
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini (по умолчанию)",
        shortLabel = "Gemini",
        defaultModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyPlaceholder = "AIza… (или оставьте пустым для базового ключа)"
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI (ChatGPT)",
        shortLabel = "OpenAI",
        defaultModels = listOf("gpt-4o-mini", "gpt-4o", "o3-mini"),
        defaultBaseUrl = "https://api.openai.com/v1",
        keyPlaceholder = "sk-proj-…"
    ),
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        shortLabel = "DeepSeek",
        defaultModels = listOf("deepseek-chat", "deepseek-reasoner"),
        defaultBaseUrl = "https://api.deepseek.com",
        keyPlaceholder = "sk-…"
    ),
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic (Claude)",
        shortLabel = "Claude",
        defaultModels = listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest"),
        defaultBaseUrl = "https://api.anthropic.com/v1",
        keyPlaceholder = "sk-ant-…"
    ),
    GIGACHAT_CUSTOM(
        id = "gigachat_custom",
        displayName = "GigaChat / Свой OpenAI-совместимый API",
        shortLabel = "GigaChat / Custom",
        defaultModels = listOf("GigaChat-Pro", "GigaChat", "google/gemini-2.5-flash", "deepseek/deepseek-r1"),
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        keyPlaceholder = "Bearer-токен или API-ключ прокси…"
    );

    companion object {
        fun fromId(id: String?): AiProvider {
            return entries.firstOrNull { it.id == id } ?: GEMINI
        }
    }
}

enum class AutoAnalysisInterval(val minutes: Int) {
    OFF(0),
    MIN_15(15),
    MIN_30(30)
}

enum class MarketSentiment {
    POSITIVE,
    NEGATIVE,
    NEUTRAL
}

data class NewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val source: String,
    val url: String,
    val publishedAtMs: Long
)

data class KeyNewsImpact(
    val headline: String,
    val impact: String
)

data class AiMarketAnalysis(
    val sentiment: MarketSentiment,
    val timeframePicture: String,
    val wallsMoneyLiquidations: String,
    val keyNews: List<KeyNewsImpact>,
    val newsNoiseSummary: String,
    val bullishScenario: String,
    val bearishScenario: String,
    val leverageAndRiskAdvice: String,
    val generatedAtMs: Long,
    val modelUsed: String
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long,
    val livePriceAtAsk: Double = 0.0
)

sealed interface ModelTestStatus {
    data object Idle : ModelTestStatus
    data object Testing : ModelTestStatus
    data class Success(val latencyMs: Long) : ModelTestStatus
    data class Failure(val message: String) : ModelTestStatus
}

data class AiPanelUiState(
    val selectedProvider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val hasBuiltInDefaultKey: Boolean = false,
    val selectedModel: String = "gemini-2.5-flash",
    val availableModels: List<String> = AiProvider.GEMINI.defaultModels,
    val customBaseUrl: String = AiProvider.GIGACHAT_CUSTOM.defaultBaseUrl,
    val isLoadingModels: Boolean = false,
    val modelsLoadMessage: String? = null,
    val modelsLoadIsError: Boolean = false,
    val modelTestStatus: ModelTestStatus = ModelTestStatus.Idle,
    val newsArticles: List<NewsArticle> = emptyList(),
    val isLoadingNews: Boolean = false,
    val newsSourcesSucceeded: Int = 0,
    val newsTotalSources: Int = 4,
    val newsError: String? = null,
    val lastNewsUpdatedMs: Long = 0L,
    val manualNewsInput: String = "",
    val isAnalyzing: Boolean = false,
    val analysis: AiMarketAnalysis? = null,
    val analysisError: String? = null,
    val lastAnalysisMs: Long = 0L,
    val autoInterval: AutoAnalysisInterval = AutoAnalysisInterval.OFF,
    val chatMessages: List<AiChatMessage> = emptyList(),
    val chatInput: String = "",
    val isChatLoading: Boolean = false,
    val chatError: String? = null
) {
    val isUsingBuiltInDefaultKey: Boolean
        get() = selectedProvider == AiProvider.GEMINI && apiKey.isBlank() && hasBuiltInDefaultKey

    val hasEffectiveKey: Boolean
        get() = apiKey.isNotBlank() || isUsingBuiltInDefaultKey
}

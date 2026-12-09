package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiSettingsStore
import com.example.data.CryptoNewsRepository
import com.example.data.GeminiApiClient
import com.example.data.MarketAnalysisResult
import com.example.data.MarketChatResult
import com.example.data.MarketTechnicalAnalyzer
import com.example.data.ModelPingResult
import com.example.data.ModelsFetchResult
import com.example.model.AiChatMessage
import com.example.model.AiPanelUiState
import com.example.model.AiProvider
import com.example.model.AutoAnalysisInterval
import com.example.model.ModelTestStatus
import com.example.model.TerminalUiState
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AiAnalysisViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = AiSettingsStore(application)
    private val newsRepository = CryptoNewsRepository()
    private val technicalAnalyzer = MarketTechnicalAnalyzer()
    private val aiClient = GeminiApiClient()
    private var chatSeq = 0L

    private val initialProvider = settingsStore.loadProvider()

    private val _uiState = MutableStateFlow(
        AiPanelUiState(
            selectedProvider = initialProvider,
            apiKey = settingsStore.loadApiKey(initialProvider),
            hasBuiltInDefaultKey = AiSettingsStore.hasBuiltInDefaultGeminiKey(),
            selectedModel = settingsStore.loadSelectedModel(initialProvider),
            availableModels = settingsStore.loadAvailableModels(initialProvider),
            customBaseUrl = settingsStore.loadCustomBaseUrl(),
            autoInterval = settingsStore.loadAutoInterval()
        )
    )
    val uiState: StateFlow<AiPanelUiState> = _uiState.asStateFlow()

    init {
        refreshNews()
    }

    fun onProviderSelected(provider: AiProvider) {
        settingsStore.saveProvider(provider)
        val savedKey = settingsStore.loadApiKey(provider)
        val savedModels = settingsStore.loadAvailableModels(provider)
        val savedModel = settingsStore.loadSelectedModel(provider)
        _uiState.update {
            it.copy(
                selectedProvider = provider,
                apiKey = savedKey,
                selectedModel = savedModel,
                availableModels = savedModels,
                modelTestStatus = ModelTestStatus.Idle,
                modelsLoadMessage = null,
                modelsLoadIsError = false,
                analysisError = null,
                chatError = null
            )
        }
    }

    fun onApiKeyChange(newKey: String) {
        val cleaned = newKey.trim()
        val provider = _uiState.value.selectedProvider
        settingsStore.saveApiKey(provider, cleaned)
        _uiState.update {
            it.copy(
                apiKey = cleaned,
                modelTestStatus = ModelTestStatus.Idle,
                modelsLoadMessage = null,
                modelsLoadIsError = false,
                analysisError = null,
                chatError = null
            )
        }
    }

    fun onCustomBaseUrlChange(newUrl: String) {
        val cleaned = newUrl.trim()
        settingsStore.saveCustomBaseUrl(cleaned)
        _uiState.update {
            it.copy(
                customBaseUrl = cleaned,
                modelTestStatus = ModelTestStatus.Idle,
                modelsLoadMessage = null,
                modelsLoadIsError = false,
                analysisError = null,
                chatError = null
            )
        }
    }

    fun onModelSelected(modelId: String) {
        val cleaned = modelId.trim()
        val provider = _uiState.value.selectedProvider
        settingsStore.saveSelectedModel(provider, cleaned)
        _uiState.update {
            val updatedList = if (cleaned.isNotEmpty() && cleaned !in it.availableModels) {
                listOf(cleaned) + it.availableModels
            } else {
                it.availableModels
            }
            it.copy(
                selectedModel = cleaned,
                availableModels = updatedList,
                modelTestStatus = ModelTestStatus.Idle,
                analysisError = null,
                chatError = null
            )
        }
    }

    fun loadAvailableModels() {
        val state = _uiState.value
        if (state.isLoadingModels) return
        val provider = state.selectedProvider
        val effectiveKey = settingsStore.resolveEffectiveApiKey(provider, state.apiKey)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingModels = true,
                    modelsLoadMessage = null,
                    modelsLoadIsError = false
                )
            }
            when (val result = aiClient.fetchAvailableModels(provider, effectiveKey, state.customBaseUrl)) {
                is ModelsFetchResult.Success -> {
                    val models = result.models
                    settingsStore.saveAvailableModels(provider, models)
                    val current = _uiState.value.selectedModel
                    val nextSelected = when {
                        current in models -> current
                        provider == AiProvider.GEMINI && "gemini-2.5-flash" in models -> "gemini-2.5-flash"
                        else -> models.first()
                    }
                    settingsStore.saveSelectedModel(provider, nextSelected)
                    _uiState.update {
                        it.copy(
                            isLoadingModels = false,
                            availableModels = models,
                            selectedModel = nextSelected,
                            modelsLoadMessage = "Ключ принят · загружено моделей (${provider.shortLabel}): ${models.size}",
                            modelsLoadIsError = false,
                            modelTestStatus = ModelTestStatus.Idle
                        )
                    }
                }

                is ModelsFetchResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingModels = false,
                            modelsLoadMessage = result.message,
                            modelsLoadIsError = true
                        )
                    }
                }
            }
        }
    }

    fun testSelectedModel() {
        val state = _uiState.value
        if (state.modelTestStatus is ModelTestStatus.Testing) return
        val provider = state.selectedProvider
        val effectiveKey = settingsStore.resolveEffectiveApiKey(provider, state.apiKey)

        viewModelScope.launch {
            _uiState.update { it.copy(modelTestStatus = ModelTestStatus.Testing) }
            val res = aiClient.testModel(
                provider = provider,
                apiKey = effectiveKey,
                modelId = state.selectedModel,
                customBaseUrl = state.customBaseUrl
            )
            when (res) {
                is ModelPingResult.Success -> {
                    _uiState.update {
                        it.copy(modelTestStatus = ModelTestStatus.Success(res.latencyMs))
                    }
                }
                is ModelPingResult.Error -> {
                    _uiState.update {
                        it.copy(modelTestStatus = ModelTestStatus.Failure(res.message))
                    }
                }
            }
        }
    }

    fun refreshNews() {
        if (_uiState.value.isLoadingNews) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingNews = true, newsError = null) }
            val result = newsRepository.fetchLatestNews()
            _uiState.update {
                it.copy(
                    isLoadingNews = false,
                    newsArticles = result.articles,
                    newsSourcesSucceeded = result.sourcesSucceeded,
                    newsTotalSources = result.totalSources,
                    lastNewsUpdatedMs = System.currentTimeMillis(),
                    newsError = if (result.articles.isEmpty()) {
                        "Не удалось загрузить новости. Попробуйте обновить позже."
                    } else {
                        null
                    }
                )
            }
        }
    }

    fun onManualNewsChange(text: String) {
        _uiState.update { it.copy(manualNewsInput = text.take(2000)) }
    }

    fun setAutoInterval(interval: AutoAnalysisInterval) {
        settingsStore.saveAutoInterval(interval)
        _uiState.update { it.copy(autoInterval = interval) }
    }

    fun runAiAnalysis(marketState: TerminalUiState) {
        if (_uiState.value.isAnalyzing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, analysisError = null) }

            val (articles, techReport) = coroutineScope {
                val newsDef = async {
                    val existing = _uiState.value.newsArticles
                    val ageMs = System.currentTimeMillis() - _uiState.value.lastNewsUpdatedMs
                    if (existing.isEmpty() || ageMs > 5 * 60_000L) {
                        val fetched = newsRepository.fetchLatestNews()
                        if (fetched.articles.isNotEmpty()) {
                            _uiState.update {
                                it.copy(
                                    newsArticles = fetched.articles,
                                    newsSourcesSucceeded = fetched.sourcesSucceeded,
                                    newsTotalSources = fetched.totalSources,
                                    lastNewsUpdatedMs = System.currentTimeMillis()
                                )
                            }
                            fetched.articles
                        } else existing
                    } else {
                        existing
                    }
                }
                val techDef = async {
                    technicalAnalyzer.collectMultiTimeframeReport(marketState.lastPrice)
                }
                newsDef.await() to techDef.await()
            }

            val current = _uiState.value
            val effectiveKey = settingsStore.resolveEffectiveApiKey(current.selectedProvider, current.apiKey)
            val result = aiClient.analyzeMarket(
                provider = current.selectedProvider,
                apiKey = effectiveKey,
                modelId = current.selectedModel,
                customBaseUrl = current.customBaseUrl,
                news = articles,
                manualNews = current.manualNewsInput,
                marketState = marketState,
                technicalReport = techReport
            )

            when (result) {
                is MarketAnalysisResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            analysis = result.analysis,
                            analysisError = null,
                            lastAnalysisMs = result.analysis.generatedAtMs
                        )
                    }
                }

                is MarketAnalysisResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            analysisError = result.message
                        )
                    }
                }
            }
        }
    }

    fun onChatInputChange(text: String) {
        _uiState.update { it.copy(chatInput = text.take(1000), chatError = null) }
    }

    fun clearChatHistory() {
        _uiState.update { it.copy(chatMessages = emptyList(), chatError = null) }
    }

    fun sendChatQuestion(questionRaw: String, marketState: TerminalUiState) {
        val question = questionRaw.trim()
        if (question.isEmpty() || _uiState.value.isChatLoading) return

        val nowMs = System.currentTimeMillis()
        val userMsg = AiChatMessage(
            id = "chat_u_${++chatSeq}",
            isUser = true,
            text = question,
            timestampMs = nowMs,
            livePriceAtAsk = marketState.lastPrice
        )
        val priorHistory = _uiState.value.chatMessages

        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg,
                chatInput = if (questionRaw == it.chatInput) "" else it.chatInput,
                isChatLoading = true,
                chatError = null
            )
        }

        viewModelScope.launch {
            val (articles, techReport) = coroutineScope {
                val newsDef = async {
                    val existing = _uiState.value.newsArticles
                    if (existing.isEmpty()) {
                        val fetched = newsRepository.fetchLatestNews()
                        if (fetched.articles.isNotEmpty()) {
                            _uiState.update {
                                it.copy(
                                    newsArticles = fetched.articles,
                                    newsSourcesSucceeded = fetched.sourcesSucceeded,
                                    newsTotalSources = fetched.totalSources,
                                    lastNewsUpdatedMs = System.currentTimeMillis()
                                )
                            }
                            fetched.articles
                        } else existing
                    } else existing
                }
                val techDef = async {
                    technicalAnalyzer.collectMultiTimeframeReport(marketState.lastPrice)
                }
                newsDef.await() to techDef.await()
            }

            val current = _uiState.value
            val effectiveKey = settingsStore.resolveEffectiveApiKey(current.selectedProvider, current.apiKey)
            val chatRes = aiClient.askMarketChat(
                provider = current.selectedProvider,
                apiKey = effectiveKey,
                modelId = current.selectedModel,
                customBaseUrl = current.customBaseUrl,
                question = question,
                chatHistory = priorHistory,
                news = articles,
                manualNews = current.manualNewsInput,
                marketState = marketState,
                technicalReport = techReport
            )

            when (chatRes) {
                is MarketChatResult.Success -> {
                    val aiMsg = AiChatMessage(
                        id = "chat_a_${++chatSeq}",
                        isUser = false,
                        text = chatRes.answerText,
                        timestampMs = System.currentTimeMillis(),
                        livePriceAtAsk = marketState.lastPrice
                    )
                    _uiState.update {
                        it.copy(
                            chatMessages = it.chatMessages + aiMsg,
                            isChatLoading = false,
                            chatError = null
                        )
                    }
                }
                is MarketChatResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            chatError = chatRes.message
                        )
                    }
                }
            }
        }
    }
}

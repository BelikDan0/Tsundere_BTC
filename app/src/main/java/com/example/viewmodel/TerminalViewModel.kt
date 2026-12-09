package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AlertSoundPlayer
import com.example.audio.SirenTone
import com.example.data.BybitStreamEvent
import com.example.data.BybitWebSocketClient
import com.example.data.FearGreedRepository
import com.example.data.TelegramAlertService
import com.example.model.AlertEventType
import com.example.model.AlertHistoryItem
import com.example.model.Candle
import com.example.model.ChartInterval
import com.example.model.ConnectionStatus
import com.example.model.CrowdSkewVerdict
import com.example.model.FearGreedIndex
import com.example.model.LeverageComparisonRow
import com.example.model.LiquidationEvent
import com.example.model.OrderBookWall
import com.example.model.OrderBookWalls
import com.example.model.RadarTriggersConfig
import com.example.model.RiskCalculationResult
import com.example.model.RiskCalculatorUiState
import com.example.model.SpotFuturesVerdict
import com.example.model.TerminalUiState
import com.example.model.TradeDirection
import com.example.notification.BtcRadarForegroundService
import com.example.notification.ForegroundRadarSnapshot
import com.example.notification.RadarForegroundBridge
import com.example.notification.RadarNotificationHelper
import com.example.ui.util.TerminalFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.EnumMap
import java.util.TreeMap
import kotlin.math.abs

class TerminalViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val WINDOW_15M_MS = 15 * 60 * 1000L
        private const val WINDOW_5M_MS = 5 * 60 * 1000L
        private const val WINDOW_1M_MS = 60 * 1000L
        private const val OUTCOME_FOLLOWUP_MS = 2 * 60 * 1000L // +2 minutes follow-up check
        private const val MAX_HISTORY_SECONDS = 3600L
        private const val MAX_RECENT_LIQS = 25
        private const val MAX_ALERT_HISTORY = 50
        private const val UI_REFRESH_INTERVAL_MS = 140L
        private const val SOUND_COOLDOWN_MS = 12_000L
        private const val TRIGGER_COOLDOWN_MS = 35_000L
        private const val FNG_REFRESH_INTERVAL_MS = 15 * 60 * 1000L
        private const val BYBIT_MARKET_ROUND_TRIP_FEE_RATE = 0.0011 // 0.11% entry + exit (market order)
        private const val BYBIT_LIMIT_ROUND_TRIP_FEE_RATE = 0.0004 // 0.04% entry + exit (limit order)
        private const val BYBIT_MAINTENANCE_MARGIN_RATE = 0.004 // ~0.4% isolated BTCUSDT maintenance margin
        private val COMPARISON_LEVERAGES = listOf(5, 10, 20, 35, 50, 100)
    }

    private data class MutableSecondBucket(
        val epochSeconds: Long,
        var open: Double,
        var high: Double,
        var low: Double,
        var close: Double,
        var volumeBtc: Double = 0.0,
        var longLiqUsd: Double = 0.0,
        var shortLiqUsd: Double = 0.0
    )

    private data class FlowSample(
        val timestampMs: Long,
        val usdValue: Double,
        val isBuy: Boolean
    )

    private data class TriggerDispatch(
        val sirenTone: SirenTone,
        val notifTitle: String,
        val notifBody: String
    )

    private val wsClient = BybitWebSocketClient(viewModelScope)
    private val fearGreedRepository = FearGreedRepository()
    private val soundPlayer = AlertSoundPlayer()
    private val notificationHelper = RadarNotificationHelper(application)
    private val telegramService = TelegramAlertService(application)
    private val cpuWakeLock: PowerManager.WakeLock? = runCatching {
        val pm = application.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BTCPulse::RadarBackgroundWakeLock")?.apply {
            setReferenceCounted(false)
        }
    }.getOrNull()

    private val stateLock = Any()

    // Per-second BTC price history (keeps 60 min in memory -> always covers 15 min radar!)
    private val secondBuckets = TreeMap<Long, MutableSecondBucket>()
    // Cached 300-candle historical klines for standard intervals (1m .. 1w), updated live from WebSocket
    private val klineCache = EnumMap<ChartInterval, TreeMap<Long, MutableSecondBucket>>(ChartInterval::class.java)
    // Live Bybit orderbook.50.BTCUSDT depth maps (price -> sizeBtc)
    private val bidBook = HashMap<Double, Double>(64)
    private val askBook = HashMap<Double, Double>(64)

    private val spotFlowWindow = ArrayDeque<FlowSample>()
    private val futuresFlowWindow = ArrayDeque<FlowSample>()
    private val liqWindow5m = ArrayDeque<LiquidationEvent>()
    private val recentLiqsFeed = ArrayDeque<LiquidationEvent>()
    private val alertHistoryLog = ArrayList<AlertHistoryItem>()

    private var futuresStatus = ConnectionStatus.CONNECTING
    private var spotStatus = ConnectionStatus.CONNECTING

    private val tickerCachePrefs = application.getSharedPreferences("btc_pulse_cached_ticker", Context.MODE_PRIVATE)

    // Local merged ticker state (snapshot + partial delta updates)
    private var lastPrice = tickerCachePrefs.getFloat("last_btc_price", 0f).toDouble()
    private var previousPrice = lastPrice
    private var price24hPercent: Double? = if (tickerCachePrefs.contains("last_btc_pct24h")) {
        tickerCachePrefs.getFloat("last_btc_pct24h", 0f).toDouble()
    } else null
    private var fundingRate: Double? = null
    private var openInterestValue: Double? = null
    private var fearGreed: FearGreedIndex? = null

    private var selectedInterval = ChartInterval.SEC_1
    private var isLoadingKlines = false
    private var klineFetchJob: Job? = null

    private var soundEnabled = true
    private var keepScreenOn = telegramService.getKeepScreenOn()
    private var backgroundService24x7Enabled = telegramService.getBackgroundService24x7()
    private var isLargeUiScale = telegramService.getLargeUiScale()
    private var telegramBotToken = telegramService.getBotToken()
    private var telegramChatId = telegramService.getChatId()
    private var isSendingTelegramTest = false
    private var telegramStatusMessage: String? = null
    private var telegramStatusSuccess = false
    private var radarConfig = RadarTriggersConfig()
    private var lastSoundPlayedMs = 0L
    private var lastTrigger1mMs = 0L
    private var lastTrigger5mMs = 0L
    private var lastTrigger15mMs = 0L
    private var lastTriggerLiqMs = 0L
    private var lastAlertTriggeredMs = 0L
    private var liqSequence = 0L
    private var alertSequence = 0L
    private var riskCalcState = RiskCalculatorUiState()

    private val _uiState = MutableStateFlow(
        TerminalUiState(
            lastPrice = lastPrice,
            previousPrice = previousPrice,
            price24hPercent = price24hPercent,
            keepScreenOn = keepScreenOn,
            backgroundService24x7Enabled = backgroundService24x7Enabled,
            isLargeUiScale = isLargeUiScale
        )
    )
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    init {
        RadarForegroundBridge.registerCallbacks(
            onWatchdogTick = {
                wsClient.ensureAliveInBackground()
                publishSnapshot()
            },
            onStoppedFromShade = {
                synchronized(stateLock) {
                    backgroundService24x7Enabled = false
                }
                telegramService.saveBackgroundService24x7(false)
                publishSnapshot()
            }
        )
        syncWakeLock(keepScreenOn)
        syncForegroundService24x7(backgroundService24x7Enabled)
        collectBybitEvents()
        startBackgroundRadarWorkerLoop()
        startUiSnapshotLoop()
        startFearGreedLoop()
        wsClient.start()
        publishSnapshot()
    }

    fun selectInterval(interval: ChartInterval) {
        val needsFetch = synchronized(stateLock) {
            selectedInterval = interval
            if (interval.isStandardKline) {
                isLoadingKlines = klineCache[interval].isNullOrEmpty()
                true
            } else {
                isLoadingKlines = false
                false
            }
        }
        publishSnapshot()

        if (needsFetch) {
            val param = interval.bybitKlineParam ?: return
            klineFetchJob?.cancel()
            klineFetchJob = viewModelScope.launch(Dispatchers.IO) {
                val fetched = wsClient.fetchHistoricalKlinesBlocking(param)
                synchronized(stateLock) {
                    if (fetched.isNotEmpty()) {
                        val map = TreeMap<Long, MutableSecondBucket>()
                        fetched.forEach { c ->
                            map[c.epochSeconds] = MutableSecondBucket(
                                epochSeconds = c.epochSeconds,
                                open = c.open,
                                high = c.high,
                                low = c.low,
                                close = c.close,
                                volumeBtc = c.volumeBtc,
                                longLiqUsd = c.longLiqUsd,
                                shortLiqUsd = c.shortLiqUsd
                            )
                        }
                        klineCache[interval] = map
                    }
                    if (selectedInterval == interval) {
                        isLoadingKlines = false
                    }
                }
                publishSnapshot()
            }
        }
    }

    fun toggleSound() {
        synchronized(stateLock) {
            soundEnabled = !soundEnabled
        }
        publishSnapshot()
    }

    fun toggleKeepScreenOn(enabled: Boolean) {
        synchronized(stateLock) {
            keepScreenOn = enabled
        }
        telegramService.saveKeepScreenOn(enabled)
        syncWakeLock(enabled)
        publishSnapshot()
    }

    fun toggleBackgroundService24x7(enabled: Boolean) {
        synchronized(stateLock) {
            backgroundService24x7Enabled = enabled
        }
        telegramService.saveBackgroundService24x7(enabled)
        syncForegroundService24x7(enabled)
        publishSnapshot()
    }

    private fun syncForegroundService24x7(enabled: Boolean) {
        val app = getApplication<Application>()
        if (enabled) {
            BtcRadarForegroundService.start(app)
        } else {
            BtcRadarForegroundService.stop(app)
        }
    }

    fun toggleUiScale() {
        val next = synchronized(stateLock) {
            isLargeUiScale = !isLargeUiScale
            isLargeUiScale
        }
        telegramService.saveLargeUiScale(next)
        publishSnapshot()
    }

    private fun syncWakeLock(enabled: Boolean) {
        runCatching {
            if (enabled) {
                if (cpuWakeLock?.isHeld == false) {
                    cpuWakeLock.acquire(4 * 60 * 60 * 1000L) // up to 4 hours continuous session
                }
            } else {
                if (cpuWakeLock?.isHeld == true) {
                    cpuWakeLock.release()
                }
            }
        }
    }

    fun updateTelegramBotToken(token: String) {
        val cleaned = token.trim()
        synchronized(stateLock) {
            telegramBotToken = cleaned
            telegramStatusMessage = null
        }
        telegramService.saveBotToken(cleaned)
        publishSnapshot()
    }

    fun updateTelegramChatId(chatId: String) {
        val cleaned = chatId.trim()
        synchronized(stateLock) {
            telegramChatId = cleaned
            telegramStatusMessage = null
        }
        telegramService.saveChatId(cleaned)
        publishSnapshot()
    }

    fun sendTelegramTestAlert() {
        val (token, chat, price) = synchronized(stateLock) {
            if (isSendingTelegramTest) return
            isSendingTelegramTest = true
            telegramStatusMessage = "Отправляем тестовое сообщение в Telegram…"
            telegramStatusSuccess = false
            Triple(telegramBotToken, telegramChatId, lastPrice)
        }
        publishSnapshot()

        viewModelScope.launch {
            val priceText = if (price > 0.0) TerminalFormatters.formatPrice(price) else "подключение…"
            val text = "⚡ BTC Пульс · Тест тревоги в Telegram\n" +
                "Текущая цена BTC (Bybit): $priceText\n" +
                "Фоновый радар резких движений и ликвидаций активен."
            val res = telegramService.sendAlertMessage(token, chat, text)
            synchronized(stateLock) {
                isSendingTelegramTest = false
                res.onSuccess { msg ->
                    telegramStatusMessage = msg
                    telegramStatusSuccess = true
                }.onFailure { err ->
                    telegramStatusMessage = err.message ?: "Не удалось отправить в Telegram"
                    telegramStatusSuccess = false
                }
            }
            publishSnapshot()
        }
    }

    fun playTestSiren(tone: SirenTone) {
        viewModelScope.launch {
            soundPlayer.playSiren(tone)
        }
    }

    fun sendTestNotification() {
        val (price, fgsEnabled) = synchronized(stateLock) {
            lastPrice to backgroundService24x7Enabled
        }
        if (fgsEnabled) {
            syncForegroundService24x7(true)
        }
        notificationHelper.postRadarAlert(
            title = "Tsundere BTC · Тест уведомления",
            body = "Системные оповещения и радар 24/7 активны. Текущая цена BTC: ${TerminalFormatters.formatPrice(price)}"
        )
    }

    fun toggleFastImpulse1m(enabled: Boolean) {
        synchronized(stateLock) { radarConfig = radarConfig.copy(fastImpulse1mEnabled = enabled) }
        publishSnapshot()
    }

    fun updateFastImpulse1mInput(raw: String) {
        val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
        synchronized(stateLock) { radarConfig = radarConfig.copy(fastImpulse1mInput = cleaned) }
        publishSnapshot()
    }

    fun toggleNewsSurge5m(enabled: Boolean) {
        synchronized(stateLock) { radarConfig = radarConfig.copy(newsSurge5mEnabled = enabled) }
        publishSnapshot()
    }

    fun updateNewsSurge5mInput(raw: String) {
        val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
        synchronized(stateLock) { radarConfig = radarConfig.copy(newsSurge5mInput = cleaned) }
        publishSnapshot()
    }

    fun toggleMajorMove15m(enabled: Boolean) {
        synchronized(stateLock) { radarConfig = radarConfig.copy(majorMove15mEnabled = enabled) }
        publishSnapshot()
    }

    fun updateMajorMove15mInput(raw: String) {
        val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
        synchronized(stateLock) { radarConfig = radarConfig.copy(majorMove15mInput = cleaned) }
        publishSnapshot()
    }

    fun toggleLiquidation1m(enabled: Boolean) {
        synchronized(stateLock) { radarConfig = radarConfig.copy(liquidation1mEnabled = enabled) }
        publishSnapshot()
    }

    fun updateLiquidation1mInput(raw: String) {
        val cleaned = raw.filter { it.isDigit() }.take(9)
        synchronized(stateLock) { radarConfig = radarConfig.copy(liquidation1mInput = cleaned) }
        publishSnapshot()
    }

    fun clearAlertHistory() {
        synchronized(stateLock) {
            alertHistoryLog.clear()
        }
        publishSnapshot()
    }

    fun updateCalcMargin(input: String) {
        val cleaned = input.filter { it.isDigit() || it == '.' || it == ',' }.take(10)
        synchronized(stateLock) {
            riskCalcState = riskCalcState.copy(marginInput = cleaned)
        }
        publishSnapshot()
    }

    fun updateCalcLeverage(leverage: Int) {
        synchronized(stateLock) {
            riskCalcState = riskCalcState.copy(leverage = leverage)
        }
        publishSnapshot()
    }

    fun updateCalcDirection(direction: TradeDirection) {
        synchronized(stateLock) {
            val entry = riskCalcState.effectiveEntryPrice(lastPrice)
            val newTargetInput = if (!riskCalcState.isManualTarget && entry > 0.0) {
                val factor = if (direction == TradeDirection.UP) 1.01 else 0.99
                java.lang.String.format(java.util.Locale.US, "%.1f", entry * factor)
            } else {
                riskCalcState.targetPriceInput
            }
            riskCalcState = riskCalcState.copy(
                direction = direction,
                targetPriceInput = newTargetInput
            )
        }
        publishSnapshot()
    }

    fun updateCalcEntryPrice(input: String) {
        val cleaned = input.filter { it.isDigit() || it == '.' || it == ',' }.take(12)
        synchronized(stateLock) {
            riskCalcState = riskCalcState.copy(
                entryPriceInput = cleaned,
                isManualEntry = cleaned.isNotBlank()
            )
        }
        publishSnapshot()
    }

    fun syncCalcEntryToLivePrice() {
        synchronized(stateLock) {
            val live = lastPrice
            val formattedLive = if (live > 0.0) {
                java.lang.String.format(java.util.Locale.US, "%.1f", live)
            } else ""
            riskCalcState = riskCalcState.copy(
                entryPriceInput = formattedLive,
                isManualEntry = false
            )
        }
        publishSnapshot()
    }

    fun updateCalcTargetPrice(input: String) {
        val cleaned = input.filter { it.isDigit() || it == '.' || it == ',' }.take(12)
        synchronized(stateLock) {
            riskCalcState = riskCalcState.copy(
                targetPriceInput = cleaned,
                isManualTarget = cleaned.isNotBlank()
            )
        }
        publishSnapshot()
    }

    fun applyTargetPercentPreset(signedPercent: Double) {
        synchronized(stateLock) {
            val entry = riskCalcState.effectiveEntryPrice(lastPrice)
            if (entry > 0.0) {
                val target = (entry * (1.0 + signedPercent / 100.0)).coerceAtLeast(1.0)
                riskCalcState = riskCalcState.copy(
                    targetPriceInput = java.lang.String.format(java.util.Locale.US, "%.1f", target),
                    isManualTarget = true
                )
            }
        }
        publishSnapshot()
    }

    fun reconnectSockets() {
        wsClient.reconnectAll()
        viewModelScope.launch {
            fearGreedRepository.fetchCurrentIndex()?.let { index ->
                synchronized(stateLock) { fearGreed = index }
            }
        }
    }

    /**
     * Called on ON_RESUME when returning from external browser / app on Xiaomi or other devices.
     */
    fun onAppResumed() {
        val fgsEnabled = synchronized(stateLock) { backgroundService24x7Enabled }
        if (fgsEnabled) {
            syncForegroundService24x7(true)
        }
        wsClient.onAppResumed()
        publishSnapshot()
        viewModelScope.launch(Dispatchers.IO) {
            val needFng = synchronized(stateLock) { fearGreed == null }
            if (needFng) {
                fearGreedRepository.fetchCurrentIndex()?.let { index ->
                    synchronized(stateLock) { fearGreed = index }
                    publishSnapshot()
                }
            }
        }
    }

    private fun startFearGreedLoop() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                fearGreedRepository.fetchCurrentIndex()?.let { index ->
                    synchronized(stateLock) { fearGreed = index }
                }
                delay(FNG_REFRESH_INTERVAL_MS)
            }
        }
    }

    private fun collectBybitEvents() {
        viewModelScope.launch(Dispatchers.Default) {
            wsClient.events.collect { event ->
                val dispatches = ArrayList<TriggerDispatch>(2)
                var playTone: SirenTone? = null

                synchronized(stateLock) {
                    when (event) {
                        is BybitStreamEvent.FuturesTrade -> {
                            handleFuturesTradeLocked(event, dispatches)
                        }
                        is BybitStreamEvent.SpotTrade -> handleSpotTradeLocked(event)
                        is BybitStreamEvent.Liquidation -> {
                            handleLiquidationLocked(event, dispatches)
                        }
                        is BybitStreamEvent.TickerDelta -> handleTickerDeltaLocked(event)
                        is BybitStreamEvent.OrderBookUpdate -> handleOrderBookLocked(event)
                        is BybitStreamEvent.FuturesConnectionChanged -> {
                            futuresStatus = event.status
                        }
                        is BybitStreamEvent.SpotConnectionChanged -> {
                            spotStatus = event.status
                        }
                    }

                    if (dispatches.isNotEmpty() && soundEnabled) {
                        val now = System.currentTimeMillis()
                        if (now - lastSoundPlayedMs >= SOUND_COOLDOWN_MS) {
                            lastSoundPlayedMs = now
                            playTone = dispatches.first().sirenTone
                        }
                    }
                }

                // Fire Android heads-up notifications, Telegram POST alert & distinct audio siren outside stateLock
                dispatchTriggeredAlerts(dispatches, playTone)
            }
        }
    }

    /**
     * Dedicated 1-second background worker loop that checks radar thresholds and +2m outcomes
     * independently of UI rendering so alerts never sleep when the screen/tab is backgrounded.
     */
    private fun startBackgroundRadarWorkerLoop() {
        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(1000L)
                val dispatches = ArrayList<TriggerDispatch>(2)
                var playTone: SirenTone? = null
                val nowMs = System.currentTimeMillis()
                synchronized(stateLock) {
                    if (lastPrice > 0.0) {
                        evaluatePriceTriggersLocked(nowMs, dispatches)
                        updateAlertFollowUpOutcomesLocked(nowMs, lastPrice)
                    }
                    if (dispatches.isNotEmpty() && soundEnabled) {
                        if (nowMs - lastSoundPlayedMs >= SOUND_COOLDOWN_MS) {
                            lastSoundPlayedMs = nowMs
                            playTone = dispatches.first().sirenTone
                        }
                    }
                }
                if (dispatches.isNotEmpty() || playTone != null) {
                    dispatchTriggeredAlerts(dispatches, playTone)
                }
            }
        }
    }

    private fun dispatchTriggeredAlerts(
        dispatches: List<TriggerDispatch>,
        playTone: SirenTone?
    ) {
        val (tgToken, tgChat) = synchronized(stateLock) {
            telegramBotToken to telegramChatId
        }
        dispatches.forEach { dispatch ->
            notificationHelper.postRadarAlert(dispatch.notifTitle, dispatch.notifBody)
            if (tgToken.isNotBlank() && tgChat.isNotBlank()) {
                viewModelScope.launch {
                    val tgText = "${dispatch.notifTitle}\n${dispatch.notifBody}"
                    telegramService.sendAlertMessage(tgToken, tgChat, tgText)
                }
            }
        }
        playTone?.let { tone ->
            viewModelScope.launch {
                soundPlayer.playSiren(tone)
            }
        }
    }

    private fun handleFuturesTradeLocked(
        trade: BybitStreamEvent.FuturesTrade,
        dispatches: MutableList<TriggerDispatch>
    ) {
        val sec = trade.timestampMs / 1000L
        val existing = secondBuckets[sec]
        if (existing == null) {
            secondBuckets[sec] = MutableSecondBucket(
                epochSeconds = sec,
                open = trade.price,
                high = trade.price,
                low = trade.price,
                close = trade.price,
                volumeBtc = trade.volumeBtc
            )
        } else {
            if (trade.price > existing.high) existing.high = trade.price
            if (trade.price < existing.low) existing.low = trade.price
            existing.close = trade.price
            existing.volumeBtc += trade.volumeBtc
        }

        val newestSec = secondBuckets.lastKey()
        val isLiveTrade = sec >= newestSec
        if (isLiveTrade) {
            if (lastPrice > 0.0 && trade.price != lastPrice) {
                previousPrice = lastPrice
            }
            lastPrice = trade.price
            updateLiveKlinesWithTradeLocked(trade)
        }

        val usd = trade.price * trade.volumeBtc
        val nowMs = System.currentTimeMillis()
        if (trade.timestampMs >= nowMs - WINDOW_5M_MS) {
            futuresFlowWindow.addLast(
                FlowSample(
                    timestampMs = trade.timestampMs,
                    usdValue = usd,
                    isBuy = trade.isBuy
                )
            )
        }
        pruneHistoryLocked(nowMs)

        if (isLiveTrade && lastPrice > 0.0) {
            evaluatePriceTriggersLocked(nowMs, dispatches)
        }
    }

    private fun evaluatePriceTriggersLocked(
        nowMs: Long,
        dispatches: MutableList<TriggerDispatch>
    ) {
        val nowSec = nowMs / 1000L
        val cfg = radarConfig

        // 1. Fast impulse (1 min, default 0.3%)
        if (cfg.fastImpulse1mEnabled && nowMs - lastTrigger1mMs >= TRIGGER_COOLDOWN_MS) {
            val chg1m = computePercentChangeExactWindowLocked(lastPrice, nowSec - 60L, minAgeSec = 25L)
            if (chg1m != null && abs(chg1m) >= cfg.fastImpulse1mThreshold) {
                lastTrigger1mMs = nowMs
                emitPriceAlertLocked(
                    nowMs = nowMs,
                    changePct = chg1m,
                    windowLabel = "1 мин",
                    triggerName = "Быстрый импульс (1м)",
                    thresholdPct = cfg.fastImpulse1mThreshold,
                    dispatches = dispatches
                )
            }
        }

        // 2. News surge / Fed-like move (5 min, default 0.8%)
        if (cfg.newsSurge5mEnabled && nowMs - lastTrigger5mMs >= TRIGGER_COOLDOWN_MS) {
            val chg5m = computePercentChangeExactWindowLocked(lastPrice, nowSec - 300L, minAgeSec = 120L)
            if (chg5m != null && abs(chg5m) >= cfg.newsSurge5mThreshold) {
                lastTrigger5mMs = nowMs
                emitPriceAlertLocked(
                    nowMs = nowMs,
                    changePct = chg5m,
                    windowLabel = "5 мин",
                    triggerName = "Новостной рывок (5м)",
                    thresholdPct = cfg.newsSurge5mThreshold,
                    dispatches = dispatches
                )
            }
        }

        // 3. Major dump / pump (15 min, default 1.5%)
        if (cfg.majorMove15mEnabled && nowMs - lastTrigger15mMs >= TRIGGER_COOLDOWN_MS) {
            val chg15m = computePercentChangeExactWindowLocked(lastPrice, nowSec - 900L, minAgeSec = 360L)
            if (chg15m != null && abs(chg15m) >= cfg.majorMove15mThreshold) {
                lastTrigger15mMs = nowMs
                emitPriceAlertLocked(
                    nowMs = nowMs,
                    changePct = chg15m,
                    windowLabel = "15 мин",
                    triggerName = "Сильный пролив/памп (15м)",
                    thresholdPct = cfg.majorMove15mThreshold,
                    dispatches = dispatches
                )
            }
        }
    }

    private fun emitPriceAlertLocked(
        nowMs: Long,
        changePct: Double,
        windowLabel: String,
        triggerName: String,
        thresholdPct: Double,
        dispatches: MutableList<TriggerDispatch>
    ) {
        val isUp = changePct >= 0.0
        val arrow = if (isUp) "▲" else "▼"
        val dirWord = if (isUp) "Рост" else "Падение"
        val badge = TerminalFormatters.formatPercentSigned(changePct)
        val priceText = TerminalFormatters.formatPrice(lastPrice)
        val reason = "$dirWord $badge за $windowLabel (порог ${thresholdPct}%)"

        lastAlertTriggeredMs = nowMs
        recordAlertLocked(
            AlertHistoryItem(
                id = "radar_${++alertSequence}",
                timestampMs = nowMs,
                type = if (isUp) AlertEventType.PRICE_SPIKE_UP else AlertEventType.PRICE_SPIKE_DOWN,
                title = triggerName,
                reason = reason,
                metricBadge = badge,
                priceAtTrigger = lastPrice
            )
        )
        dispatches.add(
            TriggerDispatch(
                sirenTone = if (isUp) SirenTone.PUMP_UP else SirenTone.DUMP_DOWN,
                notifTitle = "$arrow $triggerName: $badge",
                notifBody = "BTC $priceText · $reason"
            )
        )
    }

    private fun handleSpotTradeLocked(trade: BybitStreamEvent.SpotTrade) {
        val nowMs = System.currentTimeMillis()
        val usd = trade.price * trade.volumeBtc
        if (trade.timestampMs >= nowMs - WINDOW_5M_MS) {
            spotFlowWindow.addLast(
                FlowSample(
                    timestampMs = trade.timestampMs,
                    usdValue = usd,
                    isBuy = trade.isBuy
                )
            )
        }
        pruneHistoryLocked(nowMs)
    }

    private fun handleLiquidationLocked(
        liq: BybitStreamEvent.Liquidation,
        dispatches: MutableList<TriggerDispatch>
    ) {
        val usd = liq.price * liq.volumeBtc
        val event = LiquidationEvent(
            id = "${liq.timestampMs}-${++liqSequence}",
            timestampMs = liq.timestampMs,
            price = liq.price,
            volumeBtc = liq.volumeBtc,
            usdValue = usd,
            isLongLiquidated = liq.isLongLiquidated
        )
        liqWindow5m.addLast(event)
        recentLiqsFeed.addFirst(event)
        while (recentLiqsFeed.size > MAX_RECENT_LIQS) {
            recentLiqsFeed.removeLast()
        }

        val sec = liq.timestampMs / 1000L
        val bucket = secondBuckets[sec] ?: MutableSecondBucket(
            epochSeconds = sec,
            open = liq.price,
            high = liq.price,
            low = liq.price,
            close = liq.price
        ).also { secondBuckets[sec] = it }

        if (liq.isLongLiquidated) {
            bucket.longLiqUsd += usd
        } else {
            bucket.shortLiqUsd += usd
        }
        updateLiveKlinesWithLiquidationLocked(sec, usd, liq.isLongLiquidated)

        val nowMs = System.currentTimeMillis()
        pruneHistoryLocked(nowMs)

        val liq1mSum = computeLiq1mTotalLocked(nowMs)
        val threshold = radarConfig.liquidation1mThresholdUsd
        if (radarConfig.liquidation1mEnabled && liq1mSum >= threshold) {
            lastAlertTriggeredMs = nowMs
            if (nowMs - lastTriggerLiqMs >= TRIGGER_COOLDOWN_MS) {
                lastTriggerLiqMs = nowMs
                val priceNow = if (lastPrice > 0.0) lastPrice else liq.price
                val badge = TerminalFormatters.formatUsdCompact(liq1mSum)
                val reason = "Сгорело $badge за 1 мин (порог ${TerminalFormatters.formatUsdCompact(threshold)})"
                recordAlertLocked(
                    AlertHistoryItem(
                        id = "liq_${++alertSequence}",
                        timestampMs = nowMs,
                        type = AlertEventType.LIQUIDATION_FLUSH,
                        title = "Смыв ликвидаций (1м)",
                        reason = reason,
                        metricBadge = badge,
                        priceAtTrigger = priceNow
                    )
                )
                dispatches.add(
                    TriggerDispatch(
                        sirenTone = SirenTone.LIQUIDATION,
                        notifTitle = "🔥 Смыв толпы Bybit: $badge",
                        notifBody = "BTC ${TerminalFormatters.formatPrice(priceNow)} · Проверьте график на отскок!"
                    )
                )
            }
        }
    }

    private fun recordAlertLocked(item: AlertHistoryItem) {
        alertHistoryLog.add(0, item)
        while (alertHistoryLog.size > MAX_ALERT_HISTORY) {
            alertHistoryLog.removeAt(alertHistoryLog.lastIndex)
        }
    }

    private fun updateAlertFollowUpOutcomesLocked(nowMs: Long, currentPrice: Double) {
        if (currentPrice <= 0.0 || alertHistoryLog.isEmpty()) return
        for (i in alertHistoryLog.indices) {
            val item = alertHistoryLog[i]
            if (item.priceAfter2m == null && nowMs - item.timestampMs >= OUTCOME_FOLLOWUP_MS) {
                val targetSec = (item.timestampMs + OUTCOME_FOLLOWUP_MS) / 1000L
                val measuredPrice = secondBuckets.floorEntry(targetSec)?.value?.close
                    ?: secondBuckets.ceilingEntry(targetSec)?.value?.close
                    ?: currentPrice
                alertHistoryLog[i] = item.copy(priceAfter2m = measuredPrice)
            }
        }
    }

    private fun handleTickerDeltaLocked(delta: BybitStreamEvent.TickerDelta) {
        var shouldCache = false
        delta.lastPrice?.let { price ->
            if (lastPrice > 0.0 && price != lastPrice) {
                previousPrice = lastPrice
            }
            lastPrice = price
            shouldCache = true
        }
        delta.fundingRate?.let { fundingRate = it }
        delta.openInterestValue?.let { openInterestValue = it }
        delta.price24hPcnt?.let {
            price24hPercent = it * 100.0
            shouldCache = true
        }
        if (shouldCache && lastPrice > 0.0) {
            val editor = tickerCachePrefs.edit().putFloat("last_btc_price", lastPrice.toFloat())
            price24hPercent?.let { pct -> editor.putFloat("last_btc_pct24h", pct.toFloat()) }
            editor.apply()
        }
    }

    private fun handleOrderBookLocked(update: BybitStreamEvent.OrderBookUpdate) {
        if (update.isSnapshot) {
            bidBook.clear()
            askBook.clear()
        }
        for ((price, size) in update.bids) {
            if (size <= 0.0) bidBook.remove(price) else bidBook[price] = size
        }
        for ((price, size) in update.asks) {
            if (size <= 0.0) askBook.remove(price) else askBook[price] = size
        }
    }

    private fun updateLiveKlinesWithTradeLocked(trade: BybitStreamEvent.FuturesTrade) {
        if (klineCache.isEmpty()) return
        val tradeSec = trade.timestampMs / 1000L
        for ((interval, map) in klineCache) {
            if (map.isEmpty()) continue
            val step = interval.seconds.toLong()
            val lastSlot = map.lastKey()
            val slot = if (interval == ChartInterval.WEEK_1) {
                if (tradeSec >= lastSlot && tradeSec - lastSlot < step) lastSlot
                else lastSlot + ((tradeSec - lastSlot).coerceAtLeast(0L) / step) * step
            } else {
                (tradeSec / step) * step
            }
            if (slot < lastSlot) continue
            val candle = map[slot]
            if (candle == null) {
                val prevClose = map.lastEntry()?.value?.close ?: trade.price
                map[slot] = MutableSecondBucket(
                    epochSeconds = slot,
                    open = prevClose,
                    high = maxOf(prevClose, trade.price),
                    low = minOf(prevClose, trade.price),
                    close = trade.price,
                    volumeBtc = trade.volumeBtc
                )
                while (map.size > 320) map.pollFirstEntry()
            } else {
                if (trade.price > candle.high) candle.high = trade.price
                if (trade.price < candle.low) candle.low = trade.price
                candle.close = trade.price
                candle.volumeBtc += trade.volumeBtc
            }
        }
    }

    private fun updateLiveKlinesWithLiquidationLocked(
        sec: Long,
        usd: Double,
        isLongLiq: Boolean
    ) {
        for ((interval, map) in klineCache) {
            if (map.isEmpty()) continue
            val lastSlot = map.lastKey()
            val step = interval.seconds.toLong()
            val targetEntry = map.floorEntry(sec)
            val candle = if (targetEntry != null && sec - targetEntry.key < step) {
                targetEntry.value
            } else if (sec >= lastSlot) {
                map[lastSlot]
            } else null
            if (candle != null) {
                if (isLongLiq) candle.longLiqUsd += usd else candle.shortLiqUsd += usd
            }
        }
    }

    private fun computeOrderBookWallsLocked(): OrderBookWalls {
        if (bidBook.isEmpty() && askBook.isEmpty()) return OrderBookWalls()
        val topAsks = askBook.entries
            .asSequence()
            .map { (p, s) -> OrderBookWall(price = p, sizeBtc = s, usdValue = p * s) }
            .sortedByDescending { it.usdValue }
            .take(3)
            .sortedByDescending { it.price }
            .toList()

        val topBids = bidBook.entries
            .asSequence()
            .map { (p, s) -> OrderBookWall(price = p, sizeBtc = s, usdValue = p * s) }
            .sortedByDescending { it.usdValue }
            .take(3)
            .sortedByDescending { it.price }
            .toList()

        return OrderBookWalls(topAskWalls = topAsks, topBidWalls = topBids)
    }

    private fun pruneHistoryLocked(nowMs: Long) {
        val cutoff5m = nowMs - WINDOW_5M_MS
        val cutoff15m = nowMs - WINDOW_15M_MS
        while (spotFlowWindow.isNotEmpty() && spotFlowWindow.first().timestampMs < cutoff5m) {
            spotFlowWindow.removeFirst()
        }
        while (futuresFlowWindow.isNotEmpty() && futuresFlowWindow.first().timestampMs < cutoff5m) {
            futuresFlowWindow.removeFirst()
        }
        while (liqWindow5m.isNotEmpty() && liqWindow5m.first().timestampMs < cutoff15m) {
            liqWindow5m.removeFirst()
        }
        val minEpochSec = (nowMs / 1000L) - MAX_HISTORY_SECONDS
        while (secondBuckets.isNotEmpty() && secondBuckets.firstKey() < minEpochSec) {
            secondBuckets.pollFirstEntry()
        }
    }

    private fun computeLiq1mTotalLocked(nowMs: Long): Double {
        val cutoff1m = nowMs - WINDOW_1M_MS
        var sum = 0.0
        for (item in liqWindow5m) {
            if (item.timestampMs >= cutoff1m) {
                sum += item.usdValue
            }
        }
        return sum
    }

    private fun startUiSnapshotLoop() {
        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                publishSnapshot()
                delay(UI_REFRESH_INTERVAL_MS)
            }
        }
    }

    private fun publishSnapshot() {
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        val snapshot = synchronized(stateLock) {
            pruneHistoryLocked(nowMs)

            val candles = buildCandlesLocked(selectedInterval)
            val currentPrice = if (lastPrice > 0.0) {
                lastPrice
            } else {
                candles.lastOrNull()?.close ?: 0.0
            }

            if (currentPrice > 0.0) {
                if (!riskCalcState.isManualEntry) {
                    val liveStr = java.lang.String.format(java.util.Locale.US, "%.1f", currentPrice)
                    if (riskCalcState.entryPriceInput != liveStr) {
                        riskCalcState = riskCalcState.copy(entryPriceInput = liveStr)
                    }
                }
                if (!riskCalcState.isManualTarget && riskCalcState.targetPriceInput.isBlank()) {
                    val entry = riskCalcState.effectiveEntryPrice(currentPrice)
                    val factor = if (riskCalcState.direction == TradeDirection.UP) 1.01 else 0.99
                    val targetStr = java.lang.String.format(java.util.Locale.US, "%.1f", entry * factor)
                    riskCalcState = riskCalcState.copy(targetPriceInput = targetStr)
                }
            }

            updateAlertFollowUpOutcomesLocked(nowMs, currentPrice)

            val change1m = computePercentChangeLocked(currentPrice, nowSec - 60L)
            val change5m = computePercentChangeLocked(currentPrice, nowSec - 300L)
            val change15m = computePercentChangeLocked(currentPrice, nowSec - 900L)
            val historySpanSec = if (secondBuckets.size >= 2) {
                (secondBuckets.lastKey() - secondBuckets.firstKey()).toInt().coerceIn(0, 900)
            } else 0

            var longLiq5m = 0.0
            var shortLiq5m = 0.0
            var longLiq15m = 0.0
            var shortLiq15m = 0.0
            var liq1mTotal = 0.0
            val cutoff1m = nowMs - WINDOW_1M_MS
            val cutoff5m = nowMs - WINDOW_5M_MS
            for (liq in liqWindow5m) {
                if (liq.isLongLiquidated) longLiq15m += liq.usdValue else shortLiq15m += liq.usdValue
                if (liq.timestampMs >= cutoff5m) {
                    if (liq.isLongLiquidated) longLiq5m += liq.usdValue else shortLiq5m += liq.usdValue
                }
                if (liq.timestampMs >= cutoff1m) liq1mTotal += liq.usdValue
            }

            var spotBuy = 0.0
            var spotSell = 0.0
            for (s in spotFlowWindow) {
                if (s.isBuy) spotBuy += s.usdValue else spotSell += s.usdValue
            }
            val spotDelta = spotBuy - spotSell

            var futBuy = 0.0
            var futSell = 0.0
            for (f in futuresFlowWindow) {
                if (f.isBuy) futBuy += f.usdValue else futSell += f.usdValue
            }
            val futDelta = futBuy - futSell

            val spotFuturesVerdict = classifySpotVsFutures(
                spotDelta = spotDelta,
                spotTotal = spotBuy + spotSell,
                futDelta = futDelta,
                futTotal = futBuy + futSell
            )
            val crowdVerdict = classifyCrowdSkew(fundingRate)

            val cfg = radarConfig
            val fast1mActive = cfg.fastImpulse1mEnabled &&
                change1m != null && abs(change1m) >= cfg.fastImpulse1mThreshold
            val surge5mActive = cfg.newsSurge5mEnabled &&
                change5m != null && abs(change5m) >= cfg.newsSurge5mThreshold
            val major15mActive = cfg.majorMove15mEnabled &&
                change15m != null && abs(change15m) >= cfg.majorMove15mThreshold
            val liqActive = cfg.liquidation1mEnabled &&
                liq1mTotal >= cfg.liquidation1mThresholdUsd

            TerminalUiState(
                futuresStatus = futuresStatus,
                spotStatus = spotStatus,
                lastPrice = currentPrice,
                previousPrice = previousPrice,
                price24hPercent = price24hPercent,
                change1mPercent = change1m,
                change5mPercent = change5m,
                change15mPercent = change15m,
                priceHistorySecondsCount = historySpanSec,
                openInterestBillions = openInterestValue?.let { it / 1_000_000_000.0 },
                fundingRate = fundingRate,
                fearGreed = fearGreed,
                selectedInterval = selectedInterval,
                isLoadingKlines = isLoadingKlines,
                candles = candles,
                orderBookWalls = computeOrderBookWallsLocked(),
                recentLiquidations = recentLiqsFeed.toList(),
                longLiq5mUsd = longLiq5m,
                shortLiq5mUsd = shortLiq5m,
                longLiq15mUsd = longLiq15m,
                shortLiq15mUsd = shortLiq15m,
                liq1mTotalUsd = liq1mTotal,
                spotNetDelta5mUsd = spotDelta,
                spotBuyVolume5mUsd = spotBuy,
                spotSellVolume5mUsd = spotSell,
                futuresNetDelta5mUsd = futDelta,
                futuresBuyVolume5mUsd = futBuy,
                futuresSellVolume5mUsd = futSell,
                spotFuturesVerdict = spotFuturesVerdict,
                crowdSkewVerdict = crowdVerdict,
                soundEnabled = soundEnabled,
                keepScreenOn = keepScreenOn,
                backgroundService24x7Enabled = backgroundService24x7Enabled,
                isLargeUiScale = isLargeUiScale,
                telegramBotToken = telegramBotToken,
                telegramChatId = telegramChatId,
                isSendingTelegramTest = isSendingTelegramTest,
                telegramStatusMessage = telegramStatusMessage,
                telegramStatusSuccess = telegramStatusSuccess,
                radarConfig = cfg,
                isFastImpulse1mActive = fast1mActive,
                isNewsSurge5mActive = surge5mActive,
                isMajorMove15mActive = major15mActive,
                isLiquidationAlertActive = liqActive,
                alertHistory = alertHistoryLog.toList(),
                lastAlertTimestampMs = lastAlertTriggeredMs,
                riskCalculator = riskCalcState,
                riskResult = calculateRisk(currentPrice, riskCalcState),
                leverageComparison = buildLeverageComparison(currentPrice, riskCalcState)
            )
        }
        _uiState.value = snapshot
        RadarForegroundBridge.updateSnapshot(
            ForegroundRadarSnapshot(
                lastPrice = snapshot.lastPrice,
                price24hPercent = snapshot.price24hPercent,
                change1mPercent = snapshot.change1mPercent,
                futuresOnline = snapshot.futuresStatus == ConnectionStatus.ONLINE,
                spotOnline = snapshot.spotStatus == ConnectionStatus.ONLINE,
                bufferSeconds = snapshot.priceHistorySecondsCount
            )
        )
    }

    private fun buildCandlesLocked(interval: ChartInterval): List<Candle> {
        if (interval.isStandardKline) {
            val cached = klineCache[interval] ?: return emptyList()
            return cached.values.map {
                Candle(
                    epochSeconds = it.epochSeconds,
                    open = it.open,
                    high = it.high,
                    low = it.low,
                    close = it.close,
                    volumeBtc = it.volumeBtc,
                    longLiqUsd = it.longLiqUsd,
                    shortLiqUsd = it.shortLiqUsd
                )
            }
        }
        if (secondBuckets.isEmpty()) return emptyList()
        val step = interval.seconds.toLong()
        val grouped = LinkedHashMap<Long, MutableSecondBucket>()

        for ((sec, bucket) in secondBuckets) {
            val slot = (sec / step) * step
            val agg = grouped[slot]
            if (agg == null) {
                grouped[slot] = MutableSecondBucket(
                    epochSeconds = slot,
                    open = bucket.open,
                    high = bucket.high,
                    low = bucket.low,
                    close = bucket.close,
                    volumeBtc = bucket.volumeBtc,
                    longLiqUsd = bucket.longLiqUsd,
                    shortLiqUsd = bucket.shortLiqUsd
                )
            } else {
                if (bucket.high > agg.high) agg.high = bucket.high
                if (bucket.low < agg.low) agg.low = bucket.low
                agg.close = bucket.close
                agg.volumeBtc += bucket.volumeBtc
                agg.longLiqUsd += bucket.longLiqUsd
                agg.shortLiqUsd += bucket.shortLiqUsd
            }
        }

        val allCandles = grouped.values.map {
            Candle(
                epochSeconds = it.epochSeconds,
                open = it.open,
                high = it.high,
                low = it.low,
                close = it.close,
                volumeBtc = it.volumeBtc,
                longLiqUsd = it.longLiqUsd,
                shortLiqUsd = it.shortLiqUsd
            )
        }
        return if (allCandles.size > 300) {
            allCandles.takeLast(300)
        } else {
            allCandles
        }
    }

    private fun computePercentChangeLocked(currentPrice: Double, targetEpochSec: Long): Double? {
        if (currentPrice <= 0.0 || secondBuckets.isEmpty()) return null
        val refEntry = secondBuckets.floorEntry(targetEpochSec)
            ?: secondBuckets.ceilingEntry(targetEpochSec)
            ?: return null
        val refPrice = refEntry.value.open
        if (refPrice <= 0.0) return null
        return ((currentPrice - refPrice) / refPrice) * 100.0
    }

    private fun computePercentChangeExactWindowLocked(
        currentPrice: Double,
        targetEpochSec: Long,
        minAgeSec: Long
    ): Double? {
        if (currentPrice <= 0.0 || secondBuckets.isEmpty()) return null
        val newestSec = secondBuckets.lastKey()
        val refEntry = secondBuckets.floorEntry(targetEpochSec)
            ?: secondBuckets.ceilingEntry(targetEpochSec)
            ?: return null
        if (newestSec - refEntry.key < minAgeSec) return null
        val refPrice = refEntry.value.open
        if (refPrice <= 0.0) return null
        return ((currentPrice - refPrice) / refPrice) * 100.0
    }

    private fun classifySpotVsFutures(
        spotDelta: Double,
        spotTotal: Double,
        futDelta: Double,
        futTotal: Double
    ): SpotFuturesVerdict {
        val spotThreshold = maxOf(15_000.0, spotTotal * 0.04)
        val futThreshold = maxOf(40_000.0, futTotal * 0.04)
        val spotStrongBuy = spotDelta > spotThreshold
        val spotStrongSell = spotDelta < -spotThreshold
        val futStrongBuy = futDelta > futThreshold
        val futStrongSell = futDelta < -futThreshold

        return when {
            spotStrongBuy && futStrongSell -> SpotFuturesVerdict.SPOT_ABSORBING_BOUNCE
            spotStrongSell && futStrongBuy -> SpotFuturesVerdict.FUTURES_PUMP_SPOT_SELL
            spotStrongBuy && futStrongBuy -> SpotFuturesVerdict.STRONG_SYNCED_BUY
            spotStrongSell && futStrongSell -> SpotFuturesVerdict.STRONG_SYNCED_SELL
            abs(spotDelta) > spotThreshold && spotDelta > 0 && futDelta < 0 ->
                SpotFuturesVerdict.SPOT_ABSORBING_BOUNCE
            abs(spotDelta) > spotThreshold && spotDelta < 0 && futDelta > 0 ->
                SpotFuturesVerdict.FUTURES_PUMP_SPOT_SELL
            else -> SpotFuturesVerdict.NEUTRAL
        }
    }

    private fun classifyCrowdSkew(fundingRate: Double?): CrowdSkewVerdict {
        val rate = fundingRate ?: return CrowdSkewVerdict.CALM
        return when {
            rate >= 0.00015 -> CrowdSkewVerdict.OVERHEATED_LONG
            rate <= -0.00005 -> CrowdSkewVerdict.SHORT_HEAVY
            else -> CrowdSkewVerdict.CALM
        }
    }

    private fun calculateRisk(
        currentPrice: Double,
        calc: RiskCalculatorUiState
    ): RiskCalculationResult {
        val margin = calc.marginUsd
        val leverage = calc.leverage.coerceAtLeast(1)
        val positionSize = margin * leverage
        val marketFee = positionSize * BYBIT_MARKET_ROUND_TRIP_FEE_RATE
        val limitFee = positionSize * BYBIT_LIMIT_ROUND_TRIP_FEE_RATE

        val entryPrice = calc.effectiveEntryPrice(currentPrice)
        if (entryPrice <= 0.0) {
            return RiskCalculationResult(
                positionSizeUsd = positionSize,
                marketFeeUsd = marketFee,
                limitFeeUsd = limitFee
            )
        }

        val targetPrice = calc.effectiveTargetPrice(entryPrice)
        val positionSizeBtc = positionSize / entryPrice

        // Liquidation price with ~0.4% maintenance margin rate
        val liqMoveFraction = ((1.0 / leverage) - BYBIT_MAINTENANCE_MARGIN_RATE).coerceAtLeast(0.001)
        val distanceToLiqPct = liqMoveFraction * 100.0
        val liqPrice = when (calc.direction) {
            TradeDirection.UP -> (entryPrice * (1.0 - liqMoveFraction)).coerceAtLeast(0.0)
            TradeDirection.DOWN -> entryPrice * (1.0 + liqMoveFraction)
        }
        val distanceToLiqUsd = abs(entryPrice - liqPrice)
        val isLiqUnderOnePct = distanceToLiqPct < 1.0

        // Profit / loss at target exit price
        val priceMoveSigned = when (calc.direction) {
            TradeDirection.UP -> targetPrice - entryPrice
            TradeDirection.DOWN -> entryPrice - targetPrice
        }
        val moveFractionInTradeDir = priceMoveSigned / entryPrice
        val targetMoveUsd = targetPrice - entryPrice
        val targetMovePercent = ((targetPrice - entryPrice) / entryPrice) * 100.0

        val grossPnlUsd = positionSize * moveFractionInTradeDir
        val netMarketUsd = grossPnlUsd - marketFee
        val netMarketPct = if (margin > 0.0) (netMarketUsd / margin) * 100.0 else 0.0
        val netLimitUsd = grossPnlUsd - limitFee
        val netLimitPct = if (margin > 0.0) (netLimitUsd / margin) * 100.0 else 0.0

        return RiskCalculationResult(
            entryPrice = entryPrice,
            targetPrice = targetPrice,
            targetMoveUsd = targetMoveUsd,
            targetMovePercent = targetMovePercent,
            positionSizeUsd = positionSize,
            positionSizeBtc = positionSizeBtc,
            marketFeeUsd = marketFee,
            limitFeeUsd = limitFee,
            liquidationPrice = liqPrice,
            distanceToLiqUsd = distanceToLiqUsd,
            distanceToLiqPercent = distanceToLiqPct,
            isLiqUnderOnePercent = isLiqUnderOnePct,
            grossProfitAtTargetUsd = grossPnlUsd,
            netProfitMarketUsd = netMarketUsd,
            netProfitMarketPercent = netMarketPct,
            netProfitLimitUsd = netLimitUsd,
            netProfitLimitPercent = netLimitPct
        )
    }

    private fun buildLeverageComparison(
        currentPrice: Double,
        calc: RiskCalculatorUiState
    ): List<LeverageComparisonRow> {
        return COMPARISON_LEVERAGES.map { lev ->
            val res = calculateRisk(currentPrice, calc.copy(leverage = lev))
            LeverageComparisonRow(
                leverage = lev,
                positionSizeUsd = res.positionSizeUsd,
                positionSizeBtc = res.positionSizeBtc,
                marketFeeUsd = res.marketFeeUsd,
                limitFeeUsd = res.limitFeeUsd,
                liquidationPrice = res.liquidationPrice,
                distanceToLiqUsd = res.distanceToLiqUsd,
                distanceToLiqPercent = res.distanceToLiqPercent,
                isLiqUnderOnePercent = res.isLiqUnderOnePercent,
                grossProfitAtTargetUsd = res.grossProfitAtTargetUsd,
                netProfitMarketUsd = res.netProfitMarketUsd,
                netProfitMarketPercent = res.netProfitMarketPercent,
                netProfitLimitUsd = res.netProfitLimitUsd,
                netProfitLimitPercent = res.netProfitLimitPercent
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        syncWakeLock(false)
        wsClient.stop()
    }
}

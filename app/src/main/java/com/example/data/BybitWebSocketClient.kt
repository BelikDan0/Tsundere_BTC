package com.example.data

import com.example.model.ConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

sealed interface BybitStreamEvent {
    data class FuturesTrade(
        val price: Double,
        val volumeBtc: Double,
        val isBuy: Boolean,
        val timestampMs: Long
    ) : BybitStreamEvent

    data class SpotTrade(
        val price: Double,
        val volumeBtc: Double,
        val isBuy: Boolean,
        val timestampMs: Long
    ) : BybitStreamEvent

    data class Liquidation(
        val price: Double,
        val volumeBtc: Double,
        val isLongLiquidated: Boolean,
        val timestampMs: Long
    ) : BybitStreamEvent

    data class TickerDelta(
        val lastPrice: Double?,
        val fundingRate: Double?,
        val openInterestValue: Double?,
        val price24hPcnt: Double?
    ) : BybitStreamEvent

    data class OrderBookUpdate(
        val isSnapshot: Boolean,
        val bids: List<Pair<Double, Double>>,
        val asks: List<Pair<Double, Double>>
    ) : BybitStreamEvent

    data class FuturesConnectionChanged(val status: ConnectionStatus) : BybitStreamEvent
    data class SpotConnectionChanged(val status: ConnectionStatus) : BybitStreamEvent
}

/**
 * Direct public Bybit V5 WebSocket client (Linear Futures + Spot) with 20s heartbeat ping,
 * automatic reconnect with exponential backoff, and lightweight public REST bootstrap.
 */
class BybitWebSocketClient(
    private val scope: CoroutineScope
) {
    companion object {
        private const val WS_LINEAR_URL = "wss://stream.bybit.com/v5/public/linear"
        private const val WS_SPOT_URL = "wss://stream.bybit.com/v5/public/spot"
        private const val REST_RECENT_TRADES_URL =
            "https://api.bybit.com/v5/market/recent-trade?category=linear&symbol=BTCUSDT&limit=1000"
        private const val REST_TICKER_URL =
            "https://api.bybit.com/v5/market/tickers?category=linear&symbol=BTCUSDT"
        private const val REST_KLINE_BASE_URL =
            "https://api.bybit.com/v5/market/kline?category=linear&symbol=BTCUSDT&limit=300&interval="
        private const val PING_INTERVAL_MS = 20_000L
        private const val PING_PAYLOAD = """{"op":"ping"}"""
        private const val LINEAR_SUBSCRIBE_PAYLOAD =
            """{"op":"subscribe","args":["publicTrade.BTCUSDT","allLiquidation.BTCUSDT","tickers.BTCUSDT","orderbook.50.BTCUSDT"]}"""
        private const val SPOT_SUBSCRIBE_PAYLOAD =
            """{"op":"subscribe","args":["publicTrade.BTCUSDT"]}"""
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _events = MutableSharedFlow<BybitStreamEvent>(
        replay = 0,
        extraBufferCapacity = 2048
    )
    val events: SharedFlow<BybitStreamEvent> = _events.asSharedFlow()

    private val isStarted = AtomicBoolean(false)

    @Volatile
    private var linearSocket: WebSocket? = null

    @Volatile
    private var spotSocket: WebSocket? = null

    @Volatile
    private var lastLinearRxMs: Long = 0L

    @Volatile
    private var lastSpotRxMs: Long = 0L

    private var linearPingJob: Job? = null
    private var spotPingJob: Job? = null
    private var linearReconnectJob: Job? = null
    private var spotReconnectJob: Job? = null

    private var linearAttempt = 0
    private var spotAttempt = 0

    fun start() {
        if (!isStarted.compareAndSet(false, true)) return
        bootstrapInitialMarketSnapshot(includeRecentTrades = true)
        connectLinear()
        connectSpot()
    }

    fun reconnectAll() {
        if (!isStarted.get()) {
            start()
            return
        }
        linearAttempt = 0
        spotAttempt = 0
        bootstrapInitialMarketSnapshot(includeRecentTrades = true)
        closeLinearSocket()
        closeSpotSocket()
        connectLinear()
        connectSpot()
    }

    /**
     * Called when the user returns to the app from another app (e.g. browser/Telegram on Xiaomi).
     * If the 24/7 ForegroundService kept the sockets alive (messages received within last 20s),
     * keeps the stream running seamlessly without triggering a reconnect state.
     */
    fun onAppResumed() {
        if (!isStarted.get()) {
            start()
            return
        }
        val now = System.currentTimeMillis()
        val linearHealthy = (now - lastLinearRxMs < 22_000L) &&
            runCatching { linearSocket?.send(PING_PAYLOAD) == true }.getOrDefault(false)
        if (!linearHealthy) {
            linearAttempt = 0
            bootstrapInitialMarketSnapshot(includeRecentTrades = true)
            closeLinearSocket()
            connectLinear()
        } else {
            bootstrapInitialMarketSnapshot(includeRecentTrades = false)
        }

        val spotHealthy = (now - lastSpotRxMs < 28_000L) &&
            runCatching { spotSocket?.send(PING_PAYLOAD) == true }.getOrDefault(false)
        if (!spotHealthy) {
            spotAttempt = 0
            closeSpotSocket()
            connectSpot()
        }
    }

    /**
     * Periodically invoked by BtcRadarForegroundService (24/7 background watchdog) while held
     * under PARTIAL_WAKE_LOCK + WifiLock to guarantee sockets stay open and responsive 24/7.
     */
    fun ensureAliveInBackground() {
        if (!isStarted.get()) {
            start()
            return
        }
        val now = System.currentTimeMillis()
        val linearPingSent = runCatching { linearSocket?.send(PING_PAYLOAD) == true }.getOrDefault(false)
        if (!linearPingSent || (lastLinearRxMs > 0L && now - lastLinearRxMs > 30_000L)) {
            if (linearReconnectJob?.isActive != true) {
                linearAttempt = 0
                closeLinearSocket()
                connectLinear()
            }
        }

        val spotPingSent = runCatching { spotSocket?.send(PING_PAYLOAD) == true }.getOrDefault(false)
        if (!spotPingSent || (lastSpotRxMs > 0L && now - lastSpotRxMs > 35_000L)) {
            if (spotReconnectJob?.isActive != true) {
                spotAttempt = 0
                closeSpotSocket()
                connectSpot()
            }
        }
    }

    fun stop() {
        isStarted.set(false)
        linearReconnectJob?.cancel()
        spotReconnectJob?.cancel()
        closeLinearSocket()
        closeSpotSocket()
        okHttpClient.dispatcher.executorService.shutdown()
    }

    /**
     * Fetches the latest 300 historical candles from Bybit V5 public linear kline REST API.
     */
    fun fetchHistoricalKlinesBlocking(intervalParam: String): List<com.example.model.Candle> {
        return runCatching {
            val request = Request.Builder()
                .url("$REST_KLINE_BASE_URL$intervalParam")
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val list = JSONObject(body)
                    .optJSONObject("result")
                    ?.optJSONArray("list")
                    ?: return@use emptyList()

                val candles = ArrayList<com.example.model.Candle>(list.length())
                // Bybit returns newest first; iterate in reverse for oldest -> newest order
                for (i in list.length() - 1 downTo 0) {
                    val row = list.optJSONArray(i) ?: continue
                    if (row.length() < 6) continue
                    val startMs = row.optString(0).toLongOrNull() ?: continue
                    val open = row.optString(1).toDoubleOrNull() ?: continue
                    val high = row.optString(2).toDoubleOrNull() ?: continue
                    val low = row.optString(3).toDoubleOrNull() ?: continue
                    val close = row.optString(4).toDoubleOrNull() ?: continue
                    val vol = row.optString(5).toDoubleOrNull() ?: 0.0
                    candles.add(
                        com.example.model.Candle(
                            epochSeconds = startMs / 1000L,
                            open = open,
                            high = high,
                            low = low,
                            close = close,
                            volumeBtc = vol
                        )
                    )
                }
                candles
            }
        }.getOrDefault(emptyList())
    }

    private fun bootstrapInitialMarketSnapshot(includeRecentTrades: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            // Seed initial ticker (lastPrice, fundingRate, openInterestValue)
            runCatching {
                val request = Request.Builder().url(REST_TICKER_URL).build()
                okHttpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string() ?: return@use
                    val root = JSONObject(body)
                    val list = root.optJSONObject("result")?.optJSONArray("list") ?: return@use
                    if (list.length() > 0) {
                        val item = list.getJSONObject(0)
                        emitTickerObject(item)
                    }
                }
            }
            if (!includeRecentTrades) return@launch
            // Seed recent trades so the per-second chart renders immediately on launch
            runCatching {
                val request = Request.Builder().url(REST_RECENT_TRADES_URL).build()
                okHttpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string() ?: return@use
                    val root = JSONObject(body)
                    val list = root.optJSONObject("result")?.optJSONArray("list") ?: return@use
                    // Bybit returns newest first; replay oldest -> newest for clean OHLC candles
                    for (i in list.length() - 1 downTo 0) {
                        val trade = list.getJSONObject(i)
                        val price = trade.optString("price").toDoubleOrNull() ?: continue
                        val size = trade.optString("size").toDoubleOrNull() ?: continue
                        val side = trade.optString("side")
                        val time = trade.optString("time").toLongOrNull() ?: continue
                        _events.tryEmit(
                            BybitStreamEvent.FuturesTrade(
                                price = price,
                                volumeBtc = size,
                                isBuy = side.equals("Buy", ignoreCase = true),
                                timestampMs = time
                            )
                        )
                    }
                }
            }
        }
    }

    private fun connectLinear() {
        if (!isStarted.get()) return
        linearReconnectJob?.cancel()
        _events.tryEmit(
            BybitStreamEvent.FuturesConnectionChanged(
                if (linearAttempt == 0) ConnectionStatus.CONNECTING else ConnectionStatus.RECONNECTING
            )
        )

        val request = Request.Builder().url(WS_LINEAR_URL).build()
        linearSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== linearSocket) return
                linearAttempt = 0
                lastLinearRxMs = System.currentTimeMillis()
                webSocket.send(LINEAR_SUBSCRIBE_PAYLOAD)
                _events.tryEmit(BybitStreamEvent.FuturesConnectionChanged(ConnectionStatus.ONLINE))
                startLinearPing(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                lastLinearRxMs = System.currentTimeMillis()
                parseLinearMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (webSocket === linearSocket) {
                    scheduleLinearReconnect()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket === linearSocket) {
                    scheduleLinearReconnect()
                }
            }
        })
    }

    private fun connectSpot() {
        if (!isStarted.get()) return
        spotReconnectJob?.cancel()
        _events.tryEmit(
            BybitStreamEvent.SpotConnectionChanged(
                if (spotAttempt == 0) ConnectionStatus.CONNECTING else ConnectionStatus.RECONNECTING
            )
        )

        val request = Request.Builder().url(WS_SPOT_URL).build()
        spotSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== spotSocket) return
                spotAttempt = 0
                lastSpotRxMs = System.currentTimeMillis()
                webSocket.send(SPOT_SUBSCRIBE_PAYLOAD)
                _events.tryEmit(BybitStreamEvent.SpotConnectionChanged(ConnectionStatus.ONLINE))
                startSpotPing(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                lastSpotRxMs = System.currentTimeMillis()
                parseSpotMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (webSocket === spotSocket) {
                    scheduleSpotReconnect()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket === spotSocket) {
                    scheduleSpotReconnect()
                }
            }
        })
    }

    private fun startLinearPing(socket: WebSocket) {
        linearPingJob?.cancel()
        linearPingJob = scope.launch(Dispatchers.IO) {
            while (isActive && isStarted.get() && socket === linearSocket) {
                delay(PING_INTERVAL_MS)
                val ok = runCatching { socket.send(PING_PAYLOAD) }.getOrDefault(false)
                if (!ok) {
                    scheduleLinearReconnect()
                    break
                }
            }
        }
    }

    private fun startSpotPing(socket: WebSocket) {
        spotPingJob?.cancel()
        spotPingJob = scope.launch(Dispatchers.IO) {
            while (isActive && isStarted.get() && socket === spotSocket) {
                delay(PING_INTERVAL_MS)
                val ok = runCatching { socket.send(PING_PAYLOAD) }.getOrDefault(false)
                if (!ok) {
                    scheduleSpotReconnect()
                    break
                }
            }
        }
    }

    private fun scheduleLinearReconnect() {
        linearPingJob?.cancel()
        if (!isStarted.get()) return
        _events.tryEmit(BybitStreamEvent.FuturesConnectionChanged(ConnectionStatus.RECONNECTING))
        if (linearReconnectJob?.isActive == true) return
        linearReconnectJob = scope.launch(Dispatchers.IO) {
            val backoffMs = (1000L * (1 shl linearAttempt.coerceAtMost(3))).coerceAtMost(10_000L)
            linearAttempt++
            delay(backoffMs)
            closeLinearSocket()
            connectLinear()
        }
    }

    private fun scheduleSpotReconnect() {
        spotPingJob?.cancel()
        if (!isStarted.get()) return
        _events.tryEmit(BybitStreamEvent.SpotConnectionChanged(ConnectionStatus.RECONNECTING))
        if (spotReconnectJob?.isActive == true) return
        spotReconnectJob = scope.launch(Dispatchers.IO) {
            val backoffMs = (1000L * (1 shl spotAttempt.coerceAtMost(3))).coerceAtMost(10_000L)
            spotAttempt++
            delay(backoffMs)
            closeSpotSocket()
            connectSpot()
        }
    }

    private fun closeLinearSocket() {
        linearPingJob?.cancel()
        val s = linearSocket
        linearSocket = null
        runCatching { s?.close(1000, "reconnect") }
    }

    private fun closeSpotSocket() {
        spotPingJob?.cancel()
        val s = spotSocket
        spotSocket = null
        runCatching { s?.close(1000, "reconnect") }
    }

    private fun parseLinearMessage(text: String) {
        runCatching {
            val json = JSONObject(text)
            val topic = json.optString("topic")
            if (topic.isEmpty()) return

            when {
                topic.startsWith("publicTrade.") -> {
                    val data = json.optJSONArray("data") ?: return
                    for (i in 0 until data.length()) {
                        val item = data.getJSONObject(i)
                        val price = item.optString("p").toDoubleOrNull() ?: continue
                        val volume = item.optString("v").toDoubleOrNull() ?: continue
                        val side = item.optString("S")
                        val ts = item.optLong("T", System.currentTimeMillis())
                        _events.tryEmit(
                            BybitStreamEvent.FuturesTrade(
                                price = price,
                                volumeBtc = volume,
                                isBuy = side.equals("Buy", ignoreCase = true),
                                timestampMs = ts
                            )
                        )
                    }
                }

                topic.startsWith("allLiquidation.") -> {
                    val rawData = json.opt("data") ?: return
                    when (rawData) {
                        is JSONArray -> {
                            for (i in 0 until rawData.length()) {
                                parseLiquidationItem(rawData.getJSONObject(i))
                            }
                        }
                        is JSONObject -> parseLiquidationItem(rawData)
                    }
                }

                topic.startsWith("tickers.") -> {
                    val data = json.optJSONObject("data") ?: return
                    emitTickerObject(data)
                }

                topic.startsWith("orderbook.") -> {
                    val data = json.optJSONObject("data") ?: return
                    val isSnapshot = json.optString("type").equals("snapshot", ignoreCase = true)
                    val bids = parseBookLevels(data.optJSONArray("b"))
                    val asks = parseBookLevels(data.optJSONArray("a"))
                    if (isSnapshot || bids.isNotEmpty() || asks.isNotEmpty()) {
                        _events.tryEmit(
                            BybitStreamEvent.OrderBookUpdate(
                                isSnapshot = isSnapshot,
                                bids = bids,
                                asks = asks
                            )
                        )
                    }
                }
            }
        }
    }

    private fun parseBookLevels(arr: JSONArray?): List<Pair<Double, Double>> {
        if (arr == null || arr.length() == 0) return emptyList()
        val list = ArrayList<Pair<Double, Double>>(arr.length())
        for (i in 0 until arr.length()) {
            val pair = arr.optJSONArray(i) ?: continue
            if (pair.length() < 2) continue
            val price = pair.optString(0).toDoubleOrNull() ?: continue
            val size = pair.optString(1).toDoubleOrNull() ?: continue
            list.add(price to size)
        }
        return list
    }

    private fun parseLiquidationItem(item: JSONObject) {
        val price = item.optString("p").toDoubleOrNull() ?: return
        val volume = item.optString("v").toDoubleOrNull() ?: return
        val side = item.optString("S")
        val ts = item.optLong("T", System.currentTimeMillis())
        // Bybit V5 convention: S == "Buy" means long position was liquidated (buy-side forced close);
        // S == "Sell" means short position was liquidated.
        _events.tryEmit(
            BybitStreamEvent.Liquidation(
                price = price,
                volumeBtc = volume,
                isLongLiquidated = side.equals("Buy", ignoreCase = true),
                timestampMs = ts
            )
        )
    }

    private fun emitTickerObject(data: JSONObject) {
        val lastPrice = parseOptionalDouble(data, "lastPrice")
        val fundingRate = parseOptionalDouble(data, "fundingRate")
        val openInterestValue = parseOptionalDouble(data, "openInterestValue")
        val price24hPcnt = parseOptionalDouble(data, "price24hPcnt")
        if (lastPrice != null || fundingRate != null || openInterestValue != null || price24hPcnt != null) {
            _events.tryEmit(
                BybitStreamEvent.TickerDelta(
                    lastPrice = lastPrice,
                    fundingRate = fundingRate,
                    openInterestValue = openInterestValue,
                    price24hPcnt = price24hPcnt
                )
            )
        }
    }

    private fun parseOptionalDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.optString(key)
        if (raw.isEmpty()) return null
        return raw.toDoubleOrNull()
    }

    private fun parseSpotMessage(text: String) {
        runCatching {
            val json = JSONObject(text)
            val topic = json.optString("topic")
            if (!topic.startsWith("publicTrade.")) return
            val data = json.optJSONArray("data") ?: return
            for (i in 0 until data.length()) {
                val item = data.getJSONObject(i)
                val price = item.optString("p").toDoubleOrNull() ?: continue
                val volume = item.optString("v").toDoubleOrNull() ?: continue
                val side = item.optString("S")
                val ts = item.optLong("T", System.currentTimeMillis())
                _events.tryEmit(
                    BybitStreamEvent.SpotTrade(
                        price = price,
                        volumeBtc = volume,
                        isBuy = side.equals("Buy", ignoreCase = true),
                        timestampMs = ts
                    )
                )
            }
        }
    }
}

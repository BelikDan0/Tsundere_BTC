package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class TerminalTab(@StringRes val labelRes: Int) {
    CHART(R.string.tab_chart),
    RADAR(R.string.tab_radar),
    NEWS_AI(R.string.tab_news_ai),
    RISK(R.string.tab_risk),
    GUIDE(R.string.tab_guide)
}

enum class ChartInterval(
    val seconds: Int,
    @StringRes val labelRes: Int,
    val bybitKlineParam: String? = null
) {
    SEC_1(1, R.string.interval_1s, null),
    SEC_5(5, R.string.interval_5s, null),
    SEC_10(10, R.string.interval_10s, null),
    SEC_30(30, R.string.interval_30s, null),
    MIN_1(60, R.string.interval_1m, "1"),
    MIN_5(300, R.string.interval_5m, "5"),
    MIN_15(900, R.string.interval_15m, "15"),
    HOUR_1(3600, R.string.interval_1h, "60"),
    HOUR_4(14400, R.string.interval_4h, "240"),
    DAY_1(86400, R.string.interval_1d, "D"),
    WEEK_1(604800, R.string.interval_1w, "W");

    val isStandardKline: Boolean get() = bybitKlineParam != null
}

enum class ChartDisplayMode {
    CANDLES,
    LINE
}

data class OrderBookWall(
    val price: Double,
    val sizeBtc: Double,
    val usdValue: Double
)

data class OrderBookWalls(
    val topAskWalls: List<OrderBookWall> = emptyList(),
    val topBidWalls: List<OrderBookWall> = emptyList()
)

enum class ConnectionStatus {
    CONNECTING,
    ONLINE,
    RECONNECTING
}

enum class TradeDirection {
    UP,
    DOWN
}

enum class SpotFuturesVerdict {
    SPOT_ABSORBING_BOUNCE,
    FUTURES_PUMP_SPOT_SELL,
    STRONG_SYNCED_BUY,
    STRONG_SYNCED_SELL,
    NEUTRAL
}

enum class CrowdSkewVerdict {
    OVERHEATED_LONG,
    SHORT_HEAVY,
    CALM
}

enum class AlertEventType {
    LIQUIDATION_FLUSH,
    PRICE_SPIKE_UP,
    PRICE_SPIKE_DOWN
}

data class FearGreedIndex(
    val value: Int,
    val labelRu: String
)

data class AlertHistoryItem(
    val id: String,
    val timestampMs: Long,
    val type: AlertEventType,
    val title: String,
    val reason: String,
    val metricBadge: String,
    val priceAtTrigger: Double,
    val priceAfter2m: Double? = null
) {
    val outcome2mPercent: Double?
        get() {
            val p2 = priceAfter2m ?: return null
            if (priceAtTrigger <= 0.0) return null
            return ((p2 - priceAtTrigger) / priceAtTrigger) * 100.0
        }
}

data class RadarTriggersConfig(
    val fastImpulse1mEnabled: Boolean = true,
    val fastImpulse1mInput: String = "0.3",
    val newsSurge5mEnabled: Boolean = true,
    val newsSurge5mInput: String = "0.8",
    val majorMove15mEnabled: Boolean = true,
    val majorMove15mInput: String = "1.5",
    val liquidation1mEnabled: Boolean = true,
    val liquidation1mInput: String = "300000"
) {
    val fastImpulse1mThreshold: Double
        get() = fastImpulse1mInput.replace(",", ".").toDoubleOrNull()?.coerceIn(0.05, 20.0) ?: 0.3
    val newsSurge5mThreshold: Double
        get() = newsSurge5mInput.replace(",", ".").toDoubleOrNull()?.coerceIn(0.1, 30.0) ?: 0.8
    val majorMove15mThreshold: Double
        get() = majorMove15mInput.replace(",", ".").toDoubleOrNull()?.coerceIn(0.2, 50.0) ?: 1.5
    val liquidation1mThresholdUsd: Double
        get() = liquidation1mInput.replace(",", ".").replace(" ", "").toDoubleOrNull()?.coerceIn(10_000.0, 50_000_000.0) ?: 300_000.0
}

data class Candle(
    val epochSeconds: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volumeBtc: Double,
    val longLiqUsd: Double = 0.0,
    val shortLiqUsd: Double = 0.0
) {
    val isBullish: Boolean get() = close >= open
    val hasLongLiquidationMarker: Boolean get() = longLiqUsd >= 2_500.0
    val hasShortLiquidationMarker: Boolean get() = shortLiqUsd >= 2_500.0
}

data class LiquidationEvent(
    val id: String,
    val timestampMs: Long,
    val price: Double,
    val volumeBtc: Double,
    val usdValue: Double,
    val isLongLiquidated: Boolean
)

data class RiskCalculatorUiState(
    val marginInput: String = "100",
    val leverage: Int = 20,
    val direction: TradeDirection = TradeDirection.UP,
    val entryPriceInput: String = "",
    val isManualEntry: Boolean = false,
    val targetPriceInput: String = "",
    val isManualTarget: Boolean = false
) {
    val marginUsd: Double
        get() = marginInput.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    fun effectiveEntryPrice(livePrice: Double): Double {
        val parsed = entryPriceInput.replace(",", ".").toDoubleOrNull()
        return if (isManualEntry && parsed != null && parsed > 0.0) {
            parsed
        } else if (livePrice > 0.0) {
            livePrice
        } else {
            parsed?.coerceAtLeast(0.0) ?: 0.0
        }
    }

    fun effectiveTargetPrice(entryPrice: Double): Double {
        val parsed = targetPriceInput.replace(",", ".").toDoubleOrNull()
        if (parsed != null && parsed > 0.0) return parsed
        if (entryPrice <= 0.0) return 0.0
        return when (direction) {
            TradeDirection.UP -> entryPrice * 1.01
            TradeDirection.DOWN -> entryPrice * 0.99
        }
    }
}

data class RiskCalculationResult(
    val entryPrice: Double = 0.0,
    val targetPrice: Double = 0.0,
    val targetMoveUsd: Double = 0.0,
    val targetMovePercent: Double = 0.0,
    val positionSizeUsd: Double = 0.0,
    val positionSizeBtc: Double = 0.0,
    val marketFeeUsd: Double = 0.0,
    val limitFeeUsd: Double = 0.0,
    val liquidationPrice: Double = 0.0,
    val distanceToLiqUsd: Double = 0.0,
    val distanceToLiqPercent: Double = 0.0,
    val isLiqUnderOnePercent: Boolean = false,
    val grossProfitAtTargetUsd: Double = 0.0,
    val netProfitMarketUsd: Double = 0.0,
    val netProfitMarketPercent: Double = 0.0,
    val netProfitLimitUsd: Double = 0.0,
    val netProfitLimitPercent: Double = 0.0
)

data class LeverageComparisonRow(
    val leverage: Int,
    val positionSizeUsd: Double,
    val positionSizeBtc: Double,
    val marketFeeUsd: Double,
    val limitFeeUsd: Double,
    val liquidationPrice: Double,
    val distanceToLiqUsd: Double,
    val distanceToLiqPercent: Double,
    val isLiqUnderOnePercent: Boolean,
    val grossProfitAtTargetUsd: Double,
    val netProfitMarketUsd: Double,
    val netProfitMarketPercent: Double,
    val netProfitLimitUsd: Double,
    val netProfitLimitPercent: Double
)

data class TerminalUiState(
    val futuresStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val spotStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val lastPrice: Double = 0.0,
    val previousPrice: Double = 0.0,
    val price24hPercent: Double? = null,
    val change1mPercent: Double? = null,
    val change5mPercent: Double? = null,
    val change15mPercent: Double? = null,
    val priceHistorySecondsCount: Int = 0,
    val openInterestBillions: Double? = null,
    val fundingRate: Double? = null,
    val fearGreed: FearGreedIndex? = null,
    val selectedInterval: ChartInterval = ChartInterval.SEC_1,
    val isLoadingKlines: Boolean = false,
    val candles: List<Candle> = emptyList(),
    val orderBookWalls: OrderBookWalls = OrderBookWalls(),
    val recentLiquidations: List<LiquidationEvent> = emptyList(),
    val longLiq5mUsd: Double = 0.0,
    val shortLiq5mUsd: Double = 0.0,
    val longLiq15mUsd: Double = 0.0,
    val shortLiq15mUsd: Double = 0.0,
    val liq1mTotalUsd: Double = 0.0,
    val spotNetDelta5mUsd: Double = 0.0,
    val spotBuyVolume5mUsd: Double = 0.0,
    val spotSellVolume5mUsd: Double = 0.0,
    val futuresNetDelta5mUsd: Double = 0.0,
    val futuresBuyVolume5mUsd: Double = 0.0,
    val futuresSellVolume5mUsd: Double = 0.0,
    val spotFuturesVerdict: SpotFuturesVerdict = SpotFuturesVerdict.NEUTRAL,
    val crowdSkewVerdict: CrowdSkewVerdict = CrowdSkewVerdict.CALM,
    val soundEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    val backgroundService24x7Enabled: Boolean = true,
    val isLargeUiScale: Boolean = false,
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val isSendingTelegramTest: Boolean = false,
    val telegramStatusMessage: String? = null,
    val telegramStatusSuccess: Boolean = false,
    val radarConfig: RadarTriggersConfig = RadarTriggersConfig(),
    val isFastImpulse1mActive: Boolean = false,
    val isNewsSurge5mActive: Boolean = false,
    val isMajorMove15mActive: Boolean = false,
    val isLiquidationAlertActive: Boolean = false,
    val alertHistory: List<AlertHistoryItem> = emptyList(),
    val lastAlertTimestampMs: Long = 0L,
    val riskCalculator: RiskCalculatorUiState = RiskCalculatorUiState(),
    val riskResult: RiskCalculationResult = RiskCalculationResult(),
    val leverageComparison: List<LeverageComparisonRow> = emptyList()
) {
    val isFullyOnline: Boolean
        get() = futuresStatus == ConnectionStatus.ONLINE && spotStatus == ConnectionStatus.ONLINE

    val hasAnyActiveAlert: Boolean
        get() = isFastImpulse1mActive || isNewsSurge5mActive || isMajorMove15mActive || isLiquidationAlertActive

    val isTelegramConfigured: Boolean
        get() = telegramBotToken.isNotBlank() && telegramChatId.isNotBlank()
}

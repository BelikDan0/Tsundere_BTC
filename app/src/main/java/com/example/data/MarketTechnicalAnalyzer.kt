package com.example.data

import com.example.model.Candle
import com.example.ui.util.TerminalFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class TimeframeTechnicalSummary(
    val label: String,
    val candleCount: Int,
    val periodHigh: Double,
    val periodLow: Double,
    val change30CandlesPercent: Double,
    val trendRu: String,
    val rsi14: Double,
    val rsiVerdictRu: String,
    val ema20: Double,
    val ema50: Double,
    val latestVolumeBtc: Double,
    val avgVolume20Btc: Double,
    val maxRecentVolumeRatio: Double,
    val volumeSpikeRu: String
)

data class MultiTimeframeReport(
    val high24h: Double,
    val low24h: Double,
    val tf5m: TimeframeTechnicalSummary?,
    val tf1h: TimeframeTechnicalSummary?,
    val tf4h: TimeframeTechnicalSummary?
) {
    fun formatForPrompt(currentPrice: Double): String = buildString {
        appendLine("=== ТЕХНИЧЕСКИЙ СРЕЗ ПО 3 ТАЙМФРЕЙМАМ (BYBIT KLINE: 5m, 1h, 4h) ===")
        if (high24h > 0.0 && low24h > 0.0) {
            val span = (high24h - low24h).coerceAtLeast(1.0)
            val posPct = if (currentPrice > 0.0) {
                (((currentPrice - low24h) / span) * 100.0).coerceIn(0.0, 100.0)
            } else 50.0
            appendLine(
                "Диапазон за 24 часа: Максимум = ${TerminalFormatters.formatPrice(high24h)}, " +
                    "Минимум = ${TerminalFormatters.formatPrice(low24h)} " +
                    "(текущая цена находится на ${String.format(Locale.US, "%.0f%%", posPct)} высоты суточного диапазона)"
            )
        }
        listOfNotNull(tf5m, tf1h, tf4h).forEach { tf ->
            appendLine("--- Таймфрейм ${tf.label} (анализ последних ${tf.candleCount} свечей) ---")
            appendLine(
                "• Локальный тренд: ${tf.trendRu} (изменение за 30 свечей: ${TerminalFormatters.formatPercentSigned(tf.change30CandlesPercent)}, " +
                    "диапазон 30 свечей: ${TerminalFormatters.formatPriceCompact(tf.periodLow)} – ${TerminalFormatters.formatPriceCompact(tf.periodHigh)})"
            )
            appendLine(
                "• Индикатор RSI(14): ${String.format(Locale.US, "%.1f", tf.rsi14)} (${tf.rsiVerdictRu})"
            )
            appendLine(
                "• Скользящие средние: EMA(20) = ${TerminalFormatters.formatPrice(tf.ema20)}, " +
                    "EMA(50) = ${TerminalFormatters.formatPrice(tf.ema50)}"
            )
            appendLine(
                "• Объемы: текущий ${String.format(Locale.US, "%.1f BTC", tf.latestVolumeBtc)} " +
                    "против среднего ${String.format(Locale.US, "%.1f BTC", tf.avgVolume20Btc)} — ${tf.volumeSpikeRu}"
            )
        }
    }
}

class MarketTechnicalAnalyzer {

    companion object {
        private const val KLINE_BASE_URL =
            "https://api.bybit.com/v5/market/kline?category=linear&symbol=BTCUSDT"
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun collectMultiTimeframeReport(currentPrice: Double): MultiTimeframeReport =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val d5m = async { runCatching { fetchKlines("5", 60) }.getOrDefault(emptyList()) }
                val d1h = async { runCatching { fetchKlines("60", 60) }.getOrDefault(emptyList()) }
                val d4h = async { runCatching { fetchKlines("240", 60) }.getOrDefault(emptyList()) }

                val candles5m = d5m.await()
                val candles1h = d1h.await()
                val candles4h = d4h.await()

                val last24hCandles = candles1h.takeLast(24)
                val high24h = maxOf(
                    last24hCandles.maxOfOrNull { it.high } ?: 0.0,
                    currentPrice
                )
                val low24h = last24hCandles.minOfOrNull { it.low }?.let {
                    if (currentPrice > 0.0) minOf(it, currentPrice) else it
                } ?: currentPrice

                MultiTimeframeReport(
                    high24h = high24h,
                    low24h = low24h,
                    tf5m = computeTimeframeSummary("5 минут (5m)", candles5m),
                    tf1h = computeTimeframeSummary("1 час (1h)", candles1h),
                    tf4h = computeTimeframeSummary("4 часа (4h)", candles4h)
                )
            }
        }

    private fun fetchKlines(intervalParam: String, limit: Int): List<Candle> {
        val url = "$KLINE_BASE_URL&interval=$intervalParam&limit=$limit"
        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val list = root.optJSONObject("result")?.optJSONArray("list") ?: return emptyList()
            val parsed = ArrayList<Candle>(list.length())
            // Bybit returns newest candle first; reverse to chronological order
            for (i in list.length() - 1 downTo 0) {
                val row = list.optJSONArray(i) ?: continue
                val startMs = row.optString(0).toLongOrNull() ?: continue
                val open = row.optString(1).toDoubleOrNull() ?: continue
                val high = row.optString(2).toDoubleOrNull() ?: continue
                val low = row.optString(3).toDoubleOrNull() ?: continue
                val close = row.optString(4).toDoubleOrNull() ?: continue
                val volume = row.optString(5).toDoubleOrNull() ?: 0.0
                parsed.add(
                    Candle(
                        epochSeconds = startMs / 1000L,
                        open = open,
                        high = high,
                        low = low,
                        close = close,
                        volumeBtc = volume
                    )
                )
            }
            return parsed
        }
    }

    private fun computeTimeframeSummary(
        label: String,
        candles: List<Candle>
    ): TimeframeTechnicalSummary? {
        if (candles.size < 15) return null
        val closes = candles.map { it.close }
        val lastClose = closes.last()

        val last30 = candles.takeLast(30)
        val high30 = last30.maxOf { it.high }
        val low30 = last30.minOf { it.low }
        val firstOpen30 = last30.first().open
        val change30Pct = if (firstOpen30 > 0.0) {
            ((lastClose - firstOpen30) / firstOpen30) * 100.0
        } else 0.0

        val ema20 = computeEma(closes, 20)
        val ema50 = computeEma(closes, 50)
        val rsi14 = computeRsi14(closes)

        val rsiVerdict = when {
            rsi14 >= 70.0 -> "ПЕРЕКУПЛЕННОСТЬ (>70) — рынок перегрет вверх, высок риск отката"
            rsi14 >= 60.0 -> "Сильный импульс покупателей (выше средней зоны)"
            rsi14 <= 30.0 -> "ПЕРЕПРОДАННОСТЬ (<30) — рынок сильно перепродан, вероятен технический отскок"
            rsi14 <= 40.0 -> "Давление продавцов (ниже средней зоны)"
            else -> "Нейтральная зона баланса (40–60)"
        }

        val trendRu = when {
            lastClose > ema20 && ema20 > ema50 && change30Pct > 0.25 ->
                "Уверенный восходящий (цена выше EMA20 и EMA50)"
            lastClose < ema20 && ema20 < ema50 && change30Pct < -0.25 ->
                "Уверенный нисходящий (цена ниже EMA20 и EMA50)"
            lastClose > ema20 && lastClose < ema50 ->
                "Попытка разворота вверх (пробили EMA20, но ниже EMA50)"
            lastClose < ema20 && lastClose > ema50 ->
                "Локальная коррекция вниз (ушли под EMA20, но выше EMA50)"
            abs(change30Pct) <= 0.25 ->
                "Боковик / накопление в узком коридоре"
            change30Pct > 0 ->
                "Умеренный уклон вверх"
            else ->
                "Умеренный уклон вниз"
        }

        val volWindow = last30.takeLast(20)
        val avgVol20 = volWindow.map { it.volumeBtc }.average().coerceAtLeast(0.01)
        val latestVol = last30.last().volumeBtc
        val recentMaxVol = last30.takeLast(3).maxOf { it.volumeBtc }
        val maxRatio = recentMaxVol / avgVol20

        val volumeSpikeRu = when {
            maxRatio >= 2.2 ->
                "СИЛЬНЫЙ ВСПЛЕСК ОБЪЕМА (в ${String.format(Locale.US, "%.1f", maxRatio)}x выше среднего за последние 3 свечи)"
            maxRatio >= 1.5 ->
                "Повышенный объем (в ${String.format(Locale.US, "%.1f", maxRatio)}x выше нормы)"
            else ->
                "Объемы спокойные, без аномальных всплесков"
        }

        return TimeframeTechnicalSummary(
            label = label,
            candleCount = last30.size,
            periodHigh = high30,
            periodLow = low30,
            change30CandlesPercent = change30Pct,
            trendRu = trendRu,
            rsi14 = rsi14,
            rsiVerdictRu = rsiVerdict,
            ema20 = ema20,
            ema50 = ema50,
            latestVolumeBtc = latestVol,
            avgVolume20Btc = avgVol20,
            maxRecentVolumeRatio = maxRatio,
            volumeSpikeRu = volumeSpikeRu
        )
    }

    private fun computeEma(values: List<Double>, period: Int): Double {
        if (values.isEmpty()) return 0.0
        val k = 2.0 / (period + 1.0)
        var ema = values.first()
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
        }
        return ema
    }

    private fun computeRsi14(closes: List<Double>, period: Int = 14): Double {
        if (closes.size <= period) return 50.0
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) avgGain += diff else avgLoss -= diff
        }
        avgGain /= period
        avgLoss /= period

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
        }

        if (avgLoss <= 1e-9) return 100.0
        val rs = avgGain / avgLoss
        return (100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0)
    }
}

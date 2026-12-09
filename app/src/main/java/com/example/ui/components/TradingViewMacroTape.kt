package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalGridLine
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.TerminalFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private data class MacroTickerItem(
    val symbolKey: String,
    val displayTitle: String,
    val priceText: String,
    val change24hPct: Double
)

private val macroHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
}

private val WATCHED_SYMBOLS = listOf(
    "BTCUSDT" to "BTC/USDT",
    "ETHUSDT" to "ETH/USDT",
    "SOLUSDT" to "SOL/USDT",
    "PAXGUSDT" to "ЗОЛОТО (PAXG)",
    "XRPUSDT" to "XRP/USDT",
    "TONUSDT" to "TON/USDT"
)

/**
 * 100% Native Jetpack Compose live market ticker tape.
 * Replaces the WebView iframe so it NEVER turns into an empty grey bar when returning
 * from Chrome/browser on Xiaomi MIUI/HyperOS or when rotating the screen.
 */
@Composable
fun TradingViewMacroTape(
    liveBtcPrice: Double = 0.0,
    liveBtcPct: Double? = null,
    modifier: Modifier = Modifier
) {
    var tickers by remember {
        mutableStateOf(
            listOf(
                MacroTickerItem("BTCUSDT", "BTC/USDT", "—", 0.0),
                MacroTickerItem("ETHUSDT", "ETH/USDT", "—", 0.0),
                MacroTickerItem("SOLUSDT", "SOL/USDT", "—", 0.0),
                MacroTickerItem("PAXGUSDT", "ЗОЛОТО (PAXG)", "—", 0.0),
                MacroTickerItem("XRPUSDT", "XRP/USDT", "—", 0.0),
                MacroTickerItem("TONUSDT", "TON/USDT", "—", 0.0)
            )
        )
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            val fetched = withContext(Dispatchers.IO) {
                fetchBybitMacroTickers()
            }
            if (fetched.isNotEmpty()) {
                tickers = fetched
            }
            delay(12_000L)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(TerminalBg)
            .border(width = 0.5.dp, color = TerminalBorder)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .testTag("macro_ticker_tape"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        tickers.forEachIndexed { index, item ->
            val isBtc = item.symbolKey == "BTCUSDT"
            val effectivePriceText = if (isBtc && liveBtcPrice > 0.0) {
                TerminalFormatters.formatPriceCompact(liveBtcPrice)
            } else {
                item.priceText
            }
            val effectivePct = if (isBtc && liveBtcPct != null) {
                liveBtcPct
            } else {
                item.change24hPct
            }
            val pctColor = when {
                effectivePct > 0.0 -> BullEmerald
                effectivePct < 0.0 -> BearCoral
                else -> TextSecondary
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isBtc) BybitAmber else TextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = effectivePriceText,
                    style = MonoSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = TerminalFormatters.formatPercentSigned(effectivePct),
                    style = MonoSmall,
                    fontWeight = FontWeight.Bold,
                    color = pctColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            if (index < tickers.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(TerminalGridLine)
                )
            }
        }
    }
}

private fun fetchBybitMacroTickers(): List<MacroTickerItem> {
    return runCatching {
        val request = Request.Builder()
            .url("https://api.bybit.com/v5/market/tickers?category=linear")
            .build()
        macroHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val body = resp.body?.string() ?: return@use emptyList()
            val list = JSONObject(body)
                .optJSONObject("result")
                ?.optJSONArray("list")
                ?: return@use emptyList()

            val bySymbol = HashMap<String, Pair<Double, Double>>(16)
            val wantedKeys = WATCHED_SYMBOLS.map { it.first }.toSet()

            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                val sym = obj.optString("symbol")
                if (sym in wantedKeys) {
                    val price = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                    val pct = (obj.optString("price24hPcnt").toDoubleOrNull() ?: 0.0) * 100.0
                    bySymbol[sym] = price to pct
                }
            }

            WATCHED_SYMBOLS.mapNotNull { (sym, title) ->
                val (price, pct) = bySymbol[sym] ?: return@mapNotNull null
                val formattedPrice = when {
                    price >= 1000.0 -> String.format(Locale.US, "$%,.1f", price)
                    price >= 10.0 -> String.format(Locale.US, "$%.2f", price)
                    else -> String.format(Locale.US, "$%.4f", price)
                }
                MacroTickerItem(
                    symbolKey = sym,
                    displayTitle = title,
                    priceText = formattedPrice,
                    change24hPct = pct
                )
            }
        }
    }.getOrDefault(emptyList())
}

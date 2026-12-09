package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.Candle
import com.example.model.ChartDisplayMode
import com.example.model.ChartInterval
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.BybitAmberContainer
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalGridLine
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.util.TerminalFormatters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class ChartToolMode {
    CROSSHAIR,
    LEVEL_LINE,
    RULER
}

private data class RulerAnchor(
    val epochSeconds: Long,
    val price: Double
)

private data class CrosshairPoint(
    val visibleIndex: Int,
    val magneticPrice: Double
)

private data class ChartPriceScale(
    val yMin: Double,
    val yMax: Double,
    val topPadding: Float,
    val priceAreaHeight: Float,
    val plotWidth: Float
) {
    val span: Double get() = (yMax - yMin).coerceAtLeast(0.01)

    fun priceToY(price: Double): Float {
        val norm = ((price - yMin) / span).toFloat().coerceIn(0f, 1f)
        return topPadding + (1f - norm) * priceAreaHeight
    }

    fun yToPrice(y: Float): Double {
        val norm = (1f - ((y - topPadding) / priceAreaHeight.coerceAtLeast(1f))).coerceIn(0f, 1f)
        return yMin + norm * span
    }
}

@Composable
fun LiveCandlestickChartCard(
    candles: List<Candle>,
    lastPrice: Double,
    selectedInterval: ChartInterval,
    isLoadingKlines: Boolean,
    onSelectInterval: (ChartInterval) -> Unit,
    chartHeight: Dp = 360.dp,
    modifier: Modifier = Modifier
) {
    var displayMode by remember { mutableStateOf(ChartDisplayMode.CANDLES) }
    var activeTool by remember { mutableStateOf(ChartToolMode.CROSSHAIR) }
    var visibleCandleCount by remember { mutableIntStateOf(60) }
    var panOffsetFromRight by remember { mutableFloatStateOf(0f) }
    var crosshair by remember { mutableStateOf<CrosshairPoint?>(null) }

    // User-placed yellow horizontal support/resistance lines
    val levelLines = remember { mutableStateListOf<Double>() }
    // Ruler % measurement points
    var rulerStart by remember { mutableStateOf<RulerAnchor?>(null) }
    var rulerEnd by remember { mutableStateOf<RulerAnchor?>(null) }

    // Reset pan & crosshair when changing timeframe
    LaunchedEffect(selectedInterval) {
        panOffsetFromRight = 0f
        crosshair = null
        rulerStart = null
        rulerEnd = null
        visibleCandleCount = if (selectedInterval.isStandardKline) 72 else 54
    }

    val maxPan = (candles.size - visibleCandleCount).coerceAtLeast(0).toFloat()
    val clampedPan = panOffsetFromRight.coerceIn(0f, maxPan)
    val endIndex = (candles.size - clampedPan.roundToInt()).coerceIn(0, candles.size)
    val startIndex = (endIndex - visibleCandleCount).coerceAtLeast(0)

    val visibleCandles = remember(candles, startIndex, endIndex) {
        if (startIndex < endIndex) candles.subList(startIndex, endIndex) else emptyList()
    }

    val inspectedCandle = remember(visibleCandles, crosshair) {
        val idx = crosshair?.visibleIndex
        if (idx != null && idx in visibleCandles.indices) visibleCandles[idx] else null
    }

    val secondIntervals = remember { ChartInterval.entries.filter { !it.isStandardKline } }
    val standardIntervals = remember { ChartInterval.entries.filter { it.isStandardKline } }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            // 1. Timeframe Bar: Seconds (1с 5с 10с 30с) | Standard (1м 5м 15м 1ч 4ч 1д 1н)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("chart_timeframe_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                secondIntervals.forEach { interval ->
                    TimeframeChip(
                        label = stringResource(interval.labelRes),
                        selected = interval == selectedInterval,
                        onClick = { onSelectInterval(interval) },
                        testTag = "interval_chip_${interval.seconds}s"
                    )
                }

                // Subtle vertical divider between live-second & REST-standard timeframes
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .width(1.dp)
                        .height(18.dp)
                        .background(TerminalBorder)
                )

                standardIntervals.forEach { interval ->
                    TimeframeChip(
                        label = stringResource(interval.labelRes),
                        selected = interval == selectedInterval,
                        onClick = { onSelectInterval(interval) },
                        testTag = "interval_chip_${interval.bybitKlineParam}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. TradingView Tools Row: Candles/Line + Level Line + Clear Levels + Ruler % + Zoom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("chart_tools_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Chart type segmented toggle (Свечи / Линия)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TerminalBg)
                        .border(0.5.dp, TerminalBorder, RoundedCornerShape(4.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ToolToggleChip(
                        label = stringResource(R.string.chart_mode_candles),
                        icon = Icons.Rounded.CandlestickChart,
                        selected = displayMode == ChartDisplayMode.CANDLES,
                        onClick = { displayMode = ChartDisplayMode.CANDLES },
                        testTag = "chart_mode_candles_btn"
                    )
                    ToolToggleChip(
                        label = stringResource(R.string.chart_mode_line),
                        icon = Icons.Rounded.ShowChart,
                        selected = displayMode == ChartDisplayMode.LINE,
                        onClick = { displayMode = ChartDisplayMode.LINE },
                        testTag = "chart_mode_line_btn"
                    )
                }

                // Level Line tool
                ToolToggleChip(
                    label = stringResource(R.string.chart_tool_level),
                    icon = Icons.Rounded.HorizontalRule,
                    selected = activeTool == ChartToolMode.LEVEL_LINE,
                    onClick = {
                        activeTool = if (activeTool == ChartToolMode.LEVEL_LINE) {
                            ChartToolMode.CROSSHAIR
                        } else {
                            ChartToolMode.LEVEL_LINE
                        }
                    },
                    testTag = "chart_tool_level_btn"
                )

                // Clear Levels button (visible whenever >= 1 level line exists)
                if (levelLines.isNotEmpty()) {
                    ToolToggleChip(
                        label = "${stringResource(R.string.chart_tool_clear_levels)} (${levelLines.size})",
                        icon = Icons.Rounded.Close,
                        selected = false,
                        accentOverride = BearCoral,
                        onClick = { levelLines.clear() },
                        testTag = "chart_tool_clear_levels_btn"
                    )
                }

                // Ruler % tool
                ToolToggleChip(
                    label = stringResource(R.string.chart_tool_ruler),
                    icon = Icons.Rounded.Straighten,
                    selected = activeTool == ChartToolMode.RULER,
                    onClick = {
                        if (activeTool == ChartToolMode.RULER) {
                            activeTool = ChartToolMode.CROSSHAIR
                            rulerStart = null
                            rulerEnd = null
                        } else {
                            activeTool = ChartToolMode.RULER
                            rulerStart = null
                            rulerEnd = null
                        }
                    },
                    testTag = "chart_tool_ruler_btn"
                )

                // Zoom out / in / Auto-reset
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TerminalBg)
                        .border(0.5.dp, TerminalBorder, RoundedCornerShape(4.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clickable {
                                visibleCandleCount = (visibleCandleCount + 16).coerceAtMost(220)
                            }
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                            .testTag("chart_zoom_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_zoom_out),
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clickable {
                                visibleCandleCount = (visibleCandleCount - 16).coerceAtLeast(16)
                            }
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                            .testTag("chart_zoom_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_zoom_in),
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (clampedPan > 0.5f) {
                        Box(
                            modifier = Modifier
                                .background(BybitAmberContainer)
                                .clickable {
                                    panOffsetFromRight = 0f
                                    crosshair = null
                                }
                                .padding(horizontal = 7.dp, vertical = 5.dp)
                                .testTag("chart_zoom_reset_button")
                        ) {
                            Text(
                                text = stringResource(R.string.chart_zoom_reset),
                                style = MaterialTheme.typography.labelSmall,
                                color = BybitAmber
                            )
                        }
                    }
                }
            }

            // Active tool hint or liquidation markers legend
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (activeTool) {
                    ChartToolMode.LEVEL_LINE -> {
                        Text(
                            text = stringResource(R.string.chart_level_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = BybitAmber
                        )
                    }
                    ChartToolMode.RULER -> {
                        Text(
                            text = if (rulerStart == null || rulerEnd != null) {
                                stringResource(R.string.chart_ruler_hint_1)
                            } else {
                                stringResource(R.string.chart_ruler_hint_2)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = BybitAmber
                        )
                    }
                    ChartToolMode.CROSSHAIR -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MarkerLegendItem(
                                color = BearCoral,
                                label = stringResource(R.string.chart_marker_long_liq)
                            )
                            MarkerLegendItem(
                                color = BullEmerald,
                                label = stringResource(R.string.chart_marker_short_liq)
                            )
                        }
                    }
                }

                if (isLoadingKlines) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CircularProgressIndicator(
                            color = BybitAmber,
                            strokeWidth = 1.5.dp,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "300 свечей…",
                            style = MaterialTheme.typography.labelSmall,
                            color = BybitAmber
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            // 3. Interactive TradingView Canvas Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .clip(RoundedCornerShape(4.dp))
                    .background(TerminalBg)
                    .border(0.5.dp, TerminalGridLine, RoundedCornerShape(4.dp))
                    .testTag("live_candlestick_chart")
            ) {
                if (visibleCandles.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = BybitAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.chart_waiting_data),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    TradingViewCanvas(
                        candles = visibleCandles,
                        lastPrice = lastPrice,
                        intervalSeconds = selectedInterval.seconds,
                        displayMode = displayMode,
                        activeTool = activeTool,
                        crosshair = crosshair,
                        levelLines = levelLines,
                        rulerStart = rulerStart,
                        rulerEnd = rulerEnd,
                        onCrosshairChange = { crosshair = it },
                        onPlaceLevelLine = { price -> levelLines.add(price) },
                        onRulerTap = { anchor ->
                            if (rulerStart == null || rulerEnd != null) {
                                rulerStart = anchor
                                rulerEnd = null
                            } else {
                                rulerEnd = anchor
                            }
                        },
                        onZoomFactor = { zoomMultiplier ->
                            val next = (visibleCandleCount / zoomMultiplier).roundToInt()
                                .coerceIn(16, 220)
                            visibleCandleCount = next
                        },
                        onPanCandles = { deltaCandles ->
                            val maxP = (candles.size - visibleCandleCount).coerceAtLeast(0).toFloat()
                            panOffsetFromRight = (panOffsetFromRight + deltaCandles).coerceIn(0f, maxP)
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Floating OHLC + Liquidation HUD on crosshair inspection
                    inspectedCandle?.let { candle ->
                        CandleInspectorHud(
                            candle = candle,
                            intervalSeconds = selectedInterval.seconds,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        )
                    }

                    // Floating Ruler % Result Card (with USD, %, and 20x/50x/100x P&L!)
                    val r1 = rulerStart
                    val r2 = rulerEnd
                    if (r1 != null && r2 != null) {
                        RulerSummaryOverlay(
                            start = r1,
                            end = r2,
                            onDismiss = {
                                rulerStart = null
                                rulerEnd = null
                            },
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 6.dp, bottom = 26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeframeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) BybitAmberContainer else TerminalBg)
            .border(
                width = if (selected) 1.2.dp else 0.7.dp,
                color = if (selected) BybitAmber else TerminalBorder,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) BybitAmber else TextSecondary
        )
    }
}

@Composable
private fun ToolToggleChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    accentOverride: Color? = null
) {
    val activeColor = accentOverride ?: BybitAmber
    val bg = when {
        selected -> BybitAmberContainer
        accentOverride != null -> BearCoralContainer
        else -> TerminalSurfaceElevated
    }
    val borderColor = when {
        selected -> activeColor
        accentOverride != null -> activeColor.copy(alpha = 0.55f)
        else -> TerminalBorder
    }

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.8.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected || accentOverride != null) activeColor else TextSecondary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected || accentOverride != null) activeColor else TextSecondary
        )
    }
}

@Composable
private fun MarkerLegendItem(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
        )
    }
}

@Composable
private fun CandleInspectorHud(
    candle: Candle,
    intervalSeconds: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = TerminalSurface.copy(alpha = 0.94f),
        border = BorderStroke(0.5.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = TerminalFormatters.formatChartAxisTime(candle.epochSeconds, intervalSeconds),
                    style = MonoSmall,
                    color = BybitAmber
                )
                Text(
                    text = "O ${TerminalFormatters.formatPriceCompact(candle.open)}",
                    style = MonoSmall,
                    color = TextSecondary
                )
                Text(
                    text = "H ${TerminalFormatters.formatPriceCompact(candle.high)}",
                    style = MonoSmall,
                    color = BullEmerald
                )
                Text(
                    text = "L ${TerminalFormatters.formatPriceCompact(candle.low)}",
                    style = MonoSmall,
                    color = BearCoral
                )
                Text(
                    text = "C ${TerminalFormatters.formatPriceCompact(candle.close)}",
                    style = MonoSmall,
                    color = TextPrimary
                )
            }
            if (candle.longLiqUsd > 0 || candle.shortLiqUsd > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (candle.longLiqUsd > 0) {
                        Text(
                            text = "Смыв вверх: ${TerminalFormatters.formatUsdCompact(candle.longLiqUsd)}",
                            style = MonoSmall,
                            color = BearCoral
                        )
                    }
                    if (candle.shortLiqUsd > 0) {
                        Text(
                            text = "Смыв вниз: ${TerminalFormatters.formatUsdCompact(candle.shortLiqUsd)}",
                            style = MonoSmall,
                            color = BullEmerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RulerSummaryOverlay(
    start: RulerAnchor,
    end: RulerAnchor,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val diffUsd = end.price - start.price
    val pct = if (start.price > 0.0) (diffUsd / start.price) * 100.0 else 0.0
    val isUp = diffUsd >= 0.0
    val accent = if (isUp) BullEmerald else BearCoral
    val bg = if (isUp) BullEmeraldContainer else BearCoralContainer
    val sign = if (isUp) "+" else "-"

    Surface(
        modifier = modifier.testTag("chart_ruler_result_card"),
        shape = RoundedCornerShape(5.dp),
        color = bg.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, accent)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${sign}$${String.format(Locale.US, "%.1f", abs(diffUsd))} (${TerminalFormatters.formatPercentSigned(pct)})",
                    style = MonoSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onDismiss)
                )
            }
            Text(
                text = String.format(
                    Locale.US,
                    "20x: %s%.1f%% · 50x: %s%.1f%% · 100x: %s%.1f%%",
                    sign, abs(pct * 20.0),
                    sign, abs(pct * 50.0),
                    sign, abs(pct * 100.0)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun TradingViewCanvas(
    candles: List<Candle>,
    lastPrice: Double,
    intervalSeconds: Int,
    displayMode: ChartDisplayMode,
    activeTool: ChartToolMode,
    crosshair: CrosshairPoint?,
    levelLines: List<Double>,
    rulerStart: RulerAnchor?,
    rulerEnd: RulerAnchor?,
    onCrosshairChange: (CrosshairPoint?) -> Unit,
    onPlaceLevelLine: (Double) -> Unit,
    onRulerTap: (RulerAnchor) -> Unit,
    onZoomFactor: (Float) -> Unit,
    onPanCandles: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisTextPx = with(density) { 9.5.sp.toPx() }
    val pillTextPx = with(density) { 10.sp.toPx() }

    val axisTextPaint = remember(axisTextPx) {
        Paint().apply {
            isAntiAlias = true
            color = TextTertiary.toArgb()
            textSize = axisTextPx
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.RIGHT
        }
    }
    val timeTextPaint = remember(axisTextPx) {
        Paint().apply {
            isAntiAlias = true
            color = TextTertiary.toArgb()
            textSize = axisTextPx
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }
    val pricePillPaint = remember(pillTextPx) {
        Paint().apply {
            isAntiAlias = true
            color = TerminalBg.toArgb()
            textSize = pillTextPx
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val crosshairTimePaint = remember(pillTextPx) {
        Paint().apply {
            isAntiAlias = true
            color = TerminalBg.toArgb()
            textSize = axisTextPx
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }
    val levelDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 4f), 0f) }

    // Keep latest scale computed during draw so pointer gestures map Y -> Price accurately
    val scaleRef = remember { mutableStateOf<ChartPriceScale?>(null) }

    fun magneticSnap(pos: Offset, scale: ChartPriceScale): CrosshairPoint? {
        if (candles.isEmpty() || pos.x > scale.plotWidth) return null
        val idx = ((pos.x / scale.plotWidth) * candles.size).toInt().coerceIn(0, candles.lastIndex)
        val c = candles[idx]
        val rawPrice = scale.yToPrice(pos.y)
        // Magnetic snap to closest OHLC price of that candle
        val candidates = listOf(c.open, c.high, c.low, c.close)
        val snapped = candidates.minByOrNull { abs(it - rawPrice) } ?: c.close
        return CrosshairPoint(visibleIndex = idx, magneticPrice = snapped)
    }

    Canvas(
        modifier = modifier
            // Mouse wheel zoom + hover magnetic crosshair (for desktop / ChromeOS / mouse users)
            .pointerInput(candles, activeTool) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Scroll -> {
                                val scrollDeltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (scrollDeltaY != 0f) {
                                    // Scroll up (negative delta) zooms IN (> 1f); scroll down zooms OUT (< 1f)
                                    val factor = if (scrollDeltaY < 0f) 1.18f else 0.85f
                                    onZoomFactor(factor)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                            PointerEventType.Move -> {
                                if (activeTool == ChartToolMode.CROSSHAIR) {
                                    val scale = scaleRef.value
                                    val pos = event.changes.firstOrNull()?.position
                                    if (scale != null && pos != null) {
                                        onCrosshairChange(magneticSnap(pos, scale))
                                    }
                                }
                            }
                            PointerEventType.Exit -> {
                                if (activeTool == ChartToolMode.CROSSHAIR) {
                                    onCrosshairChange(null)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            // Pinch-to-zoom & smooth horizontal pan across all 300 candles
            .pointerInput(candles.size) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f && abs(zoom - 1f) > 0.01f) {
                        onZoomFactor(zoom)
                    }
                    if (abs(pan.x) > 0.5f && candles.isNotEmpty()) {
                        val plotW = (size.width - 66.dp.toPx()).coerceAtLeast(1f)
                        val candlesPerPx = candles.size.toFloat() / plotW
                        // Drag right -> move back in history (increase panOffsetFromRight)
                        onPanCandles(pan.x * candlesPerPx)
                    }
                }
            }
            // Tap handler: Crosshair magnetic snap / Place Yellow Level Line / Ruler Point 1 & 2
            .pointerInput(candles, activeTool) {
                detectTapGestures(
                    onTap = { offset ->
                        val scale = scaleRef.value ?: return@detectTapGestures
                        if (candles.isEmpty() || offset.x > scale.plotWidth) {
                            onCrosshairChange(null)
                            return@detectTapGestures
                        }
                        when (activeTool) {
                            ChartToolMode.CROSSHAIR -> {
                                val snapped = magneticSnap(offset, scale)
                                if (crosshair?.visibleIndex == snapped?.visibleIndex) {
                                    onCrosshairChange(null)
                                } else {
                                    onCrosshairChange(snapped)
                                }
                            }
                            ChartToolMode.LEVEL_LINE -> {
                                val tappedPrice = scale.yToPrice(offset.y)
                                onPlaceLevelLine(tappedPrice)
                            }
                            ChartToolMode.RULER -> {
                                val snapped = magneticSnap(offset, scale) ?: return@detectTapGestures
                                val idx = snapped.visibleIndex
                                onRulerTap(
                                    RulerAnchor(
                                        epochSeconds = candles[idx].epochSeconds,
                                        price = snapped.magneticPrice
                                    )
                                )
                            }
                        }
                    }
                )
            }
    ) {
        val rightAxisWidth = 66.dp.toPx()
        val bottomAxisHeight = 20.dp.toPx()
        val topPadding = 14.dp.toPx()
        val plotWidth = (size.width - rightAxisWidth).coerceAtLeast(1f)
        val plotHeight = (size.height - bottomAxisHeight - topPadding).coerceAtLeast(1f)
        val priceAreaHeight = plotHeight * 0.82f
        val volumeTop = topPadding + priceAreaHeight
        val volumeAreaHeight = plotHeight * 0.18f

        var minPrice = Double.MAX_VALUE
        var maxPrice = Double.MIN_VALUE
        var maxVol = 0.0001
        for (c in candles) {
            if (c.low < minPrice) minPrice = c.low
            if (c.high > maxPrice) maxPrice = c.high
            if (c.volumeBtc > maxVol) maxVol = c.volumeBtc
        }
        if (lastPrice > 0.0) {
            minPrice = min(minPrice, lastPrice)
            maxPrice = max(maxPrice, lastPrice)
        }
        val rawRange = (maxPrice - minPrice).coerceAtLeast(max(lastPrice * 0.00015, 2.0))
        val pad = rawRange * 0.12
        val scale = ChartPriceScale(
            yMin = minPrice - pad,
            yMax = maxPrice + pad,
            topPadding = topPadding,
            priceAreaHeight = priceAreaHeight,
            plotWidth = plotWidth
        )
        scaleRef.value = scale

        // 1. Gridlines & Right Price Axis
        val gridSteps = 4
        for (i in 0..gridSteps) {
            val frac = i.toFloat() / gridSteps
            val y = topPadding + frac * priceAreaHeight
            drawLine(
                color = TerminalGridLine,
                start = Offset(0f, y),
                end = Offset(plotWidth, y),
                strokeWidth = 1f
            )
            val priceAtLine = scale.yMax - frac * scale.span
            drawContext.canvas.nativeCanvas.drawText(
                TerminalFormatters.formatPriceCompact(priceAtLine),
                size.width - 5.dp.toPx(),
                y + axisTextPx * 0.35f,
                axisTextPaint
            )
        }

        drawLine(
            color = TerminalBorder,
            start = Offset(plotWidth, 0f),
            end = Offset(plotWidth, size.height - bottomAxisHeight),
            strokeWidth = 1f
        )

        val slotWidth = plotWidth / max(candles.size, 1)
        val candleWidth = (slotWidth * 0.70f).coerceIn(1.8.dp.toPx(), 14.dp.toPx())
        val wickWidth = 1.3.dp.toPx()

        // 2. Time X-axis labels
        val labelCount = min(4, candles.size)
        if (labelCount >= 2) {
            for (k in 0 until labelCount) {
                val idx = ((k.toFloat() / (labelCount - 1)) * (candles.size - 1)).roundToInt()
                val cx = (idx + 0.5f) * slotWidth
                drawLine(
                    color = TerminalGridLine.copy(alpha = 0.65f),
                    start = Offset(cx, topPadding),
                    end = Offset(cx, size.height - bottomAxisHeight),
                    strokeWidth = 1f
                )
                drawContext.canvas.nativeCanvas.drawText(
                    TerminalFormatters.formatChartAxisTime(candles[idx].epochSeconds, intervalSeconds),
                    cx.coerceIn(28.dp.toPx(), plotWidth - 28.dp.toPx()),
                    size.height - 5.dp.toPx(),
                    timeTextPaint
                )
            }
        }

        // 3. Volume bars + Candles OR Smooth Line Chart
        if (displayMode == ChartDisplayMode.CANDLES) {
            candles.forEachIndexed { index, candle ->
                val centerX = (index + 0.5f) * slotWidth
                val color = if (candle.isBullish) BullEmerald else BearCoral

                val volHeight = ((candle.volumeBtc / maxVol).toFloat() * volumeAreaHeight)
                    .coerceAtLeast(1.2f)
                drawRect(
                    color = color.copy(alpha = 0.22f),
                    topLeft = Offset(centerX - candleWidth / 2f, volumeTop + volumeAreaHeight - volHeight),
                    size = Size(candleWidth, volHeight)
                )

                val highY = scale.priceToY(candle.high)
                val lowY = scale.priceToY(candle.low)
                drawLine(
                    color = color,
                    start = Offset(centerX, highY),
                    end = Offset(centerX, lowY),
                    strokeWidth = wickWidth
                )

                val openY = scale.priceToY(candle.open)
                val closeY = scale.priceToY(candle.close)
                val bodyTop = min(openY, closeY)
                val bodyHeight = max(abs(closeY - openY), 1.6.dp.toPx())
                drawRect(
                    color = color,
                    topLeft = Offset(centerX - candleWidth / 2f, bodyTop),
                    size = Size(candleWidth, bodyHeight)
                )

                if (candle.hasLongLiquidationMarker) {
                    drawLiquidationMarker(
                        centerX = centerX,
                        anchorY = (highY - 7.dp.toPx()).coerceAtLeast(topPadding + 4.dp.toPx()),
                        pointDown = true,
                        color = BearCoral
                    )
                }
                if (candle.hasShortLiquidationMarker) {
                    drawLiquidationMarker(
                        centerX = centerX,
                        anchorY = (lowY + 7.dp.toPx()).coerceAtMost(volumeTop - 4.dp.toPx()),
                        pointDown = false,
                        color = BullEmerald
                    )
                }
            }
        } else {
            // Smooth TradingView Line Mode with subtle gradient fill
            val lineColor = if (candles.last().close >= candles.first().open) BullEmerald else BearCoral
            val linePath = Path()
            val fillPath = Path()
            candles.forEachIndexed { index, candle ->
                val x = (index + 0.5f) * slotWidth
                val y = scale.priceToY(candle.close)
                if (index == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, volumeTop)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (index == candles.lastIndex) {
                    fillPath.lineTo(x, volumeTop)
                    fillPath.close()
                }
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                    startY = topPadding,
                    endY = volumeTop
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            val lastX = (candles.lastIndex + 0.5f) * slotWidth
            val lastY = scale.priceToY(candles.last().close)
            drawCircle(color = lineColor.copy(alpha = 0.3f), radius = 6.dp.toPx(), center = Offset(lastX, lastY))
            drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(lastX, lastY))
        }

        // 4. User-placed Yellow Horizontal Support/Resistance Level Lines
        levelLines.forEach { levelPrice ->
            if (levelPrice in scale.yMin..scale.yMax) {
                val y = scale.priceToY(levelPrice)
                drawLine(
                    color = BybitAmber,
                    start = Offset(0f, y),
                    end = Offset(plotWidth, y),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = levelDashEffect
                )
                drawPriceAxisTag(
                    plotWidth = plotWidth,
                    rightAxisWidth = rightAxisWidth,
                    centerY = y,
                    maxBottom = size.height - bottomAxisHeight,
                    bgColor = BybitAmber,
                    text = TerminalFormatters.formatPriceCompact(levelPrice),
                    paint = pricePillPaint
                )
            }
        }

        // 5. Ruler % Measurement Box & Anchors
        if (rulerStart != null) {
            val idx1 = findClosestVisibleIndex(candles, rulerStart.epochSeconds)
            val x1 = (idx1 + 0.5f) * slotWidth
            val y1 = scale.priceToY(rulerStart.price)

            drawCircle(color = BybitAmber, radius = 4.5.dp.toPx(), center = Offset(x1, y1))

            if (rulerEnd != null) {
                val idx2 = findClosestVisibleIndex(candles, rulerEnd.epochSeconds)
                val x2 = (idx2 + 0.5f) * slotWidth
                val y2 = scale.priceToY(rulerEnd.price)
                val isUp = rulerEnd.price >= rulerStart.price
                val rColor = if (isUp) BullEmerald else BearCoral

                val left = min(x1, x2)
                val top = min(y1, y2)
                val rectW = max(abs(x2 - x1), 2.dp.toPx())
                val rectH = max(abs(y2 - y1), 2.dp.toPx())

                drawRect(
                    color = rColor.copy(alpha = 0.16f),
                    topLeft = Offset(left, top),
                    size = Size(rectW, rectH)
                )
                drawRect(
                    color = rColor.copy(alpha = 0.85f),
                    topLeft = Offset(left, top),
                    size = Size(rectW, rectH),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawLine(
                    color = rColor,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawCircle(color = rColor, radius = 4.5.dp.toPx(), center = Offset(x2, y2))
            }
        }

        // 6. Live Price Dashed Line + Right Axis Pill
        if (lastPrice > 0.0) {
            val lastCandle = candles.lastOrNull()
            val liveColor = if (lastCandle == null || lastCandle.isBullish) BullEmerald else BearCoral
            val liveY = scale.priceToY(lastPrice)
            drawLine(
                color = liveColor.copy(alpha = 0.8f),
                start = Offset(0f, liveY),
                end = Offset(plotWidth, liveY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawPriceAxisTag(
                plotWidth = plotWidth,
                rightAxisWidth = rightAxisWidth,
                centerY = liveY,
                maxBottom = size.height - bottomAxisHeight,
                bgColor = liveColor,
                text = TerminalFormatters.formatPriceCompact(lastPrice),
                paint = pricePillPaint
            )
        }

        // 7. Magnetic Crosshair (price pill + time pill + snapping dot)
        if (crosshair != null && crosshair.visibleIndex in candles.indices) {
            val c = candles[crosshair.visibleIndex]
            val cx = (crosshair.visibleIndex + 0.5f) * slotWidth
            val cy = scale.priceToY(crosshair.magneticPrice)

            drawLine(
                color = TextSecondary.copy(alpha = 0.7f),
                start = Offset(cx, topPadding),
                end = Offset(cx, size.height - bottomAxisHeight),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawLine(
                color = TextSecondary.copy(alpha = 0.7f),
                start = Offset(0f, cy),
                end = Offset(plotWidth, cy),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawCircle(color = BybitAmber, radius = 3.5.dp.toPx(), center = Offset(cx, cy))

            // Crosshair Y-axis price pill
            drawPriceAxisTag(
                plotWidth = plotWidth,
                rightAxisWidth = rightAxisWidth,
                centerY = cy,
                maxBottom = size.height - bottomAxisHeight,
                bgColor = BybitAmber,
                text = TerminalFormatters.formatPriceCompact(crosshair.magneticPrice),
                paint = pricePillPaint
            )

            // Crosshair X-axis time pill
            val timeLabel = TerminalFormatters.formatChartAxisTime(c.epochSeconds, intervalSeconds)
            val pillW = 54.dp.toPx()
            val pillH = 16.dp.toPx()
            val pillLeft = (cx - pillW / 2f).coerceIn(2.dp.toPx(), plotWidth - pillW - 2.dp.toPx())
            val pillTop = size.height - bottomAxisHeight + 2.dp.toPx()
            drawRoundRect(
                color = BybitAmber,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            drawContext.canvas.nativeCanvas.drawText(
                timeLabel,
                pillLeft + pillW / 2f,
                pillTop + pillH * 0.75f,
                crosshairTimePaint
            )
        }
    }
}

private fun findClosestVisibleIndex(candles: List<Candle>, epochSec: Long): Int {
    if (candles.isEmpty()) return 0
    var bestIdx = 0
    var bestDiff = Long.MAX_VALUE
    for (i in candles.indices) {
        val diff = abs(candles[i].epochSeconds - epochSec)
        if (diff < bestDiff) {
            bestDiff = diff
            bestIdx = i
        }
    }
    return bestIdx
}

private fun DrawScope.drawPriceAxisTag(
    plotWidth: Float,
    rightAxisWidth: Float,
    centerY: Float,
    maxBottom: Float,
    bgColor: Color,
    text: String,
    paint: Paint
) {
    val pillHeight = 17.dp.toPx()
    val pillTop = (centerY - pillHeight / 2f).coerceIn(2.dp.toPx(), maxBottom - pillHeight)
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(plotWidth + 2.dp.toPx(), pillTop),
        size = Size(rightAxisWidth - 4.dp.toPx(), pillHeight),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )
    drawContext.canvas.nativeCanvas.drawText(
        text,
        plotWidth + rightAxisWidth / 2f,
        pillTop + pillHeight * 0.72f,
        paint
    )
}

private fun DrawScope.drawLiquidationMarker(
    centerX: Float,
    anchorY: Float,
    pointDown: Boolean,
    color: Color
) {
    val r = 4.dp.toPx()
    drawCircle(
        color = color.copy(alpha = 0.25f),
        radius = r * 1.55f,
        center = Offset(centerX, anchorY)
    )
    val path = Path().apply {
        if (pointDown) {
            moveTo(centerX, anchorY + r)
            lineTo(centerX - r, anchorY - r * 0.7f)
            lineTo(centerX + r, anchorY - r * 0.7f)
            close()
        } else {
            moveTo(centerX, anchorY - r)
            lineTo(centerX - r, anchorY + r * 0.7f)
            lineTo(centerX + r, anchorY + r * 0.7f)
            close()
        }
    }
    drawPath(path = path, color = color)
}

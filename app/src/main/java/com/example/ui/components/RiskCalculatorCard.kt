package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RiskCalculationResult
import com.example.model.RiskCalculatorUiState
import com.example.model.TradeDirection
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.BybitAmberContainer
import com.example.ui.theme.MonoMetric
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

private val SMALL_DEPOSIT_PRESETS = listOf("10", "25", "50", "100", "250", "500")
private val TARGET_MOVE_PRESETS = listOf(0.5, 1.0, 1.5, 2.0, 3.0)
private val LEVERAGE_PILLS = listOf(5, 10, 20, 35, 50, 100)

@Composable
fun RiskCalculatorCard(
    calcState: RiskCalculatorUiState,
    result: RiskCalculationResult,
    currentPrice: Double,
    onMarginChange: (String) -> Unit,
    onLeverageSelect: (Int) -> Unit,
    onDirectionSelect: (TradeDirection) -> Unit,
    onEntryPriceChange: (String) -> Unit,
    onSyncEntryToLive: () -> Unit,
    onTargetPriceChange: (String) -> Unit,
    onApplyTargetPercent: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var entryFieldFocused by remember { mutableStateOf(false) }
    var localEntryText by remember { mutableStateOf(calcState.entryPriceInput) }

    // Keep localEntryText synced with ViewModel unless the user is actively typing in the focused field
    LaunchedEffect(calcState.entryPriceInput, calcState.isManualEntry, entryFieldFocused) {
        if (!entryFieldFocused || !calcState.isManualEntry) {
            localEntryText = calcState.entryPriceInput
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("risk_calculator_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(BybitAmberContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Calculate,
                            contentDescription = null,
                            tint = BybitAmber,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.calc_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                if (currentPrice > 0.0) {
                    Text(
                        text = "BTC ${TerminalFormatters.formatPrice(currentPrice)}",
                        style = MonoSmall,
                        color = BybitAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. Депозит ($) + быстрые кнопки для малого депозита
            Text(
                text = stringResource(R.string.risk_deposit_label),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = calcState.marginInput,
                onValueChange = onMarginChange,
                singleLine = true,
                textStyle = MonoMetric.copy(color = TextPrimary),
                prefix = {
                    Text(text = "$ ", style = MonoMetric, color = BybitAmber)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(6.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BybitAmber,
                    unfocusedBorderColor = TerminalBorder,
                    focusedContainerColor = TerminalBg,
                    unfocusedContainerColor = TerminalBg,
                    cursorColor = BybitAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_margin_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SMALL_DEPOSIT_PRESETS.forEach { preset ->
                    val selected = calcState.marginInput == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) BybitAmberContainer else TerminalSurfaceElevated)
                            .border(
                                1.dp,
                                if (selected) BybitAmber else TerminalGridLine,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { onMarginChange(preset) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$$preset",
                            style = MonoSmall,
                            color = if (selected) BybitAmber else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Направление (Лонг / Шорт)
            Text(
                text = stringResource(R.string.calc_direction_label),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DirectionButton(
                    label = stringResource(R.string.risk_dir_long),
                    selected = calcState.direction == TradeDirection.UP,
                    accent = BullEmerald,
                    selectedBg = BullEmeraldContainer,
                    isUp = true,
                    onClick = { onDirectionSelect(TradeDirection.UP) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_direction_up")
                )
                DirectionButton(
                    label = stringResource(R.string.risk_dir_short),
                    selected = calcState.direction == TradeDirection.DOWN,
                    accent = BearCoral,
                    selectedBg = BearCoralContainer,
                    isUp = false,
                    onClick = { onDirectionSelect(TradeDirection.DOWN) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_direction_down")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Точка входа ($) (по умолчанию живая цена Bybit, но можно ввести вручную)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.risk_entry_price_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (calcState.isManualEntry) BybitAmberContainer else BullEmeraldContainer
                        )
                        .border(
                            1.dp,
                            if (calcState.isManualEntry) BybitAmber else BullEmerald,
                            RoundedCornerShape(4.dp)
                        )
                        .clickable {
                            entryFieldFocused = false
                            onSyncEntryToLive()
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("calc_sync_live_entry_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = if (calcState.isManualEntry) BybitAmber else BullEmerald,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (calcState.isManualEntry) {
                            stringResource(R.string.risk_entry_manual_badge)
                        } else {
                            stringResource(R.string.risk_entry_live_badge)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (calcState.isManualEntry) BybitAmber else BullEmerald
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = localEntryText,
                onValueChange = { newVal ->
                    localEntryText = newVal
                    onEntryPriceChange(newVal)
                },
                singleLine = true,
                textStyle = MonoMetric.copy(color = TextPrimary),
                prefix = {
                    Text(text = "$ ", style = MonoMetric, color = BybitAmber)
                },
                placeholder = {
                    val liveHint = if (currentPrice > 0.0) {
                        String.format(Locale.US, "%.1f", currentPrice)
                    } else "97500.0"
                    Text(text = liveHint, style = MonoMetric, color = TextTertiary)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(6.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BybitAmber,
                    unfocusedBorderColor = TerminalBorder,
                    focusedContainerColor = TerminalBg,
                    unfocusedContainerColor = TerminalBg,
                    cursorColor = BybitAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focusState ->
                        entryFieldFocused = focusState.isFocused
                    }
                    .testTag("calc_entry_price_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Целевая цена выхода ($) + быстрые шаги в % от точки входа
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.risk_target_price_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                if (result.entryPrice > 0.0 && result.targetPrice > 0.0) {
                    val moveColor = if (
                        (calcState.direction == TradeDirection.UP && result.targetMovePercent >= 0.0) ||
                        (calcState.direction == TradeDirection.DOWN && result.targetMovePercent <= 0.0)
                    ) BullEmerald else BearCoral
                    val signUsd = if (result.targetMoveUsd >= 0.0) "+" else "-"
                    Text(
                        text = "$signUsd${TerminalFormatters.formatUsdExact(kotlin.math.abs(result.targetMoveUsd))} (${TerminalFormatters.formatPercentSigned(result.targetMovePercent)})",
                        style = MonoSmall,
                        color = moveColor
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = calcState.targetPriceInput,
                onValueChange = onTargetPriceChange,
                singleLine = true,
                textStyle = MonoMetric.copy(color = TextPrimary),
                prefix = {
                    Text(text = "$ ", style = MonoMetric, color = BybitAmber)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(6.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BybitAmber,
                    unfocusedBorderColor = TerminalBorder,
                    focusedContainerColor = TerminalBg,
                    unfocusedContainerColor = TerminalBg,
                    cursorColor = BybitAmber
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_target_price_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Quick target % buttons (+0.5% .. +3% for Long, -0.5% .. -3% for Short)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val isLong = calcState.direction == TradeDirection.UP
                TARGET_MOVE_PRESETS.forEach { pct ->
                    val signedPct = if (isLong) pct else -pct
                    val label = if (isLong) "+${pct}%" else "-${pct}%"
                    val chipAccent = if (isLong) BullEmerald else BearCoral
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(TerminalSurfaceElevated)
                            .border(1.dp, TerminalGridLine, RoundedCornerShape(4.dp))
                            .clickable { onApplyTargetPercent(signedPct) }
                            .padding(vertical = 6.dp)
                            .testTag("calc_target_preset_${pct}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MonoSmall,
                            color = chipAccent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = TerminalGridLine)
            Spacer(modifier = Modifier.height(10.dp))

            // Quick active leverage selector pills (5x, 10x, 20x, 35x, 50x, 100x)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.calc_leverage_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = "Детальный расчёт для ${calcState.leverage}x",
                    style = MonoSmall,
                    color = BybitAmber
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                LEVERAGE_PILLS.forEach { lev ->
                    val isSelected = calcState.leverage == lev
                    val isDanger = ((1.0 / lev) - 0.004) * 100.0 < 1.0
                    val borderCol = when {
                        isSelected && isDanger -> BearCoral
                        isSelected -> BybitAmber
                        isDanger -> BearCoral.copy(alpha = 0.6f)
                        else -> TerminalBorder
                    }
                    val bgCol = when {
                        isSelected && isDanger -> BearCoralContainer
                        isSelected -> BybitAmberContainer
                        else -> TerminalSurfaceElevated
                    }
                    val textCol = when {
                        isSelected && isDanger -> BearCoral
                        isSelected -> BybitAmber
                        isDanger -> BearCoral
                        else -> TextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(bgCol)
                            .border(1.dp, borderCol, RoundedCornerShape(4.dp))
                            .clickable { onLeverageSelect(lev) }
                            .testTag("calc_leverage_${lev}x"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${lev}x",
                            style = MonoSmall,
                            fontWeight = FontWeight.Bold,
                            color = textCol
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Summary Box for currently selected leverage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (result.isLiqUnderOnePercent) BearCoralContainer else TerminalBg)
                    .border(
                        1.dp,
                        if (result.isLiqUnderOnePercent) BearCoral else TerminalBorder,
                        RoundedCornerShape(6.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (result.isLiqUnderOnePercent) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(BearCoral.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = BearCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${stringResource(R.string.risk_danger_under_1pct_badge)} (${String.format(Locale.US, "%.2f%%", result.distanceToLiqPercent)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BearCoral
                        )
                    }
                }

                RiskMetricRow(
                    label = "1. Объём позиции (${calcState.leverage}x)",
                    value = TerminalFormatters.formatUsdExact(result.positionSizeUsd),
                    subValue = if (result.positionSizeBtc > 0.0) {
                        String.format(Locale.US, "%.5f BTC", result.positionSizeBtc)
                    } else null,
                    valueColor = TextPrimary
                )
                HorizontalDivider(color = TerminalGridLine)
                RiskMetricRow(
                    label = "2. Комиссия Bybit (вход + выход)",
                    value = "Рын 0.11%: -${TerminalFormatters.formatUsdExact(result.marketFeeUsd)}",
                    subValue = "Лимитный ордер 0.04%: -${TerminalFormatters.formatUsdExact(result.limitFeeUsd)}",
                    valueColor = BybitAmber
                )
                HorizontalDivider(color = TerminalGridLine)
                RiskMetricRow(
                    label = "3. Цена ликвидации (маржа ~0.4%)",
                    value = if (result.entryPrice > 0.0) {
                        TerminalFormatters.formatPrice(result.liquidationPrice)
                    } else "—",
                    subValue = if (result.entryPrice > 0.0) {
                        val sign = if (calcState.direction == TradeDirection.UP) "-" else "+"
                        String.format(
                            Locale.US,
                            "%s%s (%s%.2f%% от входа)",
                            sign,
                            TerminalFormatters.formatUsdExact(result.distanceToLiqUsd),
                            sign,
                            result.distanceToLiqPercent
                        )
                    } else null,
                    valueColor = BearCoral
                )
                HorizontalDivider(color = TerminalGridLine)
                val netColor = if (result.netProfitMarketUsd >= 0.0) BullEmerald else BearCoral
                RiskMetricRow(
                    label = "4. Чистая прибыль у цели (${TerminalFormatters.formatPriceCompact(result.targetPrice)})",
                    value = "${TerminalFormatters.formatUsdExact(result.netProfitMarketUsd, signed = true)} (${TerminalFormatters.formatPercentSigned(result.netProfitMarketPercent)})",
                    subValue = "Лимитным (0.04%): ${TerminalFormatters.formatUsdExact(result.netProfitLimitUsd, signed = true)} (${TerminalFormatters.formatPercentSigned(result.netProfitLimitPercent)})",
                    valueColor = netColor
                )
            }
        }
    }
}

@Composable
private fun DirectionButton(
    label: String,
    selected: Boolean,
    accent: Color,
    selectedBg: Color,
    isUp: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) selectedBg else TerminalSurfaceElevated)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else TerminalBorder,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isUp) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
            contentDescription = null,
            tint = if (selected) accent else TextSecondary,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) accent else TextSecondary
        )
    }
}

@Composable
private fun RiskMetricRow(
    label: String,
    value: String,
    subValue: String?,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            if (subValue != null) {
                Text(
                    text = subValue,
                    style = MonoSmall,
                    color = TextTertiary
                )
            }
        }
        Text(
            text = value,
            style = MonoSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LeverageComparisonRow
import com.example.model.TradeDirection
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.BybitAmberContainer
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalGridLine
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.util.TerminalFormatters
import java.util.Locale

@Composable
fun LeverageComparisonCard(
    rows: List<LeverageComparisonRow>,
    selectedLeverage: Int,
    marginUsd: Double,
    direction: TradeDirection,
    entryPrice: Double,
    targetPrice: Double,
    onSelectLeverage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val dirLabel = if (direction == TradeDirection.UP) {
        stringResource(R.string.risk_dir_long)
    } else {
        stringResource(R.string.risk_dir_short)
    }
    val dirColor = if (direction == TradeDirection.UP) BullEmerald else BearCoral

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("leverage_comparison_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TableChart,
                        contentDescription = null,
                        tint = BybitAmber,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = stringResource(R.string.risk_table_6_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    InfoTooltipBadge(
                        title = stringResource(R.string.risk_table_6_title),
                        explanation = stringResource(R.string.tooltip_leverage_table),
                        testTag = "tooltip_leverage_table_btn"
                    )
                }
            }

            // Subtitle badge with Deposit, Direction, Entry -> Target
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(TerminalBg)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Депозит: ${TerminalFormatters.formatUsdExact(marginUsd)} · $dirLabel",
                    style = MonoSmall,
                    color = dirColor
                )
                if (entryPrice > 0.0 && targetPrice > 0.0) {
                    Text(
                        text = "${TerminalFormatters.formatPriceCompact(entryPrice)} → ${TerminalFormatters.formatPriceCompact(targetPrice)}",
                        style = MonoSmall,
                        color = TextSecondary
                    )
                }
            }

            // Table Header Row (4 columns corresponding to the 4 requested metrics)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(TerminalBg)
                    .border(0.5.dp, TerminalGridLine, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.risk_col_lev_vol),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    modifier = Modifier.weight(0.95f)
                )
                Text(
                    text = stringResource(R.string.risk_col_fees),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.10f)
                )
                Text(
                    text = stringResource(R.string.risk_col_liq_mmr),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.30f)
                )
                Text(
                    text = stringResource(R.string.risk_col_net_pnl),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.25f)
                )
            }

            // 6 Leverage Rows: 5x, 10x, 20x, 35x, 50x, 100x
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { row ->
                    val isSelected = row.leverage == selectedLeverage
                    val isDanger = row.isLiqUnderOnePercent

                    val rowBg = when {
                        isDanger -> BearCoralContainer
                        isSelected -> BybitAmberContainer
                        else -> TerminalBg
                    }
                    val rowBorderColor = when {
                        isDanger -> BearCoral
                        isSelected -> BybitAmber
                        else -> TerminalGridLine
                    }
                    val rowBorderWidth = if (isDanger || isSelected) 1.2.dp else 0.5.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(rowBg)
                            .border(rowBorderWidth, rowBorderColor, RoundedCornerShape(6.dp))
                            .clickable { onSelectLeverage(row.leverage) }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("leverage_compare_row_${row.leverage}x")
                    ) {
                        // Red Warning Banner when Liquidation is closer than 1% from Entry Price
                        if (isDanger) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(BearCoral.copy(alpha = 0.22f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = BearCoral,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${stringResource(R.string.risk_danger_under_1pct_badge)} — всего ${String.format(Locale.US, "%.2f%%", row.distanceToLiqPercent)} (${TerminalFormatters.formatUsdExact(row.distanceToLiqUsd)}) до нуля!",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BearCoral
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Плечо + Объем позиции ($)
                            Column(
                                modifier = Modifier.weight(0.95f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                when {
                                                    isDanger -> BearCoral.copy(alpha = 0.25f)
                                                    isSelected -> BybitAmber.copy(alpha = 0.22f)
                                                    else -> TerminalSurface
                                                }
                                            )
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${row.leverage}x",
                                            style = MonoSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                isDanger -> BearCoral
                                                isSelected -> BybitAmber
                                                else -> TextPrimary
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = TerminalFormatters.formatUsdWhole(row.positionSizeUsd),
                                    style = MonoSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            }

                            // 2. Комиссия Bybit за вход+выход (Рынок 0.11% и Лимит 0.04%)
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1.10f)
                            ) {
                                Text(
                                    text = "Рын: -$${String.format(Locale.US, "%.2f", row.marketFeeUsd)}",
                                    style = MonoSmall,
                                    color = BybitAmber
                                )
                                Text(
                                    text = "Лим: -$${String.format(Locale.US, "%.2f", row.limitFeeUsd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }

                            // 3. Точная цена ликвидации (маржа ~0.4%) + разница в $ и % от входа
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1.30f)
                            ) {
                                Text(
                                    text = if (entryPrice > 0.0) {
                                        TerminalFormatters.formatPriceCompact(row.liquidationPrice)
                                    } else "—",
                                    style = MonoSmall,
                                    fontWeight = if (isDanger) FontWeight.Bold else FontWeight.Medium,
                                    color = BearCoral
                                )
                                if (entryPrice > 0.0) {
                                    val sign = if (direction == TradeDirection.UP) "-" else "+"
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%s$%.0f (%s%.2f%%)",
                                            sign,
                                            row.distanceToLiqUsd,
                                            sign,
                                            row.distanceToLiqPercent
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isDanger) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isDanger) BearCoral else TextSecondary
                                    )
                                }
                            }

                            // 4. Чистая прибыль в $ и % при достижении целевой цены выхода (за вычетом комиссии)
                            val pnlMarketColor = if (row.netProfitMarketUsd >= 0.0) BullEmerald else BearCoral
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1.25f)
                            ) {
                                Text(
                                    text = "${TerminalFormatters.formatUsdExact(row.netProfitMarketUsd, signed = true)} (${TerminalFormatters.formatPercentSigned(row.netProfitMarketPercent)})",
                                    style = MonoSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = pnlMarketColor
                                )
                                Text(
                                    text = "Лим: ${TerminalFormatters.formatUsdExact(row.netProfitLimitUsd, signed = true)} (${TerminalFormatters.formatPercentSigned(row.netProfitLimitPercent)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = TerminalGridLine)
            Text(
                text = stringResource(R.string.risk_danger_under_1pct_warning),
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}

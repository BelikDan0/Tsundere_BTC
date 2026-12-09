package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CrowdSkewVerdict
import com.example.model.LiquidationEvent
import com.example.model.SpotFuturesVerdict
import com.example.model.TerminalUiState
import com.example.ui.theme.AlertGold
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.BybitAmberContainer
import com.example.ui.theme.MonoMetric
import com.example.ui.theme.MonoPriceLarge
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

@Composable
fun PriceOverviewCard(
    uiState: TerminalUiState,
    modifier: Modifier = Modifier
) {
    val isUpTick = uiState.lastPrice >= uiState.previousPrice
    val priceColor by animateColorAsState(
        targetValue = when {
            uiState.lastPrice <= 0.0 -> TextPrimary
            isUpTick -> BullEmerald
            else -> BearCoral
        },
        animationSpec = tween(220),
        label = "live_price_color"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("price_overview_card"),
        shape = MaterialTheme.shapes.large,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BybitAmberContainer)
                            .border(1.dp, BybitAmber.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "₿",
                            style = MaterialTheme.typography.titleMedium,
                            color = BybitAmber
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.pair_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = TerminalFormatters.formatPrice(uiState.lastPrice),
                            style = MonoPriceLarge,
                            color = priceColor,
                            modifier = Modifier.testTag("live_btc_price")
                        )
                    }
                }

                Icon(
                    imageVector = if (isUpTick) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = priceColor,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeltaMetricChip(
                    label = stringResource(R.string.metric_change_1m),
                    value = TerminalFormatters.formatPercentSigned(uiState.change1mPercent),
                    valueColor = percentColor(uiState.change1mPercent),
                    modifier = Modifier.weight(1f)
                )
                DeltaMetricChip(
                    label = stringResource(R.string.metric_change_5m),
                    value = TerminalFormatters.formatPercentSigned(uiState.change5mPercent),
                    valueColor = percentColor(uiState.change5mPercent),
                    modifier = Modifier.weight(1f)
                )
                DeltaMetricChip(
                    label = stringResource(R.string.metric_open_interest),
                    value = TerminalFormatters.formatOpenInterestBillions(uiState.openInterestBillions),
                    valueColor = BybitAmber,
                    modifier = Modifier.weight(1.25f)
                )
            }
        }
    }
}

@Composable
private fun DeltaMetricChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalSurfaceElevated)
            .border(1.dp, TerminalGridLine, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MonoMetric,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlainWordsInsightsSection(
    uiState: TerminalUiState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SpotVsFuturesCard(uiState = uiState)
        LiquidationsLiveCard(
            longLiq5mUsd = uiState.longLiq5mUsd,
            shortLiq5mUsd = uiState.shortLiq5mUsd,
            recentLiquidations = uiState.recentLiquidations
        )
        CrowdSkewCard(
            fundingRate = uiState.fundingRate,
            verdict = uiState.crowdSkewVerdict
        )
    }
}

@Composable
private fun SpotVsFuturesCard(
    uiState: TerminalUiState
) {
    val (verdictText, verdictColor, verdictBg, verdictIcon) = when (uiState.spotFuturesVerdict) {
        SpotFuturesVerdict.SPOT_ABSORBING_BOUNCE -> Quadruple(
            stringResource(R.string.spot_fut_bounce),
            BullEmerald,
            BullEmeraldContainer,
            Icons.Rounded.Bolt
        )
        SpotFuturesVerdict.FUTURES_PUMP_SPOT_SELL -> Quadruple(
            stringResource(R.string.spot_fut_trap),
            AlertGold,
            BybitAmberContainer,
            Icons.Rounded.TrendingDown
        )
        SpotFuturesVerdict.STRONG_SYNCED_BUY -> Quadruple(
            stringResource(R.string.spot_fut_strong_buy),
            BullEmerald,
            BullEmeraldContainer,
            Icons.Rounded.TrendingUp
        )
        SpotFuturesVerdict.STRONG_SYNCED_SELL -> Quadruple(
            stringResource(R.string.spot_fut_strong_sell),
            BearCoral,
            BearCoralContainer,
            Icons.Rounded.TrendingDown
        )
        SpotFuturesVerdict.NEUTRAL -> Quadruple(
            stringResource(R.string.spot_fut_neutral),
            TextSecondary,
            TerminalSurfaceElevated,
            Icons.Rounded.TrendingFlat
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spot_vs_futures_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            CardSectionHeader(
                icon = Icons.Rounded.ShoppingBag,
                iconTint = BullEmerald,
                title = stringResource(R.string.block_spot_vs_fut_title),
                subtitle = stringResource(R.string.block_spot_vs_fut_subtitle),
                tooltipExplanation = stringResource(R.string.tooltip_spot_vs_futures),
                tooltipTestTag = "tooltip_spot_vs_futures_btn"
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Plain-Russian verdict callout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(verdictBg)
                    .border(1.dp, verdictColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = verdictIcon,
                    contentDescription = null,
                    tint = verdictColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = verdictText,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowBalanceRow(
                label = stringResource(R.string.spot_label),
                netDeltaUsd = uiState.spotNetDelta5mUsd,
                buyUsd = uiState.spotBuyVolume5mUsd,
                sellUsd = uiState.spotSellVolume5mUsd
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowBalanceRow(
                label = stringResource(R.string.futures_label),
                netDeltaUsd = uiState.futuresNetDelta5mUsd,
                buyUsd = uiState.futuresBuyVolume5mUsd,
                sellUsd = uiState.futuresSellVolume5mUsd
            )
        }
    }
}

@Composable
private fun FlowBalanceRow(
    label: String,
    netDeltaUsd: Double,
    buyUsd: Double,
    sellUsd: Double
) {
    val total = (buyUsd + sellUsd).coerceAtLeast(1.0)
    val buyFraction = (buyUsd / total).toFloat().coerceIn(0.05f, 0.95f)
    val deltaColor = when {
        netDeltaUsd > 1_000 -> BullEmerald
        netDeltaUsd < -1_000 -> BearCoral
        else -> TextSecondary
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Text(
                text = TerminalFormatters.formatUsdCompact(netDeltaUsd, signed = true),
                style = MonoSmall,
                color = deltaColor
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(TerminalBg)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(buyFraction)
                    .background(BullEmerald)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight((1f - buyFraction).coerceAtLeast(0.05f))
                    .background(BearCoral)
            )
        }
    }
}

@Composable
private fun LiquidationsLiveCard(
    longLiq5mUsd: Double,
    shortLiq5mUsd: Double,
    recentLiquidations: List<LiquidationEvent>
) {
    val total5m = longLiq5mUsd + shortLiq5mUsd
    val longShare = if (total5m > 0.0) (longLiq5mUsd / total5m).toFloat().coerceIn(0.06f, 0.94f) else 0.5f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("liquidations_live_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            CardSectionHeader(
                icon = Icons.Rounded.LocalFireDepartment,
                iconTint = BearCoral,
                title = stringResource(R.string.block_liq_title),
                subtitle = stringResource(R.string.block_liq_subtitle),
                tooltipExplanation = stringResource(R.string.tooltip_liquidations),
                tooltipTestTag = "tooltip_liquidations_btn"
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiqCounterBox(
                    label = stringResource(R.string.liq_longs_label),
                    amountText = TerminalFormatters.formatUsdCompact(longLiq5mUsd),
                    accent = BearCoral,
                    bgColor = BearCoralContainer,
                    modifier = Modifier.weight(1f)
                )
                LiqCounterBox(
                    label = stringResource(R.string.liq_shorts_label),
                    amountText = TerminalFormatters.formatUsdCompact(shortLiq5mUsd),
                    accent = BullEmerald,
                    bgColor = BullEmeraldContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Split dominance bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(TerminalBg)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(longShare)
                        .background(BearCoral)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight((1f - longShare).coerceAtLeast(0.06f))
                        .background(BullEmerald)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = TerminalGridLine)
            Spacer(modifier = Modifier.height(8.dp))

            if (recentLiquidations.isEmpty()) {
                Text(
                    text = stringResource(R.string.liq_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentLiquidations.take(6).forEach { item ->
                        LiquidationFeedRow(event = item)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiqCounterBox(
    label: String,
    amountText: String,
    accent: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = amountText,
            style = MonoMetric,
            color = accent
        )
    }
}

@Composable
private fun LiquidationFeedRow(event: LiquidationEvent) {
    val accent = if (event.isLongLiquidated) BearCoral else BullEmerald
    val label = if (event.isLongLiquidated) {
        stringResource(R.string.liq_event_long)
    } else {
        stringResource(R.string.liq_event_short)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TerminalSurfaceElevated)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${TerminalFormatters.formatTimeHms(event.timestampMs)} · ${TerminalFormatters.formatPriceCompact(event.price)}",
                    style = MonoSmall,
                    color = TextTertiary
                )
            }
        }
        Text(
            text = TerminalFormatters.formatUsdCompact(event.usdValue),
            style = MonoMetric,
            color = accent
        )
    }
}

@Composable
private fun CrowdSkewCard(
    fundingRate: Double?,
    verdict: CrowdSkewVerdict
) {
    val (title, description, accent, bg) = when (verdict) {
        CrowdSkewVerdict.OVERHEATED_LONG -> Quadruple(
            stringResource(R.string.crowd_overheated_long),
            stringResource(R.string.crowd_overheated_long_desc),
            AlertGold,
            BybitAmberContainer
        )
        CrowdSkewVerdict.SHORT_HEAVY -> Quadruple(
            stringResource(R.string.crowd_short_heavy),
            stringResource(R.string.crowd_short_heavy_desc),
            BullEmerald,
            BullEmeraldContainer
        )
        CrowdSkewVerdict.CALM -> Quadruple(
            stringResource(R.string.crowd_calm),
            stringResource(R.string.crowd_calm_desc),
            TextSecondary,
            TerminalSurfaceElevated
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("crowd_skew_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CardSectionHeader(
                    icon = Icons.Rounded.Groups,
                    iconTint = BybitAmber,
                    title = stringResource(R.string.block_crowd_title),
                    subtitle = stringResource(R.string.crowd_funding_label),
                    tooltipExplanation = stringResource(R.string.tooltip_crowd_skew),
                    tooltipTestTag = "tooltip_crowd_skew_btn"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = TerminalFormatters.formatFundingRate(fundingRate),
                        style = MonoMetric,
                        color = accent
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun CardSectionHeader(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    tooltipExplanation: String? = null,
    tooltipTestTag: String = "tooltip_btn"
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TerminalSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                if (!tooltipExplanation.isNullOrBlank()) {
                    InfoTooltipBadge(
                        title = title,
                        explanation = tooltipExplanation,
                        testTag = tooltipTestTag
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
            )
        }
    }
}

private fun percentColor(value: Double?): Color = when {
    value == null -> TextSecondary
    value > 0.0 -> BullEmerald
    value < 0.0 -> BearCoral
    else -> TextSecondary
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

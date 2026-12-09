package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ConnectionStatus
import com.example.model.FearGreedIndex
import com.example.model.TerminalTab
import com.example.model.TerminalUiState
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.BybitAmberContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.util.TerminalFormatters

private const val BYBIT_TRADE_URL = "https://www.bybit.com/trade/usdt/BTCUSDT"

@Composable
fun TerminalTopHeader(
    uiState: TerminalUiState,
    onReconnect: () -> Unit,
    onToggleUiScale: () -> Unit,
    onOpenGuide: () -> Unit,
    isGuideActive: Boolean = false,
    isCompactLandscape: Boolean = false,
    selectedTab: TerminalTab = TerminalTab.CHART,
    onSelectTab: (TerminalTab) -> Unit = {},
    onHideHeaderInLandscape: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isUpTick = uiState.lastPrice >= uiState.previousPrice
    val priceColor by animateColorAsState(
        targetValue = when {
            uiState.lastPrice <= 0.0 -> TextPrimary
            isUpTick -> BullEmerald
            else -> BearCoral
        },
        animationSpec = tween(180),
        label = "header_price_color"
    )

    val pctToShow = uiState.price24hPercent ?: uiState.change1mPercent
    val pctColor = when {
        pctToShow == null -> TextSecondary
        pctToShow >= 0.0 -> BullEmerald
        else -> BearCoral
    }
    val pctBg = when {
        pctToShow == null -> TerminalSurfaceElevated
        pctToShow >= 0.0 -> BullEmeraldContainer
        else -> BearCoralContainer
    }

    // Special Ultra-Slim 38.dp Single-Row Header for Horizontal / Landscape phone orientation
    // so the header NEVER covers the chart in landscape mode!
    if (isCompactLandscape) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(TerminalSurface)
                .testTag("terminal_sticky_header")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live BTC Price + % + connection dot with Tsundere BTC icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TsundereIconAvatar(
                        size = 24.dp,
                        shape = CircleShape,
                        borderWidth = 1.2.dp,
                        modifier = Modifier.testTag("header_tsundere_logo")
                    )
                    Text(
                        text = "Tsundere BTC",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BybitAmber,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = TerminalFormatters.formatPrice(uiState.lastPrice),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = priceColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("live_btc_price")
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(pctBg)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = TerminalFormatters.formatPercentSigned(pctToShow),
                            style = MonoSmall,
                            fontWeight = FontWeight.Bold,
                            color = pctColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (uiState.isFullyOnline) BullEmerald else BearCoral)
                            .clickable(onClick = onReconnect)
                    )
                }

                // Inline compact tab pills right inside the single landscape bar
                TerminalTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val shortRes = when (tab) {
                        TerminalTab.CHART -> R.string.tab_chart
                        TerminalTab.RADAR -> R.string.tab_radar_short
                        TerminalTab.NEWS_AI -> R.string.tab_news_ai
                        TerminalTab.RISK -> R.string.tab_risk_short
                        TerminalTab.GUIDE -> R.string.tab_guide
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isSelected) BybitAmberContainer else TerminalBg)
                            .border(
                                1.dp,
                                if (isSelected) BybitAmber else TerminalBorder,
                                RoundedCornerShape(5.dp)
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(shortRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) BybitAmber else TextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Hide header button for 100% full-screen chart in landscape
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(TerminalSurfaceElevated)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(5.dp))
                        .clickable(onClick = onHideHeaderInLandscape)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("landscape_hide_header_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = null,
                        tint = BybitAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Весь экран",
                        style = MaterialTheme.typography.labelSmall,
                        color = BybitAmber,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Compact Bybit CTA
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(BybitAmber)
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(BYBIT_TRADE_URL))
                                )
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("trade_on_bybit_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Bybit",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = TerminalBg,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = TerminalBg,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = TerminalBorder)
        }
        return
    }

    // Standard Portrait / Desktop Header (with Xiaomi narrow-screen protection)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(TerminalSurface)
            .testTag("terminal_sticky_header")
    ) {
        val isNarrowPhone = maxWidth < 430.dp
        val isVeryNarrowPhone = maxWidth < 375.dp
        val priceFontSize = when {
            isVeryNarrowPhone -> 19.sp
            isNarrowPhone -> 21.sp
            else -> 24.sp
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Primary Header Line: Logo + Non-wrapping Live BTC Price & % + compact right actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Tsundere BTC rounded/circular anime icon (./icon.png) with thin #F7A600 border
                    TsundereIconAvatar(
                        size = if (isNarrowPhone) 34.dp else 40.dp,
                        shape = CircleShape,
                        borderWidth = 1.5.dp,
                        modifier = Modifier.testTag("header_tsundere_logo")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = TerminalFormatters.formatPrice(uiState.lastPrice),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = priceFontSize,
                                color = priceColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier.testTag("live_btc_price")
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(pctBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = TerminalFormatters.formatPercentSigned(pctToShow),
                                    style = MonoSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = pctColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Tsundere BTC",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BybitAmber,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "· BTCUSDT Bybit",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // "? Гайд" button in top header (compact on narrow phones so price never wraps)
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isGuideActive) BybitAmberContainer else TerminalSurfaceElevated)
                            .border(
                                1.dp,
                                if (isGuideActive) BybitAmber else TerminalBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable(onClick = onOpenGuide)
                            .padding(horizontal = if (isNarrowPhone) 8.dp else 11.dp, vertical = 7.dp)
                            .testTag("header_guide_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.header_guide_btn),
                            style = if (isNarrowPhone) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isGuideActive) BybitAmber else TextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Signature Bybit Yellow CTA button (shortened to "Bybit" on narrow phones so price has full room)
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(BybitAmber)
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(BYBIT_TRADE_URL))
                                    )
                                }
                            }
                            .padding(horizontal = if (isNarrowPhone) 9.dp else 12.dp, vertical = 7.dp)
                            .testTag("trade_on_bybit_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isNarrowPhone) "Bybit" else stringResource(R.string.trade_on_bybit_btn),
                            style = if (isNarrowPhone) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TerminalBg,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = TerminalBg,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = TerminalBorder)

            // Secondary Telemetry & UI Scale Switcher Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // UI Scale Toggle: Обычный / Крупный (saved locally)
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (uiState.isLargeUiScale) BybitAmberContainer else TerminalSurface)
                        .border(
                            1.dp,
                            if (uiState.isLargeUiScale) BybitAmber else TerminalBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable(onClick = onToggleUiScale)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("ui_scale_toggle_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FormatSize,
                        contentDescription = null,
                        tint = if (uiState.isLargeUiScale) BybitAmber else TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (uiState.isLargeUiScale) "Масштаб: Крупный" else "Масштаб: Обычный",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (uiState.isLargeUiScale) BybitAmber else TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Connection status pill (green dot when online, red when reconnecting; tap to reconnect)
                val isOnline = uiState.isFullyOnline
                val dotColor = if (isOnline) BullEmerald else BearCoral
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(TerminalSurface)
                        .border(0.8.dp, TerminalBorder, RoundedCornerShape(6.dp))
                        .clickable(onClick = onReconnect)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("bybit_overall_status_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = if (isOnline) {
                            stringResource(R.string.status_bybit_online)
                        } else {
                            stringResource(R.string.status_reconnecting)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOnline) TextPrimary else BearCoral,
                        maxLines = 1,
                        softWrap = false
                    )
                    SocketDotMini(status = uiState.futuresStatus, label = "Ф")
                    SocketDotMini(status = uiState.spotStatus, label = "С")
                }

                // Fear & Greed Index badge
                FearGreedBadge(fearGreed = uiState.fearGreed)

                // Key inline metrics: 1m, 5m, OI, Funding
                InlineStatTag(
                    label = "1м",
                    value = TerminalFormatters.formatPercentSigned(uiState.change1mPercent),
                    valueColor = signedColor(uiState.change1mPercent)
                )
                InlineStatTag(
                    label = "5м",
                    value = TerminalFormatters.formatPercentSigned(uiState.change5mPercent),
                    valueColor = signedColor(uiState.change5mPercent)
                )
                InlineStatTag(
                    label = "OI",
                    value = TerminalFormatters.formatOpenInterestBillions(uiState.openInterestBillions),
                    valueColor = BybitAmber
                )
                InlineStatTag(
                    label = "Фанд.",
                    value = TerminalFormatters.formatFundingRate(uiState.fundingRate),
                    valueColor = TextPrimary
                )
            }

            HorizontalDivider(thickness = 1.dp, color = TerminalBorder)
        }
    }
}

@Composable
private fun SocketDotMini(status: ConnectionStatus, label: String) {
    val color = when (status) {
        ConnectionStatus.ONLINE -> BullEmerald
        ConnectionStatus.CONNECTING -> BybitAmber
        ConnectionStatus.RECONNECTING -> BearCoral
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    }
}

@Composable
private fun FearGreedBadge(fearGreed: FearGreedIndex?) {
    val (accent, bg) = when {
        fearGreed == null -> TextSecondary to TerminalSurface
        fearGreed.value <= 24 -> BearCoral to BearCoralContainer
        fearGreed.value <= 44 -> BybitAmber to BybitAmberContainer
        fearGreed.value <= 54 -> TextSecondary to TerminalSurface
        else -> BullEmerald to BullEmeraldContainer
    }
    val text = if (fearGreed != null) {
        "Страх/Жадн.: ${fearGreed.value} · ${fearGreed.labelRu}"
    } else {
        "Страх/Жадн.: …"
    }

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.8.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .testTag("fear_greed_badge"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun InlineStatTag(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TerminalSurface)
            .border(0.8.dp, TerminalBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MonoSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun signedColor(v: Double?): Color = when {
    v == null -> TextSecondary
    v > 0.0 -> BullEmerald
    v < 0.0 -> BearCoral
    else -> TextSecondary
}

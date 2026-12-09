package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.OrderBookWall
import com.example.model.OrderBookWalls
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalGridLine
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextTertiary
import com.example.ui.util.TerminalFormatters

@Composable
fun OrderBookWallsCard(
    walls: OrderBookWalls,
    lastPrice: Double,
    modifier: Modifier = Modifier
) {
    val maxUsd = (walls.topAskWalls + walls.topBidWalls)
        .maxOfOrNull { it.usdValue }
        ?.coerceAtLeast(1.0)
        ?: 1.0

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("orderbook_walls_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = BybitAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.orderbook_walls_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    InfoTooltipBadge(
                        title = stringResource(R.string.orderbook_walls_title),
                        explanation = stringResource(R.string.tooltip_orderbook_walls),
                        testTag = "tooltip_orderbook_walls_btn"
                    )
                }
                Text(
                    text = "Топ-3 · 50 ур.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }

            if (walls.topAskWalls.isEmpty() && walls.topBidWalls.isEmpty()) {
                Text(
                    text = stringResource(R.string.orderbook_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                // Top 3 largest Sell walls (Asks) above current price
                Text(
                    text = stringResource(R.string.orderbook_asks_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = BearCoral
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    walls.topAskWalls.forEach { wall ->
                        WallDepthRow(
                            wall = wall,
                            fillFraction = (wall.usdValue / maxUsd).toFloat().coerceIn(0.08f, 1f),
                            accent = BearCoral
                        )
                    }
                }

                // Mid-price spread divider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        thickness = 0.5.dp,
                        color = TerminalGridLine
                    )
                    Text(
                        text = TerminalFormatters.formatPrice(lastPrice),
                        style = MonoSmall,
                        fontWeight = FontWeight.Bold,
                        color = BybitAmber
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        thickness = 0.5.dp,
                        color = TerminalGridLine
                    )
                }

                // Top 3 largest Buy walls (Bids) below current price
                Text(
                    text = stringResource(R.string.orderbook_bids_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = BullEmerald
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    walls.topBidWalls.forEach { wall ->
                        WallDepthRow(
                            wall = wall,
                            fillFraction = (wall.usdValue / maxUsd).toFloat().coerceIn(0.08f, 1f),
                            accent = BullEmerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WallDepthRow(
    wall: OrderBookWall,
    fillFraction: Float,
    accent: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TerminalBg)
    ) {
        // Right-aligned proportional depth bar
        Box(
            modifier = Modifier
                .fillMaxWidth(fillFraction)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .background(accent.copy(alpha = 0.18f))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = TerminalFormatters.formatPriceCompact(wall.price),
                style = MonoSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
            Text(
                text = TerminalFormatters.formatUsdCompact(wall.usdValue),
                style = MonoSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AlertGlowBg
import com.example.ui.theme.AlertGold
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.MonoMetric
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.util.TerminalFormatters
import kotlin.math.roundToInt

@Composable
fun LiquidationAlertCard(
    liq1mTotalUsd: Double,
    thresholdUsd: Double,
    isAlertActive: Boolean,
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    onTestSound: () -> Unit,
    onThresholdChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "alert_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val containerBg by animateColorAsState(
        targetValue = if (isAlertActive) AlertGlowBg else TerminalSurface,
        animationSpec = tween(250),
        label = "alert_bg"
    )
    val borderColor = if (isAlertActive) AlertGold.copy(alpha = pulseAlpha) else TerminalBorder
    val progress = (liq1mTotalUsd / thresholdUsd.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("liquidation_alert_card"),
        shape = MaterialTheme.shapes.medium,
        color = containerBg,
        border = BorderStroke(if (isAlertActive) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isAlertActive) Icons.Rounded.WarningAmber else Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = if (isAlertActive) AlertGold else BybitAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.alert_panel_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isAlertActive) AlertGold else TextPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Sound toggle chip
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (soundEnabled) BullEmeraldContainer else TerminalSurfaceElevated)
                            .border(
                                1.dp,
                                if (soundEnabled) BullEmerald.copy(alpha = 0.5f) else TerminalBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(onClick = onToggleSound)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("alert_sound_toggle_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (soundEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = stringResource(R.string.cd_sound_toggle),
                            tint = if (soundEnabled) BullEmerald else TextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (soundEnabled) {
                                stringResource(R.string.alert_sound_on)
                            } else {
                                stringResource(R.string.alert_sound_off)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (soundEnabled) BullEmerald else TextSecondary
                        )
                    }

                    // Test sound button
                    IconButton(
                        onClick = onTestSound,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TerminalSurfaceElevated)
                            .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                            .testTag("alert_test_sound_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_test_sound),
                            tint = BybitAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Alert status headline box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isAlertActive) AlertGold.copy(alpha = 0.16f) else TerminalSurfaceElevated)
                    .border(
                        1.dp,
                        if (isAlertActive) AlertGold.copy(alpha = 0.6f) else TerminalBorder.copy(alpha = 0.5f),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("alert_status_banner")
            ) {
                Text(
                    text = if (isAlertActive) {
                        stringResource(R.string.alert_triggered_headline)
                    } else {
                        stringResource(R.string.alert_calm_headline)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isAlertActive) AlertGold else TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1-minute progress meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.alert_threshold_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "${TerminalFormatters.formatUsdCompact(liq1mTotalUsd)} / ${TerminalFormatters.formatUsdWhole(thresholdUsd)}",
                    style = MonoMetric,
                    color = if (isAlertActive) BearCoral else BybitAmber
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (isAlertActive) BearCoral else BybitAmber,
                trackColor = TerminalBg
            )

            Spacer(modifier = Modifier.height(4.dp))

            Slider(
                value = thresholdUsd.toFloat(),
                onValueChange = { raw ->
                    val stepped = (raw / 10_000f).roundToInt() * 10_000.0
                    onThresholdChange(stepped)
                },
                valueRange = 10_000f..500_000f,
                steps = 48,
                colors = SliderDefaults.colors(
                    thumbColor = BybitAmber,
                    activeTrackColor = BybitAmber,
                    inactiveTrackColor = TerminalSurfaceElevated
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alert_threshold_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "$10K", style = MonoSmall, color = TextTertiary)
                Text(text = "$100K", style = MonoSmall, color = TextTertiary)
                Text(text = "$250K", style = MonoSmall, color = TextTertiary)
                Text(text = "$500K", style = MonoSmall, color = TextTertiary)
            }
        }
    }
}

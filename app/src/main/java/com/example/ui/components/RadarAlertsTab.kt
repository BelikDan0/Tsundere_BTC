package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.audio.SirenTone
import com.example.model.AlertEventType
import com.example.model.AlertHistoryItem
import com.example.model.TerminalUiState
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
import kotlin.math.abs

import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation

@Composable
fun RadarAndAlertsTabContent(
    uiState: TerminalUiState,
    onToggleSound: () -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleBackgroundService24x7: (Boolean) -> Unit = {},
    onTestSiren: (SirenTone) -> Unit,
    onTestNotification: () -> Unit,
    onTelegramTokenChange: (String) -> Unit,
    onTelegramChatIdChange: (String) -> Unit,
    onTestTelegram: () -> Unit,
    onToggle1m: (Boolean) -> Unit,
    onInput1m: (String) -> Unit,
    onToggle5m: (Boolean) -> Unit,
    onInput5m: (String) -> Unit,
    onToggle15m: (Boolean) -> Unit,
    onInput15m: (String) -> Unit,
    onToggleLiq: (Boolean) -> Unit,
    onInputLiq: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
        if (granted) {
            onToggleBackgroundService24x7(true)
            onTestNotification()
        }
    }

    val cfg = uiState.radarConfig

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("radar_alerts_tab_content"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Background Notifications, 24/7 ForegroundService, Wake Lock & Dual Siren Control Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("radar_notifications_sound_card"),
            shape = MaterialTheme.shapes.medium,
            color = TerminalSurface,
            border = BorderStroke(1.dp, TerminalBorder)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Radar status + 15m memory buffer badge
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
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = BybitAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Фоновый радар BTC (24/7)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    val mins = uiState.priceHistorySecondsCount / 60
                    val secs = uiState.priceHistorySecondsCount % 60
                    Text(
                        text = String.format(Locale.US, "Буфер %02d:%02d / 15:00", mins, secs),
                        style = MonoSmall,
                        color = if (uiState.priceHistorySecondsCount >= 60) BullEmerald else TextTertiary
                    )
                }

                // 24/7 Foreground Service Toggle ("Фоновый сервис 24/7 (в шторке Android)")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (uiState.backgroundService24x7Enabled) BullEmeraldContainer else TerminalBg)
                        .border(
                            0.8.dp,
                            if (uiState.backgroundService24x7Enabled) BullEmerald else TerminalBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (uiState.backgroundService24x7Enabled) BullEmerald else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.fgs_24x7_toggle_title),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                if (uiState.backgroundService24x7Enabled) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(BullEmerald.copy(alpha = 0.2f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.fgs_24x7_active_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = BullEmerald
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.fgs_24x7_toggle_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = uiState.backgroundService24x7Enabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleBackgroundService24x7(enabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TerminalBg,
                            checkedTrackColor = BullEmerald,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = TerminalSurfaceElevated,
                            uncheckedBorderColor = TerminalBorder
                        ),
                        modifier = Modifier.testTag("foreground_service_24x7_switch")
                    )
                }

                // Wake Lock Toggle ("Не гасить экран (Wake Lock)")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (uiState.keepScreenOn) BybitAmberContainer else TerminalBg)
                        .border(
                            0.5.dp,
                            if (uiState.keepScreenOn) BybitAmber else TerminalBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = if (uiState.keepScreenOn) BybitAmber else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.wakelock_toggle_title),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.wakelock_toggle_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = uiState.keepScreenOn,
                        onCheckedChange = onToggleKeepScreenOn,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TerminalBg,
                            checkedTrackColor = BybitAmber,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = TerminalSurfaceElevated,
                            uncheckedBorderColor = TerminalBorder
                        ),
                        modifier = Modifier.testTag("wakelock_switch")
                    )
                }

                // System Notification Permission button / active status
                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Button(
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BybitAmber,
                            contentColor = TerminalBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("allow_notifications_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.radar_notif_allow_btn),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(BullEmeraldContainer)
                            .border(0.5.dp, BullEmerald.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = BullEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.radar_notif_enabled_badge),
                                style = MaterialTheme.typography.bodySmall,
                                color = BullEmerald
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(TerminalBg)
                                .border(0.5.dp, BullEmerald.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                .clickable(onClick = onTestNotification)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("test_push_notification_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.radar_notif_test_btn),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BullEmerald
                            )
                        }
                    }
                }

                // Sound Toggle + Distinct Pump/Dump Siren Test Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (uiState.soundEnabled) BybitAmberContainer else TerminalBg)
                            .border(
                                1.dp,
                                if (uiState.soundEnabled) BybitAmber else TerminalBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable(onClick = onToggleSound)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("alert_sound_toggle_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.soundEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = stringResource(R.string.cd_sound_toggle),
                            tint = if (uiState.soundEnabled) BybitAmber else TextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (uiState.soundEnabled) {
                                stringResource(R.string.alert_sound_on)
                            } else {
                                stringResource(R.string.alert_sound_off)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.soundEnabled) BybitAmber else TextSecondary
                        )
                    }

                    // Test Pump Siren (ascending bright tone)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(BullEmeraldContainer)
                            .border(0.5.dp, BullEmerald.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { onTestSiren(SirenTone.PUMP_UP) }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("test_siren_up_btn"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.radar_sound_test_up),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BullEmerald
                        )
                    }

                    // Test Dump Siren (descending low tone)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(BearCoralContainer)
                            .border(0.5.dp, BearCoral.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { onTestSiren(SirenTone.DUMP_DOWN) }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("test_siren_down_btn"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.radar_sound_test_down),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BearCoral
                        )
                    }
                }
            }
        }

        // 2. 4 Independent Configurable Triggers Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("radar_triggers_config_card"),
            shape = MaterialTheme.shapes.medium,
            color = TerminalSurface,
            border = BorderStroke(1.dp, TerminalBorder)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Независимые триггеры радара",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    InfoTooltipBadge(
                        title = "Пороги радара и тревог",
                        explanation = stringResource(R.string.tooltip_radar_triggers),
                        testTag = "tooltip_radar_triggers_btn"
                    )
                }

                // Trigger 1: Fast impulse (1m, default 0.3%)
                RadarTriggerRow(
                    title = stringResource(R.string.radar_trigger_1m_title),
                    subtitle = stringResource(R.string.radar_trigger_1m_hint),
                    enabled = cfg.fastImpulse1mEnabled,
                    onToggle = onToggle1m,
                    thresholdInput = cfg.fastImpulse1mInput,
                    onThresholdInputChange = onInput1m,
                    unitSuffix = "%",
                    liveReadingText = TerminalFormatters.formatPercentSigned(uiState.change1mPercent),
                    liveReadingColor = signedMoveColor(uiState.change1mPercent),
                    progress = (abs(uiState.change1mPercent ?: 0.0) / cfg.fastImpulse1mThreshold)
                        .toFloat().coerceIn(0f, 1f),
                    isTriggered = uiState.isFastImpulse1mActive,
                    testTagPrefix = "trigger_1m"
                )

                // Trigger 2: News / Fed surge (5m, default 0.8%)
                RadarTriggerRow(
                    title = stringResource(R.string.radar_trigger_5m_title),
                    subtitle = stringResource(R.string.radar_trigger_5m_hint),
                    enabled = cfg.newsSurge5mEnabled,
                    onToggle = onToggle5m,
                    thresholdInput = cfg.newsSurge5mInput,
                    onThresholdInputChange = onInput5m,
                    unitSuffix = "%",
                    liveReadingText = TerminalFormatters.formatPercentSigned(uiState.change5mPercent),
                    liveReadingColor = signedMoveColor(uiState.change5mPercent),
                    progress = (abs(uiState.change5mPercent ?: 0.0) / cfg.newsSurge5mThreshold)
                        .toFloat().coerceIn(0f, 1f),
                    isTriggered = uiState.isNewsSurge5mActive,
                    testTagPrefix = "trigger_5m"
                )

                // Trigger 3: Major dump/pump (15m, default 1.5%)
                RadarTriggerRow(
                    title = stringResource(R.string.radar_trigger_15m_title),
                    subtitle = stringResource(R.string.radar_trigger_15m_hint),
                    enabled = cfg.majorMove15mEnabled,
                    onToggle = onToggle15m,
                    thresholdInput = cfg.majorMove15mInput,
                    onThresholdInputChange = onInput15m,
                    unitSuffix = "%",
                    liveReadingText = TerminalFormatters.formatPercentSigned(uiState.change15mPercent),
                    liveReadingColor = signedMoveColor(uiState.change15mPercent),
                    progress = (abs(uiState.change15mPercent ?: 0.0) / cfg.majorMove15mThreshold)
                        .toFloat().coerceIn(0f, 1f),
                    isTriggered = uiState.isMajorMove15mActive,
                    testTagPrefix = "trigger_15m"
                )

                // Trigger 4: Liquidations (1m, default $300,000)
                RadarTriggerRow(
                    title = stringResource(R.string.radar_trigger_liq_title),
                    subtitle = stringResource(R.string.radar_trigger_liq_hint),
                    enabled = cfg.liquidation1mEnabled,
                    onToggle = onToggleLiq,
                    thresholdInput = cfg.liquidation1mInput,
                    onThresholdInputChange = onInputLiq,
                    unitSuffix = "$",
                    liveReadingText = TerminalFormatters.formatUsdCompact(uiState.liq1mTotalUsd),
                    liveReadingColor = if (uiState.isLiquidationAlertActive) BearCoral else BybitAmber,
                    progress = (uiState.liq1mTotalUsd / cfg.liquidation1mThresholdUsd)
                        .toFloat().coerceIn(0f, 1f),
                    isTriggered = uiState.isLiquidationAlertActive,
                    inputWidthDp = 86,
                    testTagPrefix = "trigger_liq"
                )
            }
        }

        // 3. Optional Telegram Alert Duplication Card (Bot Token + Chat ID + "Тест в Telegram")
        TelegramAlertDuplicationCard(
            botToken = uiState.telegramBotToken,
            chatId = uiState.telegramChatId,
            isSending = uiState.isSendingTelegramTest,
            statusMessage = uiState.telegramStatusMessage,
            statusSuccess = uiState.telegramStatusSuccess,
            onBotTokenChange = onTelegramTokenChange,
            onChatIdChange = onTelegramChatIdChange,
            onTestTelegram = onTestTelegram
        )

        // 4. Session Alert Log with Automatic +2 Minute Follow-Up Outcome
        AlertHistoryJournalCard(
            history = uiState.alertHistory,
            onClear = onClearHistory
        )

        // 5. Android Background Battery Tip Card
        AndroidBatteryTipCard()
    }
}

@Composable
private fun TelegramAlertDuplicationCard(
    botToken: String,
    chatId: String,
    isSending: Boolean,
    statusMessage: String?,
    statusSuccess: Boolean,
    onBotTokenChange: (String) -> Unit,
    onChatIdChange: (String) -> Unit,
    onTestTelegram: () -> Unit
) {
    var showToken by remember { mutableStateOf(false) }
    val isReady = botToken.isNotBlank() && chatId.isNotBlank()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("telegram_alerts_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(BybitAmberContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = BybitAmber,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.tg_card_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.tg_card_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isReady) BullEmeraldContainer else TerminalBg)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isReady) "Активно" else "Опционально",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isReady) BullEmerald else TextTertiary
                    )
                }
            }

            // Bot Token field
            Text(
                text = stringResource(R.string.tg_bot_token_label),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            OutlinedTextField(
                value = botToken,
                onValueChange = onBotTokenChange,
                singleLine = true,
                textStyle = MonoSmall.copy(color = TextPrimary),
                placeholder = {
                    Text(
                        text = stringResource(R.string.tg_bot_token_placeholder),
                        style = MonoSmall,
                        color = TextTertiary
                    )
                },
                visualTransformation = if (showToken) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_api_key),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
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
                    .testTag("tg_bot_token_input")
            )

            // Chat ID field + "Тест в Telegram" button
            Text(
                text = stringResource(R.string.tg_chat_id_label),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = chatId,
                    onValueChange = onChatIdChange,
                    singleLine = true,
                    textStyle = MonoSmall.copy(color = TextPrimary),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.tg_chat_id_placeholder),
                            style = MonoSmall,
                            color = TextTertiary
                        )
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BybitAmber,
                        unfocusedBorderColor = TerminalBorder,
                        focusedContainerColor = TerminalBg,
                        unfocusedContainerColor = TerminalBg,
                        cursorColor = BybitAmber
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tg_chat_id_input")
                )

                Button(
                    onClick = onTestTelegram,
                    enabled = !isSending && isReady,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BybitAmber,
                        contentColor = TerminalBg,
                        disabledContainerColor = TerminalSurfaceElevated,
                        disabledContentColor = TextTertiary
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("tg_test_button")
                ) {
                    Text(
                        text = if (isSending) {
                            stringResource(R.string.tg_sending_btn)
                        } else {
                            stringResource(R.string.tg_test_btn)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                val statusCol = if (statusSuccess) BullEmerald else BearCoral
                val statusBg = if (statusSuccess) BullEmeraldContainer else BearCoralContainer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusBg)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusCol
                    )
                }
            }
        }
    }
}

@Composable
private fun AndroidBatteryTipCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("android_battery_tip_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, BybitAmber.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(BybitAmberContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = BybitAmber,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.android_battery_tip_title),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = BybitAmber
                )
                Text(
                    text = stringResource(R.string.android_battery_tip_body),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun RadarTriggerRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    thresholdInput: String,
    onThresholdInputChange: (String) -> Unit,
    unitSuffix: String,
    liveReadingText: String,
    liveReadingColor: Color,
    progress: Float,
    isTriggered: Boolean,
    testTagPrefix: String,
    inputWidthDp: Int = 60
) {
    val borderColor = when {
        isTriggered -> BybitAmber
        enabled -> TerminalBorder
        else -> TerminalGridLine
    }
    val rowBg = if (isTriggered) BybitAmberContainer else TerminalBg

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(rowBg)
            .border(if (isTriggered) 1.dp else 0.5.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) TextPrimary else TextTertiary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Compact editable threshold box
                Row(
                    modifier = Modifier
                        .width(inputWidthDp.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(TerminalSurfaceElevated)
                        .border(0.5.dp, TerminalBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    if (unitSuffix == "$") {
                        Text(text = "$", style = MonoSmall, color = BybitAmber)
                    }
                    BasicTextField(
                        value = thresholdInput,
                        onValueChange = onThresholdInputChange,
                        singleLine = true,
                        enabled = enabled,
                        textStyle = MonoSmall.copy(
                            color = if (enabled) TextPrimary else TextTertiary,
                            textAlign = TextAlign.End
                        ),
                        cursorBrush = SolidColor(BybitAmber),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${testTagPrefix}_input")
                    )
                    if (unitSuffix != "$") {
                        Text(text = unitSuffix, style = MonoSmall, color = BybitAmber)
                    }
                }

                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TerminalBg,
                        checkedTrackColor = BybitAmber,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = TerminalSurfaceElevated,
                        uncheckedBorderColor = TerminalBorder
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_switch")
                )
            }
        }

        // Live progress toward trigger threshold
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(
                progress = { if (enabled) progress else 0f },
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = if (isTriggered) BybitAmber else liveReadingColor,
                trackColor = TerminalSurfaceElevated
            )
            Text(
                text = liveReadingText,
                style = MonoSmall,
                color = if (enabled) liveReadingColor else TextTertiary
            )
        }
    }
}

@Composable
private fun AlertHistoryJournalCard(
    history: List<AlertHistoryItem>,
    onClear: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_history_card"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = BybitAmber,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.radar_history_title)} (${history.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                }

                if (history.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(TerminalSurfaceElevated)
                            .border(0.5.dp, TerminalBorder, RoundedCornerShape(4.dp))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("clear_alert_history_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.radar_clear_history),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = TerminalGridLine)

            if (history.isEmpty()) {
                Text(
                    text = stringResource(R.string.radar_history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    history.forEach { item ->
                        AlertJournalRow(item = item)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertJournalRow(item: AlertHistoryItem) {
    val (accent, bg, icon) = when (item.type) {
        AlertEventType.PRICE_SPIKE_UP -> Triple(BullEmerald, BullEmeraldContainer, Icons.Rounded.TrendingUp)
        AlertEventType.PRICE_SPIKE_DOWN -> Triple(BearCoral, BearCoralContainer, Icons.Rounded.TrendingDown)
        AlertEventType.LIQUIDATION_FLUSH -> Triple(BybitAmber, BybitAmberContainer, Icons.Rounded.LocalFireDepartment)
    }

    val outcomePct = item.outcome2mPercent
    val remainingSec = (((item.timestampMs + 120_000L) - System.currentTimeMillis()) / 1000L)
        .coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .background(TerminalBg)
            .border(0.5.dp, TerminalGridLine, RoundedCornerShape(5.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Column {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "${TerminalFormatters.formatTimeHms(item.timestampMs)} · ${item.reason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(bg)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = item.metricBadge,
                    style = MonoMetric,
                    color = accent
                )
            }
        }

        // Price at trigger + "+2 minutes outcome" row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(TerminalSurfaceElevated)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Цена входа: ${TerminalFormatters.formatPrice(item.priceAtTrigger)}",
                style = MonoSmall,
                color = TextSecondary
            )

            if (outcomePct != null && item.priceAfter2m != null) {
                val outColor = if (outcomePct >= 0.0) BullEmerald else BearCoral
                val arrow = if (outcomePct >= 0.0) "▲" else "▼"
                Text(
                    text = "${stringResource(R.string.radar_journal_2m_label)} $arrow ${TerminalFormatters.formatPercentSigned(outcomePct)} (${TerminalFormatters.formatPriceCompact(item.priceAfter2m)})",
                    style = MonoSmall,
                    fontWeight = FontWeight.Bold,
                    color = outColor
                )
            } else {
                val m = remainingSec / 60
                val s = remainingSec % 60
                Text(
                    text = String.format(Locale.US, "%s %dм %02dс…", stringResource(R.string.radar_journal_waiting), m, s),
                    style = MonoSmall,
                    color = TextTertiary
                )
            }
        }
    }
}

private fun signedMoveColor(pct: Double?): Color = when {
    pct == null -> TextSecondary
    pct > 0.0 -> BullEmerald
    pct < 0.0 -> BearCoral
    else -> TextSecondary
}

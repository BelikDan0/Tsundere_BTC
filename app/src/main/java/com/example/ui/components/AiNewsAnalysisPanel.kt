package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiChatMessage
import com.example.model.AiMarketAnalysis
import com.example.model.AiPanelUiState
import com.example.model.AiProvider
import com.example.model.AutoAnalysisInterval
import com.example.model.MarketSentiment
import com.example.model.NewsArticle
import com.example.ui.theme.AlertGold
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

@Composable
fun AiNewsAnalysisPanel(
    aiState: AiPanelUiState,
    onProviderSelect: (AiProvider) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onCustomBaseUrlChange: (String) -> Unit,
    onLoadModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onTestModel: () -> Unit,
    onManualNewsChange: (String) -> Unit,
    onRefreshNews: () -> Unit,
    onRunAnalysis: () -> Unit,
    onSelectAutoInterval: (AutoAnalysisInterval) -> Unit,
    onChatInputChange: (String) -> Unit,
    onSendChatQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_news_analysis_panel"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Tsundere Mascot Avatar (./mascot.png)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TsundereMascotAvatar(
                        size = 48.dp,
                        shape = RoundedCornerShape(12.dp),
                        borderWidth = 1.5.dp,
                        modifier = Modifier.testTag("ai_analyst_header_mascot")
                    )
                    Column {
                        Text(
                            text = "Tsundere BTC · ИИ-анализ рынка",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.ai_panel_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 1. Multi-Provider AI Settings Block (Provider + Key + Custom URL + Load Models + Model Selector + Universal Test)
            GeminiApiSettingsBlock(
                aiState = aiState,
                onProviderSelect = onProviderSelect,
                onApiKeyChange = onApiKeyChange,
                onCustomBaseUrlChange = onCustomBaseUrlChange,
                onLoadModels = onLoadModels,
                onSelectModel = onSelectModel,
                onTestModel = onTestModel
            )

            // 2. Optional manual urgent news input (Telegram / X)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.ai_manual_news_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = aiState.manualNewsInput,
                    onValueChange = onManualNewsChange,
                    minLines = 2,
                    maxLines = 4,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ai_manual_news_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                    trailingIcon = if (aiState.manualNewsInput.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { onManualNewsChange("") },
                                modifier = Modifier.testTag("clear_manual_news_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_clear_manual_news),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BybitAmber,
                        unfocusedBorderColor = TerminalBorder,
                        focusedContainerColor = TerminalBg,
                        unfocusedContainerColor = TerminalBg,
                        cursorColor = BybitAmber
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_news_input")
                )
            }

            // 3. Primary controls: Run Deep AI Analysis + Refresh News + Auto-analysis toggle
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRunAnalysis,
                        enabled = !aiState.isAnalyzing,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BybitAmber,
                            contentColor = TerminalBg,
                            disabledContainerColor = BybitAmberContainer,
                            disabledContentColor = BybitAmber
                        ),
                        modifier = Modifier
                            .weight(1.4f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("run_ai_analysis_btn")
                    ) {
                        if (aiState.isAnalyzing) {
                            CircularProgressIndicator(
                                color = BybitAmber,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.ai_analyzing_btn),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ai_run_analysis_btn),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onRefreshNews,
                        enabled = !aiState.isLoadingNews,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TerminalBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("refresh_news_btn")
                    ) {
                        if (aiState.isLoadingNews) {
                            CircularProgressIndicator(
                                color = TextSecondary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ai_refresh_news_btn),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Auto-analysis interval switcher + last analysis timestamp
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
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_auto_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AutoIntervalChip(
                            label = stringResource(R.string.ai_auto_off),
                            selected = aiState.autoInterval == AutoAnalysisInterval.OFF,
                            onClick = { onSelectAutoInterval(AutoAnalysisInterval.OFF) },
                            testTag = "auto_analysis_off"
                        )
                        AutoIntervalChip(
                            label = stringResource(R.string.ai_auto_15m),
                            selected = aiState.autoInterval == AutoAnalysisInterval.MIN_15,
                            onClick = { onSelectAutoInterval(AutoAnalysisInterval.MIN_15) },
                            testTag = "auto_analysis_15m"
                        )
                        AutoIntervalChip(
                            label = stringResource(R.string.ai_auto_30m),
                            selected = aiState.autoInterval == AutoAnalysisInterval.MIN_30,
                            onClick = { onSelectAutoInterval(AutoAnalysisInterval.MIN_30) },
                            testTag = "auto_analysis_30m"
                        )
                    }
                }

                if (aiState.lastAnalysisMs > 0L) {
                    Text(
                        text = "${stringResource(R.string.ai_last_analysis_prefix)} " +
                            "${TerminalFormatters.formatTimeHms(aiState.lastAnalysisMs)}" +
                            (aiState.analysis?.let { " · ${it.modelUsed}" } ?: ""),
                        style = MonoSmall,
                        color = TextTertiary
                    )
                }
            }

            // Analysis Error Callout
            aiState.analysisError?.let { err ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BearCoralContainer)
                        .border(1.dp, BearCoral.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(14.dp)
                        .testTag("ai_analysis_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = BearCoral,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = BearCoral
                    )
                }
            }

            // 4. Structured 4-block Deep AI Response (Timeframes, Walls/Liqs, News vs Noise, 2 Scenarios + Leverage Advice)
            aiState.analysis?.let { analysis ->
                AiAnalysisResultBlocks(analysis = analysis)
            }

            HorizontalDivider(color = TerminalGridLine)

            // 5. Interactive AI Market Chat ("Интерактивный чат с ИИ по текущему рынку")
            InteractiveAiMarketChatSection(
                aiState = aiState,
                onChatInputChange = onChatInputChange,
                onSendChatQuestion = onSendChatQuestion,
                onClearChat = onClearChat
            )

            HorizontalDivider(color = TerminalGridLine)

            // 6. Live Feed of 12-15 Latest Crypto News Articles from 4 Sources
            CryptoNewsFeedSection(
                articles = aiState.newsArticles,
                isLoading = aiState.isLoadingNews,
                sourcesSucceeded = aiState.newsSourcesSucceeded,
                totalSources = aiState.newsTotalSources,
                error = aiState.newsError,
                lastUpdatedMs = aiState.lastNewsUpdatedMs
            )
        }
    }
}

@Composable
private fun AutoIntervalChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) BybitAmberContainer else TerminalSurfaceElevated)
            .border(
                1.dp,
                if (selected) BybitAmber else TerminalBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) BybitAmber else TextSecondary
        )
    }
}

@Composable
private fun AiAnalysisResultBlocks(
    analysis: AiMarketAnalysis
) {
    val (badgeLabel, badgeColor, badgeBg) = when (analysis.sentiment) {
        MarketSentiment.POSITIVE -> Triple(
            stringResource(R.string.ai_sentiment_positive),
            BullEmerald,
            BullEmeraldContainer
        )
        MarketSentiment.NEGATIVE -> Triple(
            stringResource(R.string.ai_sentiment_negative),
            BearCoral,
            BearCoralContainer
        )
        MarketSentiment.NEUTRAL -> Triple(
            stringResource(R.string.ai_sentiment_neutral),
            AlertGold,
            BybitAmberContainer
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_analysis_result_blocks"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mascot Analyst Header Card next to AI Analysis results
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(TerminalSurfaceElevated)
                .border(1.dp, BybitAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(12.dp)
                .testTag("ai_analysis_mascot_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TsundereMascotAvatar(
                size = 54.dp,
                shape = CircleShape,
                borderWidth = 1.5.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Разбор рынка от Tsundere BTC",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = BybitAmber
                )
                Text(
                    text = "Модель: ${analysis.modelUsed} · Живой срез 5м/1ч/4ч, стакан и новости",
                    style = MonoSmall,
                    color = TextSecondary
                )
            }
        }

        // Block 1: Картина по таймфреймам (5м, 1ч, 4ч, RSI, EMA)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(TerminalBg)
                .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ai_block_timeframes),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .border(1.dp, badgeColor.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("ai_sentiment_badge")
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor
                    )
                }
            }
            Text(
                text = analysis.timeframePicture,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }

        // Block 2: Стены, деньги и ликвидации (стакан, CVD спот/фьючерсы, ликвидации 5м/15м)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(TerminalBg)
                .border(1.dp, TerminalBorder, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_block_walls_money),
                style = MaterialTheme.typography.titleSmall,
                color = BybitAmber
            )
            Text(
                text = analysis.wallsMoneyLiquidations,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }

        // Block 3: Разбор новостей (2-3 главные новости vs информационный шум)
        if (analysis.keyNews.isNotEmpty() || analysis.newsNoiseSummary.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalBg)
                    .border(1.dp, TerminalBorder, RoundedCornerShape(12.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_block_key_news),
                    style = MaterialTheme.typography.titleSmall,
                    color = BybitAmber
                )
                analysis.keyNews.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TerminalSurfaceElevated)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(BybitAmberContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MonoSmall,
                                color = BybitAmber
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.headline,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            if (item.impact.isNotBlank()) {
                                Text(
                                    text = item.impact,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
                if (analysis.newsNoiseSummary.isNotBlank()) {
                    Text(
                        text = analysis.newsNoiseSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Block 4: Два конкретных сценария (что бы сделал опытный трейдер) + Рекомендация по плечу и риску
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_block_scenarios),
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            ScenarioBox(
                title = stringResource(R.string.ai_scenario_up),
                body = analysis.bullishScenario,
                isUp = true
            )
            ScenarioBox(
                title = stringResource(R.string.ai_scenario_down),
                body = analysis.bearishScenario,
                isUp = false
            )
            if (analysis.leverageAndRiskAdvice.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BybitAmberContainer)
                        .border(1.dp, BybitAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                        .testTag("ai_leverage_advice_box"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = BybitAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_block_leverage_advice),
                            style = MaterialTheme.typography.titleSmall,
                            color = BybitAmber
                        )
                    }
                    Text(
                        text = analysis.leverageAndRiskAdvice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ScenarioBox(
    title: String,
    body: String,
    isUp: Boolean
) {
    val accent = if (isUp) BullEmerald else BearCoral
    val bg = if (isUp) BullEmeraldContainer else BearCoralContainer
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isUp) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = accent
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
    }
}

@Composable
private fun InteractiveAiMarketChatSection(
    aiState: AiPanelUiState,
    onChatInputChange: (String) -> Unit,
    onSendChatQuestion: (String) -> Unit,
    onClearChat: () -> Unit
) {
    val quickQuestions = listOf(
        stringResource(R.string.ai_quick_q1),
        stringResource(R.string.ai_quick_q2),
        stringResource(R.string.ai_quick_q3),
        stringResource(R.string.ai_quick_q4)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalBg)
            .border(1.dp, TerminalBorder, RoundedCornerShape(12.dp))
            .padding(16.dp)
            .testTag("ai_interactive_chat_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Clear chat button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                TsundereMascotAvatar(
                    size = 40.dp,
                    shape = CircleShape,
                    borderWidth = 1.2.dp,
                    modifier = Modifier.testTag("ai_chat_header_mascot")
                )
                Column {
                    Text(
                        text = stringResource(R.string.ai_chat_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.ai_chat_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            if (aiState.chatMessages.isNotEmpty()) {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("clear_ai_chat_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.ai_chat_clear_btn),
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 4 Quick Question Buttons in 1 click
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickQuestions.forEachIndexed { idx, question ->
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TerminalSurfaceElevated)
                            .border(1.dp, BybitAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable(enabled = !aiState.isChatLoading) {
                                onSendChatQuestion(question)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("ai_quick_question_${idx + 1}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = question,
                            style = MaterialTheme.typography.labelMedium,
                            color = BybitAmber
                        )
                    }
                }
            }
        }

        // Chat Message History
        if (aiState.chatMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerminalSurfaceElevated)
                    .padding(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_chat_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                aiState.chatMessages.forEach { msg ->
                    ChatMessageBubble(msg = msg)
                }
            }
        }

        if (aiState.isChatLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    color = BybitAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.ai_chat_sending),
                    style = MaterialTheme.typography.bodySmall,
                    color = BybitAmber
                )
            }
        }

        // Chat Error Callout
        aiState.chatError?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BearCoralContainer)
                    .border(1.dp, BearCoral.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(12.dp)
                    .testTag("ai_chat_error_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = BearCoral,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = BearCoral
                )
            }
        }

        // Input Field + «Спросить» button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = aiState.chatInput,
                onValueChange = onChatInputChange,
                minLines = 1,
                maxLines = 3,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ai_chat_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BybitAmber,
                    unfocusedBorderColor = TerminalBorder,
                    focusedContainerColor = TerminalSurface,
                    unfocusedContainerColor = TerminalSurface,
                    cursorColor = BybitAmber
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_chat_input_field")
            )

            Button(
                onClick = { onSendChatQuestion(aiState.chatInput) },
                enabled = !aiState.isChatLoading && aiState.chatInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BybitAmber,
                    contentColor = TerminalBg,
                    disabledContainerColor = BybitAmberContainer,
                    disabledContentColor = BybitAmber.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("ai_chat_send_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.ai_chat_ask_btn),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.ai_chat_ask_btn),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    msg: AiChatMessage
) {
    val bg = if (msg.isUser) BybitAmberContainer else TerminalSurfaceElevated
    val border = if (msg.isUser) BybitAmber.copy(alpha = 0.5f) else TerminalBorder
    val roleLabel = if (msg.isUser) "Вы" else "Tsundere BTC · ИИ-аналитик"
    val roleColor = if (msg.isUser) BybitAmber else BullEmerald

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (!msg.isUser) {
            TsundereMascotAvatar(
                size = 38.dp,
                shape = CircleShape,
                borderWidth = 1.2.dp,
                modifier = Modifier.testTag("ai_chat_message_mascot_avatar")
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = roleLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = roleColor
                )
                val priceSuffix = if (msg.livePriceAtAsk > 0.0) {
                    " · BTC ${TerminalFormatters.formatUsdWhole(msg.livePriceAtAsk)}"
                } else ""
                Text(
                    text = "${TerminalFormatters.formatTimeHms(msg.timestampMs)}$priceSuffix",
                    style = MonoSmall,
                    color = TextTertiary
                )
            }
            Text(
                text = msg.text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun CryptoNewsFeedSection(
    articles: List<NewsArticle>,
    isLoading: Boolean,
    sourcesSucceeded: Int,
    totalSources: Int,
    error: String?,
    lastUpdatedMs: Long
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("crypto_news_feed_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                    imageVector = Icons.Rounded.Newspaper,
                    contentDescription = null,
                    tint = BybitAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.ai_news_feed_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }
            if (lastUpdatedMs > 0L) {
                Text(
                    text = "${articles.size} шт · $sourcesSucceeded/$totalSources · ${TerminalFormatters.formatTimeHms(lastUpdatedMs)}",
                    style = MonoSmall,
                    color = TextTertiary
                )
            }
        }

        when {
            isLoading && articles.isEmpty() -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = BybitAmber,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ai_news_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            error != null && articles.isEmpty() -> {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = BearCoral,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            articles.isEmpty() -> {
                Text(
                    text = stringResource(R.string.ai_news_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    articles.forEach { article ->
                        NewsArticleRow(
                            article = article,
                            onOpen = {
                                val parsed = runCatching { Uri.parse(article.url) }.getOrNull()
                                val scheme = parsed?.scheme?.lowercase()
                                if (parsed != null && (scheme == "https" || scheme == "http")) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, parsed))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsArticleRow(
    article: NewsArticle,
    onOpen: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalSurfaceElevated)
            .border(1.dp, TerminalGridLine, RoundedCornerShape(10.dp))
            .clickable(enabled = article.url.isNotBlank(), onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = article.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (article.summary.isNotBlank()) {
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(TerminalBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = article.source,
                        style = MonoSmall,
                        color = BybitAmber
                    )
                }
                Text(
                    text = formatRelativeNewsTime(article.publishedAtMs),
                    style = MonoSmall,
                    color = TextTertiary
                )
            }
        }

        if (article.url.isNotBlank()) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = stringResource(R.string.cd_open_article),
                tint = TextTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatRelativeNewsTime(publishedAtMs: Long): String {
    val diffMs = (System.currentTimeMillis() - publishedAtMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = minutes / 60L
    return when {
        minutes < 2 -> "только что"
        minutes < 60 -> "$minutes мин назад"
        hours < 24 -> "$hours ч назад"
        else -> TerminalFormatters.formatTimeHms(publishedAtMs)
    }
}

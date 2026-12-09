package com.example.ui.screen

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AiPanelUiState
import com.example.model.AutoAnalysisInterval
import com.example.model.TerminalTab
import com.example.model.TerminalUiState
import com.example.ui.components.AiNewsAnalysisPanel
import com.example.ui.components.GuideTabContent
import com.example.ui.components.LeverageComparisonCard
import com.example.ui.components.LiveCandlestickChartCard
import com.example.ui.components.OrderBookWallsCard
import com.example.ui.components.PlainWordsInsightsSection
import com.example.ui.components.RadarAndAlertsTabContent
import com.example.ui.components.RiskCalculatorCard
import com.example.ui.components.TerminalTopHeader
import com.example.ui.components.TradingViewMacroTape
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BybitAmber
import com.example.ui.theme.BybitAmberContainer
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.TerminalFormatters
import com.example.viewmodel.AiAnalysisViewModel
import com.example.viewmodel.TerminalViewModel
import kotlinx.coroutines.delay

@Composable
fun TerminalScreen(
    viewModel: TerminalViewModel,
    aiViewModel: AiAnalysisViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(TerminalTab.CHART) }
    var isHeaderHiddenInLandscape by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Immediately refresh Bybit snapshot & verify WebSocket liveness on ON_RESUME
    // when returning from Chrome/browser or another app on Xiaomi MIUI/HyperOS
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Screen Wake Lock ("Не гасить экран (Wake Lock)") so phone never sleeps while watching chart
    DisposableEffect(uiState.keepScreenOn) {
        val activity = context as? Activity
        if (uiState.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Live BTC price in Android window / task title ("$97,450 ▲ BTC Radar")
    LaunchedEffect(Unit) {
        val activity = context as? Activity ?: return@LaunchedEffect
        while (true) {
            val s = viewModel.uiState.value
            if (s.lastPrice > 0.0) {
                val arrow = if (s.lastPrice >= s.previousPrice) "▲" else "▼"
                val formatted = TerminalFormatters.formatUsdWhole(s.lastPrice)
                val liveTitle = "$formatted $arrow Tsundere BTC"
                activity.title = liveTitle
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching {
                        activity.setTaskDescription(
                            ActivityManager.TaskDescription.Builder()
                                .setLabel(liveTitle)
                                .build()
                        )
                    }
                }
            }
            delay(2000L)
        }
    }

    // Return to Chart tab on system back press from secondary tabs
    BackHandler(enabled = selectedTab != TerminalTab.CHART) {
        selectedTab = TerminalTab.CHART
    }

    // Background scheduled auto-analysis timer (runs regardless of active tab)
    LaunchedEffect(aiState.autoInterval, aiState.selectedProvider, aiState.apiKey, aiState.selectedModel) {
        val interval = aiState.autoInterval
        if (interval != AutoAnalysisInterval.OFF && aiState.hasEffectiveKey) {
            val intervalMs = interval.minutes * 60_000L
            while (true) {
                delay(intervalMs)
                aiViewModel.runAiAnalysis(viewModel.uiState.value)
            }
        }
    }

    val baseDensity = LocalDensity.current
    val effectiveDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale * if (uiState.isLargeUiScale) 1.15f else 1.0f
    )

    CompositionLocalProvider(LocalDensity provides effectiveDensity) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = TerminalBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(TerminalBg)
                    .statusBarsPadding()
            ) {
                // Distinguish true wide tablet/desktop from a phone rotated horizontally!
                val isCompactLandscape = maxHeight < 500.dp
                val isTrueWideTabletOrDesktop = maxWidth >= 768.dp && !isCompactLandscape
                val viewportHeight = maxHeight

                // Reset fullscreen header hide when rotating back to portrait
                LaunchedEffect(isCompactLandscape) {
                    if (!isCompactLandscape) {
                        isHeaderHiddenInLandscape = false
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // 1. Top Header:
                        // - In portrait/desktop: full 2-row sticky header (non-wrapping price on narrow Xiaomi)
                        // - In horizontal phone landscape: ultra-slim 1-row 38.dp bar with inline tabs (or hidden if user tapped "Весь экран")
                        if (!isCompactLandscape || !isHeaderHiddenInLandscape) {
                            TerminalTopHeader(
                                uiState = uiState,
                                onReconnect = viewModel::reconnectSockets,
                                onToggleUiScale = viewModel::toggleUiScale,
                                onOpenGuide = { selectedTab = TerminalTab.GUIDE },
                                isGuideActive = selectedTab == TerminalTab.GUIDE,
                                isCompactLandscape = isCompactLandscape,
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it },
                                onHideHeaderInLandscape = { isHeaderHiddenInLandscape = true }
                            )
                        }

                        // 2. Native Compose Macro Ticker Tape (hidden in landscape phone mode to give 100% height to chart)
                        if (!isCompactLandscape) {
                            TradingViewMacroTape(
                                liveBtcPrice = uiState.lastPrice,
                                liveBtcPct = uiState.price24hPercent
                            )
                        }

                        // 3. Top Tab Bar only on tall wide screens (tablets/desktop); in landscape phone mode tabs are inline in the 38.dp top bar
                        if (isTrueWideTabletOrDesktop) {
                            TerminalTabBar(
                                selectedTab = selectedTab,
                                hasActiveAlert = uiState.hasAnyActiveAlert,
                                onSelectTab = { selectedTab = it }
                            )
                        }

                        // 4. Active Tab Viewport (WebSocket stays live in ViewModel across all tabs)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (selectedTab) {
                                TerminalTab.CHART -> ChartTabView(
                                    uiState = uiState,
                                    isWide = isTrueWideTabletOrDesktop,
                                    isCompactLandscape = isCompactLandscape,
                                    isHeaderHidden = isHeaderHiddenInLandscape,
                                    viewportHeight = viewportHeight,
                                    viewModel = viewModel
                                )
                                TerminalTab.RADAR -> RadarTabView(
                                    uiState = uiState,
                                    isWide = isTrueWideTabletOrDesktop,
                                    viewModel = viewModel
                                )
                                TerminalTab.NEWS_AI -> NewsAiTabView(
                                    aiState = aiState,
                                    isWide = isTrueWideTabletOrDesktop,
                                    viewModel = viewModel,
                                    aiViewModel = aiViewModel
                                )
                                TerminalTab.RISK -> RiskTabView(
                                    uiState = uiState,
                                    isWide = isTrueWideTabletOrDesktop,
                                    viewModel = viewModel
                                )
                                TerminalTab.GUIDE -> GuideTabView(
                                    isWide = isTrueWideTabletOrDesktop,
                                    onNavigateToTab = { selectedTab = it }
                                )
                            }
                        }

                        // 5. Mobile Bottom Navigation Bar only in portrait phone mode (!isTrueWideTabletOrDesktop && !isCompactLandscape)
                        if (!isTrueWideTabletOrDesktop && !isCompactLandscape) {
                            TerminalBottomNavBar(
                                selectedTab = selectedTab,
                                hasActiveAlert = uiState.hasAnyActiveAlert,
                                onSelectTab = { selectedTab = it }
                            )
                        }
                    }

                    // Floating mini pill in landscape full-screen mode to restore the slim top bar
                    if (isCompactLandscape && isHeaderHiddenInLandscape) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(TerminalSurfaceElevated.copy(alpha = 0.92f))
                                .border(1.dp, BybitAmber.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                                .clickable { isHeaderHiddenInLandscape = false }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("restore_landscape_header_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = TerminalFormatters.formatPriceCompact(uiState.lastPrice),
                                style = MonoSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.lastPrice >= uiState.previousPrice) BullEmerald else BearCoral
                            )
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Показать шапку",
                                tint = BybitAmber,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Меню",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BybitAmber
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalBottomNavBar(
    selectedTab: TerminalTab,
    hasActiveAlert: Boolean,
    onSelectTab: (TerminalTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TerminalSurface)
            .navigationBarsPadding()
            .testTag("terminal_bottom_nav_bar")
    ) {
        HorizontalDivider(thickness = 1.dp, color = TerminalBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val icon: ImageVector = when (tab) {
                    TerminalTab.CHART -> Icons.Rounded.CandlestickChart
                    TerminalTab.RADAR -> Icons.Rounded.Radar
                    TerminalTab.NEWS_AI -> Icons.Rounded.AutoAwesome
                    TerminalTab.RISK -> Icons.Rounded.Calculate
                    TerminalTab.GUIDE -> Icons.AutoMirrored.Rounded.HelpOutline
                }
                val shortLabelRes = when (tab) {
                    TerminalTab.CHART -> R.string.tab_chart
                    TerminalTab.RADAR -> R.string.tab_radar_short
                    TerminalTab.NEWS_AI -> R.string.tab_news_ai
                    TerminalTab.RISK -> R.string.tab_risk_short
                    TerminalTab.GUIDE -> R.string.tab_guide
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 4.dp)
                        .testTag("bottom_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        Icon(
                            imageVector = icon,
                            contentDescription = stringResource(shortLabelRes),
                            tint = if (isSelected) BybitAmber else TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                        if (tab == TerminalTab.RADAR && hasActiveAlert) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(BearCoral)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(shortLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) BybitAmber else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalTabBar(
    selectedTab: TerminalTab,
    hasActiveAlert: Boolean,
    onSelectTab: (TerminalTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TerminalSurface)
            .testTag("terminal_tab_bar")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val icon: ImageVector = when (tab) {
                    TerminalTab.CHART -> Icons.Rounded.CandlestickChart
                    TerminalTab.RADAR -> Icons.Rounded.Radar
                    TerminalTab.NEWS_AI -> Icons.Rounded.AutoAwesome
                    TerminalTab.RISK -> Icons.Rounded.Calculate
                    TerminalTab.GUIDE -> Icons.AutoMirrored.Rounded.HelpOutline
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .clickable { onSelectTab(tab) }
                        .testTag("tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Box {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) BybitAmber else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            if (tab == TerminalTab.RADAR && hasActiveAlert) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(BearCoral)
                                        .align(Alignment.TopEnd)
                                )
                            }
                        }
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    // Sharp Bybit yellow active underline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(2.dp)
                            .background(if (isSelected) BybitAmber else TerminalSurface)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = TerminalBorder)
    }
}

@Composable
private fun ChartTabView(
    uiState: TerminalUiState,
    isWide: Boolean,
    isCompactLandscape: Boolean,
    isHeaderHidden: Boolean,
    viewportHeight: Dp,
    viewModel: TerminalViewModel
) {
    // In horizontal phone landscape, give the chart a tailored height that fits the screen cleanly
    val targetChartHeight = when {
        isCompactLandscape -> {
            val chromeAllowance = if (isHeaderHidden) 95.dp else 130.dp
            (viewportHeight - chromeAllowance).coerceIn(210.dp, 380.dp)
        }
        isWide -> (viewportHeight * 0.68f).coerceAtLeast(520.dp)
        else -> (viewportHeight * 0.62f).coerceAtLeast(400.dp)
    }

    if (isWide) {
        val rightScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Main full-width chart pane (~68%)
            Column(
                modifier = Modifier
                    .weight(0.68f)
                    .verticalScroll(rememberScrollState())
            ) {
                LiveCandlestickChartCard(
                    candles = uiState.candles,
                    lastPrice = uiState.lastPrice,
                    selectedInterval = uiState.selectedInterval,
                    isLoadingKlines = uiState.isLoadingKlines,
                    onSelectInterval = viewModel::selectInterval,
                    chartHeight = targetChartHeight
                )
            }
            // Narrow right live column (~32%): Orderbook Walls + Spot vs Futures + Live Liquidations + Crowd Skew
            Column(
                modifier = Modifier
                    .weight(0.32f)
                    .verticalScroll(rightScroll),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OrderBookWallsCard(
                    walls = uiState.orderBookWalls,
                    lastPrice = uiState.lastPrice
                )
                PlainWordsInsightsSection(uiState = uiState)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (isCompactLandscape) 6.dp else 10.dp,
                    vertical = if (isCompactLandscape) 4.dp else 10.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveCandlestickChartCard(
                candles = uiState.candles,
                lastPrice = uiState.lastPrice,
                selectedInterval = uiState.selectedInterval,
                isLoadingKlines = uiState.isLoadingKlines,
                onSelectInterval = viewModel::selectInterval,
                chartHeight = targetChartHeight
            )
            OrderBookWallsCard(
                walls = uiState.orderBookWalls,
                lastPrice = uiState.lastPrice
            )
            PlainWordsInsightsSection(uiState = uiState)
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RadarTabView(
    uiState: TerminalUiState,
    isWide: Boolean,
    viewModel: TerminalViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .then(if (isWide) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        RadarAndAlertsTabContent(
            uiState = uiState,
            onToggleSound = viewModel::toggleSound,
            onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
            onToggleBackgroundService24x7 = viewModel::toggleBackgroundService24x7,
            onTestSiren = viewModel::playTestSiren,
            onTestNotification = viewModel::sendTestNotification,
            onTelegramTokenChange = viewModel::updateTelegramBotToken,
            onTelegramChatIdChange = viewModel::updateTelegramChatId,
            onTestTelegram = viewModel::sendTelegramTestAlert,
            onToggle1m = viewModel::toggleFastImpulse1m,
            onInput1m = viewModel::updateFastImpulse1mInput,
            onToggle5m = viewModel::toggleNewsSurge5m,
            onInput5m = viewModel::updateNewsSurge5mInput,
            onToggle15m = viewModel::toggleMajorMove15m,
            onInput15m = viewModel::updateMajorMove15mInput,
            onToggleLiq = viewModel::toggleLiquidation1m,
            onInputLiq = viewModel::updateLiquidation1mInput,
            onClearHistory = viewModel::clearAlertHistory
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun NewsAiTabView(
    aiState: AiPanelUiState,
    isWide: Boolean,
    viewModel: TerminalViewModel,
    aiViewModel: AiAnalysisViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .then(if (isWide) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        AiNewsAnalysisPanel(
            aiState = aiState,
            onProviderSelect = aiViewModel::onProviderSelected,
            onApiKeyChange = aiViewModel::onApiKeyChange,
            onCustomBaseUrlChange = aiViewModel::onCustomBaseUrlChange,
            onLoadModels = aiViewModel::loadAvailableModels,
            onSelectModel = aiViewModel::onModelSelected,
            onTestModel = aiViewModel::testSelectedModel,
            onManualNewsChange = aiViewModel::onManualNewsChange,
            onRefreshNews = aiViewModel::refreshNews,
            onRunAnalysis = { aiViewModel.runAiAnalysis(viewModel.uiState.value) },
            onSelectAutoInterval = aiViewModel::setAutoInterval,
            onChatInputChange = aiViewModel::onChatInputChange,
            onSendChatQuestion = { q -> aiViewModel.sendChatQuestion(q, viewModel.uiState.value) },
            onClearChat = aiViewModel::clearChatHistory
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun RiskTabView(
    uiState: TerminalUiState,
    isWide: Boolean,
    viewModel: TerminalViewModel
) {
    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .verticalScroll(rememberScrollState())
            ) {
                RiskCalculatorCard(
                    calcState = uiState.riskCalculator,
                    result = uiState.riskResult,
                    currentPrice = uiState.lastPrice,
                    onMarginChange = viewModel::updateCalcMargin,
                    onLeverageSelect = viewModel::updateCalcLeverage,
                    onDirectionSelect = viewModel::updateCalcDirection,
                    onEntryPriceChange = viewModel::updateCalcEntryPrice,
                    onSyncEntryToLive = viewModel::syncCalcEntryToLivePrice,
                    onTargetPriceChange = viewModel::updateCalcTargetPrice,
                    onApplyTargetPercent = viewModel::applyTargetPercentPreset
                )
            }
            Column(
                modifier = Modifier
                    .weight(0.55f)
                    .verticalScroll(rememberScrollState())
            ) {
                LeverageComparisonCard(
                    rows = uiState.leverageComparison,
                    selectedLeverage = uiState.riskCalculator.leverage,
                    marginUsd = uiState.riskCalculator.marginUsd,
                    direction = uiState.riskCalculator.direction,
                    entryPrice = uiState.riskResult.entryPrice,
                    targetPrice = uiState.riskResult.targetPrice,
                    onSelectLeverage = viewModel::updateCalcLeverage
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RiskCalculatorCard(
                calcState = uiState.riskCalculator,
                result = uiState.riskResult,
                currentPrice = uiState.lastPrice,
                onMarginChange = viewModel::updateCalcMargin,
                onLeverageSelect = viewModel::updateCalcLeverage,
                onDirectionSelect = viewModel::updateCalcDirection,
                onEntryPriceChange = viewModel::updateCalcEntryPrice,
                onSyncEntryToLive = viewModel::syncCalcEntryToLivePrice,
                onTargetPriceChange = viewModel::updateCalcTargetPrice,
                onApplyTargetPercent = viewModel::applyTargetPercentPreset
            )
            LeverageComparisonCard(
                rows = uiState.leverageComparison,
                selectedLeverage = uiState.riskCalculator.leverage,
                marginUsd = uiState.riskCalculator.marginUsd,
                direction = uiState.riskCalculator.direction,
                entryPrice = uiState.riskResult.entryPrice,
                targetPrice = uiState.riskResult.targetPrice,
                onSelectLeverage = viewModel::updateCalcLeverage
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun GuideTabView(
    isWide: Boolean,
    onNavigateToTab: (TerminalTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .then(if (isWide) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        GuideTabContent(
            isWide = isWide,
            onNavigateToTab = onNavigateToTab
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
}

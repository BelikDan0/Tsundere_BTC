package com.example.ui.components

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TerminalTab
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
import com.example.ui.theme.TerminalGridLine
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

private const val PREFS_GUIDE = "btc_pulse_guide_checklist"

@Composable
fun GuideTabContent(
    isWide: Boolean,
    onNavigateToTab: (TerminalTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("guide_tab_content"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Welcome Card with Tsundere Mascot (./mascot.png)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("guide_welcome_mascot_card"),
            shape = MaterialTheme.shapes.medium,
            color = TerminalSurface,
            border = BorderStroke(1.dp, BybitAmber.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TsundereMascotAvatar(
                    size = 76.dp,
                    shape = RoundedCornerShape(14.dp),
                    borderWidth = 1.5.dp,
                    modifier = Modifier.testTag("guide_welcome_mascot_image")
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(BybitAmberContainer)
                                .border(1.dp, BybitAmber.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Tsundere BTC",
                                style = MonoSmall,
                                fontWeight = FontWeight.Bold,
                                color = BybitAmber
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.guide_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.guide_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // 1. БЛОК «БЫСТРЫЙ СТАРТ ЗА 4 ШАГА»
        QuickStartFourStepsSection(
            isWide = isWide,
            onNavigateToTab = onNavigateToTab
        )

        // 2. БЛОК «ЧТО ЗА ЧТО ОТВЕЧАЕТ (СЛОВАРЬ БЕЗ ЗАУМНЫХ СЛОВ)»
        PlainLanguageDictionarySection(isWide = isWide)

        // 3. ИНТЕРАКТИВНЫЙ «ЧЕК-ЛИСТ ПЕРЕД ВХОДОМ В СДЕЛКУ»
        InteractivePreTradeChecklistSection()

        // 4. БЛОК «СВОЯ ИКОНКА И МАСКОТ (БЕЗ ПЕРЕСБОРКИ)»
        CustomBrandingPersonalizationSection(isWide = isWide)
    }
}

@Composable
private fun QuickStartFourStepsSection(
    isWide: Boolean,
    onNavigateToTab: (TerminalTab) -> Unit
) {
    val steps = listOf(
        QuickStepData(
            number = 1,
            title = "Открой «Новости и ИИ» и подключи Gemini",
            body = "Открой вкладку «Новости и ИИ», вставь свой бесплатный API-ключ Gemini, нажми «Проверить ключ и загрузить модели» и выбери рабочую модель (например, gemini-2.5-flash).",
            actionLabel = "Открыть «Новости и ИИ»",
            targetTab = TerminalTab.NEWS_AI,
            accent = BybitAmber
        ),
        QuickStepData(
            number = 2,
            title = "Запусти «Глубокий ИИ-анализ» рынка",
            body = "Нажми «Глубокий ИИ-анализ», чтобы понять общий фон дня, картину на 5м/1ч/4ч и главные уровни — куда цена вероятнее всего пойдёт и где ставить стоп-лосс.",
            actionLabel = "Перейти к ИИ-анализу",
            targetTab = TerminalTab.NEWS_AI,
            accent = BullEmerald
        ),
        QuickStepData(
            number = 3,
            title = "Проверь «График», стакан и ликвидации",
            body = "Перейди на «График» (смотри 5м для общей картины и 5с/10с для точного момента входа) и обязательно проверь «Стены в стакане» + ленту ликвидаций.",
            actionLabel = "Открыть «График»",
            targetTab = TerminalTab.CHART,
            accent = BybitAmber
        ),
        QuickStepData(
            number = 4,
            title = "Рассчитай риск и комиссию перед входом",
            body = "Перед сделкой на Bybit вбей свою сумму и плечо во вкладке «Плечи и риск», чтобы заранее увидеть комиссию биржи и точную цену полного обнуления.",
            actionLabel = "Открыть «Плечи и риск»",
            targetTab = TerminalTab.RISK,
            accent = BearCoral
        )
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("guide_quickstart_section"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.guide_quickstart_title),
                style = MaterialTheme.typography.titleMedium,
                color = BybitAmber
            )

            if (isWide) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickStepCard(
                            step = steps[0],
                            onAction = { onNavigateToTab(steps[0].targetTab) },
                            modifier = Modifier.weight(1f)
                        )
                        QuickStepCard(
                            step = steps[1],
                            onAction = { onNavigateToTab(steps[1].targetTab) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickStepCard(
                            step = steps[2],
                            onAction = { onNavigateToTab(steps[2].targetTab) },
                            modifier = Modifier.weight(1f)
                        )
                        QuickStepCard(
                            step = steps[3],
                            onAction = { onNavigateToTab(steps[3].targetTab) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    steps.forEach { step ->
                        QuickStepCard(
                            step = step,
                            onAction = { onNavigateToTab(step.targetTab) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private data class QuickStepData(
    val number: Int,
    val title: String,
    val body: String,
    val actionLabel: String,
    val targetTab: TerminalTab,
    val accent: Color
)

@Composable
private fun QuickStepCard(
    step: QuickStepData,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalBg)
            .border(1.dp, step.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp)
            .testTag("guide_step_card_${step.number}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(step.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${step.number}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    color = TerminalBg
                )
            }
            Text(
                text = "Шаг ${step.number}: ${step.title}",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
        }

        Text(
            text = step.body,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TerminalSurfaceElevated)
                .border(1.dp, step.accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("guide_step_action_${step.number}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = step.actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = step.accent
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = step.accent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun PlainLanguageDictionarySection(isWide: Boolean) {
    val items = listOf(
        DictCardData(
            icon = Icons.Rounded.Schedule,
            accent = BybitAmber,
            title = "Таймфреймы (1с–1н)",
            badge = "Секунды vs Часы",
            body = "Секундные свечи (1с, 5с, 10с) нужны как микроскоп — чтобы поймать точный момент входа секунда в секунду и не зайти на самом пике. Минутные и часовые (5м, 1ч, 4ч) показывают главную дорогу: куда вообще едет рынок сегодня."
        ),
        DictCardData(
            icon = Icons.Rounded.LocalFireDepartment,
            accent = BearCoral,
            title = "«Кого сейчас выбивает» (ликвидации)",
            badge = "Топливо для отскока",
            body = "Когда цена резко идёт против толпы, биржа принудительно сжигает чужие сделки с плечом. Когда массово сгорают ставки вверх или вниз — после такого «смыва» давление заканчивается, и цена очень часто резко отскакивает обратно."
        ),
        DictCardData(
            icon = Icons.Rounded.Layers,
            accent = BullEmerald,
            title = "«Стены в стакане»",
            badge = "Пол и потолок цены",
            body = "Крупные заявки богатых игроков в стакане Bybit. Зелёные заявки на покупку снизу работают как «бетонный пол», от которого цена может оттолкнуться вверх, а красные заявки на продажу сверху — как «потолок», в который цена часто упирается."
        ),
        DictCardData(
            icon = Icons.Rounded.ShoppingBag,
            accent = BullEmerald,
            title = "«Спот против фьючерсов»",
            badge = "Реальные деньги vs Плечи",
            body = "Фьючерсы — это быстрые ставки с плечом, а спот — покупка настоящего биткоина без плеча. Если на фьючерсах панически продают, а на обычном споте молча выкупают просадку — это сильный знак скорого отскока вверх."
        ),
        DictCardData(
            icon = Icons.Rounded.Radar,
            accent = BybitAmber,
            title = "«Радар и тревоги»",
            badge = "0.3% · 0.8% · 1.5%",
            body = "0.3% за 1м — ранний импульс; 0.8% за 5м — новостной рывок (например, решение ФРС); 1.5% за 15м — сильный обвал или памп. На Android нажмите «Разрешить уведомления» и отключите экономию батареи, а на ПК включите уведомления браузера и тумблер «Не гасить экран»."
        ),
        DictCardData(
            icon = Icons.Rounded.Calculate,
            accent = BearCoral,
            title = "«Плечо и комиссия»",
            badge = "Почему 100x опасно",
            body = "При плече 100x ваша позиция в 100 раз больше депозита: обычный чих цены на 0.5–0.6% против вас полностью обнуляет сделку, а рыночная комиссия Bybit (0.11% за вход+выход) сразу забирает ~11% вашего депозита ещё до движения цены."
        )
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("guide_dictionary_section"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.guide_dict_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            if (isWide) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { card ->
                                DictionaryItemCard(
                                    item = card,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEach { card ->
                        DictionaryItemCard(
                            item = card,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private data class DictCardData(
    val icon: ImageVector,
    val accent: Color,
    val title: String,
    val badge: String,
    val body: String
)

@Composable
private fun DictionaryItemCard(
    item: DictCardData,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalBg)
            .border(1.dp, TerminalBorder, RoundedCornerShape(12.dp))
            .padding(14.dp),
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
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerminalSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TerminalSurfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = item.badge,
                    style = MonoSmall,
                    color = item.accent
                )
            }
        }

        Text(
            text = item.body,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
private fun InteractivePreTradeChecklistSection() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_GUIDE, Context.MODE_PRIVATE) }

    val checklistItems = listOf(
        "Проверил общий фон в «Новости и ИИ» и макро-полосу (Nasdaq / DXY)",
        "Не запрыгиваю на самом пике резкой свечи (дождался отката или выноса)",
        "Проверил «Стены в стакане» — не упираюсь лбом в крупную стену продаж/покупок",
        "Посчитал в «Плечи и риск» комиссию и цену ликвидации",
        "Захожу частью депозита (изолированная маржа) и сразу ставлю стоп-лосс на Bybit"
    )

    val checkedStates = remember {
        mutableStateListOf<Boolean>().apply {
            for (i in checklistItems.indices) {
                add(prefs.getBoolean("check_$i", false))
            }
        }
    }

    val completedCount = checkedStates.count { it }
    val allDone = completedCount == checklistItems.size

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("guide_checklist_section"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, if (allDone) BullEmerald else TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.guide_checklist_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (allDone) BullEmerald else TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.guide_checklist_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                OutlinedButton(
                    onClick = {
                        for (i in checkedStates.indices) {
                            checkedStates[i] = false
                            prefs.edit().putBoolean("check_$i", false).apply()
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 42.dp)
                        .testTag("guide_checklist_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.guide_checklist_reset),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }

            // Progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { completedCount.toFloat() / checklistItems.size.toFloat() },
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (allDone) BullEmerald else BybitAmber,
                    trackColor = TerminalBg
                )
                Text(
                    text = "$completedCount / ${checklistItems.size}",
                    style = MonoSmall,
                    color = if (allDone) BullEmerald else BybitAmber
                )
            }

            HorizontalDivider(color = TerminalGridLine)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                checklistItems.forEachIndexed { idx, label ->
                    val isChecked = checkedStates[idx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isChecked) BullEmeraldContainer else TerminalBg)
                            .border(
                                1.dp,
                                if (isChecked) BullEmerald.copy(alpha = 0.55f) else TerminalBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                val next = !isChecked
                                checkedStates[idx] = next
                                prefs.edit().putBoolean("check_$idx", next).apply()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("guide_checklist_item_$idx"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isChecked) {
                                Icons.Rounded.CheckBox
                            } else {
                                Icons.Rounded.CheckBoxOutlineBlank
                            },
                            contentDescription = null,
                            tint = if (isChecked) BullEmerald else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isChecked) TextPrimary else TextSecondary
                        )
                    }
                }
            }

            if (allDone) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BullEmeraldContainer)
                        .border(1.dp, BullEmerald.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(12.dp)
                        .testTag("guide_checklist_all_done_banner")
                ) {
                    Text(
                        text = "✅ Все 5 пунктов проверены! Вы готовы открывать сделку осознанно и с контролем риска.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = BullEmerald
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomBrandingPersonalizationSection(isWide: Boolean) {
    val context = LocalContext.current
    val customIcon by CustomBrandingManager.customIconBitmap.collectAsState()
    val customMascot by CustomBrandingManager.customMascotBitmap.collectAsState()
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val ok = CustomBrandingManager.saveCustomIconFromUri(context, uri)
            statusMessage = if (ok) {
                "Логотип шапки и уведомлений (icon.png) успешно обновлён и сохранён в памяти устройства!"
            } else {
                "Не удалось прочитать выбранный файл изображения."
            }
        }
    }

    val mascotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val ok = CustomBrandingManager.saveCustomMascotFromUri(context, uri)
            statusMessage = if (ok) {
                "Маскот ИИ-аналитика и приветствия (mascot.png) успешно обновлён и сохранён в памяти!"
            } else {
                "Не удалось прочитать выбранный файл изображения."
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_branding_section"),
        shape = MaterialTheme.shapes.medium,
        color = TerminalSurface,
        border = BorderStroke(1.dp, TerminalBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = BybitAmber,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "4. Своя аватарка и логотип (замена без пересборки)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Загрузите свои картинки с устройства/компьютера — они сохранятся в локальной памяти (localStorage) и сразу заменят стандартные icon.png и mascot.png",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CustomAssetCard(
                        title = "Логотип шапки и пушей (icon.png)",
                        subtitle = if (customIcon != null) "Активна ваша загруженная иконка" else "По умолчанию: Tsundere BTC Icon",
                        isCustomActive = customIcon != null,
                        preview = {
                            TsundereIconAvatar(
                                size = 56.dp,
                                shape = CircleShape,
                                borderWidth = 1.5.dp
                            )
                        },
                        onUploadClick = {
                            iconPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetClick = {
                            CustomBrandingManager.resetCustomIcon(context)
                            statusMessage = "Возвращена фирменная иконка Tsundere BTC по умолчанию."
                        },
                        uploadTag = "upload_custom_icon_btn",
                        resetTag = "reset_custom_icon_btn",
                        modifier = Modifier.weight(1f)
                    )

                    CustomAssetCard(
                        title = "Маскот ИИ-аналитика и гайда (mascot.png)",
                        subtitle = if (customMascot != null) "Активен ваш загруженный маскот" else "По умолчанию: Tsundere BTC Mascot",
                        isCustomActive = customMascot != null,
                        preview = {
                            TsundereMascotAvatar(
                                size = 56.dp,
                                shape = RoundedCornerShape(12.dp),
                                borderWidth = 1.5.dp
                            )
                        },
                        onUploadClick = {
                            mascotPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetClick = {
                            CustomBrandingManager.resetCustomMascot(context)
                            statusMessage = "Возвращён фирменный аниме-маскот Tsundere BTC по умолчанию."
                        },
                        uploadTag = "upload_custom_mascot_btn",
                        resetTag = "reset_custom_mascot_btn",
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CustomAssetCard(
                        title = "Логотип шапки и пушей (icon.png)",
                        subtitle = if (customIcon != null) "Активна ваша загруженная иконка" else "По умолчанию: Tsundere BTC Icon",
                        isCustomActive = customIcon != null,
                        preview = {
                            TsundereIconAvatar(
                                size = 56.dp,
                                shape = CircleShape,
                                borderWidth = 1.5.dp
                            )
                        },
                        onUploadClick = {
                            iconPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetClick = {
                            CustomBrandingManager.resetCustomIcon(context)
                            statusMessage = "Возвращена фирменная иконка Tsundere BTC по умолчанию."
                        },
                        uploadTag = "upload_custom_icon_btn",
                        resetTag = "reset_custom_icon_btn",
                        modifier = Modifier.fillMaxWidth()
                    )

                    CustomAssetCard(
                        title = "Маскот ИИ-аналитика и гайда (mascot.png)",
                        subtitle = if (customMascot != null) "Активен ваш загруженный маскот" else "По умолчанию: Tsundere BTC Mascot",
                        isCustomActive = customMascot != null,
                        preview = {
                            TsundereMascotAvatar(
                                size = 56.dp,
                                shape = RoundedCornerShape(12.dp),
                                borderWidth = 1.5.dp
                            )
                        },
                        onUploadClick = {
                            mascotPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetClick = {
                            CustomBrandingManager.resetCustomMascot(context)
                            statusMessage = "Возвращён фирменный аниме-маскот Tsundere BTC по умолчанию."
                        },
                        uploadTag = "upload_custom_mascot_btn",
                        resetTag = "reset_custom_mascot_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(BullEmeraldContainer)
                        .border(1.dp, BullEmerald.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = BullEmerald
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomAssetCard(
    title: String,
    subtitle: String,
    isCustomActive: Boolean,
    preview: @Composable () -> Unit,
    onUploadClick: () -> Unit,
    onResetClick: () -> Unit,
    uploadTag: String,
    resetTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalBg)
            .border(
                1.dp,
                if (isCustomActive) BullEmerald.copy(alpha = 0.55f) else TerminalBorder,
                RoundedCornerShape(12.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            preview()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MonoSmall,
                    color = if (isCustomActive) BullEmerald else TextSecondary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onUploadClick,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BybitAmberContainer,
                    contentColor = BybitAmber
                ),
                border = BorderStroke(1.dp, BybitAmber.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .testTag(uploadTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Upload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Загрузить картинку",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isCustomActive) {
                OutlinedButton(
                    onClick = onResetClick,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 42.dp)
                        .testTag(resetTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Сброс",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

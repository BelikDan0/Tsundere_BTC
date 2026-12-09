package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiPanelUiState
import com.example.model.AiProvider
import com.example.model.ModelTestStatus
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
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun GeminiApiSettingsBlock(
    aiState: AiPanelUiState,
    onProviderSelect: (AiProvider) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onCustomBaseUrlChange: (String) -> Unit,
    onLoadModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onTestModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(!aiState.hasEffectiveKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }

    val provider = aiState.selectedProvider
    val hasKeyReady = aiState.hasEffectiveKey

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gemini_api_settings_block"),
        shape = RoundedCornerShape(12.dp),
        color = TerminalBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (!hasKeyReady) BybitAmber.copy(alpha = 0.55f) else TerminalBorder
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header row (click to expand / collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 42.dp)
                    .clickable { expanded = !expanded }
                    .testTag("toggle_gemini_settings_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = if (hasKeyReady) BullEmerald else BybitAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Настройки ИИ-провайдера и модели",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        val subLabel = when {
                            aiState.isUsingBuiltInDefaultKey ->
                                "${provider.displayName} · ${aiState.selectedModel} (встроенный ключ)"
                            hasKeyReady ->
                                "${provider.displayName} · ${aiState.selectedModel}"
                            else ->
                                "${provider.displayName} · укажите API-ключ или токен"
                        }
                        Text(
                            text = subLabel,
                            style = MonoSmall,
                            color = if (hasKeyReady) BullEmerald else BybitAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(R.string.cd_toggle_ai_settings),
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Provider Selector Dropdown
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "ИИ-провайдер",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TerminalSurfaceElevated)
                                    .border(1.dp, BybitAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .clickable { providerMenuExpanded = true }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("ai_provider_dropdown"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Hub,
                                        contentDescription = null,
                                        tint = BybitAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = provider.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = providerMenuExpanded,
                                onDismissRequest = { providerMenuExpanded = false },
                                modifier = Modifier
                                    .background(TerminalSurfaceElevated)
                                    .border(1.dp, TerminalBorder)
                            ) {
                                AiProvider.entries.forEach { item ->
                                    val isChosen = item == provider
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = item.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isChosen) BybitAmber else TextPrimary
                                            )
                                        },
                                        onClick = {
                                            providerMenuExpanded = false
                                            onProviderSelect(item)
                                        },
                                        modifier = Modifier.testTag("ai_provider_option_${item.id}")
                                    )
                                }
                            }
                        }
                    }

                    // Built-in default Gemini key status banner
                    if (provider == AiProvider.GEMINI && aiState.hasBuiltInDefaultKey) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (aiState.apiKey.isBlank()) BullEmeraldContainer else TerminalSurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (aiState.apiKey.isBlank()) BullEmerald.copy(alpha = 0.5f) else TerminalBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("builtin_default_key_badge"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = if (aiState.apiKey.isBlank()) BullEmerald else BybitAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (aiState.apiKey.isBlank()) {
                                    "Активен встроенный базовый ключ Gemini по умолчанию. Можно сразу запускать анализ или вставить свой личный ключ ниже."
                                } else {
                                    "Используется ваш личный ключ Gemini (очистите поле, чтобы вернуться к встроенному базовому ключу)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (aiState.apiKey.isBlank()) BullEmerald else TextSecondary
                            )
                        }
                    }

                    // 2. Custom Base URL input for GigaChat / OpenAI-compatible API
                    if (provider == AiProvider.GIGACHAT_CUSTOM) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "Base URL (OpenRouter / LM Studio / GigaChat-прокси)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            OutlinedTextField(
                                value = aiState.customBaseUrl,
                                onValueChange = onCustomBaseUrlChange,
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "https://openrouter.ai/api/v1",
                                        style = MonoSmall,
                                        color = TextTertiary
                                    )
                                },
                                textStyle = MonoSmall.copy(color = TextPrimary),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BybitAmber,
                                    unfocusedBorderColor = TerminalBorder,
                                    focusedContainerColor = TerminalSurfaceElevated,
                                    unfocusedContainerColor = TerminalSurfaceElevated,
                                    cursorColor = BybitAmber
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_base_url_input")
                            )
                            Text(
                                text = "Для GigaChat из-за ограничений браузера (CORS и OAuth) укажите свой прокси-URL или готовый Bearer-токен",
                                style = MaterialTheme.typography.bodySmall,
                                color = BybitAmber,
                                modifier = Modifier.testTag("gigachat_cors_hint")
                            )
                        }
                    }

                    // 3. API Key / Bearer Token password input with eye toggle
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val keyTitle = when (provider) {
                            AiProvider.GEMINI ->
                                if (aiState.hasBuiltInDefaultKey) {
                                    "API-ключ Google Gemini (необязательно — есть встроенный ключ)"
                                } else {
                                    "API-ключ Google Gemini"
                                }
                            AiProvider.OPENAI -> "API-ключ OpenAI (Authorization: Bearer)"
                            AiProvider.DEEPSEEK -> "API-ключ DeepSeek (Authorization: Bearer)"
                            AiProvider.ANTHROPIC -> "API-ключ Anthropic Claude (x-api-key)"
                            AiProvider.GIGACHAT_CUSTOM -> "Bearer-токен / API-ключ"
                        }
                        Text(
                            text = keyTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = aiState.apiKey,
                            onValueChange = onApiKeyChange,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = if (provider == AiProvider.GEMINI && aiState.hasBuiltInDefaultKey) {
                                        "Оставьте пустым для встроенного ключа или вставьте свой AIza..."
                                    } else {
                                        provider.keyPlaceholder
                                    },
                                    style = MonoSmall,
                                    color = TextTertiary
                                )
                            },
                            textStyle = MonoSmall.copy(color = TextPrimary),
                            visualTransformation = if (showApiKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier.testTag("toggle_api_key_visibility_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = stringResource(R.string.cd_toggle_api_key),
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BybitAmber,
                                unfocusedBorderColor = TerminalBorder,
                                focusedContainerColor = TerminalSurfaceElevated,
                                unfocusedContainerColor = TerminalSurfaceElevated,
                                cursorColor = BybitAmber
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_api_key_input")
                        )
                        Text(
                            text = stringResource(R.string.ai_key_saved_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }

                    // 4. Load available models button ("Загрузить модели" for Gemini / OpenAI-compatible)
                    if (provider == AiProvider.GEMINI || provider == AiProvider.OPENAI || provider == AiProvider.DEEPSEEK || provider == AiProvider.GIGACHAT_CUSTOM) {
                        OutlinedButton(
                            onClick = onLoadModels,
                            enabled = hasKeyReady && !aiState.isLoadingModels,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (hasKeyReady) BybitAmber else TerminalBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = BybitAmber,
                                disabledContentColor = TextTertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                                .testTag("load_gemini_models_btn")
                        ) {
                            if (aiState.isLoadingModels) {
                                CircularProgressIndicator(
                                    color = BybitAmber,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (provider == AiProvider.GEMINI) {
                                    "Загрузить модели (/v1beta/models)"
                                } else {
                                    "Загрузить доступные модели"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    // Feedback from fetching models list
                    aiState.modelsLoadMessage?.let { msg ->
                        val color = if (aiState.modelsLoadIsError) BearCoral else BullEmerald
                        val bg = if (aiState.modelsLoadIsError) BearCoralContainer else BullEmeraldContainer
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (aiState.modelsLoadIsError) {
                                    Icons.Rounded.ErrorOutline
                                } else {
                                    Icons.Rounded.CheckCircle
                                },
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = color
                            )
                        }
                    }

                    // 5. Model selector (dropdown presets + manual text input) + Universal "Тест выбранного ИИ" button
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Имя модели (выберите из списка или впишите вручную)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = aiState.selectedModel,
                                onValueChange = onSelectModel,
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = provider.defaultModels.firstOrNull() ?: "gpt-4o-mini",
                                        style = MonoSmall,
                                        color = TextTertiary
                                    )
                                },
                                textStyle = MonoSmall.copy(color = TextPrimary),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { modelMenuExpanded = true },
                                        modifier = Modifier.testTag("gemini_model_dropdown")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Выбрать модель из списка",
                                            tint = BybitAmber,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BybitAmber,
                                    unfocusedBorderColor = TerminalBorder,
                                    focusedContainerColor = TerminalSurfaceElevated,
                                    unfocusedContainerColor = TerminalSurfaceElevated,
                                    cursorColor = BybitAmber
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_model_name_input")
                            )

                            DropdownMenu(
                                expanded = modelMenuExpanded,
                                onDismissRequest = { modelMenuExpanded = false },
                                modifier = Modifier
                                    .background(TerminalSurfaceElevated)
                                    .border(1.dp, TerminalBorder)
                            ) {
                                val modelsToDisplay = aiState.availableModels.ifEmpty { provider.defaultModels }
                                modelsToDisplay.forEach { model ->
                                    val isChosen = model == aiState.selectedModel
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = model,
                                                style = MonoSmall,
                                                color = if (isChosen) BybitAmber else TextPrimary
                                            )
                                        },
                                        onClick = {
                                            modelMenuExpanded = false
                                            onSelectModel(model)
                                        }
                                    )
                                }
                            }
                        }

                        // Universal Test Selected AI Button ("Тест выбранного ИИ")
                        Button(
                            onClick = onTestModel,
                            enabled = hasKeyReady &&
                                aiState.selectedModel.isNotBlank() &&
                                aiState.modelTestStatus !is ModelTestStatus.Testing,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BybitAmberContainer,
                                contentColor = BybitAmber,
                                disabledContainerColor = TerminalGridLine,
                                disabledContentColor = TextTertiary
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (hasKeyReady) BybitAmber.copy(alpha = 0.65f) else TerminalBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("test_gemini_model_btn")
                        ) {
                            if (aiState.modelTestStatus is ModelTestStatus.Testing) {
                                CircularProgressIndicator(
                                    color = BybitAmber,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Проверка связи с ${provider.displayName}...",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Тест выбранного ИИ",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Model test result status badge
                    when (val testStatus = aiState.modelTestStatus) {
                        is ModelTestStatus.Idle -> Unit
                        is ModelTestStatus.Testing -> {
                            Text(
                                text = stringResource(R.string.ai_testing_model),
                                style = MaterialTheme.typography.bodySmall,
                                color = BybitAmber
                            )
                        }
                        is ModelTestStatus.Success -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BullEmeraldContainer)
                                    .border(1.dp, BullEmerald.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("model_test_success_badge"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = BullEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${provider.displayName} (${aiState.selectedModel}) работает — ответ за ${testStatus.latencyMs} мс",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BullEmerald
                                )
                            }
                        }
                        is ModelTestStatus.Failure -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BearCoralContainer)
                                    .border(1.dp, BearCoral.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("model_test_error_badge"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = BearCoral,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = testStatus.message,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BearCoral
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

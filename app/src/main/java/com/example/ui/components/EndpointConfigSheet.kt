package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ApiEndpointConfig
import com.example.model.ApiProviderType
import com.example.model.EndpointPresetCatalog
import com.example.viewmodel.EndpointTestState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EndpointConfigSheet(
    currentConfig: ApiEndpointConfig,
    firebaseAvailable: Boolean,
    testState: EndpointTestState,
    onTestConnection: (ApiEndpointConfig) -> Unit,
    onClearTestState: () -> Unit,
    onSave: (ApiEndpointConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }
    var showApiKey by remember { mutableStateOf(false) }

    val selectedOpenAiPreset = remember(draft.openAiBaseUrl) {
        EndpointPresetCatalog.openAiPresets.firstOrNull {
            draft.openAiBaseUrl.trim().trimEnd('/').equals(it.baseUrl.trimEnd('/'), ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClearTestState()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "模型接口与 API Key 配置",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(
                    onClick = {
                        onClearTestState()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("close_endpoint_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭接口配置"
                    )
                }
            }

            // Provider Mode Selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("调用通道模式", style = MaterialTheme.typography.titleSmall)
                ApiProviderType.entries.forEach { providerType ->
                    val selected = draft.provider == providerType
                    val badgeText = if (providerType == ApiProviderType.FIREBASE_AI && !firebaseAvailable) {
                        "未配置"
                    } else {
                        providerType.badge
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_option_${providerType.wireName.lowercase()}")
                            .clickable {
                                onClearTestState()
                                draft = draft.copy(provider = providerType)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = providerType.labelZh,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (providerType == ApiProviderType.FIREBASE_AI && !firebaseAvailable) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (providerType == ApiProviderType.FIREBASE_AI && !firebaseAvailable) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (providerType == ApiProviderType.FIREBASE_AI && !firebaseAvailable) {
                                        "当前安装包未内置 google-services.json，请选择下方自定义接口"
                                    } else {
                                        providerType.descriptionZh
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "已选中",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (draft.provider == ApiProviderType.OPENAI_COMPATIBLE) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("常用服务商一键填充", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EndpointPresetCatalog.openAiPresets.forEach { preset ->
                            val isPresetSelected = selectedOpenAiPreset?.name == preset.name
                            FilterChip(
                                selected = isPresetSelected,
                                onClick = {
                                    onClearTestState()
                                    draft = draft.copy(
                                        openAiBaseUrl = preset.baseUrl,
                                        openAiModelId = preset.defaultModel
                                    )
                                },
                                label = { Text(preset.name) },
                                modifier = Modifier.testTag("preset_chip_${preset.name}")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draft.openAiBaseUrl,
                    onValueChange = {
                        onClearTestState()
                        draft = draft.copy(openAiBaseUrl = it)
                    },
                    label = { Text("接口地址 (Base URL)") },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    supportingText = { Text("会自动拼接 /chat/completions，也可直接填完整地址") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openai_base_url_input")
                )

                OutlinedTextField(
                    value = draft.openAiApiKey,
                    onValueChange = {
                        onClearTestState()
                        draft = draft.copy(openAiApiKey = it)
                    },
                    label = { Text("API Key") },
                    placeholder = { Text("sk-...") },
                    supportingText = { Text("仅保存在本机应用私有存储中，不会上传到云端") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "隐藏密钥" else "显示密钥"
                            )
                        }
                    },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openai_api_key_input")
                )

                OutlinedTextField(
                    value = draft.openAiModelId,
                    onValueChange = {
                        onClearTestState()
                        draft = draft.copy(openAiModelId = it)
                    },
                    label = { Text("模型 ID (Model)") },
                    placeholder = { Text("deepseek-chat / gpt-4o-mini") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openai_model_id_input")
                )

                val modelChips = selectedOpenAiPreset?.suggestedModels
                    ?: listOf("deepseek-chat", "gpt-4o-mini", "qwen-plus")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    modelChips.forEach { modelId ->
                        FilterChip(
                            selected = draft.openAiModelId.trim() == modelId,
                            onClick = {
                                onClearTestState()
                                draft = draft.copy(openAiModelId = modelId)
                            },
                            label = { Text(modelId) }
                        )
                    }
                }
            }

            if (draft.provider == ApiProviderType.GEMINI_API_KEY) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedTextField(
                    value = draft.geminiApiKey,
                    onValueChange = {
                        onClearTestState()
                        draft = draft.copy(geminiApiKey = it)
                    },
                    label = { Text("Gemini API Key") },
                    placeholder = { Text("AIza...") },
                    supportingText = { Text("来自 Google AI Studio，仅保存在本机") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "隐藏密钥" else "显示密钥"
                            )
                        }
                    },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_api_key_input")
                )

                OutlinedTextField(
                    value = draft.geminiModelId,
                    onValueChange = {
                        onClearTestState()
                        draft = draft.copy(geminiModelId = it)
                    },
                    label = { Text("Gemini 模型 ID") },
                    placeholder = { Text("gemini-2.5-flash") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_model_id_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EndpointPresetCatalog.geminiSuggestedModels.forEach { modelId ->
                        FilterChip(
                            selected = draft.geminiModelId.trim() == modelId,
                            onClick = {
                                onClearTestState()
                                draft = draft.copy(geminiModelId = modelId)
                            },
                            label = { Text(modelId) }
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.geminiBaseUrl,
                    onValueChange = {
                        onClearTestState()
                        draft = draft.copy(geminiBaseUrl = it)
                    },
                    label = { Text("接口域名（支持反代）") },
                    placeholder = { Text("https://generativelanguage.googleapis.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_base_url_input")
                )
            }

            // Connection Test Feedback
            if (testState.successMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = testState.successMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (testState.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = testState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Bottom Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (draft.provider != ApiProviderType.FIREBASE_AI) {
                    OutlinedButton(
                        onClick = { onTestConnection(draft) },
                        enabled = !testState.testing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_endpoint_connection_button")
                    ) {
                        if (testState.testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("测试中...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("测试连接")
                        }
                    }
                }
                Button(
                    onClick = {
                        onSave(draft)
                        onClearTestState()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_endpoint_config_button")
                ) {
                    Text("保存并启用")
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PromptCategory
import com.example.model.PromptRoleType
import com.example.model.PromptTemplate
import com.example.viewmodel.OptimizerState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PromptEditorSheet(
    editingPrompt: PromptTemplate?,
    initialContent: String = "",
    isLocalMode: Boolean = false,
    optimizerState: OptimizerState,
    onOptimizePrompt: (String, PromptRoleType) -> Unit,
    onClearOptimizer: () -> Unit,
    onSave: (
        promptId: String?,
        title: String,
        content: String,
        description: String,
        category: PromptCategory,
        roleType: PromptRoleType,
        tags: List<String>,
        pinned: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(editingPrompt) { mutableStateOf(editingPrompt?.title.orEmpty()) }
    var description by remember(editingPrompt) { mutableStateOf(editingPrompt?.description.orEmpty()) }
    var content by remember(editingPrompt, initialContent) {
        mutableStateOf(editingPrompt?.content ?: initialContent)
    }
    var category by remember(editingPrompt) {
        mutableStateOf(editingPrompt?.categoryEnum ?: PromptCategory.CUSTOM)
    }
    var roleType by remember(editingPrompt) {
        mutableStateOf(editingPrompt?.roleTypeEnum ?: PromptRoleType.USER)
    }
    var tagsInput by remember(editingPrompt) {
        mutableStateOf(editingPrompt?.tags?.joinToString(", ").orEmpty())
    }
    var pinned by remember(editingPrompt) { mutableStateOf(editingPrompt?.pinned ?: false) }

    val detectedVars = remember(content) {
        PromptTemplate(content = content).extractVariables()
    }

    LaunchedEffect(Unit) {
        onClearOptimizer()
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClearOptimizer()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingPrompt == null) "新建提示词模板" else "编辑提示词模板",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = {
                    onClearOptimizer()
                    onDismiss()
                }) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭编辑器")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text("提示词名称 *") },
                placeholder = { Text("例如：资深架构师代码审查") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prompt_title_input")
            )

            // Role Type & Pin
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PromptRoleType.entries.forEach { role ->
                    FilterChip(
                        selected = roleType == role,
                        onClick = { roleType = role },
                        label = { Text(role.labelZh) },
                        modifier = Modifier.testTag("prompt_role_${role.wireName.lowercase()}")
                    )
                }
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = pinned,
                    onClick = { pinned = !pinned },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (pinned) "已置顶" else "置顶") }
                )
            }

            // Category chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PromptCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.labelZh) }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(300) },
                label = { Text("用途简介") },
                placeholder = { Text("简述该模板的适用场景与预期效果") },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Prompt Content + AI Optimize button
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "提示词正文 * (支持 {{变量名}})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { onOptimizePrompt(content, roleType) },
                        enabled = content.isNotBlank() && !optimizerState.running,
                        modifier = Modifier.testTag("ai_optimize_prompt_button")
                    ) {
                        if (optimizerState.running) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (optimizerState.running) "润色中..." else "AI 润色")
                    }
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it.take(16000) },
                    placeholder = { Text("输入系统设定或指令模板，使用 {{主题}} 定义可复用变量...") },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_content_input")
                )

                // Detected Variables Preview
                if (detectedVars.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        detectedVars.forEach { variable ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Code,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "{{$variable}}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // AI Optimizer Preview Card
                if (optimizerState.previewText.isNotBlank() || optimizerState.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (optimizerState.running) "AI 正在流式重构提示词..." else "AI 润色建议",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (optimizerState.errorMessage != null) {
                                Text(
                                    text = optimizerState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Text(
                                    text = optimizerState.previewText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!optimizerState.running) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                content = optimizerState.previewText.take(16000)
                                                onClearOptimizer()
                                            },
                                            modifier = Modifier.testTag("apply_optimized_prompt_button")
                                        ) {
                                            Text("采纳替换")
                                        }
                                        OutlinedButton(onClick = onClearOptimizer) {
                                            Text("放弃")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it.take(120) },
                label = { Text("标签（逗号分隔，最多 8 个）") },
                placeholder = { Text("例如：架构, 翻译, 高效") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onClearOptimizer()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        val parsedTags = tagsInput
                            .split(",", "，", " ")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .take(8)
                        onSave(
                            editingPrompt?.id,
                            title,
                            content,
                            description,
                            category,
                            roleType,
                            parsedTags,
                            pinned
                        )
                    },
                    enabled = title.isNotBlank() && content.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_prompt_button")
                ) {
                    Text(if (isLocalMode) "保存至本地" else "保存至云端")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPromptPickerSheet(
    prompts: List<PromptTemplate>,
    filterRole: PromptRoleType? = null,
    onSelectPrompt: (PromptTemplate) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filtered = remember(prompts, filterRole) {
        if (filterRole == null) prompts else prompts.filter { it.roleTypeEnum == filterRole }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (filterRole == PromptRoleType.SYSTEM) "选择系统提示词" else "快速载入提示词模板",
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(onClick = {
                    onDismiss()
                    onCreateNew()
                }) {
                    Text("+ 新建")
                }
            }

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "暂无匹配的提示词模板",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "前往提示词库创建或一键导入精选模板",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { prompt ->
                        val vars = remember(prompt.content) { prompt.extractVariables() }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onSelectPrompt(prompt)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (prompt.roleTypeEnum == PromptRoleType.SYSTEM) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = prompt.roleTypeEnum.labelZh,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (prompt.roleTypeEnum == PromptRoleType.SYSTEM) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = prompt.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = prompt.description.ifBlank { prompt.content },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (vars.isNotEmpty()) {
                                        Text(
                                            text = "需填充变量：${vars.joinToString(" · ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "载入模板",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VariableFillerDialog(
    prompt: PromptTemplate,
    variables: List<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val values = remember(prompt.id, variables) {
        mutableStateMapOf<String, String>().apply {
            variables.forEach { put(it, "") }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("填充模板变量", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = prompt.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                variables.forEach { key ->
                    OutlinedTextField(
                        value = values[key].orEmpty(),
                        onValueChange = { values[key] = it },
                        label = { Text("{{$key}}") },
                        placeholder = { Text("输入 $key 的具体内容") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("var_input_$key")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolved = prompt.applyVariables(values.toMap())
                    onConfirm(resolved)
                },
                modifier = Modifier.testTag("confirm_fill_variables_button")
            ) {
                Text("载入调用台")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

package com.example.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.MarkdownBlockView
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.MarkdownHeadingRef
import com.example.ui.markdown.MarkdownParser
import com.example.ui.markdown.ReaderSamples
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class ReaderViewMode(val labelZh: String) {
    READ("阅读"),
    SPLIT("分屏"),
    EDIT("编辑")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownReaderScreen(
    documentTitle: String,
    documentContent: String,
    onDocumentChange: (title: String, content: String) -> Unit,
    onSendToPlayground: (String) -> Unit,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var viewMode by rememberSaveable { mutableStateOf(ReaderViewMode.READ) }
    var fontScale by rememberSaveable { mutableFloatStateOf(1.0f) }
    var showRawLatex by rememberSaveable { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }

    val blocks = remember(documentContent) { MarkdownParser.parse(documentContent) }
    val headings = remember(blocks) { MarkdownParser.extractHeadings(blocks) }
    val mathBlockCount = remember(blocks) { blocks.count { it is MarkdownBlock.MathBlock } }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    readTextDocumentFromUri(context, uri)
                }
                if (loaded != null) {
                    onDocumentChange(loaded.first, loaded.second)
                    viewMode = ReaderViewMode.READ
                    onNotice("已载入文档「${loaded.first}」")
                } else {
                    onNotice("无法读取所选文件，请确认其为 Markdown / 文本文件")
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        val supportsSplit = maxWidth >= 680.dp
        LaunchedEffect(supportsSplit) {
            if (!supportsSplit && viewMode == ReaderViewMode.SPLIT) {
                viewMode = ReaderViewMode.READ
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header + Action Controls
            ReaderTopBar(
                title = documentTitle,
                charCount = documentContent.length,
                mathCount = mathBlockCount,
                hasHeadings = headings.isNotEmpty(),
                onOpenToc = { showTocSheet = true },
                onOpenFile = {
                    openDocLauncher.launch(
                        arrayOf("text/*", "text/markdown", "application/octet-stream")
                    )
                },
                onPasteClipboard = {
                    val clip = clipboard.getText()?.text
                    if (clip.isNullOrBlank()) {
                        onNotice("剪贴板暂无文本内容")
                    } else {
                        onDocumentChange("剪贴板文档", clip)
                        onNotice("已从剪贴板导入 Markdown")
                    }
                },
                onCopyAll = {
                    clipboard.setText(AnnotatedString(documentContent))
                    onNotice("已复制完整 Markdown 原文")
                },
                onSendToPlayground = {
                    if (documentContent.isNotBlank()) {
                        onSendToPlayground("请基于以下 Markdown 文档内容进行解析或检查其中的公式推导：\n\n$documentContent")
                    }
                }
            )

            // Mode Switcher + Typography Controls + Sample Chips
            ReaderToolbarStrip(
                viewMode = viewMode,
                supportsSplit = supportsSplit,
                fontScale = fontScale,
                showRawLatex = showRawLatex,
                activeTitle = documentTitle,
                onModeChange = { viewMode = it },
                onDecreaseFont = { fontScale = (fontScale - 0.1f).coerceAtLeast(0.85f) },
                onIncreaseFont = { fontScale = (fontScale + 0.1f).coerceAtMost(1.45f) },
                onToggleRawLatex = { showRawLatex = !showRawLatex },
                onLoadSample = { sample ->
                    onDocumentChange(sample.title, sample.content)
                    scope.launch { listState.scrollToItem(0) }
                }
            )

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Main Content Area: Read / Split / Edit
            when (viewMode) {
                ReaderViewMode.READ -> {
                    ReaderPreviewPane(
                        blocks = blocks,
                        listState = listState,
                        fontScale = fontScale,
                        showRawLatex = showRawLatex,
                        onNotice = onNotice,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)
                    )
                }

                ReaderViewMode.EDIT -> {
                    ReaderEditorPane(
                        content = documentContent,
                        onContentChange = { onDocumentChange(documentTitle, it) },
                        onClear = { onDocumentChange("空白文档", "") },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)
                    )
                }

                ReaderViewMode.SPLIT -> {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        ReaderEditorPane(
                            content = documentContent,
                            onContentChange = { onDocumentChange(documentTitle, it) },
                            onClear = { onDocumentChange("空白文档", "") },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        ReaderPreviewPane(
                            blocks = blocks,
                            listState = listState,
                            fontScale = fontScale,
                            showRawLatex = showRawLatex,
                            onNotice = onNotice,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }

    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ReaderOutlineSheetContent(
                headings = headings,
                onSelectHeading = { ref ->
                    showTocSheet = false
                    if (viewMode == ReaderViewMode.EDIT) {
                        viewMode = ReaderViewMode.READ
                    }
                    scope.launch {
                        listState.animateScrollToItem(ref.blockIndex)
                    }
                }
            )
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    charCount: Int,
    mathCount: Int,
    hasHeadings: Boolean,
    onOpenToc: () -> Unit,
    onOpenFile: () -> Unit,
    onPasteClipboard: () -> Unit,
    onCopyAll: () -> Unit,
    onSendToPlayground: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Box(
                    modifier = Modifier.padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { "Markdown 与公式阅读器" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$charCount 字 · $mathCount 处块级公式 · 离线渲染",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasHeadings) {
                IconButton(
                    onClick = onOpenToc,
                    modifier = Modifier.testTag("reader_toc_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "文档目录大纲",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(
                onClick = onOpenFile,
                modifier = Modifier.testTag("reader_open_file_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = "打开本地 Markdown 文件",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onPasteClipboard,
                modifier = Modifier.testTag("reader_paste_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentPaste,
                    contentDescription = "粘贴剪贴板内容",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onCopyAll,
                modifier = Modifier.testTag("reader_copy_all_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "复制 Markdown 原文",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onSendToPlayground,
                modifier = Modifier.testTag("reader_send_to_chat_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "发送到调用台追问",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun ReaderToolbarStrip(
    viewMode: ReaderViewMode,
    supportsSplit: Boolean,
    fontScale: Float,
    showRawLatex: Boolean,
    activeTitle: String,
    onModeChange: (ReaderViewMode) -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onToggleRawLatex: () -> Unit,
    onLoadSample: (com.example.ui.markdown.ReaderSampleDoc) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val availableModes = if (supportsSplit) {
                listOf(ReaderViewMode.READ, ReaderViewMode.SPLIT, ReaderViewMode.EDIT)
            } else {
                listOf(ReaderViewMode.READ, ReaderViewMode.EDIT)
            }

            availableModes.forEach { mode ->
                val icon = when (mode) {
                    ReaderViewMode.READ -> Icons.Rounded.AutoStories
                    ReaderViewMode.SPLIT -> Icons.Rounded.VerticalSplit
                    ReaderViewMode.EDIT -> Icons.Rounded.Edit
                }
                FilterChip(
                    selected = viewMode == mode,
                    onClick = { onModeChange(mode) },
                    label = { Text(mode.labelZh) },
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("reader_mode_${mode.name.lowercase()}")
                )
            }

            // Font Scale Stepper
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDecreaseFont,
                        modifier = Modifier.testTag("reader_font_decrease")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextDecrease,
                            contentDescription = "缩小字号",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${(fontScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onIncreaseFont,
                        modifier = Modifier.testTag("reader_font_increase")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextIncrease,
                            contentDescription = "放大字号",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FilterChip(
                selected = showRawLatex,
                onClick = onToggleRawLatex,
                label = { Text("公式源码") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("reader_toggle_raw_latex")
            )

            // Sample Document Chips
            ReaderSamples.BUILT_IN_DOCS.forEach { sample ->
                FilterChip(
                    selected = activeTitle == sample.title,
                    onClick = { onLoadSample(sample) },
                    label = { Text(sample.badge) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Functions,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ReaderPreviewPane(
    blocks: List<MarkdownBlock>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    fontScale: Float,
    showRawLatex: Boolean,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (blocks.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "文档内容为空",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "可点击右上角打开本地 .md/.tex 文件、粘贴剪贴板，或切换到编辑模式直接输入公式",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    SelectionContainer(modifier = modifier) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = blocks,
                key = { idx, block -> "${idx}_${block.hashCode()}" }
            ) { _, block ->
                MarkdownBlockView(
                    block = block,
                    fontScale = fontScale,
                    showRawLatex = showRawLatex,
                    onCopied = onNotice
                )
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun ReaderEditorPane(
    content: String,
    onContentChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReaderSamples.QUICK_SNIPPETS.forEach { item ->
                Surface(
                    onClick = { onContentChange(content + item.snippet) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = "+ ${item.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = "清空编辑器",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        OutlinedTextField(
            value = content,
            onValueChange = onContentChange,
            placeholder = {
                Text("在此输入或粘贴 Markdown 与 LaTeX 数学公式（支持 \$行内\$、\$\$块级\$\$、表格、代码块）...")
            },
            textStyle = TextStyle(
                fontFamily = MonoFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("reader_markdown_editor_input")
        )
    }
}

@Composable
private fun ReaderOutlineSheetContent(
    headings: List<MarkdownHeadingRef>,
    onSelectHeading: (MarkdownHeadingRef) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "文档目录大纲",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        headings.forEach { ref ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectHeading(ref) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = (12 + (ref.level - 1) * 14).dp,
                            end = 14.dp,
                            top = 12.dp,
                            bottom = 12.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "H${ref.level}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.width(26.dp)
                    )
                    Text(
                        text = ref.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (ref.level <= 2) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun readTextDocumentFromUri(context: Context, uri: Uri): Pair<String, String>? {
    return try {
        var displayName = "本地文档.md"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            }
        }
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
        } ?: return null
        displayName to text
    } catch (_: Exception) {
        null
    }
}

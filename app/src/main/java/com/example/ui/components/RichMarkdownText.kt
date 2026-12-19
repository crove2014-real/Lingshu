package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiStreamingService
import com.example.model.OutputMode
import com.example.model.StructuredAnalysisResult
import com.example.ui.markdown.DisplayMathBlockCard
import com.example.ui.markdown.LatexMathParser
import com.example.ui.markdown.MarkdownBlock
import com.example.ui.markdown.MarkdownListItem
import com.example.ui.markdown.MarkdownParser
import com.example.ui.markdown.TableAlignment
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily

@Composable
fun RichResponseContent(
    text: String,
    outputMode: OutputMode,
    isStreaming: Boolean,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier,
    fontScale: Float = 1f,
    showRawLatex: Boolean = false
) {
    if (outputMode == OutputMode.STRUCTURED_JSON && !isStreaming) {
        val parsed = remember(text) { AiStreamingService.parseStructuredResult(text) }
        if (parsed != null) {
            StructuredAnalysisCard(result = parsed, modifier = modifier)
            return
        }
    }
    RichMarkdownText(
        text = text,
        isStreaming = isStreaming,
        onCopied = onCopied,
        modifier = modifier,
        fontScale = fontScale,
        showRawLatex = showRawLatex
    )
}

@Composable
fun RichMarkdownText(
    text: String,
    isStreaming: Boolean,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier,
    fontScale: Float = 1f,
    showRawLatex: Boolean = false
) {
    val blocks = remember(text) { MarkdownParser.parse(text) }
    val cursorAlpha = if (isStreaming) {
        val transition = rememberInfiniteTransition(label = "stream_cursor")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(550),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cursor_blink"
        )
        alpha
    } else 0f

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            blocks.forEachIndexed { index, block ->
                val isLast = index == blocks.lastIndex
                MarkdownBlockView(
                    block = block,
                    fontScale = fontScale,
                    showRawLatex = showRawLatex,
                    showTrailingCursor = isStreaming && isLast,
                    cursorAlpha = cursorAlpha,
                    onCopied = onCopied
                )
            }
        }
    }
}

@Composable
fun MarkdownBlockView(
    block: MarkdownBlock,
    fontScale: Float = 1f,
    showRawLatex: Boolean = false,
    showTrailingCursor: Boolean = false,
    cursorAlpha: Float = 0f,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mathBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
    val onSurface = MaterialTheme.colorScheme.onSurface

    val bodyFontSize = (15f * fontScale).sp
    val bodyLineHeight = (24f * fontScale).sp

    when (block) {
        is MarkdownBlock.Heading -> {
            val sizeSp = when (block.level) {
                1 -> 22f * fontScale
                2 -> 19f * fontScale
                3 -> 17f * fontScale
                4 -> 15.5f * fontScale
                else -> 14.5f * fontScale
            }
            val color = if (block.level <= 2) primary else onSurface
            Column(modifier = modifier.fillMaxWidth()) {
                val annotated = remember(block.text, color, codeBg, mathBg, tertiary, showTrailingCursor, cursorAlpha) {
                    buildAnnotatedString {
                        appendInlineFormatted(
                            text = block.text,
                            accent = primary,
                            linkColor = tertiary,
                            codeBg = codeBg,
                            mathBg = mathBg,
                            baseColor = color,
                            fontScale = fontScale
                        )
                        if (showTrailingCursor) {
                            withStyle(SpanStyle(color = primary.copy(alpha = cursorAlpha))) {
                                append(" ▍")
                            }
                        }
                    }
                }
                Text(
                    text = annotated,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = sizeSp.sp,
                    lineHeight = (sizeSp * 1.35f).sp,
                    color = color
                )
                if (block.level <= 2) {
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(
                        thickness = if (block.level == 1) 1.2.dp else 0.8.dp,
                        color = primary.copy(alpha = if (block.level == 1) 0.35f else 0.18f)
                    )
                }
            }
        }

        is MarkdownBlock.Paragraph -> {
            val annotated = buildAnnotatedString {
                appendInlineFormatted(
                    text = block.text,
                    accent = primary,
                    linkColor = tertiary,
                    codeBg = codeBg,
                    mathBg = mathBg,
                    baseColor = onSurface,
                    fontScale = fontScale
                )
                if (showTrailingCursor) {
                    withStyle(
                        SpanStyle(
                            color = primary.copy(alpha = cursorAlpha),
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append(" ▍")
                    }
                }
            }
            Text(
                text = annotated,
                fontSize = bodyFontSize,
                lineHeight = bodyLineHeight,
                color = onSurface,
                modifier = modifier
            )
        }

        is MarkdownBlock.CodeBlock -> {
            Column(modifier = modifier.fillMaxWidth()) {
                CodeBlockCard(
                    language = block.language.ifBlank { "code" },
                    code = block.code,
                    fontScale = fontScale,
                    onCopy = {
                        clipboard.setText(AnnotatedString(block.code))
                        onCopied("已复制代码片段")
                    }
                )
                if (showTrailingCursor) {
                    Spacer(Modifier.height(4.dp))
                    StreamingCursorBox(cursorAlpha = cursorAlpha)
                }
            }
        }

        is MarkdownBlock.MathBlock -> {
            Column(modifier = modifier.fillMaxWidth()) {
                DisplayMathBlockCard(
                    latex = block.latex,
                    fontScale = fontScale,
                    showRawSource = showRawLatex,
                    onCopyLatex = {
                        clipboard.setText(AnnotatedString(block.latex))
                        onCopied("已复制 LaTeX 公式源码")
                    }
                )
                if (showTrailingCursor) {
                    Spacer(Modifier.height(4.dp))
                    StreamingCursorBox(cursorAlpha = cursorAlpha)
                }
            }
        }

        is MarkdownBlock.BlockQuote -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .fillMaxHeight()
                            .background(secondary)
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val quoteText = block.lines.joinToString("\n")
                        val annotated = buildAnnotatedString {
                            appendInlineFormatted(
                                text = quoteText,
                                accent = primary,
                                linkColor = tertiary,
                                codeBg = codeBg,
                                mathBg = mathBg,
                                baseColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontScale = fontScale
                            )
                            if (showTrailingCursor) {
                                withStyle(SpanStyle(color = primary.copy(alpha = cursorAlpha))) {
                                    append(" ▍")
                                }
                            }
                        }
                        Text(
                            text = annotated,
                            fontSize = (14.5f * fontScale).sp,
                            lineHeight = (22f * fontScale).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is MarkdownBlock.ListBlock -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                block.items.forEachIndexed { idx, item ->
                    val isLastItem = idx == block.items.lastIndex
                    MarkdownListItemRow(
                        item = item,
                        fontScale = fontScale,
                        showTrailingCursor = showTrailingCursor && isLastItem,
                        cursorAlpha = cursorAlpha
                    )
                }
            }
        }

        is MarkdownBlock.TableBlock -> {
            MarkdownTableCard(
                table = block,
                fontScale = fontScale,
                modifier = modifier
            )
        }

        MarkdownBlock.HorizontalRule -> {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = modifier.padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun StreamingCursorBox(cursorAlpha: Float) {
    Box(
        modifier = Modifier
            .size(width = 8.dp, height = 16.dp)
            .alpha(cursorAlpha)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.primary)
    )
}

@Composable
private fun MarkdownListItemRow(
    item: MarkdownListItem,
    fontScale: Float,
    showTrailingCursor: Boolean,
    cursorAlpha: Float
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mathBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
    val onSurface = MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (item.indentLevel * 16).dp),
        verticalAlignment = Alignment.Top
    ) {
        if (item.checked != null) {
            Icon(
                imageVector = if (item.checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                contentDescription = if (item.checked) "已完成" else "待完成",
                tint = if (item.checked) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 3.dp, end = 8.dp)
                    .size(18.dp)
            )
        } else {
            Text(
                text = item.marker,
                fontFamily = if (item.marker.firstOrNull()?.isDigit() == true) MonoFontFamily else FontFamily.Default,
                fontWeight = FontWeight.Bold,
                fontSize = (14.5f * fontScale).sp,
                lineHeight = (23f * fontScale).sp,
                color = secondary,
                modifier = Modifier
                    .widthIn(min = 18.dp)
                    .padding(end = 6.dp)
            )
        }
        val annotated = buildAnnotatedString {
            appendInlineFormatted(
                text = item.text,
                accent = primary,
                linkColor = tertiary,
                codeBg = codeBg,
                mathBg = mathBg,
                baseColor = if (item.checked == true) MaterialTheme.colorScheme.onSurfaceVariant else onSurface,
                fontScale = fontScale
            )
            if (showTrailingCursor) {
                withStyle(SpanStyle(color = primary.copy(alpha = cursorAlpha))) {
                    append(" ▍")
                }
            }
        }
        Text(
            text = annotated,
            fontSize = (15f * fontScale).sp,
            lineHeight = (23f * fontScale).sp,
            textDecoration = if (item.checked == true) TextDecoration.LineThrough else TextDecoration.None,
            color = if (item.checked == true) MaterialTheme.colorScheme.onSurfaceVariant else onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MarkdownTableCard(
    table: MarkdownBlock.TableBlock,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mathBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, outline),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                ) {
                    table.headers.forEachIndexed { colIdx, header ->
                        val align = table.alignments.getOrElse(colIdx) { TableAlignment.LEFT }
                        val annotated = buildAnnotatedString {
                            appendInlineFormatted(
                                text = header,
                                accent = primary,
                                linkColor = tertiary,
                                codeBg = codeBg,
                                mathBg = mathBg,
                                baseColor = primary,
                                fontScale = fontScale * 0.92f
                            )
                        }
                        Text(
                            text = annotated,
                            fontWeight = FontWeight.Bold,
                            fontSize = (13.5f * fontScale).sp,
                            lineHeight = (19f * fontScale).sp,
                            textAlign = align.toTextAlign(),
                            color = primary,
                            modifier = Modifier
                                .widthIn(min = 104.dp, max = 260.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = outline)

                // Body Rows
                table.rows.forEachIndexed { rowIdx, row ->
                    val rowBg = if (rowIdx % 2 == 1) {
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.45f)
                    } else {
                        Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                    ) {
                        row.forEachIndexed { colIdx, cell ->
                            val align = table.alignments.getOrElse(colIdx) { TableAlignment.LEFT }
                            val annotated = buildAnnotatedString {
                                appendInlineFormatted(
                                    text = cell,
                                    accent = primary,
                                    linkColor = tertiary,
                                    codeBg = codeBg,
                                    mathBg = mathBg,
                                    baseColor = onSurface,
                                    fontScale = fontScale * 0.92f
                                )
                            }
                            Text(
                                text = annotated,
                                fontSize = (13.5f * fontScale).sp,
                                lineHeight = (20f * fontScale).sp,
                                textAlign = align.toTextAlign(),
                                color = onSurface,
                                modifier = Modifier
                                    .widthIn(min = 104.dp, max = 260.dp)
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                    if (rowIdx != table.rows.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = outline.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

private fun TableAlignment.toTextAlign(): TextAlign = when (this) {
    TableAlignment.LEFT -> TextAlign.Start
    TableAlignment.CENTER -> TextAlign.Center
    TableAlignment.RIGHT -> TextAlign.End
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    fontScale: Float,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "复制代码",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = code,
                    fontFamily = MonoFontFamily,
                    fontSize = (13f * fontScale).sp,
                    lineHeight = (20f * fontScale).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun AnnotatedString.Builder.appendInlineFormatted(
    text: String,
    accent: Color,
    linkColor: Color,
    codeBg: Color,
    mathBg: Color,
    baseColor: Color,
    fontScale: Float
) {
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            // Inline math: \( ... \)
            text.startsWith("\\(", i) -> {
                val end = text.indexOf("\\)", i + 2)
                if (end != -1) {
                    val latex = text.substring(i + 2, end)
                    val formatted = LatexMathParser.formatInlineMath(latex)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = (15.5f * fontScale).sp,
                            color = accent,
                            background = mathBg
                        )
                    ) {
                        append(" $formatted ")
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            // Inline math: $ ... $ (not $$)
            text[i] == '$' && (i + 1 < len && text[i + 1] != '$') && (i == 0 || text[i - 1] != '\\') -> {
                val end = findClosingInlineDollar(text, i + 1)
                if (end != -1) {
                    val latex = text.substring(i + 1, end)
                    val formatted = LatexMathParser.formatInlineMath(latex)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = (15.5f * fontScale).sp,
                            color = accent,
                            background = mathBg
                        )
                    ) {
                        append(" $formatted ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            // Bold-Italic ***...***
            text.startsWith("***", i) -> {
                val end = text.indexOf("***", i + 3)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            color = baseColor
                        )
                    ) {
                        appendInlineFormatted(
                            text.substring(i + 3, end),
                            accent, linkColor, codeBg, mathBg, baseColor, fontScale
                        )
                    }
                    i = end + 3
                } else {
                    append(text[i])
                    i++
                }
            }

            // Bold **...**
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor)) {
                        appendInlineFormatted(
                            text.substring(i + 2, end),
                            accent, linkColor, codeBg, mathBg, baseColor, fontScale
                        )
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            // Strikethrough ~~...~~
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            // Inline code `...`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = MonoFontFamily,
                            fontSize = (13f * fontScale).sp,
                            color = accent,
                            background = codeBg
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            // Markdown Link [label](url)
            text[i] == '[' -> {
                val closeBracket = text.indexOf("](", i + 1)
                val closeParen = if (closeBracket != -1) text.indexOf(')', closeBracket + 2) else -1
                if (closeBracket != -1 && closeParen != -1) {
                    val label = text.substring(i + 1, closeBracket)
                    withStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append(label)
                    }
                    i = closeParen + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            // Italic *...*
            text[i] == '*' && (i == 0 || text[i - 1] != '*') -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1 && end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private fun findClosingInlineDollar(text: String, startIndex: Int): Int {
    var idx = startIndex
    while (idx < text.length) {
        if (text[idx] == '\n') return -1
        if (text[idx] == '$' && text[idx - 1] != '\\') {
            if (idx > startIndex) return idx
            return -1
        }
        idx++
    }
    return -1
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StructuredAnalysisCard(
    result: StructuredAnalysisResult,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = result.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = "置信度 · ${result.confidence}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (result.summary.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (result.keyPoints.isNotEmpty()) {
            Text(
                text = "核心洞察",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                result.keyPoints.forEach { point ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = point,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (result.actionItems.isNotEmpty()) {
            Text(
                text = "行动建议",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                result.actionItems.forEach { action ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = action,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (result.tags.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                result.tags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

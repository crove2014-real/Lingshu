package com.example.ui.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MonoFontFamily

@Composable
fun DisplayMathBlockCard(
    latex: String,
    fontScale: Float = 1f,
    showRawSource: Boolean = false,
    onCopyLatex: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parsedNode = remember(latex) { LatexMathParser.parse(latex) }
    val mathColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Functions,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "LaTeX 公式",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor
                    )
                }
                IconButton(onClick = onCopyLatex) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "复制 LaTeX 公式源码",
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                MathNodeView(
                    node = parsedNode,
                    baseSizeSp = 18f * fontScale,
                    textColor = mathColor,
                    accentColor = accentColor
                )
            }

            if (showRawSource) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = latex.trim(),
                        fontFamily = MonoFontFamily,
                        fontSize = (11.5f * fontScale).sp,
                        lineHeight = (16f * fontScale).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MathNodeView(
    node: MathNode,
    baseSizeSp: Float,
    textColor: Color,
    accentColor: Color
) {
    when (node) {
        is MathNode.Row -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                node.children.forEach { child ->
                    MathNodeView(
                        node = child,
                        baseSizeSp = baseSizeSp,
                        textColor = textColor,
                        accentColor = accentColor
                    )
                }
            }
        }

        is MathNode.Symbol -> {
            if (node.text.isNotEmpty()) {
                Text(
                    text = node.text,
                    fontFamily = FontFamily.Serif,
                    fontSize = baseSizeSp.sp,
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    color = textColor,
                    softWrap = false
                )
            }
        }

        is MathNode.Text -> {
            if (node.text.isNotEmpty()) {
                Text(
                    text = node.text,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (baseSizeSp * 0.88f).sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 1.dp)
                )
            }
        }

        is MathNode.Space -> {
            if (node.widthEm > 0f) {
                Spacer(Modifier.width((baseSizeSp * node.widthEm * 0.55f).dp))
            }
        }

        is MathNode.Fraction -> {
            val childSize = (baseSizeSp * 0.82f).coerceAtLeast(10f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(IntrinsicSize.Max)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MathNodeView(node.numerator, childSize, textColor, accentColor)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.3.dp)
                        .background(textColor.copy(alpha = 0.85f))
                )
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MathNodeView(node.denominator, childSize, textColor, accentColor)
                }
            }
        }

        is MathNode.Sqrt -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .height(IntrinsicSize.Min)
            ) {
                if (node.index != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Top)
                            .padding(end = 1.dp, top = 1.dp)
                    ) {
                        MathNodeView(
                            node = node.index,
                            baseSizeSp = (baseSizeSp * 0.58f).coerceAtLeast(9f),
                            textColor = textColor,
                            accentColor = accentColor
                        )
                    }
                }
                Canvas(
                    modifier = Modifier
                        .width((baseSizeSp * 0.65f).dp)
                        .fillMaxHeight()
                ) {
                    val w = size.width
                    val h = size.height.coerceAtLeast(16f)
                    val path = Path().apply {
                        moveTo(0f, h * 0.58f)
                        lineTo(w * 0.25f, h * 0.52f)
                        lineTo(w * 0.52f, h * 0.92f)
                        lineTo(w, h * 0.06f)
                    }
                    drawPath(
                        path = path,
                        color = textColor,
                        style = Stroke(
                            width = 2.2f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
                Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.3.dp)
                            .background(textColor)
                    )
                    Box(modifier = Modifier.padding(start = 3.dp, end = 4.dp, top = 2.dp)) {
                        MathNodeView(
                            node = node.radicand,
                            baseSizeSp = (baseSizeSp * 0.92f).coerceAtLeast(11f),
                            textColor = textColor,
                            accentColor = accentColor
                        )
                    }
                }
            }
        }

        is MathNode.Script -> {
            val scriptSize = (baseSizeSp * 0.66f).coerceAtLeast(9.5f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MathNodeView(node.base, baseSizeSp, textColor, accentColor)
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.padding(start = 1.dp)
                ) {
                    if (node.sup != null) {
                        Box(modifier = Modifier.padding(bottom = 2.dp)) {
                            MathNodeView(node.sup, scriptSize, textColor, accentColor)
                        }
                    } else {
                        Spacer(Modifier.height((baseSizeSp * 0.35f).dp))
                    }
                    if (node.sub != null) {
                        Box(modifier = Modifier.padding(top = 2.dp)) {
                            MathNodeView(node.sub, scriptSize, textColor, accentColor)
                        }
                    } else {
                        Spacer(Modifier.height((baseSizeSp * 0.25f).dp))
                    }
                }
            }
        }

        is MathNode.BigOp -> {
            val limitSize = (baseSizeSp * 0.62f).coerceAtLeast(9.5f)
            val isWordOp = node.operator.firstOrNull()?.isLetter() == true
            val opFontSize = if (isWordOp) baseSizeSp * 0.92f else baseSizeSp * 1.48f
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                if (node.upper != null) {
                    MathNodeView(node.upper, limitSize, textColor, accentColor)
                }
                Text(
                    text = node.operator,
                    fontFamily = if (isWordOp) FontFamily.SansSerif else FontFamily.Serif,
                    fontSize = opFontSize.sp,
                    fontWeight = if (isWordOp) FontWeight.SemiBold else FontWeight.Normal,
                    color = accentColor,
                    softWrap = false
                )
                if (node.lower != null) {
                    MathNodeView(node.lower, limitSize, textColor, accentColor)
                }
            }
        }

        is MathNode.Accent -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(IntrinsicSize.Max)
            ) {
                when (node.accent) {
                    "overline", "bar" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.2.dp)
                                .background(textColor)
                        )
                        Spacer(Modifier.height(1.dp))
                        MathNodeView(node.base, baseSizeSp, textColor, accentColor)
                    }

                    "underline" -> {
                        MathNodeView(node.base, baseSizeSp, textColor, accentColor)
                        Spacer(Modifier.height(1.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.2.dp)
                                .background(textColor)
                        )
                    }

                    else -> {
                        val mark = when (node.accent) {
                            "hat" -> "^"
                            "vec" -> "→"
                            "tilde" -> "~"
                            "dot" -> "·"
                            "ddot" -> "··"
                            else -> ""
                        }
                        if (mark.isNotEmpty()) {
                            Text(
                                text = mark,
                                fontSize = (baseSizeSp * 0.62f).sp,
                                lineHeight = (baseSizeSp * 0.55f).sp,
                                color = textColor,
                                softWrap = false
                            )
                        }
                        MathNodeView(node.base, baseSizeSp, textColor, accentColor)
                    }
                }
            }
        }

        is MathNode.Delimited -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(IntrinsicSize.Min)
            ) {
                if (node.left.isNotEmpty()) {
                    ScalableDelimiter(
                        symbol = node.left,
                        color = textColor,
                        baseSizeSp = baseSizeSp
                    )
                }
                Box(modifier = Modifier.padding(horizontal = 2.dp)) {
                    MathNodeView(node.body, baseSizeSp, textColor, accentColor)
                }
                if (node.right.isNotEmpty()) {
                    ScalableDelimiter(
                        symbol = node.right,
                        color = textColor,
                        baseSizeSp = baseSizeSp
                    )
                }
            }
        }

        is MathNode.Matrix -> {
            val cellSize = (baseSizeSp * 0.88f).coerceAtLeast(11f)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(IntrinsicSize.Min)
            ) {
                if (node.leftDelim.isNotEmpty()) {
                    ScalableDelimiter(
                        symbol = node.leftDelim,
                        color = textColor,
                        baseSizeSp = baseSizeSp
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = if (node.alignLeft) Alignment.Start else Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    node.rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { cell ->
                                MathNodeView(cell, cellSize, textColor, accentColor)
                            }
                        }
                    }
                }
                if (node.rightDelim.isNotEmpty()) {
                    ScalableDelimiter(
                        symbol = node.rightDelim,
                        color = textColor,
                        baseSizeSp = baseSizeSp
                    )
                }
            }
        }
    }
}

@Composable
private fun ScalableDelimiter(
    symbol: String,
    color: Color,
    baseSizeSp: Float
) {
    when (symbol) {
        "[", "]", "(", ")", "{", "}", "|", "‖" -> {
            Canvas(
                modifier = Modifier
                    .width(if (symbol == "‖") 10.dp else 8.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
            ) {
                val w = size.width
                val h = size.height.coerceAtLeast(18f)
                val stroke = Stroke(width = 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                when (symbol) {
                    "[" -> {
                        val p = Path().apply {
                            moveTo(w * 0.85f, 0f)
                            lineTo(w * 0.2f, 0f)
                            lineTo(w * 0.2f, h)
                            lineTo(w * 0.85f, h)
                        }
                        drawPath(p, color, style = stroke)
                    }
                    "]" -> {
                        val p = Path().apply {
                            moveTo(w * 0.15f, 0f)
                            lineTo(w * 0.8f, 0f)
                            lineTo(w * 0.8f, h)
                            lineTo(w * 0.15f, h)
                        }
                        drawPath(p, color, style = stroke)
                    }
                    "(" -> {
                        val p = Path().apply {
                            moveTo(w * 0.85f, 0f)
                            quadraticTo(w * 0.05f, h * 0.5f, w * 0.85f, h)
                        }
                        drawPath(p, color, style = stroke)
                    }
                    ")" -> {
                        val p = Path().apply {
                            moveTo(w * 0.15f, 0f)
                            quadraticTo(w * 0.95f, h * 0.5f, w * 0.15f, h)
                        }
                        drawPath(p, color, style = stroke)
                    }
                    "{" -> {
                        val p = Path().apply {
                            moveTo(w * 0.9f, 0f)
                            quadraticTo(w * 0.45f, 0f, w * 0.45f, h * 0.25f)
                            lineTo(w * 0.45f, h * 0.42f)
                            quadraticTo(w * 0.45f, h * 0.5f, w * 0.1f, h * 0.5f)
                            quadraticTo(w * 0.45f, h * 0.5f, w * 0.45f, h * 0.58f)
                            lineTo(w * 0.45f, h * 0.75f)
                            quadraticTo(w * 0.45f, h, w * 0.9f, h)
                        }
                        drawPath(p, color, style = stroke)
                    }
                    "}" -> {
                        val p = Path().apply {
                            moveTo(w * 0.1f, 0f)
                            quadraticTo(w * 0.55f, 0f, w * 0.55f, h * 0.25f)
                            lineTo(w * 0.55f, h * 0.42f)
                            quadraticTo(w * 0.55f, h * 0.5f, w * 0.9f, h * 0.5f)
                            quadraticTo(w * 0.55f, h * 0.5f, w * 0.55f, h * 0.58f)
                            lineTo(w * 0.55f, h * 0.75f)
                            quadraticTo(w * 0.55f, h, w * 0.1f, h)
                        }
                        drawPath(p, color, style = stroke)
                    }
                    "|" -> {
                        drawLine(color, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 2.1f)
                    }
                    "‖" -> {
                        drawLine(color, Offset(w * 0.3f, 0f), Offset(w * 0.3f, h), strokeWidth = 2f)
                        drawLine(color, Offset(w * 0.7f, 0f), Offset(w * 0.7f, h), strokeWidth = 2f)
                    }
                }
            }
        }

        else -> {
            Text(
                text = symbol,
                fontFamily = FontFamily.Serif,
                fontSize = (baseSizeSp * 1.15f).sp,
                color = color,
                softWrap = false
            )
        }
    }
}

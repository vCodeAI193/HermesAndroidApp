package com.hermes.androidclient.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Renders a subset of Markdown: **bold**, *italic*, `inline code`,
 * fenced code blocks, headings (#/##/###), and bullet lists (- / *).
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.bodyMedium
) {
    val codeBlockBackground = MaterialTheme.colorScheme.surfaceVariant
    val codeBlockOnBackground = MaterialTheme.colorScheme.onSurfaceVariant

    val segments = parseMarkdownSegments(text)

    androidx.compose.foundation.layout.Column(modifier = modifier) {
        segments.forEach { segment ->
            when (segment) {
                is MarkdownSegment.CodeBlock -> {
                    Surface(
                        color = codeBlockBackground,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = segment.code,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = codeBlockOnBackground
                            )
                        }
                    }
                }
                is MarkdownSegment.InlineText -> {
                    Text(
                        text = parseInlineMarkdown(segment.text, textColor),
                        style = style,
                        color = textColor
                    )
                }
            }
        }
    }
}

private sealed interface MarkdownSegment {
    data class CodeBlock(val code: String) : MarkdownSegment
    data class InlineText(val text: String) : MarkdownSegment
}

private fun parseMarkdownSegments(raw: String): List<MarkdownSegment> {
    val segments = mutableListOf<MarkdownSegment>()
    val lines = raw.lines()
    var i = 0
    val inlineBuffer = StringBuilder()

    fun flushInline() {
        if (inlineBuffer.isNotEmpty()) {
            segments.add(MarkdownSegment.InlineText(inlineBuffer.toString().trimEnd('\n')))
            inlineBuffer.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        if (line.trimStart().startsWith("```")) {
            flushInline()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            segments.add(MarkdownSegment.CodeBlock(codeLines.joinToString("\n")))
        } else {
            inlineBuffer.append(line)
            if (i < lines.size - 1) inlineBuffer.append('\n')
        }
        i++
    }
    flushInline()
    return segments
}

private fun parseInlineMarkdown(text: String, baseColor: Color): AnnotatedString {
    return buildAnnotatedString {
        val lines = text.lines()
        lines.forEachIndexed { lineIdx, rawLine ->
            val (prefix, line) = resolveLinePrefix(rawLine)
            if (prefix.isNotEmpty()) append(prefix)
            applyInlineSpans(line, baseColor)
            if (lineIdx < lines.lastIndex) append('\n')
        }
    }
}

private fun resolveLinePrefix(line: String): Pair<String, String> {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("### ") -> Pair("", line) // handled via span below
        trimmed.startsWith("## ") -> Pair("", line)
        trimmed.startsWith("# ") -> Pair("", line)
        trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Pair("• ", trimmed.drop(2))
        else -> Pair("", line)
    }
}

private fun AnnotatedString.Builder.applyInlineSpans(line: String, baseColor: Color) {
    // Detect heading level from line prefix
    val headingMatch = Regex("^(#{1,3}) (.+)$").find(line)
    if (headingMatch != null) {
        val level = headingMatch.groupValues[1].length
        val content = headingMatch.groupValues[2]
        val (weight, sizeSp) = when (level) {
            1 -> FontWeight.Bold to 20f
            2 -> FontWeight.Bold to 17f
            else -> FontWeight.SemiBold to 15f
        }
        pushStyle(SpanStyle(fontWeight = weight, fontSize = sizeSp.sp))
        append(content)
        pop()
        return
    }

    // Inline parsing: **bold**, *italic*, `code`
    val pattern = Regex("""\*\*(.+?)\*\*|\*(.+?)\*|_(.+?)_|`(.+?)`""")
    var cursor = 0
    for (match in pattern.findAll(line)) {
        if (match.range.first > cursor) append(line.substring(cursor, match.range.first))
        when {
            match.groupValues[1].isNotEmpty() -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(match.groupValues[1])
                pop()
            }
            match.groupValues[2].isNotEmpty() -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(match.groupValues[2])
                pop()
            }
            match.groupValues[3].isNotEmpty() -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(match.groupValues[3])
                pop()
            }
            match.groupValues[4].isNotEmpty() -> {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp))
                append(match.groupValues[4])
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < line.length) append(line.substring(cursor))
}

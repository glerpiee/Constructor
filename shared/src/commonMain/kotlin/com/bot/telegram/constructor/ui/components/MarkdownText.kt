package com.bot.telegram.constructor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private enum class MdBlockKind { Paragraph, Heading, Bullet, Numbered, Quote, Code, Divider }

private data class MdBlock(
    val kind: MdBlockKind,
    val text: String,
    val level: Int = 0,
    val marker: String = "",
)

internal data class InlinePalette(
    val codeBackground: Color,
    val codeContent: Color,
    val codeBorder: Color,
    val link: Color,
)

/** Splits Markdown source into block-level elements (headings, lists, quotes, fenced code, paragraphs). */
private fun parseMarkdownBlocks(source: String): List<MdBlock> {
    val lines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val blocks = mutableListOf<MdBlock>()
    val code = StringBuilder()
    var inCode = false
    val headingRegex = Regex("^(#{1,6})\\s+(.*)$")
    val bulletRegex = Regex("^[-*+•]\\s+(.*)$")
    val numberedRegex = Regex("^(\\d+)[.)]\\s+(.*)$")
    for (raw in lines) {
        val trimmed = raw.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks += MdBlock(MdBlockKind.Code, code.toString().trimEnd('\n'))
                code.clear()
                inCode = false
            } else inCode = true
            continue
        }
        if (inCode) {
            code.append(raw).append('\n')
            continue
        }
        val heading = headingRegex.find(trimmed)
        val bullet = bulletRegex.find(trimmed)
        val numbered = numberedRegex.find(trimmed)
        when {
            heading != null -> blocks += MdBlock(MdBlockKind.Heading, heading.groupValues[2].trim(), level = heading.groupValues[1].length)
            trimmed.isEmpty() -> Unit
            trimmed == "---" || trimmed == "***" || trimmed == "___" -> blocks += MdBlock(MdBlockKind.Divider, "")
            trimmed.startsWith(">") -> blocks += MdBlock(MdBlockKind.Quote, trimmed.removePrefix(">").trimStart())
            bullet != null -> blocks += MdBlock(MdBlockKind.Bullet, bullet.groupValues[1], marker = "•")
            numbered != null -> blocks += MdBlock(MdBlockKind.Numbered, numbered.groupValues[2], marker = numbered.groupValues[1] + ".")
            else -> blocks += MdBlock(MdBlockKind.Paragraph, trimmed)
        }
    }
    if (inCode && code.isNotBlank()) blocks += MdBlock(MdBlockKind.Code, code.toString().trimEnd('\n'))
    return blocks
}

private fun AnnotatedString.Builder.appendInline(text: String, style: SpanStyle, palette: InlinePalette) {
    var i = 0
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) {
            pushStyle(style)
            append(plain.toString())
            pop()
            plain.clear()
        }
    }
    while (i < text.length) {
        val ch = text[i]
        val two = if (i + 1 < text.length) text.substring(i, i + 2) else ""
        when {
            two == "**" || two == "__" -> {
                val end = text.indexOf(two, i + 2)
                if (end > i + 2) {
                    flush()
                    appendInline(text.substring(i + 2, end), style.merge(SpanStyle(fontWeight = FontWeight.Bold)), palette)
                    i = end + 2
                } else {
                    plain.append(ch); i++
                }
            }
            two == "~~" -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    flush()
                    appendInline(text.substring(i + 2, end), style.merge(SpanStyle(textDecoration = TextDecoration.LineThrough)), palette)
                    i = end + 2
                } else {
                    plain.append(ch); i++
                }
            }
            ch == '*' || ch == '_' -> {
                val insideWord = ch == '_' && i > 0 && i + 1 < text.length && text[i - 1].isLetterOrDigit() && text[i + 1].isLetterOrDigit()
                if (insideWord) {
                    plain.append(ch); i++
                } else {
                    val end = text.indexOf(ch, i + 1)
                    val looksLikeEmphasis = end > i + 1 && !text[i + 1].isWhitespace() && !text[end - 1].isWhitespace() && text.getOrNull(end + 1) != ch
                    if (looksLikeEmphasis) {
                        flush()
                        appendInline(text.substring(i + 1, end), style.merge(SpanStyle(fontStyle = FontStyle.Italic)), palette)
                        i = end + 1
                    } else {
                        plain.append(ch); i++
                    }
                }
            }
            ch == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i) {
                    flush()
                    pushStyle(
                        style.merge(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = palette.codeBackground,
                                color = palette.codeContent,
                            ),
                        ),
                    )
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else {
                    plain.append(ch); i++
                }
            }
            ch == '[' -> {
                val close = text.indexOf(']', i + 1)
                val paren = if (close > i && text.getOrNull(close + 1) == '(') text.indexOf(')', close + 2) else -1
                if (close > i && paren > close) {
                    flush()
                    appendInline(
                        text.substring(i + 1, close),
                        style.merge(SpanStyle(color = palette.link, textDecoration = TextDecoration.Underline)),
                        palette,
                    )
                    i = paren + 1
                } else {
                    plain.append(ch); i++
                }
            }
            else -> {
                plain.append(ch); i++
            }
        }
    }
    flush()
}

private fun inlineMarkdown(text: String, palette: InlinePalette): AnnotatedString =
    buildAnnotatedString { appendInline(text, SpanStyle(), palette) }

/**
 * Renders Markdown (bold, italic, strikethrough, inline code, headings, lists, quotes and fenced code)
 * as native Compose text instead of raw asterisks and hashes.
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    maxChars: Int = Int.MAX_VALUE,
) {
    val shown = remember(text, maxChars) {
        if (maxChars >= text.length) text else text.take(maxChars.coerceAtLeast(0))
    }
    val cs = MaterialTheme.colorScheme
    val palette = remember(cs) {
        InlinePalette(
            codeBackground = cs.surfaceContainerHighest,
            codeContent = cs.onSurface,
            codeBorder = cs.outlineVariant.copy(alpha = 0.6f),
            link = cs.primary,
        )
    }
    val blocks = remember(shown) { parseMarkdownBlocks(shown) }
    val baseStyle = if (color == Color.Unspecified) style else style.copy(color = color)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        blocks.forEach { block ->
            when (block.kind) {
                MdBlockKind.Paragraph -> Text(
                    inlineMarkdown(block.text, palette),
                    style = baseStyle,
                )
                MdBlockKind.Heading -> {
                    val headingStyle = when {
                        block.level <= 1 -> MaterialTheme.typography.titleLarge
                        block.level == 2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }.copy(color = baseStyle.color, fontWeight = FontWeight.Bold)
                    Text(inlineMarkdown(block.text, palette), style = headingStyle)
                }
                MdBlockKind.Bullet, MdBlockKind.Numbered -> Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        block.marker,
                        style = baseStyle.copy(fontWeight = FontWeight.Bold, color = cs.primary),
                        modifier = Modifier.widthIn(min = 14.dp),
                    )
                    Text(inlineMarkdown(block.text, palette), style = baseStyle, modifier = Modifier.weight(1f))
                }
                MdBlockKind.Quote -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .heightIn(min = 20.dp)
                            .background(cs.primary, RoundedCornerShape(2.dp)),
                    )
                    Text(
                        inlineMarkdown(block.text, palette),
                        style = baseStyle.copy(color = cs.onSurfaceVariant),
                        modifier = Modifier.weight(1f),
                    )
                }
                MdBlockKind.Code -> Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cs.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        block.text,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurface,
                        ),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                MdBlockKind.Divider -> HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
            }
        }
    }
}

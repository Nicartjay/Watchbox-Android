package space.nicart.watchbox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.sp
import space.nicart.watchbox.core.ui.wb

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val indent: Int, val text: String) : MarkdownBlock
    data class Numbered(val number: String, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

internal sealed interface InlineMarkdownToken {
    data class Plain(val text: String) : InlineMarkdownToken
    data class Bold(val text: String) : InlineMarkdownToken
    data class Italic(val text: String) : InlineMarkdownToken
    data class BoldItalic(val text: String) : InlineMarkdownToken
    data class Strike(val text: String) : InlineMarkdownToken
    data class Code(val text: String) : InlineMarkdownToken
    data class Link(val label: String, val url: String) : InlineMarkdownToken
}

private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+?)\s*#*$""")
private val BULLET_REGEX = Regex("""^(\s*)[-*+•]\s+(.+)$""")
private val NUMBERED_REGEX = Regex("""^\s*(\d+)[.)]\s+(.+)$""")
private val QUOTE_REGEX = Regex("""^\s*>\s?(.*)$""")
private val DIVIDER_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
private val INLINE_TOKEN_REGEX = Regex(
    """\*\*\*(.+?)\*\*\*|___(.+?)___|\*\*(.+?)\*\*|__(.+?)__|~~(.+?)~~|`([^`]+)`|\[([^\]]+)]\(([^)]+)\)|(?<!\*)\*(?!\s)(.+?)(?<!\s)\*(?!\*)|(?<!\w)_(?!\s)(.+?)(?<!\s)_(?!\w)""",
)

/**
 * Parses common GitHub-Flavored Markdown release-note blocks (headings, bullets, numbered lists,
 * blockquotes, dividers, and paragraphs) without adding external library dependencies.
 */
internal fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = ArrayList<MarkdownBlock>()
    val paragraphBuffer = StringBuilder()

    fun flushParagraph() {
        val text = paragraphBuffer.toString().trim()
        if (text.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(text))
        }
        paragraphBuffer.clear()
    }

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }

        if (DIVIDER_REGEX.matches(trimmed)) {
            flushParagraph()
            blocks.add(MarkdownBlock.Divider)
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim(),
                ),
            )
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val leadingSpaces = bulletMatch.groupValues[1].replace("\t", "  ").length
            blocks.add(
                MarkdownBlock.Bullet(
                    indent = (leadingSpaces / 2).coerceIn(0, 2),
                    text = bulletMatch.groupValues[2].trim(),
                ),
            )
            continue
        }

        val numberedMatch = NUMBERED_REGEX.matchEntire(line)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Numbered(
                    number = numberedMatch.groupValues[1],
                    text = numberedMatch.groupValues[2].trim(),
                ),
            )
            continue
        }

        val quoteMatch = QUOTE_REGEX.matchEntire(line)
        if (quoteMatch != null) {
            flushParagraph()
            val text = quoteMatch.groupValues[1].trim()
            if (text.isNotEmpty()) {
                blocks.add(MarkdownBlock.Quote(text))
            }
            continue
        }

        if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append(' ')
        paragraphBuffer.append(trimmed)
    }

    flushParagraph()
    return blocks
}

/**
 * Tokenizes inline markdown emphasis (`**bold**`, `*italic*`, `***both***`, `~~strike~~`,
 * `` `code` ``, and `[label](url)`) so raw syntax symbols are never shown to the user.
 */
internal fun parseInlineMarkdownTokens(text: String): List<InlineMarkdownToken> {
    if (text.isEmpty()) return emptyList()
    val out = ArrayList<InlineMarkdownToken>()
    var cursor = 0

    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            out.add(InlineMarkdownToken.Plain(text.substring(cursor, match.range.first)))
        }
        val token = when {
            match.groupValues[1].isNotEmpty() -> InlineMarkdownToken.BoldItalic(match.groupValues[1])
            match.groupValues[2].isNotEmpty() -> InlineMarkdownToken.BoldItalic(match.groupValues[2])
            match.groupValues[3].isNotEmpty() -> InlineMarkdownToken.Bold(match.groupValues[3])
            match.groupValues[4].isNotEmpty() -> InlineMarkdownToken.Bold(match.groupValues[4])
            match.groupValues[5].isNotEmpty() -> InlineMarkdownToken.Strike(match.groupValues[5])
            match.groupValues[6].isNotEmpty() -> InlineMarkdownToken.Code(match.groupValues[6])
            match.groupValues[7].isNotEmpty() -> InlineMarkdownToken.Link(
                label = match.groupValues[7],
                url = match.groupValues[8],
            )
            match.groupValues[9].isNotEmpty() -> InlineMarkdownToken.Italic(match.groupValues[9])
            match.groupValues[10].isNotEmpty() -> InlineMarkdownToken.Italic(match.groupValues[10])
            else -> InlineMarkdownToken.Plain(match.value)
        }
        out.add(token)
        cursor = match.range.last + 1
    }

    if (cursor < text.length) {
        out.add(InlineMarkdownToken.Plain(text.substring(cursor)))
    }
    return out
}

private val MARKDOWN_ESCAPE_REGEX = Regex("""\\([\\`*_{}\[\]()#+\-.!<>])""")

private fun String.unescapeMarkdown(): String = replace(MARKDOWN_ESCAPE_REGEX, "$1")

internal fun buildInlineMarkdownString(
    text: String,
    strongColor: Color,
    accentColor: Color,
    codeBgColor: Color,
): AnnotatedString = buildAnnotatedString {
    parseInlineMarkdownTokens(text).forEach { token ->
        when (token) {
            is InlineMarkdownToken.Plain -> append(token.text.unescapeMarkdown())
            is InlineMarkdownToken.Bold -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = strongColor))
                append(token.text.unescapeMarkdown())
                pop()
            }
            is InlineMarkdownToken.Italic -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(token.text.unescapeMarkdown())
                pop()
            }
            is InlineMarkdownToken.BoldItalic -> {
                pushStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        color = strongColor,
                    ),
                )
                append(token.text.unescapeMarkdown())
                pop()
            }
            is InlineMarkdownToken.Strike -> {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(token.text.unescapeMarkdown())
                pop()
            }
            is InlineMarkdownToken.Code -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = strongColor,
                        background = codeBgColor,
                    ),
                )
                append(" ${token.text} ")
                pop()
            }
            is InlineMarkdownToken.Link -> {
                pushStyle(
                    SpanStyle(
                        color = accentColor,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline,
                    ),
                )
                append(token.label.unescapeMarkdown())
                pop()
            }
        }
    }
}

/**
 * Renders GitHub-style Markdown (headings, bullets, numbered lists, bold/italic, inline code,
 * links, blockquotes, and dividers) cleanly in WatchBox's editorial theme.
 */
@Composable
fun WbMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    bodyStyle: TextStyle = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
    textColor: Color = MaterialTheme.wb.colors.textSecondary,
) {
    val tokens = MaterialTheme.wb
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val strongColor = tokens.colors.textPrimary
    val accentColor = tokens.colors.accent
    val codeBgColor = tokens.colors.surfaceContainerHigh

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        2 -> MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        else -> MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = remember(block.text, strongColor, accentColor, codeBgColor) {
                            buildInlineMarkdownString(block.text, strongColor, accentColor, codeBgColor)
                        },
                        style = headingStyle,
                        color = strongColor,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = if (block.indent == 0) "•" else "◦",
                            style = bodyStyle.copy(fontWeight = FontWeight.Bold),
                            color = accentColor,
                        )
                        Text(
                            text = remember(block.text, strongColor, accentColor, codeBgColor) {
                                buildInlineMarkdownString(block.text, strongColor, accentColor, codeBgColor)
                            },
                            style = bodyStyle,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = bodyStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                        )
                        Text(
                            text = remember(block.text, strongColor, accentColor, codeBgColor) {
                                buildInlineMarkdownString(block.text, strongColor, accentColor, codeBgColor)
                            },
                            style = bodyStyle,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.colors.surfaceContainerHigh.copy(alpha = 0.55f))
                            .padding(vertical = 6.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(accentColor.copy(alpha = 0.75f)),
                        )
                        Text(
                            text = remember(block.text, strongColor, accentColor, codeBgColor) {
                                buildInlineMarkdownString(block.text, strongColor, accentColor, codeBgColor)
                            },
                            style = bodyStyle.copy(fontStyle = FontStyle.Italic),
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = tokens.colors.borderSubtle,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = remember(block.text, strongColor, accentColor, codeBgColor) {
                            buildInlineMarkdownString(block.text, strongColor, accentColor, codeBgColor)
                        },
                        style = bodyStyle,
                        color = textColor,
                    )
                }
            }
        }
    }
}

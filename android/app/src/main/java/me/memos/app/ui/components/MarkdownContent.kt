package me.memos.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class MdBlock {
    data class Code(val code: String, val language: String = "") : MdBlock()
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Bullet(val text: String, val indent: Int = 0) : MdBlock()
    data class Numbered(val number: String, val text: String, val indent: Int = 0) : MdBlock()
    data class Task(val checked: Boolean, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data object Blank : MdBlock()
}

@Composable
fun MemoMarkdown(
    content: String,
    modifier: Modifier = Modifier,
    onTagClick: ((String) -> Unit)? = null,
) {
    val blocks = remember(content) { parseBlocks(content) }
    val context = LocalContext.current

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Code -> CodeBlock(block)
                is MdBlock.Heading -> HeadingBlock(block, onTagClick = onTagClick) { openUrl(context, it) }
                is MdBlock.Quote -> QuoteBlock(block, onTagClick = onTagClick) { openUrl(context, it) }
                is MdBlock.Bullet -> BulletBlock(block, onTagClick = onTagClick) { openUrl(context, it) }
                is MdBlock.Numbered -> NumberedBlock(block, onTagClick = onTagClick) { openUrl(context, it) }
                is MdBlock.Task -> TaskBlock(block, onTagClick = onTagClick) { openUrl(context, it) }
                is MdBlock.Paragraph -> ParagraphBlock(block, onTagClick = onTagClick) { openUrl(context, it) }
                is MdBlock.Blank -> Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun CodeBlock(block: MdBlock.Code) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(12.dp),
    ) {
        if (block.language.isNotBlank()) {
            Text(
                text = block.language,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = block.code.trimEnd(),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                lineHeight = 18.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        )
    }
}

@Composable
private fun HeadingBlock(
    block: MdBlock.Heading,
    onTagClick: ((String) -> Unit)?,
    onUrlClick: (String) -> Unit,
) {
    val style = when (block.level) {
        1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    }
    InlineMarkdownText(
        text = block.text,
        style = style,
        onTagClick = onTagClick,
        onUrlClick = onUrlClick,
    )
}

@Composable
private fun QuoteBlock(
    block: MdBlock.Quote,
    onTagClick: ((String) -> Unit)?,
    onUrlClick: (String) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(
            modifier = Modifier
                .width(4.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        )
        Spacer(Modifier.width(10.dp))
        InlineMarkdownText(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            onTagClick = onTagClick,
            onUrlClick = onUrlClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BulletBlock(
    block: MdBlock.Bullet,
    onTagClick: ((String) -> Unit)?,
    onUrlClick: (String) -> Unit,
) {
    Row(modifier = Modifier.padding(start = (block.indent * 12).dp)) {
        Text("• ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        InlineMarkdownText(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            onTagClick = onTagClick,
            onUrlClick = onUrlClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun NumberedBlock(
    block: MdBlock.Numbered,
    onTagClick: ((String) -> Unit)?,
    onUrlClick: (String) -> Unit,
) {
    Row(modifier = Modifier.padding(start = (block.indent * 12).dp)) {
        Text(
            "${block.number}. ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        InlineMarkdownText(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            onTagClick = onTagClick,
            onUrlClick = onUrlClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TaskBlock(
    block: MdBlock.Task,
    onTagClick: ((String) -> Unit)?,
    onUrlClick: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.Top) {
        // Read-only visual checkbox (editing happens via memo edit / server state).
        Checkbox(checked = block.checked, onCheckedChange = null, modifier = Modifier.padding(end = 4.dp))
        InlineMarkdownText(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            onTagClick = onTagClick,
            onUrlClick = onUrlClick,
            modifier = Modifier
                .weight(1f)
                .padding(top = 12.dp),
        )
    }
}

@Composable
private fun ParagraphBlock(
    block: MdBlock.Paragraph,
    onTagClick: ((String) -> Unit)?,
    onUrlClick: (String) -> Unit,
) {
    InlineMarkdownText(
        text = block.text,
        style = MaterialTheme.typography.bodyMedium,
        onTagClick = onTagClick,
        onUrlClick = onUrlClick,
    )
}

@Composable
private fun InlineMarkdownText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onTagClick: ((String) -> Unit)? = null,
    onUrlClick: (String) -> Unit,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val tagColor = MaterialTheme.colorScheme.secondary
    val annotated = remember(text, linkColor, codeBg, tagColor) {
        buildInlineAnnotatedString(text, linkColor, codeBg, tagColor)
    }

    @Suppress("DEPRECATION")
    ClickableText(
        text = annotated,
        modifier = modifier,
        style = style.copy(color = color),
        onClick = { offset ->
            annotated.getStringAnnotations("URL", offset, offset).firstOrNull()?.let {
                onUrlClick(it.item)
                return@ClickableText
            }
            annotated.getStringAnnotations("TAG", offset, offset).firstOrNull()?.let {
                onTagClick?.invoke(it.item)
            }
        },
    )
}

private fun buildInlineAnnotatedString(
    text: String,
    linkColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color,
    tagColor: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        // Inline code
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontSize = 13.sp,
                    ),
                ) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }

        // Bold **text**
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendInline(text.substring(i + 2, end), linkColor, codeBg, tagColor)
                }
                i = end + 2
                continue
            }
        }

        // Strikethrough ~~text~~
        if (text.startsWith("~~", i)) {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    appendInline(text.substring(i + 2, end), linkColor, codeBg, tagColor)
                }
                i = end + 2
                continue
            }
        }

        // Italic *text* (single asterisk, not **)
        if (text[i] == '*' && !text.startsWith("**", i)) {
            val end = findSingleClosing(text, i + 1, '*')
            if (end > i + 1) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    appendInline(text.substring(i + 1, end), linkColor, codeBg, tagColor)
                }
                i = end + 1
                continue
            }
        }

        // Link [text](url)
        if (text[i] == '[') {
            val closeBracket = text.indexOf(']', i + 1)
            if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen)
                    pushStringAnnotation("URL", url)
                    withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                        append(label)
                    }
                    pop()
                    i = closeParen + 1
                    continue
                }
            }
        }

        // Bare URL
        if (text.startsWith("https://", i) || text.startsWith("http://", i)) {
            val end = findUrlEnd(text, i)
            val url = text.substring(i, end)
            pushStringAnnotation("URL", url)
            withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                append(url)
            }
            pop()
            i = end
            continue
        }

        // #tag
        if (text[i] == '#' && (i == 0 || text[i - 1].isWhitespace())) {
            val end = findTagEnd(text, i + 1)
            if (end > i + 1) {
                val tag = text.substring(i + 1, end)
                pushStringAnnotation("TAG", tag)
                withStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.Medium)) {
                    append("#$tag")
                }
                pop()
                i = end
                continue
            }
        }

        append(text[i])
        i++
    }
}

private fun AnnotatedString.Builder.appendInline(
    text: String,
    linkColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color,
    tagColor: androidx.compose.ui.graphics.Color,
) {
    // Nested inline parsing for bold/italic content (links, code, tags).
    var i = 0
    while (i < text.length) {
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 13.sp)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        if (text[i] == '[') {
            val closeBracket = text.indexOf(']', i + 1)
            if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen)
                    pushStringAnnotation("URL", url)
                    withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                        append(label)
                    }
                    pop()
                    i = closeParen + 1
                    continue
                }
            }
        }
        if (text.startsWith("https://", i) || text.startsWith("http://", i)) {
            val end = findUrlEnd(text, i)
            val url = text.substring(i, end)
            pushStringAnnotation("URL", url)
            withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) { append(url) }
            pop()
            i = end
            continue
        }
        if (text[i] == '#' && (i == 0 || text[i - 1].isWhitespace())) {
            val end = findTagEnd(text, i + 1)
            if (end > i + 1) {
                val tag = text.substring(i + 1, end)
                pushStringAnnotation("TAG", tag)
                withStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.Medium)) { append("#$tag") }
                pop()
                i = end
                continue
            }
        }
        append(text[i])
        i++
    }
}

private fun findSingleClosing(text: String, start: Int, char: Char): Int {
    var i = start
    while (i < text.length) {
        if (text[i] == char) {
            if (char == '*' && text.startsWith("**", i)) {
                i += 2
                continue
            }
            return i
        }
        i++
    }
    return -1
}

private fun findUrlEnd(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        val c = text[i]
        if (c.isWhitespace() || c == ')' || c == ']' || c == '>' || c == '"' || c == '\'') break
        i++
    }
    // Trim trailing punctuation that is unlikely part of URL
    while (i > start && text[i - 1] in ".,;:!?") i--
    return i
}

private fun findTagEnd(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        val c = text[i]
        if (c.isLetterOrDigit() || c == '_' || c == '-' || c == '/') {
            i++
        } else {
            break
        }
    }
    return i
}

private fun parseBlocks(content: String): List<MdBlock> {
    val lines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]

        // Fenced code block
        if (line.trimStart().startsWith("```")) {
            val indent = line.indexOf("```")
            val language = line.trimStart().removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size) i++ // skip closing ```
            blocks.add(MdBlock.Code(codeLines.joinToString("\n"), language))
            continue
        }

        // Blank line
        if (line.isBlank()) {
            if (blocks.isNotEmpty() && blocks.last() !is MdBlock.Blank) {
                blocks.add(MdBlock.Blank)
            }
            i++
            continue
        }

        // Heading
        val headingMatch = Regex("^(#{1,6})\\s+(.*)$").matchEntire(line)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            blocks.add(MdBlock.Heading(level, headingMatch.groupValues[2]))
            i++
            continue
        }

        // Blockquote
        if (line.startsWith("> ") || line == ">") {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && (lines[i].startsWith("> ") || lines[i] == ">")) {
                quoteLines.add(lines[i].removePrefix("> ").removePrefix(">"))
                i++
            }
            blocks.add(MdBlock.Quote(quoteLines.joinToString("\n")))
            continue
        }

        // Task list
        val taskMatch = Regex("^(\\s*)- \\[([ xX])\\] (.*)$").matchEntire(line)
        if (taskMatch != null) {
            val checked = taskMatch.groupValues[2].lowercase() == "x"
            blocks.add(MdBlock.Task(checked, taskMatch.groupValues[3]))
            i++
            continue
        }

        // Bullet list
        val bulletMatch = Regex("^(\\s*)[-*+] (.*)$").matchEntire(line)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(4)
            blocks.add(MdBlock.Bullet(bulletMatch.groupValues[2], indent))
            i++
            continue
        }

        // Numbered list
        val numberMatch = Regex("^(\\s*)(\\d+)[.)] (.*)$").matchEntire(line)
        if (numberMatch != null) {
            val indent = (numberMatch.groupValues[1].length / 2).coerceAtMost(4)
            blocks.add(MdBlock.Numbered(numberMatch.groupValues[2], numberMatch.groupValues[3], indent))
            i++
            continue
        }

        // Paragraph (merge consecutive plain lines)
        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val l = lines[i]
            if (l.isBlank()) break
            if (l.trimStart().startsWith("```")) break
            if (Regex("^(#{1,6})\\s+.*$").matches(l)) break
            if (l.startsWith("> ") || l == ">") break
            if (Regex("^(\\s*)- \\[([ xX])\\] .*$").matches(l)) break
            if (Regex("^(\\s*)[-*+] .*$").matches(l)) break
            if (Regex("^(\\s*)\\d+[.)] .*$").matches(l)) break
            paraLines.add(l)
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paraLines.joinToString("\n")))
        }
    }
    return blocks.dropLastWhile { it is MdBlock.Blank }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}

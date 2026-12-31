package com.scholarbrain.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scholarbrain.app.R
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarType

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val text: String, val level: Int = 0) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Blockquote(val text: String) : MarkdownBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

object MarkdownBlockParser {

    private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")
    private val BULLET_REGEX = Regex("^(\\s*)[-*•+]\\s+(.+)$")
    private val NUMBERED_REGEX = Regex("^\\s*(\\d+)[.)]\\s+(.+)$")
    private val DIVIDER_REGEX = Regex("^\\s*([-*_]){3,}\\s*$")
    private val TABLE_SEP_REGEX = Regex("^\\|?[\\s:|-]+\\|?$")

    fun parse(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block ```lang
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing ```
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // 2. Horizontal divider
            if (DIVIDER_REGEX.matches(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // 3. Heading
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 3)
                blocks.add(MarkdownBlock.Heading(level, headingMatch.groupValues[2].trim()))
                i++
                continue
            }

            // 4. Markdown Table (header | sep | rows)
            if (trimmed.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (rowLine.isEmpty() || !rowLine.contains('|')) break
                    rows.add(splitTableRow(rowLine))
                    i++
                }
                if (headers.isNotEmpty()) {
                    blocks.add(MarkdownBlock.TableBlock(headers, rows))
                    continue
                }
            }

            // 5. Blockquote (> ...)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                blocks.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n")))
                continue
            }

            // 6. Bullet list item
            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null) {
                val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(2)
                blocks.add(MarkdownBlock.BulletItem(bulletMatch.groupValues[2].trim(), indent))
                i++
                continue
            }

            // 7. Numbered list item
            val numMatch = NUMBERED_REGEX.matchEntire(rawLine)
            if (numMatch != null) {
                blocks.add(MarkdownBlock.NumberedItem(numMatch.groupValues[1], numMatch.groupValues[2].trim()))
                i++
                continue
            }

            // 8. Paragraph (collect contiguous plain lines)
            val paraLines = mutableListOf(trimmed)
            i++
            while (i < lines.size) {
                val nextRaw = lines[i]
                val nextTrim = nextRaw.trim()
                if (nextTrim.isEmpty() ||
                    nextTrim.startsWith("```") ||
                    nextTrim.startsWith(">") ||
                    HEADING_REGEX.matches(nextTrim) ||
                    DIVIDER_REGEX.matches(nextTrim) ||
                    BULLET_REGEX.matches(nextRaw) ||
                    NUMBERED_REGEX.matches(nextRaw) ||
                    (nextTrim.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim()))
                ) {
                    break
                }
                paraLines.add(nextTrim)
                i++
            }
            blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString("\n")))
        }
        return blocks
    }

    private fun isTableSeparator(line: String): Boolean {
        return line.contains('-') && line.contains('|') && TABLE_SEP_REGEX.matches(line)
    }

    private fun splitTableRow(line: String): List<String> {
        return line.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split('|')
            .map { it.trim() }
    }
}

/**
 * Renders LLM Markdown cleanly into structured headings, bold/italic/code spans,
 * highlighted `[1]` citation pills, bullet/numbered lists, callout quotes, code cards, and tables.
 */
@Composable
fun RichMarkdownText(
    markdown: String,
    textColor: Color = ScholarColors.Ink,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { MarkdownBlockParser.parse(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> HeadingView(block, textColor)
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, textColor),
                        style = ScholarType.Body,
                        color = textColor
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.level * 12).dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 9.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (block.level == 0) ScholarColors.PeriwinkleDeep else ScholarColors.DeepTeal)
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, textColor),
                            style = ScholarType.Body,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(ScholarColors.PeriwinkleTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = block.number,
                                style = ScholarType.FinePrint,
                                color = ScholarColors.PeriwinkleDeep
                            )
                        }
                        Text(
                            text = buildInlineMarkdown(block.text, textColor),
                            style = ScholarType.Body,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ScholarColors.PeriwinkleTint.copy(alpha = 0.65f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(ScholarColors.PeriwinkleDeep)
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, ScholarColors.Ink),
                            style = ScholarType.Caption,
                            color = ScholarColors.Ink,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                is MarkdownBlock.CodeBlock -> CodeBlockCard(block)
                is MarkdownBlock.TableBlock -> MarkdownTableCard(block)
                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = ScholarColors.Border,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeadingView(block: MarkdownBlock.Heading, textColor: Color) {
    when (block.level) {
        1 -> Text(
            text = buildInlineMarkdown(block.text, textColor),
            style = ScholarType.NavTitle,
            color = textColor,
            modifier = Modifier.padding(top = 4.dp)
        )
        2 -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(ScholarColors.PeriwinkleDeep)
            )
            Text(
                text = buildInlineMarkdown(block.text, textColor),
                style = ScholarType.Heading2,
                color = textColor
            )
        }
        else -> Text(
            text = buildInlineMarkdown(block.text, textColor),
            style = ScholarType.CardTitle,
            color = ScholarColors.PeriwinkleDeep,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun CodeBlockCard(block: MarkdownBlock.CodeBlock) {
    val context = LocalContext.current
    var copied by remember(block.code) { mutableStateOf(false) }

    Surface(
        color = ScholarColors.InkCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ScholarColors.InkCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF283040))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = block.language.ifBlank { "code" },
                    style = ScholarType.FinePrint,
                    color = Color(0xFFB4C0D3)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("code", block.code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lucide_copy),
                        contentDescription = "复制代码",
                        tint = if (copied) ScholarColors.Green else Color(0xFFB4C0D3),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (copied) "已复制" else "复制",
                        style = ScholarType.FinePrint,
                        color = if (copied) ScholarColors.Green else Color(0xFFB4C0D3)
                    )
                }
            }
            Text(
                text = block.code,
                style = ScholarType.Code,
                color = Color(0xFFEAF0FA),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun MarkdownTableCard(block: MarkdownBlock.TableBlock) {
    val compactFit = block.headers.size <= 4
    val colWeights = remember(block) {
        block.headers.indices.map { col ->
            val maxLen = maxOf(
                block.headers[col].length,
                block.rows.maxOfOrNull { it.getOrElse(col) { "" }.length } ?: 0
            )
            when {
                maxLen <= 3 -> 0.42f
                maxLen <= 8 -> 0.85f
                else -> 1.35f
            }
        }
    }

    Surface(
        color = ScholarColors.Surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, ScholarColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        val columnModifier = if (compactFit) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        }
        Column(modifier = columnModifier) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ScholarColors.InputWell)
                    .padding(vertical = 9.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                block.headers.forEachIndexed { col, header ->
                    val w = colWeights[col]
                    Text(
                        text = buildInlineMarkdown(header, ScholarColors.Ink),
                        style = ScholarType.FinePrint,
                        color = ScholarColors.Ink,
                        modifier = if (compactFit) Modifier.weight(w) else Modifier.widthIn(min = if (w < 0.6f) 42.dp else 88.dp, max = 140.dp)
                    )
                }
            }
            block.rows.forEachIndexed { idx, row ->
                HorizontalDivider(thickness = 0.75.dp, color = ScholarColors.Border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (idx % 2 == 1) ScholarColors.Background else ScholarColors.Surface)
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in block.headers.indices) {
                        val cell = row.getOrElse(col) { "" }
                        val w = colWeights[col]
                        Text(
                            text = buildInlineMarkdown(cell, ScholarColors.InkSecondary),
                            style = ScholarType.FinePrint,
                            color = ScholarColors.InkSecondary,
                            modifier = if (compactFit) Modifier.weight(w) else Modifier.widthIn(min = if (w < 0.6f) 42.dp else 88.dp, max = 140.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Parses inline Markdown: **bold**, *italic*, `code`, ~~strike~~, [label](url), and [1] citation badges.
 */
fun buildInlineMarkdown(text: String, baseColor: Color): AnnotatedString = buildAnnotatedString {
    val tokenRegex = Regex(
        """(\*\*(.+?)\*\*)|(`([^`]+?)`)|(\[([^\]]+?)\]\((https?://[^\s)]+)\))|(\[(\d{1,2})\])|(\*([^*\n]+?)\*)|(~~(.+?)~~)"""
    )
    var cursor = 0
    for (match in tokenRegex.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        when {
            match.groups[1] != null -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor))
                append(match.groups[2]!!.value)
                pop()
            }
            match.groups[3] != null -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ScholarColors.LavenderDeep,
                        background = ScholarColors.LavenderTint
                    )
                )
                append(" ${match.groups[4]!!.value} ")
                pop()
            }
            match.groups[5] != null -> {
                pushStyle(
                    SpanStyle(
                        color = ScholarColors.SkyDeep,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                )
                append(match.groups[6]!!.value)
                pop()
            }
            match.groups[8] != null -> {
                pushStyle(
                    SpanStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ScholarColors.PeriwinkleDeep,
                        background = ScholarColors.PeriwinkleTint
                    )
                )
                append(" [${match.groups[9]!!.value}] ")
                pop()
            }
            match.groups[10] != null -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(match.groups[11]!!.value)
                pop()
            }
            match.groups[12] != null -> {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = ScholarColors.InkMuted))
                append(match.groups[13]!!.value)
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

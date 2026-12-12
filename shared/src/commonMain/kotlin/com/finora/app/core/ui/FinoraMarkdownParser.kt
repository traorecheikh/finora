package com.finora.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * A simplified Markdown parser for Finora Assistant.
 * Handles **bold** and bullet points. Output inherits the Text colour (ink): emphasis is
 * weight only, never colour. Bullets get a hanging indent so wrapped lines align with the text.
 */
object FinoraMarkdownParser {

    private val boldStyle = SpanStyle(fontWeight = FontWeight.Bold)

    /** Hanging indent: the bullet sits in the margin, wrapped lines line up under the text. */
    private val bulletParagraph = ParagraphStyle(textIndent = TextIndent(firstLine = 0.sp, restLine = 16.sp))

    @Composable
    fun parse(text: String): AnnotatedString = buildAnnotatedString {
        val lines = text.lines()
        lines.forEachIndexed { index, line ->
            val trimmed = line.trim()
            val isBullet = trimmed.startsWith("•") || trimmed.startsWith("- ") || trimmed.startsWith("* ")
            if (isBullet) {
                val content = trimmed.substring(1).trim()
                // ParagraphStyle already breaks the line: no "\n" around a bullet paragraph.
                withStyle(bulletParagraph) {
                    append("•  ")
                    appendStyledText(content)
                }
            } else {
                appendStyledText(line)
                val nextIsBullet = lines.getOrNull(index + 1)?.trim()?.let {
                    it.startsWith("•") || it.startsWith("- ") || it.startsWith("* ")
                } ?: false
                if (index < lines.size - 1 && !nextIsBullet) append("\n")
            }
        }
    }

    private fun AnnotatedString.Builder.appendStyledText(text: String) {
        var currentText = text
        val boldRegex = Regex("""\*\*(.*?)\*\*""")
        var match = boldRegex.find(currentText)
        while (match != null) {
            append(currentText.substring(0, match.range.first))
            withStyle(boldStyle) { append(match.groupValues[1]) }
            currentText = currentText.substring(match.range.last + 1)
            match = boldRegex.find(currentText)
        }
        append(currentText)
    }
}

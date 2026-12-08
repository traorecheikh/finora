package com.finora.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * A simplified Markdown parser for Finora Assistant.
 * Handles **bold**, bullet points, and special financial formatting.
 */
object FinoraMarkdownParser {

    @Composable
    fun parse(text: String): AnnotatedString {
        val primaryColor = androidx.compose.material3.MaterialTheme.colorScheme.primary
        val boldStyle = SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor)
        
        return buildAnnotatedString {
            val lines = text.lines()
            lines.forEachIndexed { index, line ->
                val trimmed = line.trim()
                
                // Handle Bullet Points
                if (trimmed.startsWith("•") || trimmed.startsWith("-") || trimmed.startsWith("* ")) {
                    append("  ") // Indent
                    append("• ")
                    val content = if (trimmed.startsWith("* ")) trimmed.substring(2) else trimmed.substring(1).trim()
                    appendStyledText(content, boldStyle)
                } else {
                    appendStyledText(line, boldStyle)
                }
                
                if (index < lines.size - 1) append("\n")
            }
        }
    }

    private fun AnnotatedString.Builder.appendStyledText(text: String, boldStyle: SpanStyle) {
        var currentText = text
        val boldRegex = Regex("""\*\*(.*?)\*\*""")
        
        var match = boldRegex.find(currentText)
        while (match != null) {
            // Append text before match
            append(currentText.substring(0, match.range.first))
            
            // Append styled match
            withStyle(boldStyle) {
                append(match.groupValues[1])
            }
            
            // Move past match
            currentText = currentText.substring(match.range.last + 1)
            match = boldRegex.find(currentText)
        }
        
        // Append remaining text
        append(currentText)
    }
}

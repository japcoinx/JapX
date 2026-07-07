package com.example.ui.components

import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit

@Composable
fun HashtagText(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    hashtagColor: Color = Color(0xFF3B82F6), // Blue
    fontSize: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    onHashtagClick: (String) -> Unit
) {
    val wordSequence = text.split(Regex("(?<=\\s)|(?=\\s)|(?<=#)|(?=#)"))
    
    val annotatedString = buildAnnotatedString {
        var currentIndex = 0
        val hashtagRegex = Regex("#\\w+")
        
        val matches = hashtagRegex.findAll(text)
        var lastIndex = 0
        
        for (match in matches) {
            val startIndex = match.range.first
            val endIndex = match.range.last + 1
            
            // Append text before the hashtag
            if (startIndex > lastIndex) {
                withStyle(style = SpanStyle(color = textColor, fontSize = fontSize)) {
                    append(text.substring(lastIndex, startIndex))
                }
            }
            
            // Append the hashtag
            val hashtag = text.substring(startIndex, endIndex)
            pushStringAnnotation(tag = "HASHTAG", annotation = hashtag)
            withStyle(style = SpanStyle(color = hashtagColor, fontSize = fontSize, fontWeight = FontWeight.Bold)) {
                append(hashtag)
            }
            pop()
            
            lastIndex = endIndex
        }
        
        // Append remaining text
        if (lastIndex < text.length) {
            withStyle(style = SpanStyle(color = textColor, fontSize = fontSize)) {
                append(text.substring(lastIndex, text.length))
            }
        }
    }

    ClickableText(
        text = annotatedString,
        modifier = modifier,
        style = androidx.compose.ui.text.TextStyle(lineHeight = lineHeight),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onClick = { offset ->
            annotatedString.getStringAnnotations(tag = "HASHTAG", start = offset, end = offset)
                .firstOrNull()?.let { annotation ->
                    onHashtagClick(annotation.item)
                }
        }
    )
}

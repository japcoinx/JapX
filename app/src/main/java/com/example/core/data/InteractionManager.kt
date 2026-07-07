package com.example.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class InteractionType {
    VIEW, LIKE, COMMENT, SHARE
}

data class Interaction(
    val videoId: String,
    val type: InteractionType,
    val authorName: String,
    val keywords: List<String>,
    val timestamp: Long = System.currentTimeMillis()
)

object InteractionManager {
    private val _interactions = MutableStateFlow<List<Interaction>>(emptyList())
    val interactions: StateFlow<List<Interaction>> = _interactions.asStateFlow()

    fun logInteraction(videoId: String, type: InteractionType, authorName: String, description: String) {
        val keywords = extractKeywords(description)
        _interactions.update { list ->
            list + Interaction(videoId, type, authorName, keywords)
        }
    }

    private fun extractKeywords(text: String): List<String> {
        val words = text.lowercase().split(Regex("\\W+")).filter { it.length > 3 }
        val stopWords = setOf("this", "that", "with", "from", "your", "what", "have", "just", "about")
        return words.filter { it !in stopWords }
    }
    
    fun getUserPreferences(): Map<String, Float> {
        val prefs = mutableMapOf<String, Float>()
        _interactions.value.forEach { interaction ->
            val weight = when (interaction.type) {
                InteractionType.LIKE -> 3.0f
                InteractionType.COMMENT -> 2.0f
                InteractionType.SHARE -> 4.0f
                InteractionType.VIEW -> 1.0f
            }
            
            // Weight authors
            val authorKey = "author:${interaction.authorName}"
            prefs[authorKey] = prefs.getOrDefault(authorKey, 0f) + weight
            
            // Weight keywords
            interaction.keywords.forEach { kw ->
                val kwKey = "kw:$kw"
                prefs[kwKey] = prefs.getOrDefault(kwKey, 0f) + weight * 0.5f
            }
        }
        return prefs
    }
}

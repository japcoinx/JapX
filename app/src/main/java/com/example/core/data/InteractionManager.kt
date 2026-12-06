package com.example.core.data

import com.example.core.pulse.JapXTopicsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class InteractionType {
    VIEW,
    LIKE,
    COMMENT,
    SHARE,
    SAVE,
    COMPLETE,
    REPLAY,
    HIDE,
    REPORT
}

data class Interaction(
    val videoId: String,
    val type: InteractionType,
    val authorName: String,
    val keywords: List<String>,
    val topicId: String = "",
    val watchRatio: Float = 0f,
    val timestamp: Long = System.currentTimeMillis()
)

object InteractionManager {
    private val _interactions = MutableStateFlow<List<Interaction>>(emptyList())
    val interactions: StateFlow<List<Interaction>> = _interactions.asStateFlow()

    private val _hiddenVideoIds = MutableStateFlow<Set<String>>(emptySet())
    val hiddenVideoIds: StateFlow<Set<String>> = _hiddenVideoIds.asStateFlow()

    fun logInteraction(
        videoId: String,
        type: InteractionType,
        authorName: String,
        description: String,
        watchRatio: Float = 0f
    ) {
        val keywords = extractKeywords(description)
        val classified = JapXTopicsEngine.classifyContent(description = description)
        if (type == InteractionType.HIDE || type == InteractionType.REPORT) {
            _hiddenVideoIds.update { it + videoId }
        }
        _interactions.update { list ->
            list + Interaction(
                videoId = videoId,
                type = type,
                authorName = authorName,
                keywords = keywords,
                topicId = classified.primaryTopic.id,
                watchRatio = watchRatio.coerceIn(0f, 1f)
            )
        }
    }

    fun logWatchCompletion(
        videoId: String,
        authorName: String,
        description: String,
        watchedMs: Long,
        durationMs: Long,
        isReplay: Boolean = false
    ) {
        if (durationMs <= 0L) return
        val ratio = (watchedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        if (isReplay) {
            logInteraction(videoId, InteractionType.REPLAY, authorName, description, watchRatio = 1f)
        } else if (ratio >= 0.85f) {
            logInteraction(videoId, InteractionType.COMPLETE, authorName, description, watchRatio = ratio)
        } else if (watchedMs >= 3_000L) {
            logInteraction(videoId, InteractionType.VIEW, authorName, description, watchRatio = ratio)
        }
    }

    fun unhideAllForTest() {
        _hiddenVideoIds.value = emptySet()
    }

    fun resetForTest() {
        _interactions.value = emptyList()
        _hiddenVideoIds.value = emptySet()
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
                InteractionType.SHARE -> 4.0f
                InteractionType.SAVE -> 3.5f
                InteractionType.COMPLETE -> 3.5f
                InteractionType.REPLAY -> 3.0f
                InteractionType.LIKE -> 3.0f
                InteractionType.COMMENT -> 2.0f
                InteractionType.VIEW -> {
                    // Two-second drop-offs must not outweigh high-watch views
                    if (interaction.watchRatio > 0f && interaction.watchRatio < 0.20f) 0.25f else 1.0f
                }
                InteractionType.HIDE -> -4.0f
                InteractionType.REPORT -> -6.0f
            }

            if (interaction.type == InteractionType.HIDE || interaction.type == InteractionType.REPORT) {
                prefs["hide:${interaction.videoId}"] =
                    prefs.getOrDefault("hide:${interaction.videoId}", 0f) + 1f
            }

            val authorKey = "author:${interaction.authorName}"
            prefs[authorKey] = prefs.getOrDefault(authorKey, 0f) + weight

            if (interaction.topicId.isNotBlank()) {
                val topicKey = "topic:${interaction.topicId}"
                prefs[topicKey] = prefs.getOrDefault(topicKey, 0f) + weight * 0.8f
            }

            interaction.keywords.forEach { kw ->
                val kwKey = "kw:$kw"
                prefs[kwKey] = prefs.getOrDefault(kwKey, 0f) + weight * 0.5f
            }
        }
        return prefs
    }
}

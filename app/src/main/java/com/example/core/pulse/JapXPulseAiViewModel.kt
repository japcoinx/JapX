package com.example.core.pulse

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.network.CreatorPulseAnalyticsDto
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "JapXPulseAiVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class PulseCreatorIntelligence(
    val classifiedTopicId: String,
    val classifiedTopicName: String,
    val extractedKeywords: List<String>,
    val suggestedHashtags: List<String>,
    val improvedTitle: String,
    val bestPostingWindow: String,
    val reachOptimizationTip: String
)

sealed interface PulseAiUiState {
    data object Idle : PulseAiUiState
    data object Loading : PulseAiUiState
    data class Success(val result: PulseCreatorIntelligence) : PulseAiUiState
    data class Error(val message: String) : PulseAiUiState
}

class JapXPulseAiViewModel : ViewModel() {

    private val pulseSchema = Schema.obj(
        properties = mapOf(
            "classifiedTopicId" to Schema.enumeration(
                values = JapXTopicsEngine.canonicalTopics.map { it.id },
                description = "Canonical JapX Topic ID that best matches the content."
            ),
            "classifiedTopicName" to Schema.string(
                description = "Display name of the matched JapX topic category."
            ),
            "extractedKeywords" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concise topic keywords identified from the post."
            ),
            "suggestedHashtags" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 high-signal hashtags starting with #."
            ),
            "improvedTitle" to Schema.string(
                description = "Stronger, curiosity-driven short video hook title under 70 characters."
            ),
            "bestPostingWindow" to Schema.string(
                description = "Optimal UTC/local window to publish for global & regional discovery."
            ),
            "reachOptimizationTip" to Schema.string(
                description = "Concrete 1-sentence recommendation to improve completion rate, saves, and shares."
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            "You are JapX Creator Intelligence for JapX Pulse V1. " +
                "Classify short video drafts into one of the 10 JapX Topics Engine categories, " +
                "extract semantic keywords even without explicit hashtags, and recommend actionable " +
                "hook, hashtag, and retention improvements focused on completion rate, saves, and shares."
        )
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = pulseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel by lazy {
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<PulseAiUiState>(PulseAiUiState.Idle)
    val uiState: StateFlow<PulseAiUiState> = _uiState.asStateFlow()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Pulse AI timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Pulse AI hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun analyzePostForCreatorIntelligence(
        draftTitleOrCaption: String,
        targetRegion: String = "Global",
        analytics: CreatorPulseAnalyticsDto? = null
    ) {
        val cleaned = draftTitleOrCaption.trim()
        if (cleaned.isEmpty()) {
            _uiState.value = PulseAiUiState.Error("Enter a post title, caption, or topic idea to analyze.")
            return
        }

        viewModelScope.launch {
            _uiState.value = PulseAiUiState.Loading
            try {
                val statsSummary = if (analytics != null) {
                    "Creator snapshot: views=${analytics.totalViews}, likes=${analytics.totalLikes}, " +
                        "saves=${analytics.totalSaves}, shares=${analytics.totalShares}, " +
                        "avgCompletion=${(analytics.averageCompletionRate * 100).toInt()}%, " +
                        "viralStage=${analytics.viralStage}/5."
                } else {
                    "New post analysis."
                }

                val prompt = buildString {
                    appendLine("Analyze this JapX short-video concept for target region '$targetRegion':")
                    appendLine("Content: $cleaned")
                    appendLine(statsSummary)
                    appendLine("Available topic IDs: ${JapXTopicsEngine.canonicalTopics.joinToString { "${it.id} (${it.name})" }}")
                }

                val jsonString = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    _uiState.value = PulseAiUiState.Error("Creator Intelligence returned an empty response.")
                    return@launch
                }

                val json = JSONObject(jsonString)
                val topicId = json.optString("classifiedTopicId", "tech_ai")
                val canonical = JapXTopicsEngine.findByIdOrName(topicId)
                val topicName = json.optString(
                    "classifiedTopicName",
                    canonical?.name ?: "Technology & AI"
                )
                val keywordsArr = json.optJSONArray("extractedKeywords")
                val keywords = if (keywordsArr != null) {
                    (0 until keywordsArr.length()).map { keywordsArr.getString(it) }
                } else {
                    emptyList()
                }
                val tagsArr = json.optJSONArray("suggestedHashtags")
                val hashtags = if (tagsArr != null) {
                    (0 until tagsArr.length()).map { tagsArr.getString(it) }
                } else {
                    canonical?.hashtags.orEmpty()
                }

                _uiState.value = PulseAiUiState.Success(
                    PulseCreatorIntelligence(
                        classifiedTopicId = topicId,
                        classifiedTopicName = topicName,
                        extractedKeywords = keywords,
                        suggestedHashtags = hashtags,
                        improvedTitle = json.optString("improvedTitle", cleaned),
                        bestPostingWindow = json.optString("bestPostingWindow", "17:00–20:00 UTC"),
                        reachOptimizationTip = json.optString(
                            "reachOptimizationTip",
                            "Lead with a visual payoff in the first 2 seconds to boost completion rate."
                        )
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Pulse AI analysis timed out after fallback", e)
                _uiState.value = PulseAiUiState.Error("Creator Intelligence timed out. Tap to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pulse AI analysis failed", e)
                _uiState.value = PulseAiUiState.Error(
                    e.localizedMessage ?: "Unable to reach JapX Creator Intelligence right now."
                )
            }
        }
    }
}

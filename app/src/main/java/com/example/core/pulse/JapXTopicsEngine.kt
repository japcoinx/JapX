package com.example.core.pulse

/**
 * Intelligent topic discovery and classification engine for JapX Pulse V1.
 * Maps posts to canonical topics using keyword/phrase matching even when creators
 * use varied or unstandardized hashtags.
 */
data class PulseTopic(
    val id: String,
    val name: String,
    val keywords: List<String>,
    val hashtags: List<String>,
    val growthRatePercent: Double,
    val geoRelevance: List<String>,
    val viewerInterestScore: Float = 0f,
    val isTrending: Boolean = false,
    val postCount: Int = 0
)

data class TopicClassificationResult(
    val primaryTopic: PulseTopic,
    val secondaryTopics: List<PulseTopic>,
    val matchedKeywords: List<String>,
    val suggestedHashtags: List<String>,
    val confidence: Float
)

object JapXTopicsEngine {

    val canonicalTopics: List<PulseTopic> = listOf(
        PulseTopic(
            id = "tech_ai",
            name = "Technology & AI",
            keywords = listOf(
                "ai", "artificial intelligence", "machine learning", "ai agents", "llm",
                "neural", "robotics", "software", "coding", "developer", "android",
                "cloud", "aws", "gpu", "tech", "automation", "chips", "quantum"
            ),
            hashtags = listOf("#AI", "#Tech", "#AIAgents", "#MachineLearning", "#Cloud"),
            growthRatePercent = 148.0,
            geoRelevance = listOf("Global", "Dubai", "London", "Nairobi"),
            isTrending = true,
            postCount = 12840
        ),
        PulseTopic(
            id = "business_startups",
            name = "Business & Startups",
            keywords = listOf(
                "startup", "founder", "business", "venture", "saas", "fintech", "pitch",
                "revenue", "growth", "bootstrapped", "entrepreneur", "marketplace", "b2b",
                "creator economy", "product launch"
            ),
            hashtags = listOf("#Startups", "#Founder", "#Business", "#Fintech", "#CreatorEconomy"),
            growthRatePercent = 92.5,
            geoRelevance = listOf("Global", "Lagos", "Nairobi", "Dubai", "London"),
            isTrending = true,
            postCount = 8620
        ),
        PulseTopic(
            id = "crypto_web3",
            name = "Crypto & Web3",
            keywords = listOf(
                "crypto", "web3", "japcoin", "jap", "japx", "blockchain", "solana",
                "defi", "wallet", "token", "turnkey", "passkey", "nft", "dao",
                "onchain", "trading", "staking", "btc", "eth"
            ),
            hashtags = listOf("#JapCoin", "#JapX", "#Web3", "#Crypto", "#DeFi"),
            growthRatePercent = 164.0,
            geoRelevance = listOf("Global", "Dubai", "Lagos", "Nairobi", "London"),
            isTrending = true,
            postCount = 15410
        ),
        PulseTopic(
            id = "entertainment",
            name = "Entertainment",
            keywords = listOf(
                "entertainment", "cinema", "film", "movie", "comedy", "skit", "gaming",
                "stream", "livestream", "podcast", "reaction", "trailer", "viral"
            ),
            hashtags = listOf("#Entertainment", "#Comedy", "#Gaming", "#Livestream"),
            growthRatePercent = 76.0,
            geoRelevance = listOf("Global", "Lagos", "London", "Nairobi"),
            isTrending = false,
            postCount = 11300
        ),
        PulseTopic(
            id = "sports",
            name = "Sports",
            keywords = listOf(
                "sports", "football", "soccer", "nba", "basketball", "f1", "formula 1",
                "athletics", "marathon", "match", "goal", "premier league", "fitness", "training"
            ),
            hashtags = listOf("#Sports", "#Football", "#Fitness", "#Highlights"),
            growthRatePercent = 84.2,
            geoRelevance = listOf("Global", "London", "Lagos", "Nairobi", "Dubai"),
            isTrending = true,
            postCount = 9450
        ),
        PulseTopic(
            id = "fashion_lifestyle",
            name = "Fashion & Lifestyle",
            keywords = listOf(
                "fashion", "style", "streetwear", "luxury", "outfit", "lifestyle",
                "wellness", "skincare", "design", "lookbook", "minimalist"
            ),
            hashtags = listOf("#Fashion", "#Lifestyle", "#Streetwear", "#Design"),
            growthRatePercent = 63.4,
            geoRelevance = listOf("Global", "Dubai", "London", "Lagos"),
            isTrending = false,
            postCount = 7290
        ),
        PulseTopic(
            id = "travel_culture",
            name = "Travel & Culture",
            keywords = listOf(
                "travel", "culture", "nairobi", "dubai", "lagos", "london", "city",
                "explore", "food", "cuisine", "heritage", "safari", "architecture", "art"
            ),
            hashtags = listOf("#Travel", "#Culture", "#Nairobi", "#Dubai", "#Lagos"),
            growthRatePercent = 112.0,
            geoRelevance = listOf("Nairobi", "Dubai", "Lagos", "London", "Global"),
            isTrending = true,
            postCount = 8190
        ),
        PulseTopic(
            id = "education",
            name = "Education",
            keywords = listOf(
                "education", "learn", "tutorial", "how to", "explained", "course",
                "science", "history", "math", "career", "study", "guide", "breakdown"
            ),
            hashtags = listOf("#Education", "#LearnOnJapX", "#Tutorial", "#Explained"),
            growthRatePercent = 71.8,
            geoRelevance = listOf("Global", "Nairobi", "London", "Lagos"),
            isTrending = false,
            postCount = 6480
        ),
        PulseTopic(
            id = "music",
            name = "Music",
            keywords = listOf(
                "music", "afrobeats", "amapiano", "beat", "producer", "studio",
                "remix", "song", "concert", "dj", "vocal", "audio", "soundtrack"
            ),
            hashtags = listOf("#Music", "#Afrobeats", "#Amapiano", "#Producer"),
            growthRatePercent = 129.6,
            geoRelevance = listOf("Global", "Lagos", "Nairobi", "London", "Dubai"),
            isTrending = true,
            postCount = 13920
        ),
        PulseTopic(
            id = "news_society",
            name = "News & Society",
            keywords = listOf(
                "news", "society", "economy", "policy", "climate", "community",
                "global", "breaking", "report", "civic", "africa", "europe", "middle east"
            ),
            hashtags = listOf("#News", "#Society", "#GlobalPulse", "#Community"),
            growthRatePercent = 88.3,
            geoRelevance = listOf("Global", "London", "Nairobi", "Lagos", "Dubai"),
            isTrending = true,
            postCount = 7010
        )
    )

    private val legacyTopicAliases: Map<String, String> = mapOf(
        "crypto" to "crypto_web3",
        "web3" to "crypto_web3",
        "tech" to "tech_ai",
        "ai" to "tech_ai",
        "art" to "travel_culture",
        "gaming" to "entertainment",
        "comedy" to "entertainment",
        "music" to "music",
        "all" to "crypto_web3"
    )

    fun findByIdOrName(idOrName: String?): PulseTopic? {
        val raw = idOrName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        legacyTopicAliases[raw]?.let { mapped ->
            canonicalTopics.firstOrNull { it.id == mapped }?.let { return it }
        }
        return canonicalTopics.firstOrNull {
            it.id.equals(raw, ignoreCase = true) ||
                it.name.equals(raw, ignoreCase = true) ||
                it.name.lowercase().contains(raw) ||
                it.hashtags.any { tag -> tag.removePrefix("#").equals(raw, ignoreCase = true) }
        }
    }

    /**
     * Automatically classifies content into the closest JapX Topic even when hashtags
     * differ or are omitted (e.g., "AI agents" -> Technology & AI).
     */
    fun classifyContent(
        title: String = "",
        description: String = "",
        explicitTopic: String? = null
    ): TopicClassificationResult {
        val combined = "$title $description ${explicitTopic.orEmpty()}".lowercase()
        val explicitMatch = findByIdOrName(explicitTopic)

        val scoredTopics = canonicalTopics.map { topic ->
            val matched = mutableListOf<String>()
            var points = if (topic.id == explicitMatch?.id) 1.5f else 0f

            for (kw in topic.keywords) {
                val pattern = if (kw.contains(' ') || kw.length >= 4) {
                    Regex("(?<![a-z0-9])${Regex.escape(kw)}(?![a-z0-9])")
                } else {
                    Regex("\\b${Regex.escape(kw)}\\b")
                }
                if (pattern.containsMatchIn(combined)) {
                    matched += kw
                    points += if (kw.contains(' ')) 2.0f else 1.25f
                }
            }
            for (tag in topic.hashtags) {
                if (combined.contains(tag.lowercase())) {
                    matched += tag
                    points += 1.6f
                }
            }
            Triple(topic, points, matched.distinct())
        }.sortedByDescending { it.second }

        val top = scoredTopics.first()
        val chosenPrimary = if (top.second > 0f) {
            top.first
        } else {
            explicitMatch ?: canonicalTopics.first()
        }
        val secondary = scoredTopics
            .drop(1)
            .filter { it.second > 0f }
            .take(2)
            .map { it.first }

        val confidence = (top.second / 5.0f).coerceIn(0.35f, 0.99f)
        return TopicClassificationResult(
            primaryTopic = chosenPrimary,
            secondaryTopics = secondary,
            matchedKeywords = top.third,
            suggestedHashtags = chosenPrimary.hashtags.take(4),
            confidence = confidence
        )
    }

    fun topicsWithViewerScores(
        preferences: Map<String, Float>,
        regionFilter: String = "Global"
    ): List<PulseTopic> {
        val normalizedRegion = regionFilter.trim().ifBlank { "Global" }
        return canonicalTopics.map { topic ->
            val topicAffinity = preferences["topic:${topic.id}"] ?: 0f
            val keywordHits = topic.keywords.sumOf { kw ->
                (preferences["kw:$kw"] ?: 0f).toDouble()
            }.toFloat()
            val hashtagHits = topic.hashtags.sumOf { tag ->
                val clean = tag.removePrefix("#").lowercase()
                (preferences["kw:$clean"] ?: 0f).toDouble()
            }.toFloat()
            val rawAffinity = (topicAffinity + keywordHits + hashtagHits) / 12f
            topic.copy(
                viewerInterestScore = rawAffinity.coerceIn(0f, 1f)
            )
        }.sortedByDescending { topic ->
            val regionBoost = if (normalizedRegion.equals("Global", ignoreCase = true) ||
                topic.geoRelevance.any { it.equals(normalizedRegion, ignoreCase = true) }
            ) {
                1.2f
            } else {
                0.85f
            }
            (topic.growthRatePercent.toFloat() / 100f + topic.viewerInterestScore * 1.5f) * regionBoost
        }
    }
}

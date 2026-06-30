package com.example.core.data

import kotlinx.coroutines.delay
import kotlin.random.Random

data class OriginalityResult(
    val scorePercentage: Int,
    val rewardMultiplier: Float
)

class OriginalityEngine {
    
    suspend fun calculateOriginalityScore(contentHash: String?): OriginalityResult {
        // Simulate network/database similarity check
        delay(1000)
        
        // Use hash to generate deterministic but seemingly random score for simulation
        val seed = contentHash?.hashCode() ?: System.currentTimeMillis().toInt()
        val random = Random(seed)
        val score = random.nextInt(40, 99)
        
        val multiplier = when {
            score >= 90 -> 2.0f // 2x JAP rewards
            score >= 75 -> 1.0f // 1x JAP rewards
            else -> 0.5f        // 0.5x JAP rewards
        }
        
        return OriginalityResult(
            scorePercentage = score,
            rewardMultiplier = multiplier
        )
    }
}

package com.example.core.security

import java.security.MessageDigest
import kotlinx.coroutines.delay

data class OwnershipRecord(
    val ownerWallet: String,
    val contentHash: String,
    val timestamp: Long,
    val digitalSignature: String,
    val transactionId: String
)

object ContentOwnershipEngine {

    /**
     * Generates a SHA-256 hash of the given content bytes.
     */
    fun generateContentHash(content: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(content)
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Signs the content hash using the user's private key (simulated here for demonstration).
     * In a real app, this would use a secure keystore or Web3 wallet.
     */
    fun signContentHash(contentHash: String, privateKeyBytes: ByteArray): String {
        // Simulate a digital signature by hashing the content hash with a simulated secret key
        return "0x" + generateContentHash((contentHash + String(privateKeyBytes)).toByteArray())
    }

    /**
     * Registers the ownership on the simulated blockchain network.
     */
    suspend fun registerOwnership(
        ownerWallet: String,
        contentBytes: ByteArray,
        privateKeyBytes: ByteArray = "simulated_private_key".toByteArray()
    ): OwnershipRecord {
        // 1. Generate SHA256 hash
        val contentHash = generateContentHash(contentBytes)
        
        // 2. Generate digital signature
        val digitalSignature = signContentHash(contentHash, privateKeyBytes)
        
        // 3. Simulate network latency for blockchain transaction
        delay(2000)
        
        // 4. Simulate blockchain timestamp and transaction ID
        val blockchainTimestamp = System.currentTimeMillis()
        val transactionId = "tx_" + generateContentHash((contentHash + blockchainTimestamp.toString()).toByteArray()).take(16)
        
        return OwnershipRecord(
            ownerWallet = ownerWallet,
            contentHash = contentHash,
            timestamp = blockchainTimestamp,
            digitalSignature = digitalSignature,
            transactionId = transactionId
        )
    }
}

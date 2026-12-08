package com.example.services.messaging

import android.util.Base64
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class AesGcmCiphertext(
    val ciphertextBase64: String,
    val ivBase64: String
)

data class EncryptedAttachmentResult(
    val encryptedBytes: ByteArray,
    val ivBase64: String,
    val attachmentKeyBase64: String
)

object JapXEncryptionManager {

    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val AES_KEY_SIZE_BYTES = 32

    private val secureRandom = SecureRandom()

    fun base64Encode(bytes: ByteArray): String {
        return runCatching { android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP) }
            .getOrElse { java.util.Base64.getEncoder().encodeToString(bytes) }
    }

    fun base64Decode(str: String): ByteArray {
        return runCatching { android.util.Base64.decode(str, android.util.Base64.NO_WRAP) }
            .getOrElse { java.util.Base64.getDecoder().decode(str) }
    }

    fun calculateEcdhSharedSecret(myPrivateKey: PrivateKey, peerPublicKey: PublicKey): ByteArray {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPrivateKey)
        ka.doPhase(peerPublicKey, true)
        return ka.generateSecret()
    }

    /**
     * HKDF-SHA256 Extract and Expand (RFC 5869)
     */
    fun hkdfSha256(
        inputKeyMaterial: ByteArray,
        salt: ByteArray = ByteArray(32),
        info: ByteArray = "JapX_E2EE_V2_HKDF".toByteArray(Charsets.UTF_8),
        outputLength: Int = 64
    ): ByteArray {
        // 1. Extract: PRK = HMAC-Hash(salt, IKM)
        val mac = Mac.getInstance("HmacSHA256")
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(effectiveSalt, "HmacSHA256"))
        val prk = mac.doFinal(inputKeyMaterial)

        // 2. Expand: T(1) = HMAC-Hash(PRK, info || 0x01), etc.
        val expandMac = Mac.getInstance("HmacSHA256")
        expandMac.init(SecretKeySpec(prk, "HmacSHA256"))

        val result = ByteArray(outputLength)
        var previousT = ByteArray(0)
        var bytesGenerated = 0
        var iteration: Byte = 1

        while (bytesGenerated < outputLength) {
            expandMac.update(previousT)
            expandMac.update(info)
            expandMac.update(iteration)
            val t = expandMac.doFinal()
            previousT = t

            val toCopy = minOf(t.size, outputLength - bytesGenerated)
            System.arraycopy(t, 0, result, bytesGenerated, toCopy)
            bytesGenerated += toCopy
            iteration++
        }
        return result
    }

    /**
     * Advances a chaining key using HMAC-SHA256 ratchet step for forward secrecy.
     * Returns: Pair(NextChainingKey, MessageKey)
     */
    fun ratchetStep(chainKey: ByteArray): Pair<ByteArray, ByteArray> {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(chainKey, "HmacSHA256"))

        // Constant 0x01 for next chain key, 0x02 for message encryption key
        val nextChain = mac.doFinal(byteArrayOf(0x01))
        mac.reset()
        mac.init(SecretKeySpec(chainKey, "HmacSHA256"))
        val messageKey = mac.doFinal(byteArrayOf(0x02))

        return nextChain to messageKey
    }

    /**
     * Encrypts plaintext using AES-256-GCM.
     */
    fun encryptAesGcm(plaintext: String, keyBytes: ByteArray): AesGcmCiphertext {
        val effectiveKey = keyBytes.copyOf(AES_KEY_SIZE_BYTES)
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).apply { secureRandom.nextBytes(this) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(effectiveKey, "AES"), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        return AesGcmCiphertext(
            ciphertextBase64 = base64Encode(ciphertext),
            ivBase64 = base64Encode(iv)
        )
    }

    /**
     * Decrypts ciphertext using AES-256-GCM.
     */
    fun decryptAesGcm(ciphertextBase64: String, ivBase64: String, keyBytes: ByteArray): String {
        val effectiveKey = keyBytes.copyOf(AES_KEY_SIZE_BYTES)
        val ciphertext = base64Decode(ciphertextBase64)
        val iv = base64Decode(ivBase64)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(effectiveKey, "AES"), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val decrypted = cipher.doFinal(ciphertext)
        return String(decrypted, Charsets.UTF_8)
    }

    /**
     * Encrypts media attachment bytes (images, videos, voice notes) using a random AES-256-GCM key.
     */
    fun encryptAttachment(fileBytes: ByteArray): EncryptedAttachmentResult {
        val attachmentKey = ByteArray(AES_KEY_SIZE_BYTES).apply { secureRandom.nextBytes(this) }
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).apply { secureRandom.nextBytes(this) }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(attachmentKey, "AES"), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val encryptedBytes = cipher.doFinal(fileBytes)

        return EncryptedAttachmentResult(
            encryptedBytes = encryptedBytes,
            ivBase64 = base64Encode(iv),
            attachmentKeyBase64 = base64Encode(attachmentKey)
        )
    }

    /**
     * Decrypts media attachment bytes using the attachment key.
     */
    fun decryptAttachment(encryptedBytes: ByteArray, ivBase64: String, attachmentKeyBase64: String): ByteArray {
        val key = base64Decode(attachmentKeyBase64)
        val iv = base64Decode(ivBase64)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(encryptedBytes)
    }
}

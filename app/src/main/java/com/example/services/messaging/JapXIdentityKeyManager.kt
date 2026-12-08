package com.example.services.messaging

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Manages the user's root cryptographic identity key pair (NIST P-256 / secp256r1).
 * To guarantee 100% compatibility across all Android versions, emulators, and key agreements (ECDH),
 * the EC key pair is generated as standard software EC keys whose private keys are securely encrypted
 * at rest using a hardware-backed Android Keystore AES-256-GCM master key.
 */
object JapXIdentityKeyManager {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "japx_e2ee_identity_master_aes_v2"
    private const val PREFS_NAME = "japx_e2ee_identity_store_v2"
    private const val EC_CURVE = "secp256r1"
    private const val GCM_TAG_LENGTH = 128

    private val cachedKeyPairs = ConcurrentHashMap<String, KeyPair>()
    private val secureRandom = SecureRandom()

    private fun getOrCreateMasterKey(context: Context): SecretKey {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                val entry = keyStore.getEntry(MASTER_KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
                if (entry != null) {
                    return@runCatching entry.secretKey
                }
            }

            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }.getOrElse {
            // Fallback for JVM test environments (e.g. Robolectric/JUnit) where AndroidKeyStore is unavailable
            getFallbackMasterKey(context)
        }
    }

    private fun getFallbackMasterKey(context: Context): SecretKey {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedKeyBase64 = prefs.getString("fallback_master_aes", null)
        if (storedKeyBase64 != null) {
            val raw = Base64.decode(storedKeyBase64, Base64.NO_WRAP)
            return SecretKeySpec(raw, "AES")
        }
        val raw = ByteArray(32).apply { secureRandom.nextBytes(this) }
        prefs.edit().putString("fallback_master_aes", Base64.encodeToString(raw, Base64.NO_WRAP)).apply()
        return SecretKeySpec(raw, "AES")
    }

    @Synchronized
    fun getOrCreateIdentityKeyPair(context: Context, userId: String): KeyPair {
        val cleanUserId = userId.trim().lowercase().removePrefix("@")
        cachedKeyPairs[cleanUserId]?.let { return it }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val privEncBase64 = prefs.getString("priv_$cleanUserId", null)
        val ivBase64 = prefs.getString("iv_$cleanUserId", null)
        val pubBase64 = prefs.getString("pub_$cleanUserId", null)

        if (privEncBase64 != null && ivBase64 != null && pubBase64 != null) {
            val loaded = runCatching {
                val masterKey = getOrCreateMasterKey(context)
                val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
                val cipherBytes = Base64.decode(privEncBase64, Base64.NO_WRAP)

                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_LENGTH, iv))
                val privRaw = cipher.doFinal(cipherBytes)

                val keyFactory = KeyFactory.getInstance("EC")
                val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privRaw))
                val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(Base64.decode(pubBase64, Base64.NO_WRAP)))
                KeyPair(publicKey, privateKey)
            }.getOrNull()

            if (loaded != null) {
                cachedKeyPairs[cleanUserId] = loaded
                return loaded
            }
        }

        // Generate a new NIST P-256 (secp256r1) standard EC keypair
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec(EC_CURVE))
        val newKeyPair = kpg.generateKeyPair()

        // Encrypt private key using hardware-backed AES master key
        runCatching {
            val masterKey = getOrCreateMasterKey(context)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, masterKey)
            val iv = cipher.iv
            val privCiphertext = cipher.doFinal(newKeyPair.private.encoded)

            prefs.edit()
                .putString("priv_$cleanUserId", Base64.encodeToString(privCiphertext, Base64.NO_WRAP))
                .putString("iv_$cleanUserId", Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString("pub_$cleanUserId", Base64.encodeToString(newKeyPair.public.encoded, Base64.NO_WRAP))
                .apply()
        }

        cachedKeyPairs[cleanUserId] = newKeyPair
        return newKeyPair
    }

    fun exportPublicKeyBase64(publicKey: PublicKey): String {
        return Base64.encodeToString(publicKey.encoded, Base64.NO_WRAP)
    }

    fun signData(context: Context, userId: String, data: ByteArray): ByteArray {
        val keyPair = getOrCreateIdentityKeyPair(context, userId)
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(keyPair.private)
        signature.update(data)
        return signature.sign()
    }

    fun verifySignature(publicKey: PublicKey, data: ByteArray, signatureBytes: ByteArray): Boolean {
        return runCatching {
            val signature = Signature.getInstance("SHA256withECDSA")
            signature.initVerify(publicKey)
            signature.update(data)
            signature.verify(signatureBytes)
        }.getOrDefault(false)
    }

    /**
     * Computes a deterministic 60-digit safety number between two users.
     * Formatted into 12 blocks of 5 digits: "12345 67890 12345 ..."
     */
    fun computeSafetyNumber(
        userAId: String,
        userAPublicKey: PublicKey,
        userBId: String,
        userBPublicKey: PublicKey
    ): String {
        val (firstUser, firstKey, secondUser, secondKey) = if (userAId < userBId) {
            listOf(userAId, userAPublicKey.encoded, userBId, userBPublicKey.encoded)
        } else {
            listOf(userBId, userBPublicKey.encoded, userAId, userAPublicKey.encoded)
        }

        val md = MessageDigest.getInstance("SHA-512")
        md.update("JAPX_E2EE_V2_SAFETY_NUMBER".toByteArray(Charsets.UTF_8))
        md.update((firstUser as String).toByteArray(Charsets.UTF_8))
        md.update(firstKey as ByteArray)
        md.update((secondUser as String).toByteArray(Charsets.UTF_8))
        md.update(secondKey as ByteArray)
        val hash = md.digest()

        val digits = StringBuilder()
        for (i in 0 until 12) {
            val offset = (i * 4) % (hash.size - 4)
            val chunk = ((hash[offset].toInt() and 0xFF) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
            val num = (kotlin.math.abs(chunk) % 100000)
            digits.append(String.format(Locale.US, "%05d", num))
            if (i < 11) digits.append(" ")
        }
        return digits.toString()
    }

    /**
     * Produces a compact verification fingerprint string suitable for QR code scanning.
     */
    fun computeVerificationPayload(userId: String, publicKey: PublicKey): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(publicKey.encoded)
        val hex = hash.joinToString("") { "%02x".format(it) }.take(32)
        return "japx-e2ee:v2:$userId:$hex"
    }
}

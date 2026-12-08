package com.example.services.messaging

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec

data class SignedPreKeyRecord(
    val keyId: Int,
    val publicKeyBase64: String,
    val signatureBase64: String,
    val timestamp: Long
)

data class OneTimePreKeyRecord(
    val keyId: Int,
    val publicKeyBase64: String
)

data class PreKeyBundle(
    val userId: String,
    val deviceId: String,
    val identityKeyBase64: String,
    val signedPreKey: SignedPreKeyRecord,
    val oneTimePreKeys: List<OneTimePreKeyRecord>
)

object JapXPreKeyManager {

    private const val EC_CURVE = "secp256r1"

    fun generateEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec(EC_CURVE))
        return kpg.generateKeyPair()
    }

    fun decodePublicKey(base64: String): PublicKey {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val spec = X509EncodedKeySpec(bytes)
        return KeyFactory.getInstance("EC").generatePublic(spec)
    }

    fun generateSignedPreKey(context: Context, userId: String, keyId: Int = 1): Pair<KeyPair, SignedPreKeyRecord> {
        val keyPair = generateEcKeyPair()
        val pubBytes = keyPair.public.encoded
        val signatureBytes = JapXIdentityKeyManager.signData(context, userId, pubBytes)

        val record = SignedPreKeyRecord(
            keyId = keyId,
            publicKeyBase64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP),
            signatureBase64 = Base64.encodeToString(signatureBytes, Base64.NO_WRAP),
            timestamp = System.currentTimeMillis()
        )
        return keyPair to record
    }

    fun generateOneTimePreKeys(count: Int = 10): List<Pair<KeyPair, OneTimePreKeyRecord>> {
        return (1..count).map { id ->
            val kp = generateEcKeyPair()
            val record = OneTimePreKeyRecord(
                keyId = id,
                publicKeyBase64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
            )
            kp to record
        }
    }

    fun buildPreKeyBundle(context: Context, userId: String): PreKeyBundle {
        val deviceId = JapXDeviceKeyManager.getOrCreateDeviceId(context)
        val idKp = JapXIdentityKeyManager.getOrCreateIdentityKeyPair(context, userId)
        val (_, signedRecord) = generateSignedPreKey(context, userId)
        val oneTimeRecords = generateOneTimePreKeys(5).map { it.second }

        return PreKeyBundle(
            userId = userId,
            deviceId = deviceId,
            identityKeyBase64 = JapXIdentityKeyManager.exportPublicKeyBase64(idKp.public),
            signedPreKey = signedRecord,
            oneTimePreKeys = oneTimeRecords
        )
    }
}

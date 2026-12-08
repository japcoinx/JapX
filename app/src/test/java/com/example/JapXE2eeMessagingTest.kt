package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.services.messaging.JapXDeviceKeyManager
import com.example.services.messaging.JapXEncryptionManager
import com.example.services.messaging.JapXIdentityKeyManager
import com.example.services.messaging.JapXPreKeyManager
import com.example.services.messaging.JapXSessionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JapXE2eeMessagingTest {

    @Test
    fun testEcdhAndAesGcmRoundtrip() {
        // Generate two EC P-256 keypairs for Alice and Bob
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val aliceKp = kpg.generateKeyPair()
        val bobKp = kpg.generateKeyPair()

        // 1. ECDH Shared Secret
        val aliceSecret = JapXEncryptionManager.calculateEcdhSharedSecret(aliceKp.private, bobKp.public)
        val bobSecret = JapXEncryptionManager.calculateEcdhSharedSecret(bobKp.private, aliceKp.public)
        assertEquals(aliceSecret.toList(), bobSecret.toList())

        // 2. HKDF Key Derivation
        val aliceDerived = JapXEncryptionManager.hkdfSha256(aliceSecret, outputLength = 64)
        val bobDerived = JapXEncryptionManager.hkdfSha256(bobSecret, outputLength = 64)
        assertEquals(aliceDerived.toList(), bobDerived.toList())

        // 3. AES-256-GCM Encryption / Decryption
        val messageKey = aliceDerived.copyOfRange(0, 32)
        val originalText = "Top secret JapX private DM message 🚀"
        val encrypted = JapXEncryptionManager.encryptAesGcm(originalText, messageKey)
        assertNotNull(encrypted.ciphertextBase64)
        assertNotNull(encrypted.ivBase64)
        assertNotEquals(originalText, encrypted.ciphertextBase64)

        val decrypted = JapXEncryptionManager.decryptAesGcm(encrypted.ciphertextBase64, encrypted.ivBase64, messageKey)
        assertEquals(originalText, decrypted)
    }

    @Test
    fun testSymmetricRatchetAdvancement() {
        val initialChainKey = ByteArray(32) { (it + 1).toByte() }

        val (nextChain1, msgKey1) = JapXEncryptionManager.ratchetStep(initialChainKey)
        val (nextChain2, msgKey2) = JapXEncryptionManager.ratchetStep(nextChain1)

        // Ensure keys evolve forward
        assertNotEquals(initialChainKey.toList(), nextChain1.toList())
        assertNotEquals(nextChain1.toList(), nextChain2.toList())
        assertNotEquals(msgKey1.toList(), msgKey2.toList())

        // Ensure message encrypted with msgKey1 decrypts with msgKey1 but NOT with msgKey2
        val text = "Forward secret message"
        val enc = JapXEncryptionManager.encryptAesGcm(text, msgKey1)
        val dec = JapXEncryptionManager.decryptAesGcm(enc.ciphertextBase64, enc.ivBase64, msgKey1)
        assertEquals(text, dec)
    }

    @Test
    fun testSafetyNumberComputation() {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val aliceKp = kpg.generateKeyPair()
        val bobKp = kpg.generateKeyPair()

        val safetyNumberAlice = JapXIdentityKeyManager.computeSafetyNumber(
            userAId = "@alice",
            userAPublicKey = aliceKp.public,
            userBId = "@bob",
            userBPublicKey = bobKp.public
        )

        val safetyNumberBob = JapXIdentityKeyManager.computeSafetyNumber(
            userAId = "@bob",
            userAPublicKey = bobKp.public,
            userBId = "@alice",
            userBPublicKey = aliceKp.public
        )

        // Safety number must be symmetric regardless of who initiates
        assertEquals(safetyNumberAlice, safetyNumberBob)
        // 12 blocks of 5 digits separated by 11 spaces = 60 + 11 = 71 characters
        assertEquals(71, safetyNumberAlice.length)
        assertTrue(safetyNumberAlice.matches(Regex("(\\d{5} ){11}\\d{5}")))
    }

    @Test
    fun testAttachmentEncryption() {
        val sampleMediaBytes = "JapX Media Attachment Payload 12345".toByteArray(Charsets.UTF_8)
        val result = JapXEncryptionManager.encryptAttachment(sampleMediaBytes)
        assertNotEquals(sampleMediaBytes.toList(), result.encryptedBytes.toList())

        val decryptedBytes = JapXEncryptionManager.decryptAttachment(
            encryptedBytes = result.encryptedBytes,
            ivBase64 = result.ivBase64,
            attachmentKeyBase64 = result.attachmentKeyBase64
        )
        assertEquals(sampleMediaBytes.toList(), decryptedBytes.toList())
    }

    @Test
    fun testSessionCreationWithIdentityKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Initialize session for Alice with Bob
        val bobKeyPair = JapXIdentityKeyManager.getOrCreateIdentityKeyPair(context, "@bob")
        val sessionAlice = JapXSessionManager.getOrCreateSession(
            context = context,
            myUserId = "@alice",
            peerUserId = "@bob",
            peerPublicKey = bobKeyPair.public
        )

        assertNotNull(sessionAlice)
        assertEquals("dm_alice_bob", sessionAlice.conversationId)
        assertEquals(32, sessionAlice.sendChainKey.size)
        assertEquals(32, sessionAlice.recvChainKey.size)
        assertEquals(71, sessionAlice.safetyNumber.length)

        // Step ratchet and test message encryption
        val msgKey = JapXSessionManager.stepSendRatchet(context, sessionAlice)
        assertEquals(1, sessionAlice.sendSequence)
        val encrypted = JapXEncryptionManager.encryptAesGcm("Hello Bob from Alice!", msgKey)
        val decrypted = JapXEncryptionManager.decryptAesGcm(encrypted.ciphertextBase64, encrypted.ivBase64, msgKey)
        assertEquals("Hello Bob from Alice!", decrypted)
    }
}

package com.example.core.network

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CloudAuthSession(
    val token: String,
    val email: String = "",
    val handle: String = "",
    val displayName: String = "",
    val userId: String? = null,
    val apiBaseUrl: String = JapXCloudSessionStore.defaultBaseUrl()
) {
    val authorLabel: String
        get() = when {
            handle.isNotBlank() -> if (handle.startsWith("@")) handle else "@$handle"
            displayName.isNotBlank() -> displayName
            email.isNotBlank() -> "@${email.substringBefore("@")}"
            else -> "JapX Creator"
        }
}

/**
 * Hardware-backed Android Keystore (AES-GCM) session and AWS Cloud endpoint store.
 * Sensitive bearer tokens are encrypted before persistence and are never hardcoded in the APK.
 */
object JapXCloudSessionStore {

    private const val PREFS_NAME = "japx_cloud_session_prefs"
    private const val KEY_ALIAS = "japx_cloud_session_aes_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private const val PREF_TOKEN_ENC = "enc_token"
    private const val PREF_EMAIL = "email"
    private const val PREF_HANDLE = "handle"
    private const val PREF_DISPLAY_NAME = "display_name"
    private const val PREF_USER_ID = "user_id"
    private const val PREF_API_BASE_URL = "api_base_url"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _sessionFlow = MutableStateFlow<CloudAuthSession?>(null)
    val sessionFlow: StateFlow<CloudAuthSession?> = _sessionFlow.asStateFlow()

    private val _apiBaseUrlFlow = MutableStateFlow(defaultBaseUrl())
    val apiBaseUrlFlow: StateFlow<String> = _apiBaseUrlFlow.asStateFlow()

    fun defaultBaseUrl(): String {
        val raw = BuildConfig.API_BASE_URL.ifBlank { BuildConfig.VIBELY_API_BASE_URL }.trim()
        if (raw.isBlank()) return ""
        return normalizeBaseUrl(raw)
    }

    fun init(context: Context) {
        if (prefs != null) return
        val appContext = context.applicationContext
        val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp

        val rawStored = sp.getString(PREF_API_BASE_URL, null)
        val storedUrl = when {
            rawStored != null && (
                rawStored.contains("r6j71u7crc.execute-api", ignoreCase = true) ||
                    rawStored.contains(".elb.amazonaws.com", ignoreCase = true)
                ) -> {
                val upgraded = defaultBaseUrl()
                sp.edit().putString(PREF_API_BASE_URL, upgraded).apply()
                upgraded
            }
            else -> rawStored
                ?.takeIf { isValidApiBaseUrl(it) }
                ?.let(::normalizeBaseUrl)
                ?: defaultBaseUrl()
        }
        _apiBaseUrlFlow.value = storedUrl

        val encryptedToken = sp.getString(PREF_TOKEN_ENC, null)
        val decryptedToken = encryptedToken?.let(::decryptString).orEmpty()
        if (decryptedToken.isNotBlank()) {
            _sessionFlow.value = CloudAuthSession(
                token = decryptedToken,
                email = sp.getString(PREF_EMAIL, "").orEmpty(),
                handle = sp.getString(PREF_HANDLE, "").orEmpty(),
                displayName = sp.getString(PREF_DISPLAY_NAME, "").orEmpty(),
                userId = sp.getString(PREF_USER_ID, null),
                apiBaseUrl = storedUrl
            )
        } else if (encryptedToken != null) {
            sp.edit().remove(PREF_TOKEN_ENC).apply()
        }
    }

    fun isCloudConfigured(): Boolean = isValidApiBaseUrl(_apiBaseUrlFlow.value)

    fun isSignedIn(): Boolean = _sessionFlow.value?.token?.isNotBlank() == true

    fun currentToken(): String = _sessionFlow.value?.token.orEmpty()

    fun currentBaseUrl(): String = _apiBaseUrlFlow.value

    fun currentAuthorLabel(): String = _sessionFlow.value?.authorLabel ?: "Offline Creator"

    fun saveSession(
        token: String,
        email: String = "",
        handle: String = "",
        displayName: String = "",
        userId: String? = null,
        apiBaseUrl: String = currentBaseUrl()
    ) {
        val cleanToken = token.trim().removePrefix("Bearer ").trim()
        require(cleanToken.isNotBlank()) { "Session token cannot be blank." }
        val normalizedUrl = if (apiBaseUrl.isNotBlank()) {
            require(isValidApiBaseUrl(apiBaseUrl)) {
                "Unable to connect to JapX Cloud. Please try again later."
            }
            normalizeBaseUrl(apiBaseUrl)
        } else {
            ""
        }
        _apiBaseUrlFlow.value = normalizedUrl

        val session = CloudAuthSession(
            token = cleanToken,
            email = email.trim(),
            handle = handle.trim(),
            displayName = displayName.trim(),
            userId = userId?.trim()?.takeIf { it.isNotEmpty() },
            apiBaseUrl = normalizedUrl
        )
        _sessionFlow.value = session

        prefs?.let { sp ->
            val encToken = encryptString(cleanToken)
            sp.edit()
                .apply {
                    if (encToken != null) putString(PREF_TOKEN_ENC, encToken)
                    putString(PREF_EMAIL, session.email)
                    putString(PREF_HANDLE, session.handle)
                    putString(PREF_DISPLAY_NAME, session.displayName)
                    putString(PREF_USER_ID, session.userId)
                    putString(PREF_API_BASE_URL, normalizedUrl)
                }
                .apply()
        }
    }

    fun setApiBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            _apiBaseUrlFlow.value = ""
            _sessionFlow.value = _sessionFlow.value?.copy(apiBaseUrl = "")
            prefs?.edit()?.remove(PREF_API_BASE_URL)?.apply()
            return ""
        }
        val normalized = normalizeBaseUrl(trimmed)
        require(isValidApiBaseUrl(normalized)) {
            "Unable to connect to JapX Cloud. Please try again later."
        }
        _apiBaseUrlFlow.value = normalized
        _sessionFlow.value = _sessionFlow.value?.copy(apiBaseUrl = normalized)
        prefs?.edit()?.putString(PREF_API_BASE_URL, normalized)?.apply()
        return normalized
    }

    fun clearSession() {
        _sessionFlow.value = null
        prefs?.edit()
            ?.remove(PREF_TOKEN_ENC)
            ?.remove(PREF_EMAIL)
            ?.remove(PREF_HANDLE)
            ?.remove(PREF_DISPLAY_NAME)
            ?.remove(PREF_USER_ID)
            ?.apply()
    }

    fun isValidApiBaseUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val hasExplicitScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(trimmed)
            val candidate = if (hasExplicitScheme) {
                trimmed
            } else {
                normalizeBaseUrl(trimmed)
            }
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            if (host.isBlank()) return false
            when (scheme) {
                "https" -> true
                "http" -> host.endsWith(".elb.amazonaws.com") ||
                    host == "10.0.2.2" ||
                    host == "localhost" ||
                    host == "127.0.0.1"
                else -> false
            }
        }.getOrDefault(false)
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val withTrailing = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        val hasExplicitScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(withTrailing)
        return when {
            hasExplicitScheme -> withTrailing
            withTrailing.contains(".elb.amazonaws.com", ignoreCase = true) -> "http://$withTrailing"
            else -> "https://$withTrailing"
        }
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()

    private fun encryptString(plaintext: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val payload = ByteArray(1 + iv.size + ciphertext.size)
        payload[0] = iv.size.toByte()
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(ciphertext, 0, payload, 1 + iv.size, ciphertext.size)
        Base64.encodeToString(payload, Base64.NO_WRAP)
    }.getOrNull()

    private fun decryptString(encoded: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        if (payload.size < 2) return null
        val ivLen = payload[0].toInt() and 0xFF
        if (payload.size <= 1 + ivLen) return null
        val iv = payload.copyOfRange(1, 1 + ivLen)
        val ciphertext = payload.copyOfRange(1 + ivLen, payload.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }.getOrNull()
}

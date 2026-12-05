package com.example.core.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response as OkHttpResponse
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AuthInterceptor(
    private val baseUrlProvider: () -> String,
    private val tokenProvider: () -> String
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): OkHttpResponse {
        val original = chain.request()
        val apiHost = baseUrlProvider().toHttpUrlOrNull()?.host
        val requestHost = original.url.host
        val path = original.url.encodedPath
        val isAuthRoute = path.endsWith("/api/auth/login") || path.endsWith("/api/auth/register")
        val token = tokenProvider().trim()

        // Attach Bearer token only to our configured API host and never to presigned S3 URLs.
        val builder = original.newBuilder().header("Accept", "application/json")
        if (
            token.isNotBlank() &&
            !isAuthRoute &&
            apiHost != null &&
            requestHost.equals(apiHost, ignoreCase = true) &&
            original.header("Authorization") == null
        ) {
            builder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(builder.build())
    }
}

object JapXCloudApiClient {

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(
                AuthInterceptor(
                    baseUrlProvider = { JapXCloudSessionStore.currentBaseUrl() },
                    tokenProvider = { JapXCloudSessionStore.currentToken() }
                )
            )
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Separate HTTP client without AuthInterceptor for direct S3 presigned PUT uploads.
     */
    val directStorageClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.MINUTES)
            .writeTimeout(15, TimeUnit.MINUTES)
            .callTimeout(20, TimeUnit.MINUTES)
            .build()
    }

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedApi: JapXCloudApi? = null

    fun api(baseUrl: String = JapXCloudSessionStore.currentBaseUrl()): JapXCloudApi {
        val normalized = JapXCloudSessionStore.normalizeBaseUrl(baseUrl)
        require(JapXCloudSessionStore.isValidApiBaseUrl(normalized)) {
            "Connect your AWS Cloud Server URL first in Settings or Media Studio."
        }
        val existing = cachedApi
        if (existing != null && cachedBaseUrl == normalized) {
            return existing
        }
        synchronized(this) {
            val rechecked = cachedApi
            if (rechecked != null && cachedBaseUrl == normalized) {
                return rechecked
            }
            val created = Retrofit.Builder()
                .baseUrl(normalized)
                .client(httpClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(JapXCloudApi::class.java)
            cachedBaseUrl = normalized
            cachedApi = created
            return created
        }
    }

    fun api(baseUrl: String, tokenProvider: () -> String): JapXCloudApi {
        val normalized = JapXCloudSessionStore.normalizeBaseUrl(baseUrl)
        require(JapXCloudSessionStore.isValidApiBaseUrl(normalized)) {
            "Connect your AWS Cloud Server URL first in Settings or Media Studio."
        }
        val scopedClient = directStorageClient.newBuilder()
            .addInterceptor(
                AuthInterceptor(
                    baseUrlProvider = { normalized },
                    tokenProvider = tokenProvider
                )
            )
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(scopedClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(JapXCloudApi::class.java)
    }

    fun <T> unwrap(response: Response<ApiResponse<T>>, operation: String): T {
        if (!response.isSuccessful) {
            val rawError = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
            val cleaned = rawError.take(220).ifBlank { "HTTP ${response.code()}" }
            throw IllegalStateException("$operation failed (${response.code()}): $cleaned")
        }
        val body = response.body() ?: throw IllegalStateException("$operation returned empty body.")
        if (!body.success && body.data == null) {
            val detail = body.error ?: body.message ?: "Unexpected server response"
            throw IllegalStateException("$operation rejected: $detail")
        }
        return body.data ?: throw IllegalStateException("$operation did not return expected data.")
    }

    suspend fun checkHealth(baseUrl: String = JapXCloudSessionStore.currentBaseUrl()): Result<HealthResponse> =
        runCatching {
            val normalized = JapXCloudSessionStore.setApiBaseUrl(baseUrl)
            require(normalized.isNotBlank()) { "Enter your AWS Cloud Server URL first." }
            val response = api(normalized).health()
            if (!response.isSuccessful) {
                error("AWS Server health check failed (HTTP ${response.code()})")
            }
            response.body() ?: HealthResponse(status = "UP")
        }

    suspend fun signIn(
        email: String,
        password: String,
        baseUrl: String = JapXCloudSessionStore.currentBaseUrl()
    ): Result<CloudAuthSession> = runCatching {
        val trimmedEmail = email.trim()
        require(trimmedEmail.isNotBlank() && password.isNotBlank()) {
            "Email and password are required."
        }
        val normalizedUrl = JapXCloudSessionStore.setApiBaseUrl(baseUrl)
        val auth = unwrap(
            api(normalizedUrl).login(CloudAuthRequest(email = trimmedEmail, password = password)),
            "Cloud sign-in"
        )
        val token = auth.resolvedToken()
        require(token.isNotBlank()) { "Authentication succeeded but no session token was issued." }

        val user = auth.user
        val handle = user?.handle ?: user?.username ?: auth.handle ?: auth.username.orEmpty()
        val displayName = user?.displayName ?: auth.displayName.orEmpty()
        val resolvedEmail = user?.email ?: auth.email ?: trimmedEmail
        val userId = user?.publicId ?: user?.id

        JapXCloudSessionStore.saveSession(
            token = token,
            email = resolvedEmail,
            handle = handle,
            displayName = displayName,
            userId = userId,
            apiBaseUrl = normalizedUrl
        )
        JapXCloudSessionStore.sessionFlow.value!!
    }

    suspend fun registerAccount(
        email: String,
        password: String,
        username: String,
        baseUrl: String = JapXCloudSessionStore.currentBaseUrl()
    ): Result<CloudAuthSession> = runCatching {
        val trimmedEmail = email.trim()
        val trimmedHandle = username.trim()
        require(trimmedEmail.isNotBlank() && password.length >= 8) {
            "Valid email and password (8+ chars) are required."
        }
        val normalizedUrl = JapXCloudSessionStore.setApiBaseUrl(baseUrl)
        val auth = unwrap(
            api(normalizedUrl).register(
                CloudRegisterRequest(
                    email = trimmedEmail,
                    password = password,
                    username = trimmedHandle.takeIf { it.isNotBlank() },
                    displayName = trimmedHandle.takeIf { it.isNotBlank() }
                )
            ),
            "Account creation"
        )
        val token = auth.resolvedToken()
        require(token.isNotBlank()) { "Account created, please sign in." }
        val user = auth.user
        JapXCloudSessionStore.saveSession(
            token = token,
            email = user?.email ?: auth.email ?: trimmedEmail,
            handle = user?.handle ?: user?.username ?: auth.handle ?: trimmedHandle,
            displayName = user?.displayName ?: auth.displayName ?: trimmedHandle,
            userId = user?.publicId ?: user?.id,
            apiBaseUrl = normalizedUrl
        )
        JapXCloudSessionStore.sessionFlow.value!!
    }
}

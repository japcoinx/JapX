package com.example.core.network

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Resolves playback URLs, selectively attaches Bearer authentication for protected
 * JapX API media endpoints (while never leaking tokens to third-party CDNs or S3
 * presigned URLs), and inspects Media3 HTTP exceptions for recoverable 401/403 codes.
 */
object JapXPlaybackUrlResolver {

    private val PRESIGNED_S3_MARKERS = listOf(
        "X-Amz-Signature",
        "X-Amz-Algorithm",
        "X-Amz-Credential",
        "AWSAccessKeyId",
        "Signature="
    )

    fun resolve(
        rawUrl: String,
        apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl()
    ): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""

        if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("android.resource://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true)
        ) {
            return trimmed
        }

        val normalizedBase = JapXCloudSessionStore.normalizeBaseUrl(apiBaseUrl)
        if (normalizedBase.isBlank()) return trimmed

        val baseHttpUrl = normalizedBase.toHttpUrlOrNull() ?: return trimmed
        return if (trimmed.startsWith("/")) {
            "${baseHttpUrl.scheme}://${baseHttpUrl.host}${trimmed}"
        } else {
            normalizedBase + trimmed.trimStart('/')
        }
    }

    fun isPresignedS3Url(url: String): Boolean {
        return PRESIGNED_S3_MARKERS.any { marker ->
            url.contains(marker, ignoreCase = true)
        }
    }

    fun headersForPlaybackUrl(
        url: String,
        apiBaseUrl: String = JapXCloudSessionStore.currentBaseUrl(),
        token: String = JapXCloudSessionStore.currentToken()
    ): Map<String, String> {
        val cleanedToken = token.trim()
        if (cleanedToken.isBlank()) return emptyMap()
        if (isPresignedS3Url(url)) return emptyMap()

        val targetHttpUrl = url.toHttpUrlOrNull() ?: return emptyMap()
        val apiHost = JapXCloudSessionStore.normalizeBaseUrl(apiBaseUrl).toHttpUrlOrNull()?.host
            ?: return emptyMap()

        if (!targetHttpUrl.host.equals(apiHost, ignoreCase = true)) {
            return emptyMap()
        }

        return mapOf("Authorization" to "Bearer $cleanedToken")
    }

    @OptIn(UnstableApi::class)
    fun extractHttpResponseCode(throwable: Throwable?): Int? {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 12) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current.responseCode
            }
            current = current.cause
            depth++
        }
        return null
    }

    @OptIn(UnstableApi::class)
    fun createDataSourceFactory(context: Context): DataSource.Factory {
        val appContext = context.applicationContext
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(Util.getUserAgent(appContext, "JapX"))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(8_000)
        val upstreamFactory = DefaultDataSource.Factory(appContext, httpDataSourceFactory)
        return AuthAwareDataSourceFactory(upstreamFactory)
    }

    @OptIn(UnstableApi::class)
    private class AuthAwareDataSourceFactory(
        private val upstreamFactory: DataSource.Factory
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return AuthAwareDataSource(upstreamFactory.createDataSource())
        }
    }

    @OptIn(UnstableApi::class)
    private class AuthAwareDataSource(
        private val delegate: DataSource
    ) : DataSource {
        override fun addTransferListener(transferListener: TransferListener) {
            delegate.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val resolvedUrl = resolve(dataSpec.uri.toString())
            val resolvedUri = if (resolvedUrl.isNotBlank()) resolvedUrl.toUri() else dataSpec.uri
            val extraHeaders = if (resolvedUrl.startsWith("http", ignoreCase = true)) {
                headersForPlaybackUrl(resolvedUrl)
            } else {
                emptyMap()
            }

            val updatedSpec = if (extraHeaders.isEmpty() && resolvedUri == dataSpec.uri) {
                dataSpec
            } else {
                val mergedHeaders = if (extraHeaders.isEmpty()) {
                    dataSpec.httpRequestHeaders
                } else {
                    dataSpec.httpRequestHeaders.toMutableMap().apply {
                        extraHeaders.forEach { (key, value) -> putIfAbsent(key, value) }
                    }
                }
                dataSpec.buildUpon()
                    .setUri(resolvedUri)
                    .setHttpRequestHeaders(mergedHeaders)
                    .build()
            }
            return delegate.open(updatedSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return delegate.read(buffer, offset, length)
        }

        override fun getUri(): Uri? = delegate.uri

        override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

        override fun close() {
            delegate.close()
        }
    }
}

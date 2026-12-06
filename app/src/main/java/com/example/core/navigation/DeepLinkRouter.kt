package com.example.core.navigation

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface DeepLinkTarget {
    data class PagerTab(val pageIndex: Int) : DeepLinkTarget
    data class Route(val destinationRoute: String) : DeepLinkTarget
}

object DeepLinkRouter {
    const val PLAY_SIGNING_SHA256 =
        "E7:BE:FC:E0:C5:71:EC:D7:3A:0B:4C:42:13:F3:A4:01:02:A0:38:A9:E2:74:2A:F1:81:B1:22:CD:6E:04:3D:35"

    private val allowedWebHosts = setOf(
        "japx.app",
        "www.japx.app",
        "aistudio.japx.app"
    )

    fun parse(rawUri: String?): DeepLinkTarget? {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val sanitized = trimmed.replace(" ", "%20")
        val parsed = runCatching { URI.create(sanitized) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null

        val segments: List<String> = when (scheme) {
            "japx" -> {
                val hostPart = parsed.host?.trim('/')?.takeIf { it.isNotEmpty() }
                val pathParts = parsed.path
                    ?.split('/')
                    ?.filter { it.isNotBlank() }
                    .orEmpty()
                if (hostPart != null) listOf(hostPart) + pathParts else pathParts
            }
            "https", "http" -> {
                val host = parsed.host?.lowercase() ?: return null
                if (host !in allowedWebHosts) return null
                parsed.path
                    ?.split('/')
                    ?.filter { it.isNotBlank() }
                    .orEmpty()
            }
            else -> return null
        }

        if (segments.isEmpty()) {
            return DeepLinkTarget.PagerTab(0)
        }

        val queryParams = parseQueryParams(parsed.rawQuery)
        val first = segments[0].lowercase()
        val second = segments.getOrNull(1)?.takeIf { it.isNotBlank() }

        return when (first) {
            "feed", "home" -> DeepLinkTarget.PagerTab(0)
            "messages", "inbox" -> DeepLinkTarget.PagerTab(1)
            "chat" -> {
                val creator = second ?: queryParams["creator"] ?: queryParams["name"]
                if (creator.isNullOrBlank()) {
                    DeepLinkTarget.PagerTab(1)
                } else {
                    DeepLinkTarget.Route("chat/${encodeSegment(creator)}")
                }
            }
            "wallet" -> DeepLinkTarget.PagerTab(2)
            "profile" -> {
                val userId = second ?: queryParams["id"] ?: queryParams["userId"]
                if (userId.isNullOrBlank()) {
                    DeepLinkTarget.PagerTab(3)
                } else {
                    DeepLinkTarget.Route("user_profile/${encodeSegment(userId)}")
                }
            }
            "user", "u" -> {
                val userId = second ?: queryParams["id"] ?: queryParams["userId"]
                if (userId.isNullOrBlank()) {
                    DeepLinkTarget.PagerTab(3)
                } else {
                    DeepLinkTarget.Route("user_profile/${encodeSegment(userId)}")
                }
            }
            "live", "livestream" -> DeepLinkTarget.Route(Destinations.LIVESTREAM)
            "studio", "media_studio", "media-studio" -> DeepLinkTarget.Route(Destinations.MEDIA_STUDIO)
            "upload" -> {
                val record = queryParams["record"]?.equals("true", ignoreCase = true) == true
                if (record) {
                    DeepLinkTarget.Route("upload_video?record=true")
                } else {
                    DeepLinkTarget.Route(Destinations.UPLOAD_VIDEO)
                }
            }
            "record" -> DeepLinkTarget.Route("upload_video?record=true")
            "marketplace", "market" -> DeepLinkTarget.Route(Destinations.MARKETPLACE)
            "dao" -> DeepLinkTarget.Route(Destinations.DAO)
            "japid", "jap_id", "jap-id" -> DeepLinkTarget.Route(Destinations.JAP_ID)
            "connect", "japx_connect", "japx-connect" -> DeepLinkTarget.Route(Destinations.JAPX_CONNECT)
            "pulse", "japx_pulse", "japx-pulse", "radar" -> DeepLinkTarget.Route(Destinations.PULSE)
            else -> DeepLinkTarget.PagerTab(0)
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val key = pair.substring(0, idx)
                val value = pair.substring(idx + 1)
                key to value
            }
            .toMap()
    }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

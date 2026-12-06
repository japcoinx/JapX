package com.example.features.wallet.data

import com.example.BuildConfig

data class ResolvedTurnkeyAuthConfig(
    val authProxyConfigId: String,
    val organizationId: String,
    val rpId: String
) {
    val isReady: Boolean
        get() = authProxyConfigId.isNotBlank() &&
            organizationId.isNotBlank() &&
            rpId.isNotBlank()
}

/**
 * Resolves Turnkey Auth Proxy, Organization, and WebAuthn Relying Party configuration,
 * automatically falling back to verified defaults if BuildConfig/Secrets contain placeholders,
 * an organizationId accidentally pasted into authProxyConfigId, or a non-domain rpId.
 */
object TurnkeyAuthConfigResolver {

    const val FALLBACK_AUTH_PROXY_CONFIG_ID = "01a24191-c80b-7ba5-b04c-f7ed52f00098"
    const val FALLBACK_ORGANIZATION_ID = "6dd9f69d-a22e-47cc-b521-a80456520b08"
    const val FALLBACK_RP_ID = "aistudio.japx.app"

    private val uuidRegex =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    private val domainRegex =
        Regex("^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,63}$")

    fun resolve(
        configuredAuthProxyConfigId: String = BuildConfig.TURNKEY_AUTH_PROXY_CONFIG_ID,
        configuredOrganizationId: String = BuildConfig.TURNKEY_ORGANIZATION_ID,
        configuredRpId: String = BuildConfig.TURNKEY_RP_ID,
        defaultAuthProxyConfigId: String = BuildConfig.DEFAULT_TURNKEY_AUTH_PROXY_CONFIG_ID,
        defaultOrganizationId: String = FALLBACK_ORGANIZATION_ID,
        defaultRpId: String = BuildConfig.DEFAULT_TURNKEY_RP_ID
    ): ResolvedTurnkeyAuthConfig {
        val safeDefaultOrg = defaultOrganizationId.trim()
            .takeIf { isValidUuid(it) }
            ?: FALLBACK_ORGANIZATION_ID
        val orgId = configuredOrganizationId.trim()
            .takeIf { isValidUuid(it) }
            ?: safeDefaultOrg

        val safeDefaultProxy = defaultAuthProxyConfigId.trim()
            .takeIf { isValidUuid(it) && !it.equals(orgId, ignoreCase = true) }
            ?: FALLBACK_AUTH_PROXY_CONFIG_ID

        val proxyId = configuredAuthProxyConfigId.trim()
            .takeIf {
                it.isNotBlank() &&
                    !it.startsWith("REPLACE_WITH_", ignoreCase = true) &&
                    isValidUuid(it) &&
                    !it.equals(orgId, ignoreCase = true)
            }
            ?: safeDefaultProxy

        val safeDefaultRp = defaultRpId.trim()
            .lowercase()
            .takeIf { isValidRpDomain(it) }
            ?: FALLBACK_RP_ID

        val rpId = configuredRpId.trim()
            .lowercase()
            .takeIf { isValidRpDomain(it) }
            ?: safeDefaultRp

        return ResolvedTurnkeyAuthConfig(
            authProxyConfigId = proxyId,
            organizationId = orgId,
            rpId = rpId
        )
    }

    fun isValidUuid(value: String): Boolean = uuidRegex.matches(value.trim())

    fun isValidRpDomain(value: String): Boolean {
        val clean = value.trim()
        if (clean.length > 253) return false
        return domainRegex.matches(clean)
    }
}

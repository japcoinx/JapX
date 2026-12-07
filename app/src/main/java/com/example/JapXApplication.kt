package com.example

import android.app.Application
import android.util.Log
import com.example.core.network.JapXCloudSessionStore
import com.turnkey.core.TurnkeyContext
import com.turnkey.core.models.AuthConfig
import com.turnkey.core.models.CreateSubOrgParams
import com.turnkey.core.models.CustomWallet
import com.turnkey.core.models.MethodCreateSubOrgParams
import com.turnkey.core.models.TurnkeyConfig
import com.turnkey.types.V1AddressFormat
import com.turnkey.types.V1Curve
import com.turnkey.types.V1PathFormat
import com.turnkey.types.V1WalletAccountParams

class JapXApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        JapXCloudSessionStore.init(this)
        com.example.core.data.SocialProfileRepository.init(this)
        com.example.features.wallet.data.TurnkeyWalletManager.init(this)

        val defaultSubOrgParams = CreateSubOrgParams(
            customWallet = CustomWallet(
                walletName = "JapX Wallet",
                walletAccounts = listOf(
                    V1WalletAccountParams(
                        addressFormat = V1AddressFormat.ADDRESS_FORMAT_BITCOIN_MAINNET_P2WPKH,
                        curve = V1Curve.CURVE_SECP256K1,
                        path = "m/84'/0'/0'/0/0",
                        pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                    ),
                    V1WalletAccountParams(
                        addressFormat = V1AddressFormat.ADDRESS_FORMAT_SOLANA,
                        curve = V1Curve.CURVE_ED25519,
                        path = "m/44'/501'/0'/0'",
                        pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                    ),
                    V1WalletAccountParams(
                        addressFormat = V1AddressFormat.ADDRESS_FORMAT_ETHEREUM,
                        curve = V1Curve.CURVE_SECP256K1,
                        path = "m/44'/60'/0'/0/0",
                        pathFormat = V1PathFormat.PATH_FORMAT_BIP32
                    )
                )
            )
        )

        val turnkeyConfig = com.example.features.wallet.data.TurnkeyAuthConfigResolver.resolve()

        runCatching {
            TurnkeyContext.init(
                app = this,
                config = TurnkeyConfig(
                    apiBaseUrl = "https://api.turnkey.com",
                    authProxyBaseUrl = "https://authproxy.turnkey.com",
                    authProxyConfigId = turnkeyConfig.authProxyConfigId,
                    organizationId = turnkeyConfig.organizationId,
                    appScheme = "japx",
                    authConfig = AuthConfig(
                        rpId = turnkeyConfig.rpId,
                        createSubOrgParams = MethodCreateSubOrgParams(
                            emailOtpAuth = defaultSubOrgParams,
                            passkeyAuth = defaultSubOrgParams,
                            oAuth = defaultSubOrgParams
                        )
                    )
                )
            )
        }.onFailure { error ->
            Log.e("JapXApplication", "TurnkeyContext initialization failed", error)
        }
    }
}

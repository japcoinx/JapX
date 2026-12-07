package com.example.features.wallet.data

import androidx.annotation.DrawableRes
import com.example.R
import com.example.core.network.BlockchainNetwork
import com.example.core.network.RawTransactionBuilder
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class TokenStandard(val label: String) {
    UTXO("Native UTXO"),
    NATIVE("Native"),
    ERC20("ERC-20"),
    SPL("SPL Token"),
    TOKEN_2022("Token-2022")
}

enum class BalanceSource(val label: String) {
    BITCOIN_REST_UTXO("Bitcoin Esplora UTXO API"),
    EVM_NATIVE_RPC("EVM JSON-RPC eth_getBalance"),
    EVM_ERC20_BALANCE_OF("ERC-20 balanceOf(address)"),
    SOLANA_NATIVE_RPC("Solana JSON-RPC getBalance"),
    SOLANA_SPL_TOKEN_ACCOUNTS("Solana SPL getTokenAccountsByOwner"),
    UNCONFIGURED_DEPLOYMENT("Unconfigured deployment")
}

data class WalletTokenConfig(
    val id: String,
    val name: String,
    val symbol: String,
    @DrawableRes val logoResId: Int,
    val logoUrl: String? = null,
    val network: BlockchainNetwork,
    val chainId: Int,
    val standard: TokenStandard,
    val contractAddress: String?,
    val fixedDecimals: Int? = null,
    val decimalsDynamic: Boolean = false,
    val balanceSource: BalanceSource,
    val isEnabled: Boolean = true,
    val statusNote: String? = null
) {
    val networkLabel: String
        get() = network.mainnetLabel

    val displayNetworkTitle: String
        get() = "$symbol — ${network.displayName}"
}

/**
 * Central multichain token configuration registry for JapX Wallet.
 * Every chain deployment is modeled independently with its official logo resource,
 * standard, contract/mint, decimals rule, balance source, and enabled status.
 */
object WalletAssetRegistry {

    const val OFFICIAL_JAP_LOGO_URL =
        "https://www.image2url.com/r2/default/images/1781518831978-b1263b85-7843-400a-9364-1fef4b5e98cf.jpg"

    const val BITCOIN_CHAIN_ID = 0
    const val ETHEREUM_CHAIN_ID = 1
    const val POLYGON_CHAIN_ID = 137
    const val SOLANA_CHAIN_ID = 101

    const val SOLANA_SYSTEM_PROGRAM_ID = "11111111111111111111111111111111"
    const val SOLANA_TOKEN_PROGRAM_ID = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
    const val SOLANA_TOKEN_2022_PROGRAM_ID = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"
    const val SOLANA_ASSOCIATED_TOKEN_PROGRAM_ID = "ATokenGPvbdGVxr1b2hvZbsiqW5xWH25efTNsLJA8knL"

    const val ETH_JAP_CONTRACT = "0x372cefcddf87ddb5e1d5de8399a47afda2d8e189"
    const val ETH_USDC_CONTRACT = "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"
    const val ETH_USDT_CONTRACT = "0xdAC17F958D2ee523a2206206994597C13D831ec7"

    const val POLYGON_USDC_CONTRACT = "0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359"
    const val POLYGON_USDT_CONTRACT = "0xc2132D05D31c914a87C6611C10748AEb04B58e8F"

    const val SOLANA_JAP_MINT = "DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz"
    const val SOLANA_USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    const val SOLANA_USDT_MINT = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"

    private const val ZERO_EVM_ADDRESS = "0x0000000000000000000000000000000000000000"

    val BITCOIN_NATIVE = WalletTokenConfig(
        id = "btc_native",
        name = "Bitcoin",
        symbol = "BTC",
        logoResId = R.drawable.ic_token_btc,
        network = BlockchainNetwork.BITCOIN,
        chainId = BITCOIN_CHAIN_ID,
        standard = TokenStandard.UTXO,
        contractAddress = null,
        fixedDecimals = 8,
        decimalsDynamic = false,
        balanceSource = BalanceSource.BITCOIN_REST_UTXO,
        isEnabled = true
    )

    val ETHEREUM_NATIVE = WalletTokenConfig(
        id = "eth_native",
        name = "Ethereum",
        symbol = "ETH",
        logoResId = R.drawable.ic_token_eth,
        network = BlockchainNetwork.ETHEREUM,
        chainId = ETHEREUM_CHAIN_ID,
        standard = TokenStandard.NATIVE,
        contractAddress = null,
        fixedDecimals = 18,
        decimalsDynamic = false,
        balanceSource = BalanceSource.EVM_NATIVE_RPC,
        isEnabled = true
    )

    val SOLANA_NATIVE = WalletTokenConfig(
        id = "sol_native",
        name = "Solana",
        symbol = "SOL",
        logoResId = R.drawable.ic_token_sol,
        network = BlockchainNetwork.SOLANA,
        chainId = SOLANA_CHAIN_ID,
        standard = TokenStandard.NATIVE,
        contractAddress = null,
        fixedDecimals = 9,
        decimalsDynamic = false,
        balanceSource = BalanceSource.SOLANA_NATIVE_RPC,
        isEnabled = true
    )

    val POLYGON_NATIVE = WalletTokenConfig(
        id = "pol_native",
        name = "Polygon",
        symbol = "POL",
        logoResId = R.drawable.ic_token_pol,
        network = BlockchainNetwork.POLYGON,
        chainId = POLYGON_CHAIN_ID,
        standard = TokenStandard.NATIVE,
        contractAddress = null,
        fixedDecimals = 18,
        decimalsDynamic = false,
        balanceSource = BalanceSource.EVM_NATIVE_RPC,
        isEnabled = true
    )

    val ETHEREUM_JAP = WalletTokenConfig(
        id = "eth_jap",
        name = "Japcoin",
        symbol = "JAP",
        logoResId = R.drawable.ic_token_jap_official,
        logoUrl = OFFICIAL_JAP_LOGO_URL,
        network = BlockchainNetwork.ETHEREUM,
        chainId = ETHEREUM_CHAIN_ID,
        standard = TokenStandard.ERC20,
        contractAddress = ETH_JAP_CONTRACT,
        fixedDecimals = null,
        decimalsDynamic = true,
        balanceSource = BalanceSource.EVM_ERC20_BALANCE_OF,
        isEnabled = true
    )

    val SOLANA_JAP = WalletTokenConfig(
        id = "sol_jap",
        name = "Japcoin",
        symbol = "JAP",
        logoResId = R.drawable.ic_token_jap_official,
        logoUrl = OFFICIAL_JAP_LOGO_URL,
        network = BlockchainNetwork.SOLANA,
        chainId = SOLANA_CHAIN_ID,
        standard = TokenStandard.SPL,
        contractAddress = SOLANA_JAP_MINT,
        fixedDecimals = null,
        decimalsDynamic = true,
        balanceSource = BalanceSource.SOLANA_SPL_TOKEN_ACCOUNTS,
        isEnabled = true
    )

    // Polygon has no verified JAP contract deployment; listed separately as disabled without fabricating an address.
    val POLYGON_JAP = WalletTokenConfig(
        id = "polygon_jap",
        name = "Japcoin",
        symbol = "JAP",
        logoResId = R.drawable.ic_token_jap_official,
        logoUrl = OFFICIAL_JAP_LOGO_URL,
        network = BlockchainNetwork.POLYGON,
        chainId = POLYGON_CHAIN_ID,
        standard = TokenStandard.ERC20,
        contractAddress = null,
        fixedDecimals = null,
        decimalsDynamic = false,
        balanceSource = BalanceSource.UNCONFIGURED_DEPLOYMENT,
        isEnabled = false,
        statusNote = "Contract not deployed on Polygon"
    )

    val ETHEREUM_USDT = WalletTokenConfig(
        id = "eth_usdt",
        name = "Tether",
        symbol = "USDT",
        logoResId = R.drawable.ic_token_usdt,
        network = BlockchainNetwork.ETHEREUM,
        chainId = ETHEREUM_CHAIN_ID,
        standard = TokenStandard.ERC20,
        contractAddress = ETH_USDT_CONTRACT,
        fixedDecimals = 6,
        decimalsDynamic = false,
        balanceSource = BalanceSource.EVM_ERC20_BALANCE_OF,
        isEnabled = true
    )

    val POLYGON_USDT = WalletTokenConfig(
        id = "polygon_usdt",
        name = "Tether",
        symbol = "USDT",
        logoResId = R.drawable.ic_token_usdt,
        network = BlockchainNetwork.POLYGON,
        chainId = POLYGON_CHAIN_ID,
        standard = TokenStandard.ERC20,
        contractAddress = POLYGON_USDT_CONTRACT,
        fixedDecimals = 6,
        decimalsDynamic = false,
        balanceSource = BalanceSource.EVM_ERC20_BALANCE_OF,
        isEnabled = true
    )

    val SOLANA_USDT = WalletTokenConfig(
        id = "sol_usdt",
        name = "Tether",
        symbol = "USDT",
        logoResId = R.drawable.ic_token_usdt,
        network = BlockchainNetwork.SOLANA,
        chainId = SOLANA_CHAIN_ID,
        standard = TokenStandard.SPL,
        contractAddress = SOLANA_USDT_MINT,
        fixedDecimals = 6,
        decimalsDynamic = true,
        balanceSource = BalanceSource.SOLANA_SPL_TOKEN_ACCOUNTS,
        isEnabled = true
    )

    val ETHEREUM_USDC = WalletTokenConfig(
        id = "eth_usdc",
        name = "USD Coin",
        symbol = "USDC",
        logoResId = R.drawable.ic_token_usdc,
        network = BlockchainNetwork.ETHEREUM,
        chainId = ETHEREUM_CHAIN_ID,
        standard = TokenStandard.ERC20,
        contractAddress = ETH_USDC_CONTRACT,
        fixedDecimals = 6,
        decimalsDynamic = false,
        balanceSource = BalanceSource.EVM_ERC20_BALANCE_OF,
        isEnabled = true
    )

    val POLYGON_USDC = WalletTokenConfig(
        id = "polygon_usdc",
        name = "USD Coin",
        symbol = "USDC",
        logoResId = R.drawable.ic_token_usdc,
        network = BlockchainNetwork.POLYGON,
        chainId = POLYGON_CHAIN_ID,
        standard = TokenStandard.ERC20,
        contractAddress = POLYGON_USDC_CONTRACT,
        fixedDecimals = 6,
        decimalsDynamic = false,
        balanceSource = BalanceSource.EVM_ERC20_BALANCE_OF,
        isEnabled = true
    )

    val SOLANA_USDC = WalletTokenConfig(
        id = "sol_usdc",
        name = "USD Coin",
        symbol = "USDC",
        logoResId = R.drawable.ic_token_usdc,
        network = BlockchainNetwork.SOLANA,
        chainId = SOLANA_CHAIN_ID,
        standard = TokenStandard.SPL,
        contractAddress = SOLANA_USDC_MINT,
        fixedDecimals = 6,
        decimalsDynamic = true,
        balanceSource = BalanceSource.SOLANA_SPL_TOKEN_ACCOUNTS,
        isEnabled = true
    )

    val allAssets: List<WalletTokenConfig> = listOf(
        BITCOIN_NATIVE,
        ETHEREUM_NATIVE,
        SOLANA_NATIVE,
        POLYGON_NATIVE,
        ETHEREUM_JAP,
        SOLANA_JAP,
        POLYGON_JAP,
        ETHEREUM_USDT,
        POLYGON_USDT,
        SOLANA_USDT,
        ETHEREUM_USDC,
        POLYGON_USDC,
        SOLANA_USDC
    )

    fun assetsForNetwork(network: BlockchainNetwork): List<WalletTokenConfig> =
        allAssets.filter { it.network == network }

    fun enabledAssetsForNetwork(network: BlockchainNetwork): List<WalletTokenConfig> =
        allAssets.filter { it.network == network && it.isEnabled }

    fun findAssetById(id: String): WalletTokenConfig? =
        allAssets.firstOrNull { it.id == id }

    fun findErc20Token(network: BlockchainNetwork, symbol: String): WalletTokenConfig? =
        allAssets.firstOrNull {
            it.isEnabled &&
                it.network == network &&
                it.standard == TokenStandard.ERC20 &&
                it.symbol.equals(symbol, ignoreCase = true)
        }

    fun findSolanaSplToken(symbol: String): WalletTokenConfig? =
        allAssets.firstOrNull {
            it.isEnabled &&
                it.network == BlockchainNetwork.SOLANA &&
                (it.standard == TokenStandard.SPL || it.standard == TokenStandard.TOKEN_2022) &&
                it.symbol.equals(symbol, ignoreCase = true)
        }

    fun findSolanaSplTokenByMint(mintAddress: String): WalletTokenConfig? =
        allAssets.firstOrNull {
            it.isEnabled &&
                it.network == BlockchainNetwork.SOLANA &&
                (it.standard == TokenStandard.SPL || it.standard == TokenStandard.TOKEN_2022) &&
                it.contractAddress.equals(mintAddress.trim(), ignoreCase = false)
        }

    fun isSupportedSolanaTokenProgram(programId: String?): Boolean {
        val clean = programId?.trim() ?: return false
        return clean == SOLANA_TOKEN_PROGRAM_ID || clean == SOLANA_TOKEN_2022_PROGRAM_ID
    }

    fun validateSolanaMintAndChain(
        mintAddress: String,
        network: BlockchainNetwork,
        expectedChainId: Int = SOLANA_CHAIN_ID
    ): Result<String> {
        if (network != BlockchainNetwork.SOLANA || network.chainId != expectedChainId) {
            return Result.failure(
                IllegalArgumentException(
                    "Solana SPL mint requires Solana Mainnet (chainId $expectedChainId), got ${network.displayName}."
                )
            )
        }
        val trimmed = mintAddress.trim()
        if (!RawTransactionBuilder.isValidSolanaAddress(trimmed)) {
            return Result.failure(IllegalArgumentException("Invalid Solana SPL mint address: $mintAddress"))
        }
        return Result.success(trimmed)
    }

    fun logoConfigForSymbol(symbol: String): Pair<Int, String?> = when (symbol.trim().uppercase()) {
        "BTC" -> R.drawable.ic_token_btc to null
        "ETH" -> R.drawable.ic_token_eth to null
        "SOL" -> R.drawable.ic_token_sol to null
        "POL", "MATIC" -> R.drawable.ic_token_pol to null
        "USDT" -> R.drawable.ic_token_usdt to null
        "USDC" -> R.drawable.ic_token_usdc to null
        "JAP" -> R.drawable.ic_token_jap_official to OFFICIAL_JAP_LOGO_URL
        else -> R.drawable.ic_token_jap_official to null
    }

    fun validateErc20Deployment(
        token: WalletTokenConfig,
        targetNetwork: BlockchainNetwork
    ): Result<WalletTokenConfig> {
        if (!token.isEnabled) {
            return Result.failure(
                IllegalStateException(
                    token.statusNote ?: "${token.symbol} is disabled on ${token.networkLabel}."
                )
            )
        }
        if (token.standard != TokenStandard.ERC20) {
            return Result.failure(
                IllegalArgumentException("${token.symbol} is ${token.standard.label}, not an ERC-20 token.")
            )
        }
        if (targetNetwork == BlockchainNetwork.SOLANA ||
            targetNetwork == BlockchainNetwork.BITCOIN ||
            targetNetwork != token.network ||
            targetNetwork.chainId != token.chainId
        ) {
            return Result.failure(
                IllegalArgumentException(
                    "${token.symbol} (${token.name}) is deployed on ${token.network.displayName} (Chain ID ${token.chainId}), not ${targetNetwork.displayName} (Chain ID ${targetNetwork.chainId})."
                )
            )
        }
        val contract = token.contractAddress?.trim().orEmpty()
        if (!isValidNonZeroEvmContract(contract)) {
            return Result.failure(
                IllegalArgumentException("Invalid ERC-20 contract address for ${token.symbol}: $contract")
            )
        }
        return Result.success(token.copy(contractAddress = contract))
    }

    fun validateErc20ContractAndChain(
        contractAddress: String,
        network: BlockchainNetwork,
        expectedChainId: Int
    ): Result<String> {
        if (network == BlockchainNetwork.SOLANA || network == BlockchainNetwork.BITCOIN) {
            return Result.failure(
                IllegalArgumentException("ERC-20 contract calls require an EVM network, not ${network.displayName}.")
            )
        }
        if (network.chainId != expectedChainId) {
            return Result.failure(
                IllegalArgumentException(
                    "Chain mismatch: expected chainId $expectedChainId, got ${network.displayName} (chainId ${network.chainId})."
                )
            )
        }
        val trimmed = contractAddress.trim()
        if (!isValidNonZeroEvmContract(trimmed)) {
            return Result.failure(IllegalArgumentException("Invalid EVM contract address: $contractAddress"))
        }
        return Result.success(trimmed)
    }

    fun isValidNonZeroEvmContract(address: String?): Boolean {
        val trimmed = address?.trim() ?: return false
        if (!RawTransactionBuilder.isValidEvmAddress(trimmed)) return false
        return !trimmed.equals(ZERO_EVM_ADDRESS, ignoreCase = true)
    }

    fun parseExactDecimalToRawUnits(amountText: String, decimals: Int): BigInteger? {
        require(decimals in 0..36) { "Unsupported token decimals: $decimals" }
        val cleaned = amountText.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val bd = runCatching { BigDecimal(cleaned) }.getOrNull() ?: return null
        if (bd <= BigDecimal.ZERO) return null
        val scaled = bd.movePointRight(decimals)
        return runCatching { scaled.toBigIntegerExact() }.getOrNull()
    }

    fun rawUnitsToDecimal(rawUnits: BigInteger, decimals: Int): BigDecimal {
        require(decimals in 0..36) { "Unsupported token decimals: $decimals" }
        return BigDecimal(rawUnits).movePointLeft(decimals)
    }

    fun rawUnitsToDouble(rawUnits: BigInteger, decimals: Int): Double {
        val scale = decimals.coerceIn(0, 18)
        return rawUnitsToDecimal(rawUnits, decimals)
            .setScale(scale.coerceAtLeast(2), RoundingMode.DOWN)
            .toDouble()
    }

    fun formatTokenBalance(rawUnits: BigInteger, decimals: Int): String {
        require(decimals in 0..36) { "Unsupported token decimals: $decimals" }
        if (rawUnits <= BigInteger.ZERO) return "0.00"
        val decimalValue = rawUnitsToDecimal(rawUnits, decimals)
        val absValue = decimalValue.abs()
        val maxFraction = when {
            decimals == 0 -> 0
            absValue < BigDecimal("0.0001") -> minOf(decimals, 8)
            absValue < BigDecimal.ONE -> minOf(decimals, 6)
            else -> minOf(decimals, 4)
        }
        val minFraction = if (decimals == 0) 0 else 2
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = if (maxFraction == 0) {
            "#,##0"
        } else {
            val optional = "#".repeat((maxFraction - minFraction).coerceAtLeast(0))
            "#,##0.${"0".repeat(minFraction)}$optional"
        }
        val rounded = decimalValue.setScale(maxFraction, RoundingMode.DOWN)
        return DecimalFormat(pattern, symbols).format(rounded)
    }

    fun formatNativeAmount(amount: Double, decimals: Int): String {
        if (amount <= 0.0) return "0.00"
        val maxScale = minOf(decimals, 8)
        val bd = BigDecimal.valueOf(amount)
        val raw = bd.movePointRight(maxScale).toBigInteger()
        return formatTokenBalance(raw, maxScale)
    }
}

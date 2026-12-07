package com.example

import com.example.core.network.BitcoinModule
import com.example.core.network.BitcoinUtxo
import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.HttpGetTransport
import com.example.core.network.JsonRpcTransport
import com.example.core.network.RawTransactionBuilder
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.BalanceSource
import com.example.features.wallet.data.TokenStandard
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletUiState
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class MultichainWalletRegistryTest {

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val listAdapter = moshi.adapter<List<Map<String, Any?>>>(
        Types.newParameterizedType(
            List::class.java,
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
    )

    @Test
    fun `registry contains all 7 supported asset types with official logos`() {
        val symbols = WalletAssetRegistry.allAssets.map { it.symbol }.toSet()
        assertEquals(setOf("BTC", "ETH", "SOL", "POL", "JAP", "USDT", "USDC"), symbols)

        for (asset in WalletAssetRegistry.allAssets) {
            assertTrue("Expected non-zero drawable for ${asset.id}", asset.logoResId != 0)
        }

        val (btcRes, btcUrl) = WalletAssetRegistry.logoConfigForSymbol("BTC")
        val (ethRes, _) = WalletAssetRegistry.logoConfigForSymbol("ETH")
        val (solRes, _) = WalletAssetRegistry.logoConfigForSymbol("SOL")
        val (polRes, _) = WalletAssetRegistry.logoConfigForSymbol("POL")
        val (usdtRes, _) = WalletAssetRegistry.logoConfigForSymbol("USDT")
        val (usdcRes, _) = WalletAssetRegistry.logoConfigForSymbol("USDC")
        val (japRes, japUrl) = WalletAssetRegistry.logoConfigForSymbol("JAP")

        assertNull(btcUrl)
        assertEquals(
            "https://www.image2url.com/r2/default/images/1781518831978-b1263b85-7843-400a-9364-1fef4b5e98cf.jpg",
            japUrl
        )
        val distinctLogos = setOf(btcRes, ethRes, solRes, polRes, usdtRes, usdcRes, japRes)
        assertEquals(7, distinctLogos.size)
    }

    @Test
    fun `JAP has separate network entries and Polygon is disabled without inventing a contract`() {
        val japEntries = WalletAssetRegistry.allAssets.filter { it.symbol == "JAP" }
        assertEquals(3, japEntries.size)

        val ethJap = japEntries.first { it.network == BlockchainNetwork.ETHEREUM }
        assertTrue(ethJap.isEnabled)
        assertEquals("0x372cefcddf87ddb5e1d5de8399a47afda2d8e189", ethJap.contractAddress)
        assertEquals(TokenStandard.ERC20, ethJap.standard)
        assertEquals(WalletAssetRegistry.OFFICIAL_JAP_LOGO_URL, ethJap.logoUrl)

        val solJap = japEntries.first { it.network == BlockchainNetwork.SOLANA }
        assertTrue(solJap.isEnabled)
        assertEquals(WalletAssetRegistry.SOLANA_JAP_MINT, solJap.contractAddress)
        assertEquals(TokenStandard.SPL, solJap.standard)
        assertEquals(WalletAssetRegistry.OFFICIAL_JAP_LOGO_URL, solJap.logoUrl)

        val polJap = japEntries.first { it.network == BlockchainNetwork.POLYGON }
        assertFalse(polJap.isEnabled)
        assertNull(polJap.contractAddress)
        assertEquals(BalanceSource.UNCONFIGURED_DEPLOYMENT, polJap.balanceSource)
        assertFalse(WalletAssetRegistry.enabledAssetsForNetwork(BlockchainNetwork.POLYGON).any { it.symbol == "JAP" })
    }

    @Test
    fun `USDT and USDC deployments are configured separately across Ethereum Polygon and Solana`() {
        val usdtNetworks = WalletAssetRegistry.allAssets.filter { it.symbol == "USDT" }.map { it.network }.toSet()
        val usdcNetworks = WalletAssetRegistry.allAssets.filter { it.symbol == "USDC" }.map { it.network }.toSet()
        val expected = setOf(BlockchainNetwork.ETHEREUM, BlockchainNetwork.POLYGON, BlockchainNetwork.SOLANA)

        assertEquals(expected, usdtNetworks)
        assertEquals(expected, usdcNetworks)

        assertNotEquals(
            WalletAssetRegistry.ETHEREUM_USDT.contractAddress,
            WalletAssetRegistry.POLYGON_USDT.contractAddress
        )
        assertNotEquals(
            WalletAssetRegistry.ETHEREUM_USDC.contractAddress,
            WalletAssetRegistry.POLYGON_USDC.contractAddress
        )
    }

    @Test
    fun `validates Bitcoin Mainnet addresses and builds SegWit unsigned transaction`() {
        // BIP-173 / BIP-350 / Base58Check Mainnet test vectors
        val validBech32 = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"
        val validTaproot = "bc1p5cyxnuxmeuwuvkwfem96lqzszd02n6xdcjrs20cac6yqjjwudpxqkedrcr"
        val validP2pkh = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"
        val validP2sh = "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy"

        assertTrue(RawTransactionBuilder.isValidBitcoinAddress(validBech32))
        assertTrue(RawTransactionBuilder.isValidBitcoinAddress(validTaproot))
        assertTrue(RawTransactionBuilder.isValidBitcoinAddress(validP2pkh))
        assertTrue(RawTransactionBuilder.isValidBitcoinAddress(validP2sh))

        // Invalid checksum, wrong network prefix, EVM, Solana
        assertFalse(RawTransactionBuilder.isValidBitcoinAddress("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t5"))
        assertFalse(RawTransactionBuilder.isValidBitcoinAddress("tb1qw508d6qejxtdg4y5r3zarvary0c5xw7kxpjzsx"))
        assertFalse(RawTransactionBuilder.isValidBitcoinAddress("0x71C7656EC7ab88b098defB751B7401B5f6d8976F"))
        assertFalse(RawTransactionBuilder.isValidBitcoinAddress("11111111111111111111111111111111"))

        val utxos = listOf(
            BitcoinUtxo(
                txid = "aa".repeat(32),
                vout = 0,
                valueSats = 250_000L, // 0.0025 BTC
                confirmed = true
            )
        )
        val unsignedHex = RawTransactionBuilder.buildBitcoinUnsignedTxHex(
            fromAddress = validBech32,
            toAddress = validTaproot,
            amountSats = 100_000L,
            utxos = utxos,
            feeRateSatPerVb = 10L
        )
        assertTrue(unsignedHex.startsWith("02000000")) // version 2 little-endian
        assertTrue(unsignedHex.length > 100)
    }

    @Test
    fun `BitcoinModule parses Mainnet address balance UTXOs and incoming or outgoing history`() {
        val owner = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"
        val other = "bc1p5cyxnuxmeuwuvkwfem96lqzszd02n6xdcjrs20cac6yqjjwudpxqkedrcr"

        val summaryJson = mapAdapter.toJson(
            mapOf(
                "address" to owner,
                "chain_stats" to mapOf(
                    "funded_txo_sum" to 150_000_000L,
                    "spent_txo_sum" to 25_000_000L
                ),
                "mempool_stats" to mapOf(
                    "funded_txo_sum" to 5_000_000L,
                    "spent_txo_sum" to 0L
                )
            )
        )
        val snap = BitcoinModule.parseAddressSummary(owner, summaryJson)
        assertEquals(125_000_000L, snap.confirmedSats)
        assertEquals(5_000_000L, snap.unconfirmedSats)
        assertEquals(130_000_000L, snap.totalSats)
        assertEquals(1.3, snap.btcBalance, 1e-8)
        assertEquals("1.30", snap.formattedBalance)

        val txsJson = listAdapter.toJson(
            listOf(
                mapOf(
                    "txid" to "11".repeat(32),
                    "status" to mapOf("confirmed" to true, "block_time" to 1765000000L),
                    "vin" to listOf(mapOf("prevout" to mapOf("scriptpubkey_address" to other, "value" to 50_000_000L))),
                    "vout" to listOf(mapOf("scriptpubkey_address" to owner, "value" to 49_990_000L))
                ),
                mapOf(
                    "txid" to "22".repeat(32),
                    "status" to mapOf("confirmed" to false),
                    "vin" to listOf(mapOf("prevout" to mapOf("scriptpubkey_address" to owner, "value" to 49_990_000L))),
                    "vout" to listOf(
                        mapOf("scriptpubkey_address" to other, "value" to 10_000_000L),
                        mapOf("scriptpubkey_address" to owner, "value" to 39_980_000L)
                    )
                )
            )
        )
        val parsedTxs = BitcoinModule.parseTransactions(owner, txsJson)
        assertEquals(2, parsedTxs.size)
        assertEquals("IN", parsedTxs[0].direction)
        assertEquals("BTC", parsedTxs[0].assetSymbol)
        assertEquals("Confirmed", parsedTxs[0].status)
        assertEquals("OUT", parsedTxs[1].direction)
        assertEquals("Pending", parsedTxs[1].status)
        assertTrue(parsedTxs[1].summary.contains("Sent"))
    }

    @Test
    fun `fetchSolanaPortfolio fetches SOL and SPL balances for JAP USDC and USDT with dynamic decimals`() = runTest {
        val solAddr = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
        val transport = JsonRpcTransport { _, reqBody ->
            val req = mapAdapter.fromJson(reqBody)!!
            val method = req["method"].toString()
            val params = req["params"] as List<*>
            val result: Any = when (method) {
                "getBalance" -> mapOf("value" to 2_500_000_000L) // 2.5 SOL
                "getTokenAccountsByOwner" -> {
                    val filter = params[1] as Map<*, *>
                    val mint = filter["mint"].toString()
                    val (amountStr, dec, uiStr) = when (mint) {
                        WalletAssetRegistry.SOLANA_JAP_MINT -> Triple("350000000000", 9, "350.0")
                        WalletAssetRegistry.SOLANA_USDC_MINT -> Triple("45500000", 6, "45.5")
                        WalletAssetRegistry.SOLANA_USDT_MINT -> Triple("12250000", 6, "12.25")
                        else -> Triple("0", 6, "0")
                    }
                    mapOf(
                        "value" to listOf(
                            mapOf(
                                "account" to mapOf(
                                    "data" to mapOf(
                                        "parsed" to mapOf(
                                            "info" to mapOf(
                                                "tokenAmount" to mapOf(
                                                    "amount" to amountStr,
                                                    "decimals" to dec,
                                                    "uiAmountString" to uiStr
                                                )
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                }
                "getAccountInfo" -> mapOf(
                    "value" to mapOf(
                        "owner" to WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
                        "data" to mapOf(
                            "parsed" to mapOf(
                                "type" to "mint",
                                "info" to mapOf(
                                    "decimals" to 9,
                                    "isInitialized" to true,
                                    "supply" to "100000000000000"
                                )
                            )
                        )
                    )
                )
                else -> emptyMap<String, Any>()
            }
            mapAdapter.toJson(mapOf("jsonrpc" to "2.0", "id" to 1, "result" to result))
        }

        val snap = BlockchainRpcClient.fetchSolanaPortfolio(solAddr, transport)
        assertNull(snap.error)
        assertTrue(snap.japMintVerified)
        assertEquals(2.5, snap.nativeBalance, 1e-6)
        assertEquals(350.0, snap.japBalance, 1e-6)
        assertEquals(9, snap.japDecimals)
        assertEquals("350.00", snap.japFormattedBalance)
        assertEquals(45.5, snap.usdcBalance, 1e-6)
        assertEquals(12.25, snap.usdtBalance, 1e-6)
    }

    @Test
    fun `fetchLiveAssetUsdPrices parses live market quotes and WalletUiState sums assetStates cleanly`() = runTest {
        val httpGet = HttpGetTransport { url ->
            if (url.contains("coingecko.com")) {
                mapAdapter.toJson(
                    mapOf(
                        "bitcoin" to mapOf("usd" to 95000.0),
                        "ethereum" to mapOf("usd" to 3200.0),
                        "solana" to mapOf("usd" to 180.0),
                        "polygon-ecosystem-token" to mapOf("usd" to 0.55),
                        "tether" to mapOf("usd" to 1.0),
                        "usd-coin" to mapOf("usd" to 1.0)
                    )
                )
            } else {
                mapAdapter.toJson(
                    mapOf(
                        "pairs" to listOf(
                            mapOf("chainId" to "ethereum", "priceUsd" to "0.40", "liquidity" to mapOf("usd" to 80000.0))
                        )
                    )
                )
            }
        }

        val prices = BlockchainRpcClient.fetchLiveAssetUsdPrices(httpGet)
        assertEquals(95000.0, prices["BTC"] ?: 0.0, 1e-6)
        assertEquals(3200.0, prices["ETH"] ?: 0.0, 1e-6)
        assertEquals(180.0, prices["SOL"] ?: 0.0, 1e-6)
        assertEquals(0.55, prices["POL"] ?: 0.0, 1e-6)
        assertEquals(1.0, prices["USDT"] ?: 0.0, 1e-6)
        assertEquals(1.0, prices["USDC"] ?: 0.0, 1e-6)
        assertEquals(0.40, prices["JAP"] ?: 0.0, 1e-6)

        val state = WalletUiState(
            assetStates = mapOf(
                WalletAssetRegistry.BITCOIN_NATIVE.id to AssetBalanceState(
                    assetId = WalletAssetRegistry.BITCOIN_NATIVE.id,
                    numericBalance = 0.01,
                    formattedBalance = "0.01",
                    usdValue = 950.0,
                    status = AssetSyncStatus.LOADED
                ),
                WalletAssetRegistry.ETHEREUM_JAP.id to AssetBalanceState(
                    assetId = WalletAssetRegistry.ETHEREUM_JAP.id,
                    rawBalance = BigInteger("100000000000000000000"),
                    numericBalance = 100.0,
                    formattedBalance = "100.00",
                    usdValue = 40.0,
                    status = AssetSyncStatus.LOADED
                ),
                WalletAssetRegistry.POLYGON_JAP.id to AssetBalanceState(
                    assetId = WalletAssetRegistry.POLYGON_JAP.id,
                    status = AssetSyncStatus.DISABLED
                )
            )
        )
        assertEquals(990.0, state.totalUsdBalance, 1e-6)
        assertNotNull(state.assetState(WalletAssetRegistry.POLYGON_JAP.id))
    }
}

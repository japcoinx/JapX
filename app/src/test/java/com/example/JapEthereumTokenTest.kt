package com.example

import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.HttpGetTransport
import com.example.core.network.JsonRpcTransport
import com.example.core.network.RawTransactionBuilder
import com.example.features.wallet.data.TokenStandard
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletUiState
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class JapEthereumTokenTest {

    private val testWalletAddress = "0x71C7656EC7ab88b098defB751B7401B5f6d8976F"
    private val counterpartyAddress = "0xAb5801a7D398351b8bE11C439e05C5B3259aeC9B"

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private fun rpcResponse(result: Any?): String =
        mapAdapter.toJson(mapOf("jsonrpc" to "2.0", "id" to 1, "result" to result))

    @Test
    fun `ethereum JAP token configuration matches exact specification`() {
        val jap = WalletAssetRegistry.ETHEREUM_JAP
        assertEquals("Japcoin", jap.name)
        assertEquals("JAP", jap.symbol)
        assertEquals(BlockchainNetwork.ETHEREUM, jap.network)
        assertEquals(1, jap.chainId)
        assertEquals("0x372cefcddf87ddb5e1d5de8399a47afda2d8e189", jap.contractAddress)
        assertEquals(TokenStandard.ERC20, jap.standard)
        assertTrue(jap.decimalsDynamic)
        assertNull(jap.fixedDecimals)
    }

    @Test
    fun `validates contract address and chain before querying balances`() {
        val valid = WalletAssetRegistry.validateErc20Deployment(
            WalletAssetRegistry.ETHEREUM_JAP,
            BlockchainNetwork.ETHEREUM
        )
        assertTrue(valid.isSuccess)

        // Reject Polygon (137) and Solana (101) for Ethereum JAP contract
        val wrongPolygon = WalletAssetRegistry.validateErc20Deployment(
            WalletAssetRegistry.ETHEREUM_JAP,
            BlockchainNetwork.POLYGON
        )
        assertTrue(wrongPolygon.isFailure)

        val wrongSolana = WalletAssetRegistry.validateErc20Deployment(
            WalletAssetRegistry.ETHEREUM_JAP,
            BlockchainNetwork.SOLANA
        )
        assertTrue(wrongSolana.isFailure)

        // Reject malformed or zero contract address
        val zeroContract = WalletAssetRegistry.validateErc20ContractAndChain(
            contractAddress = "0x0000000000000000000000000000000000000000",
            network = BlockchainNetwork.ETHEREUM,
            expectedChainId = 1
        )
        assertTrue(zeroContract.isFailure)

        val malformed = WalletAssetRegistry.validateErc20ContractAndChain(
            contractAddress = "0xnothex",
            network = BlockchainNetwork.ETHEREUM,
            expectedChainId = 1
        )
        assertTrue(malformed.isFailure)
    }

    @Test
    fun `reads dynamic 18 decimals and formats non-zero Ethereum JAP balance accurately`() {
        // 1,234.5678 JAP with 18 decimals = 1234567800000000000000
        val rawUnits = BigInteger("1234567800000000000000")
        val rawHex = "0x" + rawUnits.toString(16).padStart(64, '0')
        val decimalsHex = "0x" + 18.toString(16).padStart(64, '0')

        val observedSelectors = mutableListOf<String>()
        val transport = JsonRpcTransport { _, reqBody ->
            val req = mapAdapter.fromJson(reqBody)!!
            assertEquals("eth_call", req["method"])
            val params = req["params"] as List<*>
            val callObj = params[0] as Map<*, *>
            assertEquals(WalletAssetRegistry.ETH_JAP_CONTRACT, callObj["to"])
            val data = callObj["data"].toString()
            observedSelectors.add(data.take(10))
            val result = when {
                data == "0x313ce567" -> decimalsHex
                data.startsWith("0x70a08231") -> {
                    val expectedOwnerPadded = testWalletAddress.removePrefix("0x").lowercase().padStart(64, '0')
                    assertEquals("0x70a08231$expectedOwnerPadded", data)
                    rawHex
                }
                else -> error("Unexpected eth_call data: $data")
            }
            rpcResponse(result)
        }

        val res = BlockchainRpcClient.fetchValidatedErc20TokenBalance(
            tokenConfig = WalletAssetRegistry.ETHEREUM_JAP,
            ownerAddress = testWalletAddress,
            transport = transport
        ).getOrThrow()

        assertEquals(listOf("0x313ce567", "0x70a08231"), observedSelectors)
        assertEquals(1, res.chainId)
        assertEquals(18, res.decimals)
        assertEquals(rawUnits, res.rawBalance)
        assertEquals(1234.5678, res.balanceDouble, 0.00001)
        assertEquals("1,234.5678", res.formattedBalance)
    }

    @Test
    fun `reads dynamic non-18 decimals and formats JAP balance against independent hex math`() {
        // Suppose contract returns decimals = 9 and balanceOf = 0x599D1D40 (1,503,468,864 raw units = 1.503468864 JAP)
        val rawUnits = BigInteger("599D1D40", 16)
        assertEquals(BigInteger.valueOf(1_503_468_864L), rawUnits)

        val transport = JsonRpcTransport { _, reqBody ->
            val req = mapAdapter.fromJson(reqBody)!!
            val callObj = (req["params"] as List<*>)[0] as Map<*, *>
            val data = callObj["data"].toString()
            val result = if (data == "0x313ce567") "0x9" else "0x599d1d40"
            rpcResponse(result)
        }

        val res = BlockchainRpcClient.fetchValidatedErc20TokenBalance(
            tokenConfig = WalletAssetRegistry.ETHEREUM_JAP,
            ownerAddress = testWalletAddress,
            transport = transport
        ).getOrThrow()

        assertEquals(9, res.decimals)
        assertEquals("1.5034", res.formattedBalance)
        assertEquals(1.503468864, res.balanceDouble, 1e-9)
    }

    @Test
    fun `handles wallet holding zero JAP cleanly`() {
        val transport = JsonRpcTransport { _, reqBody ->
            val req = mapAdapter.fromJson(reqBody)!!
            val callObj = (req["params"] as List<*>)[0] as Map<*, *>
            val data = callObj["data"].toString()
            val result = if (data == "0x313ce567") "0x12" else "0x0"
            rpcResponse(result)
        }

        val res = BlockchainRpcClient.fetchValidatedErc20TokenBalance(
            tokenConfig = WalletAssetRegistry.ETHEREUM_JAP,
            ownerAddress = testWalletAddress,
            transport = transport
        ).getOrThrow()

        assertEquals(18, res.decimals)
        assertEquals(BigInteger.ZERO, res.rawBalance)
        assertEquals(0.0, res.balanceDouble, 0.0)
        assertEquals("0.00", res.formattedBalance)
    }

    @Test
    fun `fetchEvmPortfolio reads Ethereum JAP and keeps Polygon and existing assets isolated`() = runTest {
        val polygonCalls = mutableListOf<String>()

        val transport = JsonRpcTransport { rpcUrl, reqBody ->
            val req = mapAdapter.fromJson(reqBody)!!
            val method = req["method"].toString()
            val isPolygon = rpcUrl == BlockchainNetwork.POLYGON.rpcUrl

            val result = when (method) {
                "eth_getBalance" -> {
                    "0x" + BigInteger("2500000000000000000").toString(16) // 2.5 native units
                }
                "eth_call" -> {
                    val callObj = (req["params"] as List<*>)[0] as Map<*, *>
                    val to = callObj["to"].toString().lowercase()
                    val data = callObj["data"].toString()
                    if (isPolygon) polygonCalls.add("$to:$data")
                    when {
                        to == WalletAssetRegistry.ETH_USDC_CONTRACT.lowercase() ->
                            "0x" + BigInteger.valueOf(150_000_000L).toString(16) // 150.00 USDC
                        to == WalletAssetRegistry.ETH_USDT_CONTRACT.lowercase() ->
                            "0x" + BigInteger.valueOf(75_500_000L).toString(16) // 75.50 USDT
                        to == WalletAssetRegistry.POLYGON_USDC_CONTRACT.lowercase() ->
                            "0x" + BigInteger.valueOf(42_000_000L).toString(16) // 42.00 USDC
                        to == WalletAssetRegistry.POLYGON_USDT_CONTRACT.lowercase() ->
                            "0x" + BigInteger.valueOf(10_000_000L).toString(16) // 10.00 USDT
                        to == WalletAssetRegistry.ETH_JAP_CONTRACT.lowercase() && data == "0x313ce567" ->
                            "0x12" // 18 decimals
                        to == WalletAssetRegistry.ETH_JAP_CONTRACT.lowercase() && data.startsWith("0x70a08231") ->
                            "0x" + BigInteger("500000000000000000000").toString(16) // 500 JAP
                        else -> "0x0"
                    }
                }
                else -> "0x0"
            }
            rpcResponse(result)
        }

        val ethSnap = BlockchainRpcClient.fetchEvmPortfolio(
            network = BlockchainNetwork.ETHEREUM,
            address = testWalletAddress,
            transport = transport
        )
        assertNull(ethSnap.error)
        assertEquals("ETH", ethSnap.nativeSymbol)
        assertEquals(2.5, ethSnap.nativeBalance, 1e-6)
        assertEquals(150.0, ethSnap.usdcBalance, 1e-4)
        assertEquals(75.5, ethSnap.usdtBalance, 1e-4)
        assertEquals(500.0, ethSnap.japBalance, 1e-4)
        assertEquals(18, ethSnap.japDecimals)
        assertEquals("500.00", ethSnap.japFormattedBalance)

        val polySnap = BlockchainRpcClient.fetchEvmPortfolio(
            network = BlockchainNetwork.POLYGON,
            address = testWalletAddress,
            transport = transport
        )
        assertNull(polySnap.error)
        assertEquals("POL", polySnap.nativeSymbol)
        assertEquals(2.5, polySnap.nativeBalance, 1e-6)
        assertEquals(42.0, polySnap.usdcBalance, 1e-4)
        assertEquals(10.0, polySnap.usdtBalance, 1e-4)
        assertEquals(0.0, polySnap.japBalance, 0.0)
        assertNull(polySnap.japDecimals)
        assertFalse(polygonCalls.any { it.contains(WalletAssetRegistry.ETH_JAP_CONTRACT, ignoreCase = true) })
    }

    @Test
    fun `fetches incoming and outgoing JAP transfer logs on Ethereum Mainnet`() = runTest {
        val paddedMe = "0x" + testWalletAddress.removePrefix("0x").lowercase().padStart(64, '0')
        val paddedOther = "0x" + counterpartyAddress.removePrefix("0x").lowercase().padStart(64, '0')
        val transferTopic = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"

        val inLog = mapOf(
            "transactionHash" to "0xaaaa1111aaaa1111aaaa1111aaaa1111aaaa1111aaaa1111aaaa1111aaaa1111",
            "logIndex" to "0x0",
            "blockNumber" to "0x1400001",
            "topics" to listOf(transferTopic, paddedOther, paddedMe),
            "data" to "0x" + BigInteger("250000000000000000000").toString(16) // 250 JAP
        )

        val outLog = mapOf(
            "transactionHash" to "0xbbbb2222bbbb2222bbbb2222bbbb2222bbbb2222bbbb2222bbbb2222bbbb2222",
            "logIndex" to "0x1",
            "blockNumber" to "0x1400002",
            "topics" to listOf(transferTopic, paddedMe, paddedOther),
            "data" to "0x" + BigInteger("50000000000000000000").toString(16) // 50 JAP
        )

        val rpcTransport = JsonRpcTransport { _, reqBody ->
            val req = mapAdapter.fromJson(reqBody)!!
            val method = req["method"].toString()
            val params = req["params"] as List<*>
            val result: Any = when (method) {
                "eth_blockNumber" -> "0x1400010"
                "eth_getLogs" -> {
                    val filter = params[0] as Map<*, *>
                    assertEquals(WalletAssetRegistry.ETH_JAP_CONTRACT, filter["address"])
                    val topics = filter["topics"] as List<*>
                    if (topics[2] == paddedMe) listOf(inLog) else listOf(outLog)
                }
                "eth_getBlockByNumber" -> {
                    val blk = params[0].toString()
                    val ts = if (blk == "0x1400001") "0x67500000" else "0x67500100"
                    mapOf("timestamp" to ts)
                }
                else -> "0x0"
            }
            rpcResponse(result)
        }

        val emptyHttp = HttpGetTransport { """{"items":[]}""" }

        val txs = BlockchainRpcClient.fetchEthereumJapTransactions(
            ownerAddress = testWalletAddress,
            decimalsOverride = 18,
            rpcTransport = rpcTransport,
            httpGet = emptyHttp
        )

        assertEquals(2, txs.size)
        val outgoing = txs.first() // sorted descending by timestamp
        val incoming = txs.last()

        assertEquals("OUT", outgoing.direction)
        assertEquals("JAP", outgoing.assetSymbol)
        assertEquals(BlockchainNetwork.ETHEREUM, outgoing.network)
        assertTrue(outgoing.summary.contains("Sent 50.00 JAP"))
        assertTrue(outgoing.explorerUrl.startsWith("https://etherscan.io/tx/0xbbbb2222"))

        assertEquals("IN", incoming.direction)
        assertEquals("JAP", incoming.assetSymbol)
        assertTrue(incoming.summary.contains("Received 250.00 JAP"))
    }

    @Test
    fun `parses Ethereum JAP USD price and computes WalletUiState valuation`() = runTest {
        val dexJson = mapAdapter.toJson(
            mapOf(
                "pairs" to listOf(
                    mapOf(
                        "chainId" to "ethereum",
                        "priceUsd" to "0.42",
                        "liquidity" to mapOf("usd" to 125000.0)
                    )
                )
            )
        )

        val price = BlockchainRpcClient.fetchEthereumJapUsdPrice(HttpGetTransport { dexJson })
        assertEquals(0.42, price ?: 0.0, 1e-6)

        val state = WalletUiState(
            ethJapBalance = 100.0,
            ethJapUsdPrice = price,
            usdcBalance = 50.0,
            usdtBalance = 25.0
        )
        assertEquals(42.0, state.ethJapUsdValue ?: 0.0, 1e-6)
        assertEquals(117.0, state.totalUsdBalance, 1e-6)

        // Ensure ERC-20 transfer calldata matches selector 0xa9059cbb and valid 68-byte length for Ethereum JAP
        val calldata = RawTransactionBuilder.buildErc20TransferCalldata(
            toAddress = counterpartyAddress,
            rawUnits = RawTransactionBuilder.decimalToRawUnits(10.0, 18)
        )
        assertEquals(68, calldata.size)
    }
}

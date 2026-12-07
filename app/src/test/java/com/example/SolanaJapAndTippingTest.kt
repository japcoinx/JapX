package com.example

import com.example.core.data.CreatorWalletAddresses
import com.example.core.network.BlockchainNetwork
import com.example.core.network.BlockchainRpcClient
import com.example.core.network.JsonRpcTransport
import com.example.core.network.RawTransactionBuilder
import com.example.core.network.RecordTipRequest
import com.example.core.network.SolanaMintInfo
import com.example.core.network.SolanaTransferPlan
import com.example.core.network.TipTransactionDto
import com.example.features.wallet.data.AssetBalanceState
import com.example.features.wallet.data.AssetSyncStatus
import com.example.features.wallet.data.ConfirmedTransferResult
import com.example.features.wallet.data.TokenStandard
import com.example.features.wallet.data.WalletAssetRegistry
import com.example.features.wallet.data.WalletTokenConfig
import com.example.features.wallet.data.WalletUiState
import com.example.services.tipping.LiveTipService
import com.example.services.tipping.PostTipService
import com.example.services.tipping.TippingGateway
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

class SolanaJapAndTippingTest {

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val viewerSolana = "9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin"
    private val creatorSolana = "2xNweLHLqrbx44v7d1x8z9o3qX6v2c7a4B5k9d2E7mP4"
    private val viewerEth = "0x71C7656EC7ab88b098defB751B7401B5f6d8976F"
    private val creatorEth = "0xAb5801a7D398351b8bE11C439e05C5B3259aeC9B"
    private val fakeSig = "5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147dw2N9d5eykt4UsFv8P8NJdTREpY1vzqKqZKvdpKuc147"

    private fun rpcResponse(result: Any?): String =
        mapAdapter.toJson(mapOf("jsonrpc" to "2.0", "id" to 1, "result" to result))

    @Test
    fun `solana JAP registry entry uses full verified mint and stays isolated from Ethereum JAP`() {
        val solJap = WalletAssetRegistry.SOLANA_JAP
        val ethJap = WalletAssetRegistry.ETHEREUM_JAP
        val polyJap = WalletAssetRegistry.POLYGON_JAP

        assertEquals("DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz", solJap.contractAddress)
        assertEquals(BlockchainNetwork.SOLANA, solJap.network)
        assertEquals(101, solJap.chainId)
        assertEquals("JAP", solJap.symbol)
        assertEquals("Japcoin", solJap.name)
        assertTrue(solJap.decimalsDynamic)
        assertFalse(solJap.contractAddress!!.contains("..."))

        assertNotEquals(ethJap.id, solJap.id)
        assertEquals("0x372cefcddf87ddb5e1d5de8399a47afda2d8e189", ethJap.contractAddress)
        assertEquals(BlockchainNetwork.ETHEREUM, ethJap.network)
        assertFalse(polyJap.isEnabled)
    }

    @Test
    fun `verifySolanaMint inspects SPL Token and Token-2022 and rejects blocked extensions`() {
        val splTransport = JsonRpcTransport { _, _ ->
            rpcResponse(
                mapOf(
                    "value" to mapOf(
                        "owner" to WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
                        "data" to mapOf(
                            "parsed" to mapOf(
                                "type" to "mint",
                                "info" to mapOf(
                                    "decimals" to 6,
                                    "isInitialized" to true,
                                    "supply" to "1000000000000",
                                    "mintAuthority" to null,
                                    "freezeAuthority" to null
                                )
                            )
                        )
                    )
                )
            )
        }
        val splInfo = BlockchainRpcClient.verifySolanaMint(
            WalletAssetRegistry.SOLANA_JAP_MINT,
            splTransport
        )
        assertTrue(splInfo.isVerified)
        assertFalse(splInfo.isToken2022)
        assertEquals(6, splInfo.decimals)
        assertEquals(WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID, splInfo.tokenProgramId)

        // Token-2022 with harmless metadata pointer succeeds
        val t22OkTransport = JsonRpcTransport { _, _ ->
            rpcResponse(
                mapOf(
                    "value" to mapOf(
                        "owner" to WalletAssetRegistry.SOLANA_TOKEN_2022_PROGRAM_ID,
                        "data" to mapOf(
                            "parsed" to mapOf(
                                "type" to "mint",
                                "info" to mapOf(
                                    "decimals" to 9,
                                    "isInitialized" to true,
                                    "supply" to "500000000000",
                                    "extensions" to listOf(mapOf("extension" to "metadataPointer"))
                                )
                            )
                        )
                    )
                )
            )
        }
        val t22Ok = BlockchainRpcClient.verifySolanaMint(
            WalletAssetRegistry.SOLANA_JAP_MINT,
            t22OkTransport
        )
        assertTrue(t22Ok.isVerified)
        assertTrue(t22Ok.isToken2022)
        assertEquals(9, t22Ok.decimals)

        // Token-2022 with nonTransferable fails verification
        val t22BlockedTransport = JsonRpcTransport { _, _ ->
            rpcResponse(
                mapOf(
                    "value" to mapOf(
                        "owner" to WalletAssetRegistry.SOLANA_TOKEN_2022_PROGRAM_ID,
                        "data" to mapOf(
                            "parsed" to mapOf(
                                "type" to "mint",
                                "info" to mapOf(
                                    "decimals" to 6,
                                    "isInitialized" to true,
                                    "supply" to "100",
                                    "extensions" to listOf(mapOf("extension" to "nonTransferable"))
                                )
                            )
                        )
                    )
                )
            )
        }
        val blockedRes = BlockchainRpcClient.verifySolanaMint(
            WalletAssetRegistry.SOLANA_JAP_MINT,
            t22BlockedTransport
        )
        assertFalse(blockedRes.isVerified)
        assertTrue(blockedRes.verificationError!!.contains("nonTransferable"))
    }

    @Test
    fun `Ed25519 curve check, deterministic ATA PDA derivation, and TransferChecked tx bytes work cleanly`() {
        // Canonical basepoint G or valid pubkey lies on curve; derived ATA lies strictly OFF curve
        val splAta = RawTransactionBuilder.deriveAssociatedTokenAddress(
            ownerAddress = creatorSolana,
            mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID
        )
        val t22Ata = RawTransactionBuilder.deriveAssociatedTokenAddress(
            ownerAddress = creatorSolana,
            mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_2022_PROGRAM_ID
        )
        assertNotEquals(splAta, t22Ata)
        assertFalse(RawTransactionBuilder.isEd25519OnCurve(RawTransactionBuilder.decodeBase58(splAta)!!))
        assertFalse(RawTransactionBuilder.isEd25519OnCurve(RawTransactionBuilder.decodeBase58(t22Ata)!!))

        val sourceAta = RawTransactionBuilder.deriveAssociatedTokenAddress(
            ownerAddress = viewerSolana,
            mintAddress = WalletAssetRegistry.SOLANA_JAP_MINT,
            tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID
        )

        val hexWithAta = RawTransactionBuilder.buildSolanaSplTransferCheckedUnsignedHex(
            fromOwnerBase58 = viewerSolana,
            sourceTokenAccountBase58 = sourceAta,
            toOwnerBase58 = creatorSolana,
            destTokenAccountBase58 = splAta,
            mintAddressBase58 = WalletAssetRegistry.SOLANA_JAP_MINT,
            tokenProgramIdBase58 = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
            rawAmount = BigInteger("12345000"),
            decimals = 6,
            recentBlockhashBase58 = "11111111111111111111111111111111",
            createRecipientAtaIfMissing = true
        )
        // Unsigned Solana tx starts with compact-u16 0x01 followed by 64 zero signature bytes
        assertTrue(hexWithAta.startsWith("01" + "00".repeat(64)))

        val hexWithoutAta = RawTransactionBuilder.buildSolanaSplTransferCheckedUnsignedHex(
            fromOwnerBase58 = viewerSolana,
            sourceTokenAccountBase58 = sourceAta,
            toOwnerBase58 = creatorSolana,
            destTokenAccountBase58 = splAta,
            mintAddressBase58 = WalletAssetRegistry.SOLANA_JAP_MINT,
            tokenProgramIdBase58 = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
            rawAmount = BigInteger("12345000"),
            decimals = 6,
            recentBlockhashBase58 = "11111111111111111111111111111111",
            createRecipientAtaIfMissing = false
        )
        assertTrue(hexWithAta.length > hexWithoutAta.length)
    }

    @Test
    fun `exact BigDecimal parser rejects overflow or extra decimals with zero float rounding`() {
        assertEquals(
            BigInteger("15250000"),
            WalletAssetRegistry.parseExactDecimalToRawUnits("15.25", 6)
        )
        assertEquals(
            BigInteger("1000000000000000001"),
            WalletAssetRegistry.parseExactDecimalToRawUnits("1.000000000000000001", 18)
        )
        assertNull(WalletAssetRegistry.parseExactDecimalToRawUnits("1.1234567", 6))
        assertNull(WalletAssetRegistry.parseExactDecimalToRawUnits("0", 6))
        assertNull(WalletAssetRegistry.parseExactDecimalToRawUnits("-5", 6))
        assertNull(WalletAssetRegistry.parseExactDecimalToRawUnits("abc", 6))
    }

    @Test
    fun `LiveTipService strictly enforces Solana JAP only and confirms before recording`() = runTest {
        val gateway = FakeTippingGateway(
            walletState = authenticatedWalletState(
                solJapRaw = BigInteger("50000000"), // 50.000000 JAP
                solJapVerified = true,
                ethJapRaw = BigInteger("999000000000000000000")
            ),
            creatorWallets = CreatorWalletAddresses(solanaAddress = creatorSolana, ethereumAddress = creatorEth),
            solLamports = 10_000_000L
        )
        val liveService = LiveTipService(gateway)

        // Reject ETH JAP, Polygon JAP, native SOL, USDC, BTC, and wrong mint
        for (forbidden in listOf(
            WalletAssetRegistry.ETHEREUM_JAP,
            WalletAssetRegistry.POLYGON_JAP,
            WalletAssetRegistry.SOLANA_NATIVE,
            WalletAssetRegistry.SOLANA_USDC,
            WalletAssetRegistry.BITCOIN_NATIVE
        )) {
            val res = liveService.sendLiveTip(
                liveId = "live_1",
                creatorUserId = "creator_1",
                creatorSolanaAddress = creatorSolana,
                amountInput = "5",
                selectedAsset = forbidden
            )
            assertTrue("Expected failure for ${forbidden.id}", res.isFailure)
        }

        val wrongMintRes = liveService.sendLiveTip(
            liveId = "live_1",
            creatorUserId = "creator_1",
            creatorSolanaAddress = creatorSolana,
            amountInput = "5",
            selectedAsset = WalletAssetRegistry.SOLANA_JAP,
            requestedMintAddress = WalletAssetRegistry.SOLANA_USDC.contractAddress
        )
        assertTrue(wrongMintRes.isFailure)

        // Valid Solana JAP tip succeeds
        val ok = liveService.sendLiveTip(
            liveId = "live_1",
            creatorUserId = "creator_1",
            creatorSolanaAddress = creatorSolana,
            amountInput = "12.5"
        ).getOrThrow()

        assertEquals(WalletAssetRegistry.SOLANA_JAP.id, ok.assetId)
        assertEquals(BigInteger("12500000"), ok.rawAmount)
        assertEquals(1, gateway.recordedLiveTips.size)
        assertEquals("live:live_1:$fakeSig", gateway.recordedLiveTips.first().second.idempotencyKey)
    }

    @Test
    fun `LiveTipService fails when SOL is insufficient for ATA rent and fee`() = runTest {
        val gateway = FakeTippingGateway(
            walletState = authenticatedWalletState(solJapRaw = BigInteger("50000000"), solJapVerified = true),
            creatorWallets = CreatorWalletAddresses(solanaAddress = creatorSolana),
            solLamports = 500_000L, // < 0.00204428 SOL needed when ATA creation is required
            needsAtaCreation = true
        )
        val liveService = LiveTipService(gateway)
        val res = liveService.prepareLiveTip(
            liveId = "live_2",
            creatorUserId = "creator_1",
            creatorSolanaAddress = creatorSolana,
            amountInput = "10"
        )
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()!!.message!!.contains("Insufficient SOL"))
    }

    @Test
    fun `PostTipService lists only enabled non-zero balances and checks creator wallet compatibility`() = runTest {
        val gateway = FakeTippingGateway(
            walletState = authenticatedWalletState(
                solJapRaw = BigInteger("20000000"),
                solJapVerified = true,
                ethJapRaw = BigInteger("5000000000000000000"),
                solUsdcRaw = BigInteger.ZERO // zero balance must NOT appear!
            ),
            creatorWallets = CreatorWalletAddresses(
                solanaAddress = creatorSolana,
                ethereumAddress = null // creator lacks ETH wallet!
            ),
            solLamports = 10_000_000L
        )
        val postService = PostTipService(gateway)

        val eligible = postService.loadEligibleAssetsForPost("creator_2").getOrThrow()
        val ids = eligible.map { it.asset.id }.toSet()

        assertTrue(ids.contains(WalletAssetRegistry.SOLANA_JAP.id))
        assertTrue(ids.contains(WalletAssetRegistry.ETHEREUM_JAP.id))
        assertFalse(ids.contains(WalletAssetRegistry.POLYGON_JAP.id)) // disabled
        assertFalse(ids.contains(WalletAssetRegistry.SOLANA_USDC.id)) // zero balance

        val solJapEntry = eligible.first { it.asset.id == WalletAssetRegistry.SOLANA_JAP.id }
        val ethJapEntry = eligible.first { it.asset.id == WalletAssetRegistry.ETHEREUM_JAP.id }
        assertTrue(solJapEntry.isCreatorCompatible)
        assertFalse(ethJapEntry.isCreatorCompatible) // creator has no ETH wallet -> cannot silently convert!

        val incompatibleSend = postService.sendPostTip(
            postId = "post_7",
            creatorUserId = "creator_2",
            asset = WalletAssetRegistry.ETHEREUM_JAP,
            amountInput = "1"
        )
        assertTrue(incompatibleSend.isFailure)

        val validSend = postService.sendPostTip(
            postId = "post_7",
            creatorUserId = "creator_2",
            asset = WalletAssetRegistry.SOLANA_JAP,
            amountInput = "3.25"
        ).getOrThrow()
        assertEquals(BigInteger("3250000"), validSend.rawAmount)
        assertEquals(1, gateway.recordedPostTips.size)
        assertEquals("post:post_7:$fakeSig", gateway.recordedPostTips.first().second.idempotencyKey)
    }

    private fun authenticatedWalletState(
        solJapRaw: BigInteger = BigInteger.ZERO,
        solJapVerified: Boolean = true,
        ethJapRaw: BigInteger = BigInteger.ZERO,
        solUsdcRaw: BigInteger = BigInteger.ZERO
    ): WalletUiState {
        val states = mapOf(
            WalletAssetRegistry.SOLANA_JAP.id to AssetBalanceState(
                assetId = WalletAssetRegistry.SOLANA_JAP.id,
                rawBalance = solJapRaw,
                decimals = 6,
                formattedBalance = WalletAssetRegistry.formatTokenBalance(solJapRaw, 6),
                status = AssetSyncStatus.LOADED,
                tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
                isMintVerified = solJapVerified
            ),
            WalletAssetRegistry.ETHEREUM_JAP.id to AssetBalanceState(
                assetId = WalletAssetRegistry.ETHEREUM_JAP.id,
                rawBalance = ethJapRaw,
                decimals = 18,
                formattedBalance = WalletAssetRegistry.formatTokenBalance(ethJapRaw, 18),
                status = AssetSyncStatus.LOADED
            ),
            WalletAssetRegistry.SOLANA_USDC.id to AssetBalanceState(
                assetId = WalletAssetRegistry.SOLANA_USDC.id,
                rawBalance = solUsdcRaw,
                decimals = 6,
                formattedBalance = WalletAssetRegistry.formatTokenBalance(solUsdcRaw, 6),
                status = AssetSyncStatus.LOADED
            )
        )
        return WalletUiState(
            isAuthenticated = true,
            solanaAddress = viewerSolana,
            ethereumAddress = viewerEth,
            assetStates = states
        )
    }

    private inner class FakeTippingGateway(
        private var walletState: WalletUiState,
        private val creatorWallets: CreatorWalletAddresses,
        private val solLamports: Long,
        private val needsAtaCreation: Boolean = false
    ) : TippingGateway {
        val recordedLiveTips = mutableListOf<Pair<String, RecordTipRequest>>()
        val recordedPostTips = mutableListOf<Pair<String, RecordTipRequest>>()

        override fun currentWalletState(): WalletUiState = walletState

        override suspend fun refreshBalances() = Unit

        override suspend fun fetchFreshSpendableBalance(asset: WalletTokenConfig): Result<AssetBalanceState> {
            val found = walletState.assetState(asset.id)
                ?: return Result.failure(IllegalStateException("Missing ${asset.id}"))
            return Result.success(found)
        }

        override suspend fun verifySolanaMint(mintAddress: String): SolanaMintInfo {
            val verified = walletState.assetState(WalletAssetRegistry.SOLANA_JAP.id)?.isMintVerified == true
            return SolanaMintInfo(
                mintAddress = mintAddress,
                tokenProgramId = WalletAssetRegistry.SOLANA_TOKEN_PROGRAM_ID,
                isToken2022 = false,
                decimals = 6,
                supplyRaw = BigInteger("100000000000"),
                isInitialized = verified,
                mintAuthority = null,
                freezeAuthority = null,
                isVerified = verified,
                verificationError = if (verified) null else "Mint failed verification"
            )
        }

        override suspend fun prepareSolanaTokenTransferPlan(
            senderOwner: String,
            recipientOwner: String,
            mintAddress: String,
            rawAmount: BigInteger?
        ): SolanaTransferPlan {
            val rent = if (needsAtaCreation) 2_039_280L else 0L
            return SolanaTransferPlan(
                mintInfo = verifySolanaMint(mintAddress),
                senderOwner = senderOwner,
                sourceTokenAccount = RawTransactionBuilder.deriveAssociatedTokenAddress(senderOwner, mintAddress),
                senderTokenRawBalance = walletState.assetState(WalletAssetRegistry.SOLANA_JAP.id)?.rawBalance ?: BigInteger.ZERO,
                senderSolLamports = solLamports,
                recipientOwner = recipientOwner,
                recipientAta = RawTransactionBuilder.deriveAssociatedTokenAddress(recipientOwner, mintAddress),
                needsAtaCreation = needsAtaCreation,
                estimatedNetworkFeeLamports = 5_000L,
                ataCreationRentLamports = rent
            )
        }

        override suspend fun resolveCreatorWallets(
            creatorUserIdOrHandle: String,
            fallbackSolanaAddress: String?
        ): CreatorWalletAddresses = creatorWallets

        override suspend fun sendAssetTransferExact(
            asset: WalletTokenConfig,
            toAddress: String,
            rawAmount: BigInteger
        ): Result<ConfirmedTransferResult> = Result.success(
            ConfirmedTransferResult(
                signatureOrHash = fakeSig,
                network = asset.network,
                assetId = asset.id,
                symbol = asset.symbol,
                rawAmount = rawAmount,
                decimals = walletState.assetState(asset.id)?.decimals ?: 6,
                mintOrContractAddress = asset.contractAddress,
                confirmationStatus = "confirmed"
            )
        )

        override suspend fun recordLivestreamTip(liveId: String, request: RecordTipRequest): Result<TipTransactionDto> {
            recordedLiveTips += liveId to request
            return Result.success(
                TipTransactionDto(
                    id = "tip_live_1",
                    contentType = "LIVESTREAM",
                    contentId = liveId,
                    assetSymbol = request.assetSymbol,
                    network = request.network,
                    transactionSignature = request.transactionSignature,
                    status = "CONFIRMED"
                )
            )
        }

        override suspend fun recordPostTip(postId: String, request: RecordTipRequest): Result<TipTransactionDto> {
            recordedPostTips += postId to request
            return Result.success(
                TipTransactionDto(
                    id = "tip_post_1",
                    contentType = "POST",
                    contentId = postId,
                    assetSymbol = request.assetSymbol,
                    network = request.network,
                    transactionSignature = request.transactionSignature,
                    status = "CONFIRMED"
                )
            )
        }
    }
}

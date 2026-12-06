package com.example

import com.example.core.network.BlockchainNetwork
import com.example.core.network.RawTransactionBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class TurnkeyWalletLogicTest {

    @Test
    fun `validates Solana and EVM addresses accurately`() {
        val validSolana = "DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz"
        val invalidSolana = "0x71C7656EC7ab88b098defB751B7401B5f6d8976F"
        assertTrue(RawTransactionBuilder.isValidSolanaAddress(validSolana))
        assertFalse(RawTransactionBuilder.isValidSolanaAddress(invalidSolana))

        val validEvm = "0x71C7656EC7ab88b098defB751B7401B5f6d8976F"
        assertTrue(RawTransactionBuilder.isValidEvmAddress(validEvm))
        assertFalse(RawTransactionBuilder.isValidEvmAddress(validSolana))
    }

    @Test
    fun `base58 encode and decode roundtrips cleanly`() {
        val sample = ByteArray(32) { i -> (i * 7 + 3).toByte() }
        val encoded = RawTransactionBuilder.encodeBase58(sample)
        val decoded = RawTransactionBuilder.decodeBase58(encoded)
        assertTrue(sample.contentEquals(decoded))
    }

    @Test
    fun `builds valid EIP-1559 unsigned transaction hex`() {
        val calldata = RawTransactionBuilder.buildErc20TransferCalldata(
            toAddress = "0x71C7656EC7ab88b098defB751B7401B5f6d8976F",
            rawUnits = RawTransactionBuilder.decimalToRawUnits(12.5, 6)
        )
        assertEquals(68, calldata.size)

        val unsignedHex = RawTransactionBuilder.buildEvmEip1559TransferUnsignedHex(
            chainId = 137L,
            nonce = BigInteger.valueOf(3L),
            maxPriorityFeePerGas = BigInteger.valueOf(2_000_000_000L),
            maxFeePerGas = BigInteger.valueOf(50_000_000_000L),
            gasLimit = BigInteger.valueOf(65_000L),
            toAddress = "0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359",
            valueWei = BigInteger.ZERO,
            data = calldata
        )
        assertTrue(unsignedHex.startsWith("02"))
        assertTrue(unsignedHex.length > 100)
    }

    @Test
    fun `builds valid unsigned Solana transfer hex with blank signature slot`() {
        val addr = "DRioahjnWPTukdnxzrEqSZGSSrAgi3Vgr7C1rc4TSjTz"
        val blockhash = "11111111111111111111111111111111"
        val hex = RawTransactionBuilder.buildSolanaNativeTransferUnsignedHex(
            fromAddress = addr,
            toAddress = addr,
            lamports = 1_000_000L,
            recentBlockhashBase58 = blockhash
        )
        // Compact sig count 0x01 + 64 zero bytes = first 130 hex chars
        assertTrue(hex.startsWith("01" + "00".repeat(64)))
    }

    @Test
    fun `explorer URLs match chain`() {
        assertEquals("https://solscan.io/tx/abc", BlockchainNetwork.SOLANA.explorerUrl("abc"))
        assertEquals("https://polygonscan.com/tx/0x1", BlockchainNetwork.POLYGON.explorerUrl("0x1"))
        assertEquals("https://etherscan.io/tx/0x2", BlockchainNetwork.ETHEREUM.explorerUrl("0x2"))
    }

    @Test
    fun `turnkey auth config resolves exact credentials and heals stale secrets`() {
        val resolved = com.example.features.wallet.data.TurnkeyAuthConfigResolver.resolve()
        assertEquals("01a24191-c80b-7ba5-b04c-f7ed52f00098", resolved.authProxyConfigId)
        assertEquals("6dd9f69d-a22e-47cc-b521-a80456520b08", resolved.organizationId)
        assertEquals("aistudio.japx.app", resolved.rpId)
        assertTrue(resolved.isReady)

        // Simulate stale/misconfigured Secrets (orgId pasted into proxyConfigId, hex key in rpId)
        val healed = com.example.features.wallet.data.TurnkeyAuthConfigResolver.resolve(
            configuredAuthProxyConfigId = "6dd9f69d-a22e-47cc-b521-a80456520b08",
            configuredOrganizationId = "6dd9f69d-a22e-47cc-b521-a80456520b08",
            configuredRpId = "03a4e2f95b12fc0efa4799b1681f4cfbcd29f2c991cf51965de40afc59a2104158"
        )
        assertEquals("01a24191-c80b-7ba5-b04c-f7ed52f00098", healed.authProxyConfigId)
        assertEquals("6dd9f69d-a22e-47cc-b521-a80456520b08", healed.organizationId)
        assertEquals("aistudio.japx.app", healed.rpId)
        assertTrue(healed.isReady)
    }
}

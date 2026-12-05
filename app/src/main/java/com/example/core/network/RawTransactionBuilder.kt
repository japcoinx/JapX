package com.example.core.network

import java.math.BigDecimal
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin multi-chain address validation, Base58 codec, RLP encoder, and
 * deterministic unsigned transaction serialization for Turnkey enclave signing.
 */
object RawTransactionBuilder {

    private const val BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val SOLANA_SYSTEM_PROGRAM = ByteArray(32) { 0 }

    fun isValidSolanaAddress(address: String): Boolean {
        val trimmed = address.trim()
        if (trimmed.length !in 32..44) return false
        val decoded = decodeBase58(trimmed) ?: return false
        return decoded.size == 32
    }

    fun isValidEvmAddress(address: String): Boolean {
        val trimmed = address.trim()
        if (!trimmed.startsWith("0x") || trimmed.length != 42) return false
        return trimmed.substring(2).all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    fun decodeBase58(input: String): ByteArray? {
        if (input.isEmpty()) return ByteArray(0)
        val input58 = ByteArray(input.length)
        for (i in input.indices) {
            val digit = BASE58_ALPHABET.indexOf(input[i])
            if (digit < 0) return null
            input58[i] = digit.toByte()
        }
        var zeros = 0
        while (zeros < input58.size && input58[zeros].toInt() == 0) {
            zeros++
        }
        val decoded = ByteArray(input.length)
        var outputStart = decoded.size
        var inputStart = zeros
        while (inputStart < input58.size) {
            decoded[--outputStart] = divmod(input58, inputStart, 58, 256)
            if (input58[inputStart].toInt() == 0) inputStart++
        }
        while (outputStart < decoded.size && decoded[outputStart].toInt() == 0) {
            outputStart++
        }
        return ByteArray(zeros) + decoded.copyOfRange(outputStart, decoded.size)
    }

    fun encodeBase58(input: ByteArray): String {
        if (input.isEmpty()) return ""
        var zeros = 0
        while (zeros < input.size && input[zeros].toInt() == 0) zeros++
        val copy = input.copyOf()
        val encoded = CharArray(copy.size * 2)
        var outputStart = encoded.size
        var inputStart = zeros
        while (inputStart < copy.size) {
            encoded[--outputStart] = BASE58_ALPHABET[divmod(copy, inputStart, 256, 58).toInt() and 0xFF]
            if (copy[inputStart].toInt() == 0) inputStart++
        }
        while (outputStart < encoded.size && encoded[outputStart] == BASE58_ALPHABET[0]) {
            outputStart++
        }
        while (--zeros >= 0) {
            encoded[--outputStart] = BASE58_ALPHABET[0]
        }
        return String(encoded, outputStart, encoded.size - outputStart)
    }

    private fun divmod(number: ByteArray, firstDigit: Int, base: Int, divisor: Int): Byte {
        var remainder = 0
        for (i in firstDigit until number.size) {
            val digit = number[i].toInt() and 0xFF
            val temp = remainder * base + digit
            number[i] = (temp / divisor).toByte()
            remainder = temp % divisor
        }
        return remainder.toByte()
    }

    fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.removePrefix("0x").removePrefix("0X")
        require(clean.length % 2 == 0) { "Invalid hex string length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    /**
     * Serializes an unsigned Solana SystemProgram.transfer legacy transaction into hex
     * (1 zeroed 64-byte signature slot + serialized v0-compatible legacy message),
     * matching Turnkey TRANSACTION_TYPE_SOLANA expectations.
     */
    fun buildSolanaNativeTransferUnsignedHex(
        fromAddress: String,
        toAddress: String,
        lamports: Long,
        recentBlockhashBase58: String
    ): String {
        require(lamports > 0L) { "Transfer amount must be positive." }
        val fromKey = decodeBase58(fromAddress)
            ?.takeIf { it.size == 32 }
            ?: error("Invalid Solana sender address.")
        val toKey = decodeBase58(toAddress)
            ?.takeIf { it.size == 32 }
            ?: error("Invalid Solana recipient address.")
        val blockhash = decodeBase58(recentBlockhashBase58)
            ?.takeIf { it.size == 32 }
            ?: error("Invalid recent Solana blockhash.")

        val sameAccount = fromKey.contentEquals(toKey)
        val out = ArrayList<Byte>(256)

        // Signature count (compact-u16 = 1) + 64-byte blank signature placeholder
        out.add(0x01)
        repeat(64) { out.add(0x00) }

        // Message header: numRequiredSignatures, numReadonlySignedAccounts, numReadonlyUnsignedAccounts
        out.add(0x01)
        out.add(0x00)
        out.add(0x01) // SystemProgram is readonly unsigned

        // Account addresses compact-u16
        if (sameAccount) {
            out.add(0x02)
            out.addAll(fromKey.toList())
            out.addAll(SOLANA_SYSTEM_PROGRAM.toList())
        } else {
            out.add(0x03)
            out.addAll(fromKey.toList())
            out.addAll(toKey.toList())
            out.addAll(SOLANA_SYSTEM_PROGRAM.toList())
        }

        // Recent blockhash (32 bytes)
        out.addAll(blockhash.toList())

        // Instructions compact-u16 count = 1
        out.add(0x01)
        val programIndex = if (sameAccount) 1.toByte() else 2.toByte()
        val destIndex = if (sameAccount) 0.toByte() else 1.toByte()
        out.add(programIndex) // programIdIndex
        out.add(0x02) // account indices count
        out.add(0x00) // from index
        out.add(destIndex) // to index

        // SystemProgram::Transfer instruction data = u32(2) LE + u64(lamports) LE
        val instrData = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(2)
            .putLong(lamports)
            .array()
        out.add(instrData.size.toByte())
        out.addAll(instrData.toList())

        return toHex(out.toByteArray())
    }

    /**
     * Serializes an EIP-1559 (Type 2) unsigned EVM transaction into hex (without 0x prefix),
     * ready for Turnkey TRANSACTION_TYPE_ETHEREUM signing.
     */
    fun buildEvmEip1559TransferUnsignedHex(
        chainId: Long,
        nonce: BigInteger,
        maxPriorityFeePerGas: BigInteger,
        maxFeePerGas: BigInteger,
        gasLimit: BigInteger,
        toAddress: String,
        valueWei: BigInteger,
        data: ByteArray = ByteArray(0)
    ): String {
        require(isValidEvmAddress(toAddress)) { "Invalid EVM recipient address." }
        val toBytes = hexToBytes(toAddress)
        val rlpPayload = rlpEncodeList(
            listOf(
                rlpEncodeBigInt(BigInteger.valueOf(chainId)),
                rlpEncodeBigInt(nonce),
                rlpEncodeBigInt(maxPriorityFeePerGas),
                rlpEncodeBigInt(maxFeePerGas),
                rlpEncodeBigInt(gasLimit),
                rlpEncodeBytes(toBytes),
                rlpEncodeBigInt(valueWei),
                rlpEncodeBytes(data),
                rlpEncodeList(emptyList()) // empty accessList
            )
        )
        return "02" + toHex(rlpPayload)
    }

    /**
     * Builds ERC-20 transfer(address to, uint256 value) ABI calldata (68 bytes).
     */
    fun buildErc20TransferCalldata(toAddress: String, rawUnits: BigInteger): ByteArray {
        require(isValidEvmAddress(toAddress)) { "Invalid ERC-20 recipient address." }
        require(rawUnits >= BigInteger.ZERO) { "ERC-20 transfer amount must be non-negative." }
        val selector = hexToBytes("a9059cbb")
        val addrBytes = hexToBytes(toAddress)
        val addrSlot = ByteArray(32)
        System.arraycopy(addrBytes, 0, addrSlot, 12, 20)

        val valBytesRaw = rawUnits.toByteArray()
        val valSlot = ByteArray(32)
        val trimmed = if (valBytesRaw.isNotEmpty() && valBytesRaw[0].toInt() == 0) {
            valBytesRaw.copyOfRange(1, valBytesRaw.size)
        } else {
            valBytesRaw
        }
        val copyLen = minOf(trimmed.size, 32)
        System.arraycopy(trimmed, trimmed.size - copyLen, valSlot, 32 - copyLen, copyLen)

        return selector + addrSlot + valSlot
    }

    fun decimalToRawUnits(amount: Double, decimals: Int): BigInteger {
        return BigDecimal.valueOf(amount)
            .movePointRight(decimals)
            .toBigInteger()
    }

    private fun rlpEncodeBigInt(value: BigInteger): ByteArray {
        if (value == BigInteger.ZERO) return rlpEncodeBytes(ByteArray(0))
        val raw = value.toByteArray()
        val unsigned = if (raw.isNotEmpty() && raw[0].toInt() == 0) {
            raw.copyOfRange(1, raw.size)
        } else {
            raw
        }
        return rlpEncodeBytes(unsigned)
    }

    private fun rlpEncodeBytes(bytes: ByteArray): ByteArray {
        if (bytes.size == 1 && (bytes[0].toInt() and 0xFF) < 0x80) {
            return bytes
        }
        return if (bytes.size <= 55) {
            byteArrayOf((0x80 + bytes.size).toByte()) + bytes
        } else {
            val lenBytes = intToMinimalBigEndian(bytes.size)
            byteArrayOf((0xB7 + lenBytes.size).toByte()) + lenBytes + bytes
        }
    }

    private fun rlpEncodeList(items: List<ByteArray>): ByteArray {
        val totalLen = items.sumOf { it.size }
        val joined = ByteArray(totalLen)
        var offset = 0
        for (item in items) {
            System.arraycopy(item, 0, joined, offset, item.size)
            offset += item.size
        }
        return if (joined.size <= 55) {
            byteArrayOf((0xC0 + joined.size).toByte()) + joined
        } else {
            val lenBytes = intToMinimalBigEndian(joined.size)
            byteArrayOf((0xF7 + lenBytes.size).toByte()) + lenBytes + joined
        }
    }

    private fun intToMinimalBigEndian(value: Int): ByteArray {
        val raw = BigInteger.valueOf(value.toLong()).toByteArray()
        return if (raw.size > 1 && raw[0].toInt() == 0) raw.copyOfRange(1, raw.size) else raw
    }
}

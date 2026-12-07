package com.example.core.network

import java.math.BigDecimal
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

data class BitcoinUtxo(
    val txid: String,
    val vout: Int,
    val valueSats: Long,
    val confirmed: Boolean
)

/**
 * Pure Kotlin multi-chain address validation (Bitcoin Mainnet Bech32/Base58Check, Solana Base58, EVM 0x),
 * Base58 codec, RLP encoder, and deterministic unsigned transaction serialization for Turnkey enclave signing.
 */
object RawTransactionBuilder {

    private const val BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private const val BECH32_CHARSET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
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

    fun isValidBitcoinAddress(address: String): Boolean {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.lowercase().startsWith("bc1")) {
            return decodeBitcoinBech32Witness(trimmed) != null
        }
        val decoded = decodeBase58(trimmed) ?: return false
        if (decoded.size != 25) return false
        val version = decoded[0].toInt() and 0xFF
        if (version != 0x00 && version != 0x05) return false
        val payload = decoded.copyOfRange(0, 21)
        val checksum = decoded.copyOfRange(21, 25)
        val expected = doubleSha256(payload).copyOfRange(0, 4)
        return checksum.contentEquals(expected)
    }

    /**
     * Decodes a Bitcoin Mainnet Bech32/Bech32m address (bc1...) into (witnessVersion, witnessProgramBytes),
     * verifying HRP, separator, checksum, and witness program length.
     */
    fun decodeBitcoinBech32Witness(address: String): Pair<Int, ByteArray>? {
        val lower = address.trim().lowercase()
        // Reject mixed-case per BIP-173
        if (address.trim() != lower && address.trim() != address.trim().uppercase()) return null
        if (!lower.startsWith("bc1") || lower.length !in 14..74) return null
        val sep = lower.lastIndexOf('1')
        if (sep != 2 || sep + 7 > lower.length) return null
        val hrp = lower.substring(0, sep)
        if (hrp != "bc") return null
        val dataPart = lower.substring(sep + 1)
        val values = IntArray(dataPart.length)
        for (i in dataPart.indices) {
            val idx = BECH32_CHARSET.indexOf(dataPart[i])
            if (idx < 0) return null
            values[i] = idx
        }
        val polymod = bech32Polymod(bech32HrpExpand(hrp) + values)
        val witnessVer = values[0]
        if (witnessVer !in 0..16) return null
        val expectedPolymod = if (witnessVer == 0) 1 else 0x2bc830a3
        if (polymod != expectedPolymod) return null
        val payload5 = values.copyOfRange(1, values.size - 6)
        val program = convertBits(payload5, 5, 8, pad = false) ?: return null
        if (program.size !in 2..40) return null
        if (witnessVer == 0 && program.size != 20 && program.size != 32) return null
        if (witnessVer == 1 && program.size != 32) return null
        return witnessVer to program
    }

    /**
     * Converts any valid Bitcoin Mainnet address (P2WPKH, P2WSH, P2TR, P2PKH, P2SH) into its scriptPubKey.
     */
    fun bitcoinAddressToScriptPubKey(address: String): ByteArray {
        val trimmed = address.trim()
        if (trimmed.lowercase().startsWith("bc1")) {
            val (ver, prog) = decodeBitcoinBech32Witness(trimmed)
                ?: error("Invalid Bech32 Bitcoin Mainnet address.")
            val opVer = if (ver == 0) 0x00.toByte() else (0x50 + ver).toByte()
            return byteArrayOf(opVer, prog.size.toByte()) + prog
        }
        val decoded = decodeBase58(trimmed) ?: error("Invalid Bitcoin address.")
        require(decoded.size == 25) { "Invalid Base58Check Bitcoin address length." }
        val payload = decoded.copyOfRange(0, 21)
        val checksum = decoded.copyOfRange(21, 25)
        require(checksum.contentEquals(doubleSha256(payload).copyOfRange(0, 4))) {
            "Invalid Bitcoin address checksum."
        }
        val hash20 = decoded.copyOfRange(1, 21)
        return when (decoded[0].toInt() and 0xFF) {
            // OP_DUP OP_HASH160 <20> OP_EQUALVERIFY OP_CHECKSIG
            0x00 -> byteArrayOf(0x76, 0xA9.toByte(), 0x14) + hash20 + byteArrayOf(0x88.toByte(), 0xAC.toByte())
            // OP_HASH160 <20> OP_EQUAL
            0x05 -> byteArrayOf(0xA9.toByte(), 0x14) + hash20 + byteArrayOf(0x87.toByte())
            else -> error("Unsupported Bitcoin address version.")
        }
    }

    /**
     * Builds an unsigned Bitcoin Mainnet transaction hex from live UTXOs for Turnkey TRANSACTION_TYPE_BITCOIN.
     */
    fun buildBitcoinUnsignedTxHex(
        fromAddress: String,
        toAddress: String,
        amountSats: Long,
        utxos: List<BitcoinUtxo>,
        feeRateSatPerVb: Long = 8L
    ): String {
        require(isValidBitcoinAddress(fromAddress)) { "Invalid Bitcoin sender address." }
        require(isValidBitcoinAddress(toAddress)) { "Invalid Bitcoin recipient address." }
        require(amountSats >= 546L) { "Bitcoin amount must be at least 546 satoshis (dust limit)." }
        require(utxos.isNotEmpty()) { "No confirmed or spendable UTXOs found for this Bitcoin address." }

        val destScript = bitcoinAddressToScriptPubKey(toAddress)
        val changeScript = bitcoinAddressToScriptPubKey(fromAddress)

        val sortedUtxos = utxos.sortedByDescending { it.valueSats }
        val selected = mutableListOf<BitcoinUtxo>()
        var totalIn = 0L
        var estimatedFee = 0L

        for (utxo in sortedUtxos) {
            selected.add(utxo)
            totalIn += utxo.valueSats
            val vbytes = 11L + (selected.size * 68L) + (2L * 31L)
            estimatedFee = (vbytes * feeRateSatPerVb).coerceAtLeast(250L)
            if (totalIn >= amountSats + estimatedFee) break
        }

        if (totalIn < amountSats + estimatedFee) {
            error("Insufficient BTC balance (${totalIn} sats) for amount + network fee (${amountSats + estimatedFee} sats).")
        }

        val changeSats = totalIn - amountSats - estimatedFee
        val out = ArrayList<Byte>(256)

        // nVersion = 2 (LE)
        writeInt32LE(out, 2)
        // Input count
        writeVarInt(out, selected.size.toLong())
        for (utxo in selected) {
            val txidBytes = hexToBytes(utxo.txid)
            require(txidBytes.size == 32) { "Invalid UTXO txid length." }
            out.addAll(txidBytes.reversed()) // Bitcoin wire order is little-endian
            writeInt32LE(out, utxo.vout)
            out.add(0x00) // empty scriptSig for unsigned SegWit input
            writeInt32LE(out, 0xFFFFFFFD.toInt()) // RBF sequence
        }

        val hasChange = changeSats >= 546L
        writeVarInt(out, if (hasChange) 2L else 1L)

        // Output 0: recipient
        writeInt64LE(out, amountSats)
        writeVarInt(out, destScript.size.toLong())
        out.addAll(destScript.toList())

        // Output 1: change back to sender
        if (hasChange) {
            writeInt64LE(out, changeSats)
            writeVarInt(out, changeScript.size.toLong())
            out.addAll(changeScript.toList())
        }

        // nLockTime = 0
        writeInt32LE(out, 0)
        return toHex(out.toByteArray())
    }

    private fun writeInt32LE(out: MutableList<Byte>, value: Int) {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
        out.addAll(buf.toList())
    }

    private fun writeInt64LE(out: MutableList<Byte>, value: Long) {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()
        out.addAll(buf.toList())
    }

    private fun writeVarInt(out: MutableList<Byte>, value: Long) {
        when {
            value < 0xFD -> out.add(value.toByte())
            value <= 0xFFFF -> {
                out.add(0xFD.toByte())
                out.add((value and 0xFF).toByte())
                out.add(((value shr 8) and 0xFF).toByte())
            }
            else -> {
                out.add(0xFE.toByte())
                writeInt32LE(out, value.toInt())
            }
        }
    }

    private fun bech32HrpExpand(hrp: String): IntArray {
        val ret = IntArray(hrp.length * 2 + 1)
        for (i in hrp.indices) {
            ret[i] = hrp[i].code shr 5
            ret[i + hrp.length + 1] = hrp[i].code and 31
        }
        ret[hrp.length] = 0
        return ret
    }

    private fun bech32Polymod(values: IntArray): Int {
        val gen = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        var chk = 1
        for (v in values) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0..4) {
                if (((top ushr i) and 1) != 0) chk = chk xor gen[i]
            }
        }
        return chk
    }

    private fun convertBits(data: IntArray, fromBits: Int, toBits: Int, pad: Boolean): ByteArray? {
        var acc = 0
        var bits = 0
        val out = ArrayList<Byte>()
        val maxv = (1 shl toBits) - 1
        for (value in data) {
            if (value < 0 || (value shr fromBits) != 0) return null
            acc = (acc shl fromBits) or value
            bits += fromBits
            while (bits >= toBits) {
                bits -= toBits
                out.add(((acc ushr bits) and maxv).toByte())
            }
        }
        if (pad) {
            if (bits > 0) out.add(((acc shl (toBits - bits)) and maxv).toByte())
        } else if (bits >= fromBits || ((acc shl (toBits - bits)) and maxv) != 0) {
            return null
        }
        return out.toByteArray()
    }

    private fun doubleSha256(data: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val first = md.digest(data)
        return md.digest(first)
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

    data class SolanaAccountMeta(
        val pubkeyBase58: String,
        val isSigner: Boolean,
        val isWritable: Boolean
    )

    data class SolanaInstruction(
        val programIdBase58: String,
        val accounts: List<SolanaAccountMeta>,
        val data: ByteArray
    )

    private val ED25519_P = BigInteger(
        "7fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffed",
        16
    )
    private val ED25519_P_MINUS_5_DIV_8 = ED25519_P
        .subtract(BigInteger.valueOf(5L))
        .divide(BigInteger.valueOf(8L))
    private val ED25519_SQRT_M1 = BigInteger.valueOf(2L)
        .modPow(ED25519_P.subtract(BigInteger.ONE).divide(BigInteger.valueOf(4L)), ED25519_P)
    private val ED25519_D = BigInteger.valueOf(-121665L)
        .multiply(BigInteger.valueOf(121666L).modInverse(ED25519_P))
        .mod(ED25519_P)

    /**
     * Checks whether a 32-byte compressed Ed25519 coordinate lies on the Ed25519 curve
     * per RFC 8032 decompression rules (used for Solana PDA `findProgramAddress`).
     */
    fun isEd25519OnCurve(pointBytes: ByteArray): Boolean {
        if (pointBytes.size != 32) return false
        val signBit = (pointBytes[31].toInt() and 0x80) != 0
        val littleEndianCopy = pointBytes.copyOf()
        littleEndianCopy[31] = (littleEndianCopy[31].toInt() and 0x7F).toByte()
        val bigEndianY = littleEndianCopy.reversedArray()
        val y = BigInteger(1, bigEndianY)
        if (y >= ED25519_P) return false

        val y2 = y.multiply(y).mod(ED25519_P)
        val u = y2.subtract(BigInteger.ONE).mod(ED25519_P)
        val v = ED25519_D.multiply(y2).add(BigInteger.ONE).mod(ED25519_P)
        if (v == BigInteger.ZERO) return false

        val v3 = v.pow(3).mod(ED25519_P)
        val v7 = v3.multiply(v3).multiply(v).mod(ED25519_P)
        var x = u.multiply(v3)
            .multiply(u.multiply(v7).modPow(ED25519_P_MINUS_5_DIV_8, ED25519_P))
            .mod(ED25519_P)

        val check = v.multiply(x).multiply(x).mod(ED25519_P)
        if (check != u) {
            val negU = ED25519_P.subtract(u).mod(ED25519_P)
            if (check != negU) return false
            x = x.multiply(ED25519_SQRT_M1).mod(ED25519_P)
        }
        if (x == BigInteger.ZERO && signBit) return false
        return true
    }

    /**
     * Derives a Solana Program Derived Address (`findProgramAddress`) using SHA-256 and
     * off-curve Ed25519 verification.
     */
    fun findSolanaProgramAddress(
        seeds: List<ByteArray>,
        programIdBase58: String
    ): Pair<String, Int> {
        val programIdBytes = decodeBase58(programIdBase58.trim())
            ?.takeIf { it.size == 32 }
            ?: error("Invalid Solana program ID: $programIdBase58")
        val marker = "ProgramDerivedAddress".toByteArray(Charsets.US_ASCII)
        val sha256 = MessageDigest.getInstance("SHA-256")
        for (nonce in 255 downTo 0) {
            sha256.reset()
            for (seed in seeds) {
                require(seed.size <= 32) { "PDA seed exceeds 32 bytes." }
                sha256.update(seed)
            }
            sha256.update(nonce.toByte())
            sha256.update(programIdBytes)
            sha256.update(marker)
            val hash = sha256.digest()
            if (!isEd25519OnCurve(hash)) {
                return encodeBase58(hash) to nonce
            }
        }
        error("Unable to find a valid off-curve Solana PDA.")
    }

    /**
     * Derives the canonical Associated Token Account (ATA) for [ownerAddress] and [mintAddress]
     * under [tokenProgramId] (`TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA` or
     * `TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb`).
     */
    fun deriveAssociatedTokenAddress(
        ownerAddress: String,
        mintAddress: String,
        tokenProgramId: String = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
    ): String {
        val ownerBytes = decodeBase58(ownerAddress.trim())
            ?.takeIf { it.size == 32 }
            ?: error("Invalid Solana owner address: $ownerAddress")
        val programBytes = decodeBase58(tokenProgramId.trim())
            ?.takeIf { it.size == 32 }
            ?: error("Invalid Solana token program ID: $tokenProgramId")
        val mintBytes = decodeBase58(mintAddress.trim())
            ?.takeIf { it.size == 32 }
            ?: error("Invalid Solana mint address: $mintAddress")
        return findSolanaProgramAddress(
            seeds = listOf(ownerBytes, programBytes, mintBytes),
            programIdBase58 = "ATokenGPvbdGVxr1b2hvZbsiqW5xWH25efTNsLJA8knL"
        ).first
    }

    /**
     * Builds an unsigned legacy Solana transaction for one or more [instructions] with 1 zeroed
     * 64-byte feePayer signature slot matching Turnkey `TRANSACTION_TYPE_SOLANA` expectations.
     */
    fun buildSolanaLegacyTransactionUnsignedHex(
        feePayerBase58: String,
        recentBlockhashBase58: String,
        instructions: List<SolanaInstruction>
    ): String {
        require(instructions.isNotEmpty()) { "Solana transaction requires at least one instruction." }
        val feePayerClean = feePayerBase58.trim()
        require(decodeBase58(feePayerClean)?.size == 32) { "Invalid Solana fee payer address." }
        val blockhash = decodeBase58(recentBlockhashBase58.trim())
            ?.takeIf { it.size == 32 }
            ?: error("Invalid recent Solana blockhash.")

        data class MergedAccount(
            val pubkey: String,
            var isSigner: Boolean,
            var isWritable: Boolean
        )

        val merged = LinkedHashMap<String, MergedAccount>()
        // Fee payer is always the first writable signer.
        merged[feePayerClean] = MergedAccount(feePayerClean, isSigner = true, isWritable = true)

        fun touch(pubkey: String, isSigner: Boolean, isWritable: Boolean) {
            val clean = pubkey.trim()
            require(decodeBase58(clean)?.size == 32) { "Invalid Solana account key: $pubkey" }
            val existing = merged[clean]
            if (existing == null) {
                merged[clean] = MergedAccount(clean, isSigner = isSigner, isWritable = isWritable)
            } else {
                existing.isSigner = existing.isSigner || isSigner
                existing.isWritable = existing.isWritable || isWritable
            }
        }

        for (ix in instructions) {
            for (acc in ix.accounts) {
                touch(acc.pubkeyBase58, acc.isSigner, acc.isWritable)
            }
            touch(ix.programIdBase58, isSigner = false, isWritable = false)
        }

        val writableSigners = merged.values.filter { it.isSigner && it.isWritable }
        val readonlySigners = merged.values.filter { it.isSigner && !it.isWritable }
        val writableNonSigners = merged.values.filter { !it.isSigner && it.isWritable }
        val readonlyNonSigners = merged.values.filter { !it.isSigner && !it.isWritable }

        val orderedAccounts = writableSigners + readonlySigners + writableNonSigners + readonlyNonSigners
        val indexByPubkey = orderedAccounts.mapIndexed { idx, acc -> acc.pubkey to idx }.toMap()

        val numRequiredSignatures = writableSigners.size + readonlySigners.size
        require(numRequiredSignatures == 1) {
            "Turnkey Solana tx builder expects exactly 1 fee-payer signature, found $numRequiredSignatures."
        }

        val out = ArrayList<Byte>(512)
        // Signature count (compact-u16 = 1) + 64 zero bytes placeholder
        writeCompactU16(out, 1)
        repeat(64) { out.add(0x00) }

        // Message header
        out.add(numRequiredSignatures.toByte())
        out.add(readonlySigners.size.toByte())
        out.add(readonlyNonSigners.size.toByte())

        // Account keys
        writeCompactU16(out, orderedAccounts.size)
        for (acc in orderedAccounts) {
            val rawKey = decodeBase58(acc.pubkey)!!
            out.addAll(rawKey.toList())
        }

        // Recent blockhash (32 bytes)
        out.addAll(blockhash.toList())

        // Instructions
        writeCompactU16(out, instructions.size)
        for (ix in instructions) {
            val programIdx = indexByPubkey[ix.programIdBase58.trim()]
                ?: error("Program key missing from account table.")
            out.add(programIdx.toByte())
            writeCompactU16(out, ix.accounts.size)
            for (acc in ix.accounts) {
                val accIdx = indexByPubkey[acc.pubkeyBase58.trim()]
                    ?: error("Instruction account missing from account table.")
                out.add(accIdx.toByte())
            }
            writeCompactU16(out, ix.data.size)
            out.addAll(ix.data.toList())
        }

        return toHex(out.toByteArray())
    }

    /**
     * Constructs an SPL Token or Token-2022 `TransferChecked` legacy transaction (with optional
     * `CreateIdempotent` Associated Token Account instruction when [createRecipientAtaIfMissing] is true).
     */
    fun buildSolanaSplTransferCheckedUnsignedHex(
        fromOwnerBase58: String,
        sourceTokenAccountBase58: String,
        toOwnerBase58: String,
        destTokenAccountBase58: String,
        mintAddressBase58: String,
        tokenProgramIdBase58: String,
        rawAmount: BigInteger,
        decimals: Int,
        recentBlockhashBase58: String,
        createRecipientAtaIfMissing: Boolean
    ): String {
        require(rawAmount > BigInteger.ZERO) { "SPL transfer amount must be positive." }
        require(rawAmount <= BigInteger.valueOf(Long.MAX_VALUE)) {
            "SPL transfer amount exceeds signed 64-bit token limit."
        }
        require(decimals in 0..18) { "Invalid SPL decimals: $decimals" }
        require(
            tokenProgramIdBase58 == "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA" ||
                tokenProgramIdBase58 == "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"
        ) {
            "Unsupported Solana token program: $tokenProgramIdBase58"
        }

        val instructions = mutableListOf<SolanaInstruction>()
        if (createRecipientAtaIfMissing) {
            // Associated Token Account Program :: CreateIdempotent (instruction index = 1)
            instructions.add(
                SolanaInstruction(
                    programIdBase58 = "ATokenGPvbdGVxr1b2hvZbsiqW5xWH25efTNsLJA8knL",
                    accounts = listOf(
                        SolanaAccountMeta(fromOwnerBase58, isSigner = true, isWritable = true),
                        SolanaAccountMeta(destTokenAccountBase58, isSigner = false, isWritable = true),
                        SolanaAccountMeta(toOwnerBase58, isSigner = false, isWritable = false),
                        SolanaAccountMeta(mintAddressBase58, isSigner = false, isWritable = false),
                        SolanaAccountMeta("11111111111111111111111111111111", isSigner = false, isWritable = false),
                        SolanaAccountMeta(tokenProgramIdBase58, isSigner = false, isWritable = false)
                    ),
                    data = byteArrayOf(0x01)
                )
            )
        }

        // SPL Token / Token-2022 :: TransferChecked (index = 12, u64 amount LE, u8 decimals)
        val transferData = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN)
            .put(12.toByte())
            .putLong(rawAmount.toLong())
            .put(decimals.toByte())
            .array()

        instructions.add(
            SolanaInstruction(
                programIdBase58 = tokenProgramIdBase58,
                accounts = listOf(
                    SolanaAccountMeta(sourceTokenAccountBase58, isSigner = false, isWritable = true),
                    SolanaAccountMeta(mintAddressBase58, isSigner = false, isWritable = false),
                    SolanaAccountMeta(destTokenAccountBase58, isSigner = false, isWritable = true),
                    SolanaAccountMeta(fromOwnerBase58, isSigner = true, isWritable = false)
                ),
                data = transferData
            )
        )

        return buildSolanaLegacyTransactionUnsignedHex(
            feePayerBase58 = fromOwnerBase58,
            recentBlockhashBase58 = recentBlockhashBase58,
            instructions = instructions
        )
    }

    private fun writeCompactU16(out: MutableList<Byte>, value: Int) {
        var rem = value
        while (true) {
            var elem = rem and 0x7F
            rem = rem ushr 7
            if (rem == 0) {
                out.add(elem.toByte())
                break
            } else {
                elem = elem or 0x80
                out.add(elem.toByte())
            }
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

    fun decimalToRawUnits(amount: BigDecimal, decimals: Int): BigInteger {
        require(decimals in 0..36) { "Unsupported decimals: $decimals" }
        return amount.movePointRight(decimals).toBigInteger()
    }

    fun decimalToRawUnits(amount: Double, decimals: Int): BigInteger =
        decimalToRawUnits(BigDecimal.valueOf(amount), decimals)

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

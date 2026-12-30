package com.hsr.railfocus.data.remote.nearby

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Wire representation shared with iOS, HarmonyOS and the server. No identity is broadcast. */
enum class NearbyRole { HOST, GUEST }

data class NearbyExchange(val peerToken: String, val proof: String, val comparisonCode: String) {
    override fun toString(): String = "NearbyExchange(peerToken=<redacted>, proof=<redacted>)"
}

internal object NearbyWire {
    const val PROTOCOL = "railfocus-nearby-v1"
    const val PUBLIC_BYTES = 65
    const val CIPHER_BYTES = 60
    private val ecParams: ECParameterSpec by lazy {
        AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
    }
    private val random = SecureRandom()

    fun parseHex(value: String, bytes: Int): ByteArray {
        require(value.length == bytes * 2 && value.all { it in '0'..'9' || it in 'a'..'f' })
        return ByteArray(bytes) { i -> value.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    fun generateKey(): KeyPair = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"), random)
    }.generateKeyPair()

    private fun fixed32(value: BigInteger): ByteArray {
        require(value.signum() >= 0 && value.bitLength() <= 256)
        val raw = value.toByteArray()
        return ByteArray(32).also { raw.copyInto(it, 32 - minOf(raw.size, 32), maxOf(0, raw.size - 32)) }
    }

    fun publicBytes(publicKey: PublicKey): ByteArray {
        val point = (publicKey as ECPublicKey).w
        return byteArrayOf(4) + fixed32(point.affineX) + fixed32(point.affineY)
    }

    fun decodePublic(bytes: ByteArray): PublicKey {
        require(bytes.size == PUBLIC_BYTES && bytes[0] == 4.toByte())
        val p = (ecParams.curve.field as ECFieldFp).p
        val x = BigInteger(1, bytes.copyOfRange(1, 33)); val y = BigInteger(1, bytes.copyOfRange(33, 65))
        require(x < p && y < p)
        require(y.multiply(y).mod(p) == x.pow(3).add(ecParams.curve.a.multiply(x)).add(ecParams.curve.b).mod(p))
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), ecParams))
    }

    fun sharedSecret(privateKey: PrivateKey, peer: ByteArray): ByteArray {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey); agreement.doPhase(decodePublic(peer), true)
        val raw = agreement.generateSecret()
        return try { fixed32(BigInteger(1, raw)) } finally { raw.fill(0) }
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256")); doFinal(data)
    }

    fun deriveKey(secret: ByteArray): ByteArray {
        require(secret.size == 32)
        val prk = hmac(ByteArray(32), secret)
        return try { hmac(prk, PROTOCOL.toByteArray(Charsets.UTF_8) + byteArrayOf(1)) } finally { prk.fill(0) }
    }

    private fun aad(role: NearbyRole) = "$PROTOCOL:${if (role == NearbyRole.HOST) "host" else "guest"}".toByteArray(Charsets.UTF_8)

    fun seal(key: ByteArray, token: ByteArray, role: NearbyRole,
             nonce: ByteArray = ByteArray(12).also(random::nextBytes)): ByteArray {
        require(key.size == 32 && token.size == 32 && nonce.size == 12)
        return nonce + Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(aad(role)); doFinal(token)
        }
    }

    fun open(key: ByteArray, payload: ByteArray, role: NearbyRole): ByteArray {
        require(key.size == 32 && payload.size == CIPHER_BYTES)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, payload.copyOfRange(0, 12)))
            updateAAD(aad(role)); doFinal(payload, 12, 48)
        }.also { require(it.size == 32) }
    }

    fun exchangeResult(key: ByteArray, ownToken: ByteArray, peerToken: ByteArray, role: NearbyRole): NearbyExchange {
        val host = hex(if (role == NearbyRole.HOST) ownToken else peerToken)
        val guest = hex(if (role == NearbyRole.GUEST) ownToken else peerToken)
        val proof = hmac(key, "$PROTOCOL:$host:$guest".toByteArray(Charsets.UTF_8))
        return try {
            val code = (ByteBuffer.wrap(proof, 0, 4).int.toLong() and 0xffffffffL) % 1_000_000L
            NearbyExchange(hex(peerToken), hex(proof), code.toString().padStart(6, '0'))
        } finally { proof.fill(0) }
    }

    /** Shared protocol state machine. The encrypted exchange is usable only after all four ordered messages. */
    suspend fun handshake(
        role: NearbyRole,
        token: ByteArray,
        send: suspend (Int, ByteArray) -> Unit,
        receive: suspend (Int) -> ByteArray,
    ): NearbyExchange {
        require(token.size == 32)
        val own = generateKey()
        var secret: ByteArray? = null
        var key: ByteArray? = null
        var peerToken: ByteArray? = null
        try {
            if (role == NearbyRole.GUEST) send(1, publicBytes(own.public))
            val peerPublic = receive(if (role == NearbyRole.HOST) 1 else 2)
            secret = sharedSecret(own.private, peerPublic)
            key = deriveKey(secret)
            if (role == NearbyRole.HOST) send(2, publicBytes(own.public))
            suspend fun sendToken(type: Int, sender: NearbyRole, sharedKey: ByteArray) {
                val encrypted = seal(sharedKey, token, sender)
                try { send(type, encrypted) } finally { encrypted.fill(0) }
            }
            if (role == NearbyRole.GUEST) sendToken(3, NearbyRole.GUEST, key)
            peerToken = open(key, receive(if (role == NearbyRole.HOST) 3 else 4),
                if (role == NearbyRole.HOST) NearbyRole.GUEST else NearbyRole.HOST)
            if (role == NearbyRole.HOST) sendToken(4, NearbyRole.HOST, key)
            return exchangeResult(key, token, peerToken, role)
        } finally { secret?.fill(0); key?.fill(0); peerToken?.fill(0) }
    }

    fun frames(type: Int, payload: ByteArray): List<ByteArray> {
        require(type in 1..4 && payload.size == if (type <= 2) PUBLIC_BYTES else CIPHER_BYTES)
        val total = (payload.size + 16) / 17
        return (0 until total).map { i -> byteArrayOf(type.toByte(), i.toByte(), total.toByte()) +
            payload.copyOfRange(i * 17, minOf((i + 1) * 17, payload.size)) }
    }

    /** Each message uses a fresh assembler with a single expected type and length. Reject gaps and replay. */
    class Assembler(private val type: Int) {
        private val length = if (type in 1..2) PUBLIC_BYTES else CIPHER_BYTES
        private val expectedTotal = (length + 16) / 17
        private var next = 0
        private val bytes = ByteArray(length)
        init { require(type in 1..4) }
        fun accept(frame: ByteArray): ByteArray? {
            require(next < expectedTotal && frame.size in 4..20)
            require((frame[0].toInt() and 255) == type && (frame[1].toInt() and 255) == next &&
                (frame[2].toInt() and 255) == expectedTotal)
            require(frame.size - 3 == minOf(17, length - next * 17))
            frame.copyInto(bytes, next * 17, 3); next++
            return if (next == expectedTotal) bytes else null
        }
    }
}

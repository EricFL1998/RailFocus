package com.hsr.railfocus.data.remote.nearby

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPrivateKeySpec
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class NearbyWireTest {
    private fun h(hex: String) = NearbyWire.parseHex(hex, hex.length / 2)
    private fun scalar(n: Int) = KeyFactory.getInstance("EC").generatePrivate(
        ECPrivateKeySpec(BigInteger.valueOf(n.toLong()), AlgorithmParameters.getInstance("EC").apply {
            init(ECGenParameterSpec("secp256r1"))
        }.getParameterSpec(ECParameterSpec::class.java))
    )

    @Test fun serverVector() {
        val hostPublic = h("046b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c2964fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5")
        val guestPublic = h("047cf27b188d034f7e8a52380304b51ac3c08969e277f21b35a60b48fc4766997807775510db8ed040293d9ac69f7430dbba7dade63ce982299e04b79d227873d1")
        val secret = h("7cf27b188d034f7e8a52380304b51ac3c08969e277f21b35a60b48fc47669978")
        assertArrayEquals(secret, NearbyWire.sharedSecret(scalar(1), guestPublic))
        assertArrayEquals(secret, NearbyWire.sharedSecret(scalar(2), hostPublic))
        val key = NearbyWire.deriveKey(secret)
        assertEquals("4c40982a8fd1cec0cee7035d56e04fecb0917e8571c6d7d7e2df5139b0f6046f", NearbyWire.hex(key))
        val hostToken = ByteArray(32) { 0x11 }
        val guestToken = ByteArray(32) { 0x22 }
        val hostCipher = NearbyWire.seal(key, hostToken, NearbyRole.HOST, ByteArray(12) { 0x33 })
        val guestCipher = NearbyWire.seal(key, guestToken, NearbyRole.GUEST, ByteArray(12) { 0x44 })
        assertEquals("333333333333333333333333a93cd2234bab7307a3ba8b78a402d807082db5a5e572ac43cc2cabbae587e1994193eeadbd32f4f19ea2ed05f0908f1e", NearbyWire.hex(hostCipher))
        assertEquals("4444444444444444444444444fd534e7e4ed9a0403f58fc1502aec898c16396121af0d0fb1dcd58dd227b70a113ecac16560ddef9dd791bcb57a44b9", NearbyWire.hex(guestCipher))
        assertArrayEquals(hostToken, NearbyWire.open(key, hostCipher, NearbyRole.HOST))
        assertArrayEquals(guestToken, NearbyWire.open(key, guestCipher, NearbyRole.GUEST))
        val result = NearbyWire.exchangeResult(key, hostToken, guestToken, NearbyRole.HOST)
        assertEquals("7e9330f9d010962e781ab9929b0dc572ae989b68c9e078c04c9b028529e05646", result.proof)
        assertEquals("575545", result.comparisonCode)
        val other = NearbyWire.exchangeResult(key, guestToken, hostToken, NearbyRole.GUEST)
        assertEquals(result.proof, other.proof)
        assertEquals(NearbyWire.hex(hostToken), other.peerToken)
        assertThrows(Exception::class.java) { NearbyWire.open(key, hostCipher, NearbyRole.GUEST) }
        hostCipher[20] = (hostCipher[20].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { NearbyWire.open(key, hostCipher, NearbyRole.HOST) }
    }

    @Test fun strictFramesAndInvalidPoint() {
        val payload = ByteArray(65) { it.toByte() }
        val frames = NearbyWire.frames(1, payload)
        assertEquals(listOf(20, 20, 20, 17), frames.map { it.size })
        val assembler = NearbyWire.Assembler(1)
        for (frame in frames.dropLast(1)) assertNull(assembler.accept(frame))
        assertArrayEquals(payload, assembler.accept(frames.last()))
        assertThrows(IllegalArgumentException::class.java) { assembler.accept(frames.last()) }
        assertThrows(IllegalArgumentException::class.java) { NearbyWire.Assembler(1).accept(frames[1]) }
        assertThrows(IllegalArgumentException::class.java) { NearbyWire.Assembler(2).accept(frames[0]) }
        assertThrows(IllegalArgumentException::class.java) { NearbyWire.Assembler(1).accept(frames[0].copyOf(19)) }
        assertThrows(IllegalArgumentException::class.java) { NearbyWire.decodePublic(ByteArray(65).apply { this[0] = 4 }) }
        assertThrows(IllegalArgumentException::class.java) { NearbyWire.parseHex("AA", 1) }
    }

    @Test fun fragmentedFakeLinkUsesTheProductionHandshake() = runTest {
        val toHost = Channel<ByteArray>(Channel.UNLIMITED)
        val toGuest = Channel<ByteArray>(Channel.UNLIMITED)
        val ownHost = ByteArray(32) { 0x11 }
        val ownGuest = ByteArray(32) { 0x22 }
        suspend fun receive(channel: Channel<ByteArray>, type: Int): ByteArray {
            val assembler = NearbyWire.Assembler(type)
            while (true) assembler.accept(channel.receive())?.let { return it }
        }
        val host = async {
            NearbyWire.handshake(NearbyRole.HOST, ownHost,
                { type, data -> NearbyWire.frames(type, data).forEach { toGuest.send(it) } },
                { type -> receive(toHost, type) })
        }
        val guest = async {
            NearbyWire.handshake(NearbyRole.GUEST, ownGuest,
                { type, data -> NearbyWire.frames(type, data).forEach { toHost.send(it) } },
                { type -> receive(toGuest, type) })
        }
        val h = host.await()
        val g = guest.await()
        assertEquals(NearbyWire.hex(ownGuest), h.peerToken)
        assertEquals(NearbyWire.hex(ownHost), g.peerToken)
        assertEquals(h.proof, g.proof)
        assertEquals(h.comparisonCode, g.comparisonCode)
        assertEquals(true, toHost.tryReceive().isFailure)
        assertEquals(true, toGuest.tryReceive().isFailure)
        toHost.cancel(); toGuest.cancel()
    }

    @Test fun freshKeyExchange() {
        val host = NearbyWire.generateKey()
        val guest = NearbyWire.generateKey()
        val hostSecret = NearbyWire.sharedSecret(host.private, NearbyWire.publicBytes(guest.public))
        val guestSecret = NearbyWire.sharedSecret(guest.private, NearbyWire.publicBytes(host.public))
        assertArrayEquals(hostSecret, guestSecret)
    }
}

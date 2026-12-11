package io.github.arboeckh.geryon.key

import java.io.ByteArrayOutputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A security key in software that speaks U2F over ISO 7816 the way a YubiKey does over NFC: it
 * answers in 256-byte pieces (61xx then GET RESPONSE), and only signs for key handles it made.
 */
private class SoftKey(private val presenceTaps: Int = 0) : ApduChannel {
    /** Spoils every signature from now on. */
    var tamper = false
    private val credentials = mutableMapOf<String, KeyPair>()
    private var pending = ByteArray(0)
    private var selected = false
    private var counter = 0
    private var waits = presenceTaps
    val commands = mutableListOf<Int>()

    override fun transceive(apdu: ByteArray): ByteArray {
        val ins = apdu[1].toInt() and 0xFF
        commands += ins
        return when (ins) {
            0xA4 -> {
                selected = apdu.copyOfRange(5, 5 + apdu[4]).contentEquals(FIDO_AID)
                if (selected) "U2F_V2".encodeToByteArray() + sw(0x9000) else sw(0x6A82)
            }
            0xC0 -> next()
            0x01 -> if (!selected) sw(0x6D00) else presence() ?: register(apdu.copyOfRange(5, 5 + 64))
            0x02 -> if (!selected) sw(0x6D00) else presence() ?: authenticate(apdu)
            else -> sw(0x6D00)
        }
    }

    private fun presence(): ByteArray? = if (waits-- > 0) sw(0x6985) else null

    private fun register(data: ByteArray): ByteArray {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val handle = ByteArray(64).also(SecureRandom()::nextBytes)
        credentials[handle.contentToString()] = pair
        val out = ByteArrayOutputStream()
        out.write(0x05)
        out.write(point(pair.public as ECPublicKey))
        out.write(handle.size)
        out.write(handle)
        // A stand-in attestation certificate, long enough that the answer comes in pieces.
        out.write(byteArrayOf(0x30, 0x82.toByte(), 0x01, 0xF4.toByte()) + ByteArray(500))
        out.write(sign(pair, data))
        return chunked(out.toByteArray())
    }

    private fun authenticate(apdu: ByteArray): ByteArray {
        val challenge = apdu.copyOfRange(5, 37)
        val application = apdu.copyOfRange(37, 69)
        val length = apdu[69].toInt() and 0xFF
        val handle = apdu.copyOfRange(70, 70 + length)
        val pair = credentials[handle.contentToString()] ?: return sw(0x6A80)
        counter++
        val head = byteArrayOf(0x01, (counter shr 24).toByte(), (counter shr 16).toByte(), (counter shr 8).toByte(), counter.toByte())
        val signature = sign(pair, application + head + challenge)
        if (tamper) signature[signature.size - 1] = (signature.last() + 1).toByte()
        return chunked(head + signature)
    }

    private fun chunked(body: ByteArray): ByteArray {
        pending = body
        return next()
    }

    private fun next(): ByteArray {
        val piece = pending.copyOfRange(0, minOf(256, pending.size))
        pending = pending.copyOfRange(piece.size, pending.size)
        return piece + if (pending.isEmpty()) sw(0x9000) else sw(0x6100 or minOf(pending.size, 256).and(0xFF))
    }

    private fun sign(pair: KeyPair, data: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(data)
            sign()
        }

    private fun point(key: ECPublicKey): ByteArray {
        fun fixed(n: java.math.BigInteger) = n.toByteArray().takeLast(32).toByteArray().let { ByteArray(32 - it.size) + it }
        return byteArrayOf(0x04) + fixed(key.w.affineX) + fixed(key.w.affineY)
    }

    private fun sw(word: Int) = byteArrayOf((word shr 8).toByte(), word.toByte())

    companion object {
        val FIDO_AID = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x06, 0x47, 0x2F, 0x00, 0x01)
    }
}

/** A card or tag that has no FIDO applet. */
private object NotAKey : ApduChannel {
    override fun transceive(apdu: ByteArray) = byteArrayOf(0x6A, 0x82.toByte())
}

class U2fTest {
    @Test
    fun theKeyThatWasSetOpens() {
        val yubikey = SoftKey()
        val key = U2f.enroll(yubikey, now = 1L).getOrThrow()
        assertEquals(1L, key.setAt)
        assertEquals(KeyProof.Verified, U2f.prove(yubikey, key))
        assertEquals(KeyProof.Verified, U2f.prove(yubikey, key))
    }

    @Test
    fun anotherKeyDoesNot() {
        val key = U2f.enroll(SoftKey(), now = 0).getOrThrow()
        assertEquals(KeyProof.WrongKey, U2f.prove(SoftKey(), key))
    }

    @Test
    fun anotherKeyCantAnswerWithItsOwnCredential() {
        // The handle of one key with the public key of another: the signature gives it away.
        val mine = U2f.enroll(SoftKey(), now = 0).getOrThrow()
        val otherKey = SoftKey()
        val theirs = U2f.enroll(otherKey, now = 0).getOrThrow()
        val forged = mine.copy(keyHandle = theirs.keyHandle)
        assertEquals(KeyProof.WrongKey, U2f.prove(otherKey, forged))
    }

    @Test
    fun aBadSignatureIsRefused() {
        val yubikey = SoftKey()
        val key = U2f.enroll(yubikey, now = 0).getOrThrow()
        yubikey.tamper = true
        assertEquals(KeyProof.WrongKey, U2f.prove(yubikey, key))
        // Nor can such a key be set: enrolling checks it answers for its credential.
        assertTrue(U2f.enroll(SoftKey().apply { tamper = true }, now = 0).isFailure)
    }

    @Test
    fun aTagIsNotAKey() {
        val key = U2f.enroll(SoftKey(), now = 0).getOrThrow()
        assertEquals(KeyProof.NotAKey, U2f.prove(NotAKey, key))
        assertTrue(U2f.enroll(NotAKey, now = 0).exceptionOrNull() is NotAKeyException)
    }

    @Test
    fun waitsForPresence() {
        val yubikey = SoftKey(presenceTaps = 2)
        val key = U2f.enroll(yubikey, now = 0).getOrThrow()
        assertEquals(KeyProof.Verified, U2f.prove(yubikey, key))
    }

    @Test
    fun gathersAnAnswerGivenInPieces() {
        val yubikey = SoftKey()
        U2f.enroll(yubikey, now = 0).getOrThrow()
        // Select, register, two GET RESPONSEs for the 700-odd byte registration, then the check.
        assertEquals(listOf(0xA4, 0x01, 0xC0, 0xC0, 0x02), yubikey.commands)
    }

    @Test
    fun aBrokenExchangeFailsRatherThanPasses() {
        val key = U2f.enroll(SoftKey(), now = 0).getOrThrow()
        val gone = ApduChannel { throw java.io.IOException("Tag was lost.") }
        assertTrue(U2f.prove(gone, key) is KeyProof.Failed)
    }
}

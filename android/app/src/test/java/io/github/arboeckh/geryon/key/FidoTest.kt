package io.github.arboeckh.geryon.key

import java.io.ByteArrayOutputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A FIDO2 security key in software that speaks CTAP2 over ISO 7816 the way a YubiKey does over NFC:
 * it takes long commands in chained pieces, answers in 256-byte pieces (61xx then GET RESPONSE),
 * checks its own PIN (counting tries down), cancels a PIN token once it has been used for a command,
 * as FIDO 2.1 keys do, counts a tap as presence for one operation only (0x34 for a second, as a
 * YubiKey 5 does over NFC; selecting the applet stands for a new tap), and only signs for
 * credentials it made.
 */
private class SoftKey(
    var pin: String? = "123456",
    private val pinProtocols: List<Int> = listOf(2, 1),
    private val fido2: Boolean = true,
) : ApduChannel {
    /** Spoils every signature from now on. */
    var tamper = false
    /** Leaves out the "user verified" flag, as a key that skipped the PIN would. */
    var skipVerification = false
    var retries = 8
        private set
    val commands = mutableListOf<Int>()

    private val credentials = mutableMapOf<String, KeyPair>()
    private val agreement = generate()
    /** The PIN token handed out last, until a command uses it up. */
    private var token: ByteArray? = null
    private var pending = ByteArray(0)
    private var chained = ByteArrayOutputStream()
    private var selected = false
    private var present = false
    private var counter = 0

    override fun transceive(apdu: ByteArray): ByteArray {
        val cla = apdu[0].toInt() and 0xFF
        val ins = apdu[1].toInt() and 0xFF
        commands += ins
        return when (ins) {
            0xA4 -> {
                selected = apdu.copyOfRange(5, 5 + apdu[4]).contentEquals(FIDO_AID)
                present = true
                if (selected) "FIDO_2_0".encodeToByteArray() + sw(0x9000) else sw(0x6A82)
            }
            0xC0 -> next()
            0x10 -> {
                if (!selected || !fido2) return sw(0x6D00)
                chained.write(apdu, 5, apdu[4].toInt() and 0xFF)
                if (cla == 0x90) return sw(0x9000)
                val message = chained.toByteArray()
                chained = ByteArrayOutputStream()
                chunked(handle(message[0].toInt(), if (message.size > 1) Cbor.decode(message, 1) as Map<*, *> else emptyMap<Any, Any>()))
            }
            else -> sw(0x6D00)
        }
    }

    private fun handle(command: Int, params: Map<*, *>): ByteArray = when (command) {
        0x04 -> ok(
            mapOf(
                1 to listOf("U2F_V2", "FIDO_2_0"),
                3 to ByteArray(16),
                4 to mapOf("rk" to true, "up" to true, "clientPin" to (pin != null)),
                6 to pinProtocols,
            ),
        )
        0x06 -> clientPin(params)
        0x01 -> makeCredential(params)
        0x02 -> getAssertion(params)
        else -> byteArrayOf(0x01)
    }

    private fun clientPin(params: Map<*, *>): ByteArray {
        val protocol = (params[1L] as Long).toInt()
        return when ((params[2L] as Long).toInt()) {
            1 -> ok(mapOf(3 to retries))
            2 -> {
                val p = Fido.point(agreement.public as ECPublicKey)
                ok(mapOf(1 to mapOf(1 to 2, 3 to -25, -1 to 1, -2 to p.copyOfRange(1, 33), -3 to p.copyOfRange(33, 65))))
            }
            5 -> {
                val pin = pin ?: return byteArrayOf(Fido.ERR_PIN_NOT_SET.toByte())
                if (retries == 0) return byteArrayOf(Fido.ERR_PIN_BLOCKED.toByte())
                val theirs = params[3L] as Map<*, *>
                val z = KeyAgreement.getInstance("ECDH").run {
                    init(agreement.private)
                    doPhase(Fido.p256PublicKey(byteArrayOf(0x04) + theirs[-2L] as ByteArray + theirs[-3L] as ByteArray), true)
                    generateSecret()
                }
                val shared = if (protocol == 1) Fido.sha256(z) else Fido.hkdf(z, "CTAP2 HMAC key") + Fido.hkdf(z, "CTAP2 AES key")
                val sealed = params[6L] as ByteArray
                val pinHash = if (protocol == 1) Fido.aes(Cipher.DECRYPT_MODE, shared, ByteArray(16), sealed)
                else Fido.aes(Cipher.DECRYPT_MODE, shared.copyOfRange(32, 64), sealed.copyOfRange(0, 16), sealed.copyOfRange(16, sealed.size))
                if (!pinHash.contentEquals(Fido.sha256(pin.encodeToByteArray()).copyOf(16))) {
                    retries--
                    return byteArrayOf((if (retries == 0) Fido.ERR_PIN_BLOCKED else Fido.ERR_PIN_INVALID).toByte())
                }
                retries = 8
                val token = ByteArray(32).also(SecureRandom()::nextBytes)
                this.token = token
                val tokenEnc = if (protocol == 1) Fido.aes(Cipher.ENCRYPT_MODE, shared, ByteArray(16), token)
                else ByteArray(16).let { iv -> iv + Fido.aes(Cipher.ENCRYPT_MODE, shared.copyOfRange(32, 64), iv, token) }
                ok(mapOf(2 to tokenEnc))
            }
            else -> byteArrayOf(0x02)
        }
    }

    private fun pinAuthOk(params: Map<*, *>, clientData: ByteArray, authKey: Long, protocolKey: Long): Boolean {
        val given = params[authKey] as? ByteArray ?: return false
        val protocol = (params[protocolKey] as Long).toInt()
        val token = token ?: return false
        this.token = null
        val mac = Fido.hmac(token, clientData)
        return given.contentEquals(if (protocol == 1) mac.copyOf(16) else mac)
    }

    /** Uses up the tap's presence; false if it already was. */
    private fun presence(): Boolean = present.also { present = false }

    private fun makeCredential(params: Map<*, *>): ByteArray {
        if (!presence()) return byteArrayOf(Fido.ERR_PIN_AUTH_BLOCKED.toByte())
        val clientData = params[1L] as ByteArray
        if (!pinAuthOk(params, clientData, 8L, 9L)) return byteArrayOf(Fido.ERR_PIN_AUTH_INVALID.toByte())
        val rpId = (params[2L] as Map<*, *>)["id"] as String
        val pair = generate()
        val id = ByteArray(64).also(SecureRandom()::nextBytes)
        credentials[id.key()] = pair
        val p = Fido.point(pair.public as ECPublicKey)
        val cose = Cbor.encode(mapOf(1 to 2, 3 to -7, -1 to 1, -2 to p.copyOfRange(1, 33), -3 to p.copyOfRange(33, 65)))
        val authData = Fido.sha256(rpId.encodeToByteArray()) + byteArrayOf(0x45) + ByteArray(4) + ByteArray(16) +
            byteArrayOf(0, id.size.toByte()) + id + cose
        // A stand-in attestation, long enough that the answer comes in pieces.
        return ok(mapOf(1 to "packed", 2 to authData, 3 to mapOf("alg" to -7, "sig" to ByteArray(72), "x5c" to listOf(ByteArray(500)))))
    }

    private fun getAssertion(params: Map<*, *>): ByteArray {
        if (!presence()) return byteArrayOf(Fido.ERR_PIN_AUTH_BLOCKED.toByte())
        val rpId = params[1L] as String
        val clientData = params[2L] as ByteArray
        if (!pinAuthOk(params, clientData, 6L, 7L)) return byteArrayOf(Fido.ERR_PIN_AUTH_INVALID.toByte())
        val allowed = (params[3L] as List<*>).map { (it as Map<*, *>)["id"] as ByteArray }
        val id = allowed.firstOrNull { it.key() in credentials } ?: return byteArrayOf(Fido.ERR_NO_CREDENTIALS.toByte())
        counter++
        val flags = if (skipVerification) 0x01 else 0x05
        val authData = Fido.sha256(rpId.encodeToByteArray()) + byteArrayOf(flags.toByte()) +
            byteArrayOf((counter shr 24).toByte(), (counter shr 16).toByte(), (counter shr 8).toByte(), counter.toByte())
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(credentials.getValue(id.key()).private)
            update(authData + clientData)
            sign()
        }
        if (tamper) signature[signature.size - 1] = (signature.last() + 1).toByte()
        return ok(mapOf(1 to mapOf("id" to id, "type" to "public-key"), 2 to authData, 3 to signature))
    }

    private fun ok(map: Map<*, *>) = byteArrayOf(0x00) + Cbor.encode(map)

    private fun chunked(body: ByteArray): ByteArray {
        pending = body
        return next()
    }

    private fun next(): ByteArray {
        val piece = pending.copyOfRange(0, minOf(256, pending.size))
        pending = pending.copyOfRange(piece.size, pending.size)
        return piece + if (pending.isEmpty()) sw(0x9000) else sw(0x6100 or (minOf(pending.size, 256) and 0xFF))
    }

    private fun generate(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun ByteArray.key() = Base64.getEncoder().encodeToString(this)
    private fun sw(word: Int) = byteArrayOf((word shr 8).toByte(), word.toByte())

    companion object {
        val FIDO_AID = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x06, 0x47, 0x2F, 0x00, 0x01)
    }
}

/** A card or tag that has no FIDO applet. */
private object NotAKey : ApduChannel {
    override fun transceive(apdu: ByteArray) = byteArrayOf(0x6A, 0x82.toByte())
}

class FidoTest {
    private val pin = "123456"

    @Test
    fun theKeyThatWasSetOpensWithItsPin() {
        val yubikey = SoftKey()
        val key = Fido.create(yubikey, pin, now = 1L).getOrThrow()
        assertEquals(1L, key.setAt)
        assertEquals(KeyProof.Verified, Fido.prove(yubikey, key, pin))
        assertEquals(KeyProof.Verified, Fido.prove(yubikey, key, pin))
    }

    @Test
    fun theKeyAloneIsNotEnough() {
        val yubikey = SoftKey()
        val key = Fido.create(yubikey, pin, now = 0).getOrThrow()
        assertEquals(KeyProof.PinNeeded, Fido.prove(yubikey, key, null))
        assertEquals(KeyProof.PinNeeded, Fido.prove(yubikey, key, ""))
    }

    @Test
    fun aWrongPinIsTurnedDownAndCounted() {
        val yubikey = SoftKey()
        val key = Fido.create(yubikey, pin, now = 0).getOrThrow()
        assertEquals(KeyProof.WrongPin(7), Fido.prove(yubikey, key, "654321"))
        assertEquals(KeyProof.WrongPin(6), Fido.prove(yubikey, key, "000000"))
        assertEquals(KeyProof.Verified, Fido.prove(yubikey, key, pin))
        assertEquals(8, yubikey.retries)
    }

    @Test
    fun anAnswerWithoutThePinCheckedIsRefused() {
        // Even a correctly signed answer counts for nothing unless the key says it checked the PIN.
        val yubikey = SoftKey()
        val key = Fido.create(yubikey, pin, now = 0).getOrThrow()
        yubikey.skipVerification = true
        assertEquals(KeyProof.WrongKey, Fido.prove(yubikey, key, pin))
    }

    @Test
    fun aKeyWithoutAPinCantBeSet() {
        val result = Fido.create(SoftKey(pin = null), pin, now = 0)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("no PIN"))
    }

    @Test
    fun aU2fOnlyKeyCantBeSet() {
        assertTrue(Fido.create(SoftKey(fido2 = false), pin, now = 0).isFailure)
    }

    @Test
    fun settingNeedsTheRightPin() {
        val result = Fido.create(SoftKey(), "999999", now = 0)
        assertEquals(7, (result.exceptionOrNull() as WrongPinException).retries)
    }

    @Test
    fun bothPinProtocolsWork() {
        for (protocols in listOf(listOf(1), listOf(2))) {
            val yubikey = SoftKey(pinProtocols = protocols)
            val key = Fido.create(yubikey, pin, now = 0).getOrThrow()
            assertEquals(KeyProof.Verified, Fido.prove(yubikey, key, pin))
        }
    }

    @Test
    fun anotherKeyDoesNot() {
        val key = Fido.create(SoftKey(), pin, now = 0).getOrThrow()
        assertEquals(KeyProof.WrongKey, Fido.prove(SoftKey(), key, pin))
    }

    @Test
    fun anotherKeyCantAnswerWithItsOwnCredential() {
        // The credential id of one key with the public key of another: the signature gives it away.
        val mine = Fido.create(SoftKey(), pin, now = 0).getOrThrow()
        val otherKey = SoftKey()
        val theirs = Fido.create(otherKey, pin, now = 0).getOrThrow()
        assertEquals(KeyProof.WrongKey, Fido.prove(otherKey, mine.copy(keyHandle = theirs.keyHandle), pin))
    }

    @Test
    fun aBadSignatureIsRefused() {
        val yubikey = SoftKey()
        val key = Fido.create(yubikey, pin, now = 0).getOrThrow()
        yubikey.tamper = true
        assertEquals(KeyProof.WrongKey, Fido.prove(yubikey, key, pin))
    }

    @Test
    fun aTagIsNotAKey() {
        val key = Fido.create(SoftKey(), pin, now = 0).getOrThrow()
        assertEquals(KeyProof.NotAKey, Fido.prove(NotAKey, key, pin))
        assertEquals(KeyProof.NotAKey, Fido.prove(NotAKey, key, null))
        assertTrue(Fido.create(NotAKey, pin, now = 0).exceptionOrNull() is NotAKeyException)
    }

    @Test
    fun longAnswersAreGathered() {
        val yubikey = SoftKey()
        Fido.create(yubikey, pin, now = 0).getOrThrow()
        assertTrue(0xC0 in yubikey.commands)
    }

    @Test
    fun aBrokenExchangeFailsRatherThanPasses() {
        val key = Fido.create(SoftKey(), pin, now = 0).getOrThrow()
        val gone = ApduChannel { throw java.io.IOException("Tag was lost.") }
        assertTrue(Fido.prove(gone, key, pin) is KeyProof.Failed)
    }

    @Test
    fun cborRoundTripsInCanonicalOrder() {
        val encoded = Cbor.encode(mapOf("type" to "public-key", "id" to byteArrayOf(1, 2), -2 to 5, 3 to -25, 1 to true))
        val decoded = Cbor.decode(encoded) as Map<*, *>
        assertEquals(listOf<Any>(1L, 3L, -2L, "id", "type"), decoded.keys.toList())
        assertEquals(-25L, decoded[3L])
        assertEquals(true, decoded[1L])
    }
}

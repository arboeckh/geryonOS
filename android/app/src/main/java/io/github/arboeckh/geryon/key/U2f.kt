package io.github.arboeckh.geryon.key

import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable

/**
 * A hardware key set on this phone: a FIDO U2F credential made by the key itself (a YubiKey, or
 * any security key that speaks U2F over NFC). The key handle is only of use to the key that made
 * it, and only that key holds the private half of [publicKey], so no other key, nor a copy of this
 * one's NFC id, can answer for it.
 */
@Serializable
data class HardwareKey(
    /** Base64 key handle, sent back to the key with each challenge. */
    val keyHandle: String,
    /** Base64 uncompressed P-256 point (65 bytes) that the key's answers are checked against. */
    val publicKey: String,
    val setAt: Long,
)

/** What came of holding something to the phone in place of the hardware key. */
sealed interface KeyProof {
    /** It is the key that was set: it signed a fresh challenge with the credential it made. */
    data object Verified : KeyProof

    /** A security key, but not the one that was set (or its answer didn't check out). */
    data object WrongKey : KeyProof

    /** Not a security key at all: a tag, a card. */
    data object NotAKey : KeyProof

    /** It may be the key, but the exchange broke off (it was moved away too soon). */
    data class Failed(val reason: String) : KeyProof
}

/** Sends one APDU to whatever is held to the phone and returns its whole answer, status word last. */
fun interface ApduChannel {
    fun transceive(apdu: ByteArray): ByteArray
}

class NotAKeyException : Exception("That is not a hardware key.")

/**
 * FIDO U2F (CTAP1) over NFC, as far as geryon needs it: make a credential once, then ask the key to
 * sign a fresh random challenge with it. The phone keeps no secret; it only checks signatures.
 */
object U2f {
    /** The FIDO applet every NFC security key answers to. */
    private val FIDO_AID = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x06, 0x47, 0x2F, 0x00, 0x01)

    /** Stands in for the website a credential is for: the same on every phone, never shared with a site. */
    val APPLICATION: ByteArray = sha256("io.github.arboeckh.geryon/unlock".encodeToByteArray())

    private const val INS_REGISTER: Byte = 0x01
    private const val INS_AUTHENTICATE: Byte = 0x02
    private const val ENFORCE_PRESENCE: Byte = 0x03

    const val SW_OK = 0x9000
    /** The key wants to see someone there; over NFC it usually is at once. */
    const val SW_CONDITIONS_NOT_SATISFIED = 0x6985
    /** The key handle isn't one this key made. */
    const val SW_WRONG_DATA = 0x6A80

    private val random = SecureRandom()

    /** Makes a credential on the key held to the phone, and checks it answers for it, before it is kept. */
    fun enroll(channel: ApduChannel, now: Long): Result<HardwareKey> = runCatching {
        if (!select(channel)) throw NotAKeyException()
        val challenge = randomChallenge()
        val reply = command(channel, INS_REGISTER, 0x00, challenge + APPLICATION)
        if (reply.sw != SW_OK) error("The key refused to make a credential (${reply.sw.hex()}).")
        val registration = parseRegistration(reply.body)
        val key = HardwareKey(registration.keyHandle.b64(), registration.publicKey.b64(), now)
        when (val proof = authenticate(channel, key)) {
            KeyProof.Verified -> key
            is KeyProof.Failed -> error(proof.reason)
            else -> error("The key made a credential but couldn't answer for it.")
        }
    }

    /** Asks the key held to the phone to prove it is [key]. */
    fun prove(channel: ApduChannel, key: HardwareKey): KeyProof =
        try {
            if (!select(channel)) KeyProof.NotAKey else authenticate(channel, key)
        } catch (e: Exception) {
            KeyProof.Failed(e.message ?: e.javaClass.simpleName)
        }

    private fun authenticate(channel: ApduChannel, key: HardwareKey): KeyProof {
        val handle = key.keyHandle.unb64()
        val challenge = randomChallenge()
        val data = challenge + APPLICATION + byteArrayOf(handle.size.toByte()) + handle
        val reply = command(channel, INS_AUTHENTICATE, ENFORCE_PRESENCE, data)
        return when (reply.sw) {
            SW_OK -> {
                val ok = runCatching { verify(key.publicKey.unb64(), challenge, reply.body) }.getOrDefault(false)
                if (ok) KeyProof.Verified else KeyProof.WrongKey
            }
            SW_WRONG_DATA -> KeyProof.WrongKey
            else -> KeyProof.Failed("The key didn't answer (${reply.sw.hex()}).")
        }
    }

    private fun select(channel: ApduChannel): Boolean {
        val apdu = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, FIDO_AID.size.toByte()) + FIDO_AID + byteArrayOf(0x00)
        return exchange(channel, apdu).sw == SW_OK
    }

    /** One U2F command, asked again while the key waits for presence. */
    private fun command(channel: ApduChannel, ins: Byte, p1: Byte, data: ByteArray): Reply {
        require(data.size <= 255)
        val apdu = byteArrayOf(0x00, ins, p1, 0x00, data.size.toByte()) + data + byteArrayOf(0x00)
        var reply = exchange(channel, apdu)
        var tries = 0
        while (reply.sw == SW_CONDITIONS_NOT_SATISFIED && tries++ < 20) {
            Thread.sleep(100)
            reply = exchange(channel, apdu)
        }
        return reply
    }

    /** Sends [apdu] and gathers an answer the key gives in pieces (61xx, then GET RESPONSE). */
    private fun exchange(channel: ApduChannel, apdu: ByteArray): Reply {
        val body = ByteArrayOutputStream()
        var raw = channel.transceive(apdu)
        while (true) {
            check(raw.size >= 2) { "The key's answer was cut short." }
            body.write(raw, 0, raw.size - 2)
            val sw1 = raw[raw.size - 2].toInt() and 0xFF
            val sw2 = raw[raw.size - 1].toInt() and 0xFF
            if (sw1 != 0x61) return Reply(body.toByteArray(), (sw1 shl 8) or sw2)
            raw = channel.transceive(byteArrayOf(0x00, 0xC0.toByte(), 0x00, 0x00, sw2.toByte()))
        }
    }

    internal class Registration(val publicKey: ByteArray, val keyHandle: ByteArray)

    /** 0x05 | public key (65) | key handle length | key handle | attestation certificate | signature. */
    internal fun parseRegistration(body: ByteArray): Registration {
        check(body.size > 67 && body[0] == 0x05.toByte()) { "The key's credential was malformed." }
        val publicKey = body.copyOfRange(1, 66)
        check(publicKey[0] == 0x04.toByte()) { "The key's public key was malformed." }
        val length = body[66].toInt() and 0xFF
        check(length > 0 && body.size >= 67 + length) { "The key's credential was malformed." }
        return Registration(publicKey, body.copyOfRange(67, 67 + length))
    }

    /** user presence (1) | counter (4) | ECDSA signature over application, presence, counter and challenge. */
    internal fun verify(publicKey: ByteArray, challenge: ByteArray, body: ByteArray): Boolean {
        if (body.size < 6) return false
        val presence = body[0]
        if (presence.toInt() and 0x01 == 0) return false
        val signed = APPLICATION + body.copyOfRange(0, 5) + challenge
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(p256PublicKey(publicKey))
        verifier.update(signed)
        return verifier.verify(body.copyOfRange(5, body.size))
    }

    /** An uncompressed P-256 point wrapped as the SubjectPublicKeyInfo Java's key factory reads. */
    internal fun p256PublicKey(point: ByteArray) =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(P256_SPKI_PREFIX + point))

    private val P256_SPKI_PREFIX = "3059301306072a8648ce3d020106082a8648ce3d030107034200"
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun randomChallenge() = ByteArray(32).also(random::nextBytes)

    private class Reply(val body: ByteArray, val sw: Int)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun Int.hex() = "%04X".format(this)
    private fun ByteArray.b64() = Base64.getEncoder().encodeToString(this)
    private fun String.unb64() = Base64.getDecoder().decode(this)
}

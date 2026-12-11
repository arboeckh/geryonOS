package io.github.arboeckh.geryon.key

import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable

/**
 * A hardware key set on this phone: a FIDO credential made by the key itself (a YubiKey, or any
 * security key that speaks FIDO2 over NFC). The credential id is only of use to the key that made
 * it, and only that key holds the private half of [publicKey], so no other key, nor a copy of this
 * one's NFC id, can answer for it.
 */
@Serializable
data class HardwareKey(
    /** Base64 credential id (key handle), sent back to the key with each challenge. */
    val keyHandle: String,
    /** Base64 uncompressed P-256 point (65 bytes) that the key's answers are checked against. */
    val publicKey: String,
    val setAt: Long,
)

/** What came of holding something to the phone in place of the hardware key. */
sealed interface KeyProof {
    /** It is the key that was set, and it checked its PIN: it signed a fresh challenge saying so. */
    data object Verified : KeyProof

    /** A security key, but no PIN has been typed for it yet. */
    data object PinNeeded : KeyProof

    /** The key turned the PIN down. [retries] is how many tries it has left, if it said. */
    data class WrongPin(val retries: Int?) : KeyProof

    /** A security key, but not the one that was set (or its answer didn't check out). */
    data object WrongKey : KeyProof

    /** Not a security key at all: a tag, a card. */
    data object NotAKey : KeyProof

    /** It may be the key, but it couldn't be done; [reason] is a sentence for the page. */
    data class Failed(val reason: String) : KeyProof
}

/** Sends one APDU to whatever is held to the phone and returns its whole answer, status word last. */
fun interface ApduChannel {
    fun transceive(apdu: ByteArray): ByteArray
}

class NotAKeyException : Exception("That is not a hardware key.")

/** The key turned the PIN down; it has [retries] tries left, if it said. */
class WrongPinException(val retries: Int?) : Exception("Wrong PIN.")

/** Something a sentence on the page can explain. */
class KeyException(message: String) : Exception(message)

/**
 * FIDO2 (CTAP2) over NFC, as far as geryon needs it: make a credential once, then ask the key to
 * sign a fresh random challenge with it. Every time, the key's own PIN is sent to the key (never
 * kept), and the key only signs once it has checked it; the signed data carries the key's word that
 * it did ("user verified"), and nothing without that word is accepted. The phone keeps no secret:
 * it only checks signatures.
 */
object Fido {
    /**
     * Stands in for the website a credential is for, the same on every phone. Its hash is what the
     * first, PIN-less version of this feature used as its U2F application, so a key set then still
     * answers (now with its PIN).
     */
    const val RP_ID = "io.github.arboeckh.geryon/unlock"
    val RP_ID_HASH: ByteArray = sha256(RP_ID.encodeToByteArray())

    /** The FIDO applet every NFC security key answers to. */
    private val FIDO_AID = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x06, 0x47, 0x2F, 0x00, 0x01)

    private const val MAKE_CREDENTIAL = 0x01
    private const val GET_ASSERTION = 0x02
    private const val GET_INFO = 0x04
    private const val CLIENT_PIN = 0x06

    private const val PIN_GET_RETRIES = 0x01
    private const val PIN_GET_KEY_AGREEMENT = 0x02
    private const val PIN_GET_TOKEN = 0x05

    // CTAP2 status codes.
    internal const val ERR_NO_CREDENTIALS = 0x2E
    internal const val ERR_PIN_INVALID = 0x31
    internal const val ERR_PIN_BLOCKED = 0x32
    internal const val ERR_PIN_AUTH_INVALID = 0x33
    internal const val ERR_PIN_AUTH_BLOCKED = 0x34
    internal const val ERR_PIN_NOT_SET = 0x35
    internal const val ERR_PIN_POLICY_VIOLATION = 0x37

    private const val FLAG_USER_PRESENT = 0x01
    private const val FLAG_USER_VERIFIED = 0x04

    const val MIN_PIN_LENGTH = 4

    private val random = SecureRandom()

    /** Where to say what is sent to the key and what it answers (never the PIN or any secret). */
    @Volatile
    var trace: ((String) -> Unit)? = null

    /**
     * Makes a credential on the key held to the phone, behind its PIN. Don't keep it until [prove] has
     * seen the key answer for it, on another tap: over NFC a YubiKey counts a tap as someone being
     * there for one operation only, and refuses a second in the same tap (0x34).
     */
    fun create(channel: ApduChannel, pin: String, now: Long): Result<HardwareKey> = runCatching {
        if (!select(channel)) throw NotAKeyException()
        val session = pinSession(channel, pin)
        val clientData = randomBytes(32)
        val user = mapOf("id" to randomBytes(16), "name" to "geryon", "displayName" to "geryon")
        val reply = ctap(
            channel, MAKE_CREDENTIAL,
            mapOf(
                1 to clientData,
                2 to mapOf("id" to RP_ID, "name" to "geryon"),
                3 to user,
                4 to listOf(mapOf("alg" to -7, "type" to "public-key")),
                8 to session.authenticate(clientData),
                9 to session.protocol,
            ),
        )
        val credential = parseAttestedCredential(reply[2L] as? ByteArray ?: throw KeyException("The key's credential was malformed."))
        HardwareKey(credential.id.b64(), credential.publicKey.b64(), now)
    }

    /** Asks the key held to the phone to prove, with its PIN, that it is [key]. No [pin] yet: [KeyProof.PinNeeded]. */
    fun prove(channel: ApduChannel, key: HardwareKey, pin: String?): KeyProof =
        try {
            when {
                !select(channel) -> KeyProof.NotAKey
                pin.isNullOrEmpty() -> KeyProof.PinNeeded
                else -> assert(channel, key, pinSession(channel, pin))
            }
        } catch (e: WrongPinException) {
            KeyProof.WrongPin(e.retries)
        } catch (e: KeyException) {
            KeyProof.Failed(e.message.orEmpty())
        } catch (e: CtapError) {
            when (e.code) {
                ERR_NO_CREDENTIALS -> KeyProof.WrongKey
                ERR_PIN_AUTH_BLOCKED -> KeyProof.Failed("Take the key away, then hold it to the phone again.")
                else -> KeyProof.Failed(e.message.orEmpty())
            }
        } catch (e: Exception) {
            KeyProof.Failed("Couldn't read the key (${e.message ?: e.javaClass.simpleName}). Hold it still and try again.")
        }

    private fun assert(channel: ApduChannel, key: HardwareKey, session: PinSession): KeyProof {
        val clientData = randomBytes(32)
        val reply = try {
            ctap(
                channel, GET_ASSERTION,
                mapOf(
                    1 to RP_ID,
                    2 to clientData,
                    3 to listOf(mapOf("id" to key.keyHandle.unb64(), "type" to "public-key")),
                    6 to session.authenticate(clientData),
                    7 to session.protocol,
                ),
            )
        } catch (e: CtapError) {
            if (e.code == ERR_NO_CREDENTIALS) return KeyProof.WrongKey
            throw e
        }
        val authData = reply[2L] as? ByteArray ?: return KeyProof.WrongKey
        val signature = reply[3L] as? ByteArray ?: return KeyProof.WrongKey
        val ok = runCatching { verify(key.publicKey.unb64(), authData, clientData, signature) }.getOrDefault(false)
        return if (ok) KeyProof.Verified else KeyProof.WrongKey
    }

    /**
     * Checks an assertion: it is for geryon, the key says someone was there and that it checked the
     * PIN, and the credential's private key signed it over this very challenge.
     */
    internal fun verify(publicKey: ByteArray, authData: ByteArray, clientData: ByteArray, signature: ByteArray): Boolean {
        if (authData.size < 37) return false
        if (!authData.copyOfRange(0, 32).contentEquals(RP_ID_HASH)) return false
        val flags = authData[32].toInt()
        if (flags and FLAG_USER_PRESENT == 0 || flags and FLAG_USER_VERIFIED == 0) return false
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(p256PublicKey(publicKey))
        verifier.update(authData + clientData)
        return verifier.verify(signature)
    }

    // --- The PIN ---------------------------------------------------------------------------

    /** A PIN token from the key, and how to sign commands with it. */
    private class PinSession(val protocol: Int, val token: ByteArray) {
        fun authenticate(message: ByteArray): ByteArray {
            val mac = hmac(token, message)
            return if (protocol == 1) mac.copyOf(16) else mac
        }
    }

    /** Sends [pin] to the key, sealed so only it can read it, and gets back a token to sign commands with. */
    private fun pinSession(channel: ApduChannel, pin: String): PinSession {
        if (pin.length < MIN_PIN_LENGTH) throw KeyException("A key's PIN is at least $MIN_PIN_LENGTH characters.")
        val info = ctap(channel, GET_INFO, null)
        val versions = (info[1L] as? List<*>).orEmpty()
        if (versions.none { it == "FIDO_2_0" || it == "FIDO_2_1" || it == "FIDO_2_1_PRE" }) {
            throw KeyException("This key can't take a PIN. It needs to be a FIDO2 key, such as a YubiKey 5.")
        }
        val options = info[4L] as? Map<*, *>
        if (options?.get("clientPin") != true) {
            throw KeyException("This key has no PIN yet. Give it one first, for instance in the Yubico Authenticator app.")
        }
        val protocols = (info[6L] as? List<*>)?.mapNotNull { (it as? Long)?.toInt() } ?: listOf(1)
        val protocol = when {
            1 in protocols -> PinProtocol.One
            2 in protocols -> PinProtocol.Two
            else -> throw KeyException("This key's PIN works in a way geryon doesn't know.")
        }

        val agreement = ctap(channel, CLIENT_PIN, mapOf(1 to protocol.number, 2 to PIN_GET_KEY_AGREEMENT))
        val theirs = agreement[1L] as? Map<*, *> ?: throw KeyException("The key didn't share a key to seal the PIN with.")
        val x = theirs[-2L] as ByteArray
        val y = theirs[-3L] as ByteArray
        val mine = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val z = KeyAgreement.getInstance("ECDH").run {
            init(mine.private)
            doPhase(p256PublicKey(byteArrayOf(0x04) + x + y), true)
            generateSecret()
        }
        val shared = protocol.sharedSecret(z)
        val point = point(mine.public as ECPublicKey)
        val myCose = mapOf(1 to 2, 3 to -25, -1 to 1, -2 to point.copyOfRange(1, 33), -3 to point.copyOfRange(33, 65))
        val pinHash = sha256(pin.encodeToByteArray()).copyOf(16)

        val reply = try {
            ctap(
                channel, CLIENT_PIN,
                mapOf(1 to protocol.number, 2 to PIN_GET_TOKEN, 3 to myCose, 6 to protocol.encrypt(shared, pinHash)),
            )
        } catch (e: CtapError) {
            throw when (e.code) {
                ERR_PIN_INVALID -> WrongPinException(retries(channel, protocol.number))
                ERR_PIN_AUTH_BLOCKED -> KeyException("Too many wrong PINs in a row. Take the key away, then hold it to the phone again.")
                ERR_PIN_BLOCKED -> KeyException("The key's PIN is blocked after too many wrong tries.")
                ERR_PIN_NOT_SET -> KeyException("This key has no PIN yet. Give it one first, for instance in the Yubico Authenticator app.")
                ERR_PIN_POLICY_VIOLATION -> KeyException("The key doesn't accept that PIN.")
                else -> e
            }
        }
        val tokenEnc = reply[2L] as? ByteArray ?: throw KeyException("The key didn't give a PIN token.")
        return PinSession(protocol.number, protocol.decrypt(shared, tokenEnc))
    }

    private fun retries(channel: ApduChannel, protocol: Int): Int? = runCatching {
        (ctap(channel, CLIENT_PIN, mapOf(1 to protocol, 2 to PIN_GET_RETRIES))[3L] as Long).toInt()
    }.getOrNull()

    /** The two ways CTAP2 seals a PIN between phone and key. */
    private enum class PinProtocol(val number: Int) {
        One(1) {
            override fun sharedSecret(z: ByteArray) = sha256(z)
            override fun encrypt(shared: ByteArray, data: ByteArray) = aes(Cipher.ENCRYPT_MODE, shared, ByteArray(16), data)
            override fun decrypt(shared: ByteArray, data: ByteArray) = aes(Cipher.DECRYPT_MODE, shared, ByteArray(16), data)
        },
        Two(2) {
            override fun sharedSecret(z: ByteArray) = hkdf(z, "CTAP2 HMAC key") + hkdf(z, "CTAP2 AES key")
            override fun encrypt(shared: ByteArray, data: ByteArray): ByteArray {
                val iv = randomBytes(16)
                return iv + aes(Cipher.ENCRYPT_MODE, shared.copyOfRange(32, 64), iv, data)
            }
            override fun decrypt(shared: ByteArray, data: ByteArray) =
                aes(Cipher.DECRYPT_MODE, shared.copyOfRange(32, 64), data.copyOfRange(0, 16), data.copyOfRange(16, data.size))
        };

        abstract fun sharedSecret(z: ByteArray): ByteArray
        abstract fun encrypt(shared: ByteArray, data: ByteArray): ByteArray
        abstract fun decrypt(shared: ByteArray, data: ByteArray): ByteArray
    }

    // --- Talking to the key ----------------------------------------------------------------

    internal class CtapError(val code: Int) : Exception("The key said no (0x%02X).".format(code))

    private fun select(channel: ApduChannel): Boolean {
        val apdu = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, FIDO_AID.size.toByte()) + FIDO_AID + byteArrayOf(0x00)
        return exchange(channel, apdu).sw == 0x9000
    }

    /** One CTAP2 command, wrapped in NFCCTAP_MSG APDUs (chained when long), and its CBOR answer. */
    private fun ctap(channel: ApduChannel, command: Int, params: Map<*, *>?): Map<*, *> {
        val payload = byteArrayOf(command.toByte()) + (params?.let(Cbor::encode) ?: ByteArray(0))
        val chunks = payload.toList().chunked(255).map { it.toByteArray() }
        var reply: Reply? = null
        chunks.forEachIndexed { i, chunk ->
            val last = i == chunks.lastIndex
            val cla = if (last) 0x80 else 0x90
            val apdu = byteArrayOf(cla.toByte(), 0x10, 0x00, 0x00, chunk.size.toByte()) + chunk + if (last) byteArrayOf(0x00) else ByteArray(0)
            reply = exchange(channel, apdu)
            if (!last && reply!!.sw != 0x9000) throw KeyException("The key didn't take the command (%04X).".format(reply!!.sw))
        }
        var r = reply!!
        // 9100: still working; ask for the answer again in a moment.
        var waits = 0
        while (r.sw == 0x9100 && waits++ < 100) {
            Thread.sleep(100)
            r = exchange(channel, byteArrayOf(0x80.toByte(), 0x11, 0x00, 0x00, 0x00))
        }
        if (r.sw != 0x9000) throw KeyException("The key didn't answer (%04X).".format(r.sw))
        if (r.body.isEmpty()) throw KeyException("The key's answer was empty.")
        val status = r.body[0].toInt() and 0xFF
        val sub = (params?.get(2) as? Int)?.takeIf { command == CLIENT_PIN }?.let { "/$it" }.orEmpty()
        trace?.invoke("ctap 0x%02X%s (%d bytes) -> status 0x%02X".format(command, sub, payload.size, status))
        if (status != 0) throw CtapError(status)
        if (r.body.size == 1) return emptyMap<Any, Any>()
        val answer = Cbor.decode(r.body, 1) as? Map<*, *> ?: throw KeyException("The key's answer was malformed.")
        if (command == GET_INFO) trace?.invoke("getInfo versions=${answer[1L]} options=${answer[4L]} pinProtocols=${answer[6L]}")
        return answer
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

    private class Reply(val body: ByteArray, val sw: Int)

    internal class Credential(val id: ByteArray, val publicKey: ByteArray)

    /** rpIdHash (32) | flags | counter (4) | AAGUID (16) | id length (2) | id | COSE public key | extensions. */
    internal fun parseAttestedCredential(authData: ByteArray): Credential {
        check(authData.size > 55 && authData.copyOfRange(0, 32).contentEquals(RP_ID_HASH)) { "The key's credential was malformed." }
        check(authData[32].toInt() and 0x40 != 0) { "The key's credential was malformed." }
        val length = ((authData[53].toInt() and 0xFF) shl 8) or (authData[54].toInt() and 0xFF)
        val id = authData.copyOfRange(55, 55 + length)
        val cose = Cbor.decode(authData, 55 + length) as Map<*, *>
        check(cose[1L] == 2L && cose[-1L] == 1L) { "The key's credential isn't a P-256 key." }
        val x = cose[-2L] as ByteArray
        val y = cose[-3L] as ByteArray
        return Credential(id, byteArrayOf(0x04) + x + y)
    }

    // --- Crypto ------------------------------------------------------------------------------

    /** An uncompressed P-256 point wrapped as the SubjectPublicKeyInfo Java's key factory reads. */
    internal fun p256PublicKey(point: ByteArray): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(P256_SPKI_PREFIX + point))

    internal fun point(key: ECPublicKey): ByteArray {
        fun fixed(n: java.math.BigInteger) = n.toByteArray().takeLast(32).toByteArray().let { ByteArray(32 - it.size) + it }
        return byteArrayOf(0x04) + fixed(key.w.affineX) + fixed(key.w.affineY)
    }

    private val P256_SPKI_PREFIX = "3059301306072a8648ce3d020106082a8648ce3d030107034200"
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    internal fun aes(mode: Int, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/CBC/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            doFinal(data)
        }

    internal fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    /** HKDF-SHA-256 with a zero salt, one block long. */
    internal fun hkdf(ikm: ByteArray, info: String): ByteArray =
        hmac(hmac(ByteArray(32), ikm), info.encodeToByteArray() + byteArrayOf(0x01))

    private fun randomBytes(n: Int) = ByteArray(n).also(random::nextBytes)
    internal fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun ByteArray.b64() = Base64.getEncoder().encodeToString(this)
    private fun String.unb64() = Base64.getDecoder().decode(this)
}
